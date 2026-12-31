package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.protocol.BluetrumControls
import io.github.ilay33.airrepsstudio.race.protocol.CloneNoiseMode
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalConfirmation
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalFamily
import io.github.ilay33.airrepsstudio.race.protocol.HRControls
import io.github.ilay33.airrepsstudio.race.sound.GraphicEQ
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.protocol.Huilian
import io.github.ilay33.airrepsstudio.race.sound.OldLayoutSlots
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Experimental / unverified family controls. Controls stay disabled until the user
 * accepts the confirmation dialog for the exact probed identity; unknown hardware
 * (no identity from the read-only probe) never unlocks. Every write goes through
 * AppModel -> BudsSession gate + exact-shape allowlist + read-back; failure stops.
 */
@Composable
private fun ExperimentalGateUi(
    family: ExperimentalFamily,
    identity: String?,
    content: @Composable (ExperimentalConfirmation, Boolean, (suspend () -> Unit) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var confirmedFor by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(R.string.panel_exp_failed)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.panel_exp_title), style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.panel_exp_desc), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (identity == null) {
            Text(stringResource(R.string.panel_exp_unknown), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
            return@Column
        }
        Text(stringResource(R.string.panel_exp_identity, identity),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val unlocked = confirmedFor == identity && !busy
        if (confirmedFor != identity) {
            OutlinedButton(enabled = !busy, onClick = { ask = true }) {
                Text(stringResource(R.string.panel_exp_unlock))
            }
        }
        status?.let {
            Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content(ExperimentalConfirmation(family, identity), unlocked) { action ->
            if (!busy) scope.launch {
                busy = true; status = null
                try {
                    action()
                    status = null
                } catch (e: Exception) {
                    status = "$failed ${e.message ?: e.javaClass.simpleName}"
                }
                busy = false
            }
        }
    }
    if (ask && identity != null) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text(stringResource(R.string.panel_exp_confirm_title)) },
            text = { Text(stringResource(R.string.panel_exp_confirm_body, identity)) },
            confirmButton = {
                TextButton(onClick = { confirmedFor = identity; ask = false }) {
                    Text(stringResource(R.string.panel_exp_confirm_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { ask = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun ExpToggle(label: String, value: Boolean?, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = value == true, enabled = enabled && value != null, onCheckedChange = onChange)
    }
}

@Composable
private fun ExpChoiceRow(
    label: String, options: List<Pair<Int, String>>, selected: Int?,
    enabled: Boolean, onPick: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, text) ->
                OutlinedButton(enabled = enabled && value != selected, onClick = { onPick(value) }) {
                    Text(if (value == selected) "● $text" else text)
                }
            }
        }
    }
}

@Composable
fun HuilianExperimentalPanel(model: AppModel, address: String) {
    val settings by model.huilianSettings.collectAsStateWithLifecycle()
    val s = settings ?: return
    // Studio 2.1.4 / 2.5.3 naming (display only; identity/gates unchanged).
    s.displayModelName?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
    if (FirmwareCatalog.makerHasNothing(huilianProductMode = s.product)) {
        Text(stringResource(R.string.panel_maker_no_update),
            style = MaterialTheme.typography.bodySmall)
    }
    ExperimentalGateUi(ExperimentalFamily.HUILIAN, s.identity) { confirmation, enabled, run ->
        fun write(spec: Huilian.WriteSpec) = run { model.writeHuilian(address, confirmation, spec) }
        ExpChoiceRow(stringResource(R.string.panel_exp_noise),
            listOf(0 to stringResource(R.string.panel_off), 1 to "ANC",
                2 to stringResource(R.string.panel_exp_transparency),
                3 to stringResource(R.string.panel_exp_adaptive)),
            when (s.noiseMode) {
                CloneNoiseMode.ANC -> 1; CloneNoiseMode.TRANSPARENCY -> 2
                CloneNoiseMode.ADAPTIVE -> 3; else -> 0
            }, enabled) { write(Huilian.noiseSpec(it)) }
        ExpChoiceRow(stringResource(R.string.panel_exp_spatial),
            listOf(0 to stringResource(R.string.panel_off), 1 to stringResource(R.string.panel_fixed),
                2 to stringResource(R.string.panel_head_tracked)),
            s.spatialMode, enabled) { write(Huilian.spatialSpec(it)) }
        ExpToggle(stringResource(R.string.panel_ios_popup), s.popup, enabled) { write(Huilian.popupSpec(it)) }
        ExpToggle(stringResource(R.string.panel_exp_voice_wake), s.voiceWake, enabled) { write(Huilian.voiceWakeSpec(it)) }
        ExpToggle(stringResource(R.string.panel_exp_in_ear), s.inEar, enabled) { write(Huilian.inEarSpec(it)) }
        ExpToggle(stringResource(R.string.panel_exp_game), s.gameMode, enabled) { write(Huilian.gameModeSpec(it)) }
        ExpToggle(stringResource(R.string.panel_exp_personalized), s.personalizedVolume, enabled) {
            write(Huilian.personalizedVolumeSpec(it))
        }
        ExpToggle(stringResource(R.string.panel_exp_conversation), s.conversationAwareness, enabled) {
            write(Huilian.conversationAwarenessSpec(it))
        }
        ExpToggle(stringResource(R.string.panel_exp_loud), s.loudSoundReduction, enabled) {
            write(Huilian.loudSoundReductionSpec(it))
        }
        ExpChoiceRow(stringResource(R.string.panel_exp_audio_preset),
            (1..4).map { it to it.toString() }, s.audioPreset, enabled) { write(Huilian.audioPresetSpec(it)) }
        if (s.eqPresetIds.isNotEmpty()) {
            ExpChoiceRow(stringResource(R.string.panel_exp_eq_preset),
                s.eqPresetIds.take(6).map { it to it.toString() }, s.eqPresetCurrent, enabled) {
                write(Huilian.eqPresetSpec(it))
            }
        }
        ExpChoiceRow(stringResource(R.string.panel_exp_long_press_l),
            (1..3).map { it to it.toString() }, s.longPressLeft, enabled) { write(Huilian.longPressSpec(true, it)) }
        ExpChoiceRow(stringResource(R.string.panel_exp_long_press_r),
            (1..3).map { it to it.toString() }, s.longPressRight, enabled) { write(Huilian.longPressSpec(false, it)) }
        ExpChoiceRow(stringResource(R.string.panel_exp_double_tap_l),
            (1..5).map { it to it.toString() }, s.doubleTapLeft, enabled) { write(Huilian.doubleTapSpec(true, it)) }
        ExpChoiceRow(stringResource(R.string.panel_exp_double_tap_r),
            (1..5).map { it to it.toString() }, s.doubleTapRight, enabled) { write(Huilian.doubleTapSpec(false, it)) }
        if (s.customEqBands != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(enabled = enabled, onClick = {
                    write(Huilian.customEqGainSpec(List(s.customEqBands!!) { 0.0 }, 0.0))
                }) { Text(stringResource(R.string.panel_exp_eq_flat)) }
                OutlinedButton(enabled = enabled, onClick = {
                    val gains = List(s.customEqBands!!) { i -> if (i < 2) 4.0 else 0.0 }
                    write(Huilian.customEqGainSpec(gains, -4.0))
                }) { Text(stringResource(R.string.panel_exp_eq_bass)) }
            }
            Text(stringResource(R.string.panel_exp_eq_try_refused),
                style = MaterialTheme.typography.bodySmall)
            // Studio 2.7.0: on by default, the saved curve is added to
            // the maker's factory sound instead of replacing it. Not
            // tested on a real pair upstream yet.
            var buildOnOriginal by remember { mutableStateOf(true) }
            var saveNote by remember { mutableStateOf<String?>(null) }
            val uncheckedText = stringResource(R.string.panel_exp_eq_saved_unchecked)
            ExpToggle(stringResource(R.string.panel_exp_eq_build_original),
                buildOnOriginal, enabled) { buildOnOriginal = it }
            Text(stringResource(R.string.panel_exp_eq_save_note),
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(enabled = enabled, onClick = {
                    run {
                        val r = model.saveHuilianEq(address, confirmation,
                            GraphicEQ.bands(emptyList()), 0.0, buildOnOriginal)
                        saveNote = if (r.checked) null else uncheckedText
                    }
                }) { Text(stringResource(R.string.panel_exp_eq_save_flat)) }
                OutlinedButton(enabled = enabled, onClick = {
                    run {
                        val r = model.saveHuilianEq(address, confirmation,
                            GraphicEQ.bands(listOf(4.0, 4.0, 2.0)), -4.0, buildOnOriginal)
                        saveNote = if (r.checked) null else uncheckedText
                    }
                }) { Text(stringResource(R.string.panel_exp_eq_save_bass)) }
            }
            saveNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        var name by remember(s.bluetoothName) { mutableStateOf(s.bluetoothName ?: "") }
        OutlinedTextField(name, { name = it.take(32) }, Modifier.fillMaxWidth(), singleLine = true,
            enabled = enabled, label = { Text(stringResource(R.string.panel_bt_name)) })
        OutlinedButton(enabled = enabled && name.isNotBlank(), onClick = {
            write(Huilian.bluetoothNameSpec(name))
        }) { Text(stringResource(R.string.panel_rename_earbuds)) }
    }
}

@Composable
fun HrExperimentalPanel(model: AppModel) {
    val settings by model.hrSettings.collectAsStateWithLifecycle()
    val s = settings ?: return
    // Studio 2.5.3 naming (display only; no build follows from it).
    s.displayModelName?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
    if (FirmwareCatalog.makerHasNothing(hrDeviceType = s.hrDeviceType)) {
        Text(stringResource(R.string.panel_maker_no_update),
            style = MaterialTheme.typography.bodySmall)
    }
    ExperimentalGateUi(ExperimentalFamily.HR, s.identity) { confirmation, enabled, run ->
        fun write(vararg specs: HRControls.WriteSpec) = run { model.writeHR(confirmation, specs.toList()) }
        ExpChoiceRow(stringResource(R.string.panel_exp_noise),
            listOf(0 to "ANC", 1 to stringResource(R.string.panel_off),
                2 to stringResource(R.string.panel_exp_transparency),
                3 to stringResource(R.string.panel_exp_adaptive)),
            when (s.noiseMode) {
                CloneNoiseMode.ANC -> 0; CloneNoiseMode.TRANSPARENCY -> 2
                CloneNoiseMode.ADAPTIVE -> 3; else -> 1
            }, enabled) { write(HRControls.noiseSpec(it)) }
        var anc by remember(s.ancStrength) { mutableStateOf((s.ancStrength ?: 80).toFloat()) }
        Text(stringResource(R.string.panel_exp_anc_strength, anc.roundToInt()),
            style = MaterialTheme.typography.bodyMedium)
        Slider(anc, { anc = it }, enabled = enabled, valueRange = 0f..100f,
            onValueChangeFinished = { write(HRControls.ancStrengthSpec(anc.roundToInt())) })
        var trans by remember(s.transparencyStrength) {
            mutableStateOf((s.transparencyStrength ?: 50).toFloat())
        }
        Text(stringResource(R.string.panel_exp_trans_strength, trans.roundToInt()),
            style = MaterialTheme.typography.bodyMedium)
        Slider(trans, { trans = it }, enabled = enabled, valueRange = 0f..100f,
            onValueChangeFinished = { write(HRControls.transparencyStrengthSpec(trans.roundToInt())) })
        ExpChoiceRow(stringResource(R.string.panel_exp_eq_preset),
            (0..5).map { it to it.toString() }, s.eqPreset, enabled) { write(HRControls.eqPresetSpec(it)) }
        ExpToggle(stringResource(R.string.panel_exp_in_ear), s.inEar, enabled) { write(HRControls.inEarSpec(it)) }
        ExpToggle(stringResource(R.string.panel_exp_voice_wake), s.voiceWake, enabled) { write(HRControls.voiceWakeSpec(it)) }
        ExpToggle(stringResource(R.string.panel_exp_game), s.gameMode, enabled) { write(HRControls.gameModeSpec(it)) }
        ExpToggle(stringResource(R.string.panel_ios_popup), s.popup, enabled) { write(HRControls.popupSpec(it)) }
        ExpChoiceRow(stringResource(R.string.panel_exp_key_l),
            listOf(5 to stringResource(R.string.panel_exp_noise), 1 to stringResource(R.string.panel_exp_voice_wake)),
            s.keyLeft, enabled) {
            write(HRControls.keyMappingSpec(it, s.keyRight ?: 5, s.ancCycleMask ?: 7))
        }
        ExpChoiceRow(stringResource(R.string.panel_exp_key_r),
            listOf(5 to stringResource(R.string.panel_exp_noise), 1 to stringResource(R.string.panel_exp_voice_wake)),
            s.keyRight, enabled) {
            write(HRControls.keyMappingSpec(s.keyLeft ?: 5, it, s.ancCycleMask ?: 7))
        }
        var pressL by remember(s.pressLeft) { mutableStateOf((s.pressLeft ?: 50).toFloat()) }
        var pressR by remember(s.pressRight) { mutableStateOf((s.pressRight ?: 50).toFloat()) }
        Text(stringResource(R.string.panel_exp_press, pressL.roundToInt(), pressR.roundToInt()),
            style = MaterialTheme.typography.bodyMedium)
        Slider(pressL, { pressL = it }, enabled = enabled, valueRange = 0f..100f,
            onValueChangeFinished = {
                write(HRControls.pressSensitivitySpec(pressL.roundToInt(), pressR.roundToInt()))
            })
        Slider(pressR, { pressR = it }, enabled = enabled, valueRange = 0f..100f,
            onValueChangeFinished = {
                write(HRControls.pressSensitivitySpec(pressL.roundToInt(), pressR.roundToInt()))
            })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(enabled = enabled, onClick = {
                write(*HRControls.headGestureAcceptSpecs(true).toTypedArray())
            }) { Text(stringResource(R.string.panel_nod_accepts)) }
            OutlinedButton(enabled = enabled, onClick = {
                write(*HRControls.headGestureAcceptSpecs(false).toTypedArray())
            }) { Text(stringResource(R.string.panel_shake_accepts)) }
        }
        var name by remember(s.bluetoothName) { mutableStateOf(s.bluetoothName ?: "") }
        OutlinedTextField(name, { name = it.take(32) }, Modifier.fillMaxWidth(), singleLine = true,
            enabled = enabled, label = { Text(stringResource(R.string.panel_bt_name)) })
        OutlinedButton(enabled = enabled && name.isNotBlank(), onClick = {
            write(HRControls.bluetoothNameSpec(name))
        }) { Text(stringResource(R.string.panel_rename_earbuds)) }
    }
}

@Composable
fun BluetrumExperimentalPanel(model: AppModel, address: String) {
    val settings by model.bluetrumSettings.collectAsStateWithLifecycle()
    val s = settings ?: return
    ExperimentalGateUi(ExperimentalFamily.BLUETRUM, s.identity) { confirmation, enabled, run ->
        fun write(frame: ByteArray) = run { model.writeBluetrum(address, confirmation, frame) }
        Text(stringResource(R.string.panel_exp_bluetrum_ram), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        ExpChoiceRow(stringResource(R.string.panel_exp_noise),
            listOf(0 to stringResource(R.string.panel_off), 1 to "ANC",
                2 to stringResource(R.string.panel_exp_transparency)),
            null, enabled) {
            write(BluetrumControls.ancFrame(
                when (it) { 1 -> CloneNoiseMode.ANC; 2 -> CloneNoiseMode.TRANSPARENCY; else -> CloneNoiseMode.OFF }))
        }
        val caps = s.eqCaps
        if (caps != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(enabled = enabled, onClick = {
                    val bands = listOf(60.0, 230.0, 910.0, 3600.0, 14000.0)
                        .map { PEQBand(it, 0.0, 0.8) }
                    write(BluetrumControls.eqFrame(bands, caps.protocolVersion, caps.maxBands, 0.0))
                }) { Text(stringResource(R.string.panel_exp_eq_flat)) }
                OutlinedButton(enabled = enabled, onClick = {
                    val bands = listOf(
                        PEQBand(60.0, 5.0, 0.8), PEQBand(230.0, 3.0, 0.8),
                        PEQBand(910.0, 0.0, 0.8), PEQBand(3600.0, 0.0, 0.8),
                        PEQBand(14000.0, 2.0, 0.8))
                    write(BluetrumControls.eqFrame(bands, caps.protocolVersion, caps.maxBands))
                }) { Text(stringResource(R.string.panel_exp_eq_bass)) }
            }
        }
        val aec = s.aec
        if (aec != null) {
            var analog by remember(aec.micAnalogGain) { mutableStateOf(aec.micAnalogGain.toFloat()) }
            var digital by remember(aec.micDigitalGain) { mutableStateOf(aec.micDigitalGain.toFloat()) }
            Text(stringResource(R.string.panel_exp_aec, analog.roundToInt(), digital.roundToInt()),
                style = MaterialTheme.typography.bodyMedium)
            Slider(analog, { analog = it }, enabled = enabled, valueRange = 0f..31f)
            Slider(digital, { digital = it }, enabled = enabled, valueRange = 0f..63f)
            OutlinedButton(enabled = enabled, onClick = {
                write(BluetrumControls.aecFrame(aec.copy(
                    micAnalogGain = analog.roundToInt(), micDigitalGain = digital.roundToInt())))
            }) { Text(stringResource(R.string.panel_exp_apply)) }
        }
    }
}

/**
 * Experimental Max V3 TB slot save + Bass Fix (Sound tab). Shown only when the Max V3 TB is the picked model with
 * its live EQ unlocked, or while a backup waits to be restored. Saving overwrites headphone slot 1 or 2 after an
 * exact backup (group list, coefficients, previous selection) that Restore writes back byte for byte; the
 * session re-checks the old layout (`0xF233` → `0xF234`) before any write. Not verified on real Max hardware.
 */
@Composable
fun MaxHeadphoneExperimentalPanel(model: AppModel) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val cloneModels by model.cloneModels.collectAsStateWithLifecycle()
    val custom by model.customEQs.collectAsStateWithLifecycle()
    val active by model.activeCustomID.collectAsStateWithLifecycle()
    val backup by model.maxSlotBackup.collectAsStateWithLifecycle()
    val pendingSlot by model.pendingSlot.collectAsStateWithLifecycle()
    val stockCurves by model.stockCurves.collectAsStateWithLifecycle()
    // Recomputed when the picked model or the connection changes.
    val identity = model.maxSlotIdentity(buds).also { cloneModels }
    if (identity == null && backup == null) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Headphones, contentDescription = null, modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.error)
            Text(stringResource(R.string.panel_max_slot_title),
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
        }
        ExperimentalGateUi(ExperimentalFamily.MAX, identity ?: backup?.identity) { confirmation, enabled, run ->
            var slot by remember { mutableStateOf(0) }
            var eqId by remember(custom, active) {
                mutableStateOf(active?.takeIf { id -> custom.any { it.id == id } } ?: custom.firstOrNull()?.id)
            }
            val canSave = enabled && identity != null && pendingSlot == null
            Text(stringResource(R.string.panel_max_slot_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            ExpChoiceRow(
                stringResource(R.string.panel_max_slot_pick),
                listOf(0 to stringResource(R.string.panel_max_slot_n, 1),
                    1 to stringResource(R.string.panel_max_slot_n, 2)),
                slot, canSave,
            ) { slot = it }
            if (custom.isEmpty()) {
                Text(stringResource(R.string.panel_max_slot_no_eq),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(stringResource(R.string.panel_max_slot_eq),
                    style = MaterialTheme.typography.bodyMedium)
                custom.forEach { eq ->
                    OutlinedButton(
                        enabled = canSave && eq.id != eqId,
                        onClick = { eqId = eq.id },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (eq.id == eqId) "● ${eq.name}" else eq.name, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedButton(
                    enabled = canSave && eqId != null,
                    onClick = { eqId?.let { id -> run { model.saveEqToMaxSlot(id, slot, confirmation) } } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.panel_max_slot_save, slot + 1)) }
            }
            Text(stringResource(R.string.panel_max_bass_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Clean Bass saves over the factory tuning playing now (not the EQ picked above), so the
            // no-reduction note and the button follow that tuning: no playing preset / unread tuning /
            // no bass boost to reduce means no save is offered. Gains and gate stay as they were;
            // the exact upstream live Clean Bass is not this slot curve (see desc: gains unverified).
            val bassBase = buds.eqPreset?.let { stockCurves[it] }
            val bassNeedsReduction = remember(bassBase) {
                bassBase?.peakingEstimate?.let { OldLayoutSlots.cleanBassNeedsReduction(it) } == true
            }
            if (bassBase != null && !bassNeedsReduction) {
                Text(stringResource(R.string.panel_max_bass_no_reduction),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(
                enabled = canSave && bassNeedsReduction,
                onClick = { run { model.saveCleanBassToMaxSlot(slot, confirmation) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.panel_max_bass_save, slot + 1)) }
            backup?.let { b ->
                Text(stringResource(R.string.panel_max_backup_info, b.slot + 1),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(
                    enabled = enabled && pendingSlot == null,
                    onClick = { run { model.restoreMaxSlotBackup(confirmation) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.panel_max_backup_restore, b.slot + 1)) }
            }
        }
    }
}
