package io.github.ilay33.airrepsstudio.race.protocol

// RACE framing: | 0x05 | type | length u16 LE | id u16 LE | payload |
// length = 2 + payload size. Mirror of RaceKit/Frame.swift, see docs/protocol.md.

/** Unsigned value of byte [i]. */
fun ByteArray.u8(i: Int): Int = this[i].toInt() and 0xFF

/** u16 little endian at [i]. */
fun ByteArray.u16(i: Int): Int = u8(i) or (u8(i + 1) shl 8)

fun bytesOf(vararg v: Int): ByteArray = ByteArray(v.size) { v[it].toByte() }

fun le16(v: Int): ByteArray = bytesOf(v and 0xFF, (v shr 8) and 0xFF)

fun le32(v: Long): ByteArray = ByteArray(4) { ((v shr (8 * it)) and 0xFF).toByte() }

private const val HEX_UPPER = "0123456789ABCDEF"
private const val HEX_LOWER = "0123456789abcdef"

/** Uppercase hex, space separated (`05 5A …`); empty array is `""`. No per-byte Formatter. */
fun ByteArray.hex(): String = hexFirst(size)

/** Like [hex] over only the first [count] bytes (masked log lines); no slice copy first. */
internal fun ByteArray.hexFirst(count: Int): String {
    if (count <= 0) return ""
    val out = StringBuilder(count * 3 - 1)
    for (i in 0 until count) {
        if (i > 0) out.append(' ')
        val v = this[i].toInt() and 0xFF
        out.append(HEX_UPPER[v shr 4]).append(HEX_UPPER[v and 0xF])
    }
    return out.toString()
}

/** Lowercase hex without separators over `[startIndex, endIndex)` (hashes); no slice copy. */
fun ByteArray.hexCompact(startIndex: Int = 0, endIndex: Int = size): String {
    val out = StringBuilder((endIndex - startIndex) * 2)
    for (i in startIndex until endIndex) {
        val v = this[i].toInt() and 0xFF
        out.append(HEX_LOWER[v shr 4]).append(HEX_LOWER[v and 0xF])
    }
    return out.toString()
}

/** [value] as exactly [width] uppercase hex digits, without Formatter. */
internal fun hexUpper(value: Int, width: Int): String {
    val out = StringBuilder(width)
    for (shift in (width - 1) * 4 downTo 0 step 4) out.append(HEX_UPPER[(value shr shift) and 0xF])
    return out.toString()
}

/** `0x` + [value] as exactly [width] uppercase hex digits, without Formatter. */
internal fun hexPrefixed(value: Int, width: Int): String = "0x" + hexUpper(value, width)

/**
 * Hex digits in [s] as bytes; every other character is ignored. Null on an
 * odd digit count (or a non-ASCII digit [Char.digitToIntOrNull] rejects).
 * One pass: ASCII digits take the fast path, anything else keeps the exact
 * old predicate.
 */
fun hexBytes(s: String): ByteArray? {
    val out = ByteArray(s.length / 2)
    var at = 0
    var high = -1
    for (c in s) {
        val v = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            in 'A'..'F' -> c - 'A' + 10
            else -> {
                if (!c.isDigit() && c.lowercaseChar() !in 'a'..'f') continue
                c.digitToIntOrNull(16) ?: return null
            }
        }
        if (high < 0) high = v else {
            out[at++] = ((high shl 4) or v).toByte()
            high = -1
        }
    }
    if (high >= 0) return null
    return if (at == out.size) out else out.copyOf(at)
}

enum class RaceType(val raw: Int, val shortName: String) {
    COMMAND(0x5A, "CMD"),
    RESPONSE(0x5B, "RSP"),
    COMMAND_NO_RESPONSE(0x5C, "CMD_NR"),
    INDICATION(0x5D, "IND");

    companion object {
        fun of(raw: Int): RaceType? = when (raw) {
            COMMAND.raw -> COMMAND
            RESPONSE.raw -> RESPONSE
            COMMAND_NO_RESPONSE.raw -> COMMAND_NO_RESPONSE
            INDICATION.raw -> INDICATION
            else -> null
        }
    }
}

class RacePacket(val type: RaceType, val id: Int, val payload: ByteArray = ByteArray(0)) {
    /** Full frame bytes. */
    val bytes: ByteArray get() = RaceFrame.encode(type, id, payload)

    override fun equals(other: Any?): Boolean =
        other is RacePacket && other.type == type && other.id == id && other.payload.contentEquals(payload)

    override fun hashCode(): Int = (type.hashCode() * 31 + id) * 31 + payload.contentHashCode()
    override fun toString(): String = "RacePacket(${type.shortName} ${hexPrefixed(id, 4)} ${payload.hex()})"
}

sealed class RaceFrameError(message: String) : Exception(message) {
    object NotRace : RaceFrameError("not a RACE frame")
    data class LengthMismatch(val header: Int, val actual: Int) : RaceFrameError("length $header ≠ $actual")
}

object RaceFrame {
    const val START = 0x05
    /** FOTA channel head FlyCC uses once a FOTA session has started. */
    const val START_FOTA = 0x15
    const val HEADER_SIZE = 6

    fun encode(type: RaceType, id: Int, payload: ByteArray = ByteArray(0), head: Int = START): ByteArray {
        val len = 2 + payload.size
        require(len <= 0xFFFF) { "payload too long" }
        val out = ByteArray(HEADER_SIZE + payload.size)
        out[0] = head.toByte(); out[1] = type.raw.toByte()
        out[2] = (len and 0xFF).toByte(); out[3] = (len shr 8).toByte()
        out[4] = (id and 0xFF).toByte(); out[5] = ((id shr 8) and 0xFF).toByte()
        payload.copyInto(out, HEADER_SIZE)
        return out
    }

    /** True if [b] starts with a plausible RACE header. */
    fun looksLikeRace(b: ByteArray): Boolean =
        b.size >= HEADER_SIZE && (b.u8(0) == START || b.u8(0) == START_FOTA) &&
            RaceType.of(b.u8(1)) != null && length(b) >= 2

    /** Decodes exactly one complete frame. */
    fun decode(b: ByteArray): RacePacket {
        // looksLikeRace + type/length, read once instead of three times.
        if (b.size < HEADER_SIZE || (b.u8(0) != START && b.u8(0) != START_FOTA)) throw RaceFrameError.NotRace
        val type = RaceType.of(b.u8(1)) ?: throw RaceFrameError.NotRace
        val len = length(b)
        if (len < 2) throw RaceFrameError.NotRace
        if (b.size != 4 + len) throw RaceFrameError.LengthMismatch(len, b.size - 4)
        return RacePacket(type, b.u16(4), b.copyOfRange(6, b.size))
    }

    /**
     * Id of the complete frame starting at [offset] and ending exactly at the
     * array end, else null. Header-only twin of [decodeOrNullAt] for callers
     * that need just the id/shape: no payload copy.
     */
    internal fun completeFrameIdAt(b: ByteArray, offset: Int): Int? {
        if (b.size - offset < HEADER_SIZE) return null
        if (b.u8(offset) != START && b.u8(offset) != START_FOTA) return null
        if (RaceType.of(b.u8(offset + 1)) == null) return null
        val len = b.u16(offset + 2)
        if (len < 2 || b.size - offset != 4 + len) return null
        return b.u16(offset + 4)
    }

    fun decodeOrNull(b: ByteArray): RacePacket? = try { decode(b) } catch (_: RaceFrameError) { null }

    /** Like [decodeOrNull] for a frame starting at [offset] (relay inner frame); one payload copy, no slice copy first. */
    internal fun decodeOrNullAt(b: ByteArray, offset: Int): RacePacket? {
        if (b.size - offset < HEADER_SIZE) return null
        if (b.u8(offset) != START && b.u8(offset) != START_FOTA) return null
        val type = RaceType.of(b.u8(offset + 1)) ?: return null
        val len = b.u16(offset + 2)
        if (len < 2 || b.size - offset != 4 + len) return null
        return RacePacket(type, b.u16(offset + 4), b.copyOfRange(offset + HEADER_SIZE, b.size))
    }

    internal fun length(b: ByteArray): Int = b.u16(2)
}

sealed class StreamItem {
    data class Packet(val packet: RacePacket) : StreamItem()
    class Junk(val bytes: ByteArray) : StreamItem()
    class Incomplete(val bytes: ByteArray) : StreamItem()
}

/**
 * Reassembles RACE frames from a byte stream (RFCOMM reads or notification values): one chunk may hold several
 * frames, one frame may span several chunks.
 */
class RaceStream {
    private var buffer = ByteArray(0)

    fun reset() {
        buffer = ByteArray(0)
    }

    fun feed(chunk: ByteArray): List<StreamItem> {
        val out = mutableListOf<StreamItem>()
        // A fresh header while a frame is incomplete: the old one is lost,
        // unless this chunk completes it. A relayed answer split exactly at
        // the inner frame's header looks like a fresh header but is the
        // continuation of the outer relay frame (name-copy reads hit this:
        // the outer frame was discarded and the partner answer never matched).
        if (buffer.isNotEmpty() && RaceFrame.looksLikeRace(chunk)) {
            val expected = if (RaceFrame.looksLikeRace(buffer)) 4 + RaceFrame.length(buffer) else null
            if (expected == null || buffer.size + chunk.size < expected) {
                out += StreamItem.Incomplete(buffer)
                buffer = ByteArray(0)
            }
        }
        // Walk with an offset instead of copying the remainder after every item
        // (was O(n^2) copies for a chunk holding several frames); the leftover
        // tail is copied once, and a packet copies only its payload.
        val data = if (buffer.isEmpty()) chunk else buffer + chunk
        var at = 0
        while (at < data.size) {
            if (data.u8(at) != RaceFrame.START && data.u8(at) != RaceFrame.START_FOTA) {
                var next = at + 1
                while (next < data.size && data.u8(next) != RaceFrame.START &&
                    data.u8(next) != RaceFrame.START_FOTA) next++
                out += StreamItem.Junk(data.copyOfRange(at, next))
                at = next
                continue
            }
            if (data.size - at < RaceFrame.HEADER_SIZE) break
            val len = data.u16(at + 2)
            val type = RaceType.of(data.u8(at + 1))
            if (type == null || len < 2) {
                out += StreamItem.Junk(data.copyOfRange(at, at + 1))
                at++
                continue
            }
            if (data.size - at < 4 + len) break
            out += StreamItem.Packet(
                RacePacket(type, data.u16(at + 4), data.copyOfRange(at + RaceFrame.HEADER_SIZE, at + 4 + len)))
            at += 4 + len
        }
        buffer = when {
            at >= data.size -> ByteArray(0)
            at == 0 && data === chunk -> chunk.copyOf()
            else -> data.copyOfRange(at, data.size)
        }
        return out
    }
}
