package io.github.ilay33.airrepsstudio.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.sound.ListeningSetup
import io.github.ilay33.airrepsstudio.race.sound.ListeningSetups
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.sound.SoundSliders
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Hoisted so recomposition (slider drags, import typing, buds updates) does
// not re-allocate shapes/arrangements/rows or re-clamp the ready sounds.
// None of these read theme or composition state, so they can never go stale;
// theme colors stay read in composition (StudioDesign.text reads darkState).
private val PanelCardShape = RoundedCornerShape(21.dp)
private val SetupCardShape = RoundedCornerShape(16.dp)
private val PillShape = RoundedCornerShape(50)
private val ImportErrorColor = Color(0xFFF2555A)
private val ToneValueRange = SoundSliders.MIN.toFloat()..SoundSliders.MAX.toFloat()
private val ZeroTone = listOf(0.0, 0.0, 0.0)
private val Spaced4 = Arrangement.spacedBy(4.dp)
private val Spaced8 = Arrangement.spacedBy(8.dp)
private val Spaced12 = Arrangement.spacedBy(12.dp)
private val BuiltinSetupRows = ListeningSetups.builtins.chunked(2)
private val ReadySoundRows =
    SoundSliders.readyMade.map { it to SoundSliders.clampTone(it.tone) }.chunked(3)

/**
 * Setups + Sound v2.0 (additive panel on the EQ tab, below the stock
 * presets). Nothing here talks to the earbuds directly: a setup is applied
 * only through the existing AppModel APIs — setEQ, setNoise, setOption and
 * previewSound — and every part is re-checked first (AppModel.canWrite,
 * the model's noise modes, AppModel.availablePresets,
 * AppModel.optionWritable, which includes the OutgoingGuard approval).
 * Parts the connected earbuds do not support are skipped and counted in
 * the status line instead of being sent.
 *
 * A setup's Bass/Voice/Treble tone (and the Sound sliders) play through
 * the existing previewSound live curve: try-before-saving. The preview
 * stays live until Stop (endPreview + restore of what played before),
 * Save (addFoundEQ stores it as a normal custom EQ), or another EQ is
 * picked. It is deliberately not ended on dispose: this panel lives in a
 * LazyColumn item, which also disposes when scrolled away.
 *
 * Glass follows StudioDesign / SetupGuidePanel: StudioGlassSurface cards
 * (lightweight glass in scrolling content, no backdrop sampling of the
 * layer containing the controls) and StudioLiquidSlider for the sliders.
 */
@Composable
internal fun SetupsSoundPanel(model: AppModel) {
    val budsState = model.buds.collectAsStateWithLifecycle()
    val buds by budsState
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var setupsExpanded by remember { mutableStateOf(true) }
    var soundExpanded by remember { mutableStateOf(true) }
    var tone by remember { mutableStateOf(ZeroTone) }
    var previewing by remember { mutableStateOf(false) }
    var previousChoice by remember { mutableStateOf<AppModel.Choice?>(null) }
    var confirmSetup by remember { mutableStateOf<ListeningSetup?>(null) }
    var applying by remember { mutableStateOf(false) }
    var appliedId by remember { mutableStateOf<String?>(null) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf(false) }
    var setupStatus by remember { mutableStateOf<String?>(null) }
    var soundStatus by remember { mutableStateOf<String?>(null) }

    // Derived: recomputes only when buds (or the import text) actually
    // changes, not on every tone/import recomposition of this panel.
    val canWrite by remember { derivedStateOf { AppModel.canWrite(budsState.value) } }
    val canPreview by remember {
        derivedStateOf { canWrite && budsState.value.allowsCustomEQ }
    }
    val importEnabled by remember {
        derivedStateOf { importText.isNotBlank() && !applying }
    }

    // Status templates, filled in after the action (same pattern as the Lab panels).
    val notReadyText = stringResource(R.string.panel_setup_v2_not_ready)
    val appliedTemplate = stringResource(R.string.panel_setup_v2_applied, "%NAME%")
    val appliedSkippedTemplate = stringResource(R.string.panel_setup_v2_applied_skipped, "%NAME%", -1)
    val shareSubjectTemplate = stringResource(R.string.panel_setup_v2_share_subject, "%NAME%")
    val shareTextTemplate = stringResource(R.string.panel_setup_v2_share_text, "%NAME%", "%LINK%", "%CODE%")
    val currentName = stringResource(R.string.panel_setup_v2_current_name)
    val soundNotReadyText = stringResource(R.string.panel_sound_v2_not_ready)
    val soundUnavailableText = stringResource(R.string.panel_sound_v2_custom_unavailable)
    val previewingText = stringResource(R.string.panel_sound_v2_previewing)
    val savedText = stringResource(R.string.panel_sound_v2_saved)
    val saveFailedText = stringResource(R.string.panel_sound_v2_save_failed)
    val stoppedText = stringResource(R.string.panel_sound_v2_stopped)

    fun displayName(setup: ListeningSetup): String = when (setup.id) {
        "commute" -> context.getString(R.string.panel_setup_v2_commute)
        "gym" -> context.getString(R.string.panel_setup_v2_gym)
        "sleep" -> context.getString(R.string.panel_setup_v2_sleep)
        "calls" -> context.getString(R.string.panel_setup_v2_calls)
        "quiet-home" -> context.getString(R.string.panel_setup_v2_quiet_home)
        else -> setup.name
    }

    fun shareSetup(setup: ListeningSetup) {
        val name = displayName(setup)
        val text = shareTextTemplate
            .replace("%NAME%", name)
            .replace("%LINK%", ListeningSetups.link(setup))
            .replace("%CODE%", ListeningSetups.code(setup))
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, shareSubjectTemplate.replace("%NAME%", name))
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(intent, shareSubjectTemplate.replace("%NAME%", name)),
            )
        }
    }

    fun capturePrevious() {
        if (!previewing) {
            previousChoice = model.choice(buds)
                ?: buds.eqPreset?.let { AppModel.Choice.Preset(it) }
        }
    }

    fun stopPreview(status: (String) -> Unit) {
        model.endPreview()
        model.restore(previousChoice)
        previewing = false
        previousChoice = null
        appliedId = null
        status(stoppedText)
    }

    /**
     * Applies [setup] one write at a time. Sequencing matters: AppModel
     * keeps only one queued option write, so firing every setOption at
     * once would drop all but the first and last. Each step waits for the
     * previous pending write to clear (bounded, then it moves on).
     */
    fun applySetup(setup: ListeningSetup) {
        if (applying) return
        if (!canWrite) {
            setupStatus = notReadyText
            return
        }
        applying = true
        setupStatus = null
        scope.launch {
            var skipped = 0
            suspend fun waitIdle(pending: () -> Boolean) {
                repeat(50) {
                    if (!pending()) return
                    delay(100)
                }
            }
            capturePrevious()
            model.endPreview()
            previewing = false

            // EQ / tone first, then options, then the listening mode.
            val setupTone = SoundSliders.clampTone(setup.tone)
            if (setupTone.any { it != 0.0 }) {
                if (buds.allowsCustomEQ) {
                    val base = setup.eq?.takeIf { it in AppModel.availablePresets(buds) }
                    if (setup.eq != null && base == null) skipped++
                    model.previewSound(setupTone, base ?: model.hearingTestBase())
                    tone = setupTone
                    previewing = true
                } else {
                    skipped++
                    val eq = setup.eq
                    if (eq != null && eq in AppModel.availablePresets(buds)) model.setEQ(eq)
                    else if (eq != null) skipped++
                }
            } else {
                val eq = setup.eq
                if (eq != null) {
                    if (eq in AppModel.availablePresets(buds)) model.setEQ(eq) else skipped++
                }
            }
            waitIdle { model.pendingEQ.value != null }

            for ((option, value) in ListeningSetups.orderedOptions(setup.options)) {
                if (model.optionWritable(option, buds) && value in option.values) {
                    waitIdle { model.pendingOption.value != null }
                    model.setOption(option, value)
                } else {
                    skipped++
                }
            }
            waitIdle { model.pendingOption.value != null }

            val noise = setup.noise
            if (noise != null) {
                if (noise in model.noiseModes()) {
                    waitIdle { model.pendingNoise.value != null }
                    model.setNoise(noise)
                } else {
                    skipped++
                }
            }

            appliedId = setup.id
            val name = displayName(setup)
            setupStatus = if (skipped == 0) {
                appliedTemplate.replace("%NAME%", name)
            } else {
                appliedSkippedTemplate.replace("%NAME%", name).replace("-1", skipped.toString())
            }
            applying = false
        }
    }

    fun previewTone(newTone: List<Double>) {
        tone = SoundSliders.clampTone(newTone)
        if (!canWrite) {
            soundStatus = soundNotReadyText
            return
        }
        if (!buds.allowsCustomEQ) {
            soundStatus = soundUnavailableText
            return
        }
        capturePrevious()
        model.previewSound(tone, model.hearingTestBase())
        previewing = true
        soundStatus = previewingText
    }

    // Stable callbacks so SetupCard / PillButton / ToneSlider / PanelHeader
    // can skip recomposition when only tone or the import text changes.
    // rememberUpdatedState forwards to the latest composition's function, so
    // a remembered lambda never captures stale buds/canWrite/templates;
    // delegated state (tone, confirmSetup, ...) is read/written through its
    // stable MutableState at call time, not as a stale snapshot.
    val latestShareSetup = rememberUpdatedState<(ListeningSetup) -> Unit> { shareSetup(it) }
    val latestStopPreview =
        rememberUpdatedState<((String) -> Unit) -> Unit> { stopPreview(it) }
    val latestPreviewTone = rememberUpdatedState<(List<Double>) -> Unit> { previewTone(it) }
    val stableShareSetup =
        remember { { setup: ListeningSetup -> latestShareSetup.value(setup) } }
    val stableStopPreview =
        remember { { status: (String) -> Unit -> latestStopPreview.value(status) } }
    val stablePreviewTone =
        remember { { newTone: List<Double> -> latestPreviewTone.value(newTone) } }
    val toneState = rememberUpdatedState(tone)
    val onBassChange = remember {
        { value: Double ->
            tone = SoundSliders.clampTone(listOf(value, toneState.value[1], toneState.value[2]))
        }
    }
    val onVoiceChange = remember {
        { value: Double ->
            tone = SoundSliders.clampTone(listOf(toneState.value[0], value, toneState.value[2]))
        }
    }
    val onTrebleChange = remember {
        { value: Double ->
            tone = SoundSliders.clampTone(listOf(toneState.value[0], toneState.value[1], value))
        }
    }
    val onToneChangeFinished = remember { { stablePreviewTone(toneState.value) } }
    val onToggleSetups = remember { { setupsExpanded = !setupsExpanded } }
    val onToggleSound = remember { { soundExpanded = !soundExpanded } }
    val onImportTextChange =
        remember { { text: String -> importText = text; importError = false } }
    val onDismissConfirm = remember { { confirmSetup = null } }
    val onStopSetupTone = remember { { stableStopPreview { setupStatus = it } } }
    val onStopSound = remember { { stableStopPreview { soundStatus = it } } }
    val onResetTone = remember { { stablePreviewTone(ZeroTone) } }
    val onImport = remember {
        {
            val decoded = ListeningSetups.decode(importText)
            if (decoded == null) {
                importError = true
            } else {
                importText = ""
                confirmSetup = decoded
            }
        }
    }
    val onSaveSound = remember(model, savedText, saveFailedText) {
        {
            val id = model.addFoundEQ(tone, model.hearingTestBase())
            if (id == null) {
                soundStatus = saveFailedText
            } else {
                // addFoundEQ already ended the preview and plays the saved EQ.
                previewing = false
                previousChoice = null
                soundStatus = savedText
            }
        }
    }
    // Keyed on buds: the captured snapshot is refreshed whenever buds change,
    // while tone is read through its delegate at click time.
    val onShareCurrent = remember(buds, currentName, model) {
        {
            val current = ListeningSetup(
                id = "current",
                name = currentName,
                noise = buds.noiseControl,
                eq = model.currentBase() ?: buds.eqPreset,
                tone = tone,
                options = ListeningSetups.shareableOptions.mapNotNull { option ->
                    buds.settings?.value(option)?.let { option to it }
                }.toMap(),
            )
            stableShareSetup(current)
        }
    }

    Column(verticalArrangement = Spaced12) {
        // ---- Setups ----
        StudioGlassSurface(Modifier.fillMaxWidth(), PanelCardShape) {
            Column(Modifier.padding(16.dp)) {
                PanelHeader(
                    title = stringResource(R.string.panel_setup_v2_title),
                    expanded = setupsExpanded,
                    onToggle = onToggleSetups,
                )
                if (setupsExpanded) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.panel_setup_v2_sub),
                        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    BuiltinSetupRows.forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Spaced8,
                        ) {
                            row.forEach { setup ->
                                key(setup.id) {
                                    val onClick = remember(setup.id) {
                                        { confirmSetup = setup }
                                    }
                                    val onShare = remember(setup.id) {
                                        { stableShareSetup(setup) }
                                    }
                                    SetupCard(
                                        name = displayName(setup),
                                        detail = setupDetail(setup),
                                        applied = appliedId == setup.id,
                                        enabled = !applying,
                                        onClick = onClick,
                                        onShare = onShare,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (!canWrite) {
                        Text(notReadyText, color = StudioDesign.secondary, fontSize = 12.sp)
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(horizontalArrangement = Spaced8) {
                        PillButton(
                            text = stringResource(R.string.panel_setup_v2_share_current),
                            primary = false,
                            enabled = true,
                            onClick = onShareCurrent,
                        )
                        if (previewing) {
                            PillButton(
                                text = stringResource(R.string.panel_setup_v2_stop_tone),
                                primary = false,
                                enabled = !applying,
                                onClick = onStopSetupTone,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.panel_setup_v2_import_title),
                        color = StudioDesign.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = importText,
                        onValueChange = onImportTextChange,
                        label = { Text(stringResource(R.string.panel_setup_v2_import_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    Text(
                        stringResource(R.string.panel_setup_v2_import_hint),
                        color = StudioDesign.secondary, fontSize = 12.sp,
                    )
                    if (importError) {
                        Text(
                            stringResource(R.string.panel_setup_v2_import_error),
                            color = ImportErrorColor, fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    PillButton(
                        text = stringResource(R.string.panel_setup_v2_import_button),
                        primary = true,
                        enabled = importEnabled,
                        onClick = onImport,
                    )
                    setupStatus?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = StudioDesign.text, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                    if (applying) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.panel_setup_v2_applying),
                            color = StudioDesign.secondary, fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        // ---- Sound ----
        StudioGlassSurface(Modifier.fillMaxWidth(), PanelCardShape) {
            Column(Modifier.padding(16.dp)) {
                PanelHeader(
                    title = stringResource(R.string.panel_sound_v2_title),
                    expanded = soundExpanded,
                    onToggle = onToggleSound,
                )
                if (soundExpanded) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.panel_sound_v2_sub),
                        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    ReadySoundRows.forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Spaced8,
                        ) {
                            row.forEach { (sound, clampedTone) ->
                                key(sound.id) {
                                    val onClick = remember(sound.id) {
                                        { stablePreviewTone(sound.tone) }
                                    }
                                    PillButton(
                                        text = readySoundName(sound.id),
                                        primary = tone == clampedTone,
                                        enabled = true,
                                        modifier = Modifier.weight(1f),
                                        center = true,
                                        onClick = onClick,
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    ToneSlider(
                        label = stringResource(R.string.panel_sound_v2_bass),
                        value = tone[0],
                        enabled = true,
                        onValueChange = onBassChange,
                        onValueChangeFinished = onToneChangeFinished,
                    )
                    ToneSlider(
                        label = stringResource(R.string.panel_sound_v2_voice),
                        value = tone[1],
                        enabled = true,
                        onValueChange = onVoiceChange,
                        onValueChangeFinished = onToneChangeFinished,
                    )
                    ToneSlider(
                        label = stringResource(R.string.panel_sound_v2_treble),
                        value = tone[2],
                        enabled = true,
                        onValueChange = onTrebleChange,
                        onValueChangeFinished = onToneChangeFinished,
                    )
                    Text(
                        stringResource(R.string.panel_sound_v2_preview_note),
                        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp,
                    )
                    if (!canWrite) {
                        Spacer(Modifier.height(4.dp))
                        Text(soundNotReadyText, color = StudioDesign.secondary, fontSize = 12.sp)
                    } else if (!buds.allowsCustomEQ) {
                        Spacer(Modifier.height(4.dp))
                        Text(soundUnavailableText, color = StudioDesign.secondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Spaced8) {
                        PillButton(
                            text = stringResource(R.string.panel_sound_v2_save),
                            primary = true,
                            enabled = canPreview,
                            onClick = onSaveSound,
                        )
                        if (previewing) {
                            PillButton(
                                text = stringResource(R.string.panel_sound_v2_stop),
                                primary = false,
                                enabled = true,
                                onClick = onStopSound,
                            )
                        }
                        PillButton(
                            text = stringResource(R.string.panel_sound_v2_reset),
                            primary = false,
                            enabled = true,
                            onClick = onResetTone,
                        )
                    }
                    soundStatus?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = StudioDesign.text, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
        }
    }

    confirmSetup?.let { setup ->
        AlertDialog(
            onDismissRequest = onDismissConfirm,
            title = {
                Text(stringResource(R.string.panel_setup_v2_confirm_title, displayName(setup)))
            },
            text = {
                Column(verticalArrangement = Spaced4) {
                    Text(stringResource(R.string.panel_setup_v2_confirm_body))
                    setup.noise?.let {
                        Text(stringResource(R.string.panel_setup_v2_summary_noise, noiseName(it)))
                    }
                    setup.eq?.let {
                        Text(
                            stringResource(
                                R.string.panel_setup_v2_summary_eq,
                                model.presetName(it, buds),
                            ),
                        )
                    }
                    if (setup.hasTone) {
                        Text(
                            stringResource(
                                R.string.panel_setup_v2_summary_tone,
                                toneSummary(setup.tone),
                            ),
                        )
                        Text(
                            stringResource(R.string.panel_setup_v2_tone_live_note),
                            color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp,
                        )
                    }
                    if (setup.options.isNotEmpty()) {
                        Text(
                            stringResource(
                                R.string.panel_setup_v2_summary_options,
                                setup.options.size,
                            ),
                        )
                    }
                    if (!canWrite) {
                        Text(notReadyText, color = StudioDesign.secondary, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                // Deliberately not remembered: applySetup must see the buds /
                // canWrite of the latest composition, and the dialog is not
                // composed during slider drags.
                TextButton(
                    onClick = { confirmSetup = null; applySetup(setup) },
                    enabled = canWrite && !applying,
                ) { Text(stringResource(R.string.panel_setup_v2_apply)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissConfirm) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun PanelHeader(title: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(
                if (expanded) R.string.panel_setup_v2_hide else R.string.panel_setup_v2_show,
            ),
            color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun SetupCard(
    name: String,
    detail: String,
    applied: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Keyed on the theme colors themselves: StudioDesign.text/border read
    // darkState, so a theme flip changes the keys and refreshes these.
    val accent = StudioDesign.accent
    val textColor = StudioDesign.text
    val borderColor = StudioDesign.border
    val containerColor = remember(applied, accent, textColor) {
        if (applied) accent.copy(alpha = 0.18f) else textColor.copy(alpha = 0.06f)
    }
    val border = remember(applied, accent, borderColor) {
        BorderStroke(1.dp, if (applied) accent.copy(alpha = 0.55f) else borderColor)
    }
    Surface(
        shape = SetupCardShape,
        color = containerColor,
        border = border,
        modifier = modifier.clickable(
            role = Role.Button, enabled = enabled, onClick = onClick,
        ),
    ) {
        Row(
            Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        color = StudioDesign.text, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    if (applied) {
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            Icons.Rounded.Check, contentDescription = null,
                            tint = StudioDesign.accent, modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Text(
                    detail,
                    color = StudioDesign.secondary, fontSize = 11.sp,
                    lineHeight = 15.sp, maxLines = 2,
                )
            }
            IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.panel_setup_v2_share),
                    tint = StudioDesign.accent, modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun PillButton(
    text: String,
    primary: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    center: Boolean = false,
    onClick: () -> Unit,
) {
    val accent = StudioDesign.accent
    val textColor = StudioDesign.text
    val secondary = StudioDesign.secondary
    val borderColor = StudioDesign.border
    val containerColor = remember(primary, enabled, accent, textColor) {
        when {
            primary && enabled -> accent
            primary -> accent.copy(alpha = 0.4f)
            else -> textColor.copy(alpha = 0.08f)
        }
    }
    val border = remember(primary, borderColor) {
        BorderStroke(1.dp, if (primary) Color.Transparent else borderColor)
    }
    val labelColor = remember(primary, enabled, textColor, secondary) {
        if (primary) Color.White else if (enabled) textColor else secondary
    }
    Surface(
        shape = PillShape,
        color = containerColor,
        border = border,
        modifier = modifier.clickable(
            role = Role.Button, enabled = enabled, onClick = onClick,
        ),
    ) {
        Text(
            text,
            color = labelColor,
            fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
            modifier = (if (center) Modifier.fillMaxWidth() else Modifier)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ToneSlider(
    label: String,
    value: Double,
    enabled: Boolean,
    onValueChange: (Double) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = StudioDesign.text, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.width(64.dp),
        )
        val sliderOnValueChange = remember(onValueChange) {
            { sliderValue: Float -> onValueChange(sliderValue.roundToInt().toDouble()) }
        }
        StudioLiquidSlider(
            value = value.toFloat(),
            onValueChange = sliderOnValueChange,
            modifier = Modifier.weight(1f),
            enabled = enabled,
            valueRange = ToneValueRange,
            onValueChangeFinished = onValueChangeFinished,
        )
        val dbText = remember(value) { signedDb(value) }
        Text(
            stringResource(R.string.panel_sound_v2_db, dbText),
            color = StudioDesign.secondary, fontSize = 12.sp,
            modifier = Modifier.width(52.dp),
        )
    }
}

private fun signedDb(value: Double): String {
    val db = value.roundToInt()
    return if (db > 0) "+$db" else db.toString()
}

private fun toneSummary(tone: List<Double>): String =
    SoundSliders.clampTone(tone).joinToString(" / ") { signedDb(it) }

@Composable
private fun noiseName(noise: NoiseControl): String = stringResource(
    when (noise) {
        NoiseControl.OFF -> R.string.panel_setup_v2_noise_off
        NoiseControl.ANC -> R.string.panel_setup_v2_noise_anc
        NoiseControl.TRANSPARENCY -> R.string.panel_setup_v2_noise_transparency
        NoiseControl.ADAPTIVE -> R.string.panel_setup_v2_noise_adaptive
    },
)

@Composable
private fun setupDetail(setup: ListeningSetup): String = when (setup.id) {
    "commute" -> stringResource(R.string.panel_setup_v2_commute_detail)
    "gym" -> stringResource(R.string.panel_setup_v2_gym_detail)
    "sleep" -> stringResource(R.string.panel_setup_v2_sleep_detail)
    "calls" -> stringResource(R.string.panel_setup_v2_calls_detail)
    "quiet-home" -> stringResource(R.string.panel_setup_v2_quiet_home_detail)
    else -> listOfNotNull(
        setup.noise?.let { noiseName(it) },
        setup.eq?.displayName,
    ).joinToString(" · ")
}

@Composable
private fun readySoundName(id: String): String = stringResource(
    when (id) {
        "warm" -> R.string.panel_sound_v2_ready_warm
        "bright" -> R.string.panel_sound_v2_ready_bright
        "voice" -> R.string.panel_sound_v2_ready_voice
        "bass" -> R.string.panel_sound_v2_ready_bass
        "soft" -> R.string.panel_sound_v2_ready_soft
        else -> R.string.panel_sound_v2_ready_balanced
    },
)

