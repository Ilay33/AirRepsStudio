package io.github.ilay33.airrepsstudio.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import io.github.ilay33.airrepsstudio.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Compose tokens transcribed from AirReps-iOS v0.1.0 NativeUI.swift and Aura.swift. */
internal object StudioDesign {
    val accent = Color(0xFF18879B)
    val coral = Color(0xFFF84A32)
    val good = Color(0xFF29A86B)
    val dark: Boolean get() = Appearance.resolvedDark.value
    val text: Color get() = if (dark) Color.White else Color(0xFF111417)
    // Transparent in Aura look so the aura shows through.
    val background: Color get() = if (Appearance.style.value == AppStyle.AURA) Color.Transparent else if (dark) Color(0xFF080A0B) else Color(0xFFF2F4F5)
    val card: Color get() = text.copy(alpha = .08f)
    val capsule: Color get() = text.copy(alpha = .12f)
    val secondary: Color get() = text.copy(alpha = .62f)
    val border: Color get() = text.copy(alpha = .10f)
    val glassFill: Color get() = if (dark) Color(0xFF202124).copy(alpha = .34f) else Color.White.copy(alpha = .55f)
    val glassHighlight: Color get() = text.copy(alpha = .24f)
    val glassEdge: Color get() = text.copy(alpha = .16f)
    val glassInnerGlow: Color get() = text.copy(alpha = .07f)
    val rainbow = listOf(
        Color(0xFF4EC8E8).copy(alpha = .30f), Color(0xFFA184F5).copy(alpha = .24f),
        Color(0xFFFF8495).copy(alpha = .26f), Color(0xFFFFD47E).copy(alpha = .20f),
        Color(0xFF4EC8E8).copy(alpha = .30f),
    )
}

/** Frosted translucent panel with a soft tint glow and specular edge. */
@Composable
internal fun StudioGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val edgeProgress by animateFloatAsState(
        if (selected) 1f else 0f,
        spring(dampingRatio = .78f, stiffness = 420f),
        label = "glass-edge",
    )
    val edge = Brush.linearGradient(
        if (edgeProgress > .5f) StudioDesign.rainbow else listOf(StudioDesign.glassEdge, StudioDesign.glassHighlight, StudioDesign.glassEdge)
    )
    Box(
        modifier.shadow(16.dp, shape, clip = false).clip(shape)
            .background(StudioDesign.glassFill)
            .border(1.dp, edge, shape),
    ) {
        // This softly blurs the tint layer on API 31+; on older supported Android
        // versions it falls back to the translucent fill and highlights below.
        Box(
            Modifier.matchParentSize().graphicsLayer { alpha = .72f }
                .blur(if (android.os.Build.VERSION.SDK_INT >= 31) 18.dp else 0.dp)
                .background(Brush.linearGradient(listOf(
                    StudioDesign.accent.copy(alpha = .20f), Color.White.copy(alpha = .10f),
                    StudioDesign.coral.copy(alpha = .12f), Color.Transparent,
                )))
        )
        // A broad, low-contrast sheen catches the upper rim and gives the
        // translucent fill a curved-glass read without obscuring text.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = .105f),
                    .18f to StudioDesign.glassInnerGlow,
                    .58f to Color.Transparent,
                    1f to Color.Black.copy(alpha = .10f),
                ),
            ),
        )
        Box(Modifier.matchParentSize().padding(top = 1.dp).border(1.dp, Color.White.copy(alpha = .075f), shape))
        content()
    }
}

@Composable
internal fun StudioTabBar(selectedTab: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val fontScale = LocalDensity.current.fontScale
    val barHeight = if (fontScale >= 1.35f) 92.dp else 78.dp
    val tabs = listOf(
        Triple(stringResource(R.string.studio_tab_controls), Icons.Rounded.Tune, 0),
        Triple(stringResource(R.string.studio_tab_eq), Icons.Rounded.Equalizer, 1),
        Triple(stringResource(R.string.studio_tab_identity), Icons.Rounded.Badge, 2),
        Triple(stringResource(R.string.studio_tab_firmware), Icons.Rounded.Bolt, 3),
        Triple(stringResource(R.string.studio_tab_advanced), Icons.Rounded.BugReport, 4),
    )
    // In RTL the Row lays tabs out right-to-left, so the glass pill's
    // left-based offset must mirror the selected index.
    val visualIndex = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
        tabs.lastIndex - selectedTab
    } else {
        selectedTab
    }
    Box(modifier.height(barHeight)) {
        // A faint, diffuse accent below the bar separates it from the page and
        // makes the glass capsule feel suspended above the system navigation area.
        Box(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 5.dp)
                .offset(y = 5.dp).blur(18.dp)
                .background(StudioDesign.accent.copy(alpha = .22f), CircleShape),
        )
        StudioGlassSurface(Modifier.fillMaxSize(), CircleShape) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
            val itemWidth = maxWidth / tabs.size
            val animatedIndex by animateFloatAsState(
                visualIndex.toFloat(), spring(dampingRatio = .76f, stiffness = 360f), label = "tab-glass-pill",
            )
            Box(
                Modifier.offset { IntOffset((itemWidth.roundToPx() * animatedIndex).roundToInt(), 0) }
                    .width(itemWidth).fillMaxSize().clip(RoundedCornerShape(percent = 50))
                    .background(StudioDesign.text.copy(alpha = .14f))
                    .border(1.dp, StudioDesign.glassHighlight, RoundedCornerShape(percent = 50))
            )
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEach { (title, icon, index) ->
                    Column(
                        Modifier.weight(1f).fillMaxSize().clip(CircleShape)
                            .clickableTab(title, index == selectedTab) { onSelect(index) }
                            .padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        val tint = if (index == selectedTab) StudioDesign.accent else StudioDesign.secondary
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(2.dp))
                        Text(title, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
            }
        }
    }
}

private fun Modifier.clickableTab(title: String, isSelected: Boolean, onClick: () -> Unit): Modifier =
    clickable(role = Role.Tab, onClick = onClick).semantics(mergeDescendants = true) {
        contentDescription = "$title tab"
        selected = isSelected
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
            onPrimaryContainer = StudioDesign.text,
            secondary = StudioDesign.accent,
            onSecondary = Color.White,
            tertiary = StudioDesign.coral,
            onTertiary = Color.White,
            background = StudioDesign.background,
            onBackground = StudioDesign.text,
            surface = if (StudioDesign.dark) Color(0xFF141619).copy(alpha = .88f) else Color(0xFFF7F9FA).copy(alpha = .88f),
            onSurface = StudioDesign.text,
            surfaceVariant = StudioDesign.card,
            surfaceContainerLowest = if (StudioDesign.dark) Color(0xFF0B0D0F).copy(alpha = .72f) else Color(0xFFFFFFFF).copy(alpha = .72f),
            surfaceContainerLow = if (StudioDesign.dark) Color(0xFF141619).copy(alpha = .78f) else Color(0xFFF7F9FA).copy(alpha = .78f),
            surfaceContainer = if (StudioDesign.dark) Color(0xFF1A1C20).copy(alpha = .82f) else Color(0xFFEEF2F3).copy(alpha = .82f),
            surfaceContainerHigh = if (StudioDesign.dark) Color(0xFF222428).copy(alpha = .84f) else Color(0xFFE6ECEE).copy(alpha = .84f),
            surfaceContainerHighest = if (StudioDesign.dark) Color(0xFF292B30).copy(alpha = .86f) else Color(0xFFDDE6E8).copy(alpha = .86f),
            onSurfaceVariant = StudioDesign.secondary,
            outline = StudioDesign.border,
            outlineVariant = StudioDesign.border,
            secondaryContainer = StudioDesign.accent.copy(alpha = .22f),
            onSecondaryContainer = StudioDesign.text,
            tertiaryContainer = StudioDesign.coral.copy(alpha = .22f),
            onTertiaryContainer = StudioDesign.text,
            inverseSurface = StudioDesign.text,
            inverseOnSurface = StudioDesign.background,
            scrim = Color.Black.copy(alpha = .55f),
        ),
        shapes = androidx.compose.material3.Shapes(
            small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp)),
        content = content,
    )
}

/** Liquid-glass dialog: translucent surface, specular edge, pill buttons via content. */
@Composable
internal fun GlassDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(28.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}
