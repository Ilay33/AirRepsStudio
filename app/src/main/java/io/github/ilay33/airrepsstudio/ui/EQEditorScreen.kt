package io.github.ilay33.airrepsstudio.ui

import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.BandText
import io.github.ilay33.airrepsstudio.race.sound.CustomEQ
import io.github.ilay33.airrepsstudio.race.sound.EQMode
import io.github.ilay33.airrepsstudio.race.sound.DescribeDirection
import io.github.ilay33.airrepsstudio.race.sound.DescribeRegion
import io.github.ilay33.airrepsstudio.race.sound.DescribeSound
import io.github.ilay33.airrepsstudio.race.sound.GraphicEQ
import io.github.ilay33.airrepsstudio.race.sound.GraphicGain
import io.github.ilay33.airrepsstudio.race.sound.SharedPreset
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

internal val toneNames = listOf(R.string.tone_bass, R.string.tone_mid, R.string.tone_treble)
/** The controls of "Find my sound" ([io.github.ilay33.airrepsstudio.race.sound.SoundAxes]). */
internal val soundNames = listOf(R.string.tone_bass, R.string.tone_vocals, R.string.tone_treble)
private val toneRanges = listOf("20–250 Hz", "250 Hz–4 kHz", "4–16 kHz")
private val toneDetails = listOf(R.string.tone_bass_detail, R.string.tone_mid_detail, R.string.tone_treble_detail)
private val regions = listOf(R.string.region_sub, R.string.region_sub, R.string.region_bass, R.string.region_low_mid,
    R.string.region_low_mid, R.string.region_mid, R.string.region_presence, R.string.region_presence,
    R.string.region_brilliance, R.string.region_brilliance)
private val regionDetails = mapOf(
    R.string.region_sub to R.string.region_sub_detail, R.string.region_bass to R.string.region_bass_detail,
    R.string.region_low_mid to R.string.region_low_mid_detail, R.string.region_mid to R.string.region_mid_detail,
    R.string.region_presence to R.string.region_presence_detail, R.string.region_brilliance to R.string.region_brilliance_detail,
)

private fun EQMode.title() = when (this) {
    EQMode.BASIC -> R.string.mode_basic
    EQMode.GRAPHIC -> R.string.mode_graphic
    EQMode.PARAMETRIC -> R.string.mode_parametric
}

private fun EQMode.summary() = when (this) {
    EQMode.BASIC -> R.string.mode_basic_summary
    EQMode.GRAPHIC -> R.string.mode_graphic_summary
    EQMode.PARAMETRIC -> R.string.mode_parametric_summary
}

/** Editor for one custom EQ. Every change is stored and, while the curve is active, sent live. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EQEditorScreen(model: AppModel, id: String, onBack: () -> Unit, onShare: (String) -> Unit, onFindSound: () -> Unit = {}) {
    val list by model.customEQs.collectAsStateWithLifecycle()
    val active by model.activeCustomID.collectAsStateWithLifecycle()
    val buds by model.buds.collectAsStateWithLifecycle()
    val eq = list.firstOrNull { it.id == id }
    var renaming by remember { mutableStateOf(false) }
    var pendingMode by remember { mutableStateOf<EQMode?>(null) }
    /** An EQ from "Find my sound" opens on its result; this switches to the normal controls. */
    var adjusting by remember { mutableStateOf(false) }

    LaunchedEffect(id) { if (model.activeCustomID.value != id) model.applyCustom(id) }
    // FlyEQ 0.9.24: leaving a brand-new EQ that was never touched removes it.
    DisposableEffect(id) {
        onDispose { model.discardUntouchedNewCustom(id) }
    }

    // The bar lifts (takes the pane colour) once the editor scrolls under it.
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(containerColor = StudioDesign.background,
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioDesign.background, scrolledContainerColor = StudioDesign.background, titleContentColor = StudioDesign.text, navigationIconContentColor = StudioDesign.text, actionIconContentColor = StudioDesign.text),
                scrollBehavior = scroll,
                title = {
                    Row(Modifier.clickable(enabled = eq != null) { renaming = true }, verticalAlignment = Alignment.CenterVertically) {
                        Text(eq?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Icon(Icons.Rounded.Edit, stringResource(R.string.rename), Modifier.padding(start = 8.dp).size(18.dp),
                            tint = StudioDesign.secondary)
                    }
                },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (active == id && AppModel.canWrite(buds)) {
                        Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Sensors, null, Modifier.size(18.dp), tint = AppColor.good)
                            Text(stringResource(R.string.live), style = MaterialTheme.typography.labelLarge, color = AppColor.good,
                                modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                    if (eq != null) IconButton(onClick = { onShare(id) }) { Icon(Icons.Rounded.Share, stringResource(R.string.share), tint = StudioDesign.text) }
                },
            )
        },
    ) { padding ->
        if (eq == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.eq_not_found), color = StudioDesign.secondary)
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val found = eq.found
            if (found != null) FoundTabs(adjusting) { adjusting = it }
            val motion = MaterialTheme.motionScheme
            // Result and controls are siblings: they fade through while the height follows with a spring.
            AnimatedContent(targetState = found != null && !adjusting, label = "found", transitionSpec = {
                fadeThrough(motion) using androidx.compose.animation.SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() }
            }) { showResult ->
                if (showResult && found != null) FoundSoundPage(model, eq, found, onFindSound)
                else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BasePicker(model, eq, buds)
                ModePicker(eq.mode) { target ->
                    if (target == eq.mode) return@ModePicker
                    if (eq.switchIsLossless(target)) model.updateCustom(eq.withMode(target)) else pendingMode = target
                }
                // Simple, 10 bands and parametric are siblings: they fade through while the height follows with a spring.
                val scheme = MaterialTheme.motionScheme
                AnimatedContent(targetState = eq.mode, label = "mode", transitionSpec = {
                    fadeThrough(scheme) using androidx.compose.animation.SizeTransform(clip = false) { _, _ -> scheme.defaultSpatialSpec() }
                }) { mode ->
                    when (mode) {
                        EQMode.BASIC -> BasicEditor(model, eq)
                        EQMode.GRAPHIC -> GraphicEditor(model, eq)
                        EQMode.PARAMETRIC -> ParametricEditor(model, eq)
                    }
                }
                DescribeSoundPanel(model, eq, buds)
                ResetRow(model, eq, buds)
                }
            }
        }
    }

    if (renaming && eq != null) {
        var text by remember { mutableStateOf(eq.name) }
        GlassDialog(onDismiss = { renaming = false }) {
            Text(stringResource(R.string.rename), color = StudioDesign.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(text, { text = it.take(AppModel.MAX_NAME_LENGTH) }, label = { Text(stringResource(R.string.name)) }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(focusedContainerColor = StudioDesign.glassFill, unfocusedContainerColor = StudioDesign.glassFill,
                    focusedTextColor = StudioDesign.text, unfocusedTextColor = StudioDesign.text,
                    focusedIndicatorColor = StudioDesign.accent, unfocusedIndicatorColor = StudioDesign.glassEdge,
                    focusedLabelColor = StudioDesign.accent, unfocusedLabelColor = StudioDesign.secondary, cursorColor = StudioDesign.accent))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                GlassPillButton(stringResource(R.string.cancel), primary = false) { renaming = false }
                Box(Modifier.size(8.dp))
                GlassPillButton(stringResource(R.string.ok), primary = true) {
                    if (text.isNotBlank()) model.renameCustom(id, text.trim())
                    renaming = false
                }
            }
        }
    }
    pendingMode?.let { target ->
        GlassDialog(onDismiss = { pendingMode = null }) {
            Text(stringResource(R.string.switch_mode_title, stringResource(target.title())), color = StudioDesign.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(if (target == EQMode.BASIC) R.string.switch_basic_msg else R.string.switch_graphic_msg), color = StudioDesign.secondary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                GlassPillButton(stringResource(R.string.cancel), primary = false) { pendingMode = null }
                Box(Modifier.size(8.dp))
                GlassPillButton(stringResource(R.string.switch_mode), primary = true) {
                    eq?.let { model.updateCustom(it.withMode(target)) }
                    pendingMode = null
                }
            }
        }
    }
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = StudioDesign.text)
    }
}

@Composable
private fun EditorCard(content: @Composable () -> Unit) {
    StudioGlassSurface(Modifier.fillMaxWidth(), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
        content()
    }
}


/** Studio glass segmented control (replaces Material Toggle/Segmented buttons). */
@Composable
private fun GlassSegmented(labels: List<String>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp))
        .background(StudioDesign.glassFill.copy(alpha = .35f)).padding(4.dp)) {
        labels.forEachIndexed { i, label ->
            val sel = i == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                .background(if (sel) StudioDesign.accent else Color.Transparent)
                .clickable { onPick(i) }.padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center) {
                Text(label, color = if (sel) Color.White else StudioDesign.secondary,
                    fontSize = 13.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GlassPillButton(text: String, primary: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.clip(CircleShape)
        .background(if (primary) StudioDesign.accent else StudioDesign.glassFill)
        .border(1.dp, StudioDesign.glassEdge, CircleShape)
        .clickable(enabled = enabled) { onClick() }.padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = (if (primary) Color.White else StudioDesign.text).copy(alpha = if (enabled) 1f else .5f),
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun GlassIconCircle(enabled: Boolean, desc: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(StudioDesign.glassFill)
        .border(1.dp, StudioDesign.glassEdge, CircleShape)
        .clickable(enabled = enabled) { onClick() }, contentAlignment = Alignment.Center) { icon() }
}

/** The factory tuning the curve builds on. The controls change the sound relative to it. */
@Composable
private fun BasePicker(model: AppModel, eq: CustomEQ, buds: io.github.ilay33.airrepsstudio.race.protocol.BudsState) {
    var open by remember { mutableStateOf(false) }
    EditorCard {
        Row(Modifier.fillMaxWidth().clickable { open = true }.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.base), style = MaterialTheme.typography.titleSmall, color = StudioDesign.text)
                Text(stringResource(if (eq.base == null) R.string.base_flat_detail else R.string.base_detail),
                    style = MaterialTheme.typography.bodySmall, color = StudioDesign.secondary)
            }
            Box {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    eq.base?.let { Icon(it.icon(), null, Modifier.size(18.dp), tint = StudioDesign.accent) }
                    Text(eq.base?.let { model.presetName(it, buds) } ?: stringResource(R.string.base_flat).substringBefore(" ("),
                        style = MaterialTheme.typography.labelLarge, color = StudioDesign.accent,
                        modifier = Modifier.padding(start = 6.dp))
                    Icon(Icons.Rounded.UnfoldMore, null, Modifier.size(18.dp), tint = StudioDesign.accent)
                }
                ExpressiveMenu(open, { open = false }, listOf(
                    AppModel.availablePresets(buds).map { p ->
                        MenuAction(model.presetName(p, buds), p.icon(), selected = eq.base == p) { model.updateCustom(eq.copy(base = p)) }
                    },
                    listOf(MenuAction(stringResource(R.string.base_flat), Icons.Rounded.Remove, selected = eq.base == null) {
                        model.updateCustom(eq.copy(base = null))
                    }),
                ))
            }
        }
    }
}

/** Result or controls, for an EQ from "Find my sound". */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FoundTabs(adjusting: Boolean, onPick: (Boolean) -> Unit) {
    GlassSegmented(listOf(stringResource(R.string.found_tab_result), stringResource(R.string.found_tab_adjust)),
        selected = if (adjusting) 1 else 0, onPick = { onPick(it == 1) })
}

/** Simple, 10-band or parametric as a connected button group. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ModePicker(mode: EQMode, onPick: (EQMode) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassSegmented(EQMode.entries.map { stringResource(it.title()) }, selected = EQMode.entries.indexOf(mode),
            onPick = { onPick(EQMode.entries[it]) })
        Text(stringResource(mode.summary()), style = MaterialTheme.typography.bodySmall,
            color = StudioDesign.secondary, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun Explanation(text: String?) {
    Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(if (text == null) Icons.Rounded.Info else Icons.Rounded.GraphicEq, null, Modifier.size(16.dp),
            tint = StudioDesign.secondary)
        Text(text ?: stringResource(R.string.hint_move), style = MaterialTheme.typography.bodySmall,
            color = StudioDesign.secondary)
    }
}

/** Bass, mids, treble: as the morphing shape (default) or as three sliders. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BasicEditor(model: AppModel, eq: CustomEQ) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ui", 0) }
    var shape by remember { mutableStateOf(prefs.getBoolean("simpleShape", true)) }
    var focused by rememberSaveable { mutableStateOf<Int?>(null) }
    val names = toneNames.map { stringResource(it) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        EditorCard { EQGraph(eq.bands, Modifier.fillMaxWidth().height(if (shape) 72.dp else 130.dp).padding(8.dp)) }
        if (shape) {
            ToneBlob(eq.tone, names, onChange = { gains ->
                var c = eq
                gains.forEachIndexed { i, g -> c = c.withTone(i, g) }
                model.updateCustom(c)
            }, onFocus = { focused = it }, modifier = Modifier.padding(vertical = 4.dp))
            if (io.github.ilay33.airrepsstudio.BuildConfig.DEBUG && !io.github.ilay33.airrepsstudio.DemoMode.screenshots) GlassTuningPanel()
        } else {
            EditorCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    (0 until 3).forEach { i -> ToneSlider(eq, i, names[i], model) { focused = i } }
                }
            }
        }
        Explanation(focused?.takeIf { it in names.indices }?.let { "${names[it]} · ${toneRanges[it]}: ${stringResource(toneDetails[it])}" }
            ?: if (shape) stringResource(R.string.shape_hint) else null)
        GlassSegmented(listOf(stringResource(R.string.view_shape), stringResource(R.string.view_sliders)),
            selected = if (shape) 0 else 1,
            onPick = { val value = it == 0; shape = value; prefs.edit { putBoolean("simpleShape", value) } })
    }
}

@Composable
private fun ToneSlider(eq: CustomEQ, i: Int, name: String, model: AppModel, onFocus: () -> Unit) {
    val gain = eq.tone.getOrNull(i) ?: 0.0
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = StudioDesign.text)
            Text(toneRanges[i], style = MaterialTheme.typography.bodySmall, color = StudioDesign.secondary,
                modifier = Modifier.padding(start = 8.dp).weight(1f))
            Text(dbText(gain), style = MaterialTheme.typography.labelLarge, color = StudioDesign.text)
        }
        ValueSlider(
            value = gain.toFloat(),
            onValueChange = { v ->
                onFocus()
                val g = v.roundToInt().toDouble()
                if (g != gain) model.updateCustom(eq.withTone(i, g))
            },
            valueRange = -6f..6f,
            steps = 11,
        )
    }
}

private fun dbText(g: Double): String {
    val n = g.roundToInt()
    return if (n == 0) "0 dB" else "${if (n > 0) "+" else "−"}${kotlin.math.abs(n)} dB"
}

@Composable
private fun GraphicEditor(model: AppModel, eq: CustomEQ) {
    var focused by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        EditorCard { EQGraph(eq.bands, Modifier.fillMaxWidth().height(130.dp).padding(8.dp)) }
        EditorCard {
            Box(Modifier.padding(vertical = 14.dp, horizontal = 4.dp)) {
                GraphicSliders(eq.bands.map { it.gain }, onChange = { i, g ->
                    // The sliders are the 10 graphic bands; an EQ with fewer bands must not index past them.
                    if (i in eq.bands.indices) model.updateCustom(eq.copy(bands = eq.bands.toMutableList().also { it[i] = it[i].copy(gain = g) }))
                }, onFocus = { focused = it }, selected = focused ?: -1, onExact = { i, g ->
                    if (i in eq.bands.indices) model.updateCustom(eq.copy(
                        mode = EQMode.GRAPHIC,
                        bands = eq.bands.toMutableList().also { it[i] = it[i].copy(gain = GraphicGain.exact(g)) },
                    ))
                })
            }
        }
        val region = focused?.let { regions.getOrNull(it) }
        Explanation(focused?.takeIf { it in GraphicEQ.labels.indices && region != null }?.let { "${GraphicEQ.labels[it]} Hz · ${stringResource(region!!)}: ${stringResource(regionDetails.getValue(region))}" })
    }
}

@Composable
private fun ParametricEditor(model: AppModel, eq: CustomEQ) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    if (selected !in eq.bands.indices) selected = eq.bands.lastIndex.coerceAtLeast(0)
    fun update(i: Int, b: PEQBand) = model.updateCustom(eq.copy(bands = eq.bands.toMutableList().also { it[i] = b.clamped }))

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        EditorCard {
            EQGraph(eq.bands, Modifier.fillMaxWidth().height(240.dp).padding(8.dp), editable = true, selected = selected,
                onSelect = { selected = it }, onChange = ::update)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(eq.bands) { i, _ ->
                    Box(Modifier.clip(CircleShape)
                        .background(if (i == selected) StudioDesign.accent else StudioDesign.glassFill)
                        .border(1.dp, StudioDesign.glassEdge, CircleShape)
                        .clickable { selected = i }.padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = if (i == selected) Color.White else StudioDesign.secondary, fontSize = 13.sp)
                    }
                }
            }
            GlassIconCircle(enabled = eq.bands.size < AirohaPEQ.MAX_BANDS, desc = stringResource(R.string.add_band), onClick = {
                model.updateCustom(eq.copy(bands = eq.bands + CustomEQ.nextBand(eq.bands)))
                selected = eq.bands.size
            }) { Icon(Icons.Rounded.Add, stringResource(R.string.add_band), tint = StudioDesign.text) }
            GlassIconCircle(enabled = eq.bands.size > 1, desc = stringResource(R.string.remove_band), onClick = {
                model.updateCustom(eq.copy(bands = eq.bands.filterIndexed { i, _ -> i != selected }))
                selected = (selected - 1).coerceAtLeast(0)
            }) { Icon(Icons.Rounded.Remove, stringResource(R.string.remove_band), tint = StudioDesign.text) }
        }
        val bandOn = stringResource(R.string.band_on)
        eq.bands.getOrNull(selected)?.let { band ->
            EditorCard {
                Column(Modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.band_n, selected + 1), style = MaterialTheme.typography.titleSmall,
                            color = StudioDesign.accent, modifier = Modifier.weight(1f))
                        // A switched-off band stays in the list and adds nothing to the curve.
                        StudioLiquidToggle(checked = band.enabled, onCheckedChange = { update(selected, band.copy(enabled = it)) },
                            modifier = Modifier.semantics { contentDescription = bandOn })
                    }
                    // Shelves are drawn and fitted into peaking bands before sending: the buds only play peaking bands.
                    val kinds = listOf(PEQBand.Kind.PEAKING to R.string.band_filter_peak, PEQBand.Kind.LOW_SHELF to R.string.band_filter_low_shelf,
                        PEQBand.Kind.HIGH_SHELF to R.string.band_filter_high_shelf)
                    GlassSegmented(kinds.map { stringResource(it.second) },
                        selected = kinds.indexOfFirst { it.first == band.kind }.coerceAtLeast(0),
                        onPick = { update(selected, band.copy(kind = kinds[it].first)) },
                        modifier = Modifier.padding(vertical = 4.dp))
                    LabeledSlider(stringResource(R.string.frequency), BandText.frequency(band.frequency),
                        log10(band.frequency).toFloat(), log10(AirohaPEQ.FREQUENCY_MIN).toFloat()..log10(AirohaPEQ.FREQUENCY_MAX).toFloat()) { v ->
                        val f = 10.0.pow(v.toDouble())
                        update(selected, band.copy(frequency = if (f >= 1000) (f / 10).roundToInt() * 10.0 else f.roundToInt().toDouble()))
                    }
                    LabeledSlider(stringResource(R.string.gain), BandText.gain(band.gain), band.gain.toFloat(),
                        AirohaPEQ.GAIN_MIN.toFloat()..AirohaPEQ.GAIN_MAX.toFloat()) { v ->
                        update(selected, band.copy(gain = (v * 10).roundToInt() / 10.0))
                    }
                    LabeledSlider(stringResource(R.string.q_width), "Q %.2f".format(band.q), log10(band.q).toFloat(),
                        log10(AirohaPEQ.Q_MIN).toFloat()..log10(AirohaPEQ.Q_MAX).toFloat()) { v ->
                        update(selected, band.copy(q = (10.0.pow(v.toDouble()) * 100).roundToInt() / 100.0))
                    }
                }
            }
        }
        Text(stringResource(R.string.parametric_footer), style = MaterialTheme.typography.bodySmall,
            color = StudioDesign.secondary, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun LabeledSlider(title: String, value: String, position: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = StudioDesign.text, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.labelLarge, color = StudioDesign.secondary)
        }
        ValueSlider(value = position.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

/** What the changes refer to, and the way back to 0 dB. */
@Composable
private fun ResetRow(model: AppModel, eq: CustomEQ, buds: io.github.ilay33.airrepsstudio.race.protocol.BudsState) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(eq.base?.let { stringResource(R.string.changes_vs, model.presetName(it, buds)) } ?: stringResource(R.string.no_base),
            style = MaterialTheme.typography.bodySmall, color = StudioDesign.secondary,
            modifier = Modifier.weight(1f).padding(start = 4.dp))
        GlassPillButton(stringResource(R.string.reset_0db), primary = false, enabled = eq.bands.any { it.gain != 0.0 }) {
            model.updateCustom(eq.reset())
        }
    }
}

/** Region label for the understood-change summary. */
@Composable
private fun describeRegionLabel(region: DescribeRegion): String = stringResource(when (region) {
    DescribeRegion.BASS -> R.string.describe_region_bass
    DescribeRegion.PUNCH -> R.string.describe_region_punch
    DescribeRegion.MUDDY -> R.string.describe_region_muddy
    DescribeRegion.VOCALS -> R.string.describe_region_vocals
    DescribeRegion.SHRILL -> R.string.describe_region_shrill
    DescribeRegion.TREBLE -> R.string.describe_region_treble
    DescribeRegion.WARM -> R.string.describe_region_warm
    DescribeRegion.THIN -> R.string.describe_region_thin
    DescribeRegion.DULL -> R.string.describe_region_dull
    DescribeRegion.FLAT -> R.string.describe_region_flat
})

/**
 * "Describe your sound": plain words ("too much bass", "vocals shrill", "I like Pure Voice but less
 * shrill") parsed on-device into a candidate curve. Preview plays it live over a snapshot of this EQ;
 * Keep stores it here, New EQ stores it as its own EQ, Discard (or leaving) restores the snapshot.
 */
@Composable
private fun DescribeSoundPanel(model: AppModel, eq: CustomEQ, buds: io.github.ilay33.airrepsstudio.race.protocol.BudsState) {
    var text by rememberSaveable(eq.id) { mutableStateOf("") }
    // Answer to "more or less?" for a wish that named a change but no direction; reset on retype.
    var assuming by rememberSaveable(eq.id) { mutableStateOf<String?>(null) }
    var strengthIndex by rememberSaveable(eq.id) { mutableIntStateOf(1) }
    val strengths = listOf(0.6, 1.0, 1.5)
    val strength = strengths[strengthIndex.coerceIn(strengths.indices)]
    /** Snapshot of this EQ while a candidate is playing; null when not previewing. */
    var original by remember(eq.id) { mutableStateOf<CustomEQ?>(null) }
    var message by remember(eq.id) { mutableStateOf<String?>(null) }
    val keptText = stringResource(R.string.describe_kept)
    val createdText = stringResource(R.string.describe_created)
    val newNameSuffix = stringResource(R.string.describe_new_name_suffix)

    val presetNames = remember(buds, eq.id) {
        AppModel.availablePresets(buds).associateWith { model.presetName(it, buds) }
    }
    val result = remember(text, presetNames, assuming) {
        if (text.isBlank()) null
        else DescribeSound.parse(text, presetNames, assuming?.let { DescribeDirection.valueOf(it) })
    }
    val candidate = result?.takeIf { it.understood }?.applyTo(original ?: eq, strength)

    // Leaving the editor mid-preview must not silently keep the candidate.
    val latestOriginal by rememberUpdatedState(original)
    DisposableEffect(eq.id) {
        onDispose { latestOriginal?.let { model.updateCustom(it) } }
    }

    fun playPreview() {
        val c = candidate ?: return
        if (original == null) original = eq
        message = null
        model.updateCustom(c)
    }
    // FlyEQ 0.9.24: while a described change previews, rewording it (or a
    // strength change) keeps playing the new wording at once - the change
    // stays with the EQ instead of the old candidate lingering.
    LaunchedEffect(candidate, original) {
        val c = candidate
        if (original != null && c != null && c != eq) model.updateCustom(c)
    }
    fun pickStrength(index: Int) {
        strengthIndex = index
        val snapshot = original
        if (snapshot != null && result != null && result.understood) {
            model.updateCustom(result.applyTo(snapshot, strengths[index]))
        }
    }

    EditorCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.describe_title), style = MaterialTheme.typography.titleSmall,
                color = StudioDesign.text)
            Text(stringResource(R.string.describe_hint), style = MaterialTheme.typography.bodySmall,
                color = StudioDesign.secondary)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(200); assuming = null; message = null },
                placeholder = { Text(stringResource(R.string.describe_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(focusedContainerColor = StudioDesign.glassFill,
                    unfocusedContainerColor = StudioDesign.glassFill,
                    focusedTextColor = StudioDesign.text, unfocusedTextColor = StudioDesign.text,
                    focusedIndicatorColor = StudioDesign.accent, unfocusedIndicatorColor = StudioDesign.glassEdge,
                    focusedLabelColor = StudioDesign.accent, unfocusedLabelColor = StudioDesign.secondary,
                    cursorColor = StudioDesign.accent),
            )
            val asksDirection = result?.asksDirection
            if (asksDirection != null) {
                // The wish named a change but not which way: ask, then re-parse assuming the answer.
                Text(stringResource(R.string.describe_asks_direction, describeRegionLabel(asksDirection)),
                    style = MaterialTheme.typography.bodySmall, color = StudioDesign.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPillButton(stringResource(R.string.describe_more), primary = true) {
                        assuming = DescribeDirection.MORE.name
                    }
                    GlassPillButton(stringResource(R.string.describe_less), primary = false) {
                        assuming = DescribeDirection.LESS.name
                    }
                }
            } else if (text.isNotBlank() && result != null && !result.understood) {
                Text(stringResource(R.string.describe_not_understood),
                    style = MaterialTheme.typography.bodySmall, color = StudioDesign.secondary)
            }
            if (candidate != null && result != null) {
                val summary = buildList {
                    result.basePreset?.let {
                        add(stringResource(R.string.describe_base, presetNames[it] ?: it.displayName))
                    }
                    result.intents.forEach { intent ->
                        add(if (intent.region == DescribeRegion.FLAT) describeRegionLabel(intent.region)
                            else "${describeRegionLabel(intent.region)} ${GraphicGain.text(intent.deltaDb * strength)} dB")
                    }
                }.joinToString(" · ")
                Text(stringResource(R.string.describe_understood, summary),
                    style = MaterialTheme.typography.bodySmall, color = StudioDesign.text)
                EQGraph(candidate.bands, Modifier.fillMaxWidth().height(90.dp).padding(4.dp))
                GlassSegmented(
                    listOf(stringResource(R.string.describe_gentler), stringResource(R.string.describe_normal),
                        stringResource(R.string.describe_stronger)),
                    selected = strengthIndex, onPick = ::pickStrength,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPillButton(stringResource(
                        if (original == null) R.string.describe_preview else R.string.describe_previewing),
                        primary = original == null) { playPreview() }
                    GlassPillButton(stringResource(R.string.describe_keep), primary = true) {
                        val snapshot = original
                        model.updateCustom(candidate)
                        original = null
                        message = keptText
                        // FlyEQ 0.9.24: a kept described change is undoable,
                        // back to the EQ as it was before the preview.
                        if (snapshot != null && snapshot != candidate) {
                            model.offerUndo(keptText) { model.updateCustom(snapshot) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPillButton(stringResource(R.string.describe_new_eq), primary = false) {
                        // Restore this EQ first, then store the candidate as its own EQ and play that.
                        original?.let { model.updateCustom(it) }
                        val shared = SharedPreset(
                            name = "${eq.name} $newNameSuffix",
                            base = candidate.base?.raw,
                            curve = SharedPreset.Curve.Parametric(candidate.bands),
                            origin = model.presetOrigin(candidate.base),
                        )
                        val newId = model.importPreset(shared)
                        original = null
                        if (newId != null) {
                            model.applyCustom(newId)
                            message = createdText
                        }
                    }
                    if (original != null) {
                        GlassPillButton(stringResource(R.string.describe_discard), primary = false) {
                            original?.let { model.updateCustom(it) }
                            original = null
                        }
                    }
                }
            }
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = StudioDesign.accent)
            }
        }
    }
}
