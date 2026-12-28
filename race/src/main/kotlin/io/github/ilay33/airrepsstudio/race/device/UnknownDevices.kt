package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.Bes
import io.github.ilay33.airrepsstudio.race.protocol.Huilian

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Earbuds without the Airoha RACE channel (e.g. other chips in AirPods clones): what the system knows about them,
 * collected read only, so support for them can be judged later. Holds no commands. Part of the diagnostics JSON
 * (`unknownDevices`); mirror of RaceKit's `UnknownDevicesReport` (shared/fixtures/diagnose-unknown-devices.json).
 */
data class UnknownDevicesReport(
    /** How the devices were found: `connected`, `scan` (Apple) or `bonded` (Android). */
    val methods: List<String>,
    val devices: List<UnknownDevice>,
    /** Optional, typed by the user: model name, where bought. */
    val earbuds: String? = null,
    /** The user's answer to "Are these AirPods-style earbuds?" (`yes`, `unsure`; a `no` opens no issue). */
    val clone: String? = null,
) {
    /** The earbuds the report is about: no Airoha RACE channel. */
    val unknownDevices: List<UnknownDevice> get() = devices.filter { !it.race }

    /** Known/supported earbuds (they offer RACE), kept apart from [unknownDevices] in the UI and the report. */
    val knownDevices: List<UnknownDevice> get() = devices.filter { it.race }

    fun json(): JsonObject = buildJsonObject {
        // Sorted keys like RaceKit's encoder. Known/supported devices go under their own key (FlyEQ 0.9.20),
        // so `devices` is only the unknown earbuds the report is about; omitted when there are none.
        clone?.let { put("clone", it) }
        putJsonArray("devices") { unknownDevices.forEach { add(it.json()) } }
        earbuds?.let { put("earbuds", it) }
        if (knownDevices.isNotEmpty()) putJsonArray("knownDevices") { knownDevices.forEach { add(it.json()) } }
        putJsonArray("methods") { methods.forEach { add(JsonPrimitive(it)) } }
    }

    /** The user's answer to "Are these AirPods-style earbuds?" before a report can become an issue. */
    enum class CloneAnswer(val key: String) { YES("yes"), NO("no"), UNSURE("unsure") }

    /**
     * Whether the report may be opened as a GitHub issue. FlyEQ is made for AirPods-style clones with an Airoha chip;
     * reports about brand headphones with other chips (issues #3, #4, #7, #8) can't lead to support. Saving the file
     * stays possible in every case. Mirror of RaceKit's `UnknownDevicesReport.Gate`.
     */
    sealed interface Gate {
        data object Open : Gate
        /** Every device in question has a chip FlyEQ will never control, e.g. `qualcomm`. */
        data class OtherChip(val chip: String) : Gate
        /** The user said these are not AirPods-style earbuds. */
        data object NotAClone : Gate
        /** An issue was already opened for these devices on this phone. */
        data object AlreadyReported : Gate
    }

    companion object {
        /** The devices the report is about: those without RACE, the connected ones if there are any. */
        fun focus(devices: List<UnknownDevice>): List<UnknownDevice> {
            val candidates = devices.filter { !it.race }
            val connected = candidates.filter { it.connected == true }
            return connected.ifEmpty { candidates }
        }

        /** Keys that mark the focus devices as reported: their names, trimmed and lowercased. */
        fun reportKeys(devices: List<UnknownDevice>): List<String> =
            focus(devices).mapNotNull { it.name?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }.distinct()

        /** [clone] null = not answered yet; the issue button stays disabled until then, but the gate is still open. */
        fun gate(devices: List<UnknownDevice>, clone: CloneAnswer?, reported: Set<String>): Gate {
            val focus = focus(devices)
            val chip = focus.firstOrNull()?.guess
            if (chip != null && chip in UnknownDevice.FOREIGN_CHIPS && focus.all { it.guess == chip }) return Gate.OtherChip(chip)
            if (clone == CloneAnswer.NO) return Gate.NotAClone
            val keys = reportKeys(devices)
            if (keys.isNotEmpty() && keys.all { it in reported }) return Gate.AlreadyReported
            return Gate.Open
        }
    }
}

/**
 * One device. Android fills [deviceClass], [type] and [uuids] (SDP cache of the system); iOS/macOS fill [services]
 * (GATT), [deviceInfo] and the advertisement fields. No addresses or identifiers.
 */
data class UnknownDevice(
    val name: String?,
    /** `connected`, `scan` or `bonded`. */
    val source: String,
    val connected: Boolean? = null,
    /** The device offers the Airoha RACE service (GATT) or SPP UUID. */
    val race: Boolean = false,
    /** Bluetooth class of device as hex, e.g. `0x240404`. */
    val deviceClass: String? = null,
    /** `classic`, `le`, `dual` or `unknown`. */
    val type: String? = null,
    val uuids: List<String>? = null,
    val services: List<GattService>? = null,
    val deviceInfo: Map<String, String>? = null,
    val manufacturerData: String? = null,
    val rssi: Int? = null,
    val error: String? = null,
    /** Chip family guessed without sending anything, e.g. `huilian`. */
    val guess: String? = null,
    /** Harmless read test (Huilian `C0` reads): command → answer hex, or "no answer". */
    val probe: Map<String, String>? = null,
    /**
     * Which read test [probe] came from: `huilian`, `bes`, `bluetrum` or `hr` (FlyEQ 0.9.20 report kinds).
     * Null when the caller did not record it; [json] then derives it from the probe keys and [guess].
     */
    val probeKind: String? = null,
) {
    fun json(): JsonObject = buildJsonObject {
        // Sorted keys like RaceKit's encoder.
        connected?.let { put("connected", it) }
        deviceClass?.let { put("deviceClass", it) }
        deviceInfo?.let { info -> putJsonObject("deviceInfo") { info.toSortedMap().forEach { (k, v) -> put(k, v) } } }
        error?.let { put("error", it) }
        guess?.let { put("guess", it) }
        manufacturerData?.let { put("manufacturerData", it) }
        probe?.let { p -> putJsonObject("probe") { p.toSortedMap().forEach { (k, v) -> put(k, v) } } }
        (probeKind ?: deriveProbeKind(probe, guess))?.let { put("probeKind", it) }
        put("race", race)
        // Studio 2.1.4: which kind of row was picked, never its name — a custom
        // Bluetooth name is the owner's, and the kind tells a wrong pick from
        // earbuds that would not connect.
        put("rowKind", pickedRowKind(name))
        rssi?.let { put("rssi", it) }
        services?.let { list -> putJsonArray("services") { list.forEach { add(it.json()) } } }
        put("source", source)
        type?.let { put("type", it) }
        uuids?.let { list -> putJsonArray("uuids") { list.forEach { add(JsonPrimitive(it)) } } }
    }

    companion object {
        /**
         * Which read test a [probe] map came from, from its keys (and the [guess] the report builder set after
         * a BES/Bluetrum probe), for reports built before [probeKind] was recorded: Huilian keys are
         * `C0 <cmd> <label>`, BES keys are `<label> [<frame hex>]` (or `GATT` when it could not connect),
         * Bluetrum keys start with one of its ASCII queries, HR with `AT+CB`. A bare `SPP` failure is only
         * Huilian when the SDP guess says so; otherwise the family stays unknown rather than guessed.
         */
        fun deriveProbeKind(probe: Map<String, String>?, guess: String?): String? {
            val keys = probe?.keys.orEmpty()
            if (keys.isEmpty()) return null
            return when {
                keys.any { it.startsWith("C0 ") } -> "huilian"
                keys.any { it.startsWith("AT+CB") } -> "hr"
                "GATT" in keys || guess == "bes" -> "bes"
                keys.any { k -> BLUETRUM_QUERIES.any { k.startsWith(it) } } || guess == "xiaobai" -> "bluetrum"
                guess == "huilian" -> "huilian"
                else -> null
            }
        }

        private val BLUETRUM_QUERIES = listOf("EQ?#", "ANC?", "DR?#", "aec?")

        /**
         * What kind of row was picked, without the name itself (Studio 2.1.4
         * `pickedDeviceNote`): `airpods-like`, `other-name` or `no-name`.
         * Safe for reports; the name itself never goes in.
         */
        fun pickedRowKind(name: String?): String = when {
            name.isNullOrBlank() -> "no-name"
            name.trim().startsWith("airpods", ignoreCase = true) -> "airpods-like"
            else -> "other-name"
        }

        /** Own service of the XiaoBai earbuds (Jenny Pro 3 SE, issue #6): no RACE, no companion app, not supported. */
        const val XIAOBAI_SERVICE = "4715650b-5e9d-4ac2-b898-a4fc0aa5df78"

        /**
         * Qualcomm (formerly CSR) UUIDs all end in this base, e.g. the GAIA control service `00001100-d102-…` and the
         * `eb04…eb07` services of the SOUNDPEATS H3 (issues #3, #4). Airoha clones don't have them.
         */
        const val QUALCOMM_BASE = "-d102-11e1-9b23-00025b00a5a5"

        /** Chip families FlyEQ will never control: a report about them opens no issue. */
        val FOREIGN_CHIPS: Set<String> = setOf("qualcomm")

        /** Airoha RACE GATT service and Airoha SPP UUID, normalized. */
        val raceUUIDs: Set<String> = setOf(
            normalizedUUID("5052494D-2DAB-0341-6972-6F6861424C45"),
            normalizedUUID("00000000-0000-0000-0099-AABBCCDDEEFF"),
        )

        /** Lowercase 128-bit form; 16- and 32-bit short forms are expanded with the Bluetooth base UUID. */
        fun normalizedUUID(s: String): String {
            val lower = s.lowercase()
            return when (lower.length) {
                4 -> "0000$lower-0000-1000-8000-00805f9b34fb"
                8 -> "$lower-0000-1000-8000-00805f9b34fb"
                else -> lower
            }
        }

        /** Major device class Audio/Video (headphones, headsets, speakers). */
        private const val MAJOR_AUDIO_VIDEO = 0x0400

        /**
         * Whether a paired device belongs in the report: connected for audio right now, an audio device by its class,
         * or one whose class the system does not know. Keyboards, phones and watches stay out.
         */
        fun isAudioCandidate(deviceClass: Int?, connected: Boolean): Boolean =
            connected || deviceClass == null || deviceClass and 0x1F00 == MAJOR_AUDIO_VIDEO

        /**
         * An Android device from what the system has cached: [type] is `BluetoothDevice.getType()` (0 unknown,
         * 1 classic, 2 LE, 3 dual), [uuids] the cached SDP UUIDs (null when the system never queried them).
         */
        fun fromAndroid(name: String?, connected: Boolean, deviceClass: Int?, type: Int, uuids: List<String>?): UnknownDevice {
            val normalized = uuids?.map(::normalizedUUID)
            return UnknownDevice(
                name = name,
                source = "bonded",
                connected = connected,
                race = normalized?.any { it in raceUUIDs } == true,
                deviceClass = deviceClass?.let { "0x%06X".format(it) },
                type = when (type) {
                    1 -> "classic"
                    2 -> "le"
                    3 -> "dual"
                    else -> "unknown"
                },
                uuids = normalized,
                guess = when {
                    Bes.looksLikeBesName(name) -> "bes"
                    normalized?.contains(Bes.SERVICE_UUID.lowercase()) == true -> "bes"
                    Huilian.looksLikeHuilian(normalized) -> "huilian"
                    normalized?.contains(XIAOBAI_SERVICE) == true -> "xiaobai"
                    normalized?.any { it.endsWith(QUALCOMM_BASE) } == true -> "qualcomm"
                    else -> null
                },
            )
        }
    }
}

data class GattService(val uuid: String, val primary: Boolean, val characteristics: List<GattCharacteristic>) {
    fun json(): JsonObject = buildJsonObject {
        putJsonArray("characteristics") { characteristics.forEach { add(it.json()) } }
        put("primary", primary)
        put("uuid", uuid)
    }
}

data class GattCharacteristic(val uuid: String, val properties: List<String>) {
    fun json(): JsonObject = buildJsonObject {
        putJsonArray("properties") { properties.forEach { add(JsonPrimitive(it)) } }
        put("uuid", uuid)
    }
}
