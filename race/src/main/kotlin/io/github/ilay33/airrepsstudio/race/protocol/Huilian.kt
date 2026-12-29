package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.device.UnknownDevice

/**
 * Huilian earbuds (StarFun app, no RACE): recognition from the system's SDP cache and a harmless read test.
 * Facts from OpenHuilian (github.com/spacedouut/OpenHuilian, checked there on an H3Pro Max3), never tested by us on
 * real hardware. Confirmed by the StarFun APK (SDK `com.sjbt`: SPP via UUID 0x1101, 3 s per command). Details and the
 * commands that must never be sent: docs/protocol.md → "Huilian earbuds".
 *
 * Frames: request `C0 <cmd>`, reply `C0 <cmd> <len> <payload>`. Only reads, only the four in [probeReads]. StarFun
 * sends a handshake (`C0 01`) first; we do not, so "no answer" is a possible result.
 */
object Huilian {
    /** Serial Port Profile: Huilian buds publish their command channel (`SL_SPP`, RFCOMM 3) under it. */
    const val SPP_UUID = "00001101-0000-1000-8000-00805f9b34fb"
    /** Apple Accessory Protocol server, which the Huilian firmware publishes for its AirPods emulation. */
    const val AAP_UUID = "74ec2172-0bad-4d01-8f77-997b2be0722a"

    /** The harmless read test: model, firmware, battery, ANC mode. Nothing else is ever sent. */
    /** Per command, as StarFun waits. */
    const val TIMEOUT_MS = 3_000L

    val probeReads: List<Pair<Int, String>> = listOf(
        0x03 to "Model",
        0x05 to "Firmware",
        0x09 to "Battery",
        0x59 to "ANC mode",
    )

    /** Audio device with SPP but without the Airoha channel: the read test may be offered. */
    fun canProbe(uuids: List<String>?): Boolean {
        val set = uuids?.map(UnknownDevice::normalizedUUID)?.toSet() ?: return false
        return SPP_UUID in set && set.none { it in UnknownDevice.raceUUIDs }
    }

    /** SPP plus the AirPods emulation and no Airoha channel: very likely Huilian. */
    fun looksLikeHuilian(uuids: List<String>?): Boolean =
        canProbe(uuids) && uuids!!.any { UnknownDevice.normalizedUUID(it) == AAP_UUID }

    fun readFrame(cmd: Int): ByteArray = byteArrayOf(0xC0.toByte(), cmd.toByte())

    /**
     * Extended read-only probe (AirReps Studio v1.19.0 `huilian.ts` handshakeAndRead):
     * product, capabilities and every setting the experimental controls can change, so a
     * write always has a read-before value. Serial (`C0 51`) and MAC (`C0 06`) are
     * deliberately never read.
     */
    val extendedReads: List<Pair<Int, String>> = listOf(
        0x04 to "Product", 0x08 to "Product type", 0x0C to "ANC capability",
        0x0D to "Spatial capability", 0x17 to "EQ capability", 0x50 to "Popup",
        0x52 to "Voice wake", 0x54 to "Bluetooth name", 0x55 to "In-ear detection",
        0x56 to "Audio preset", 0x57 to "Game mode", 0x58 to "Spatial mode",
        0x5A to "Long press L", 0x5B to "Long press R", 0x5C to "Double tap L",
        0x5D to "Double tap R", 0x75 to "Personalized volume",
        0x76 to "Conversation awareness", 0x77 to "Loud sound reduction",
        0x90 to "EQ presets", 0x92 to "Custom EQ capability",
    )

    /** All read-only probe commands (basic + extended). */
    val allProbeReads: List<Pair<Int, String>> = probeReads + extendedReads

    /** Read-only allowlist: exactly `C0 <one of allProbeReads>`, no payload. Writes never pass here. */
    object Guard {
        private val allowed = allProbeReads.map { it.first }.toSet()
        fun check(frame: ByteArray): Boolean =
            frame.size == 2 && frame[0] == 0xC0.toByte() && (frame[1].toInt() and 0xFF) in allowed
    }

    /**
     * Exact-shape allowlist for experimental writes + the StarFun auth handshake that must
     * precede them (Studio `huilian.ts`). Only the frames [writeSpec]/[handshakeFrames]
     * build, with values in the documented sets. Flash/OTA/serial/address commands
     * (`C0 83`, `C0 61`, `C0 63`, hearing `C0 72` write) are absent: still blocked.
     * Custom-EQ file save (`C0 A4`, Studio 2.1.3) passes only via
     * [HuilianEq.guardCheck] exact chunk shape, in the save sequence.
     */
    object WriteGuard {
        // cmd -> allowed single payload byte values (frame C0 <cmd> 01 <value>)
        private val switches: Map<Int, Set<Int>> = mapOf(
            0x60 to setOf(1, 2),          // popup on/off (off is 2, Studio setPopup)
            0x62 to setOf(0, 1),          // voice wake
            0x65 to setOf(0, 1),          // in-ear
            0x66 to setOf(1, 2, 3, 4),    // audio preset
            0x67 to setOf(0, 1),          // game mode
            0x68 to setOf(0, 1, 2),       // spatial off/fixed/head-tracked
            0x69 to setOf(0, 1, 2, 3),    // noise wind/ANC/transparency/adaptive
            0x6A to setOf(1, 2, 3), 0x6B to setOf(1, 2, 3),       // long press L/R
            0x6C to setOf(1, 2, 3, 4, 5), 0x6D to setOf(1, 2, 3, 4, 5), // double tap L/R
            0x85 to setOf(0, 1), 0x86 to setOf(0, 1), 0x87 to setOf(0, 1),
        )
        private val eqPresetIds = (0..19).toSet() + 170

        fun check(frame: ByteArray): Boolean {
            if (frame.size < 3 || frame[0] != 0xC0.toByte()) return false
            val cmd = frame[1].toInt() and 0xFF
            val len = frame[2].toInt() and 0xFF
            if (frame.size != 3 + len) return false
            return when {
                // Auth handshake: C0 01 3D + 61 printable, C0 02 3D + 61 bytes.
                cmd == 0x01 -> len == 0x3D && frame.drop(3).all { (it.toInt() and 0xFF) in 0x30..0x7A }
                cmd == 0x02 -> len == 0x3D
                cmd in switches -> len == 1 && (frame[3].toInt() and 0xFF) in switches.getValue(cmd)
                cmd == 0x64 -> len in 1..32 && frame.drop(3).all { (it.toInt() and 0xFF) >= 0x20 }
                cmd == 0xA0 -> len == 1 && (frame[3].toInt() and 0xFF) in eqPresetIds
                // Live custom-EQ gain/pre-gain records (C0 A3): 8-byte records
                // [00][type][idx][00][float32 LE], type gain(2)/input-volume(221) only,
                // idx 0..11, value finite in -12..+12 dB. RAM-only, never flash save.
                cmd == 0xA3 -> len in 8..120 && len % 8 == 0 && (0 until len / 8).all { i ->
                    val o = 3 + i * 8
                    val type = frame[o + 1].toInt() and 0xFF
                    val idx = frame[o + 2].toInt() and 0xFF
                    val v = java.lang.Float.intBitsToFloat(
                        (frame[o + 4].toInt() and 0xFF) or ((frame[o + 5].toInt() and 0xFF) shl 8) or
                            ((frame[o + 6].toInt() and 0xFF) shl 16) or ((frame[o + 7].toInt() and 0xFF) shl 24))
                    frame[o].toInt() == 0 && frame[o + 3].toInt() == 0 &&
                        type in setOf(2, 221) && idx in 0..13 && v.isFinite() && v in -12f..12f
                }
                else -> false
            }
        }
    }

    /** One experimental write: frame, the read that verifies it, and the expected read-back byte. */
    data class WriteSpec(val frame: ByteArray, val readCmd: Int, val expectedByte: Int?)

    private fun switch(cmd: Int, value: Int, readCmd: Int, expected: Int? = value): WriteSpec =
        WriteSpec(byteArrayOf(0xC0.toByte(), cmd.toByte(), 1, value.toByte()), readCmd, expected)

    fun popupSpec(on: Boolean) = switch(0x60, if (on) 1 else 2, 0x50, if (on) 1 else 0)
    fun voiceWakeSpec(on: Boolean) = switch(0x62, if (on) 1 else 0, 0x52)
    fun inEarSpec(on: Boolean) = switch(0x65, if (on) 1 else 0, 0x55)
    fun audioPresetSpec(code: Int) = switch(0x66, code, 0x56)
    fun gameModeSpec(on: Boolean) = switch(0x67, if (on) 1 else 0, 0x57)
    /** 0 off, 1 fixed, 2 head-tracked. */
    fun spatialSpec(code: Int) = switch(0x68, code, 0x58)
    /** 0 wind/off, 1 ANC, 2 transparency, 3 adaptive. Read-back 5 also means adaptive. */
    fun noiseSpec(code: Int) = switch(0x69, code, 0x59)
    fun longPressSpec(left: Boolean, code: Int) = switch(if (left) 0x6A else 0x6B, code, if (left) 0x5A else 0x5B)
    fun doubleTapSpec(left: Boolean, code: Int) = switch(if (left) 0x6C else 0x6D, code, if (left) 0x5C else 0x5D)
    fun personalizedVolumeSpec(on: Boolean) = switch(0x85, if (on) 1 else 0, 0x75)
    fun conversationAwarenessSpec(on: Boolean) = switch(0x86, if (on) 1 else 0, 0x76)
    fun loudSoundReductionSpec(on: Boolean) = switch(0x87, if (on) 1 else 0, 0x77)
    fun eqPresetSpec(id: Int): WriteSpec =
        WriteSpec(byteArrayOf(0xC0.toByte(), 0xA0.toByte(), 1, id.toByte()), 0x90, null)
    fun bluetoothNameSpec(name: String): WriteSpec {
        val encoded = name.trim().toByteArray(Charsets.UTF_8)
        require(encoded.size in 1..32) { "Name must be 1-32 UTF-8 bytes" }
        return WriteSpec(byteArrayOf(0xC0.toByte(), 0x64, encoded.size.toByte()) + encoded, 0x54, null)
    }
    /** Live custom-EQ gains (dB per band, RAM-only) + optional pre-gain, Studio `applyCustomEqGains`. */
    fun customEqGainSpec(gainsDb: List<Double>, preGainDb: Double? = null): WriteSpec {
        require(gainsDb.size in 1..14) { "1-14 bands" }
        val records = mutableListOf<Triple<Int, Int, Float>>()
        preGainDb?.let { records += Triple(221, 0, it.toFloat().coerceIn(-12f, 12f)) }
        gainsDb.forEachIndexed { i, g -> records += Triple(2, i, g.toFloat().coerceIn(-12f, 12f)) }
        val body = ByteArray(records.size * 8)
        records.forEachIndexed { i, (type, idx, v) ->
            val o = i * 8
            body[o + 1] = type.toByte(); body[o + 2] = idx.toByte()
            val bits = java.lang.Float.floatToIntBits(v)
            for (b in 0..3) body[o + 4 + b] = (bits shr (8 * b)).toByte()
        }
        return WriteSpec(byteArrayOf(0xC0.toByte(), 0xA3.toByte(), body.size.toByte()) + body, 0x92, null)
    }

    /**
     * Known Huilian family from the probed model/product text (Studio models.ts:
     * 377H3 / 377 / 277 / 247, A10/A8/A6 Pro, H2S). Null = unknown hardware: writes stay off.
     */
    fun knownFamily(model: String?, product: String?): String? {
        val text = listOfNotNull(model, product).joinToString(" ").uppercase()
        if (text.isBlank()) return null
        return listOf("377H3", "377", "277", "247", "H2S", "A10", "A8", "A6")
            .firstOrNull { it in text }?.let { "huilian-$it" }
    }

    /** Settings parsed from extended-probe payloads by command; null fields were not answered. */
    data class Settings(
        val model: String? = null, val product: String? = null, val firmware: String? = null,
        val battery: CloneBattery? = null, val noiseMode: CloneNoiseMode? = null,
        val popup: Boolean? = null, val voiceWake: Boolean? = null, val bluetoothName: String? = null,
        val inEar: Boolean? = null, val audioPreset: Int? = null, val gameMode: Boolean? = null,
        val spatialMode: Int? = null, val longPressLeft: Int? = null, val longPressRight: Int? = null,
        val doubleTapLeft: Int? = null, val doubleTapRight: Int? = null,
        val personalizedVolume: Boolean? = null, val conversationAwareness: Boolean? = null,
        val loudSoundReduction: Boolean? = null, val eqPresetCurrent: Int? = null,
        val eqPresetIds: List<Int> = emptyList(), val customEqBands: Int? = null,
        val customEqParamTypes: List<Int> = emptyList(),
        /** `C0 08` product type (3 = AirPods Pro shell), when answered. Last: positional callers keep their shape. */
        val productType: Int? = null,
    ) {
        val identity: String? get() = knownFamily(model, product)

        /**
         * Display name only (Studio 2.1.4): the 277 that calls itself
         * "H2S Ultra." (dot included) is shown as AirPods Pro 2 V5.4 / V5.3,
         * like the catalog "H2S Ultra". The dot variant is not the catalog
         * SL6801 build, so this never changes [identity] or any firmware gate.
         */
        val displayModelName: String?
            get() {
                val mode = product?.trim()?.lowercase()?.replace(" ", "")
                return when {
                    // Studio 2.5.3: a Pro 2 V5.4 on the 377H3 chip, spelled
                    // with a dot at the end (one real pair). Checked before
                    // the Pro 3 chip reading; display only - identity stays
                    // huilian-377H3, no catalog build follows from the name,
                    // and SL6801 builds must not be offered for it.
                    mode == "h3spromax." && productType == 3 &&
                        model?.trim()?.replace(" ", "")?.equals("377H3", ignoreCase = true) == true ->
                        "AirPods Pro 2 V5.4 Huilian"
                    mode == "h2sultra" -> "AirPods Pro 2 V5.4 / V5.3"
                    mode == "h2sultra." && productType == 3 && model?.trim() == "277" ->
                        "AirPods Pro 2 V5.4 / V5.3"
                    // Studio 2.4.6: H3slimC on chip 247, type 03 is the
                    // Pro 3 V7/V6 Huilian (before, only 247B was known).
                    // Display/recognition only: identity stays huilian-247
                    // and no catalog firmware or preflight changes.
                    mode == "h3slimc" && productType == 3 && model?.trim() == "247" ->
                        "AirPods Pro 3 V7/V6 Huilian"
                    else -> null
                }
            }
        val customEqCaps: HuilianEq.Caps?
            get() = customEqBands?.let { HuilianEq.Caps(it, customEqParamTypes) }
    }

    fun parseSettings(payloads: Map<Int, ByteArray?>): Settings {
        fun text(cmd: Int) = payloads[cmd]?.takeIf { p -> p.isNotEmpty() && p.all { (it.toInt() and 0xFF) in 0x20..0x7E } }
            ?.toString(Charsets.US_ASCII)?.trim()?.takeIf { it.isNotEmpty() }
        fun byte(cmd: Int) = payloads[cmd]?.firstOrNull()?.let { it.toInt() and 0xFF }
        fun bool(cmd: Int) = byte(cmd)?.let { it != 0 }
        val eq = payloads[0x90]?.takeIf { it.size >= 2 }
        // C0 08 answers as one byte (3) on some builds, as text ("03") on others.
        val productType = payloads[0x08]?.let { p ->
            text(0x08)?.toIntOrNull() ?: p.firstOrNull()?.let { it.toInt() and 0xFF }
        }
        return Settings(
            model = text(0x03), product = text(0x04), firmware = text(0x05),
            productType = productType,
            battery = payloads[0x09]?.let { battery(it) },
            noiseMode = payloads[0x59]?.let { noiseMode(it) },
            popup = byte(0x50)?.let { it == 1 }, voiceWake = bool(0x52),
            bluetoothName = text(0x54), inEar = bool(0x55), audioPreset = byte(0x56),
            gameMode = bool(0x57), spatialMode = byte(0x58),
            longPressLeft = byte(0x5A), longPressRight = byte(0x5B),
            doubleTapLeft = byte(0x5C), doubleTapRight = byte(0x5D),
            personalizedVolume = bool(0x75), conversationAwareness = bool(0x76),
            loudSoundReduction = bool(0x77),
            eqPresetCurrent = eq?.get(1)?.let { it.toInt() and 0xFF },
            eqPresetIds = eq?.let { p ->
                val count = p[0].toInt() and 0xFF
                (0 until minOf(count, p.size - 2)).map { p[2 + it].toInt() and 0xFF }
            } ?: emptyList(),
            customEqBands = HuilianEq.parseCaps(payloads[0x92])?.freqCount,
            customEqParamTypes = HuilianEq.parseCaps(payloads[0x92])?.paramTypes ?: emptyList(),
        )
    }

    /** LFSR challenge-response crypto (Studio `huilianLfsrEncrypt`, poly 0xD103). */
    fun lfsrEncrypt(seed: Int, input: ByteArray): ByteArray {
        var state = seed and 0xFFFF
        val out = ByteArray(input.size)
        for (i in input.indices) {
            val b = input[i].toInt() and 0xFF
            var enc = 0
            for (bit in 7 downTo 0) {
                val msb = (state shr 15) and 1
                val inBit = (b shr bit) and 1
                enc = (enc shl 1) or (inBit xor msb)
                state = (((state shl 1) xor (if (msb == 1) 0xD103 else 0)) or msb) and 0xFFFF
            }
            out[i] = (enc and 0xFF).toByte()
        }
        return out
    }

    /**
     * The two StarFun auth frames + the expected verification, Studio `handshakeAndRead`
     * steps 1-2. [random] is injectable for demo/tests; production passes SecureRandom bytes
     * mapped to ASCII alphanumerics by the caller.
     */
    class Handshake(val first: ByteArray, val second: ByteArray, private val plain32: ByteArray, private val xor16: ByteArray, private val enc32: ByteArray) {
        /** True when the `C0 02` reply proves the device holds the Huilian LFSR. */
        fun verify(replyFrame: ByteArray): Boolean {
            if (replyFrame.size < 48) return false
            var acc = 0
            for (b in enc32) acc += b.toInt() and 0xFF
            val dec = lfsrEncrypt(acc and 0xFFFF, replyFrame.copyOfRange(16, 48))
            for (i in 0 until 16) {
                if ((dec[i].toInt() xor xor16[i].toInt()).toByte() != plain32[i]) return false
                if ((dec[16 + i].toInt() xor xor16[i].toInt()).toByte() != plain32[16 + i]) return false
            }
            return true
        }
        /** True when the `C0 01` reply carries "SL" at bytes 3..4. */
        fun firstOk(replyFrame: ByteArray): Boolean =
            replyFrame.size >= 5 && replyFrame[3] == 0x53.toByte() && replyFrame[4] == 0x4C.toByte()
    }

    fun handshake(randomAscii: (Int) -> ByteArray): Handshake {
        val first = byteArrayOf(0xC0.toByte(), 0x01, 0x3D) + randomAscii(61)
        val pad11 = randomAscii(11)
        val seedBytes = randomAscii(2)
        val seed = ((seedBytes[0].toInt() and 0xFF) shl 8) or (seedBytes[1].toInt() and 0xFF)
        val plain32 = randomAscii(32)
        val xor16 = randomAscii(16)
        val enc32 = lfsrEncrypt(seed, plain32)
        val second = byteArrayOf(0xC0.toByte(), 0x02, 0x3D) + pad11 + seedBytes + enc32 + xor16
        return Handshake(first, second, plain32, xor16, enc32)
    }

    /** Collects `C0 <cmd> <len> <payload>` replies from a byte stream. */
    class ReplyReader {
        private val buffer = ArrayList<Byte>()

        /** Adds bytes; returns the payload of the reply to [cmd] once complete, else null. */
        fun feed(bytes: ByteArray, cmd: Int): ByteArray? {
            bytes.forEach { buffer.add(it) }
            while (true) {
                val start = buffer.indexOf(0xC0.toByte())
                if (start < 0) { buffer.clear(); return null }
                if (start > 0) repeat(start) { buffer.removeAt(0) }
                if (buffer.size < 3) return null
                val len = buffer[2].toInt() and 0xFF
                if (buffer.size < 3 + len) return null
                val frameCmd = buffer[1].toInt() and 0xFF
                val payload = ByteArray(len) { buffer[3 + it] }
                repeat(3 + len) { buffer.removeAt(0) }
                if (frameCmd == cmd) return payload
            }
        }

        /** Like [feed] but returns the whole `C0 <cmd> <len> <payload>` frame (handshake replies). */
        fun feedFrame(bytes: ByteArray, cmd: Int): ByteArray? {
            bytes.forEach { buffer.add(it) }
            while (true) {
                val start = buffer.indexOf(0xC0.toByte())
                if (start < 0) { buffer.clear(); return null }
                if (start > 0) repeat(start) { buffer.removeAt(0) }
                if (buffer.size < 3) return null
                val len = buffer[2].toInt() and 0xFF
                if (buffer.size < 3 + len) return null
                val frameCmd = buffer[1].toInt() and 0xFF
                val frame = ByteArray(3 + len) { buffer[it] }
                repeat(3 + len) { buffer.removeAt(0) }
                if (frameCmd == cmd) return frame
            }
        }
    }

    /** Readable form of an answer for the report and the dialog; null when the bytes do not fit. */
    fun describe(cmd: Int, payload: ByteArray): String? = when (cmd) {
        0x03, 0x05 -> payload.takeIf { p -> p.isNotEmpty() && p.all { it in 0x20..0x7E } }?.toString(Charsets.US_ASCII)
        0x09 -> battery(payload)?.describe()
        0x59 -> noiseMode(payload)?.label
        else -> null
    }

    /** One battery byte: 0xFF not there, 0x7F unknown, bit 7 charging, else 0…100 %. */
    fun level(raw: Int): CloneBatteryLevel = when (raw) {
        0xFF, 0x7F -> CloneBatteryLevel(null, false)
        in 0x80 until 0xFF -> CloneBatteryLevel(minOf(100, raw - 0x80), true)
        in 0..100 -> CloneBatteryLevel(raw, false)
        else -> CloneBatteryLevel(null, false)
    }

    /** `C0 09`: right, left, case (StarFun `HomeActivity2.setBatteryInfo`, via AirReps Studio). */
    fun battery(payload: ByteArray): CloneBattery? = payload.takeIf { it.size >= 3 }?.let { p ->
        CloneBattery(left = level(p[1].toInt() and 0xFF), right = level(p[0].toInt() and 0xFF), case = level(p[2].toInt() and 0xFF))
    }

    /** `C0 59`: OpenHuilian's index into {0, 1, 2, 5}; Studio reads 3 as adaptive too. */
    fun noiseMode(payload: ByteArray): CloneNoiseMode? = when (payload.firstOrNull()?.toInt()?.and(0xFF)) {
        0 -> CloneNoiseMode.OFF
        1 -> CloneNoiseMode.ANC
        2 -> CloneNoiseMode.TRANSPARENCY
        3, 5 -> CloneNoiseMode.ADAPTIVE
        else -> null
    }
}

/** Battery of one side or the case as Huilian and HR builds report it: null percent = not there or unknown. */
data class CloneBatteryLevel(val percent: Int?, val charging: Boolean) {
    fun describe() = percent?.let { if (charging) "$it % (charging)" else "$it %" } ?: "–"
}

data class CloneBattery(val left: CloneBatteryLevel, val right: CloneBatteryLevel, val case: CloneBatteryLevel) {
    fun describe() = "L ${left.describe()}, R ${right.describe()}, Case ${case.describe()}"
}

enum class CloneNoiseMode(val id: String, val label: String) {
    OFF("off", "Off"), ANC("anc", "ANC"), TRANSPARENCY("transparency", "Transparency"), ADAPTIVE("adaptive", "Adaptive")
}
