package io.github.ilay33.airrepsstudio.ui
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import io.github.ilay33.airrepsstudio.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.runtime.compositionLocalOf
import com.kyant.backdrop.effects.blur as backdropBlur

internal val LocalStudioBackdrop = compositionLocalOf<Backdrop?> { null }
internal val LocalControlBackdrop = compositionLocalOf<Backdrop?> { null }

/** Compose tokens transcribed from AirReps-iOS v0.1.0 NativeUI.swift and Aura.swift. */
internal object StudioDesign {
    /** Brand teal in the Standard look; in Aura it follows the picked aura colour (set by rememberAppLook). */
    val brandAccent = Color(0xFF18879B)
    var accentState by mutableStateOf(brandAccent)
    val accent: Color get() = accentState
    val coral = Color(0xFFF84A32)
    val good = Color(0xFF29A86B)
    // Status colours in one place (Home buds/case, warnings, errors):
    // open = case awake/reporting, connected, charging, updating.
    val statusOpen = Color(0xFF4EC8E8)
    val statusConnected = good
    val statusCharging = Color(0xFFED9E21)
    val statusUpdating = Color(0xFFA184F5)
    val statusUnknown = Color(0xFF9A9A9D)
    val warning = Color(0xFFFFB340)
    val danger = Color(0xFFF2555A)
    var darkState by mutableStateOf(true)
    var auraState by mutableStateOf(false)
    val dark: Boolean get() = darkState
    val text: Color get() = if (dark) Color.White else Color(0xFF111417)
    // Transparent in Aura look so the aura shows through.
    val background: Color get() = if (auraState) Color.Transparent else if (dark) Color(0xFF080A0B) else Color(0xFFF2F4F5)
    val card: Color get() = text.copy(alpha = .08f)
    val capsule: Color get() = text.copy(alpha = .12f)
    val secondary: Color get() = text.copy(alpha = .62f)
    val border: Color get() = text.copy(alpha = .10f)
    val glassFill: Color get() = if (dark) Color(0xFF202124).copy(alpha = .34f) else Color.White.copy(alpha = .55f)
    val glassHighlight: Color get() = text.copy(alpha = .24f)
    val glassEdge: Color get() = text.copy(alpha = .16f)
    val glassInnerGlow: Color get() = text.copy(alpha = .07f)
    // Battery ring track/label follow light/dark instead of fixed dark greys.
    val ringTrack: Color get() = if (dark) Color(0xFF29292C) else Color(0xFFD8DEE2)
    val ringText: Color get() = if (dark) Color(0xFF9A9A9D) else Color(0xFF5B666E)
    val rainbow = listOf(
        Color(0xFF4EC8E8).copy(alpha = .30f), Color(0xFFA184F5).copy(alpha = .24f),
        Color(0xFFFF8495).copy(alpha = .26f), Color(0xFFFFD47E).copy(alpha = .20f),
        Color(0xFF4EC8E8).copy(alpha = .30f),
    )
}

// Hoisted so glass surfaces/tab bar do not allocate shapes and animation specs on every recomposition.
internal val StudioGlassShape = RoundedCornerShape(24.dp)
private val StudioPillShape = RoundedCornerShape(percent = 50)
private val GlassEdgeSpring = spring<Float>(dampingRatio = .78f, stiffness = 420f)
private val TabPillSpring = spring<Float>(dampingRatio = .76f, stiffness = 360f)
private val StudioShapes = androidx.compose.material3.Shapes(
    small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp))

/** Frosted translucent panel with a soft tint glow and specular edge. */
@Composable
internal fun StudioGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = StudioGlassShape,
    selected: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val edgeProgress = animateFloatAsState(
        if (selected) 1f else 0f,
        GlassEdgeSpring,
        label = "glass-edge",
    )
    // Only the threshold crossing matters, so the spring does not recompose
    // every card on every frame while it runs.
    val rainbowEdge by remember { derivedStateOf { edgeProgress.value > .5f } }
    val dark = StudioDesign.dark
    val edge = remember(rainbowEdge, dark) {
        Brush.linearGradient(
            if (rainbowEdge) StudioDesign.rainbow
            else listOf(StudioDesign.glassEdge, StudioDesign.glassHighlight, StudioDesign.glassEdge)
        )
    }
    val backdrop = LocalStudioBackdrop.current
    val accent = StudioDesign.accent
    val tint = remember(accent) {
        Brush.linearGradient(listOf(
            accent.copy(alpha = .144f), Color.White.copy(alpha = .072f),
            StudioDesign.coral.copy(alpha = .0864f), Color.Transparent,
        ))
    }
    val sheen = remember(dark) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = .105f),
            .18f to StudioDesign.glassInnerGlow,
            .58f to Color.Transparent,
            1f to Color.Black.copy(alpha = .10f),
        )
    }
    // Stronger tint for the backdrop-sampling branch; remembered like [tint].
    val tintStrong = remember(accent) {
        Brush.linearGradient(listOf(
            accent.copy(alpha = .20f), Color.White.copy(alpha = .10f),
            StudioDesign.coral.copy(alpha = .12f), Color.Transparent,
        ))
    }
    // Reused in the draw phase instead of allocating a Path per draw (scroll frames).
    val outlinePath = remember { Path() }
    if (backdrop == null) {
        // Lightweight glass for cards in scrolling content: no backdrop
        // sampling and no blur layer. The tint and sheen that used to be
        // three overlay boxes (one with an 18 dp blur) are drawn in the
        // draw phase of this single box, with the same colours; the tint
        // alphas carry the old layer's .72 alpha. Only surfaces floating
        // over content (the tab bar, via LocalStudioBackdrop) sample it.
        Box(
            modifier.shadow(16.dp, shape, clip = false)
                .clip(shape).background(StudioDesign.glassFill)
                .drawBehind {
                    drawRect(tint)
                    drawRect(sheen)
                    // The old inner hairline, 1 dp below the top edge.
                    val outline = shape.createOutline(
                        Size(size.width, size.height - 1.dp.toPx()), layoutDirection, this,
                    )
                    translate(top = 1.dp.toPx()) {
                        drawPath(
                            outlinePath.apply { reset(); addOutline(outline) },
                            Color.White.copy(alpha = .075f),
                            style = Stroke(1.dp.toPx()),
                        )
                    }
                }
                .border(1.dp, edge, shape),
            content = content,
        )
        return
    }
    Box(
        modifier.shadow(16.dp, shape, clip = false)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = { vibrancy(); backdropBlur(8f.dp.toPx()); lens(16f.dp.toPx(), 32f.dp.toPx()) },
                highlight = { Highlight.Default },
                shadow = { Shadow.Default },
                innerShadow = { InnerShadow.Default },
                onDrawSurface = { drawRect(StudioDesign.glassFill) },
            )
            .border(1.dp, edge, shape),
    ) {
        // This softly blurs the tint layer on API 31+; on older supported Android
        // versions it falls back to the translucent fill and highlights below.
        Box(
            Modifier.matchParentSize().graphicsLayer { alpha = .72f }
                .blur(if (android.os.Build.VERSION.SDK_INT >= 31) 18.dp else 0.dp)
                .background(tintStrong)
        )
        // A broad, low-contrast sheen catches the upper rim and gives the
        // translucent fill a curved-glass read without obscuring text.
        Box(
            Modifier.matchParentSize().background(sheen),
        )
        Box(Modifier.matchParentSize().padding(top = 1.dp).border(1.dp, Color.White.copy(alpha = .075f), shape))
        content()
    }
}

@Composable
internal fun StudioTabBar(selectedTab: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val fontScale = LocalDensity.current.fontScale
    val barHeight = if (fontScale >= 1.35f) 92.dp else 78.dp
    val tabTitles = listOf(
        stringResource(R.string.studio_tab_home), stringResource(R.string.studio_tab_controls),
        stringResource(R.string.studio_tab_sound), stringResource(R.string.studio_tab_firmware),
        stringResource(R.string.studio_tab_device),
    )
    val tabs = remember(tabTitles) {
        listOf(
            Triple(tabTitles[0], Icons.Rounded.Home, 0),
            Triple(tabTitles[1], Icons.Rounded.Tune, 1),
            Triple(tabTitles[2], Icons.Rounded.Equalizer, 2),
            Triple(tabTitles[3], Icons.Rounded.Bolt, 3),
            Triple(tabTitles[4], Icons.Rounded.Devices, 4),
        )
    }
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
            val animatedIndex = animateFloatAsState(
                visualIndex.toFloat(), TabPillSpring, label = "tab-glass-pill",
            )
            Box(
                // Read in the layout phase (offset lambda) so pill animation does not recompose the tab bar.
                Modifier.offset { IntOffset((itemWidth.roundToPx() * animatedIndex.value).roundToInt(), 0) }
                    .width(itemWidth).fillMaxSize().clip(StudioPillShape)
                    .background(StudioDesign.text.copy(alpha = .14f))
                    .border(1.dp, StudioDesign.glassHighlight, StudioPillShape)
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
    val dark = StudioDesign.dark
    val background = StudioDesign.background
    val accent = StudioDesign.accent
    // Remembered: a fresh ColorScheme instance on every recomposition invalidated
    // every MaterialTheme reader in the wrapped subtree. Keyed on accent too, so
    // picking an aura colour recolours the palette live instead of keeping teal.
    val scheme = remember(base, dark, background, accent) { base.copy(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = .24f),
            onPrimaryContainer = StudioDesign.text,
            secondary = accent,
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
            secondaryContainer = accent.copy(alpha = .22f),
            onSecondaryContainer = StudioDesign.text,
            tertiaryContainer = StudioDesign.coral.copy(alpha = .22f),
            onTertiaryContainer = StudioDesign.text,
            inverseSurface = StudioDesign.text,
            inverseOnSurface = StudioDesign.background,
            scrim = Color.Black.copy(alpha = .55f),
    ) }
    MaterialTheme(colorScheme = scheme, shapes = StudioShapes, content = content)
}

/** Dialog on an opaque surface: the glass fill (.34 alpha in dark) let the page
 * text show straight through the install confirmation, so dialogs are solid. */
@Composable
internal fun GlassDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        val shape = RoundedCornerShape(28.dp)
        Box(
            Modifier.fillMaxWidth()
                .shadow(16.dp, shape, clip = false)
                .clip(shape)
                .background(if (StudioDesign.dark) Color(0xFF141619) else Color(0xFFF7F9FA))
                .border(1.dp, StudioDesign.glassEdge, shape)
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

// Kyant0 AndroidLiquidGlass example components (Apache-2.0), adapted.


















internal val LocalLiquidBottomTabScale =
    staticCompositionLocalOf { { 1f } }

@Composable
fun RowScope.LiquidBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier
            .clip(Capsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val scale = scale()
                scaleX = scale
                scaleY = scale
            },
        verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}



























































@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val isLightTheme = !isSystemInDarkTheme()
    val accentColor =
        if (isLightTheme) Color(0xFF0088FF)
        else Color(0xFF0091FF)
    val containerColor =
        if (isLightTheme) Color(0xFFFAFAFA).copy(0.4f)
        else Color(0xFF121212).copy(0.4f)

    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember(selectedTabIndex) {
            mutableIntStateOf(selectedTabIndex())
        }
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }
        LaunchedEffect(selectedTabIndex) {
            snapshotFlow { selectedTabIndex() }
                .collectLatest { index ->
                    currentIndex = index
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    onTabSelected(index)
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, offset ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        Row(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(24f.dp.toPx(), 24f.dp.toPx())
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .height(64f.dp)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(
                                24f.dp.toPx() * progress,
                                24f.dp.toPx() * progress
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(interactiveHighlight.modifier)
                    .height(56f.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 4f.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = progress)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 8f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(
                            if (isLightTheme) Color.Black.copy(0.1f)
                            else Color.White.copy(0.1f),
                            alpha = 1f - progress
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    }
                )
                .height(56f.dp)
                .fillMaxWidth(1f / tabsCount)
        )
    }
}



































@Composable
fun LiquidButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true,
    tint: Color = Color.Unspecified,
    surfaceColor: Color = Color.Unspecified,
    content: @Composable RowScope.() -> Unit
) {
    val animationScope = rememberCoroutineScope()

    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope
        )
    }

    Row(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    blur(2f.dp.toPx())
                    lens(12f.dp.toPx(), 24f.dp.toPx())
                },
                layerBlock = if (isInteractive) {
                    {
                        val width = size.width
                        val height = size.height

                        val progress = interactiveHighlight.pressProgress
                        val scale = lerp(1f, 1f + 4f.dp.toPx() / size.height, progress)

                        val maxOffset = size.minDimension
                        val initialDerivative = 0.05f
                        val offset = interactiveHighlight.offset
                        translationX = maxOffset * tanh(initialDerivative * offset.x / maxOffset)
                        translationY = maxOffset * tanh(initialDerivative * offset.y / maxOffset)

                        val maxDragScale = 4f.dp.toPx() / size.height
                        val offsetAngle = atan2(offset.y, offset.x)
                        scaleX =
                            scale +
                                    maxDragScale * abs(cos(offsetAngle) * offset.x / size.maxDimension) *
                                    (width / height).fastCoerceAtMost(1f)
                        scaleY =
                            scale +
                                    maxDragScale * abs(sin(offsetAngle) * offset.y / size.maxDimension) *
                                    (height / width).fastCoerceAtMost(1f)
                    }
                } else {
                    null
                },
                onDrawSurface = {
                    if (tint.isSpecified) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.75f))
                    }
                    if (surfaceColor.isSpecified) {
                        drawRect(surfaceColor)
                    }
                }
            )
            .clickable(
                interactionSource = null,
                indication = if (isInteractive) null else LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .then(
                if (isInteractive) {
                    Modifier
                        .then(interactiveHighlight.modifier)
                        .then(interactiveHighlight.gestureModifier)
                } else {
                    Modifier
                }
            )
            .height(48f.dp)
            .padding(horizontal = 16f.dp),
        horizontalArrangement = Arrangement.spacedBy(8f.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
















































@Composable
fun LiquidSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    visibilityThreshold: Float,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    // Studio teal, not the Kyant example blue.
    val accentColor = StudioDesign.accent
    val trackColor = StudioDesign.text.copy(alpha = 0.18f)

    val trackBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier.fillMaxWidth().height(28.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = constraints.maxWidth

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        // Write-on-release: fire after the next frame so callers reading their
        // just-updated local value see the released value, not the stale one.
        val finishedState = rememberUpdatedState(onValueChangeFinished)
        // The drag animation and the snapshotFlow below are remembered once, so they must read the
        // current value/callback/range through updated state, not the first composition's captures:
        // otherwise the thumb ignores external value changes and drags call a stale onValueChange.
        val latestValue by rememberUpdatedState(value)
        val latestOnValueChange by rememberUpdatedState(onValueChange)
        val latestRange by rememberUpdatedState(valueRange)
        val latestTrackWidth by rememberUpdatedState(trackWidth)
        val latestIsLtr by rememberUpdatedState(isLtr)
        fun notifyFinished() {
            if (finishedState.value != null) animationScope.launch {
                withFrameNanos { }
                finishedState.value?.invoke()
            }
        }
        var didDrag by remember { mutableStateOf(false) }
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = value(),
                valueRange = valueRange,
                visibilityThreshold = visibilityThreshold,
                initialScale = 1f,
                pressedScale = 1.25f,
                onDragStarted = {},
                onDragStopped = {
                    if (didDrag) {
                        didDrag = false
                        latestOnValueChange(targetValue)
                        notifyFinished()
                    }
                },
                onDrag = { _, dragAmount ->
                    if (!didDrag) {
                        didDrag = dragAmount.x != 0f
                    }
                    val range = latestRange
                    val delta = (range.endInclusive - range.start) * (dragAmount.x / latestTrackWidth)
                    latestOnValueChange(
                        if (latestIsLtr) (targetValue + delta).coerceIn(range)
                        else (targetValue - delta).coerceIn(range)
                    )
                }
            )
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { latestValue() }
                .collectLatest { value ->
                    if (dampedDragAnimation.targetValue != value) {
                        dampedDragAnimation.updateValue(value)
                    }
                }
        }

        Box(Modifier.layerBackdrop(trackBackdrop)) {
            Box(
                Modifier
                    .clip(Capsule())
                    .background(trackColor)
                    .pointerInput(animationScope) {
                        detectTapGestures { position ->
                            val range = latestRange
                            val delta = (range.endInclusive - range.start) * (position.x / latestTrackWidth)
                            val targetValue =
                                (if (latestIsLtr) range.start + delta
                                else range.endInclusive - delta)
                                    .coerceIn(range)
                            dampedDragAnimation.animateToValue(targetValue)
                            latestOnValueChange(targetValue)
                            notifyFinished()
                        }
                    }
                    .height(6f.dp)
                    .fillMaxWidth()
            )

            Box(
                Modifier
                    .clip(Capsule())
                    .background(accentColor)
                    .height(6f.dp)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val width = (constraints.maxWidth * dampedDragAnimation.progress).fastRoundToInt()
                        layout(width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
            )
        }

        Box(
            Modifier
                .graphicsLayer {
                    translationX =
                        (-size.width / 2f + trackWidth * dampedDragAnimation.progress)
                            .fastCoerceIn(-size.width / 4f, trackWidth - size.width * 3f / 4f) * if (isLtr) 1f else -1f
                }
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(
                        backdrop,
                        rememberBackdrop(trackBackdrop) { drawBackdrop ->
                            val progress = dampedDragAnimation.pressProgress
                            val scaleX = lerp(2f / 3f, 1f, progress)
                            val scaleY = lerp(0f, 1f, progress)
                            scale(scaleX, scaleY) {
                                drawBackdrop()
                            }
                        }
                    ),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        blur(8f.dp.toPx() * (1f - progress))
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = progress
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 4f.dp,
                            color = Color.Black.copy(alpha = 0.05f)
                        )
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 4f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        // Teal-tinted glass thumb, not plain white.
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(lerp(Color.White, StudioDesign.accent, 0.38f)
                            .copy(alpha = 0.92f - progress * 0.55f))
                    }
                )
                .size(34f.dp, 22f.dp)
        )
    }
}















































@Composable
fun LiquidToggle(
    selected: () -> Boolean,
    onSelect: (Boolean) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val isLightTheme = !isSystemInDarkTheme()
    val accentColor =
        if (isLightTheme) Color(0xFF34C759)
        else Color(0xFF30D158)
    val trackColor =
        if (isLightTheme) Color(0xFF787878).copy(0.2f)
        else Color(0xFF787880).copy(0.36f)

    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val dragWidth = with(density) { 20f.dp.toPx() }
    val animationScope = rememberCoroutineScope()
    var didDrag by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(if (selected()) 1f else 0f) }
    // Same stale-capture guard as LiquidSlider: the remembered drag animation must call the
    // current onSelect/selected (callers capture e.g. the selected band or option in them).
    val latestSelected by rememberUpdatedState(selected)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestIsLtr by rememberUpdatedState(isLtr)
    val dampedDragAnimation = remember(animationScope) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = fraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.5f,
            onDragStarted = {},
            onDragStopped = {
                if (didDrag) {
                    fraction = if (targetValue >= 0.5f) 1f else 0f
                    latestOnSelect(fraction == 1f)
                    didDrag = false
                } else {
                    fraction = if (latestSelected()) 0f else 1f
                    latestOnSelect(fraction == 1f)
                }
            },
            onDrag = { _, dragAmount ->
                if (!didDrag) {
                    didDrag = dragAmount.x != 0f
                }
                val delta = dragAmount.x / dragWidth
                fraction =
                    if (latestIsLtr) (fraction + delta).fastCoerceIn(0f, 1f)
                    else (fraction - delta).fastCoerceIn(0f, 1f)
            }
        )
    }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { fraction }
            .collectLatest { fraction ->
                dampedDragAnimation.updateValue(fraction)
            }
    }
    LaunchedEffect(selected) {
        snapshotFlow { latestSelected() }
            .collectLatest { isSelected ->
                val target = if (isSelected) 1f else 0f
                if (target != fraction) {
                    fraction = target
                    dampedDragAnimation.animateToValue(target)
                }
            }
    }

    val trackBackdrop = rememberLayerBackdrop()

    Box(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .layerBackdrop(trackBackdrop)
                .clip(Capsule())
                .drawBehind {
                    val fraction = dampedDragAnimation.value
                    drawRect(lerp(trackColor, accentColor, fraction))
                }
                .size(64f.dp, 28f.dp)
        )

        Box(
            Modifier
                .graphicsLayer {
                    val fraction = dampedDragAnimation.value
                    val padding = 2f.dp.toPx()
                    translationX =
                        if (isLtr) lerp(padding, padding + dragWidth, fraction)
                        else lerp(-padding, -(padding + dragWidth), fraction)
                }
                .semantics {
                    role = Role.Switch
                }
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(
                        backdrop,
                        rememberBackdrop(trackBackdrop) { drawBackdrop ->
                            val progress = dampedDragAnimation.pressProgress
                            val scaleX = lerp(2f / 3f, 0.75f, progress)
                            val scaleY = lerp(0f, 0.75f, progress)
                            scale(scaleX, scaleY) {
                                drawBackdrop()
                            }
                        }
                    ),
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        blur(8f.dp.toPx() * (1f - progress))
                        lens(
                            5f.dp.toPx() * progress,
                            10f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = progress
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 4f.dp,
                            color = Color.Black.copy(alpha = 0.05f)
                        )
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 4f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 50f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(Color.White.copy(alpha = 1f - progress))
                    }
                )
                .size(40f.dp, 24f.dp)
        )
    }
}



















class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    val initialValue: Float,
    val valueRange: ClosedRange<Float>,
    val visibilityThreshold: Float,
    val initialScale: Float,
    val pressedScale: Float,
    val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit,
    val onDragStopped: DampedDragAnimation.() -> Unit,
    val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit,
) {

    private val valueAnimationSpec =
        spring(1f, 1000f, visibilityThreshold)
    private val velocityAnimationSpec =
        spring(0.5f, 300f, visibilityThreshold * 10f)
    private val pressProgressAnimationSpec =
        spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec =
        spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec =
        spring(0.7f, 250f, 0.001f)

    private val valueAnimation =
        Animatable(initialValue, visibilityThreshold)
    private val velocityAnimation =
        Animatable(0f, 5f)
    private val pressProgressAnimation =
        Animatable(0f, 0.001f)
    private val scaleXAnimation =
        Animatable(initialScale, 0.001f)
    private val scaleYAnimation =
        Animatable(initialScale, 0.001f)

    private val mutatorMutex = MutatorMutex()

    private val velocityTracker = VelocityTracker()

    val value: Float get() = valueAnimation.value
    val progress: Float get() = (value - valueRange.start) / (valueRange.endInclusive - valueRange.start)
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        inspectDragGestures(
            onDragStart = { down ->
                onDragStarted(down.position)
                press()
            },
            onDragEnd = {
                onDragStopped()
                release()
            },
            onDragCancel = {
                onDragStopped()
                release()
            }
        ) { change, dragAmount ->
            onDrag(size, dragAmount)
        }
    }

    fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        animationScope.launch {
            androidx.compose.runtime.withFrameMillis { }
            if (value != targetValue) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
                snapshotFlow { valueAnimation.value }
                    .filter { abs(it - valueAnimation.targetValue) < threshold }
                    .first()
            }
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    fun updateValue(value: Float) {
        val targetValue = value.coerceIn(valueRange)
        animationScope.launch {
            launch { valueAnimation.animateTo(targetValue, valueAnimationSpec) { updateVelocity() } }
        }
    }

    fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val targetValue = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(targetValue, valueAnimationSpec) }
                if (velocity != 0f) {
                    launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                }
                release()
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(
            Clock.System.now().toEpochMilliseconds(),
            Offset(value, 0f)
        )
        val targetVelocity = velocityTracker.calculateVelocity().x / (valueRange.endInclusive - valueRange.start)
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec) }
    }
}















suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: (change: PointerInputChange) -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit
) {
    awaitEachGesture {
        val initialDown = awaitFirstDown(false, PointerEventPass.Initial)

        val down = awaitFirstDown(false)
        val drag = initialDown

        onDragStart(down)
        onDrag(drag, Offset.Zero)
        val upEvent =
            drag(
                pointerId = drag.id,
                onDrag = { onDrag(it, it.positionChange()) }
            )
        if (upEvent == null) {
            onDragCancel()
        } else {
            onDragEnd(upEvent)
        }
    }
}

private suspend inline fun AwaitPointerEventScope.drag(
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit
): PointerInputChange? {
    val isPointerUp = currentEvent.changes.fastFirstOrNull { it.id == pointerId }?.pressed != true
    if (isPointerUp) {
        return null
    }
    var pointer = pointerId
    while (true) {
        val change = awaitDragOrUp(pointer) ?: return null
        if (change.isConsumed) {
            return null
        }
        if (change.changedToUpIgnoreConsumed()) {
            return change
        }
        onDrag(change)
        pointer = change.id
    }
}

private suspend inline fun AwaitPointerEventScope.awaitDragOrUp(
    pointerId: PointerId
): PointerInputChange? {
    var pointer = pointerId
    while (true) {
        val event = awaitPointerEvent()
        val dragEvent = event.changes.fastFirstOrNull { it.id == pointer } ?: return null
        if (dragEvent.changedToUpIgnoreConsumed()) {
            val otherDown = event.changes.fastFirstOrNull { it.pressed }
            if (otherDown == null) {
                return dragEvent
            } else {
                pointer = otherDown.id
            }
        } else {
            val hasDragged = dragEvent.previousPosition != dragEvent.position
            if (hasDragged) {
                return dragEvent
            }
        }
    }
}






















class InteractiveHighlight(
    val animationScope: CoroutineScope,
    val position: (size: Size, offset: Offset) -> Offset = { _, offset -> offset }
) {

    private val pressProgressAnimationSpec =
        spring(0.5f, 300f, 0.001f)
    private val positionAnimationSpec =
        spring(0.5f, 300f, Offset.VisibilityThreshold)

    private val pressProgressAnimation =
        Animatable(0f, 0.001f)
    private val positionAnimation =
        Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startPosition = Offset.Zero
    val pressProgress: Float get() = pressProgressAnimation.value
    val offset: Offset get() = positionAnimation.value - startPosition

    private val shader =
        if (com.kyant.backdrop.isRuntimeShaderSupported()) {
            RuntimeShader(
                """
uniform float2 size;
layout(color) uniform half4 color;
uniform float radius;
uniform float2 position;

half4 main(float2 coord) {
    float dist = distance(coord, position);
    float intensity = smoothstep(radius, radius * 0.5, dist);
    return color * intensity;
}"""
            )
        } else {
            null
        }

    val modifier: Modifier =
        Modifier.drawWithContent {
            val progress = pressProgressAnimation.value
            if (progress > 0f) {
                if (shader != null) {
                    drawRect(
                        Color.White.copy(0.08f * progress),
                        blendMode = BlendMode.Plus
                    )
                    shader.apply {
                        val position = position(size, positionAnimation.value)
                        setFloatUniform("size", size.width, size.height)
                        setColorUniform("color", Color.White.copy(0.15f * progress))
                        setFloatUniform("radius", size.minDimension * 1.5f)
                        setFloatUniform(
                            "position",
                            position.x.fastCoerceIn(0f, size.width),
                            position.y.fastCoerceIn(0f, size.height)
                        )
                    }
                    drawRect(
                        ShaderBrush(shader.asComposeShader()),
                        blendMode = BlendMode.Plus
                    )
                } else {
                    drawRect(
                        Color.White.copy(0.25f * progress),
                        blendMode = BlendMode.Plus
                    )
                }
            }

            drawContent()
        }

    val gestureModifier: Modifier =
        Modifier.pointerInput(animationScope) {
            inspectDragGestures(
                onDragStart = { down ->
                    startPosition = down.position
                    animationScope.launch {
                        launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
                        launch { positionAnimation.snapTo(startPosition) }
                    }
                },
                onDragEnd = {
                    animationScope.launch {
                        launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                        launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                    }
                },
                onDragCancel = {
                    animationScope.launch {
                        launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                        launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                    }
                }
            ) { change, _ ->
                animationScope.launch { positionAnimation.snapTo(change.position) }
            }
        }
}

@Composable
fun StudioLiquidToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val backdrop = LocalControlBackdrop.current
    if (backdrop != null) LiquidToggle({ checked }, { if (enabled) onCheckedChange(it) }, backdrop, modifier)
    else androidx.compose.material3.Switch(checked, onCheckedChange, modifier, enabled = enabled)
}
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StudioLiquidSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, onValueChangeFinished: (() -> Unit)? = null) {
    val backdrop = LocalControlBackdrop.current
    // Sliders tick as they move (FlyEQ 0.9.25): a light tick every
    // twentieth of the range, a firmer one crossing zero on a range
    // that has one (EQ-style sliders). Programmatic value changes do
    // not tick: only the change callback below is wrapped.
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var lastTick by remember { mutableStateOf<Int?>(null) }
    var lastValue by remember { mutableStateOf(value) }
    val tickingChange: (Float) -> Unit = { v ->
        val span = valueRange.endInclusive - valueRange.start
        if (span > 0f) {
            val bucket = kotlin.math.round((v - valueRange.start) / span * 20f).toInt()
            val crossedZero = valueRange.start < 0f && valueRange.endInclusive > 0f &&
                ((lastValue < 0f && v >= 0f) || (lastValue > 0f && v <= 0f))
            if (crossedZero) haptics.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
            else if (lastTick != null && bucket != lastTick) haptics.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentFrequentTick)
            lastTick = bucket
        }
        lastValue = v
        onValueChange(v)
    }
    // Write-on-release sliders (press / in-ear / chime) stay on the liquid
    // slider too; only disabled or backdrop-less ones use the fallback,
    // styled teal so they match. The value-based Slider overload has no
    // thumb slot (only the SliderState overload does), so the fallback
    // keeps the default thumb tinted via thumbColor instead of a custom
    // glass thumb -- no SliderState sync to drift from the caller's value.
    if (backdrop != null && enabled) LiquidSlider({ value }, tickingChange, valueRange, 0.001f, backdrop, modifier,
        onValueChangeFinished = onValueChangeFinished)
    else androidx.compose.material3.Slider(value, tickingChange, modifier, enabled = enabled, valueRange = valueRange,
        onValueChangeFinished = onValueChangeFinished,
        colors = androidx.compose.material3.SliderDefaults.colors(
            thumbColor = StudioDesign.accent,
            activeTrackColor = StudioDesign.accent,
            inactiveTrackColor = StudioDesign.text.copy(alpha = .18f),
            disabledThumbColor = StudioDesign.accent.copy(alpha = .45f),
            disabledActiveTrackColor = StudioDesign.accent.copy(alpha = .45f),
            disabledInactiveTrackColor = StudioDesign.text.copy(alpha = .12f),
        ))
}
