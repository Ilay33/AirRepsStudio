package io.github.janhurn9400.flyeq.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Compose tokens transcribed from AirReps-iOS v0.1.0 NativeUI.swift and Aura.swift. */
internal object StudioDesign {
    val accent = Color(0xFF18879B)
    val coral = Color(0xFFF84A32)
    val good = Color(0xFF29A86B)
    val background = Color(0xFF080A0B)
    val card = Color.White.copy(alpha = .115f)
    val capsule = Color.White.copy(alpha = .17f)
    val secondary = Color.White.copy(alpha = .62f)
    val border = Color.White.copy(alpha = .10f)
}

/** Palette bridge for retained FlyEQ screens, keeping their behavior and localizing visual changes. */
@Composable
internal fun StudioPalette(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    MaterialTheme(
        colorScheme = base.copy(
            primary = StudioDesign.accent,
            onPrimary = Color.White,
            primaryContainer = StudioDesign.accent.copy(alpha = .24f),
            onPrimaryContainer = Color.White,
            secondary = StudioDesign.good,
            onSecondary = Color.White,
            tertiary = StudioDesign.coral,
            onTertiary = Color.White,
            surface = StudioDesign.background,
            surfaceVariant = StudioDesign.card,
            onSurfaceVariant = StudioDesign.secondary,
            outlineVariant = StudioDesign.border,
        ),
        content = content,
    )
}
