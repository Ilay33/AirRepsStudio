package io.github.ilay33.airrepsstudio.race.firmware

import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.hexUpper
import io.github.ilay33.airrepsstudio.race.protocol.u16
import io.github.ilay33.airrepsstudio.race.protocol.u8
import io.github.ilay33.airrepsstudio.race.sound.from

/**
 * Test-build commands (AirReps Studio `testBuild.ts` / `nodCorrection.ts` /
 * `twoDevices.ts`): writes to setting 33 with values that setting does not
 * normally have. On every other firmware setting 33 is Conversation
 * Awareness, so [BudsSession] sends these only to the exact build that
 * knows them, and [OutgoingGuard.check] with a firmware context refuses
 * them everywhere else. The stateless guard can only allowlist the exact
 * values (see [OutgoingGuard]).
 */
object TestBuilds {
    /** Setting id the test commands ride on (decimal 33 = 0x21). */
    const val SETTING_ID = 33

    const val NOD_FIRMWARE = "V310.1.705.59.ULTRA.v1.8T8"
    const val NOD_TEST1_FIRMWARE = "V310.1.705.59.ULTRA.v1.9T1"
    const val NOD_SAVE_FIRMWARE = "V310.1.705.59.ULTRA.v1.9.0"
    const val TWO_DEVICES_FIRMWARE = "V310.1.705.59.ULTRA.v1.8T12"

    private val NOD_RE = Regex("""^V?310\.1\.705\.59\.ULTRA\.v1\.(8T8|9T1|9\.0)$""", RegexOption.IGNORE_CASE)
    private val NOD_SAVE_RE = Regex("""^V?310\.1\.705\.59\.ULTRA\.v1\.(9T1|9\.0)$""", RegexOption.IGNORE_CASE)
    private val TWO_RE = Regex("""^V?310\.1\.705\.59\.ULTRA\.v1\.8T12$""", RegexOption.IGNORE_CASE)

    /** Exactly ULTRA v1.8T8, v1.9T1 or finished v1.9.0 (nod), nothing else. */
    fun isNodFirmware(firmware: String?): Boolean =
        firmware != null && NOD_RE.matches(firmware.trim())

    /** Exactly the v1.9 family (Test 1 installed, or finished v1.9.0):
     * the only builds that can save/clear the correction. The pulled
     * Test 2 (v1.9T2) is not in the family and gets nothing. */
    fun savesNods(firmware: String?): Boolean =
        firmware != null && NOD_SAVE_RE.matches(firmware.trim())

    /** Exactly ULTRA v1.8T12 (two-devices test), nothing else. */
    fun isTwoDevicesFirmware(firmware: String?): Boolean =
        firmware != null && TWO_RE.matches(firmware.trim())
}

/**
 * Head-gesture (nod) correction, ULTRA v1.8T8, v1.9T1 and finished v1.9.0. Angles in
 * degrees by the line on the wearer's own clock: 12:30 to 6:30 is +15.
 * On v1.8T8 everything is kept in RAM: in the case, or switched off, it
 * is gone. The v1.9 family can also save it in both earbuds ([SAVE]); then only a
 * firmware update resets it. Everything is off until set.
 */
object NodCorrection {
    data class Setting(val upright: Boolean, val left: Int, val right: Int)

    /** What one earbud has saved (v1.9-family report only). */
    data class Saved(
        /** There is a saved correction. */
        val any: Boolean,
        /** What it uses is what it has saved, which may be nothing. */
        val same: Boolean,
        /** The last time it was told to save, it couldn't. */
        val failed: Boolean,
    )

    data class Report(
        /** The main earbud: it answers, and sends head movement to the phone. */
        val sideLeft: Boolean,
        val upright: Boolean,
        val right: Int,
        val left: Int,
        /** `upright` knows where down is; until then movement goes out unchanged. */
        val settled: Boolean,
        /** Movements this earbud changed since the last command of any kind. */
        val changed: Int,
        /** Null on v1.8T8, which can't save. */
        val savedOwn: Saved? = null,
        /** Null while the other earbud has not said anything yet. */
        val savedOther: Saved? = null,
    ) {
        val setting: Setting get() = Setting(upright, left, right)
    }

    val OFF = Setting(upright = false, left = 0, right = 0)

    /** Studio starting values (v2.4.2): upright off, left -35, right +15. */
    val DEFAULT = Setting(upright = false, left = -35, right = 15)
    const val MAX_DEGREES = 60
    const val STEP_DEGREES = 5

    /** Changes nothing, only answers (and re-shares values with the other bud). */
    const val ASK = 0xC0
    /** Both earbuds save what is in use (v1.9 family only). */
    const val SAVE = 0xC1
    /** Everything off in both earbuds, and nothing saved any more (v1.9 family only). */
    const val CLEAR = 0xC2
    const val UPRIGHT_ON = 0x81
    const val UPRIGHT_OFF = 0x80
    private const val RIGHT_ZERO = 0x4C
    private const val LEFT_ZERO = 0x6C
    private const val SETTLED_AT = 8

    /** Every setting-33 value the nod builds know. */
    val VALUES: Set<Int> = buildSet {
        add(ASK); add(UPRIGHT_ON); add(UPRIGHT_OFF)
        for (deg in -MAX_DEGREES..MAX_DEGREES step STEP_DEGREES) {
            add(RIGHT_ZERO + deg / STEP_DEGREES)
            add(LEFT_ZERO + deg / STEP_DEGREES)
        }
    }

    /** Save/clear, v1.9 family only; the guard refuses them on v1.8T8 too. */
    val SAVE_VALUES: Set<Int> = setOf(SAVE, CLEAR)

    /** Every nod value; the guard allowlists exactly these. */
    val ALL_VALUES: Set<Int> = VALUES + SAVE_VALUES

    fun isValidAngle(degrees: Int): Boolean =
        degrees in -MAX_DEGREES..MAX_DEGREES && degrees % STEP_DEGREES == 0

    /**
     * The command for each part that is given: upright, then right, then
     * left (upstream order). Null parts are left as they are.
     */
    fun commands(upright: Boolean? = null, left: Int? = null, right: Int? = null): List<Int> {
        fun angle(degrees: Int?, zero: Int): List<Int> {
            if (degrees == null) return emptyList()
            require(isValidAngle(degrees)) { "No such angle: $degrees" }
            return listOf(zero + degrees / STEP_DEGREES)
        }
        return buildList {
            if (upright != null) add(if (upright) UPRIGHT_ON else UPRIGHT_OFF)
            addAll(angle(right, RIGHT_ZERO))
            addAll(angle(left, LEFT_ZERO))
        }
    }

    /** Parts of [wanted] that [held] does not already have, as commands. */
    fun differenceCommands(wanted: Setting, held: Setting): List<Int> = commands(
        upright = wanted.upright.takeIf { it != held.upright },
        left = wanted.left.takeIf { it != held.left },
        right = wanted.right.takeIf { it != held.right },
    )

    fun isOff(s: Setting): Boolean = !s.upright && s.left == 0 && s.right == 0

    private fun saved(byte: Int): Saved = Saved(
        any = byte and 0x01 != 0,
        same = byte and 0x02 != 0,
        failed = byte and 0x80 != 0,
    )

    /** `0D 43 01 <side> <formula> <right> <left> <calm> <changed u16 LE>`,
     * or null. The v1.9 family adds `<saved here> <saved in the other earbud>`,
     * where `FF` means nobody knows the other one yet. */
    fun parseReport(payload: ByteArray): Report? {
        if (payload.size < 10) return null
        if (payload.u8(0) != 0x0D || payload.u8(1) != 0x43 || payload.u8(2) != 0x01) return null
        return Report(
            sideLeft = payload.u8(3) == 0,
            upright = payload.u8(4) == 1,
            right = payload[5].toInt(),
            left = payload[6].toInt(),
            settled = payload.u8(7) >= SETTLED_AT,
            changed = payload.u16(8),
            savedOwn = if (payload.size < 12) null else saved(payload.u8(10)),
            savedOther = if (payload.size < 12 || payload.u8(11) == 0xFF) null
                else saved(payload.u8(11)),
        )
    }
}

/**
 * Two-devices test, ULTRA v1.8T12 (Test 12) only; the Test 10/11 page
 * and line formats are gone. The buds send a `0D 44 03` line for every
 * step; three repairs can be switched one by one while they run:
 * A (kept from Test 11) asks a playing device again after one failure,
 * C gives the sound at once to play pressed on a still-open stream,
 * D stops a paused device resuming at a notification sound. Repair B
 * was removed and its letter is not reused. Switches are RAM-only and
 * per earbud: gone in the case, everything off until a round is chosen.
 */
object TwoDevices {
    data class Switches(val a: Boolean, val c: Boolean, val d: Boolean)

    /** The four rounds. Round 1 is v1.8.0 behaviour (all off). */
    val ROUNDS: Map<Int, Switches> = mapOf(
        1 to Switches(a = false, c = false, d = false),
        2 to Switches(a = false, c = true, d = false),
        3 to Switches(a = false, c = true, d = true),
        4 to Switches(a = true, c = true, d = true),
    )

    /** Changes nothing, only asks for a line. */
    const val ASK_LINE = 0xD4

    /** Every setting-33 value this build knows (A d0/d1, C d2/d3,
     * ask d4, D d5/d6); the guard allowlists exactly these. */
    val VALUES: Set<Int> = setOf(0xD0, 0xD1, 0xD2, 0xD3, ASK_LINE, 0xD5, 0xD6)

    /** Local log marker, never sent: the user pressed play and the
     * sound did not move (marks that moment in the test record). */
    const val STEP_MARKER = -1
    const val PLAY_DIDNT_MOVE_MARK = "MARK: I pressed play, but the sound didn't move"

    fun markerLine(): Line = Line(
        number = 0, ms = 0, step = STEP_MARKER, device = 0, detail = 0,
        productId = 0, devices = emptyList(), otherFollows = 0,
        linkState = 0, hasSound = 0,
        switches = Switches(a = false, c = false, d = false),
    )

    const val STEP_OPENS = 1
    const val STEP_CLOSES = 2
    const val STEP_SAYS = 3
    const val STEP_KEY = 4
    const val STEP_GETS_SOUND = 5
    const val STEP_OTHER_EARBUD = 6
    const val STEP_LINK = 7
    const val STEP_ANSWER = 8

    /** `0D 44 03` and 15 more bytes (18 in all). */
    const val LINE_BYTES = 18

    fun roundCommands(round: Int): List<Int> {
        val s = ROUNDS[round] ?: throw IllegalArgumentException("No such round: $round")
        return listOf(
            if (s.a) 0xD1 else 0xD0,
            if (s.c) 0xD3 else 0xD2,
            if (s.d) 0xD6 else 0xD5,
        )
    }

    enum class Player { STOPPED, PLAYING, PAUSED, UNKNOWN }

    data class DeviceState(
        val connected: Boolean,
        /** What the device says itself. */
        val player: Player,
        /** It has a stream open, whether or not it can be heard. */
        val open: Boolean,
        /** It would like the sound and does not have it. */
        val waits: Boolean,
        /** The earbuds mean to tell it "play" later. */
        val playLater: Boolean,
        /** Its stream is the one being decoded. */
        val decoded: Boolean,
    )

    data class Line(
        /** Counts up line to line, wraps after 255. */
        val number: Int,
        /** Milliseconds since this earbud started (24 bits, wraps ~4.5 h). */
        val ms: Int,
        val step: Int,
        /** 1 to 3, or 0 for none. Numbers can move up on disconnect. */
        val device: Int,
        val detail: Int,
        /** Of [device], or 0 when the earbuds don't know it. */
        val productId: Int,
        val devices: List<DeviceState>,
        /** Device the link to the other earbud is meant for, or 0. */
        val otherFollows: Int,
        val linkState: Int,
        /** Device that has the sound, or 0. */
        val hasSound: Int,
        val switches: Switches,
    ) {
        /** One bud plays one device while the other waits for another: silent. */
        val earbudsApart: Boolean
            get() = otherFollows != 0 && hasSound != 0 && otherFollows != hasSound
    }

    private fun deviceState(byte: Int): DeviceState = DeviceState(
        connected = byte and 0x80 != 0,
        player = Player.entries[byte and 3],
        open = byte and 0x04 != 0,
        waits = byte and 0x08 != 0,
        playLater = byte and 0x10 != 0,
        decoded = byte and 0x20 != 0,
    )

    /**
     * One `0D 44 03` line (18 bytes), or null for anything else; the
     * Test 10/11 formats (other third bytes) are not parsed any more.
     * Layout after the 3-byte start: number, ms24 LE, step, device,
     * detail, productId u16 LE, 3 device-state bytes,
     * otherFollows|linkState<<4, hasSound, switches (A=1, C=2, D=4).
     */
    fun parseLine(payload: ByteArray): Line? {
        if (payload.size < LINE_BYTES) return null
        if (payload.u8(0) != 0x0D || payload.u8(1) != 0x44 || payload.u8(2) != 0x03) return null
        val p = 2 // upstream indexes from here: p[1] is payload[3], etc.
        return Line(
            number = payload.u8(p + 1),
            ms = payload.u8(p + 2) or (payload.u8(p + 3) shl 8) or (payload.u8(p + 4) shl 16),
            step = payload.u8(p + 5),
            device = payload.u8(p + 6),
            detail = payload.u8(p + 7),
            productId = payload.u16(p + 8),
            devices = listOf(
                deviceState(payload.u8(p + 10)),
                deviceState(payload.u8(p + 11)),
                deviceState(payload.u8(p + 12)),
            ),
            otherFollows = payload.u8(p + 13) and 0x0F,
            linkState = payload.u8(p + 13) shr 4,
            hasSound = payload.u8(p + 14),
            switches = Switches(
                a = payload.u8(p + 15) and 1 != 0,
                c = payload.u8(p + 15) and 2 != 0,
                d = payload.u8(p + 15) and 4 != 0,
            ),
        )
    }

    /** Only the line that belongs to a command (step = answer). */
    fun parseAnswer(payload: ByteArray): Line? =
        parseLine(payload)?.takeIf { it.step == STEP_ANSWER }

    /** Milliseconds from one line of the same earbud to a later one. */
    fun msBetween(from: Line, to: Line): Int = (to.ms - from.ms) and 0xFFFFFF

    /**
     * Devices once the step is done: states in a line are from before an
     * opened/closed stream.
     */
    fun devicesNow(line: Line): List<DeviceState> = line.devices.mapIndexed { i, state ->
        if (i + 1 != line.device) state
        else when (line.step) {
            STEP_OPENS -> state.copy(open = true)
            STEP_CLOSES -> state.copy(open = false, waits = false, decoded = false)
            else -> state
        }
    }

    fun switchesInWords(s: Switches): String =
        "A ${if (s.a) "on" else "off"}, C ${if (s.c) "on" else "off"}, " +
            "D ${if (s.d) "on" else "off"}"

    /** One line in English, for whoever reads the measurement. */
    fun lineInWords(line: Line): String {
        if (line.step == STEP_MARKER) return PLAY_DIDNT_MOVE_MARK
        val who = if (line.device != 0) {
            "device ${line.device}" +
                if (line.productId != 0) " (0x${hexUpper(line.productId, 4)})" else ""
        } else "no device"
        val stepWords = when (line.step) {
            STEP_OPENS -> "$who opens its stream" +
                (if (line.detail and 1 != 0) ", was open already" else "") +
                (if (line.detail and 2 != 0) ", was to play later" else "")
            STEP_CLOSES -> "$who closes its stream"
            STEP_SAYS -> "$who says: ${Player.entries[line.detail and 3].name.lowercase()}" +
                if (line.detail and 0x10 != 0) ", change A gives it the sound" else ""
            STEP_KEY -> "$who is told: ${KEYS[line.detail] ?: "0x${hexUpper(line.detail, 2)}"}"
            STEP_GETS_SOUND -> "$who gets the sound"
            STEP_OTHER_EARBUD -> "other earbud is told: " +
                "${if (line.detail and 0x0F == 1) "stop" else "start"} $who, " +
                "link ${LINK[line.detail shr 4] ?: "0x${hexUpper(line.detail, 2)}"}"
            STEP_LINK -> "link to the other earbud for $who: " +
                (LINK[line.detail shr 4] ?: "0x${hexUpper(line.detail, 2)}")
            STEP_ANSWER -> "answer"
            else -> "step ${line.step}, $who, 0x${hexUpper(line.detail, 2)}"
        }
        val devices = line.devices.mapIndexedNotNull { i, d ->
            if (!d.connected) null else listOfNotNull(
                "${i + 1} ${d.player.name.lowercase()}",
                "open".takeIf { d.open },
                "waits".takeIf { d.waits },
                "play later".takeIf { d.playLater },
                "decoded".takeIf { d.decoded },
            ).joinToString(" ")
        }
        val link = if (line.linkState == 3) "" else " (link ${line.linkState})"
        return (listOf(stepWords) + devices + listOf(
            "sound ${if (line.hasSound != 0) line.hasSound else "none"}, " +
                "other earbud ${if (line.otherFollows != 0) line.otherFollows else "none"}$link",
            switchesInWords(line.switches),
        )).joinToString(" | ")
    }

    private val KEYS = mapOf(
        0x44 to "play", 0x45 to "stop", 0x46 to "pause",
        0x4B to "next", 0x4C to "previous",
    )
    private val LINK = mapOf(4 to "off", 5 to "on its way", 6 to "on")
}
