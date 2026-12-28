package io.github.ilay33.airrepsstudio.race.protocol

/**
 * Safety gate for the experimental Huilian / HR / Bluetrum controls and Max flashing
 * (AirReps Studio v1.19.0 protocols, not hardware-verified in this app).
 *
 * A write may only run when ALL of these hold, checked again at the point of execution
 * in [BudsSession], not only in the UI:
 *  1. a read-only probe identified a known family/model/chip (unknown hardware stays read-only),
 *  2. the user explicitly confirmed the experimental dialog for that exact identity
 *     ([ExperimentalConfirmation] carries the identity it was given for; a different
 *     device or a re-probe with another identity does not reuse it),
 *  3. the frame passes the family's exact-shape write allowlist,
 *  4. read-before-write succeeded and, where the protocol allows, read-back verifies;
 *     any failure stops — no retry of a failed write.
 */
enum class ExperimentalFamily { HUILIAN, HR, BLUETRUM, MAX }

/** The user's explicit experimental confirmation, bound to one probed identity. */
data class ExperimentalConfirmation(
    val family: ExperimentalFamily,
    /** Identity from the read-only probe (model / CB value / EQ caps / project). */
    val identity: String,
    val confirmed: Boolean = true,
)

object ExperimentalGate {
    /** Throws [BudsError.Blocked] unless [confirmation] is an explicit yes for this family+identity. */
    fun requireConfirmed(
        confirmation: ExperimentalConfirmation?,
        family: ExperimentalFamily,
        identity: String?,
    ) {
        if (identity.isNullOrBlank()) {
            throw BudsError.Blocked("experimental $family: device identity not confirmed by read-only probe")
        }
        if (confirmation == null || !confirmation.confirmed) {
            throw BudsError.Blocked("experimental $family: explicit confirmation required")
        }
        if (confirmation.family != family || confirmation.identity != identity) {
            throw BudsError.Blocked("experimental $family: confirmation was for a different device")
        }
    }
}
