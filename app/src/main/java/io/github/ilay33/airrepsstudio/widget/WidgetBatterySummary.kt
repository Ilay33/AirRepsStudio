package io.github.ilay33.airrepsstudio.widget

import io.github.ilay33.airrepsstudio.race.Level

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
