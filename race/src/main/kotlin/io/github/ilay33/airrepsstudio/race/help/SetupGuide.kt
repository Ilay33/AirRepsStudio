package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.device.CloneModel
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import io.github.ilay33.airrepsstudio.race.protocol.Battery
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl

/**
 * Setup guide data (additive, read-only): what the connected/selected model
 * is known to support, and which setup steps the app can already see as
 * done. Derived only from [CloneModels] feature data, the settings the buds
 * already reported ([ExtraSetting.read]) and existing app state passed in.
 * Nothing here writes to the earbuds, and "unknown" is used wherever the
 * existing data does not actually say — no capability is invented.
 */
object SetupGuide {
    enum class CapabilityState { SUPPORTED, NOT_LISTED, UNKNOWN }
    enum class StepState { DONE, TODO, UNKNOWN }
    enum class LinkState { READY, CONNECTING, SEARCHING, NO_PERMISSION, BLUETOOTH_OFF, OTHER }

    enum class CapabilityId {
        LISTENING_MODES, HEAD_TRACKING, GESTURES, EQ, CUSTOM_EQ, ANC_BALANCE,
        FIRMWARE_FLASHING, FIND_MY, IOS_POPUP, MULTIPOINT,
    }

    enum class StepId { PERMISSIONS, PAIRING, PROFILE, MODEL, BATTERY, CASE_OPEN }

    /** [modes] = listening-mode count when known; [on] = current on/off when the buds reported it. */
    data class Capability(
        val id: CapabilityId,
        val state: CapabilityState,
        val modes: Int? = null,
        val on: Boolean? = null,
    )

    data class Step(val id: StepId, val state: StepState)

    data class Input(
        val model: CloneModel?,
        /** Settings the buds reported, or null when they have not been read on this connection. */
        val extraSettings: List<ExtraSetting.Reading>?,
        val link: LinkState,
        val budsReady: Boolean,
        val battery: Battery?,
        val hasConnectedProfile: Boolean,
        val hasNewEarbuds: Boolean,
    )

    fun capabilities(input: Input): List<Capability> {
        val m = input.model
        fun feature(key: String): CapabilityState = when {
            m == null || m.features.isEmpty() -> CapabilityState.UNKNOWN
            key in m.features -> CapabilityState.SUPPORTED
            else -> CapabilityState.NOT_LISTED
        }
        fun extra(setting: ExtraSetting): Capability {
            val id = when (setting) {
                ExtraSetting.CONNECTION_POPUP -> CapabilityId.IOS_POPUP
                else -> CapabilityId.MULTIPOINT
            }
            val readings = input.extraSettings ?: return Capability(id, CapabilityState.UNKNOWN)
            val reading = readings.firstOrNull { it.setting == setting }
                ?: return Capability(id, CapabilityState.NOT_LISTED)
            return Capability(id, CapabilityState.SUPPORTED, on = reading.value == ExtraSetting.Value.On)
        }
        val listening = feature(CloneModels.F.anc)
        // The Max V3 TB lists head tracking in the community table, but its
        // Flycc options exclude it (the bytes mean something unknown there),
        // so the options list wins over the feature list.
        val headTracking = when {
            m?.options != null && BudsOption.HEAD_TRACKING !in m.options -> CapabilityState.NOT_LISTED
            else -> feature(CloneModels.F.headTracking)
        }
        val gestures = when {
            m == null || m.features.isEmpty() -> CapabilityState.UNKNOWN
            CloneModels.F.touch in m.features || CloneModels.F.pressureSensitivity in m.features ->
                CapabilityState.SUPPORTED
            else -> CapabilityState.NOT_LISTED
        }
        // Flashing is only claimed where the app has a safeguarded target:
        // a TigerBuilder model with a known firmware project. HR/Huilian/
        // Jenny packages exist in the catalog, but flashing support there
        // is experimental, so it stays unknown rather than promised.
        val firmware = when {
            m != null && m.builder == "TigerBuilder" && m.firmwareProjects.isNotEmpty() ->
                CapabilityState.SUPPORTED
            else -> CapabilityState.UNKNOWN
        }
        return listOf(
            Capability(CapabilityId.LISTENING_MODES, listening,
                modes = if (listening == CapabilityState.SUPPORTED) m?.noiseModes?.size ?: NoiseControl.entries.size else null),
            Capability(CapabilityId.HEAD_TRACKING, headTracking),
            Capability(CapabilityId.GESTURES, gestures),
            Capability(CapabilityId.EQ, feature(CloneModels.F.eq)),
            Capability(CapabilityId.CUSTOM_EQ, feature(CloneModels.F.customEQ)),
            Capability(CapabilityId.ANC_BALANCE, feature(CloneModels.F.ancBalance)),
            Capability(CapabilityId.FIRMWARE_FLASHING, firmware),
            // No per-model Find My data exists in CloneModels; the app offers
            // it generally, so per model this is honestly unknown.
            Capability(CapabilityId.FIND_MY, CapabilityState.UNKNOWN),
            extra(ExtraSetting.CONNECTION_POPUP),
            extra(ExtraSetting.MULTIPOINT),
        )
    }

    fun steps(input: Input): List<Step> {
        val permissions = when (input.link) {
            LinkState.NO_PERMISSION -> StepState.TODO
            LinkState.READY, LinkState.CONNECTING, LinkState.SEARCHING -> StepState.DONE
            else -> StepState.UNKNOWN
        }
        val pairing = when {
            input.budsReady || input.link == LinkState.READY -> StepState.DONE
            input.link == LinkState.NO_PERMISSION || input.link == LinkState.BLUETOOTH_OFF -> StepState.TODO
            else -> StepState.UNKNOWN
        }
        val profile = when {
            input.hasConnectedProfile -> StepState.DONE
            input.hasNewEarbuds -> StepState.TODO
            else -> StepState.UNKNOWN
        }
        val model = when {
            input.model != null -> StepState.DONE
            input.budsReady -> StepState.TODO
            else -> StepState.UNKNOWN
        }
        val battery = when {
            input.battery != null -> StepState.DONE
            input.budsReady -> StepState.TODO
            else -> StepState.UNKNOWN
        }
        val caseBattery = input.battery
        val caseOpen = when {
            input.model?.headphones == true || caseBattery == null -> StepState.UNKNOWN
            caseBattery.lidOpen -> StepState.DONE
            else -> StepState.TODO
        }
        return listOf(
            Step(StepId.PERMISSIONS, permissions),
            Step(StepId.PAIRING, pairing),
            Step(StepId.PROFILE, profile),
            Step(StepId.MODEL, model),
            Step(StepId.BATTERY, battery),
            Step(StepId.CASE_OPEN, caseOpen),
        )
    }
}
