package io.github.ilay33.airrepsstudio.race.device

import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.sound.PEQSlots

/**
 * Whether a saved serial may be offered for restore (write-back) at all.
 *
 * A serial longer than the firmware accepts can still be kept for
 * matching a pair across updates, but it must never be offered as a
 * restore: the write would be rejected ([PEQSlots.checkIdentityWrite] /
 * [BudsSession.labWriteIdentity]), or worse, stored and then dropped by
 * the firmware's identity copy (12 bytes in `0xFB01` are sent to the
 * phone, 13 are not — upstream `identityRules`).
 *
 * Limits mirror the write path: main serial `0xFB01` at most 12, L/R
 * serials `0xFB17`/`0xFB18` at most 12 on S705 and 18 on S865. With an
 * unknown project the L/R limit is the conservative 12, so no over-long
 * restore is offered before the project is known. Length alone is not
 * enough: the value must also be one the write guard accepts (10..max
 * printable ASCII, no spaces), or the offer could never be carried out.
 */
object SerialRestore {
    const val MAIN_KEY = 0xFB01
    const val LEFT_KEY = 0xFB17
    const val RIGHT_KEY = 0xFB18

    /** Longest main serial that works on every model (upstream SERIAL_MAX_LEN). */
    const val MAIN_MAX = 12

    /** Max length for [key] on [project], or null for a non-serial key. */
    fun maxLength(key: Int, project: String?): Int? = when (key) {
        MAIN_KEY -> MAIN_MAX
        LEFT_KEY, RIGHT_KEY -> if (project?.uppercase() == "S865") 18 else 12
        else -> null
    }

    /**
     * True only when [serial] can actually be written back to [key] on
     * [project]. Null, blank, over-long, too short, or non-printable
     * values are not restorable and must not be offered.
     */
    fun isSerialRestorable(serial: String?, key: Int = MAIN_KEY, project: String? = null): Boolean {
        val max = maxLength(key, project) ?: return false
        if (serial == null) return false
        if (serial.length !in 10..max) return false
        return serial.all { it.code in 0x21..0x7E }
    }

    /** Byte form, as read from / saved for an NVKEY. Strict ASCII, no trimming. */
    fun isSerialRestorable(serial: ByteArray?, key: Int = MAIN_KEY, project: String? = null): Boolean {
        if (serial == null) return false
        if (serial.any { (it.toInt() and 0xFF) !in 0x21..0x7E }) return false
        return isSerialRestorable(String(serial, Charsets.US_ASCII), key, project)
    }
}
