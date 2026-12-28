package io.github.ilay33.airrepsstudio.widget

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.text.TextUtils
import android.view.View
import io.github.ilay33.airrepsstudio.race.protocol.Level

/**
 * Direction of the language chosen for the app (per-app locale), not the launcher/system:
 * Hebrew app = RTL like in the app, English app = LTR even on a Hebrew launcher.
 * No per-app choice means the app follows the system, so fall back to its configuration.
 */
internal fun appIsRtl(context: Context): Boolean {
    val locale = if (Build.VERSION.SDK_INT >= 33) {
        context.getSystemService(LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)
    } else null
    val effective = locale ?: context.resources.configuration.locales.takeIf { !it.isEmpty }?.get(0)
    return effective?.let { TextUtils.getLayoutDirectionFromLocale(it) == View.LAYOUT_DIRECTION_RTL }
        ?: (context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL)
}

/** Keep the last separately reported readings available to the widget while the app reconnects. */
internal fun WidgetSnapshot.withLastKnownBattery(previous: WidgetSnapshot): WidgetSnapshot =
    if (connected) this else copy(
        left = previous.left,
        right = previous.right,
        case = previous.case,
        noise = noise ?: previous.noise,
    )

/** Compact but explicit battery presentation shared by the home widget and Quick Settings tile. */
internal fun widgetBatterySummary(left: Level?, right: Level?, case: Level?): String =
    listOf("L ${batteryValue(left)}", "R ${batteryValue(right)}", "Case ${batteryValue(case)}")
        .joinToString(" · ")

/** Short form sized for the two-line system Quick Settings tile. `C` means case. */
internal fun tileBatterySummary(left: Level?, right: Level?, case: Level?): String =
    listOf("L${batteryValue(left)}", "R${batteryValue(right)}", "C${batteryValue(case)}")
        .joinToString(" ")

private fun batteryValue(level: Level?): String = level
    ?.takeIf { it.percent in 0..100 }
    ?.let { "${it.percent}%${if (it.charging) "⚡" else ""}" }
    ?: "–"
