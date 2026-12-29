package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.ChimeVolume
import io.github.ilay33.airrepsstudio.race.protocol.DeviceSettings
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.protocol.VendorSub
import io.github.ilay33.airrepsstudio.race.sound.DspControls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EarbudSettingsBackupTest {
    private fun sample() = EarbudSettingsBackup(
        createdAt = "2026-12-25T01:30:00Z",
        model = "tb-pro2-v53", project = "S705", chip = "AB1571AM_Earbuds", firmware = "V310.1.705.59",
        options = mapOf(
            BudsOption.HEY_SIRI to 1,
            BudsOption.CONNECTION_POPUP to 0,
            BudsOption.HEAD_TRACKING to 2,
            BudsOption.DOUBLE_TAP_LEFT to 1,
            BudsOption.PRESS_TIMING to BudsOption.pressTiming(1, 2),
            BudsOption.MULTIPOINT to 1,
        ),
        noiseControl = NoiseControl.ADAPTIVE,
        eqPreset = EQPreset.HIFI,
        chimeLevel = 10,
        ancGain = DspControls.AncGain(150, -300),
        a2dpLatency = DspControls.A2dpLatency(120, 80),
    )

    @Test fun roundTrip() {
        val backup = sample()
        assertEquals(backup, EarbudSettingsBackup.parse(backup.toJson()))
        assertTrue(backup.toJson().contains("\"kind\":\"earbud-settings-backup\""))
        assertFalse(backup.toJson().contains("serial", ignoreCase = true))
    }

    @Test fun rejectsForeignAndSmuggledFields() {
        val good = sample().toJson()
        for (bad in listOf(
            good.replace("earbud-settings-backup", "settings-backup"),
            good.replace("\"version\":1", "\"version\":2"),
            good.replace("\"device\":{", "\"device\":{\"serial\":\"ABC123\","),
            good.replace("\"settings\":{", "\"settings\":{\"coefHex\":\"00ff\","),
            good.replace("\"settings\":{", "\"settings\":{\"macAddress\":\"AA:BB\","),
            "{\"kind\":\"earbud-settings-backup\",\"version\":1,\"createdAt\":\"2026-12-25T01:30:00Z\",\"settings\":{}}",
            "not json",
            "[]",
        )) {
            try {
                EarbudSettingsBackup.parse(bad)
                fail("accepted: $bad")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test fun rejectsOutOfRangeAndWrongTypes() {
        val good = sample().toJson()
        for (bad in listOf(
            good.replace("\"heySiri\":1", "\"heySiri\":7"),
            good.replace("\"heySiri\":1", "\"heySiri\":\"1\""),
            good.replace("\"heySiri\":1", "\"heySiri\":1.0"),
            good.replace("\"chimeLevel\":10", "\"chimeLevel\":99"),
            good.replace("\"ancGainCentiDb\":150", "\"ancGainCentiDb\":900"),
            good.replace("\"a2dpNormalMs\":120", "\"a2dpNormalMs\":121"),
            good.replace("\"noiseControl\":\"adaptive\"", "\"noiseControl\":\"loud\""),
            good.replace("\"eqPreset\":3", "\"eqPreset\":9"),
            good.replace("\"maxColor\"", "\"maxColor\""), // no-op guard: sample has none
        )) {
            if (bad == good) continue
            try {
                EarbudSettingsBackup.parse(bad)
                fail("accepted: $bad")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
        // Max-only options are not part of the format at all.
        try {
            EarbudSettingsBackup.parse(good.replace("\"settings\":{", "\"settings\":{\"maxColor\":3,"))
            fail("accepted maxColor")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test fun captureKeepsOnlyReportedSupportedValues() {
        val raw = ByteArray(40) { 0xFF.toByte() }
        raw[0] = VendorSub.SETTINGS.toByte()
        raw[BudsOption.HEY_SIRI.raw] = 1
        raw[BudsOption.HEAD_TRACKING.raw] = 3
        raw[BudsOption.MAX_COLOR.raw] = 2 // reported, but never backed up
        raw[BudsOption.GAME_MODE.raw] = 7 // unknown value: left out
        raw[DeviceSettings.NOISE_CONTROL_INDEX] = NoiseControl.ANC.raw.toByte()
        raw[DeviceSettings.EQ_PRESET_INDEX] = ((5 shl 4) or 2).toByte()
        val backup = EarbudSettingsBackup.capture(
            DeviceSettings(raw), "2026-12-25T01:30:00Z",
            chimeLevel = 13, ancGain = DspControls.AncGain(0, 0),
            a2dpLatency = DspControls.A2dpLatency(140, 100),
        )
        assertEquals(1, backup.options[BudsOption.HEY_SIRI])
        assertEquals(3, backup.options[BudsOption.HEAD_TRACKING])
        assertNull(backup.options[BudsOption.MAX_COLOR])
        assertNull(backup.options[BudsOption.GAME_MODE])
        assertEquals(NoiseControl.ANC, backup.noiseControl)
        assertEquals(EQPreset.ELECTRIC_SOUND, backup.eqPreset)
        assertEquals(backup, EarbudSettingsBackup.parse(backup.toJson()))
    }

    @Test fun diffListsChangesUnsupportedAndOrder() {
        val backup = sample()
        val current = backup.copy(
            options = backup.options - BudsOption.MULTIPOINT + (BudsOption.HEY_SIRI to 0),
            noiseControl = NoiseControl.OFF,
            eqPreset = null, // a custom slot is active now
            chimeLevel = null,
        )
        val entries = backup.entries(current, eqPresetCount = 5, chimeMaxLevel = 15)
        assertEquals(backup.itemCount, entries.size)
        // DSP first, EQ preset second last, Hey Siri last (Studio 2.5.2:
        // switching it can drop the link, so nothing waits behind it).
        assertEquals(BackupItem.A2dpLatency, entries.first().item)
        assertEquals(BackupItem.EqPreset, entries[entries.size - 2].item)
        assertEquals(BackupItem.Option(BudsOption.HEY_SIRI), entries.last().item)
        val changes = backup.changes(current, eqPresetCount = 5, chimeMaxLevel = 15)
        val changedItems = changes.map { it.item }
        assertTrue(BackupItem.Option(BudsOption.HEY_SIRI) in changedItems)
        assertTrue(BackupItem.ListeningMode in changedItems)
        assertTrue(BackupItem.EqPreset in changedItems)
        // Unreported on the connected buds: listed, but unsupported.
        val multipoint = changes.first { it.item == BackupItem.Option(BudsOption.MULTIPOINT) }
        assertFalse(multipoint.supported)
        assertNull(multipoint.current)
        val chime = changes.first { it.item == BackupItem.ChimeVolume }
        assertFalse(chime.supported)
        // Equal values are not changes.
        assertFalse(BackupItem.Option(BudsOption.HEAD_TRACKING) in changedItems)
        assertTrue(entries.first { it.item == BackupItem.Option(BudsOption.HEAD_TRACKING) }.unchanged)
        // EQ beyond the announced factory presets is unsupported.
        assertFalse(backup.entries(current, eqPresetCount = 3)
            .first { it.item == BackupItem.EqPreset }.supported)
    }
}
