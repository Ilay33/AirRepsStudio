package io.github.ilay33.airrepsstudio.ui

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import io.github.ilay33.airrepsstudio.ui.share.PresetTheme
import io.github.ilay33.airrepsstudio.ui.share.drawBlobs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** App look: native Material (follows the wallpaper colours) or "Aura" (drifting colour blobs behind the pages). Same as iOS. */
enum class AppStyle { STANDARD, AURA }

/** Light or dark: follow the system, or fixed (iOS: AppearanceMode). */
enum class AppearanceMode { SYSTEM, DARK, LIGHT }

/**
 * The user's own aura colours: two or three vivid colours, each hue + saturation (brightness stays high, so the
 * blobs glow). Stored as "h,s;h,s;h,s", the same as iOS.
 */
data class AuraColors(val entries: List<Entry>) {
    data class Entry(val hue: Float, val saturation: Float) {
        val color: Color get() = Color.hsv(hue * 360f, saturation, 0.95f)
    }

    val stored: String get() = entries.joinToString(";") { "%.3f,%.3f".format(java.util.Locale.ROOT, it.hue, it.saturation) }

    companion object {
        const val DEFAULT = "0.62,0.80;0.83,0.70;0.50,0.75"
        val RANGE = 2..3

        fun parse(stored: String): AuraColors {
            val parsed = stored.split(";").mapNotNull { part ->
                val v = part.split(",").mapNotNull { it.toFloatOrNull() }
                if (v.size == 2 && v.all { it in 0f..1f }) Entry(v[0], v[1]) else null
            }
            return if (parsed.size in RANGE) AuraColors(parsed) else parse(DEFAULT)
        }
    }
}

/** Appearance settings, stored in the app's "ui" preferences (keys as on iOS). */
object Appearance {
    const val CUSTOM_INDEX = -1
    const val DEFAULT_GLOW = 0.6f

    private lateinit var prefs: android.content.SharedPreferences
    private val _style = MutableStateFlow(AppStyle.STANDARD)
    private val _mode = MutableStateFlow(AppearanceMode.SYSTEM)
    private val _theme = MutableStateFlow(0)
    private val _custom = MutableStateFlow(AuraColors.DEFAULT)
    private val _glow = MutableStateFlow(DEFAULT_GLOW)
    val resolvedDark = MutableStateFlow(true)
    val style: StateFlow<AppStyle> = _style.asStateFlow()
    val mode: StateFlow<AppearanceMode> = _mode.asStateFlow()
    val theme: StateFlow<Int> = _theme.asStateFlow()
    val custom: StateFlow<String> = _custom.asStateFlow()
    /** How much of the aura shows through cards and bars, 0 (calm) to 1 (vivid, clear). */
    val glow: StateFlow<Float> = _glow.asStateFlow()
    private val _use3D = MutableStateFlow(true)
    /** 3D earbuds/case on Home; off brings the old PNG artwork back at once. */
    val use3D: StateFlow<Boolean> = _use3D.asStateFlow()
    private val _welcomeShown = MutableStateFlow(true)
    /** First-connect welcome sheet already shown on this install. */
    val welcomeShown: StateFlow<Boolean> = _welcomeShown.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("ui", 0)
        _style.value = runCatching { AppStyle.valueOf(prefs.getString("appearance.style", null)!!) }.getOrDefault(AppStyle.STANDARD)
        _mode.value = runCatching { AppearanceMode.valueOf(prefs.getString("appearance.mode", null)!!) }.getOrDefault(AppearanceMode.SYSTEM)
        _theme.value = prefs.getInt("appearance.auraTheme", 0)
        _custom.value = prefs.getString("appearance.auraCustom", null) ?: AuraColors.DEFAULT
        _glow.value = prefs.getFloat("appearance.auraGlow", DEFAULT_GLOW)
        _use3D.value = prefs.getBoolean("appearance.use3d", true)
        _welcomeShown.value = prefs.getBoolean("welcome.shown", false)
    }

    fun setStyle(v: AppStyle) { _style.value = v; prefs.edit { putString("appearance.style", v.name) } }
    fun setMode(v: AppearanceMode) { _mode.value = v; prefs.edit { putString("appearance.mode", v.name) } }
    fun setTheme(v: Int) { _theme.value = v; prefs.edit { putInt("appearance.auraTheme", v) } }
    fun setCustom(v: String) { _custom.value = v; prefs.edit { putString("appearance.auraCustom", v) } }
    fun setGlow(v: Float) { _glow.value = v; prefs.edit { putFloat("appearance.auraGlow", v) } }
    fun setUse3D(v: Boolean) { _use3D.value = v; prefs.edit { putBoolean("appearance.use3d", v) } }
    fun markWelcomeShown() {
        _welcomeShown.value = true
        if (::prefs.isInitialized) prefs.edit { putBoolean("welcome.shown", true) }
    }

    fun auraTheme(index: Int, custom: String): PresetTheme =
        if (index == CUSTOM_INDEX) PresetTheme.custom(AuraColors.parse(custom)) else PresetTheme.at(index.coerceIn(0, PresetTheme.all.lastIndex))
}

/** What the pages need to know about the look: dark or light, and the aura (null in the standard look). */
data class AppLook(val dark: Boolean, val aura: PresetTheme?, val glow: Float)

val LocalAppLook = compositionLocalOf { AppLook(dark = false, aura = null, glow = Appearance.DEFAULT_GLOW) }

/** Dark or light as chosen in the app (system, dark or light). */
@Composable
fun isAppDark(): Boolean = LocalAppLook.current.dark

@Composable
fun rememberAppLook(): AppLook {
    val context = LocalContext.current
    Appearance.init(context.applicationContext) // once per process; later calls return at once
    val style by Appearance.style.collectAsState()
    val mode by Appearance.mode.collectAsState()
    val theme by Appearance.theme.collectAsState()
    val custom by Appearance.custom.collectAsState()
    val glow by Appearance.glow.collectAsState()
    val dark = when (mode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
    }
    Appearance.resolvedDark.value = dark
    StudioDesign.darkState = dark
    StudioDesign.auraState = style == AppStyle.AURA
    val auraTheme = remember(theme, custom) { Appearance.auraTheme(theme, custom) }
    val aura = if (style == AppStyle.AURA) auraTheme else null
    // The accent (selected pills, sliders, tab tint, glass tint) follows the
    // picked aura colour, darkened a little so white text stays readable on
    // it. Without this the picker only moved the ring: every accent stayed
    // brand teal and the aura itself hides behind the panes, so picking a
    // colour looked like nothing changed.
    StudioDesign.accentState = if (aura != null)
        androidx.compose.ui.graphics.lerp(aura.colors[2], Color.Black, 0.25f)
    else StudioDesign.brandAccent
    // Stable instance so LocalAppLook readers are not invalidated by an equal look.
    return remember(dark, aura, glow) { AppLook(dark, aura, glow) }
}

/**
 * Card and bar fill in the Aura look (iOS: AuraRows.pane): low glow gives nearly solid panes, high glow a faint
 * one the aura shines through. Dark: a darkening veil with a hint of white; light: milky frosted glass.
 */
fun auraPane(dark: Boolean, glow: Float): Color =
    // Even at full glow some darkening stays, so white and grey text keeps its contrast on bright aura colours.
    if (dark) Color.White.copy(alpha = 0.06f + 0.04f * glow).compositeOver(Color.Black.copy(alpha = 0.6f - 0.3f * glow))
    else Color.White.copy(alpha = 0.78f - 0.4f * glow)

/** Fill for cards and bars: the theme's container colour, or the translucent pane in the Aura look. */
@Composable
fun paneColor(standard: Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer): Color {
    val look = LocalAppLook.current
    return if (look.aura != null) auraPane(look.dark, look.glow) else standard
}

/** True when the system asks for no animations (animator duration scale 0): the aura then stands still. */
@Composable
fun reduceMotion(): Boolean {
    val context = LocalContext.current
    return remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/**
 * Full-screen aura behind the pages (iOS: AppAuraBackground): the blobs on a dark or light base with a veil for
 * legible text (dark: darkening, light: milky white). More glow, less veil.
 */
@Composable
fun AppAuraBackground(theme: PresetTheme, dark: Boolean, glow: Float, modifier: Modifier = Modifier.fillMaxSize()) {
    // The clock is read in the draw phase, so the drifting blobs redraw
    // the canvas each frame without recomposing this (or anything above it).
    val reduced = reduceMotion()
    val time = produceState(0.0, reduced) {
        if (!reduced) {
            val start = withFrameMillis { it }
            while (true) withFrameMillis { value = (it - start) / 1000.0 * 2.6 }
        }
    }
    val veil = remember(dark, glow) {
        if (dark) Color.Black.copy(alpha = 0.5f - 0.2f * glow)
        else Color.White.copy(alpha = 0.62f - 0.3f * glow)
    }
    // Read through rememberUpdatedState so a colour picked while this page is
    // already composed reaches the draw phase, not the theme captured when
    // the canvas first composed.
    val currentTheme by androidx.compose.runtime.rememberUpdatedState(theme)
    val currentDark by androidx.compose.runtime.rememberUpdatedState(dark)
    Canvas(modifier) {
        drawBlobs(currentTheme, time.value, currentDark)
        drawRect(veil)
    }
}

/** Settings section "Appearance" (iOS: AppearanceSection): Standard or Aura, light/dark mode, aura colour and see-through. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppearanceSection(title: Boolean = true) {
    val style by Appearance.style.collectAsState()
    val mode by Appearance.mode.collectAsState()
    val theme by Appearance.theme.collectAsState()
    val custom by Appearance.custom.collectAsState()
    val glow by Appearance.glow.collectAsState()
    val use3D by Appearance.use3D.collectAsState()
    var editing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Section(if (title) androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.appearance) else null) {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
                Choice(listOf(AppStyle.STANDARD to io.github.ilay33.airrepsstudio.R.string.style_standard, AppStyle.AURA to io.github.ilay33.airrepsstudio.R.string.style_aura),
                    style, Appearance::setStyle)
                Choice(listOf(AppearanceMode.SYSTEM to io.github.ilay33.airrepsstudio.R.string.mode_system, AppearanceMode.DARK to io.github.ilay33.airrepsstudio.R.string.mode_dark,
                    AppearanceMode.LIGHT to io.github.ilay33.airrepsstudio.R.string.mode_light), mode, Appearance::setMode)
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.appearance_3d),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.appearance_3d_footer),
                            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StudioLiquidToggle(use3D, Appearance::setUse3D)
                }
                androidx.compose.animation.AnimatedVisibility(style == AppStyle.AURA, enter = expandIn(), exit = collapseOut()) {
                    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_colour),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                        AuraThemePicker(theme, custom) { editing = true }
                        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_glow),
                            style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Circle, null, Modifier.size(10.dp),
                                tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                            StudioLiquidSlider(glow, Appearance::setGlow, Modifier.weight(1f).padding(horizontal = 10.dp))
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp),
                                tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        androidx.compose.material3.Text(
            androidx.compose.ui.res.stringResource(if (style == AppStyle.AURA) io.github.ilay33.airrepsstudio.R.string.aura_footer else io.github.ilay33.airrepsstudio.R.string.standard_footer),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp))
    }
    if (editing) AuraColorEditor(custom, Appearance::setCustom) { editing = false }
}

/** The aura colour dots plus the custom-colour dot (opens the editor via [onEdit]). Settings and setup. */
@Composable
fun AuraThemePicker(theme: Int, custom: String, onEdit: () -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val dotBrushes = remember {
        PresetTheme.all.map { t ->
            androidx.compose.ui.graphics.Brush.sweepGradient(listOf(t.colors[0], t.colors[2], t.colors[4], t.colors[8], t.colors[0]))
        }
    }
    val customBrush = remember(custom) {
        val colors = AuraColors.parse(custom).entries.map { it.color }
        androidx.compose.ui.graphics.Brush.sweepGradient(colors + colors[0])
    }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
        PresetTheme.all.forEachIndexed { i, t ->
            ThemeDot(dotBrushes[i],
                androidx.compose.ui.res.stringResource(t.name), i == theme) {
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick); Appearance.setTheme(i)
            }
        }
        ThemeDot(customBrush,
            androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_custom_colours), theme == Appearance.CUSTOM_INDEX,
            icon = androidx.compose.material.icons.Icons.Rounded.Palette) {
            Appearance.setTheme(Appearance.CUSTOM_INDEX); onEdit()
        }
    }
}

/** Studio glass segmented choice (iOS style). */
@Composable
internal fun <T> Choice(options: List<Pair<T, Int>>, selected: T, onPick: (T) -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    StudioGlassSurface(Modifier.fillMaxWidth().height(52.dp), androidx.compose.foundation.shape.CircleShape) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxSize().padding(4.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            options.forEach { (value, name) ->
                val sel = value == selected
                androidx.compose.foundation.layout.Box(
                    Modifier.weight(1f).fillMaxHeight().clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (sel) StudioDesign.accent else Color.Transparent)
                        .clickable { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick); onPick(value) }
                        .semantics { role = androidx.compose.ui.semantics.Role.RadioButton; this.selected = sel },
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(name), maxLines = 1,
                        color = if (sel) Color.White else StudioDesign.secondary,
                        fontWeight = if (sel) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
private fun ThemeDot(fill: androidx.compose.ui.graphics.Brush, label: String, selected: Boolean,
                     icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    val ring = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
    androidx.compose.foundation.layout.Box(
        Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .border(if (selected) 2.dp else 0.dp, if (selected) ring else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
            .clickable(onClick = onClick)
            .semantics { this.selected = selected; contentDescription = label }
            .padding(5.dp).clip(androidx.compose.foundation.shape.CircleShape).background(fill),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        if (icon != null) androidx.compose.material3.Icon(icon, null, Modifier.size(14.dp), tint = Color.White)
    }
}

/** Dialog for the custom aura (iOS: AuraColorEditor): live preview, two or three colours, hue and saturation. */
@Composable
fun AuraColorEditor(stored: String, onChange: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = remember(stored) { AuraColors.parse(stored) }
    val previewTheme = remember(colors) { PresetTheme.custom(colors) }
    val hueBrush = remember {
        androidx.compose.ui.graphics.Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.85f, 0.95f) })
    }
    var active by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val i = active.coerceAtMost(colors.entries.lastIndex)
    fun update(e: AuraColors.Entry) = onChange(colors.copy(entries = colors.entries.toMutableList().also { it[i] = e }).stored)
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_custom_title)) },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                AppAuraBackground(previewTheme, dark = true, glow = 1f,
                    modifier = Modifier.fillMaxWidth().height(110.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp)))
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    colors.entries.forEachIndexed { n, e ->
                        ThemeDot(androidx.compose.ui.graphics.SolidColor(e.color),
                            androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_colour_n, n + 1), n == i) { active = n }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    if (colors.entries.size < AuraColors.RANGE.last) {
                        FilledTonalIconButton(onClick = {
                            // A new colour opposite the first one, so it adds contrast right away.
                            val first = colors.entries[0]
                            onChange(colors.copy(entries = colors.entries + AuraColors.Entry((first.hue + 0.5f) % 1f, first.saturation)).stored)
                            active = colors.entries.size
                        }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Add,
                            androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_add_colour)) }
                    } else {
                        FilledTonalIconButton(onClick = {
                            onChange(colors.copy(entries = colors.entries.dropLast(1)).stored)
                            active = active.coerceAtMost(colors.entries.size - 2)
                        }) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Remove,
                            androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_remove_colour)) }
                    }
                }
                val e = colors.entries[i]
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_hue),
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                // The hue track shows the rainbow, so the slider reads as a colour picker.
                androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(8.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                        .background(hueBrush))
                    StudioLiquidSlider(e.hue, { update(e.copy(hue = it)) }, valueRange = 0f..1f)
                }
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.aura_saturation),
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                StudioLiquidSlider(e.saturation, { update(e.copy(saturation = it)) }, valueRange = 0.25f..1f)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) {
            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.done)) } },
        dismissButton = { TextButton(onClick = { onChange(AuraColors.DEFAULT); active = 0 }) {
            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(io.github.ilay33.airrepsstudio.R.string.reset)) } },
    )
}

/** Top bar colours: default, or in the Aura look see-through, turning into a pane when content scrolls under it. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun barColors(): androidx.compose.material3.TopAppBarColors {
    val look = LocalAppLook.current
    return if (look.aura == null) androidx.compose.material3.TopAppBarDefaults.topAppBarColors()
    else androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent,
        scrolledContainerColor = auraPane(look.dark, look.glow))
}
