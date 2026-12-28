package io.github.ilay33.airrepsstudio.race.sound

import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.protocol.bytesOf
import io.github.ilay33.airrepsstudio.race.protocol.le16

/**
 * Custom EQ slots on the old PEQ layout (AB1562 / AB155x, e.g. the Max V3 TB), as the Airoha SDK saves them
 * (AirReps156X libpeq: MgrPeqData, PeqStageSaveCoef, PeqStageUpdatePeqSubset; docs/protocol.md → Max V3 TB).
 * Mirror of RaceKit's OldLayoutSlots.swift.
 *
 * Slot i (0…3): coefficients 0xF27C + i (the 0x0E03 payload without its leading 00, same block layout as the factory
 * keys 0xF260 + n). The slot is appended to the group list 0xF234 (the A2DP subset 0xF233 points to), then
 * 0x09FD 00 <key> and 0x0900 00 00 <index>. Approved by the maintainer 2026-12-15 for the function test's save trial
 * on the Max V3 TB. The experimental Max save (slots 1–2 only, [MAX_SAVE_SLOTS]) reuses exactly these keys behind
 * the picked-model + live-EQ + explicit-confirmation gate in BudsSession, with an exact [Backup] taken before any
 * write; general slot writes on unverified chips stay off. Headphones are a single unit: nothing is relayed to a
 * partner bud/cup.
 */
object OldLayoutSlots {
    const val COUNT = 4
    const val COEF_BASE = 0xF27C
    const val GROUP_LIST = 0xF234

    /** Slots the experimental Max save may write (1-based slot 1 and slot 2); slots 3–4 stay untouched. */
    val MAX_SAVE_SLOTS: IntRange = 0..1

    /** Most groups a well-formed old-layout list may hold (the outgoing guard's bound). */
    const val MAX_GROUPS = 8

    /**
     * "Clean Bass" for the experimental Max Bass Fix: a conservative curve laid over the factory tuning (the app
     * fits factory + these bands, like a custom EQ). Upstream's exact Bass Fix gains are not verified, so this is
     * labelled experimental in the UI: 60 Hz +3.0 dB Q0.9, 120 Hz +2.0 dB Q1.0, 250 Hz −1.5 dB Q1.1 (mud cut).
     */
    val CLEAN_BASS_BANDS: List<PEQBand> = listOf(
        PEQBand(60.0, 3.0, 0.9),
        PEQBand(120.0, 2.0, 1.0),
        PEQBand(250.0, -1.5, 1.1),
    )

    /**
     * Whether [bands] boost the bass enough that Clean Bass has something
     * to reduce. Without a bass boost it would change nothing, and the
     * UI says so instead of offering a pointless save.
     */
    fun cleanBassNeedsReduction(bands: List<PEQBand>): Boolean =
        bands.any { it.enabled && it.frequency in 40.0..300.0 && it.gain > 0.5 }

    /** What an unused slot reads as on the Max V3 TB (one zero byte); the trial writes it back when it undoes itself. */
    val EMPTY: ByteArray = bytesOf(0)

    /** Keys a group list may contain: the factory curves 0xF260…0xF265 and the custom slots. */
    private val groupKeys: Set<Int> = (0 until 6).map { 0xF260 + it }.toSet() + (0 until COUNT).map { COEF_BASE + it }

    fun coefKey(slot: Int): Int {
        require(slot in 0 until COUNT)
        return COEF_BASE + slot
    }

    internal fun isCoefKey(key: Int): Boolean = key - COEF_BASE in 0 until COUNT

    /** The slot's coefficients: the live `0x0E03` payload without its leading 00, in the rate order the Max accepts. */
    fun coefficientData(bands: List<PEQBand>, masterGain: Double = 0.0): ByteArray =
        AirohaPEQ.realtimePayload(bands, masterGain).let { it.copyOfRange(1, it.size) }

    /**
     * The group list with the slot appended as a group of its own (path 0), and the slot's 1-based `0x0900` index.
     * Null when the list is malformed or already holds the slot.
     */
    fun groupList(current: ByteArray, addingSlot: Int): Pair<ByteArray, Int>? {
        val groups = PEQSlots.parseGroupList(current)?.toMutableList() ?: return null
        val key = coefKey(addingSlot)
        if (groups.any { g -> g.any { it.key == key } }) return null
        groups += listOf(GroupEntry(0, key))
        return encodeGroupList(groups) to groups.size
    }

    private fun encodeGroupList(groups: List<List<GroupEntry>>): ByteArray {
        var out = le16(groups.size)
        for (g in groups) {
            out += le16(g.size)
            for (e in g) out += le16(e.path) + le16(e.key)
        }
        return out
    }

    /**
     * A group list the Max save may touch: 1…[MAX_GROUPS] groups, each one entry at path 0 holding a factory or
     * custom-slot key, no key twice. Anything else is malformed for our purposes and refused, never "fixed".
     */
    fun isWellFormedGroupList(data: ByteArray): Boolean {
        val groups = PEQSlots.parseGroupList(data) ?: return false
        if (groups.size !in 1..MAX_GROUPS) return false
        if (!groups.all { it.size == 1 && it[0].path == 0 && it[0].key in groupKeys }) return false
        return groups.map { it[0].key }.distinct().size == groups.size
    }

    /** The slot's 1-based `0x0900` group index in [data], null when the slot is not in the list (or it is malformed). */
    fun slotGroupIndex(data: ByteArray, slot: Int): Int? {
        if (!isWellFormedGroupList(data)) return null
        val key = coefKey(slot)
        val i = PEQSlots.parseGroupList(data)!!.indexOfFirst { it[0].key == key }
        return if (i < 0) null else i + 1
    }

    /**
     * The group list as it must look after saving [slot], and the slot's group index: unchanged when the slot is
     * already listed (overwriting it), appended when it is not. Null when the list is malformed or full.
     */
    fun groupListForSave(current: ByteArray, slot: Int): Pair<ByteArray, Int>? {
        if (!isWellFormedGroupList(current)) return null
        slotGroupIndex(current, slot)?.let { return current to it }
        val groups = PEQSlots.parseGroupList(current)!!
        if (groups.size >= MAX_GROUPS) return null
        return groupList(current, slot)
    }

    /** Coefficients that may be written back exactly: the empty marker or a structurally valid coefficient block. */
    fun isRestorableCoef(data: ByteArray): Boolean =
        data.contentEquals(EMPTY) ||
            OutgoingGuard.checkRealtimePEQ(bytesOf(0) + data) == null

    /**
     * Exact pre-write state of one Max slot: the group list and coefficient bytes as read, the selection that
     * played before, the list/group the save produces, and (once written) the coefficient bytes the save put
     * there. Restore writes [groupList]/[coef] back byte for byte and reselects [previousGroup].
     */
    class Backup(
        val slot: Int,
        /** Identity the experimental confirmation was given for (picked model + chip). */
        val identity: String,
        val groupList: ByteArray,
        val coef: ByteArray,
        val previousGroup: Int?,
        /** 1-based group index of the slot after the save. */
        val group: Int,
        /** Group list after the save (equal to [groupList] when the slot was already listed). */
        val groupListAfter: ByteArray,
        /** Coefficient bytes the save wrote; null until it has written (or when restored from storage). */
        val writtenCoef: ByteArray? = null,
    ) {
        fun withWrittenCoef(data: ByteArray): Backup =
            Backup(slot, identity, groupList, coef, previousGroup, group, groupListAfter, data)

        /** Why this backup may not be used, null when it is exact and self-consistent. */
        fun refusal(): String? {
            if (slot !in MAX_SAVE_SLOTS) return "slot ${slot + 1} is not a Max save slot"
            if (identity.isBlank()) return "backup has no device identity"
            if (!isWellFormedGroupList(groupList)) return "backed-up group list is malformed"
            if (!isRestorableCoef(coef)) return "backed-up slot coefficients are malformed"
            if (writtenCoef != null && !isRestorableCoef(writtenCoef)) return "written coefficients are malformed"
            val expected = groupListForSave(groupList, slot)
                ?: return "backed-up group list cannot hold slot ${slot + 1}"
            if (!expected.first.contentEquals(groupListAfter) || expected.second != group) {
                return "backup group list does not match its save result"
            }
            val groups = PEQSlots.parseGroupList(groupList)!!.size
            if (previousGroup != null && previousGroup !in 1..groups) {
                return "previous EQ selection $previousGroup is outside the backed-up group list"
            }
            return null
        }
    }

    /** What restoring [backup] may do given what the headphones hold now. */
    sealed interface RestoreDecision {
        /** Group list and coefficients already equal the backup (selection may still need restoring). */
        data object AlreadyRestored : RestoreDecision
        /** Current bytes are exactly the backup's or the save's: safe to write the backup back. */
        data object Restore : RestoreDecision
        /** Something else is there (changed since the save, or no backup of it): refuse, touch nothing. */
        data class Refuse(val reason: String) : RestoreDecision
    }

    fun restoreDecision(currentGroupList: ByteArray, currentCoef: ByteArray, backup: Backup): RestoreDecision {
        backup.refusal()?.let { return RestoreDecision.Refuse(it) }
        val listKnown = currentGroupList.contentEquals(backup.groupList) ||
            currentGroupList.contentEquals(backup.groupListAfter)
        if (!listKnown) return RestoreDecision.Refuse("EQ group list changed since the backup")
        val coefKnown = currentCoef.contentEquals(backup.coef) ||
            (backup.writtenCoef != null && currentCoef.contentEquals(backup.writtenCoef))
        if (!coefKnown) return RestoreDecision.Refuse("slot ${backup.slot + 1} changed since the backup")
        return if (currentGroupList.contentEquals(backup.groupList) && currentCoef.contentEquals(backup.coef)) {
            RestoreDecision.AlreadyRestored
        } else {
            RestoreDecision.Restore
        }
    }

    /** Result of checking a `0x0A01` write to an old-layout key. */
    internal sealed interface Verdict {
        data object NotOldLayout : Verdict
        data class Checked(val refusal: String?) : Verdict
    }

    internal fun checkWrite(key: Int, data: ByteArray): Verdict {
        if (isCoefKey(key)) {
            if (data.contentEquals(EMPTY)) return Verdict.Checked(null)
            return Verdict.Checked(OutgoingGuard.checkRealtimePEQ(bytesOf(0) + data)?.let { "invalid coefficients: $it" })
        }
        if (key == GROUP_LIST) {
            val groups = PEQSlots.parseGroupList(data)
            val ok = groups != null && groups.size in 1..MAX_GROUPS &&
                groups.all { it.size == 1 && it[0].path == 0 && it[0].key in groupKeys }
            return Verdict.Checked(if (ok) null else "invalid group list")
        }
        return Verdict.NotOldLayout
    }
}
