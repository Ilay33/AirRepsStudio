package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.Connection
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.device.BatteryIndicators
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.ANCFilter
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalConfirmation
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalFamily
import io.github.ilay33.airrepsstudio.race.firmware.MaxPreflight
import io.github.ilay33.airrepsstudio.race.firmware.TestBuilds
import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shared so the listening-mode pill does not rebuild its gradient on every recomposition. */
private val RainbowBrush = Brush.linearGradient(StudioDesign.rainbow)

// Hoisted constant lists / regex: Controls recomposes on every buds update.
private val allNoiseModes = listOf(
    NoiseControl.OFF, NoiseControl.TRANSPARENCY, NoiseControl.ADAPTIVE, NoiseControl.ANC)
private val ancFilterChoices by lazy { ANCFilter.entries.map { it.raw } }
private val gestureOptionCandidates = listOf(
    BudsOption.WEAR_DETECTION, BudsOption.GAME_MODE, BudsOption.PRESS_SENSITIVITY_LEFT,
    BudsOption.PRESS_SENSITIVITY_RIGHT, BudsOption.PRESS_TIMING, BudsOption.END_CALL)
private val pressSensitivityOptions = listOf(
    BudsOption.PRESS_SENSITIVITY_LEFT, BudsOption.PRESS_SENSITIVITY_RIGHT)
private val catalogNameRegex = Regex("\"name\"\\s*:\\s*\"([^\"]+\\.(?:bin|up))\"")

@Composable
internal fun DisconnectedStudioScreen(
    connection: Connection,
    onConnect: () -> Unit,
    onShowAllDevices: () -> Unit,
    onSettings: () -> Unit,
    selectedTab: Int,
    onTab: (Int) -> Unit,
) {
    val searching = connection is Connection.Connecting || connection is Connection.Reconnecting
    val backdropBrush = remember {
        Brush.verticalGradient(listOf(Color(0xFF211615), Color(0xFF53302B), Color(0xFF263438), Color(0xFF12363B)))
    }
    Box(Modifier.fillMaxSize().background(backdropBrush)) {
        Canvas(Modifier.fillMaxSize().blur(if (android.os.Build.VERSION.SDK_INT >= 31) 110.dp else 0.dp)) {
            drawCircle(Color(0xFF142E2E).copy(alpha = .40f), size.width * .65f, Offset(size.width * .02f, size.height * .18f))
            drawCircle(StudioDesign.coral.copy(alpha = .23f), size.width * .62f, Offset(size.width * .94f, size.height * .35f))
            drawCircle(StudioDesign.accent.copy(alpha = .25f), size.width * .72f, Offset(size.width * .08f, size.height * .95f))
            drawRect(Color(0xFF120F10).copy(alpha = .40f))
        }
        StudioGlassSurface(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 14.dp, end = 18.dp).size(48.dp)
                .clip(CircleShape).clickable(onClick = onSettings),
            CircleShape,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Settings, stringResource(R.string.studio_language_settings), Modifier.size(26.dp), tint = StudioDesign.accent)
                UpdateSettingsDot(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp))
            }
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 25.dp).padding(top = 16.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            Image(
                painterResource(R.drawable.studio_icon), null,
                Modifier.size(96.dp).clip(RoundedCornerShape(27.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.app_name), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text(
                stringResource(R.string.studio_tagline),
                color = Color.White.copy(alpha = .72f), fontSize = 15.sp, lineHeight = 21.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(18.dp))
            if (searching) {
                if (connection is Connection.Reconnecting && connection.heySiri) {
                    // Studio 2.5.2: name the Hey Siri reconnect instead of a
                    // generic search (the change is saved, it reconnects itself).
                    Text(stringResource(R.string.panel_hey_siri_reconnecting_title),
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.panel_hey_siri_reconnecting_body),
                        color = Color.White.copy(alpha = .72f), fontSize = 13.sp, lineHeight = 18.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
                } else {
                    Text(stringResource(R.string.studio_searching), color = Color.White, fontSize = 14.sp)
                }
                Spacer(Modifier.height(14.dp))
            } else {
                val connectionHint = when (connection) {
                    Connection.NoPermission -> stringResource(R.string.studio_hint_no_permission)
                    Connection.BluetoothOff -> stringResource(R.string.studio_hint_bluetooth_off)
                    Connection.Unsupported -> stringResource(R.string.studio_hint_unsupported)
                    else -> null
                }
                connectionHint?.let {
                    Text(it, color = Color.White.copy(alpha = .72f), fontSize = 14.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            SafetyNote(Icons.Rounded.Lock, stringResource(R.string.studio_safety_read_only))
            Spacer(Modifier.height(10.dp))
            SafetyNote(Icons.Rounded.WifiTethering, stringResource(R.string.studio_safety_audio))
            Spacer(Modifier.height(10.dp))
            SafetyNote(Icons.Rounded.Bluetooth, stringResource(R.string.panel_help_bes_body))
            Spacer(Modifier.height(18.dp))
            ActionPill(stringResource(R.string.studio_connect), onConnect, primary = true, enabled = !searching)
            Spacer(Modifier.height(10.dp))
            ActionPill(stringResource(R.string.studio_show_all_devices), onShowAllDevices, primary = false, enabled = !searching)
            Spacer(Modifier.height(20.dp))
        }
        StudioTabBar(
            selectedTab, onTab,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
        )
    }
}

@Composable
private fun SafetyNote(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp).padding(top = 1.dp), tint = StudioDesign.accent)
        Text(text, color = Color.White.copy(alpha = .72f), fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
internal fun ActionPill(text: String, onClick: () -> Unit, primary: Boolean, enabled: Boolean, compact: Boolean = false, modifier: Modifier = Modifier) {
    // Fixed height, one line always: long labels (incl. Hebrew) shrink to fit
    // instead of wrapping and growing the pill tall.
    var fontSize by remember(text, compact) { mutableStateOf(if (compact) 14f else 16f) }
    Row(
        modifier.fillMaxWidth().height(if (compact) 46.dp else 50.dp).clip(CircleShape)
            .background(if (primary) StudioDesign.accent else StudioDesign.accent.copy(alpha = .22f))
            .border(1.dp, Color.White.copy(alpha = if (primary) .12f else .14f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = (if (primary) Color.White else StudioDesign.accent).copy(alpha = if (enabled) 1f else .55f),
            fontSize = fontSize.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            onTextLayout = { if (it.hasVisualOverflow && fontSize > 11f) fontSize -= 1f })
    }
}

@Composable
internal fun StudioControlsScreen(
    model: AppModel,
    connection: Connection,
    buds: BudsState,
    onSettings: () -> Unit,
    onIdentity: () -> Unit,
    padding: PaddingValues,
) {
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val connectedProfileID by model.connectedProfileID.collectAsStateWithLifecycle()
    val currentProfileID by model.currentProfileID.collectAsStateWithLifecycle()
    // The name the user chose for this device, right under the Controls title.
    val profileName = profiles.firstOrNull { it.id == connectedProfileID }?.name
        ?: profiles.firstOrNull { it.id == currentProfileID }?.name
    // Show the Bluetooth name under Controls; profile name only as fallback.
    val profile = (connection as? Connection.Ready)?.name?.takeIf { it.isNotBlank() }
        ?: profileName ?: stringResource(R.string.earbuds)
    val chip = buds.chip?.shortName ?: stringResource(R.string.panel_chipset_pending)
    val deviceModel = model.detectedModel()?.name ?: stringResource(R.string.panel_model_not_identified)
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.studio_tab_controls), color = StudioDesign.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box {
                StudioGlassSurface(Modifier.size(40.dp), CircleShape) {
                    IconButton(onClick = onSettings, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Settings, stringResource(R.string.panel_app_settings), Modifier.size(22.dp), tint = StudioDesign.accent)
                    }
                }
                UpdateSettingsDot(Modifier.align(Alignment.TopEnd))
            }
        }
        Text(profile, color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(9.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            InfoChip(chip)
            InfoChip(deviceModel)
            buds.chip?.firmware?.takeIf { it.isNotBlank() }?.let { InfoChip(stringResource(R.string.panel_fw_chip, it)) }
        }
        val newEarbuds by model.newEarbuds.collectAsStateWithLifecycle()
        newEarbuds?.let { new ->
            Spacer(Modifier.height(14.dp))
            StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.panel_new_earbuds_title), color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.panel_new_earbuds_body, new.bluetoothName),
                        color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    ActionPill(stringResource(R.string.panel_add_earbuds), { model.addNewEarbuds(model.suggestedName(new)) }, primary = true, enabled = true)
                }
            }
        }
        // Artwork + rings live on Home only, as on the site;
        // Controls gets the plain battery section at the top.
        Spacer(Modifier.height(16.dp))
        ControlsBatteryCard(buds)
        Spacer(Modifier.height(14.dp))
        PostFlashRestoreBanner(model, buds)
        SectionTitle(stringResource(R.string.panel_listening_mode))
        val supportedModes = model.noiseModes()
        val modes = remember(supportedModes) { allNoiseModes.filter { it in supportedModes } }
        if (modes.isEmpty()) {
            Text(stringResource(R.string.panel_listening_not_reported), color = StudioDesign.secondary, fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 12.dp))
        } else Column {
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp)) {
            val segmentHeight = 48.dp
            BoxWithConstraints(Modifier.fillMaxWidth().padding(5.dp).height(segmentHeight)) {
                val selectedIndex = modes.indexOf(buds.noiseControl).coerceAtLeast(0)
                val selectedAnim by animateFloatAsState(selectedIndex.toFloat(), spring(dampingRatio = .74f, stiffness = 390f), label = "mode-glass-pill")
                val itemWidth = maxWidth / modes.size.coerceAtLeast(1)
                Box(
                    Modifier.offset { IntOffset((itemWidth.roundToPx() * selectedAnim).roundToInt(), 0) }
                        .width(itemWidth).height(segmentHeight).clip(RoundedCornerShape(17.dp))
                        .background(StudioDesign.glassFill.copy(alpha = .48f))
                        .background(RainbowBrush)
                        .border(1.dp, StudioDesign.glassHighlight, RoundedCornerShape(17.dp))
                )
                Row(Modifier.fillMaxSize()) {
                    modes.forEach { mode ->
                        val selected = buds.noiseControl == mode
                        val label = stringResource(when (mode) {
                            NoiseControl.OFF -> R.string.panel_home_mode_off
                            NoiseControl.TRANSPARENCY -> R.string.panel_home_mode_transparency
                            NoiseControl.ADAPTIVE -> R.string.panel_home_mode_adaptive
                            NoiseControl.ANC -> R.string.panel_mode_anc_two_line
                        })
                        Column(
                            Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(17.dp))
                                .clickable(enabled = AppModel.canWrite(buds), role = Role.Button,
                                    onClick = { model.setNoise(mode) })
                                .semantics(mergeDescendants = true) {
                                    contentDescription = label.replace('\n', ' ')
                                    this.selected = buds.noiseControl == mode
                                }
                                .padding(horizontal = 3.dp, vertical = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(painterResource(when (mode) { NoiseControl.OFF -> R.drawable.listening_off; NoiseControl.TRANSPARENCY -> R.drawable.listening_transparency; NoiseControl.ADAPTIVE -> R.drawable.listening_adaptive; NoiseControl.ANC -> R.drawable.listening_anc }), null, Modifier.size(28.dp), tint = StudioDesign.text.copy(alpha = if (selected) 1f else .76f))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            modes.forEach { mode ->
                Text(stringResource(when (mode) { NoiseControl.OFF -> R.string.panel_home_mode_off; NoiseControl.TRANSPARENCY -> R.string.panel_home_mode_transparency; NoiseControl.ADAPTIVE -> R.string.panel_home_mode_adaptive; NoiseControl.ANC -> R.string.panel_home_mode_anc }),
                    Modifier.weight(1f), color = if (buds.noiseControl == mode) StudioDesign.text else StudioDesign.secondary,
                    fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center)
            }
        }
        }
        Spacer(Modifier.height(17.dp))
        StudioControlOptions(model, buds)
        Spacer(Modifier.height(24.dp))
    }
}

/** Read-only extra settings, scattered to where the site shows them (no Lab dump). */
@Composable
private fun ExtraReadingRows(model: AppModel, buds: BudsState, vararg settings: ExtraSetting) {
    val readings = remember(buds, settings.contentHashCode()) {
        buds.extraReadings().filter { it.setting in settings }
    }
    var maxGlFailed by remember { mutableStateOf(false) }
    for (r in readings) {
        val opt = BudsOption.entries.firstOrNull { it.raw == r.setting.index }
        val v = opt?.let { buds.settings?.value(it) }
        if (opt != null && v != null && v in opt.values) {
            // Max colour cycles only inside its current table (0..4 or proven 5..9); no choices = read-only row.
            val maxChoices = if (opt == BudsOption.MAX_COLOR)
                ExtraSetting.maxColorChoices(v, buds.deviceInfo) else null
            StudioCycleOption(extraTitle(r.setting), extraValue(r.value),
                model.optionWritable(opt, buds) && (maxChoices == null || maxChoices.isNotEmpty()), v,
                // Max colour tint by the reported setting-27 value; the
                // name beside it is the read-back display. No colour
                // picture/profile exists, so no manual override picker.
                tint = if (opt == BudsOption.MAX_COLOR) maxColorTint(v) else null) {
                // Max colour never crosses 0..4 <-> 5..9: cycle inside the current table only.
                val choices = maxChoices ?: opt.values
                if (choices.isNotEmpty() && v in choices)
                    model.setOption(opt, choices[(choices.indexOf(v) + 1) % choices.size])
            }
            if (opt == BudsOption.MAX_COLOR) {
                // Headphone Color shows the 3D model in its own tones;
                // cycling the colour above re-tints it at once. A GL
                // failure just leaves the tint dot on the row.
                if (!maxGlFailed) Buds3DView(headphones = true, color = maxColorTint(v),
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    onFailure = { maxGlFailed = true })
            }
        } else {
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(extraTitle(r.setting), Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
                Text(extraValue(r.value), color = StudioDesign.secondary, fontSize = 13.sp)
            }
        }
    }
}

/** Additional verified TigerBuilder controls. All writes return through BudsSession via AppModel. */
@Composable
private fun StudioControlOptions(model: AppModel, buds: BudsState) {
    val settings = buds.settings
    val extraReadings = remember(buds) { buds.extraReadings() }
    val shows = model::optionShown
    fun current(option: BudsOption) = settings?.value(option)?.takeIf(option::supportsReportedValue)

    if (shows(BudsOption.ANC_FILTER) || shows(BudsOption.WIND_NOISE) || shows(BudsOption.WIND_SENSITIVITY) ||
        shows(BudsOption.CONVERSATION_AWARENESS)) {
        SectionTitle(stringResource(R.string.panel_noise_environment))
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                if (shows(BudsOption.ANC_FILTER)) {
                    val value = current(BudsOption.ANC_FILTER)
                    StudioCycleOption(stringResource(R.string.option_anc_filter), stringResource(value?.let { when (ANCFilter.of(it)) {
                        ANCFilter.TRAFFIC -> R.string.anc_traffic; ANCFilter.INDOOR -> R.string.panel_anc_original; ANCFilter.MEDITATION -> R.string.anc_meditation; null -> R.string.panel_not_reported
                    } } ?: R.string.panel_not_reported),
                        value != null && model.optionWritable(BudsOption.ANC_FILTER, buds),
                        value?.let { current -> ANCFilter.entries.indexOfFirst { it.raw == current } } ?: -1) {
                        val choices = ancFilterChoices
                        val index = choices.indexOf(value)
                        if (index >= 0) model.setOption(BudsOption.ANC_FILTER, choices[(index + 1) % choices.size])
                    }
                }
                if (shows(BudsOption.WIND_NOISE)) StudioToggleOption(
                    stringResource(R.string.option_wind_noise), current(BudsOption.WIND_NOISE)?.let { it == BudsOption.WIND_NOISE.onValue },
                    current(BudsOption.WIND_NOISE) != null && model.optionWritable(BudsOption.WIND_NOISE, buds),
                ) { model.setOption(BudsOption.WIND_NOISE, if (current(BudsOption.WIND_NOISE) == BudsOption.WIND_NOISE.onValue) 0 else 1) }
                if (shows(BudsOption.WIND_SENSITIVITY)) {
                    val value = current(BudsOption.WIND_SENSITIVITY)
                    StudioCycleOption(stringResource(R.string.panel_wind_sensitivity),
                        stringResource(when (value) { 0 -> R.string.wind_low; 1 -> R.string.wind_medium; 2 -> R.string.wind_high; else -> R.string.panel_not_reported }),
                        value != null && model.optionWritable(BudsOption.WIND_SENSITIVITY, buds), value ?: -1) {
                        if (value != null) model.setOption(BudsOption.WIND_SENSITIVITY, (value + 1) % 3)
                    }
                }
                if (shows(BudsOption.CONVERSATION_AWARENESS)) StudioToggleOption(
                    stringResource(R.string.panel_exp_conversation), current(BudsOption.CONVERSATION_AWARENESS)?.let { it == BudsOption.CONVERSATION_AWARENESS.onValue },
                    current(BudsOption.CONVERSATION_AWARENESS) != null && model.optionWritable(BudsOption.CONVERSATION_AWARENESS, buds),
                ) { model.setOption(BudsOption.CONVERSATION_AWARENESS,
                    if (current(BudsOption.CONVERSATION_AWARENESS) == BudsOption.CONVERSATION_AWARENESS.onValue) 2 else 1) }
                ExtraReadingRows(model, buds, ExtraSetting.ADAPTIVE_ANC, ExtraSetting.VIVID_TRANSPARENCY)
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    val gestureOptions = remember(buds) { gestureOptionCandidates.filter(shows) }
    if (gestureOptions.isNotEmpty() || extraReadings.any { it.setting.group == ExtraSetting.Group.CONTROLS }) {
        SectionTitle(stringResource(R.string.panel_gesture_controls))
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                if (BudsOption.WEAR_DETECTION in gestureOptions) StudioToggleOption(
                    stringResource(R.string.panel_exp_in_ear), current(BudsOption.WEAR_DETECTION)?.let { it == BudsOption.WEAR_DETECTION.onValue },
                    current(BudsOption.WEAR_DETECTION) != null && model.optionWritable(BudsOption.WEAR_DETECTION, buds),
                ) { model.setOption(BudsOption.WEAR_DETECTION, if (current(BudsOption.WEAR_DETECTION) == BudsOption.WEAR_DETECTION.onValue) 0 else 1) }
                if (BudsOption.GAME_MODE in gestureOptions) StudioToggleOption(
                    stringResource(R.string.panel_game_mode), current(BudsOption.GAME_MODE)?.let { it == BudsOption.GAME_MODE.onValue },
                    current(BudsOption.GAME_MODE) != null && model.optionWritable(BudsOption.GAME_MODE, buds),
                ) { model.setOption(BudsOption.GAME_MODE, if (current(BudsOption.GAME_MODE) == BudsOption.GAME_MODE.onValue) 0 else 1) }
                for (option in pressSensitivityOptions) {
                    if (option in gestureOptions) {
                        val value = current(option)
                        StudioPercentSlider(
                            title = stringResource(if (option == BudsOption.PRESS_SENSITIVITY_LEFT)
                                R.string.panel_press_left else R.string.panel_press_right),
                            value = value, range = 1..100, resetTo = 75,
                            enabled = value != null && model.optionWritable(option, buds),
                        ) { model.setOption(option, it) }
                    }
                }
                if (BudsOption.PRESS_TIMING in gestureOptions) {
                    val value = current(BudsOption.PRESS_TIMING)
                    val writable = value != null && model.optionWritable(BudsOption.PRESS_TIMING, buds)
                    StudioSegmentedRow(stringResource(R.string.panel_press_speed),
                        listOf(stringResource(R.string.panel_speed_default), stringResource(R.string.panel_speed_slow),
                            stringResource(R.string.panel_speed_slowest)),
                        value?.let { it and 0x0f }, writable) { speed ->
                        if (value != null) model.setOption(BudsOption.PRESS_TIMING,
                            BudsOption.pressTiming(speed, value shr 4))
                    }
                    StudioSegmentedRow(stringResource(R.string.panel_press_hold),
                        listOf(stringResource(R.string.panel_hold_default), stringResource(R.string.panel_hold_shorter),
                            stringResource(R.string.panel_hold_shortest)),
                        value?.let { it shr 4 }, writable) { hold ->
                        if (value != null) model.setOption(BudsOption.PRESS_TIMING,
                            BudsOption.pressTiming(value and 0x0f, hold))
                    }
                }
                if (BudsOption.END_CALL in gestureOptions) {
                    val value = current(BudsOption.END_CALL)
                    StudioCycleOption(stringResource(R.string.panel_end_call_gesture),
                        stringResource(when (value) { 0 -> R.string.end_call_once; 1 -> R.string.end_call_twice; else -> R.string.panel_not_reported }),
                        value != null && model.optionWritable(BudsOption.END_CALL, buds), value ?: -1) {
                        if (value != null) model.setOption(BudsOption.END_CALL, 1 - value)
                    }
                }
                ExtraReadingRows(model, buds, ExtraSetting.DOUBLE_TAP_LEFT, ExtraSetting.DOUBLE_TAP_RIGHT,
                    ExtraSetting.PRESS_AND_HOLD_LEFT, ExtraSetting.PRESS_AND_HOLD_RIGHT,
                    ExtraSetting.TRIPLE_TAP_LEFT, ExtraSetting.TRIPLE_TAP_RIGHT,
                    ExtraSetting.FIVE_TAPS_LEFT, ExtraSetting.FIVE_TAPS_RIGHT,
                    ExtraSetting.TOUCH_WHILE_WORN,
                    ExtraSetting.DIGITAL_CROWN, ExtraSetting.ANC_BUTTON, ExtraSetting.MAX_COLOR)
                // Head gestures: toggle + which motion accepts (site Spatial & features).
                if (extraReadings.any { it.setting == ExtraSetting.HEAD_GESTURES }) {
                    val raw = buds.settings?.value(BudsOption.HEAD_GESTURES)
                    val writable = raw != null && model.optionWritable(BudsOption.HEAD_GESTURES, buds)
                    StudioToggleOption(stringResource(R.string.panel_head_gestures),
                        raw?.let { it and 0x10 != 0 }, writable) {
                        if (raw != null) model.setOption(BudsOption.HEAD_GESTURES,
                            if (raw and 0x10 != 0) raw and 0x0f else raw or 0x10)
                    }
                    StudioSegmentedRow(stringResource(R.string.panel_answer_calls),
                        listOf(stringResource(R.string.panel_nod_accepts), stringResource(R.string.panel_shake_accepts)),
                        raw?.let { it and 0x0f }, writable && raw != null && raw and 0x10 != 0) { accept ->
                        if (raw != null) model.setOption(BudsOption.HEAD_GESTURES, (raw and 0x10) or accept)
                    }
                }
                // In-ear sensor sensitivity sliders + reset (site Call & in-ear card).
                for ((option, titleRes) in listOf(
                    BudsOption.IN_EAR_SENSITIVITY_LEFT to R.string.panel_in_ear_left,
                    BudsOption.IN_EAR_SENSITIVITY_RIGHT to R.string.panel_in_ear_right)) {
                    if (buds.settings?.value(option)?.let { it in option.values } == true) {
                        StudioPercentSlider(stringResource(titleRes), current(option), 0..100, resetTo = 40,
                            enabled = model.optionWritable(option, buds)) { model.setOption(option, it) }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    if (shows(BudsOption.HEAD_TRACKING)) {
        SectionTitle(stringResource(R.string.panel_spatial_audio))
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                val value = current(BudsOption.HEAD_TRACKING)
                Text(stringResource(R.string.panel_head_tracking), color = StudioDesign.text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 6.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(StudioDesign.glassFill.copy(alpha = .35f)).padding(4.dp)) {
                    listOf(1 to stringResource(R.string.panel_off), 3 to stringResource(R.string.panel_fixed), 2 to stringResource(R.string.panel_head_tracked)).forEach { (v, label) ->
                        val selected = value == v
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (selected) StudioDesign.glassFill.copy(alpha = .55f) else Color.Transparent)
                            .clickable(enabled = value != null && model.optionWritable(BudsOption.HEAD_TRACKING, buds), role = Role.Button, onClick = { model.setOption(BudsOption.HEAD_TRACKING, v) })
                            .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(painterResource(when (v) { 1 -> R.drawable.head_off; 3 -> R.drawable.head_fixed; else -> R.drawable.head_tracked }), label, Modifier.size(30.dp), tint = if (selected) StudioDesign.accent else StudioDesign.secondary)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    listOf(1 to stringResource(R.string.panel_off), 3 to stringResource(R.string.panel_fixed), 2 to stringResource(R.string.panel_head_tracked)).forEach { (v, label) ->
                        Text(label, Modifier.weight(1f), color = if (value == v) StudioDesign.text else StudioDesign.secondary,
                            fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center)
                    }
                }
                Text(stringResource(R.string.panel_spatial_explain), color = StudioDesign.secondary,
                    fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 9.dp))
                Text(stringResource(R.string.panel_hearing_note), color = StudioDesign.secondary,
                    fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 9.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    val featureSettings = arrayOf(ExtraSetting.HEY_SIRI, ExtraSetting.CASE_CHIME,
        ExtraSetting.MULTIPOINT, ExtraSetting.MULTIPOINT_SWITCHING, ExtraSetting.LEFT_RIGHT_ADAPT,
        ExtraSetting.CONNECTION_POPUP)
    if (extraReadings.any { it.setting in featureSettings }) {
        SectionTitle(stringResource(R.string.extra_group_features))
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                // Hey Siri (setting 2) with its localized label; on S705/S865
                // the switch warning shows under the row (Studio 2.5.2).
                buds.settings?.value(BudsOption.HEY_SIRI)?.let { v ->
                    StudioToggleOption(stringResource(R.string.extra_hey_siri), v == 1,
                        model.optionWritable(BudsOption.HEY_SIRI, buds)) {
                        model.setOption(BudsOption.HEY_SIRI, if (v == 1) 0 else 1)
                    }
                    if (FirmwareFileVerify.extractProjectCode(buds.chip?.firmware)
                            in setOf("S705", "S865")) {
                        Text(stringResource(R.string.panel_hey_siri_warning),
                            color = StudioDesign.secondary, fontSize = 12.sp,
                            lineHeight = 17.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                }
                listOf(stringResource(R.string.extra_case_chime) to BudsOption.CASE_CHIME).forEach { (label, opt) ->
                    val v = buds.settings?.value(opt)
                    StudioToggleOption(label, v?.let { it == 1 },
                        v != null && model.optionWritable(opt, buds)) {
                        model.setOption(opt, if (v == 1) 0 else 1)
                    }
                }
                // Auto switch L/R (setting 35): bit0 on/off, keep the prompt-language bit.
                buds.settings?.value(BudsOption.LEFT_RIGHT_ADAPT)?.takeIf { it in 0..3 }?.let { v ->
                    StudioToggleOption(stringResource(R.string.panel_auto_switch_lr), v and 1 == 1,
                        model.optionWritable(BudsOption.LEFT_RIGHT_ADAPT, buds)) {
                        model.setOption(BudsOption.LEFT_RIGHT_ADAPT, if (v and 1 == 1) v and 2 else v or 1)
                    }
                }
                // iOS popup (setting 3, inverted: 0 = on). Controls only, per user.
                buds.settings?.value(BudsOption.CONNECTION_POPUP)?.takeIf { it in 0..1 }?.let { v ->
                    StudioToggleOption(stringResource(R.string.panel_ios_popup), v == 0,
                        model.optionWritable(BudsOption.CONNECTION_POPUP, buds)) {
                        model.setOption(BudsOption.CONNECTION_POPUP, if (v == 0) 1 else 0)
                    }
                }
                // Multipoint (36: 1 on / 2 off) + switching mode (21: 0 Smart / 1 Normal).
                buds.settings?.value(BudsOption.MULTIPOINT)?.takeIf { it in 1..2 }?.let { v ->
                    StudioToggleOption(stringResource(R.string.panel_multipoint), v == 1,
                        model.optionWritable(BudsOption.MULTIPOINT, buds)) {
                        model.setOption(BudsOption.MULTIPOINT, if (v == 1) 2 else 1)
                    }
                }
                buds.settings?.value(BudsOption.MULTIPOINT_SWITCHING)?.takeIf { it in 0..1 }?.let { v ->
                    StudioSegmentedRow(stringResource(R.string.panel_switching_mode),
                        listOf(stringResource(R.string.panel_smart_emp), stringResource(R.string.panel_normal_emp)),
                        v, model.optionWritable(BudsOption.MULTIPOINT_SWITCHING, buds)) {
                        model.setOption(BudsOption.MULTIPOINT_SWITCHING, it)
                    }
                    val mp = buds.settings?.value(BudsOption.MULTIPOINT)
                    if ((mp == 2 || v != 0) && model.optionWritable(BudsOption.MULTIPOINT_SWITCHING, buds)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.panel_switching_setup), Modifier.weight(1f),
                                color = StudioDesign.secondary, fontSize = 13.sp)
                            ActionPill(stringResource(R.string.panel_set_up_switching), {
                                if (mp == 2) model.setOption(BudsOption.MULTIPOINT, 1)
                                model.setOption(BudsOption.MULTIPOINT_SWITCHING, 0)
                            }, primary = true, enabled = true)
                        }
                    }
                }
                // Chime / voice-prompt volume (NVKEY 0xE084), read on demand.
                val chime by model.chimeLevel.collectAsStateWithLifecycle()
                val chimeChecked by model.chimeChecked.collectAsStateWithLifecycle()
                LaunchedEffect(buds.isReady) { if (buds.isReady) model.loadChimeLevel(force = true) }
                val chimeConfig = chime
                if (chimeConfig != null) {
                    StudioPercentSlider(stringResource(R.string.panel_chime_volume), chimeConfig.level,
                        0..chimeConfig.maxLevel, resetTo = minOf(13, chimeConfig.maxLevel),
                        enabled = AppModel.canWrite(buds),
                        suffix = "/${chimeConfig.maxLevel}") { model.setChimeLevel(it) }
                    Text(stringResource(R.string.panel_chime_level_detail,
                        chimeConfig.percent, chimeConfig.approxCentiDb / 100.0),
                        color = StudioDesign.secondary, fontSize = 12.sp)
                } else if (chimeChecked && buds.isReady) {
                    Text(stringResource(R.string.panel_chime_volume), color = StudioDesign.text, fontSize = 14.sp)
                    Text(stringResource(R.string.panel_chime_unsupported),
                        color = StudioDesign.secondary, fontSize = 12.sp)
                }
                Text(stringResource(R.string.panel_chime_note),
                    color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    SectionTitle(stringResource(R.string.panel_dsp_title))
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
            val ancGain by model.ancGain.collectAsStateWithLifecycle()
            val latency by model.a2dpLatency.collectAsStateWithLifecycle()
            val earFit by model.earFit.collectAsStateWithLifecycle()
            val env by model.env.collectAsStateWithLifecycle()
            var fitArmed by remember { mutableStateOf(false) }
            var fitBusy by remember { mutableStateOf(false) }
            var envBusy by remember { mutableStateOf(false) }
            LaunchedEffect(buds.isReady) { if (buds.isReady) model.loadDsp(force = true) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_dsp_refresh),
                        { model.refreshDsp() }, primary = false,
                        enabled = buds.isReady && !fitBusy, compact = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.panel_dsp_gain_title), color = StudioDesign.text, fontSize = 14.sp)
            Text(stringResource(R.string.panel_dsp_gain_desc), color = StudioDesign.secondary, fontSize = 12.sp)
            run {
                // Always show sliders: a failed/slow gain read must not hide the section.
                val g = ancGain ?: io.github.ilay33.airrepsstudio.race.sound.DspControls.AncGain(0, 0)
                if (ancGain == null) Text(stringResource(R.string.panel_dsp_gain_loading),
                    color = StudioDesign.secondary, fontSize = 12.sp)
                var anc by remember(g) { mutableStateOf(g.ancCentiDb / 50) }
                var pt by remember(g) { mutableStateOf(g.passthruCentiDb / 50) }
                DspStepSlider(stringResource(R.string.panel_dsp_trans_gain), pt, -12..12,
                    AppModel.canWrite(buds)) { pt = it }
                DspStepSlider(stringResource(R.string.panel_dsp_anc_gain), anc, -12..6,
                    AppModel.canWrite(buds)) { anc = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_dsp_apply_save),
                            { model.setAncGain(anc * 50, pt * 50) }, primary = true,
                            enabled = AppModel.canWrite(buds))
                    }
                    Box(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_dsp_reset_db),
                            { model.setAncGain(0, 0) }, primary = false,
                            enabled = AppModel.canWrite(buds))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.panel_dsp_latency_title), color = StudioDesign.text, fontSize = 14.sp)
            Text(stringResource(R.string.panel_dsp_latency_desc), color = StudioDesign.secondary, fontSize = 12.sp)
            latency?.let { l ->
                var normal by remember(l) { mutableStateOf(l.normalMs) }
                var game by remember(l) { mutableStateOf(l.gameMs) }
                // Preset chips only move the sliders (site); Save/Stock below still write.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val presetLabels = listOf(R.string.panel_dsp_preset_low, R.string.panel_dsp_preset_ultra)
                    io.github.ilay33.airrepsstudio.race.sound.DspControls.LATENCY_PRESETS
                        .zip(presetLabels).forEach { (preset, label) ->
                            Box(Modifier.weight(1f)) {
                                ActionPill(stringResource(label),
                                    { normal = preset.normalMs; game = preset.gameMs },
                                    primary = normal == preset.normalMs && game == preset.gameMs,
                                    enabled = AppModel.canWrite(buds), compact = true)
                            }
                        }
                }
                DspMsSlider(stringResource(R.string.panel_dsp_normal_latency), normal, 80..200,
                    AppModel.canWrite(buds)) { normal = it }
                DspMsSlider(stringResource(R.string.panel_dsp_game_latency), game, 60..140,
                    AppModel.canWrite(buds)) { game = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_dsp_save_latency),
                            { model.setA2dpLatency(normal, game) }, primary = true,
                            enabled = AppModel.canWrite(buds), compact = true)
                    }
                    Box(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_dsp_stock_latency),
                            { model.setA2dpLatency(140, 100) }, primary = false,
                            enabled = AppModel.canWrite(buds), compact = true)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.panel_dsp_fit_title), color = StudioDesign.text, fontSize = 14.sp)
            Text(stringResource(R.string.panel_dsp_fit_desc), color = StudioDesign.secondary, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    // While running this cancels the test (site abort); otherwise it arms the warning.
                    ActionPill(if (fitBusy) stringResource(R.string.panel_dsp_cancel_fit)
                        else stringResource(R.string.panel_dsp_run_fit),
                        { if (fitBusy) model.cancelEarFit() else fitArmed = true },
                        primary = fitBusy, enabled = buds.isReady)
                }
                Box(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_dsp_read_env),
                        { envBusy = true; model.loadEnv { envBusy = false } }, primary = false,
                        enabled = buds.isReady && !envBusy)
                }
            }
            if (fitArmed && !fitBusy) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_dsp_fit_warning),
                    color = StudioDesign.secondary, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_dsp_run_anyway),
                            { fitArmed = false; fitBusy = true; model.runEarFit { fitBusy = false } },
                            primary = true, enabled = buds.isReady)
                    }
                    Box(Modifier.weight(1f)) {
                        ActionPill(stringResource(R.string.panel_dsp_cancel),
                            { fitArmed = false }, primary = false, enabled = true)
                    }
                }
            }
            earFit?.let { f ->
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_dsp_fit_result,
                    fitText(f.left), fitText(f.right)), color = StudioDesign.text, fontSize = 13.sp)
            }
            env?.let { e ->
                Spacer(Modifier.height(8.dp))
                Text(buildString {
                    append(stringResource(R.string.panel_dsp_env_level, e.level))
                    e.ffCentiDb?.let { append(" · " + stringResource(R.string.panel_dsp_ambient_db, it / 100.0)) }
                    e.windDetected?.let {
                        append(" · " + stringResource(
                            if (it) R.string.panel_dsp_wind_detected else R.string.panel_dsp_calm))
                    }
                }, color = StudioDesign.text, fontSize = 13.sp)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    SectionTitle(stringResource(R.string.panel_find_my))
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
            var findBusy by remember { mutableStateOf(false) }
            var findMsg by remember { mutableStateOf<String?>(null) }
            Text(stringResource(R.string.panel_find_my_desc), color = StudioDesign.secondary, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    ActionPill(if (findBusy) stringResource(R.string.panel_sending) else stringResource(R.string.panel_ring), {
                        findBusy = true; model.findMyBuds(true) { findMsg = it; findBusy = false }
                    }, primary = true, enabled = buds.isReady && !findBusy)
                }
                Box(Modifier.weight(1f)) {
                    ActionPill(stringResource(R.string.panel_stop), {
                        findBusy = true; model.findMyBuds(false) { findMsg = it; findBusy = false }
                    }, primary = false, enabled = buds.isReady && !findBusy)
                }
            }
            findMsg?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = StudioDesign.text, fontSize = 13.sp)
            }
        }
    }
    Spacer(Modifier.height(104.dp))
}



@Composable
private fun ModeIcon(mode: NoiseControl, tint: Color) {
    Canvas(Modifier.size(30.dp)) {
        val cx = size.width/2; val headY = size.height*0.34f; val r = size.width*0.16f
        // shoulders (filled half-ellipse)
        drawArc(tint, 180f, 180f, true, topLeft = Offset(cx-size.width*0.30f, headY+r*0.7f), size = Size(size.width*0.60f, size.height*0.55f))
        drawCircle(tint, r, Offset(cx, headY))
        when (mode) {
            NoiseControl.TRANSPARENCY -> for (i in 0..11) { val a = i*Math.PI/6; drawCircle(tint, 1.8f, Offset(cx+Math.cos(a).toFloat()*r*1.85f, headY+Math.sin(a).toFloat()*r*1.85f)) }
            NoiseControl.ADAPTIVE -> { drawCircle(tint, 2.6f, Offset(cx+r*1.7f, headY-r*1.1f)); drawCircle(tint, 1.8f, Offset(cx+r*2.3f, headY-r*0.2f)); drawCircle(tint, 1.4f, Offset(cx-r*1.9f, headY-r*0.9f)) }
            NoiseControl.ANC, NoiseControl.OFF -> drawArc(tint, 200f, 140f, false, topLeft = Offset(cx-r*1.6f, headY-r*1.6f), size = Size(r*3.2f, r*3.2f), style = Stroke(2.6f))
        }
    }
}

@Composable
private fun RowIcon(title: String) {
    // Localized titles of the rows above, so their icons survive translation;
    // the English substring checks still cover extra-setting titles.
    val ancTitle = stringResource(R.string.option_anc_filter)
    val windTitles = listOf(stringResource(R.string.option_wind_noise), stringResource(R.string.panel_wind_sensitivity))
    val conversationTitle = stringResource(R.string.panel_exp_conversation)
    val gameTitle = stringResource(R.string.panel_game_mode)
    val inEarTitle = stringResource(R.string.panel_exp_in_ear)
    val endCallTitle = stringResource(R.string.panel_end_call_gesture)
    val icon = when {
        title == ancTitle || "ANC" in title -> Icons.Rounded.NoiseAware
        title in windTitles || "Wind" in title -> Icons.Rounded.Air
        title == conversationTitle || "Conversation" in title -> Icons.Rounded.RecordVoiceOver
        title == gameTitle || "Game" in title -> Icons.Rounded.SportsEsports
        title == inEarTitle || "ear" in title.lowercase() -> Icons.Rounded.Hearing
        "tap" in title.lowercase() || "Touch" in title || "Press" in title -> Icons.Rounded.TouchApp
        "Siri" in title -> Icons.Rounded.Mic
        "Case" in title -> Icons.AutoMirrored.Rounded.VolumeUp
        "Multipoint" in title -> Icons.Rounded.Devices
        "Head" in title -> Icons.Rounded.Headphones
        "Adaptive" in title || "Vivid" in title -> Icons.Rounded.AutoAwesome
        title == endCallTitle || "End call" in title -> Icons.Rounded.CallEnd
        "sensitivity" in title.lowercase() -> Icons.Rounded.Speed
        else -> Icons.Rounded.Tune
    }
    Icon(icon, null, Modifier.size(20.dp), tint = StudioDesign.accent)
    Spacer(Modifier.width(10.dp))
}


/** Percent slider with reset, writes on release (site press/in-ear/chime sliders). */
@Composable
private fun StudioPercentSlider(title: String, value: Int?, range: IntRange, resetTo: Int,
    enabled: Boolean, suffix: String = "%", onCommit: (Int) -> Unit) {
    var local by remember(value) { mutableStateOf(value?.toFloat() ?: resetTo.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(title)
            Text(title, Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
            Text(value?.let { "${local.roundToInt()}$suffix" } ?: stringResource(R.string.panel_not_reported),
                color = StudioDesign.secondary, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.panel_reset_value, resetTo),
                Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled && value != resetTo) { onCommit(resetTo) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                color = if (enabled && value != resetTo) StudioDesign.accent else StudioDesign.secondary,
                fontSize = 12.sp)
        }
        StudioLiquidSlider(local, { local = it }, Modifier.fillMaxWidth(),
            enabled = enabled && value != null,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChangeFinished = { if (value != null && local.roundToInt() != value) onCommit(local.roundToInt()) })
    }
}


@Composable
private fun fitText(fit: io.github.ilay33.airrepsstudio.race.sound.DspControls.Fit): String =
    stringResource(when (fit) {
        io.github.ilay33.airrepsstudio.race.sound.DspControls.Fit.GOOD -> R.string.panel_dsp_good_seal
        io.github.ilay33.airrepsstudio.race.sound.DspControls.Fit.ADJUST -> R.string.panel_dsp_adjust_fit
        io.github.ilay33.airrepsstudio.race.sound.DspControls.Fit.UNKNOWN -> R.string.panel_dsp_not_detected
    })

/** Gain slider in 0.5 dB steps (value = steps). */
@Composable
private fun DspStepSlider(title: String, steps: Int, range: IntRange, enabled: Boolean,
    onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
            Text("%+.1f dB".format(steps * 0.5), color = StudioDesign.secondary, fontSize = 13.sp)
        }
        StudioLiquidSlider(steps.toFloat(), { onChange(it.roundToInt()) }, Modifier.fillMaxWidth(),
            enabled = enabled, valueRange = range.first.toFloat()..range.last.toFloat())
    }
}

/** Latency slider in 5 ms steps. */
@Composable
private fun DspMsSlider(title: String, ms: Int, range: IntRange, enabled: Boolean,
    onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
            Text("$ms ms", color = StudioDesign.secondary, fontSize = 13.sp)
        }
        StudioLiquidSlider(ms.toFloat(), { onChange((it.roundToInt() / 5) * 5) },
            Modifier.fillMaxWidth(), enabled = enabled,
            valueRange = range.first.toFloat()..range.last.toFloat())
    }
}

/** Small segmented row (site press speed/hold, switching mode, answer-calls). */
@Composable
private fun StudioSegmentedRow(title: String, labels: List<String>, selected: Int?,
    enabled: Boolean, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(title)
            Text(title, color = StudioDesign.text, fontSize = 14.sp)
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(StudioDesign.glassFill.copy(alpha = .35f)).padding(4.dp)) {
            labels.forEachIndexed { i, label ->
                Text(label, Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if (selected == i) StudioDesign.glassFill.copy(alpha = .55f) else Color.Transparent)
                    .clickable(enabled = enabled && selected != i, role = Role.Button) { onPick(i) }
                    .padding(vertical = 7.dp),
                    color = if (selected == i) StudioDesign.text else StudioDesign.secondary,
                    fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun StudioToggleOption(title: String, on: Boolean?, enabled: Boolean, onClick: () -> Unit) {
    val stateText = stringResource(when (on) { true -> R.string.panel_on; false -> R.string.panel_off; null -> R.string.panel_not_reported })
    val toggleDescription = stringResource(R.string.panel_toggle_description, title, stateText)
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(enabled = enabled, role = Role.Switch, onClick = onClick)
        .semantics(mergeDescendants = true) {
            contentDescription = toggleDescription
            stateDescription = stateText
        }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RowIcon(title)
        Text(title, Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
        Text(stateText,
            color = if (on == true) StudioDesign.good else StudioDesign.secondary, fontSize = 13.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(width = 38.dp, height = 23.dp).clip(CircleShape)
            .background(if (on == true) StudioDesign.good.copy(alpha = .72f) else Color.White.copy(alpha = .14f))
            .border(1.dp, StudioDesign.glassHighlight, CircleShape), contentAlignment = if (on == true) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.padding(3.dp).size(17.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** Tint for a Max colour value 0..9 (setting 27 final table). */
private fun maxColorTint(value: Int): Color = when (value) {
    0 -> Color(0xFF5A5A5E) // Space Gray
    1 -> Color(0xFFD8D8DC) // Silver
    2 -> Color(0xFF7A9B76) // Green
    3 -> Color(0xFF8FB8D8) // Sky Blue
    4 -> Color(0xFFE8B4B8) // Pink
    5 -> Color(0xFF2E3440) // Midnight
    6 -> Color(0xFFE8DCC8) // Starlight
    7 -> Color(0xFF3A6EA5) // Blue
    8 -> Color(0xFFE07B39) // Orange
    9 -> Color(0xFF8E7CC3) // Purple
    else -> Color(0xFF5A5A5E)
}

@Composable
private fun StudioCycleOption(
    title: String, value: String, enabled: Boolean, valueKey: Int,
    tint: Color? = null, onClick: () -> Unit,
) {
    val cycleDescription = stringResource(R.string.panel_cycle_description, title, value)
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(12.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = cycleDescription }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RowIcon(title)
        Text(title, Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
        if (tint != null) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(tint)
                .border(1.dp, StudioDesign.secondary.copy(alpha = .45f), CircleShape))
            Spacer(Modifier.width(7.dp))
        }
        Text(value, color = if (enabled) StudioDesign.accent else StudioDesign.secondary, fontSize = 13.sp)
        Spacer(Modifier.width(7.dp))
        Icon(Icons.Rounded.Tune, null, Modifier.size(17.dp), tint = StudioDesign.secondary)
    }
}

@Composable
internal fun StudioIdentityScreen(model: AppModel, connection: Connection, padding: PaddingValues,
    onAdvanced: () -> Unit) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val connectedName = when (connection) {
        is Connection.Ready -> connection.name
        is Connection.Connecting -> connection.name
        is Connection.Reconnecting -> connection.name
        else -> null
    }
    val deviceModel = model.detectedModel()?.name
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Column {
            Text(stringResource(R.string.studio_tab_device), Modifier.padding(top = 10.dp), color = StudioDesign.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.panel_device_readonly_details), color = StudioDesign.secondary, fontSize = 14.sp)
        }
        StudioIdentityPanel(stringResource(R.string.studio_tab_device)) {
            StudioIdentityValue(stringResource(R.string.panel_connection), stringResource(if (buds.isReady) R.string.panel_connected else R.string.panel_not_connected))
            StudioIdentityValue(stringResource(R.string.panel_device_name), connectedName ?: stringResource(R.string.panel_unavailable))
            StudioIdentityValue(stringResource(R.string.panel_model), deviceModel ?: stringResource(R.string.panel_not_identified))
            StudioIdentityValue(stringResource(R.string.panel_chipset), buds.chip?.name ?: stringResource(R.string.panel_not_read))
            StudioIdentityValue(stringResource(R.string.panel_firmware), buds.chip?.firmware ?: stringResource(R.string.panel_not_reported), singleLine = true)
            buds.buildInfo?.summary?.let { if (it.isNotBlank()) StudioIdentityValue(stringResource(R.string.panel_firmware_date), it) }
            StudioIdentityValue(stringResource(R.string.panel_serial_number), stringResource(R.string.panel_serial_unavailable))
        }
        SetupGuidePanel(model, connection)
        StudioIdentityPanel(stringResource(R.string.panel_bt_name)) {
            var newName by remember(connectedName) { mutableStateOf(connectedName ?: "") }
            var renameBusy by remember { mutableStateOf(false) }
            var renameMsg by remember { mutableStateOf<String?>(null) }
            val renamedText = stringResource(R.string.panel_renamed)
            val renameFailedText = stringResource(R.string.panel_rename_failed)
            Text(stringResource(R.string.panel_bt_name_desc), color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(newName, { newName = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.panel_bt_name)) })
            Spacer(Modifier.height(8.dp))
            ActionPill(if (renameBusy) stringResource(R.string.panel_renaming) else stringResource(R.string.panel_rename_earbuds), {
                if (!renameBusy) { renameBusy = true; renameMsg = null
                    model.setBluetoothName(newName) { ok -> renameBusy = false
                        renameMsg = if (ok) renamedText else renameFailedText } }
            }, primary = true, enabled = buds.isReady && !renameBusy && newName.isNotBlank())
            renameMsg?.let { Spacer(Modifier.height(8.dp)); Text(it, color = StudioDesign.text, fontSize = 13.sp) }
        }
        StudioIdentityPanel(stringResource(R.string.panel_iphone_check)) {
            var identityResult by remember { mutableStateOf<io.github.ilay33.airrepsstudio.race.device.IdentityCheck.Result?>(null) }
            var identityBusy by remember { mutableStateOf(false) }
            var identityMsg by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()
            Text(stringResource(R.string.panel_iphone_check_desc),
                color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(8.dp))
            ActionPill(if (identityBusy) stringResource(R.string.panel_checking) else stringResource(R.string.panel_check_records), {
                if (!identityBusy) { identityBusy = true; scope.launch {
                    identityResult = runCatching { io.github.ilay33.airrepsstudio.race.device.IdentityCheck.run(model.session) }.getOrNull()
                    identityBusy = false } }
            }, primary = false, enabled = buds.isReady && !identityBusy)
            identityResult?.let { r ->
                Spacer(Modifier.height(8.dp))
                Text(identityVerdictText(r), color = StudioDesign.text, fontSize = 13.sp, lineHeight = 18.sp)
                r.firmware?.let { StudioIdentityValue(stringResource(R.string.panel_firmware), it, singleLine = true) }
                if (r.mode == 0 || r.partnerMode == 0)
                    Text(stringResource(R.string.panel_apple_mode_off),
                        color = Color(0xFFFFB340), fontSize = 12.sp, lineHeight = 17.sp)
                if (r.appleModeOnlyFault && !buds.borrowsVersion &&
                    io.github.ilay33.airrepsstudio.race.device.IdentityCheck.repairFirmwareOk(r.project, r.firmware)) {
                    Spacer(Modifier.height(8.dp))
                    ActionPill(if (identityBusy) stringResource(R.string.panel_enabling) else stringResource(R.string.panel_enable_apple), {
                        if (!identityBusy) { identityBusy = true; identityMsg = null; scope.launch {
                            runCatching { model.session.enableAppleMode() }
                                .onSuccess { identityResult = it }
                                .onFailure { identityMsg = it.message }
                            identityBusy = false } }
                    }, primary = true, enabled = buds.isReady && !identityBusy)
                }
                r.model?.let { StudioIdentityValue(stringResource(R.string.panel_model_number), it) }
                r.records.forEach { rec ->
                    StudioIdentityValue(
                        if (rec.key == 0xFB19) stringResource(R.string.panel_firmware_date)
                        else identityRecordLabel(rec.key, rec.label),
                        when (rec.present) {
                        true -> stringResource(R.string.panel_present_bytes, rec.length ?: 0); false -> stringResource(R.string.panel_missing); null -> stringResource(R.string.panel_unreadable) })
                }
                identityMsg?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Color(0xFFFFB340), fontSize = 12.sp, lineHeight = 17.sp)
                }
                if (r.mode == 1 && r.partnerMode == 1 && r.project == "S505") {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.panel_apple_done_s505),
                        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                } else if (r.records.all { it.present == true && !it.tooLong && !it.tooShort } &&
                    r.mode != 0 && r.partnerMode != 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.panel_iphone_next),
                        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
        StudioIdentityPanel(stringResource(R.string.info_access)) {
            val access = stringResource(when {
                !buds.isReady -> R.string.panel_readonly_until_connected
                buds.writeAccess.name == "VERIFIED" -> R.string.panel_verified_driver
                buds.writeAccess.name == "EXPERIMENTAL" -> R.string.panel_experimental_writes_restricted
                else -> R.string.panel_read_only
            })
            StudioIdentityValue(stringResource(R.string.panel_command_access), access)
            Text(stringResource(R.string.panel_identity_changes_unavailable), color = StudioDesign.secondary,
                fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 7.dp))
        }
        QcCard(model, buds, connectedName)
        // Advanced opens its own page from Device, like the site's More > Advanced Lab:
        // Diagnostics/Lab/Report/App settings live there, not inline below.
        StudioIdentityPanel(stringResource(R.string.studio_tab_advanced)) {
            Text(stringResource(R.string.panel_advanced_desc), color = StudioDesign.secondary,
                fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(8.dp))
            ActionPill(stringResource(R.string.studio_tab_advanced), onAdvanced, primary = false, enabled = true)
        }
        Spacer(Modifier.height(8.dp + padding.calculateBottomPadding()))
    }
}

/** Firmware tab. The iOS Popup toggle lives in Controls Features only. */
@Composable
internal fun StudioFirmwareScreen(model: AppModel, connection: Connection, padding: PaddingValues,
    onOpenLab: () -> Unit = {}) {
    val buds by model.buds.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Column {
            Text(stringResource(R.string.studio_tab_firmware), Modifier.padding(top = 10.dp), color = StudioDesign.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.panel_firmware_subtitle), color = StudioDesign.secondary, fontSize = 14.sp)
        }
        PostFlashRestoreBanner(model, buds)
        StudioIdentityPanel(stringResource(R.string.panel_installed)) {
            StudioIdentityValue(stringResource(R.string.panel_connection), stringResource(if (buds.isReady) R.string.panel_connected else R.string.panel_not_connected))
            StudioIdentityValue(stringResource(R.string.panel_model), model.detectedModel()?.name ?: stringResource(R.string.panel_not_identified))
            StudioIdentityValue(stringResource(R.string.panel_chipset), buds.chip?.name ?: stringResource(R.string.panel_not_read))
            StudioIdentityValue(stringResource(R.string.panel_firmware), buds.chip?.firmware ?: stringResource(R.string.panel_not_reported), singleLine = true)
            StudioIdentityValue(stringResource(R.string.panel_project), FirmwareFileVerify.extractProjectCode(buds.chip?.firmware) ?: stringResource(R.string.panel_unknown))
            var verifyResult by remember { mutableStateOf<io.github.ilay33.airrepsstudio.race.firmware.InstalledFirmwareVerify.Result?>(null) }
            var verifyBusy by remember { mutableStateOf(false) }
            val verifyScope = rememberCoroutineScope()
            Spacer(Modifier.height(8.dp))
            ActionPill(stringResource(if (verifyBusy) R.string.panel_hashing_installed else R.string.panel_verify_installed), {
                if (!verifyBusy) { verifyBusy = true; verifyScope.launch {
                    verifyResult = runCatching { model.session.verifyInstalledFirmware() }.getOrNull()
                    verifyBusy = false } }
            }, primary = false, enabled = buds.isReady && !verifyBusy)
            verifyResult?.let { r ->
                Spacer(Modifier.height(8.dp))
                Text(r.detail, color = if (r.status == "latest") StudioDesign.good else Color.White,
                    fontSize = 13.sp, lineHeight = 18.sp)
                r.cm4Sha?.let { StudioIdentityValue("CM4 SHA-256", it.take(16) + "…") }
                r.rofsSha?.let { StudioIdentityValue("ROFS SHA-256", it.take(16) + "…") }
            }
        }
        StudioIdentityPanel(stringResource(R.string.panel_fw_step_get)) {
            FirmwareCatalogPanel(model, buds.chip?.firmware, buds.fotaCompany, onOpenLab)
        }
        // Borrowed version: no S52 offer either.
        if (!buds.borrowsVersion) S52GuidedPanel(model, buds)
        Spacer(Modifier.height(8.dp + padding.calculateBottomPadding()))
    }
}

@Composable
private fun FirmwareReportView(r: FirmwareFileVerify.Report) {
        Spacer(Modifier.height(10.dp))
        StudioIdentityValue(stringResource(R.string.share_file), r.fileName)
        StudioIdentityValue(stringResource(R.string.panel_fw_size), stringResource(R.string.panel_fw_size_value, r.sizeBytes / 1024))
        r.packageVersion?.let { StudioIdentityValue(stringResource(R.string.panel_package_version), it) }
        StudioIdentityValue(stringResource(R.string.panel_package_project), r.packageProject ?: stringResource(R.string.panel_unknown))
        StudioIdentityValue(stringResource(R.string.panel_earbuds_project), r.deviceProject ?: stringResource(R.string.panel_unknown_connect_first))
        StudioIdentityValue("SHA-256", r.sha256.take(16) + "…")
        Spacer(Modifier.height(6.dp))
        val unknownText = stringResource(R.string.unknown)
        val (text, color) = when (r.verdict) {
            FirmwareFileVerify.Verdict.MATCH ->
                stringResource(R.string.panel_project_matches) to StudioDesign.good
            FirmwareFileVerify.Verdict.MISMATCH ->
                stringResource(R.string.panel_package_mismatch_warning,
                    r.packageProject ?: unknownText, r.deviceProject ?: unknownText) to StudioDesign.danger
            FirmwareFileVerify.Verdict.UNKNOWN_DEVICE ->
                stringResource(R.string.panel_connect_to_check_package) to StudioDesign.secondary
            FirmwareFileVerify.Verdict.UNKNOWN_PACKAGE ->
                stringResource(R.string.panel_package_project_unknown) to StudioDesign.danger
            FirmwareFileVerify.Verdict.EMPTY ->
                stringResource(R.string.panel_file_empty) to StudioDesign.danger
        }
        Text(text, color = color, fontSize = 13.sp, lineHeight = 18.sp)
}

/** One ✓/✗ line in the firmware Ready to install checks. */
@Composable
private fun FirmwareReadyCheck(ok: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✓" else "✗",
            color = if (ok) StudioDesign.good else StudioDesign.danger,
            fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(label, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/** All-model package catalog; downloads on demand, caches, then verifies. */
@Composable
private fun FirmwareCatalogPanel(model: AppModel, deviceFirmware: String?, company: String?,
    onOpenLab: () -> Unit = {}) {
    val borrowed = FirmwareCatalog.borrowsVersion(company)
    val buds by model.buds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<FirmwareFileVerify.Report?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedModel by remember { mutableStateOf<String?>(null) }
    var modelsOpen by remember { mutableStateOf(false) }
    var catalogNames by remember { mutableStateOf(FirmwareCatalog.packages) }
    var catalogLive by remember { mutableStateOf(false) }
    // Always check the Studio repo for new packages; fall back to the built-in list offline.
    LaunchedEffect(Unit) {
        val live = withContext(Dispatchers.IO) {
            runCatching {
                val text = java.net.URL(
                    "https://api.github.com/repos/airpodsreplicas/airreps-studio/contents/public/firmware"
                ).openStream().bufferedReader().readText()
                catalogNameRegex.findAll(text).map { it.groupValues[1] }.toList().sorted()
            }.getOrNull()
        }
        if (!live.isNullOrEmpty()) {
            // Merge, never replace: a stale/partial live listing must not hide
            // packages this build was synced with (e.g. ULTRA v1.8.0,
            // recommended in Studio 2.2.0). Withheld/superseded filtering
            // below still hides held and withdrawn builds from both lists.
            catalogNames = (live + FirmwareCatalog.packages).distinct().sorted()
            catalogLive = true
        }
    }
    var deleted by remember { mutableStateOf(0) }
    var riskAccepted by remember { mutableStateOf(false) }
    var flashJob by remember { mutableStateOf<Job?>(null) }
    var flashStopped by remember { mutableStateOf(false) }
    var flashProgress by remember { mutableStateOf<io.github.ilay33.airrepsstudio.race.firmware.FotaProgress?>(null) }
    var flashError by remember { mutableStateOf<String?>(null) }
    var flashDone by remember { mutableStateOf(false) }
    var flashedName by remember { mutableStateOf<String?>(null) }
    // Package parsed from the picked file's own header, so held/tester/
    // guide-only gates apply by content even if an own file was renamed.
    var pickedPkg by remember { mutableStateOf<io.github.ilay33.airrepsstudio.race.firmware.FotaPackageInfo?>(null) }
    var ownBytes by remember { mutableStateOf<ByteArray?>(null) }
    var ownName by remember { mutableStateOf<String?>(null) }
    var ownBusy by remember { mutableStateOf(false) }
    LaunchedEffect(deviceFirmware, selectedModel) { report = null; pickedPkg = null; ownBytes = null; ownName = null; riskAccepted = false; flashDone = false; flashStopped = false }
    val deviceProject = FirmwareFileVerify.extractProjectCode(deviceFirmware)
    // Model groups like the Studio site's model picker, mapped to package projects.
    // Newest models first, like the Studio site's model list.
    val models = remember(deviceProject) { listOf(
        "My earbuds" to setOfNotNull(deviceProject),
        "Pro 3 V7 TB" to setOf("S865"),
        "Pro 2 V5.3 TB" to setOf("S705"),
        "Pro 2 V5.2 TB" to setOf("S505"),
        "AirPods 4 V3 TB" to setOf("S605"),
        "AirPods 4 V2 TB" to setOf("S62", "S65"),
        "AirPods 3 V1E TB" to setOf("S45"),
        "AirPods 2 V3E TB" to setOf("S235"),
        "Max V3 / V2 TB" to setOf("H20", "H230", "H23", "H25"),
        "Pro 2 HR" to setOf("HR"),
        "Huilian" to setOf("HUILIAN"),
        "All" to emptySet(),
    ) }
    val activeModel = selectedModel ?: if (deviceProject != null) "My earbuds" else "All"
    val activeProjects = models.firstOrNull { it.first == activeModel }?.second.orEmpty()
    val names = remember(catalogNames, activeModel, activeProjects, borrowed) {
        catalogNames.filter { !FirmwareCatalog.isWithheld(it) && !FirmwareCatalog.isSuperseded(it) }.filter { name ->
            when {
                // Borrowed version: no catalog package fits these earbuds.
                borrowed && activeModel == "My earbuds" -> false
                activeModel == "All" -> true
                activeModel == "Pro 2 HR" -> name.startsWith("HR")
                activeModel == "Huilian" -> name.startsWith("huilian")
                else -> FirmwareFileVerify.extractProjectCode(name) in activeProjects
            }
        }
    }
    // Grouped like the site versions list: Recommended first, then
    // other community versions, experimental tester builds last.
    // Headings only - no Recommended badge on the rows themselves.
    val groupedNames = listOf(
        R.string.panel_recommended_heading to
            names.filter { FirmwareCatalog.isRecommended(it) },
        R.string.panel_other_community_versions to
            names.filter { !FirmwareCatalog.isRecommended(it) && !FirmwareCatalog.isTester(it) },
        R.string.panel_experimental_testers_wanted to
            names.filter { !FirmwareCatalog.isRecommended(it) && FirmwareCatalog.isTester(it) },
    )
    // One download/verify path for catalog rows and for the status
    // card Get button (both files of a dual L/R recommended pack).
    fun downloadPackages(toGet: List<String>) {
        if (busy != null || toGet.isEmpty()) return
        error = null
        scope.launch {
            for (name in toGet) {
                busy = name
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = java.io.File(context.filesDir, "firmware").apply { mkdirs() }
                        require('/' !in name && '\\' !in name && ".." !in name) { context.getString(R.string.panel_bad_package_name) }
                        val file = java.io.File(dir, name)
                        if (file.exists() && runCatching { io.github.ilay33.airrepsstudio.race.firmware.FotaPackage.parse(file.readBytes()) }.isFailure) file.delete()
                        if (!file.exists()) {
                            val tmp = java.io.File(dir, "$name.tmp")
                            try {
                                val conn = java.net.URL(FirmwareCatalog.urlFor(name)).openConnection() as java.net.HttpURLConnection
                                conn.connectTimeout = 15000; conn.readTimeout = 30000
                                val bytes = conn.inputStream.use { it.readNBytes(16 * 1024 * 1024) }
                                require(bytes.isNotEmpty()) { context.getString(R.string.panel_download_empty) }
                                io.github.ilay33.airrepsstudio.race.firmware.FotaPackage.parse(bytes)
                                tmp.writeBytes(bytes); tmp.renameTo(file)
                            } finally { tmp.delete() }
                        }
                        file.readBytes().let { b -> FirmwareFileVerify.inspect(name, b, deviceFirmware) to runCatching { io.github.ilay33.airrepsstudio.race.firmware.FotaPackage.parse(b) }.getOrNull() }
                    }
                }
                report = result.getOrNull()?.first
                pickedPkg = result.getOrNull()?.second
                ownBytes = null; ownName = null
                riskAccepted = false; flashDone = false; flashStopped = false; flashError = null
                error = result.exceptionOrNull()?.message
                if (error != null) break
            }
            busy = null
        }
    }
    // Firmware status like the site: now on your earbuds, then the
    // recommended pick for this project. An unread model recommends
    // nothing, so no card until the project is known. Borrowed-version
    // earbuds always get the explanation card instead of an offer.
    if (deviceProject != null || borrowed) {
        val pickFiles = FirmwareCatalog.recommendedForProject(deviceProject, company)
        val pickVersion = FirmwareCatalog.recommendedVersionForProject(deviceProject, company)
        Text(stringResource(R.string.panel_now_on_earbuds),
            color = StudioDesign.secondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(deviceFirmware ?: stringResource(R.string.panel_unknown),
            color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        if (borrowed) {
            // No update offer, no recommended pick, no Get button.
            Text(stringResource(R.string.panel_borrowed_version, company.orEmpty()),
                color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
        } else if (pickVersion == null || pickFiles.isEmpty()) {
            Text(stringResource(R.string.panel_no_recommended),
                color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
        } else {
            val installedPick = FirmwareCatalog.isRecommendedInstalled(deviceProject, deviceFirmware, company)
            Text(stringResource(R.string.panel_recommended_for_earbuds),
                color = StudioDesign.secondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(pickVersion,
                style = androidx.compose.ui.text.TextStyle(
                    brush = Brush.linearGradient(listOf(Color(0xFF8FD0E1), Color(0xFFF59A94)))),
                fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.panel_community_version),
                color = StudioDesign.secondary, fontSize = 12.sp)
            io.github.ilay33.airrepsstudio.race.firmware.FirmwareNotes.note(pickFiles.first())?.let {
                Text(it, color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
            val chosen = FirmwareCatalog.chosenOverRecommended(
                deviceProject, deviceFirmware, company)
            if (installedPick) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("\u2713", color = StudioDesign.good,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(7.dp))
                    Text(stringResource(R.string.panel_have_recommended),
                        color = StudioDesign.good, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold)
                }
            } else if (chosen) {
                // Studio 2.6.0: iCloud Connect on the earbuds, none in
                // the pick - no update is suggested, going back stays.
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.panel_chosen_title,
                    deviceFirmware ?: stringResource(R.string.panel_unknown)),
                    color = StudioDesign.good, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.panel_chosen_body, pickVersion),
                    color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
            } else if (FirmwareCatalog.isTesterFirmware(deviceFirmware)) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.panel_tester_go_back),
                    color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(8.dp))
            ActionPill(stringResource(
                when {
                    installedPick -> R.string.panel_install_it_again
                    FirmwareCatalog.chosenOverRecommended(deviceProject, deviceFirmware, company) ->
                        R.string.panel_chosen_go_back
                    else -> R.string.panel_get_this_update
                }),
                { downloadPackages(pickFiles) }, primary = true, enabled = busy == null)
            // Studio 2.7.0: test versions that start switched off lead
            // to their settings (Lab in Advanced).
            if (TestBuilds.isNodFirmware(deviceFirmware) ||
                TestBuilds.isTwoDevicesFirmware(deviceFirmware)) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_test_starts_off),
                    color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(6.dp))
                ActionPill(stringResource(R.string.panel_test_set_up), onOpenLab,
                    primary = false, enabled = true, compact = true)
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.panel_models),
            Modifier.clip(CircleShape).background(StudioDesign.accent.copy(alpha = .22f))
                .border(1.dp, StudioDesign.accent.copy(alpha = .4f), CircleShape)
                .clickable(role = Role.Button) { modelsOpen = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.panel_all_models), color = StudioDesign.secondary, fontSize = 12.sp)
    }
    if (modelsOpen) {
        ModelsDrawer(
            catalogNames = catalogNames,
            activeGroup = activeModel,
            currentModelId = model.detectedModel()?.id,
            onSelectGroup = { selectedModel = it; modelsOpen = false },
            onDismiss = { modelsOpen = false },
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        models.forEach { (label, _) ->
            val selected = label == activeModel
            Text(
                when (label) {
                    "My earbuds" -> stringResource(R.string.gallery_my_earbuds)
                    "All" -> stringResource(R.string.panel_all)
                    else -> label
                },
                Modifier.clip(CircleShape)
                    .background(if (selected) StudioDesign.accent else Color.White.copy(alpha = .10f))
                    .clickable(role = Role.Button) { selectedModel = label }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = if (selected) Color.Black else Color.White,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(
        when (activeModel) {
            "My earbuds" -> stringResource(R.string.panel_packages_my_earbuds,
                deviceProject ?: stringResource(R.string.unknown))
            "All" -> stringResource(
                if (catalogLive) R.string.panel_packages_all_live else R.string.panel_packages_all,
                catalogNames.size)
            else -> stringResource(R.string.panel_packages_model, activeModel)
        },
        color = StudioDesign.secondary, fontSize = 12.sp,
    )
    if (deviceProject != null && activeModel != "My earbuds" && deviceProject !in activeProjects) {
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.panel_model_mismatch_warning, activeModel, deviceProject),
            color = StudioDesign.danger, fontSize = 12.sp, lineHeight = 17.sp)
    }
    Spacer(Modifier.height(6.dp))
    groupedNames.forEach { (heading, group) ->
        if (group.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(heading), color = StudioDesign.secondary,
                fontSize = 14.sp, fontWeight = FontWeight.Medium)
            group.forEach { name ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                .clickable(enabled = busy == null, role = Role.Button) {
                    downloadPackages(listOf(name))
                }.padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name.removeSuffix("_fota.bin").removeSuffix(".up"), color = StudioDesign.text, fontSize = 13.sp)
                Text((FirmwareFileVerify.extractProjectCode(name) ?: stringResource(R.string.panel_other_model)) +
                    if (FirmwareCatalog.isTester(name)) stringResource(R.string.panel_tester_row) else "",
                    color = if (FirmwareCatalog.isTester(name)) StudioDesign.warning else StudioDesign.secondary, fontSize = 11.sp)
                io.github.ilay33.airrepsstudio.race.firmware.FirmwareNotes.note(name)?.let {
                    Text(it, color = StudioDesign.secondary, fontSize = 11.sp, lineHeight = 15.sp)
                }
                if (FirmwareCatalog.isMaxPackage(name)) {
                    Text(stringResource(R.string.panel_max_unrecoverable), color = StudioDesign.danger,
                        fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                if (name in FirmwareCatalog.maxUnrecoverableFiles) {
                    Text(stringResource(R.string.panel_max_warning), color = StudioDesign.danger, fontSize = 11.sp, lineHeight = 15.sp)
                }
                if (FirmwareCatalog.isGuideOnlyPackage(name)) {
                    Text(stringResource(R.string.panel_guide_only), color = StudioDesign.warning,
                        fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            val downloaded = remember(name, busy, deleted) {
                java.io.File(context.filesDir, "firmware/$name").exists()
            }
            Text(
                stringResource(when {
                    busy == name -> R.string.panel_downloading
                    downloaded -> R.string.panel_verify
                    else -> R.string.update_download
                }),
                color = StudioDesign.accent, fontSize = 13.sp,
            )
            if (downloaded) {
                IconButton(onClick = {
                    java.io.File(context.filesDir, "firmware/$name").delete()
                    if (report?.fileName == name) report = null
                    deleted++
                }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.panel_delete_download), tint = StudioDesign.danger, modifier = Modifier.size(19.dp))
                }
            }
        }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(stringResource(R.string.panel_own_file_desc),
        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
    Spacer(Modifier.height(8.dp))
    val ownPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        ownBusy = true; error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "firmware.bin"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error(context.getString(R.string.panel_could_not_read_file))
                    require(bytes.isNotEmpty()) { context.getString(R.string.panel_file_empty) }
                    require(bytes.size <= 16 * 1024 * 1024) { context.getString(R.string.panel_file_too_large) }
                    // Parse refuses withdrawn builds; header/project/chip
                    // come from the file itself, not its name.
                    val pkg = io.github.ilay33.airrepsstudio.race.firmware.FotaPackage.parse(bytes)
                    require(pkg.sha256Valid) {
                        context.getString(R.string.panel_package_sha_failed)
                    }
                    val base = FirmwareFileVerify.inspect(name, bytes, deviceFirmware)
                    val project = pkg.targetProject ?: base.packageProject
                    val devProject = base.deviceProject
                    val checked = base.copy(
                        packageVersion = pkg.version ?: base.packageVersion,
                        packageProject = project,
                        verdict = when {
                            project == null -> FirmwareFileVerify.Verdict.UNKNOWN_PACKAGE
                            devProject == null -> FirmwareFileVerify.Verdict.UNKNOWN_DEVICE
                            project == devProject -> FirmwareFileVerify.Verdict.MATCH
                            else -> FirmwareFileVerify.Verdict.MISMATCH
                        },
                    )
                    Triple(checked, pkg, bytes)
                }
            }
            ownBusy = false
            report = result.getOrNull()?.first
            pickedPkg = result.getOrNull()?.second
            ownBytes = result.getOrNull()?.third
            ownName = result.getOrNull()?.first?.fileName
            riskAccepted = false; flashDone = false; flashStopped = false; flashError = null
            error = result.exceptionOrNull()?.message
        }
    }
    ActionPill(stringResource(if (ownBusy) R.string.panel_checking_file else R.string.panel_use_own_file),
        { ownPicker.launch(arrayOf("*/*")) }, primary = false, enabled = !ownBusy && busy == null)
    error?.let { Text(it, color = StudioDesign.danger, fontSize = 13.sp) }
    report?.let { FirmwareReportView(it) }
    val testerHeaderFrom = pickedPkg?.let {
        FirmwareCatalog.limitedHeaderShas[it.headerSha256.lowercase()]
    }
    val testerBlocked = report?.takeIf {
        ((FirmwareCatalog.isTester(it.fileName) || FirmwareCatalog.isLimited(it.fileName)) &&
            !FirmwareCatalog.limitedAllowed(it.fileName, deviceFirmware, company)) ||
            (testerHeaderFrom != null && !FirmwareCatalog.testerBaseMatches(testerHeaderFrom, deviceFirmware))
    }
    val withheldBlocked = report?.takeIf {
        FirmwareCatalog.isWithheld(it.fileName) ||
            FirmwareCatalog.isWithheldHeaderSha(pickedPkg?.headerSha256)
    }
    if (withheldBlocked != null) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.panel_held_build_blocked),
            color = StudioDesign.danger, fontSize = 13.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold)
    }
    if (testerBlocked != null) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(
            if (FirmwareCatalog.isTester(testerBlocked.fileName))
                R.string.panel_tester_blocked else R.string.panel_limited_blocked,
            (FirmwareCatalog.limitedFromVersions[testerBlocked.fileName] ?: testerHeaderFrom)?.joinToString(" / ") ?: stringResource(R.string.panel_tester_base),
            deviceFirmware ?: stringResource(R.string.panel_unknown)),
            color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
    }
    if (report?.packageProject == MaxPreflight.DUAL_CUP_PROJECT ||
        report?.deviceProject == MaxPreflight.DUAL_CUP_PROJECT) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.panel_max_dual_cup), color = StudioDesign.danger,
            fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    }
    val soundWiping = report?.takeIf {
        FirmwareCatalog.updateWipesSounds(it.packageProject) ||
            FirmwareCatalog.updateWipesSounds(it.deviceProject)
    }
    if (soundWiping != null) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.panel_sound_wiping_blocked,
            soundWiping.packageProject ?: soundWiping.deviceProject ?: ""),
            color = StudioDesign.danger, fontSize = 13.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold)
    }
    val isMaxByContent = pickedPkg?.targetProject in setOf("H20", "H23", "H230", "H25")
    if (borrowed && report != null) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.panel_borrowed_version_blocked, company.orEmpty()),
            color = StudioDesign.danger, fontSize = 13.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold)
    }
    val installable = report?.takeIf {
        !borrowed &&
        withheldBlocked == null &&
        (pickedPkg == null || pickedPkg!!.sha256Valid) &&
        (pickedPkg == null || isMaxByContent || FirmwareCatalog.isMaxPackage(it.fileName) ||
            pickedPkg!!.isAB1571Compatible) &&
        (testerHeaderFrom == null ||
            FirmwareCatalog.testerBaseMatches(testerHeaderFrom, deviceFirmware)) &&
        !FirmwareCatalog.isGuideOnlyPackage(it.fileName) &&
            !FirmwareCatalog.updateWipesSounds(it.packageProject) &&
            !FirmwareCatalog.updateWipesSounds(it.deviceProject) &&
            it.verdict == FirmwareFileVerify.Verdict.MATCH &&
            it.packageProject != MaxPreflight.DUAL_CUP_PROJECT &&
            it.deviceProject != MaxPreflight.DUAL_CUP_PROJECT &&
            ((!FirmwareCatalog.isTester(it.fileName) && !FirmwareCatalog.isLimited(it.fileName)) ||
                FirmwareCatalog.limitedAllowed(it.fileName, deviceFirmware, company))
    }
    // Step 2, like the site: after downloading, a separate Ready to install
    // section with checks and a risk checkbox gates Install now.
    val battery = BatteryIndicators.from(buds.battery)
    val leftPct = battery.left.percent?.takeIf { it in 1..100 }
    val rightPct = battery.right.percent?.takeIf { it in 1..100 }
    val isMaxPackage = report?.let { FirmwareCatalog.isMaxPackage(it.fileName) } == true || isMaxByContent
    val batteryOk = if (isMaxPackage) {
        listOfNotNull(leftPct, rightPct).any { it > 20 }
    } else {
        leftPct != null && rightPct != null && leftPct > 20 && rightPct > 20
    }
    fun startInstall(name: String) {
        flashError = null; flashDone = false; flashStopped = false
        flashProgress = io.github.ilay33.airrepsstudio.race.firmware.FotaProgress(0, context.getString(R.string.panel_fw_starting))
        flashJob = scope.launch {
            try {
                val bytes = if (ownBytes != null && ownName == name) ownBytes!!
                else withContext(Dispatchers.IO) {
                    java.io.File(context.filesDir, "firmware/$name").readBytes()
                }
                if (isMaxPackage) {
                    model.session.flashMaxFirmware(bytes, name,
                        ExperimentalConfirmation(ExperimentalFamily.MAX, deviceProject ?: "")) {
                        flashProgress = it
                    }
                } else {
                    model.session.flashFirmware(bytes, name) { flashProgress = it }
                }
                flashedName = name
                flashDone = true
                model.noteFlashSucceeded()
                // Ask how the tester build went for the next 14 days (site parity).
                if (!model.isDemo && FirmwareCatalog.isTester(name)) {
                    StudioParityPrefs.rememberTesterInstall(context, name)
                }
            } catch (e: CancellationException) {
                flashStopped = true
            } catch (e: Exception) {
                flashError = e.message ?: context.getString(R.string.panel_flash_failed)
            } finally {
                flashProgress = null
                flashJob = null
            }
        }
    }
    if (report != null && flashProgress == null && !flashDone) {
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.panel_fw_step_ready), color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        FirmwareReadyCheck(true, stringResource(
            if (ownBytes != null && ownName == report!!.fileName) R.string.panel_own_file_verified
            else R.string.panel_package_verified, report!!.sha256.take(16)))
        FirmwareReadyCheck(report!!.verdict == FirmwareFileVerify.Verdict.MATCH,
            stringResource(R.string.panel_matches_project, report!!.deviceProject ?: stringResource(R.string.unknown)))
        FirmwareReadyCheck(buds.isReady, stringResource(R.string.panel_earbuds_connected))
        FirmwareReadyCheck(batteryOk,
            if (isMaxPackage) stringResource(R.string.panel_battery_above,
                listOfNotNull(leftPct, rightPct).maxOrNull()?.let { "$it%" } ?: stringResource(R.string.panel_not_read))
            else stringResource(R.string.panel_both_buds_above,
                leftPct?.let { "$it%" } ?: "–", rightPct?.let { "$it%" } ?: "–"))
        if (installable == null) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.panel_install_blocked),
                color = StudioDesign.danger, fontSize = 13.sp, lineHeight = 18.sp)
        } else {
            val name = installable.fileName
            if (FirmwareCatalog.isTester(name)) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_install_tester_q), color = StudioDesign.warning,
                    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            // Advisory counts for this build; the rough-start one is a
            // finished build since Studio 2.6.0, so no tester ack.
            when (FirmwareCatalog.testerAdvisory(name, pickedPkg?.headerSha256)) {
                FirmwareCatalog.TesterAdvisory.ROUGH_START -> {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.panel_advisory_rough),
                        color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
                }
                FirmwareCatalog.TesterAdvisory.ONE_OWNER -> {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.panel_tester_advisory_one),
                        color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
                    Text(stringResource(R.string.panel_tester_ack_one),
                        color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                }
                null -> Unit
            }
            if (isMaxPackage) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_max_unrecoverable), color = StudioDesign.danger,
                    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.panel_exp_max_body, name, deviceProject ?: "unknown"),
                    color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
            if (name in FirmwareCatalog.maxUnrecoverableFiles) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.panel_max_warning), color = StudioDesign.danger,
                    fontSize = 13.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Checkbox) { riskAccepted = !riskAccepted }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = riskAccepted, onCheckedChange = { riskAccepted = it })
                Text(stringResource(R.string.panel_flash_understand),
                    color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.height(8.dp))
            ActionPill(stringResource(R.string.panel_install_now),
                { startInstall(name) }, primary = true,
                enabled = buds.isReady && batteryOk && riskAccepted)
        }
    }
    flashProgress?.let { p ->
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.panel_fw_step_installing), color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text("${p.percent}%", color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = .12f))) {
            Box(Modifier.fillMaxWidth(p.percent / 100f).height(6.dp).clip(CircleShape).background(StudioDesign.accent))
        }
        Spacer(Modifier.height(6.dp))
        Text(p.message, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
        Text(stringResource(R.string.panel_keep_buds_out),
            color = StudioDesign.secondary, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        ActionPill(stringResource(R.string.panel_stop), { flashJob?.cancel() }, primary = false, enabled = flashJob != null)
    }
    if (flashStopped) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.panel_flash_stopped),
            color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
    }
    if (flashDone) {
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.panel_fw_done_check), color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.panel_fw_installed_done), color = StudioDesign.good, fontSize = 13.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(10.dp))
        PostFlashChecklist(
            headset = FirmwareFileVerify.extractProjectCode(flashedName) in
                setOf("H20", "H23", "H230", "H25"),
            chimePackOnly = flashedName?.contains("_chimes_fs") == true,
        )
        if (TestBuilds.isNodFirmware(flashedName) ||
            TestBuilds.isTwoDevicesFirmware(flashedName)) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.panel_test_starts_off),
                color = StudioDesign.warning, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(6.dp))
            ActionPill(stringResource(R.string.panel_test_set_up), onOpenLab,
                primary = false, enabled = true, compact = true)
        }
    }
    flashError?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = StudioDesign.danger, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
@Composable
private fun StudioIdentityPanel(title: String, content: @Composable () -> Unit) {
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (title == "Read-only diagnostics") Icons.Rounded.BugReport else Icons.Rounded.Badge,
                    null, tint = StudioDesign.accent, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(9.dp))
                Text(title, color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(9.dp))
            content()
        }
    }
}

@Composable
private fun StudioIdentityValue(label: String, value: String, singleLine: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        // Single-line values (firmware) get all width left after the label,
        // so a long version string stays on one line instead of wrapping.
        Text(label, if (singleLine) Modifier else Modifier.weight(1f),
            color = StudioDesign.secondary, fontSize = 13.sp, maxLines = 1)
        if (singleLine) Spacer(Modifier.width(12.dp))
        Text(value, Modifier.weight(if (singleLine) 1f else 1.15f), color = StudioDesign.text, fontSize = 13.sp,
            textAlign = TextAlign.End, maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            softWrap = !singleLine)
    }
}

@Composable
private fun InfoChip(label: String) {
    Text(label, Modifier.clip(CircleShape).background(StudioDesign.capsule).padding(horizontal = 9.dp, vertical = 6.dp),
        color = StudioDesign.secondary, fontSize = 10.sp, maxLines = 1)
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, Modifier.padding(start = 2.dp, bottom = 9.dp), color = StudioDesign.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

/** Exact Pro-style source artwork and relative positions used by iOS BatteryOverview. */
private enum class HomeItemStatus { OPEN, CONNECTED, CHARGING, UPDATING, UNKNOWN }

private fun homeItemStatus(indicator: BatteryIndicators.Indicator, isCase: Boolean): HomeItemStatus = when {
    indicator.percent == null -> HomeItemStatus.UNKNOWN
    indicator.charging -> HomeItemStatus.CHARGING
    // A case that reports its battery is awake with the lid open; a bud
    // that reports is connected. No updating state reaches Home (flashing
    // state lives in the Firmware tab), so UPDATING is never derived here.
    isCase -> HomeItemStatus.OPEN
    else -> HomeItemStatus.CONNECTED
}

@Composable
private fun homeStatusColor(status: HomeItemStatus): Color = when (status) {
    HomeItemStatus.OPEN -> StudioDesign.statusOpen
    HomeItemStatus.CONNECTED -> StudioDesign.statusConnected
    HomeItemStatus.CHARGING -> StudioDesign.statusCharging
    HomeItemStatus.UPDATING -> StudioDesign.statusUpdating
    HomeItemStatus.UNKNOWN -> StudioDesign.statusUnknown
}

@Composable
private fun homeStatusLabel(status: HomeItemStatus): String = stringResource(
    when (status) {
        HomeItemStatus.OPEN -> R.string.panel_home_status_open
        HomeItemStatus.CONNECTED -> R.string.panel_home_connected
        HomeItemStatus.CHARGING -> R.string.panel_home_charging
        HomeItemStatus.UPDATING -> R.string.panel_home_status_updating
        HomeItemStatus.UNKNOWN -> R.string.panel_home_status_not_reported
    },
)

/**
 * Home buds/case artwork with battery rings (Home only; Controls keeps the
 * plain battery card). Placing and sizing are the pre-2.4.0 layout (70dp
 * items, percent under the ring, L / R / Case under that); only the ring
 * and bolt colours follow the site status colours. Tapping an item opens
 * its details below, including the Bluetooth name and address when known.
 */
@Composable
internal fun BatteryOverview(
    buds: BudsState,
    bluetoothName: String? = null,
    bluetoothAddress: String? = null,
    headphones: Boolean = false,
) {
    val battery = BatteryIndicators.from(buds.battery)
    var selected by remember { mutableStateOf<String?>(null) }
    // 3D by default (Appearance can bring the PNG artwork back at
    // once); a GL failure falls back to the PNG for this visit.
    val use3D by Appearance.use3D.collectAsStateWithLifecycle()
    var glFailed by remember { mutableStateOf(false) }
    val maxColor = buds.settings?.value(BudsOption.MAX_COLOR)
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(252.dp).padding(top = 12.dp)) {
            // Centres give equal outer margins to the visible artwork
            // (alpha half-widths: buds 58.44dp at 124.8dp wide, case
            // 80.1dp), keeping the previous centre distance. The old
            // .25/.70 centres left the buds side ~11dp wider than the
            // case side at phone width, so the row looked off-balance.
            val budsCenter = maxWidth * .275f - 18.83.dp
            val caseCenter = maxWidth * .725f - 2.83.dp
            if (use3D && !glFailed) {
                Buds3DView(
                    headphones = headphones,
                    color = if (headphones && maxColor != null) maxColorTint(maxColor) else Color(0xFFF2F2F4),
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(140.dp),
                    onFailure = { glFailed = true },
                    // Ring centres below: L budsCenter -31.74dp,
                    // R budsCenter +31.47dp, Case caseCenter.
                    centers = Triple(budsCenter - 31.74.dp, budsCenter + 31.47.dp, caseCenter),
                )
            } else {
            Image(
                painterResource(R.drawable.airpro_buds),
                contentDescription = stringResource(R.string.panel_artwork_earbuds_desc),
                contentScale = ContentScale.Fit,
                // Buds float above the case baseline at y 21.5dp, as
                // before; the float was confirmed ok. Artwork is
                // 20% bigger than the old 104x82dp (124.8x98.4dp, same
                // aspect); its bottom at 119.9dp still clears the rings.
                modifier = Modifier.offset(x = budsCenter - 62.4.dp, y = 21.5.dp).size(width = 124.8.dp, height = 98.4.dp),
            )
            Image(
                painterResource(R.drawable.airpro_case),
                contentDescription = stringResource(R.string.panel_artwork_case_desc),
                contentScale = ContentScale.Fit,
                modifier = Modifier.offset(x = caseCenter - 90.35.dp, y = 0.dp).size(width = 180.7.dp, height = 125.dp),
            )
            }
            // Each ring sits directly under its artwork: left bud, right
            // bud, case. Bud centres inside airpro_buds.png are at
            // 226/920 and 692/920 of the 124.8dp width (same points the
            // widget uses), i.e. budsCenter -31.74dp and +31.47dp; the
            // 70dp item offsets below put each ring centre exactly
            // there. Case alpha centre is the image
            // centre, so its -35dp offset was already exact. Offsets
            // mirror with layout direction, so RTL keeps L under the
            // right-hand bud like the widget.
            BatteryUnit(
                "L", R.string.panel_home_item_left, battery.left, isCase = false,
                selected = selected == "left",
                onTap = { selected = if (selected == "left") null else "left" },
                modifier = Modifier.align(Alignment.BottomStart).offset(x = budsCenter - 66.74.dp).width(70.dp),
            )
            BatteryUnit(
                "R", R.string.panel_home_item_right, battery.right, isCase = false,
                selected = selected == "right",
                onTap = { selected = if (selected == "right") null else "right" },
                modifier = Modifier.align(Alignment.BottomStart).offset(x = budsCenter - 3.53.dp).width(70.dp),
            )
            BatteryUnit(
                stringResource(R.string.panel_home_item_case), R.string.panel_home_item_case, battery.case, isCase = true,
                selected = selected == "case",
                onTap = { selected = if (selected == "case") null else "case" },
                modifier = Modifier.align(Alignment.BottomStart).offset(x = caseCenter - 35.dp).width(70.dp),
            )
        }
        val detail = when (selected) {
            "left" -> Triple(R.string.panel_home_item_left, battery.left, false)
            "right" -> Triple(R.string.panel_home_item_right, battery.right, false)
            "case" -> Triple(R.string.panel_home_item_case, battery.case, true)
            else -> null
        }
        if (detail != null) {
            val (nameRes, indicator, isCase) = detail
            val status = homeItemStatus(indicator, isCase)
            Spacer(Modifier.height(8.dp))
            StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(9.dp).clip(CircleShape)
                                .background(homeStatusColor(status)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(nameRes), color = StudioDesign.text,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    StudioIdentityValue(
                        stringResource(R.string.panel_home_detail_status),
                        homeStatusLabel(status),
                    )
                    StudioIdentityValue(
                        stringResource(R.string.panel_home_detail_battery),
                        indicator.percent?.let { "$it%" }
                            ?: stringResource(R.string.panel_home_detail_unknown),
                    )
                    StudioIdentityValue(
                        stringResource(R.string.panel_home_detail_bluetooth_name),
                        bluetoothName?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.panel_home_detail_unknown),
                    )
                    StudioIdentityValue(
                        stringResource(R.string.panel_home_detail_bluetooth_address),
                        bluetoothAddress?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.panel_home_detail_unknown),
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryUnit(
    label: String,
    nameRes: Int,
    indicator: BatteryIndicators.Indicator,
    isCase: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val percent = indicator.percent
    val alpha = if (percent == null) .46f else 1f
    val status = homeItemStatus(indicator, isCase)
    val statusColor = homeStatusColor(status)
    val name = stringResource(nameRes)
    val statusLabel = homeStatusLabel(status)
    val batteryDescription = if (percent != null)
        stringResource(R.string.panel_battery_description, name, statusLabel, percent)
    else stringResource(R.string.panel_battery_description_unknown, name, statusLabel)
    Column(
        modifier.height(104.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) StudioDesign.capsule else Color.Transparent)
            .clickable(role = Role.Button, onClick = onTap)
            .semantics {
                contentDescription = batteryDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                // Inset by half the stroke: a full-size circle centres the
                // stroke on the canvas edge and clips its outer half flat.
                val stroke = 3.dp.toPx()
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(
                    StudioDesign.ringTrack.copy(alpha = alpha), radius, center,
                    style = Stroke(width = stroke),
                )
                if (percent != null) drawArc(
                    statusColor, -90f, 360f * percent.coerceIn(0, 100) / 100f, false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            if (indicator.charging && percent != null) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(20.dp), tint = statusColor)
            }
        }
        Spacer(Modifier.height(4.dp))
        // Pre-2.4.0 layout: percent under the ring, label under that.
        // Unknown shows a dash, never a fake 0%.
        Text(
            percent?.let { "$it%" } ?: "–",
            color = StudioDesign.ringText, fontSize = 16.sp, maxLines = 1,
        )
        // Same label font as the battery widget: 12sp medium
        // (sans-serif-medium). Colour stays theme secondary so light
        // mode and the unknown-battery dimming still work.
        Text(
            label, color = StudioDesign.secondary.copy(alpha = alpha),
            fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1,
        )
    }
}
