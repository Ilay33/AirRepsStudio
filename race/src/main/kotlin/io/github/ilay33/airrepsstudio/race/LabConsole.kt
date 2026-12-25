package io.github.ilay33.airrepsstudio.race

/**
 * Advanced Lab packet console + custom flash dump (additive; site parity).
 *
 * The console never widens what may be sent: a frame is sendable only when
 * [OutgoingGuard] (incl. the [PEQSlots] exact-shape rules it delegates to)
 * already allows that exact frame. Frames classified [Kind.READ_ONLY] here
 * are exactly the guard's read shapes and may be sent as-is; every other
 * guard-allowed frame is a write and additionally needs the identity-write
 * gates (typed acknowledgement + experimental confirmation, enforced again
 * in [BudsSession.labSendPacket]).
 *
 * Private NVKEYs ([BudsSession.PRIVATE_NVKEYS]: name/serial/identity) are
 * masked in every string this file produces, so a serial is never shown in
 * the console result or echoed back in a guard refusal.
 */
object LabPacketConsole {
    /** Largest frame the console accepts (guard frames are far smaller; FOTA page programs are ~530). */
    const val MAX_FRAME_BYTES = 2048

    enum class Kind { READ_ONLY, WRITE }

    enum class ParseError { EMPTY, INVALID_CHARACTERS, ODD_HEX, TOO_LARGE, NOT_A_FRAME, NOT_COMMAND }

    sealed class ParseResult {
        data class Ok(val parsed: Parsed) : ParseResult()
        data class Err(val error: ParseError) : ParseResult()
    }

    data class Parsed(
        val frame: ByteArray,
        val packet: RacePacket,
        val allowed: Boolean,
        /** Guard verdict, already masked (never contains a private value). */
        val guardReason: String,
        val kind: Kind,
        /** Private NVKEY this frame reads/writes (incl. relayed), else null. */
        val privateKey: Int?,
    ) {
        /** Typed acknowledgement a write needs, mirroring the identity write's `WRITE FB01`. */
        val ackText: String get() = "WRITE %04X".format(packet.id)
        val maskedHex: String get() = maskedHex(frame)
        val describe: String get() = BudsSession.describe(packet)
    }

    /**
     * Strict hex parse: hex digits with optional `0x` prefixes and space/comma/
     * colon separators. Anything else is refused instead of silently skipped
     * (unlike [hexBytes], which ignores non-hex characters).
     */
    fun parse(input: String): ParseResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ParseResult.Err(ParseError.EMPTY)
        val withoutPrefix = trimmed.replace(Regex("(?i)0x"), "")
        if (withoutPrefix.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' &&
                it != ' ' && it != ',' && it != ':' && it != '\t' && it != '\n' && it != '\r' }
        ) return ParseResult.Err(ParseError.INVALID_CHARACTERS)
        val digits = withoutPrefix.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (digits.isEmpty()) return ParseResult.Err(ParseError.EMPTY)
        if (digits.length % 2 != 0) return ParseResult.Err(ParseError.ODD_HEX)
        if (digits.length / 2 > MAX_FRAME_BYTES) return ParseResult.Err(ParseError.TOO_LARGE)
        val frame = hexBytes(digits) ?: return ParseResult.Err(ParseError.INVALID_CHARACTERS)
        val packet = RaceFrame.decodeOrNull(frame) ?: return ParseResult.Err(ParseError.NOT_A_FRAME)
        if (packet.type != RaceType.COMMAND) return ParseResult.Err(ParseError.NOT_COMMAND)
        return ParseResult.Ok(parsed(frame, packet))
    }

    /** [Parsed] for an already-framed command, null when it is not one complete CMD frame. */
    fun parseFrame(frame: ByteArray): Parsed? {
        if (frame.size > MAX_FRAME_BYTES) return null
        val packet = RaceFrame.decodeOrNull(frame) ?: return null
        if (packet.type != RaceType.COMMAND) return null
        return parsed(frame, packet)
    }

    private fun parsed(frame: ByteArray, packet: RacePacket): Parsed {
        val verdict = OutgoingGuard.check(frame)
        // The guard's refusal echoes the whole frame; re-state it masked so a
        // private value the user typed is never shown back in full.
        val reason = if (verdict.allowed) verdict.reason else "not approved: ${maskedHex(frame)}"
        return Parsed(frame, packet, verdict.allowed, reason, classify(packet), privateKey(packet))
    }

    /**
     * Read-only only for the exact read shapes [OutgoingGuard] allows; every
     * other frame (settings, EQ, NVKEY write/prepare, Find My, FOTA, …) is a
     * write for gating purposes, even when it only rings or starts a test.
     */
    fun classify(p: RacePacket): Kind {
        val d = p.payload
        val read = when (p.id) {
            RaceID.TARGETS, RaceID.AUDIO_LINK, RaceID.BUILD_INFO -> d.isEmpty()
            RaceID.NVKEY_READ -> d.size == 4
            RaceID.MMI_CONFIG_GET -> d.size == 2 && d.u16(0) in setOf(0, 1, 2, 12)
            RaceID.EQ_CURRENT -> TransparencyGain.isReadPayload(d) ||
                (d.size == 2 && d.u8(0) == 0 && d.u8(1) == 0)
            RaceID.VENDOR -> d.isNotEmpty() &&
                ((d.u8(0) == VendorSub.SETTINGS && d.size == 1) ||
                    (d.u8(0) == VendorSub.INFO && d.size == 7))
            DspControls.ENV_ID -> d.size == 1 && d.u8(0) in setOf(2, 3)
            0x0403 -> d.size == 6 && d.u8(0) == 0 && d.u8(1) == 1 // Lab flash page read
            0x0431, 0x0433 -> d.size == 10 && d.u8(1) in setOf(0, 1) // partition hash/status read
            0x1C14 -> d.contentEquals(bytesOf(0)) // FOTA query partition
            0x1C00 -> d.contentEquals(bytesOf(1, 0xFF, 0)) // Max FOTA query partition
            RaceID.RELAY -> {
                val inner = if (d.size > 2) RaceFrame.decodeOrNullAt(d, 2) else null
                inner != null && inner.id == RaceID.NVKEY_READ && inner.payload.size == 4
            }
            else -> false
        }
        return if (read) Kind.READ_ONLY else Kind.WRITE
    }

    /** Private NVKEY read/written by [p] (relayed frames included), else null. */
    fun privateKey(p: RacePacket): Int? {
        val d = p.payload
        return when (p.id) {
            RaceID.NVKEY_READ, RaceID.NVKEY_WRITE ->
                if (d.size >= 2 && d.u16(0) in BudsSession.PRIVATE_NVKEYS) d.u16(0) else null
            RaceID.RELAY -> if (d.size > 2) RaceFrame.decodeOrNullAt(d, 2)?.let { privateKey(it) } else null
            else -> null
        }
    }

    private fun isPrivateRead(p: RacePacket): Boolean {
        if (privateKey(p) == null) return false
        if (p.id == RaceID.NVKEY_READ) return true
        if (p.id == RaceID.RELAY && p.payload.size > 2) {
            return RaceFrame.decodeOrNullAt(p.payload, 2)?.id == RaceID.NVKEY_READ
        }
        return false
    }

    /** Frame hex safe to show/log: a private NVKEY write keeps header + key only. */
    fun maskedHex(frame: ByteArray): String {
        val p = RaceFrame.decodeOrNull(frame) ?: return "…"
        if (privateKey(p) == null) return frame.hex()
        return when (p.id) {
            RaceID.NVKEY_WRITE -> frame.copyOf(minOf(8, frame.size)).hex() +
                " … (${maxOf(0, p.payload.size - 2)} bytes hidden)"
            RaceID.RELAY -> frame.copyOf(minOf(16, frame.size)).hex() + " … (value hidden)"
            else -> frame.hex() // a private read request carries only the key
        }
    }

    /** Response hex safe to show: a private NVKEY read answer keeps its header only. */
    fun maskedResponseHex(request: RacePacket, response: RacePacket): String {
        if (!isPrivateRead(request)) return response.bytes.hex()
        val keep = if (request.id == RaceID.RELAY) 16 else 8
        return response.bytes.copyOf(minOf(keep, response.bytes.size)).hex() +
            " … (${response.payload.size} bytes hidden)"
    }
}

/**
 * Custom flash dump bounds: the same page alignment and address ceiling
 * [BudsSession.dumpFlash] enforces, plus a size cap matching the existing
 * "Full 8 MB Flash Image" preset. Read-only (`0x0403` page reads only).
 *
 * No private flash region is defined anywhere in the existing code — the
 * preset dumper already offers NVDM/settings and the bootloader — so
 * [PRIVATE_RANGES] is empty; if one is ever defined, add it here and both
 * the UI validation and the tests pick it up.
 */
object LabCustomDump {
    const val PAGE_SIZE = 256
    const val MAX_LENGTH = 0x00800000 // 8 MiB, the existing full-flash preset
    const val MAX_END = 0x01000000 // dumpFlash ceiling: start + length must stay below this
    val PRIVATE_RANGES: List<IntRange> = emptyList()

    enum class Error {
        INVALID_HEX, START_NOT_ALIGNED, LENGTH_NOT_ALIGNED,
        LENGTH_NOT_POSITIVE, TOO_LARGE, OUT_OF_BOUNDS, PRIVATE_REGION
    }

    /** Hex address/length (`0x…` or plain hex, up to 8 digits), null when invalid. */
    fun parseHex(text: String): Long? {
        val clean = text.trim().removePrefix("0x").removePrefix("0X")
            .replace("_", "").replace(" ", "")
        if (clean.isEmpty() || clean.length > 8) return null
        if (clean.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
        return clean.toLongOrNull(16)
    }

    /** Null when [start]/[length] may be dumped, else why not. */
    fun validate(start: Long, length: Long): Error? {
        if (length <= 0) return Error.LENGTH_NOT_POSITIVE
        if (length > MAX_LENGTH) return Error.TOO_LARGE
        if (start < 0 || start + length > MAX_END) return Error.OUT_OF_BOUNDS
        if (start % PAGE_SIZE != 0L) return Error.START_NOT_ALIGNED
        if (length % PAGE_SIZE != 0L) return Error.LENGTH_NOT_ALIGNED
        val end = start + length - 1
        if (PRIVATE_RANGES.any { start <= it.last && end >= it.first }) return Error.PRIVATE_REGION
        return null
    }

    fun fileName(start: Long, length: Long): String = "custom_%08X_%08X.bin".format(start, length)
}
