package io.github.ilay33.airrepsstudio.race.help

import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.RaceFrame
import io.github.ilay33.airrepsstudio.race.protocol.RaceID
import io.github.ilay33.airrepsstudio.race.protocol.RacePacket
import io.github.ilay33.airrepsstudio.race.protocol.RaceType
import io.github.ilay33.airrepsstudio.race.protocol.VendorSub
import io.github.ilay33.airrepsstudio.race.protocol.hex
import io.github.ilay33.airrepsstudio.race.protocol.hexBytes
import io.github.ilay33.airrepsstudio.race.protocol.hexFirst
import io.github.ilay33.airrepsstudio.race.protocol.hexUpper
import io.github.ilay33.airrepsstudio.race.protocol.u16
import io.github.ilay33.airrepsstudio.race.protocol.u8
import io.github.ilay33.airrepsstudio.race.sound.DspControls
import io.github.ilay33.airrepsstudio.race.sound.PEQSlots
import io.github.ilay33.airrepsstudio.race.sound.TransparencyGain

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
        val ackText: String get() = "WRITE " + hexUpper(packet.id, 4)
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
        // One pass instead of Regex replace + filter + hexBytes re-scan.
        // Skipping "0x"/"0X" left-to-right is exactly what the old
        // replace(Regex("(?i)0x"), "") did (no re-scan of joined text), and
        // the error precedence is unchanged: invalid characters anywhere
        // beat empty/odd/too-large, so the scan always runs to the end.
        var nibbles = 0
        var invalid = false
        val out = ByteArray(minOf(trimmed.length / 2, MAX_FRAME_BYTES))
        var at = 0
        var high = -1
        var i = 0
        while (i < trimmed.length) {
            val c = trimmed[i]
            if (c == '0' && i + 1 < trimmed.length && (trimmed[i + 1] == 'x' || trimmed[i + 1] == 'X')) {
                i += 2
                continue
            }
            val v = when (c) {
                in '0'..'9' -> c - '0'
                in 'a'..'f' -> c - 'a' + 10
                in 'A'..'F' -> c - 'A' + 10
                ' ', ',', ':', '\t', '\n', '\r' -> -2
                else -> -1
            }
            when {
                v >= 0 -> {
                    nibbles++
                    if (high < 0) high = v else {
                        if (at < out.size) out[at] = ((high shl 4) or v).toByte()
                        at++
                        high = -1
                    }
                }
                v == -1 -> invalid = true
            }
            i++
        }
        if (invalid) return ParseResult.Err(ParseError.INVALID_CHARACTERS)
        if (nibbles == 0) return ParseResult.Err(ParseError.EMPTY)
        if (nibbles % 2 != 0) return ParseResult.Err(ParseError.ODD_HEX)
        if (nibbles / 2 > MAX_FRAME_BYTES) return ParseResult.Err(ParseError.TOO_LARGE)
        val frame = if (at == out.size) out else out.copyOf(at)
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
            RaceID.MMI_CONFIG_GET -> d.size == 2 && (d.u16(0) <= 2 || d.u16(0) == 12)
            RaceID.EQ_CURRENT -> TransparencyGain.isReadPayload(d) ||
                (d.size == 2 && d.u8(0) == 0 && d.u8(1) == 0)
            RaceID.VENDOR -> d.isNotEmpty() &&
                ((d.u8(0) == VendorSub.SETTINGS && d.size == 1) ||
                    (d.u8(0) == VendorSub.INFO && d.size == 7))
            DspControls.ENV_ID -> d.size == 1 && (d.u8(0) == 2 || d.u8(0) == 3)
            0x0403 -> d.size == 6 && d.u8(0) == 0 && d.u8(1) == 1 // Lab flash page read
            0x0431, 0x0433 -> d.size == 10 && d.u8(1) <= 1 // partition hash/status read
            0x1C14 -> d.size == 1 && d.u8(0) == 0 // FOTA query partition
            0x1C00 -> d.size == 3 && d.u8(0) == 1 && d.u8(1) == 0xFF && d.u8(2) == 0 // Max FOTA query partition
            RaceID.RELAY -> {
                // Inner frame header only; its payload would be d.size - 8.
                d.size > 2 && RaceFrame.completeFrameIdAt(d, 2) == RaceID.NVKEY_READ && d.size - 8 == 4
            }
            else -> false
        }
        return if (read) Kind.READ_ONLY else Kind.WRITE
    }

    /** Private NVKEY read/written by [p] (relayed frames included), else null. */
    fun privateKey(p: RacePacket): Int? = privateKeyAt(p.id, p.payload, 0, p.payload.size)

    /**
     * [privateKey] over a payload window `[start, start + size)` of [d],
     * walking relay layers by offset instead of decoding (copying) each
     * inner frame.
     */
    private fun privateKeyAt(id: Int, d: ByteArray, start: Int, size: Int): Int? {
        var packetId = id
        var at = start
        var payloadSize = size
        while (true) {
            when (packetId) {
                RaceID.NVKEY_READ, RaceID.NVKEY_WRITE ->
                    return if (payloadSize >= 2 && d.u16(at) in BudsSession.PRIVATE_NVKEYS) d.u16(at) else null
                RaceID.RELAY -> {
                    if (payloadSize <= 2) return null
                    // Inner frame occupies [at + 2, at + payloadSize); validate
                    // it in place exactly like decodeOrNullAt on that window.
                    val innerAt = at + 2
                    val innerSize = payloadSize - 2
                    if (innerSize < RaceFrame.HEADER_SIZE) return null
                    if (d.u8(innerAt) != RaceFrame.START && d.u8(innerAt) != RaceFrame.START_FOTA) return null
                    if (RaceType.of(d.u8(innerAt + 1)) == null) return null
                    val len = d.u16(innerAt + 2)
                    if (len < 2 || innerSize != 4 + len) return null
                    packetId = d.u16(innerAt + 4)
                    at = innerAt + RaceFrame.HEADER_SIZE
                    payloadSize = innerSize - RaceFrame.HEADER_SIZE
                }
                else -> return null
            }
        }
    }

    private fun isPrivateRead(p: RacePacket): Boolean {
        if (privateKey(p) == null) return false
        if (p.id == RaceID.NVKEY_READ) return true
        if (p.id == RaceID.RELAY && p.payload.size > 2) {
            return RaceFrame.completeFrameIdAt(p.payload, 2) == RaceID.NVKEY_READ
        }
        return false
    }

    /** Frame hex safe to show/log: a private NVKEY write keeps header + key only. */
    fun maskedHex(frame: ByteArray): String {
        // Header-only parse: decodeOrNull would copy the whole payload just
        // to decide how much of it to hide.
        val id = RaceFrame.completeFrameIdAt(frame, 0) ?: return "…"
        if (privateKeyAt(id, frame, RaceFrame.HEADER_SIZE, frame.size - RaceFrame.HEADER_SIZE) == null) {
            return frame.hex()
        }
        return when (id) {
            RaceID.NVKEY_WRITE -> frame.hexFirst(minOf(8, frame.size)) +
                " … (${maxOf(0, frame.size - RaceFrame.HEADER_SIZE - 2)} bytes hidden)"
            RaceID.RELAY -> frame.hexFirst(minOf(16, frame.size)) + " … (value hidden)"
            else -> frame.hex() // a private read request carries only the key
        }
    }

    /** Response hex safe to show: a private NVKEY read answer keeps its header only. */
    fun maskedResponseHex(request: RacePacket, response: RacePacket): String {
        val bytes = response.bytes // encode once, not once per use
        if (!isPrivateRead(request)) return bytes.hex()
        val keep = if (request.id == RaceID.RELAY) 16 else 8
        return bytes.hexFirst(minOf(keep, bytes.size)) +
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
        // Same acceptance as trim + strip "0x" then "0X" + drop '_'/' ' +
        // 1..8 hex digits, in one pass with no intermediate strings.
        val trimmed = text.trim()
        var i = 0
        if (trimmed.startsWith("0x")) i = 2
        if (trimmed.startsWith("0X", i)) i += 2
        var digits = 0
        var value = 0L
        while (i < trimmed.length) {
            val c = trimmed[i++]
            if (c == '_' || c == ' ') continue
            val v = when (c) {
                in '0'..'9' -> c - '0'
                in 'a'..'f' -> c - 'a' + 10
                in 'A'..'F' -> c - 'A' + 10
                else -> return null
            }
            if (++digits > 8) return null
            value = (value shl 4) or v.toLong()
        }
        return if (digits == 0) null else value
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
