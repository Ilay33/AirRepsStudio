package io.github.ilay33.airrepsstudio.race.firmware

/**
 * Huilian update safety rules (Studio 2.4.7 #124, 2.4.8 recovery wording),
 * kept as pure models so they are ready and tested before any Huilian
 * install flow exists here.
 *
 * This does not enable Huilian flashing: there is no transport, no command
 * is sent, and huilian_*.up packages stay not installable in this app.
 * The install path remains Airoha-only.
 */
object HuilianSafety {

    // ---- Package layout check -------------------------------------------

    /** The index must sit at this offset in a Huilian .up package. */
    const val REQUIRED_INDEX_POSITION = 0x3000L

    /** The transfer region must cover at least this many bytes. */
    const val MIN_TRANSFER_REGION_LENGTH = 0xD000L

    /**
     * Layout facts read from a Huilian package header by a future parser.
     * There is no .up header parser in the app yet, so callers supply the
     * values; this type only carries them into [checkLayout].
     */
    data class PackageLayout(
        val indexPosition: Long,
        val transferRegionStart: Long,
        val transferRegionLength: Long,
        /** Size of the OTAP region the transfer region must fit inside. */
        val otapSize: Long,
    )

    /** [refusalDetail] is null only when [allowed] is true. */
    data class LayoutVerdict(val allowed: Boolean, val refusalDetail: String?)

    /**
     * Refuse a Huilian package whose layout is not the known-safe shape:
     * index at 0x3000, a transfer region of at least 0xD000 bytes, and the
     * whole transfer region inside OTAP. A refusal always says which rule
     * failed, with the values seen, so it can be shown or logged as-is.
     */
    fun checkLayout(layout: PackageLayout): LayoutVerdict {
        fun refuse(detail: String) = LayoutVerdict(allowed = false, refusalDetail = detail)
        if (layout.indexPosition != REQUIRED_INDEX_POSITION) {
            return refuse(
                "Huilian package refused: index position " +
                    hex(layout.indexPosition) + " is not " +
                    hex(REQUIRED_INDEX_POSITION) + ". Nothing was written."
            )
        }
        if (layout.transferRegionLength < MIN_TRANSFER_REGION_LENGTH) {
            return refuse(
                "Huilian package refused: transfer region length " +
                    hex(layout.transferRegionLength) + " is below " +
                    hex(MIN_TRANSFER_REGION_LENGTH) + ". Nothing was written."
            )
        }
        // Overflow-safe form of transferRegionStart + transferRegionLength > otapSize.
        if (layout.transferRegionStart < 0 || layout.otapSize < 0 ||
            layout.transferRegionStart > layout.otapSize - layout.transferRegionLength
        ) {
            return refuse(
                "Huilian package refused: transfer region " +
                    hex(layout.transferRegionStart) + " + " +
                    hex(layout.transferRegionLength) + " runs past OTAP size " +
                    hex(layout.otapSize) + ". Nothing was written."
            )
        }
        return LayoutVerdict(allowed = true, refusalDetail = null)
    }

    private fun hex(value: Long): String =
        if (value < 0) "-0x" + (-value).toString(16).uppercase()
        else "0x" + value.toString(16).uppercase()

    // ---- Tuning-copy retention ------------------------------------------

    /** At most this many saved tuning copies are kept. */
    const val MAX_TUNING_COPIES = 40

    /**
     * One saved tuning copy. [spare] means its restart is unconfirmed:
     * the copy is only a spare until the restart is acknowledged, and it
     * is the first kind evicted when the cap is hit.
     */
    data class TuningCopy(val id: String, val spare: Boolean = false)

    /**
     * Retention for saved tuning copies, oldest first. Pure model: the
     * caller stores the payloads, this only decides what is kept.
     *
     * - Capped at [MAX_TUNING_COPIES]; over the cap the oldest spare copy
     *   goes first, and only when there is no spare does the oldest copy
     *   of any kind go.
     * - A copy becomes spare when the link closes or the reboot stage is
     *   reached, because its restart is then unconfirmed.
     * - A copy is forgotten only on an acknowledged restart; asking to
     *   forget without that acknowledgement keeps it.
     */
    class TuningCopyRetention(initial: List<TuningCopy> = emptyList()) {
        private val kept = ArrayList<TuningCopy>(initial)

        init { trimToCap() }

        /** Kept copies, oldest first. */
        val copies: List<TuningCopy> get() = kept.toList()

        fun add(copy: TuningCopy) {
            kept.removeAll { it.id == copy.id }
            kept += copy
            trimToCap()
        }

        /** Link closed before the restart was confirmed: mark spare. */
        fun onLinkClosed(id: String) = markSpare(id)

        /** Reboot stage reached, restart still unconfirmed: mark spare. */
        fun onRebootStage(id: String) = markSpare(id)

        private fun markSpare(id: String) {
            val index = kept.indexOfFirst { it.id == id }
            if (index >= 0) kept[index] = kept[index].copy(spare = true)
        }

        /**
         * Forget [id] only when its restart was acknowledged. Returns
         * true when the copy was actually forgotten.
         */
        fun forget(id: String, restartAcknowledged: Boolean): Boolean {
            if (!restartAcknowledged) return false
            return kept.removeAll { it.id == id }
        }

        private fun trimToCap() {
            while (kept.size > MAX_TUNING_COPIES) {
                val spareIndex = kept.indexOfFirst { it.spare }
                kept.removeAt(if (spareIndex >= 0) spareIndex else 0)
            }
        }
    }

    // ---- Drop-before-erase state ----------------------------------------

    /** PREPARE command; its acknowledgement erases nothing. */
    const val COMMAND_PREPARE = 0x81

    /** METADATA command; this is the step that erases. */
    const val COMMAND_METADATA = 0x82

    enum class UpdateStage { NOT_STARTED, PREPARED, METADATA_SENT }

    /** What a dropped link means at the current stage. */
    enum class DropOutcome {
        /** Dropped before METADATA: nothing installed, nothing half-written. */
        NOTHING_INSTALLED,

        /** Dropped at or after METADATA: erasing had begun, recover by reinstalling. */
        RECOVERY_NEEDED,
    }

    /**
     * Tracks how far a Huilian update got, for drop handling only. The
     * PREPARE (0x81) acknowledgement erases nothing; METADATA (0x82) is
     * the erasing step. So a drop before METADATA means nothing was
     * installed and nothing is half-written, and only a drop at or after
     * METADATA needs the recovery wording.
     */
    class DropBeforeEraseState {
        var stage: UpdateStage = UpdateStage.NOT_STARTED
            private set

        /** True once METADATA has gone out and erasing may have begun. */
        val eraseMayHaveBegun: Boolean get() = stage == UpdateStage.METADATA_SENT

        fun onPrepareAcknowledged() {
            if (stage == UpdateStage.NOT_STARTED) stage = UpdateStage.PREPARED
        }

        fun onMetadataSent() {
            stage = UpdateStage.METADATA_SENT
        }

        /** Feed an acknowledged command byte; unknown commands change nothing. */
        fun onCommandAcknowledged(command: Int) {
            when (command) {
                COMMAND_PREPARE -> onPrepareAcknowledged()
                COMMAND_METADATA -> onMetadataSent()
            }
        }

        fun dropOutcome(): DropOutcome =
            if (eraseMayHaveBegun) DropOutcome.RECOVERY_NEEDED
            else DropOutcome.NOTHING_INSTALLED
    }
}
