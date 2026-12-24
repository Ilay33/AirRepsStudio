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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.Waves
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.Connection
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.BudsState
import io.github.ilay33.airrepsstudio.race.BatteryIndicators
import io.github.ilay33.airrepsstudio.race.EQPreset
import io.github.ilay33.airrepsstudio.race.NoiseControl
import io.github.ilay33.airrepsstudio.race.BudsOption
import io.github.ilay33.airrepsstudio.race.ANCFilter
import io.github.ilay33.airrepsstudio.race.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.FirmwareFileVerify
import io.github.ilay33.airrepsstudio.race.ExtraSetting
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF211615), Color(0xFF53302B), Color(0xFF263438), Color(0xFF12363B)))
        )
    ) {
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
            }
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 25.dp).padding(top = 44.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(36.dp))
            Image(
                painterResource(R.drawable.studio_icon), null,
                Modifier.size(96.dp).clip(RoundedCornerShape(27.dp)),
            )
            Spacer(Modifier.height(22.dp))
            Text("AirReps Studio", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text(
                stringResource(R.string.studio_tagline),
                color = Color.White.copy(alpha = .72f), fontSize = 15.sp, lineHeight = 21.sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp),
            )
            Spacer(Modifier.height(32.dp))
            if (searching) {
                Text(stringResource(R.string.studio_searching), color = Color.White, fontSize = 14.sp)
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
            Spacer(Modifier.height(56.dp))
            SafetyNote(Icons.Rounded.Lock, stringResource(R.string.studio_safety_read_only))
            Spacer(Modifier.height(13.dp))
            SafetyNote(Icons.Rounded.WifiTethering, stringResource(R.string.studio_safety_audio))
            Spacer(Modifier.height(28.dp))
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
internal fun ActionPill(text: String, onClick: () -> Unit, primary: Boolean, enabled: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape)
            .background(if (primary) StudioDesign.accent else StudioDesign.accent.copy(alpha = .22f))
            .border(1.dp, Color.White.copy(alpha = if (primary) .12f else .14f), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = (if (primary) Color.White else StudioDesign.accent).copy(alpha = if (enabled) 1f else .55f), fontSize = 17.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium)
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
        ?: profileName ?: "Earbuds"
    val chip = buds.chip?.shortName ?: "Chipset pending"
    val deviceModel = model.detectedModel()?.name ?: "Model not identified"
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Controls", color = StudioDesign.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Box {
                StudioGlassSurface(Modifier.size(40.dp), CircleShape) {
                    androidx.compose.material3.IconButton(onClick = onSettings, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Settings, "App settings", Modifier.size(22.dp), tint = StudioDesign.accent)
                    }
                }
                Box(Modifier.size(9.dp).align(Alignment.TopEnd).clip(CircleShape).background(StudioDesign.good))
            }
        }
        Text(profile, color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(9.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            InfoChip(chip)
            InfoChip(deviceModel)
            buds.chip?.firmware?.takeIf { it.isNotBlank() }?.let { InfoChip("FW $it") }
        }
        val newEarbuds by model.newEarbuds.collectAsStateWithLifecycle()
        newEarbuds?.let { new ->
            Spacer(Modifier.height(14.dp))
            StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("New earbuds", color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Add ${new.bluetoothName} to enable controls. Until then the app is read-only.",
                        color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    ActionPill("Add earbuds", { model.addNewEarbuds(model.suggestedName(new)) }, primary = true, enabled = true)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        BatteryOverview(buds)
        SectionTitle("Listening Mode")
        val supportedModes = model.noiseModes()
        val modes = listOf(NoiseControl.OFF, NoiseControl.TRANSPARENCY, NoiseControl.ADAPTIVE, NoiseControl.ANC)
            .filter { it in supportedModes }
        if (modes.isEmpty()) {
            Text("Listening modes are not reported by this device.", color = StudioDesign.secondary, fontSize = 13.sp,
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
                        .background(Brush.linearGradient(StudioDesign.rainbow))
                        .border(1.dp, StudioDesign.glassHighlight, RoundedCornerShape(17.dp))
                )
                Row(Modifier.fillMaxSize()) {
                    modes.forEach { mode ->
                        val selected = buds.noiseControl == mode
                        val label = when (mode) {
                            NoiseControl.OFF -> "Off"
                            NoiseControl.TRANSPARENCY -> "Transparency"
                            NoiseControl.ADAPTIVE -> "Adaptive"
                            NoiseControl.ANC -> "Noise\nCancellation"
                        }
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
                Text(when (mode) { NoiseControl.OFF -> "Off"; NoiseControl.TRANSPARENCY -> "Transparency"; NoiseControl.ADAPTIVE -> "Adaptive"; NoiseControl.ANC -> "Noise Cancellation" },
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
    val readings = buds.extraReadings().filter { it.setting in settings }
    for (r in readings) {
        val opt = BudsOption.entries.firstOrNull { it.raw == r.setting.index }
        val v = opt?.let { buds.settings?.value(it) }
        if (opt != null && v != null && v in opt.values) {
            StudioCycleOption(extraTitle(r.setting), extraValue(r.value),
                model.optionWritable(opt, buds), v) {
                val choices = opt.values
                model.setOption(opt, choices[(choices.indexOf(v) + 1) % choices.size])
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
    val shows = model::optionShown
    fun current(option: BudsOption) = settings?.value(option)?.takeIf(option::supportsReportedValue)

    if (shows(BudsOption.ANC_FILTER) || shows(BudsOption.WIND_NOISE) || shows(BudsOption.WIND_SENSITIVITY) ||
        shows(BudsOption.CONVERSATION_AWARENESS)) {
        SectionTitle("Noise & environment")
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                if (shows(BudsOption.ANC_FILTER)) {
                    val value = current(BudsOption.ANC_FILTER)
                    StudioCycleOption("ANC filter", value?.let { when (ANCFilter.of(it)) {
                        ANCFilter.TRAFFIC -> "Traffic"; ANCFilter.INDOOR -> "Original"; ANCFilter.MEDITATION -> "Meditation"; null -> "Not reported"
                    } } ?: "Not reported",
                        value != null && model.optionWritable(BudsOption.ANC_FILTER, buds),
                        value?.let { current -> ANCFilter.entries.indexOfFirst { it.raw == current } } ?: -1) {
                        val choices = ANCFilter.entries.map { it.raw }
                        val index = choices.indexOf(value)
                        if (index >= 0) model.setOption(BudsOption.ANC_FILTER, choices[(index + 1) % choices.size])
                    }
                }
                if (shows(BudsOption.WIND_NOISE)) StudioToggleOption(
                    "Wind noise reduction", current(BudsOption.WIND_NOISE)?.let { it == BudsOption.WIND_NOISE.onValue },
                    current(BudsOption.WIND_NOISE) != null && model.optionWritable(BudsOption.WIND_NOISE, buds),
                ) { model.setOption(BudsOption.WIND_NOISE, if (current(BudsOption.WIND_NOISE) == BudsOption.WIND_NOISE.onValue) 0 else 1) }
                if (shows(BudsOption.WIND_SENSITIVITY)) {
                    val value = current(BudsOption.WIND_SENSITIVITY)
                    StudioCycleOption("Wind sensitivity", value?.let { listOf("Low", "Medium", "High").getOrNull(it) } ?: "Not reported",
                        value != null && model.optionWritable(BudsOption.WIND_SENSITIVITY, buds), value ?: -1) {
                        if (value != null) model.setOption(BudsOption.WIND_SENSITIVITY, (value + 1) % 3)
                    }
                }
                if (shows(BudsOption.CONVERSATION_AWARENESS)) StudioToggleOption(
                    "Conversation awareness", current(BudsOption.CONVERSATION_AWARENESS)?.let { it == BudsOption.CONVERSATION_AWARENESS.onValue },
                    current(BudsOption.CONVERSATION_AWARENESS) != null && model.optionWritable(BudsOption.CONVERSATION_AWARENESS, buds),
                ) { model.setOption(BudsOption.CONVERSATION_AWARENESS,
                    if (current(BudsOption.CONVERSATION_AWARENESS) == BudsOption.CONVERSATION_AWARENESS.onValue) 2 else 1) }
                ExtraReadingRows(model, buds, ExtraSetting.ADAPTIVE_ANC, ExtraSetting.VIVID_TRANSPARENCY)
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    val gestureOptions = listOf(BudsOption.WEAR_DETECTION, BudsOption.GAME_MODE, BudsOption.PRESS_SENSITIVITY_LEFT,
        BudsOption.PRESS_SENSITIVITY_RIGHT, BudsOption.PRESS_TIMING, BudsOption.END_CALL)
        .filter(shows)
    if (gestureOptions.isNotEmpty() || buds.extraReadings().any { it.setting.group == ExtraSetting.Group.CONTROLS }) {
        SectionTitle("Gesture controls")
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                if (BudsOption.WEAR_DETECTION in gestureOptions) StudioToggleOption(
                    "In-ear detection", current(BudsOption.WEAR_DETECTION)?.let { it == BudsOption.WEAR_DETECTION.onValue },
                    current(BudsOption.WEAR_DETECTION) != null && model.optionWritable(BudsOption.WEAR_DETECTION, buds),
                ) { model.setOption(BudsOption.WEAR_DETECTION, if (current(BudsOption.WEAR_DETECTION) == BudsOption.WEAR_DETECTION.onValue) 0 else 1) }
                if (BudsOption.GAME_MODE in gestureOptions) StudioToggleOption(
                    "Game mode", current(BudsOption.GAME_MODE)?.let { it == BudsOption.GAME_MODE.onValue },
                    current(BudsOption.GAME_MODE) != null && model.optionWritable(BudsOption.GAME_MODE, buds),
                ) { model.setOption(BudsOption.GAME_MODE, if (current(BudsOption.GAME_MODE) == BudsOption.GAME_MODE.onValue) 0 else 1) }
                for (option in listOf(BudsOption.PRESS_SENSITIVITY_LEFT, BudsOption.PRESS_SENSITIVITY_RIGHT)) {
                    if (option in gestureOptions) {
                        val value = current(option)
                        StudioCycleOption(option.logName, value?.let { "$it%" } ?: "Not reported",
                            value != null && model.optionWritable(option, buds), value ?: -1) {
                            if (value != null) model.setOption(option, if (value >= 100) 50 else value + 5)
                        }
                    }
                }
                if (BudsOption.PRESS_TIMING in gestureOptions) {
                    val value = current(BudsOption.PRESS_TIMING)
                    StudioCycleOption("Press timing", value?.let { "Speed ${(it and 0x0f) + 1} · Hold ${(it shr 4) + 1}" } ?: "Not reported",
                        value != null && model.optionWritable(BudsOption.PRESS_TIMING, buds), value ?: -1) {
                        if (value != null) {
                            val choices = BudsOption.PRESS_TIMING.values
                            val index = choices.indexOf(value)
                            if (index >= 0) model.setOption(BudsOption.PRESS_TIMING, choices[(index + 1) % choices.size])
                        }
                    }
                }
                if (BudsOption.END_CALL in gestureOptions) {
                    val value = current(BudsOption.END_CALL)
                    StudioCycleOption("End call gesture", when (value) { 0 -> "Press once"; 1 -> "Press twice"; else -> "Not reported" },
                        value != null && model.optionWritable(BudsOption.END_CALL, buds), value ?: -1) {
                        if (value != null) model.setOption(BudsOption.END_CALL, 1 - value)
                    }
                }
                ExtraReadingRows(model, buds, ExtraSetting.DOUBLE_TAP_LEFT, ExtraSetting.DOUBLE_TAP_RIGHT,
                    ExtraSetting.PRESS_AND_HOLD_LEFT, ExtraSetting.PRESS_AND_HOLD_RIGHT,
                    ExtraSetting.TRIPLE_TAP_LEFT, ExtraSetting.TRIPLE_TAP_RIGHT,
                    ExtraSetting.FIVE_TAPS_LEFT, ExtraSetting.FIVE_TAPS_RIGHT,
                    ExtraSetting.TOUCH_WHILE_WORN, ExtraSetting.IN_EAR_SENSITIVITY_LEFT,
                    ExtraSetting.IN_EAR_SENSITIVITY_RIGHT, ExtraSetting.HEAD_GESTURES,
                    ExtraSetting.DIGITAL_CROWN, ExtraSetting.ANC_BUTTON)
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    if (shows(BudsOption.HEAD_TRACKING)) {
        SectionTitle("Spatial audio")
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                val value = current(BudsOption.HEAD_TRACKING)
                Text("Head tracking", color = StudioDesign.text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 6.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(StudioDesign.glassFill.copy(alpha = .35f)).padding(4.dp)) {
                    listOf(1 to "Off", 3 to "Fixed", 2 to "Head Tracked").forEach { (v, label) ->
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
                    listOf(1 to "Off", 3 to "Fixed", 2 to "Head Tracked").forEach { (v, label) ->
                        Text(label, Modifier.weight(1f), color = if (value == v) StudioDesign.text else StudioDesign.secondary,
                            fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center)
                    }
                }
                Text("Hearing assistance uses the Personal Tuning EQ in Sound.", color = StudioDesign.secondary,
                    fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 9.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
    }

    val featureSettings = arrayOf(ExtraSetting.HEY_SIRI, ExtraSetting.CASE_CHIME,
        ExtraSetting.MULTIPOINT, ExtraSetting.MULTIPOINT_SWITCHING)
    if (buds.extraReadings().any { it.setting in featureSettings }) {
        SectionTitle("Features")
        StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(horizontal = 15.dp, vertical = 8.dp)) {
                listOf("Hey Siri" to BudsOption.HEY_SIRI, "Case sound" to BudsOption.CASE_CHIME).forEach { (label, opt) ->
                    val v = buds.settings?.value(opt)
                    StudioToggleOption(label, v?.let { it == 1 },
                        v != null && model.optionWritable(opt, buds)) {
                        model.setOption(opt, if (v == 1) 0 else 1)
                    }
                }
                ExtraReadingRows(model, buds, ExtraSetting.MULTIPOINT, ExtraSetting.MULTIPOINT_SWITCHING)
            }
        }
    }
    SectionTitle("Find My Buds")
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
            var findBusy by remember { mutableStateOf(false) }
            var findMsg by remember { mutableStateOf<String?>(null) }
            Text("Ring both earbuds and blink their lights.", color = StudioDesign.secondary, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    ActionPill(if (findBusy) "Sending…" else "Ring", {
                        findBusy = true; model.findMyBuds(true) { findMsg = it; findBusy = false }
                    }, primary = true, enabled = buds.isReady && !findBusy)
                }
                Box(Modifier.weight(1f)) {
                    ActionPill("Stop", {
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
    val icon = when {
        "ANC" in title -> Icons.Rounded.NoiseAware
        "Wind" in title -> Icons.Rounded.Air
        "Conversation" in title -> Icons.Rounded.RecordVoiceOver
        "Game" in title -> Icons.Rounded.SportsEsports
        "ear" in title.lowercase() -> Icons.Rounded.Hearing
        "tap" in title.lowercase() || "Touch" in title || "Press" in title -> Icons.Rounded.TouchApp
        "Siri" in title -> Icons.Rounded.Mic
        "Case" in title -> Icons.Rounded.VolumeUp
        "Multipoint" in title -> Icons.Rounded.Devices
        "Head" in title -> Icons.Rounded.Headphones
        "Adaptive" in title || "Vivid" in title -> Icons.Rounded.AutoAwesome
        "End call" in title -> Icons.Rounded.CallEnd
        "sensitivity" in title.lowercase() -> Icons.Rounded.Speed
        else -> Icons.Rounded.Tune
    }
    Icon(icon, null, Modifier.size(20.dp), tint = StudioDesign.accent)
    Spacer(Modifier.width(10.dp))
}

@Composable
private fun StudioToggleOption(title: String, on: Boolean?, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(enabled = enabled, role = Role.Switch, onClick = onClick)
        .semantics(mergeDescendants = true) {
            contentDescription = "$title, ${when (on) { true -> "on"; false -> "off"; null -> "not reported" }}"
            stateDescription = when (on) { true -> "On"; false -> "Off"; null -> "Not reported" }
        }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RowIcon(title)
        Text(title, Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
        Text(when (on) { true -> "On"; false -> "Off"; null -> "Not reported" },
            color = if (on == true) StudioDesign.good else StudioDesign.secondary, fontSize = 13.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(width = 38.dp, height = 23.dp).clip(CircleShape)
            .background(if (on == true) StudioDesign.good.copy(alpha = .72f) else Color.White.copy(alpha = .14f))
            .border(1.dp, StudioDesign.glassHighlight, CircleShape), contentAlignment = if (on == true) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.padding(3.dp).size(17.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun StudioCycleOption(title: String, value: String, enabled: Boolean, valueKey: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(12.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = "$title: $value" }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RowIcon(title)
        Text(title, Modifier.weight(1f), color = StudioDesign.text, fontSize = 14.sp)
        Text(value, color = if (enabled) StudioDesign.accent else StudioDesign.secondary, fontSize = 13.sp)
        Spacer(Modifier.width(7.dp))
        Icon(Icons.Rounded.Tune, null, Modifier.size(17.dp), tint = StudioDesign.secondary)
    }
}

@Composable
internal fun StudioIdentityScreen(model: AppModel, connection: Connection, padding: PaddingValues, onShowLog: () -> Unit) {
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
            Text("Identity", Modifier.padding(top = 10.dp), color = StudioDesign.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Read-only details reported by this device.", color = StudioDesign.secondary, fontSize = 14.sp)
        }
        StudioIdentityPanel("Device") {
            StudioIdentityValue("Connection", if (buds.isReady) "Connected" else "Not connected")
            StudioIdentityValue("Device name", connectedName ?: "Unavailable")
            StudioIdentityValue("Model", deviceModel ?: "Not identified")
            StudioIdentityValue("Chipset", buds.chip?.name ?: "Not read")
            StudioIdentityValue("Firmware", buds.chip?.firmware ?: "Not reported")
            buds.buildInfo?.summary?.let { if (it.isNotBlank()) StudioIdentityValue("Build", it) }
            StudioIdentityValue("Serial number", "Unavailable from verified Android driver")
        }
        StudioIdentityPanel("Bluetooth name") {
            var newName by remember(connectedName) { mutableStateOf(connectedName ?: "") }
            var renameBusy by remember { mutableStateOf(false) }
            var renameMsg by remember { mutableStateOf<String?>(null) }
            Text("Writes the name to both earbuds and verifies on read-back. Reconnect after renaming.", color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(newName, { newName = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Bluetooth name") })
            Spacer(Modifier.height(8.dp))
            ActionPill(if (renameBusy) "Renaming…" else "Rename earbuds", {
                if (!renameBusy) { renameBusy = true; renameMsg = null
                    model.setBluetoothName(newName) { ok -> renameBusy = false
                        renameMsg = if (ok) "Renamed — disconnect and reconnect to see the new name." else "Rename failed — see error." } }
            }, primary = true, enabled = buds.isReady && !renameBusy && newName.isNotBlank())
            renameMsg?.let { Spacer(Modifier.height(8.dp)); Text(it, color = StudioDesign.text, fontSize = 13.sp) }
        }
        StudioIdentityPanel("iPhone identity check") {
            var identityResult by remember { mutableStateOf<io.github.ilay33.airrepsstudio.race.IdentityCheck.Result?>(null) }
            var identityBusy by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            Text("Checks the eight identity records iOS needs (Pro 3 V7 TB and Pro 2 V5.3 TB). Serial values are never shown.",
                color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(8.dp))
            ActionPill(if (identityBusy) "Checking…" else "Check identity records", {
                if (!identityBusy) { identityBusy = true; scope.launch {
                    identityResult = runCatching { io.github.ilay33.airrepsstudio.race.IdentityCheck.run(model.session) }.getOrNull()
                    identityBusy = false } }
            }, primary = false, enabled = buds.isReady && !identityBusy)
            identityResult?.let { r ->
                Spacer(Modifier.height(8.dp))
                Text(r.verdict, color = StudioDesign.text, fontSize = 13.sp, lineHeight = 18.sp)
                r.firmware?.let { StudioIdentityValue("Firmware", it) }
                if (r.mode == 0 || r.partnerMode == 0)
                    Text("Apple mode is off. On ULTRA firmware it can be switched on here; on stock firmware it cannot.",
                        color = Color(0xFFFFB340), fontSize = 12.sp, lineHeight = 17.sp)
                if (r.appleModeOnlyFault &&
                    io.github.ilay33.airrepsstudio.race.IdentityCheck.repairFirmwareOk(r.project, r.firmware)) {
                    Spacer(Modifier.height(8.dp))
                    ActionPill(if (identityBusy) "Enabling…" else "Enable Apple mode", {
                        if (!identityBusy) { identityBusy = true; scope.launch {
                            identityResult = runCatching { model.session.enableAppleMode() }
                                .getOrElse { identityResult }
                            identityBusy = false } }
                    }, primary = true, enabled = buds.isReady && !identityBusy)
                }
                r.model?.let { StudioIdentityValue("Model number", it) }
                r.records.forEach { rec ->
                    StudioIdentityValue(rec.label, when (rec.present) {
                        true -> "Present (${rec.length} bytes)"; false -> "Missing"; null -> "Unreadable" })
                }
            }
        }
        StudioIdentityPanel("Access") {
            val access = when {
                !buds.isReady -> "Read-only until connected"
                buds.writeAccess.name == "VERIFIED" -> "Verified driver"
                buds.writeAccess.name == "EXPERIMENTAL" -> "Experimental; writes restricted"
                else -> "Read-only"
            }
            StudioIdentityValue("Command access", access)
            Text("Identity changes and serial writes are not available here.", color = StudioDesign.secondary,
                fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 7.dp))
        }
        QcCard(model, buds, connectedName)
        Spacer(Modifier.height(8.dp + padding.calculateBottomPadding()))
    }
}

/** Firmware tab, like the site's Firmware & iOS Popup section. Verify-only for now. */
@Composable
internal fun StudioFirmwareScreen(model: AppModel, connection: Connection, padding: PaddingValues) {
    val buds by model.buds.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Column {
            Text("Firmware", Modifier.padding(top = 10.dp), color = StudioDesign.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Firmware & iOS Popup", color = StudioDesign.secondary, fontSize = 14.sp)
        }
        StudioIdentityPanel("Installed") {
            StudioIdentityValue("Connection", if (buds.isReady) "Connected" else "Not connected")
            StudioIdentityValue("Model", model.detectedModel()?.name ?: "Not identified")
            StudioIdentityValue("Chipset", buds.chip?.name ?: "Not read")
            StudioIdentityValue("Firmware", buds.chip?.firmware ?: "Not reported")
            StudioIdentityValue("Project", FirmwareFileVerify.extractProjectCode(buds.chip?.firmware) ?: "Unknown")
            var verifyResult by remember { mutableStateOf<io.github.ilay33.airrepsstudio.race.InstalledFirmwareVerify.Result?>(null) }
            var verifyBusy by remember { mutableStateOf(false) }
            val verifyScope = rememberCoroutineScope()
            Spacer(Modifier.height(8.dp))
            ActionPill(if (verifyBusy) "Hashing installed firmware…" else "Verify installed firmware", {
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
        StudioIdentityPanel("Packages") {
            FirmwareCatalogPanel(model, buds.chip?.firmware)
        }
        StudioIdentityPanel("Verify a package") {
            FirmwareVerifyPanel(buds.chip?.firmware)
        }
        if (buds.extraReadings().any { it.setting == ExtraSetting.CONNECTION_POPUP }) {
            StudioIdentityPanel("iOS Popup") {
                val v = buds.settings?.value(BudsOption.CONNECTION_POPUP)
                StudioToggleOption("Connection popup", v?.let { it == 0 },
                    v != null && model.optionWritable(BudsOption.CONNECTION_POPUP, buds)) {
                    model.setOption(BudsOption.CONNECTION_POPUP, if (v == 0) 1 else 0)
                }
            }
        }
        StudioIdentityPanel("Flashing") {
            Text("Install a verified package from the list above. Flashing checks the package " +
                "SHA-256, target chip and project, both batteries, and reads back both buds before committing. " +
                "iOS popup restore is not enabled yet.",
                color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.height(8.dp + padding.calculateBottomPadding()))
    }
}

/** Verify-only firmware package check: hashes a local file, sends nothing. */
@Composable
private fun FirmwareVerifyPanel(deviceFirmware: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<FirmwareFileVerify.Report?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "firmware.bin"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Could not read file")
                    require(bytes.size <= 16 * 1024 * 1024) { "File is too large for a firmware package" }
                    FirmwareFileVerify.inspect(name, bytes, deviceFirmware)
                }
            }
            busy = false
            report = result.getOrNull()
            error = result.exceptionOrNull()?.message
        }
    }
    Text("Check a firmware package against these earbuds. Verify-only: nothing is sent or flashed.",
        color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
    Spacer(Modifier.height(10.dp))
    ActionPill(if (busy) "Checking…" else "Choose firmware file", { picker.launch(arrayOf("*/*")) },
        primary = true, enabled = !busy)
    error?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = Color(0xFFF2555A), fontSize = 13.sp)
    }
    report?.let { r -> FirmwareReportView(r) }
}

@Composable
private fun FirmwareReportView(r: FirmwareFileVerify.Report) {
        Spacer(Modifier.height(10.dp))
        StudioIdentityValue("File", r.fileName)
        StudioIdentityValue("Size", "${r.sizeBytes / 1024} KB")
        r.packageVersion?.let { StudioIdentityValue("Package version", it) }
        StudioIdentityValue("Package project", r.packageProject ?: "Unknown")
        StudioIdentityValue("Earbuds project", r.deviceProject ?: "Unknown — connect first")
        StudioIdentityValue("SHA-256", r.sha256.take(16) + "…")
        Spacer(Modifier.height(6.dp))
        val (text, color) = when (r.verdict) {
            FirmwareFileVerify.Verdict.MATCH ->
                "Project matches these earbuds." to StudioDesign.good
            FirmwareFileVerify.Verdict.MISMATCH ->
                "⚠ WARNING: This package is for a different model (${r.packageProject ?: "unknown"}) than your earbuds (${r.deviceProject ?: "unknown"}). Flashing it can brick them — Install is blocked." to Color(0xFFF2555A)
            FirmwareFileVerify.Verdict.UNKNOWN_DEVICE ->
                "Connect the earbuds so the package can be checked against them." to StudioDesign.secondary
            FirmwareFileVerify.Verdict.UNKNOWN_PACKAGE ->
                "Could not identify this package's project from its name." to Color(0xFFF2555A)
            FirmwareFileVerify.Verdict.EMPTY ->
                "File is empty." to Color(0xFFF2555A)
        }
        Text(text, color = color, fontSize = 13.sp, lineHeight = 18.sp)
}

/** All-model package catalog; downloads on demand, caches, then verifies. */
@Composable
private fun FirmwareCatalogPanel(model: AppModel, deviceFirmware: String?) {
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
                Regex("\"name\"\\s*:\\s*\"([^\"]+\\.(?:bin|up))\"")
                    .findAll(text).map { it.groupValues[1] }.toList().sorted()
            }.getOrNull()
        }
        if (!live.isNullOrEmpty()) {
            catalogNames = live
            catalogLive = true
        }
    }
    var deleted by remember { mutableStateOf(0) }
    var confirmInstall by remember { mutableStateOf<String?>(null) }
    var flashProgress by remember { mutableStateOf<io.github.ilay33.airrepsstudio.race.FotaProgress?>(null) }
    var flashError by remember { mutableStateOf<String?>(null) }
    var flashDone by remember { mutableStateOf(false) }
    LaunchedEffect(deviceFirmware, selectedModel) { report = null; confirmInstall = null; flashDone = false }
    val deviceProject = FirmwareFileVerify.extractProjectCode(deviceFirmware)
    // Model groups like the Studio site's model picker, mapped to package projects.
    // Newest models first, like the Studio site's model list.
    val models = listOf(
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
    )
    val activeModel = selectedModel ?: if (deviceProject != null) "My earbuds" else "All"
    val activeProjects = models.firstOrNull { it.first == activeModel }?.second.orEmpty()
    val names = catalogNames.filter { !FirmwareCatalog.isWithheld(it) }.filter { name ->
        when {
            activeModel == "All" -> true
            activeModel == "Pro 2 HR" -> name.startsWith("HR")
            activeModel == "Huilian" -> name.startsWith("huilian")
            else -> FirmwareFileVerify.extractProjectCode(name) in activeProjects
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Models",
            Modifier.clip(CircleShape).background(StudioDesign.accent.copy(alpha = .22f))
                .border(1.dp, StudioDesign.accent.copy(alpha = .4f), CircleShape)
                .clickable(role = Role.Button) { modelsOpen = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(10.dp))
        Text("All supported models, by chipset", color = StudioDesign.secondary, fontSize = 12.sp)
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
                label,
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
            "My earbuds" -> "Packages for your earbuds (${deviceProject ?: "unknown"}). Tap to download and verify."
            "All" -> "All ${catalogNames.size} packages${if (catalogLive) " (live from Studio)" else ""}. Tap to download and verify."
            else -> "$activeModel packages. Tap to download and verify."
        },
        color = StudioDesign.secondary, fontSize = 12.sp,
    )
    if (deviceProject != null && activeModel != "My earbuds" && deviceProject !in activeProjects) {
        Spacer(Modifier.height(6.dp))
        Text("⚠ WARNING: $activeModel is not your earbuds' model ($deviceProject). " +
            "Flashing a package for another model can brick your earbuds — Install stays blocked for mismatches.",
            color = Color(0xFFF2555A), fontSize = 12.sp, lineHeight = 17.sp)
    }
    Spacer(Modifier.height(6.dp))
    names.forEach { name ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                .clickable(enabled = busy == null, role = Role.Button) {
                    busy = name; error = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val dir = java.io.File(context.filesDir, "firmware").apply { mkdirs() }
                                require('/' !in name && '\\' !in name && ".." !in name) { "Bad package name" }
                                val file = java.io.File(dir, name)
                                if (file.exists() && runCatching { io.github.ilay33.airrepsstudio.race.FotaPackage.parse(file.readBytes()) }.isFailure) file.delete()
                                if (!file.exists()) {
                                    val tmp = java.io.File(dir, "$name.tmp")
                                    try {
                                        val conn = java.net.URL(FirmwareCatalog.urlFor(name)).openConnection() as java.net.HttpURLConnection
                                        conn.connectTimeout = 15000; conn.readTimeout = 30000
                                        val bytes = conn.inputStream.use { it.readNBytes(16 * 1024 * 1024) }
                                        require(bytes.isNotEmpty()) { "Download was empty" }
                                        io.github.ilay33.airrepsstudio.race.FotaPackage.parse(bytes)
                                        tmp.writeBytes(bytes); tmp.renameTo(file)
                                    } finally { tmp.delete() }
                                }
                                FirmwareFileVerify.inspect(name, file.readBytes(), deviceFirmware)
                            }
                        }
                        report = result.getOrNull()
                        error = result.exceptionOrNull()?.message
                        busy = null
                    }
                }.padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name.removeSuffix("_fota.bin").removeSuffix(".up"), color = StudioDesign.text, fontSize = 13.sp)
                Text((FirmwareFileVerify.extractProjectCode(name) ?: "Other model") +
                    if (FirmwareCatalog.isTester(name)) " · TESTER — not confirmed on hardware" else "",
                    color = if (FirmwareCatalog.isTester(name)) Color(0xFFFFB340) else StudioDesign.secondary, fontSize = 11.sp)
                io.github.ilay33.airrepsstudio.race.FirmwareNotes.note(name)?.let {
                    Text(it, color = StudioDesign.secondary, fontSize = 11.sp, lineHeight = 15.sp)
                }
                FirmwareCatalog.maxWarning(name)?.let {
                    Text(it, color = Color(0xFFF2555A), fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
            Text(
                when {
                    busy == name -> "Downloading…"
                    remember(name, busy, deleted) { java.io.File(context.filesDir, "firmware/$name").exists() } -> "Verify"
                    else -> "Download"
                },
                color = StudioDesign.accent, fontSize = 13.sp,
            )
            if (remember(name, busy, deleted) { java.io.File(context.filesDir, "firmware/$name").exists() }) {
                androidx.compose.material3.IconButton(onClick = {
                    java.io.File(context.filesDir, "firmware/$name").delete()
                    if (report?.fileName == name) report = null
                    deleted++
                }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Delete, "Delete download", tint = Color(0xFFF2555A), modifier = Modifier.size(19.dp))
                }
            }
        }
    }
    error?.let { Text(it, color = Color(0xFFF2555A), fontSize = 13.sp) }
    report?.let { FirmwareReportView(it) }
    val testerBlocked = report?.takeIf {
        FirmwareCatalog.isTester(it.fileName) && !FirmwareCatalog.testerAllowed(it.fileName, deviceFirmware)
    }
    if (testerBlocked != null) {
        Spacer(Modifier.height(8.dp))
        Text("⚠ TESTER build: nobody has confirmed it on real hardware, and it is only for earbuds " +
            "already running ${FirmwareCatalog.testerFromVersions[testerBlocked.fileName]?.joinToString(" / ") ?: "a confirmed base version"}. " +
            "Your earbuds run ${deviceFirmware ?: "unknown"} — Install is blocked.",
            color = Color(0xFFFFB340), fontSize = 13.sp, lineHeight = 18.sp)
    }
    val installable = report?.takeIf {
        it.verdict == FirmwareFileVerify.Verdict.MATCH &&
            (!FirmwareCatalog.isTester(it.fileName) || FirmwareCatalog.testerAllowed(it.fileName, deviceFirmware))
    }
    if (installable != null && flashProgress == null && !flashDone) {
        Spacer(Modifier.height(10.dp))
        ActionPill("Install ${installable.fileName.removeSuffix("_fota.bin")}",
            { confirmInstall = installable.fileName }, primary = true, enabled = true)
    }
    flashProgress?.let { p ->
        Spacer(Modifier.height(10.dp))
        Text("${p.percent}%", color = StudioDesign.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = .12f))) {
            Box(Modifier.fillMaxWidth(p.percent / 100f).height(6.dp).clip(CircleShape).background(StudioDesign.accent))
        }
        Spacer(Modifier.height(6.dp))
        Text(p.message, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
        Text("Keep both buds out of the case and near the phone.",
            color = StudioDesign.secondary, fontSize = 12.sp)
    }
    if (flashDone) {
        Spacer(Modifier.height(8.dp))
        Text("Installed. The earbuds rebooted — reconnect to check the firmware version.",
            color = StudioDesign.good, fontSize = 13.sp, lineHeight = 18.sp)
    }
    flashError?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, color = Color(0xFFF2555A), fontSize = 13.sp, lineHeight = 18.sp)
    }
    confirmInstall?.let { name ->
        GlassDialog(onDismiss = { confirmInstall = null }) {
            Text(if (FirmwareCatalog.isTester(name)) "Install TESTER firmware?" else "Install firmware?",
                color = StudioDesign.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            FirmwareCatalog.maxWarning(name)?.let {
                Text(it, color = Color(0xFFF2555A), fontSize = 14.sp, lineHeight = 20.sp)
            }
            Text("$name will be written to both earbuds. Both buds must be out of the case, " +
                "above 20% battery, and stay near the phone until they reboot. " +
                "Do not put them in the case during the update.", color = StudioDesign.secondary, fontSize = 14.sp, lineHeight = 20.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill("Cancel", { confirmInstall = null }, primary = false, enabled = true)

                ActionPill("Install", {
                    confirmInstall = null; flashError = null; flashDone = false
                    flashProgress = io.github.ilay33.airrepsstudio.race.FotaProgress(0, "Starting…")
                    scope.launch {
                        val result = runCatching {
                            val bytes = withContext(Dispatchers.IO) {
                                java.io.File(context.filesDir, "firmware/$name").readBytes()
                            }
                            model.session.flashFirmware(bytes) { flashProgress = it }
                        }
                        flashProgress = null
                        if (result.isSuccess) flashDone = true
                        else flashError = result.exceptionOrNull()?.message ?: "Flash failed"
                    }
                }, primary = true, enabled = true)
            }
        }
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
private fun StudioIdentityValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(1f), color = StudioDesign.secondary, fontSize = 13.sp)
        Text(value, Modifier.weight(1.15f), color = StudioDesign.text, fontSize = 13.sp, textAlign = TextAlign.End)
    }
}

@Composable
private fun InfoChip(label: String) {
    Text(label, Modifier.clip(CircleShape).background(Color.White.copy(alpha = .075f)).padding(horizontal = 9.dp, vertical = 6.dp),
        color = StudioDesign.secondary, fontSize = 10.sp, maxLines = 1)
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, Modifier.padding(start = 2.dp, bottom = 9.dp), color = StudioDesign.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
}

/** Exact Pro-style source artwork and relative positions used by iOS BatteryOverview. */
@Composable
private fun BatteryOverview(buds: BudsState) {
    val battery = BatteryIndicators.from(buds.battery)
    BoxWithConstraints(Modifier.fillMaxWidth().height(252.dp).padding(top = 12.dp)) {
        val budsCenter = maxWidth * .25f - 9.dp
        val caseCenter = maxWidth * .70f + 7.dp
        Image(
            painterResource(R.drawable.airpro_buds),
            contentDescription = "AirPods Pro style earbuds",
            contentScale = ContentScale.Fit,
            modifier = Modifier.offset(x = budsCenter - 52.dp, y = 21.5.dp).size(width = 104.dp, height = 82.dp),
        )
        Image(
            painterResource(R.drawable.airpro_case),
            contentDescription = "AirPods Pro style charging case",
            contentScale = ContentScale.Fit,
            modifier = Modifier.offset(x = caseCenter - 90.35.dp, y = 0.dp).size(width = 180.7.dp, height = 125.dp),
        )
        // Each ring sits directly under its artwork: left bud, right bud, case.
        BatteryUnit("L", battery.left, Modifier.align(Alignment.BottomStart).offset(x = budsCenter - 67.dp).width(70.dp))
        BatteryUnit("R", battery.right, Modifier.align(Alignment.BottomStart).offset(x = budsCenter - 3.dp).width(70.dp))
        BatteryUnit("Case", battery.case, Modifier.align(Alignment.BottomStart).offset(x = caseCenter - 35.dp).width(70.dp))
    }
}

@Composable
private fun BatteryUnit(label: String, indicator: BatteryIndicators.Indicator, modifier: Modifier = Modifier) {
    val percent = indicator.percent
    val alpha = if (percent == null) .46f else 1f
    Column(modifier.height(104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color(0xFF29292C).copy(alpha = alpha), style = Stroke(width = 3.dp.toPx()))
                if (percent != null) drawArc(StudioDesign.good, -90f, 360f * percent.coerceIn(0, 100) / 100f, false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            }
            if (indicator.charging && percent != null) {
                Icon(Icons.Rounded.Bolt, contentDescription = "Charging", modifier = Modifier.size(20.dp), tint = StudioDesign.good)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(percent?.let { "$it%" } ?: "–", color = Color(0xFF9A9A9D), fontSize = 16.sp,
            modifier = Modifier.semantics {
                contentDescription = "$label battery ${percent?.let { "$it percent" } ?: "unknown"}${if (indicator.charging && percent != null) ", charging" else ""}"
            })
        Text(label, color = StudioDesign.secondary.copy(alpha = alpha), fontSize = 11.sp)
    }
}
