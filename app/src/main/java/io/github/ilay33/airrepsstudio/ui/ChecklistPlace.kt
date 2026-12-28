package io.github.ilay33.airrepsstudio.ui

import android.content.Context
import androidx.core.content.edit

/**
 * Where a help/setup checklist was left, remembered for about an hour across
 * closing and reopening it (or the app) instead of resetting to the start.
 * After the hour the saved place is stale and dropped, so a checklist opened
 * much later starts fresh. Stored in the existing "ui" preferences.
 *
 * Keys are namespaced per checklist, e.g. "setupGuide", "setupSteps",
 * "help" - the Help panel can save its expanded/check state the same way.
 */
internal object ChecklistPlace {
    private const val PREFS = "ui"
    private const val HOUR_MILLIS = 60L * 60 * 1000

    private fun fresh(context: Context, key: String): Boolean {
        val at = context.getSharedPreferences(PREFS, 0).getLong("$key.at", 0)
        return at > 0 && System.currentTimeMillis() - at < HOUR_MILLIS
    }

    /** The saved open/closed place, or [default] when none or older than an hour. */
    fun loadOpen(context: Context, key: String, default: Boolean = false): Boolean =
        if (fresh(context, key)) {
            context.getSharedPreferences(PREFS, 0).getBoolean("$key.open", default)
        } else default

    fun saveOpen(context: Context, key: String, open: Boolean) {
        context.getSharedPreferences(PREFS, 0).edit {
            putBoolean("$key.open", open)
            putLong("$key.at", System.currentTimeMillis())
        }
    }

    /** The saved step names (a back stack), or empty when none or older than an hour. */
    fun loadSteps(context: Context, key: String): List<String> =
        if (fresh(context, key)) {
            context.getSharedPreferences(PREFS, 0).getString("$key.steps", null)
                ?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        } else emptyList()

    fun saveSteps(context: Context, key: String, steps: List<String>) {
        context.getSharedPreferences(PREFS, 0).edit {
            putString("$key.steps", steps.joinToString(","))
            putLong("$key.at", System.currentTimeMillis())
        }
    }

    /** Forget the place (the checklist was finished, so it starts fresh next time). */
    fun clear(context: Context, key: String) {
        context.getSharedPreferences(PREFS, 0).edit {
            remove("$key.open")
            remove("$key.steps")
            remove("$key.at")
        }
    }
}
