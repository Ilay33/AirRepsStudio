package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.device.CloneModel
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import io.github.ilay33.airrepsstudio.race.protocol.Battery
import io.github.ilay33.airrepsstudio.race.protocol.Level
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupGuideTest {
    private fun input(
        model: CloneModel? = CloneModels.model("tb-pro2-v5.3"),
        extra: List<ExtraSetting.Reading>? = null,
        link: SetupGuide.LinkState = SetupGuide.LinkState.READY,
        ready: Boolean = true,
        battery: Battery? = Battery(Level(80, false), Level(70, false), Level(90, false), lidOpen = true),
        profile: Boolean = true,
        newEarbuds: Boolean = false,
    ) = SetupGuide.Input(model, extra, link, ready, battery, profile, newEarbuds)

    private fun cap(i: SetupGuide.Input, id: SetupGuide.CapabilityId) =
        SetupGuide.capabilities(i).first { it.id == id }

    private fun step(i: SetupGuide.Input, id: SetupGuide.StepId) =
        SetupGuide.steps(i).first { it.id == id }

    @Test fun proModelCapabilities() {
        val i = input()
        val listening = cap(i, SetupGuide.CapabilityId.LISTENING_MODES)
        assertEquals(SetupGuide.CapabilityState.SUPPORTED, listening.state)
        assertEquals(NoiseControl.entries.size, listening.modes)
        assertEquals(SetupGuide.CapabilityState.SUPPORTED, cap(i, SetupGuide.CapabilityId.HEAD_TRACKING).state)
        assertEquals(SetupGuide.CapabilityState.SUPPORTED, cap(i, SetupGuide.CapabilityId.GESTURES).state)
        assertEquals(SetupGuide.CapabilityState.SUPPORTED, cap(i, SetupGuide.CapabilityId.CUSTOM_EQ).state)
        assertEquals(SetupGuide.CapabilityState.SUPPORTED, cap(i, SetupGuide.CapabilityId.FIRMWARE_FLASHING).state)
        // No per-model data: never promised.
        assertEquals(SetupGuide.CapabilityState.UNKNOWN, cap(i, SetupGuide.CapabilityId.FIND_MY).state)
        // Settings not read yet.
        assertEquals(SetupGuide.CapabilityState.UNKNOWN, cap(i, SetupGuide.CapabilityId.IOS_POPUP).state)
        assertEquals(SetupGuide.CapabilityState.UNKNOWN, cap(i, SetupGuide.CapabilityId.MULTIPOINT).state)
    }

    @Test fun maxHeadTrackingExcludedByOptionsAndModesCounted() {
        val i = input(model = CloneModels.model("tb-max-v3"))
        assertEquals(SetupGuide.CapabilityState.NOT_LISTED, cap(i, SetupGuide.CapabilityId.HEAD_TRACKING).state)
        assertEquals(3, cap(i, SetupGuide.CapabilityId.LISTENING_MODES).modes)
        // Headphones have no case lid to check.
        assertEquals(SetupGuide.StepState.UNKNOWN, step(i, SetupGuide.StepId.CASE_OPEN).state)
    }

    @Test fun modelWithoutAncIsNotListedAndUnknownModelIsUnknown() {
        val noAnc = input(model = CloneModels.model("tb-4-v2"))
        assertEquals(SetupGuide.CapabilityState.NOT_LISTED, cap(noAnc, SetupGuide.CapabilityId.LISTENING_MODES).state)
        assertEquals(SetupGuide.CapabilityState.SUPPORTED, cap(noAnc, SetupGuide.CapabilityId.EQ).state)
        val unknown = input(model = CloneModels.model("huilian-pro2-v5.3"))
        assertEquals(SetupGuide.CapabilityState.UNKNOWN, cap(unknown, SetupGuide.CapabilityId.EQ).state)
        assertEquals(SetupGuide.CapabilityState.UNKNOWN, cap(unknown, SetupGuide.CapabilityId.FIRMWARE_FLASHING).state)
        val none = input(model = null)
        assertEquals(SetupGuide.CapabilityState.UNKNOWN, cap(none, SetupGuide.CapabilityId.GESTURES).state)
    }

    @Test fun extraSettingsReportedVsAbsent() {
        val readings = listOf(
            ExtraSetting.Reading(ExtraSetting.CONNECTION_POPUP, ExtraSetting.Value.On),
            ExtraSetting.Reading(ExtraSetting.MULTIPOINT, ExtraSetting.Value.Off),
        )
        val i = input(extra = readings)
        val popup = cap(i, SetupGuide.CapabilityId.IOS_POPUP)
        assertEquals(SetupGuide.CapabilityState.SUPPORTED, popup.state)
        assertEquals(true, popup.on)
        assertEquals(false, cap(i, SetupGuide.CapabilityId.MULTIPOINT).on)
        val absent = input(extra = emptyList())
        assertEquals(SetupGuide.CapabilityState.NOT_LISTED, cap(absent, SetupGuide.CapabilityId.MULTIPOINT).state)
    }

    @Test fun stepsFromExistingState() {
        val done = input()
        SetupGuide.StepId.entries.forEach {
            assertEquals(it.name, SetupGuide.StepState.DONE, step(done, it).state)
        }
        val noPermission = input(link = SetupGuide.LinkState.NO_PERMISSION, ready = false, battery = null, profile = false)
        assertEquals(SetupGuide.StepState.TODO, step(noPermission, SetupGuide.StepId.PERMISSIONS).state)
        assertEquals(SetupGuide.StepState.TODO, step(noPermission, SetupGuide.StepId.PAIRING).state)
        assertEquals(SetupGuide.StepState.UNKNOWN, step(noPermission, SetupGuide.StepId.BATTERY).state)
        assertEquals(SetupGuide.StepState.UNKNOWN, step(noPermission, SetupGuide.StepId.PROFILE).state)
        val waiting = input(profile = false, newEarbuds = true,
            battery = Battery(Level(80, false), Level(70, false), Level(90, false), lidOpen = false))
        assertEquals(SetupGuide.StepState.TODO, step(waiting, SetupGuide.StepId.PROFILE).state)
        assertEquals(SetupGuide.StepState.TODO, step(waiting, SetupGuide.StepId.CASE_OPEN).state)
    }
}
