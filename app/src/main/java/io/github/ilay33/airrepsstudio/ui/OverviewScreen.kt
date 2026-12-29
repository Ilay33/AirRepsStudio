package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.selection.toggleable
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.studioUpdater
import io.github.ilay33.airrepsstudio.cloneModelKey
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoiseAware
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.Connection
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.protocol.ANCFilter
import io.github.ilay33.airrepsstudio.race.protocol.Battery
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.protocol.Level
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.protocol.WriteAccess
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** Quick settings: connection, battery, noise control and the most used switches (as the iPhone "Overview"). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OverviewScreen(model: AppModel, padding: PaddingValues, onRequestPermission: () -> Unit, onShowLog: () -> Unit, onBattery: () -> Unit) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val connection by model.connection.collectAsStateWithLifecycle()
    val shows by model.showsConnected.collectAsStateWithLifecycle()
    val newEarbuds by model.newEarbuds.collectAsStateWithLifecycle()
    val connectedID by model.connectedProfileID.collectAsStateWithLifecycle()
    // The connected earbuds' controls only for their own profile (another profile shown, or new earbuds not added).
    val otherShown = newEarbuds != null || (connectedID != null && !shows)
    val updater = androidx.compose.ui.platform.LocalContext.current.studioUpdater
    val update by updater.state.collectAsStateWithLifecycle()
    val skipped by updater.dismissed.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (refreshing) {
            model.refresh()
            delay(700.milliseconds)
            refreshing = false
        }
    }

    Column(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding()).nestedScroll(scroll.nestedScrollConnection)) {
        MediumFlexibleTopAppBar(
            colors = barColors(),
            title = { Text(stringResource(R.string.app_name)) },
            actions = {
                if (model.isDemo && !io.github.ilay33.airrepsstudio.DemoMode.screenshots) {
                    Text(stringResource(R.string.demo_badge), style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(end = 4.dp))
                }
                LogAction(onShowLog)
            },
            scrollBehavior = scroll,
        )
        val pull = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing, onRefresh = { refreshing = true }, modifier = Modifier.fillMaxSize(), state = pull,
            // Expressive pull indicator: the morphing loading shape instead of the spinner.
            indicator = { PullToRefreshDefaults.LoadingIndicator(pull, refreshing, Modifier.align(Alignment.TopCenter)) },
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (showsUpdate(update, skipped, includeDismissed = false)) item(key = "update", contentType = "update") { UpdateCard(updater) }
                item(key = "status", contentType = "status") { StatusCard(model, connection, buds, onRequestPermission) }
                if (newEarbuds != null) item(key = "new-earbuds", contentType = "new-earbuds") { NewEarbudsCard(model) }
                if (otherShown && newEarbuds == null) item(key = "other-profile", contentType = "other-profile") { OtherProfileCard(model) }
                if (!otherShown) item(key = "battery", contentType = "section") {
                    Section(stringResource(R.string.section_battery)) {
                        Column {
                            BatteryRow(buds.battery, model.isHeadphones())
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            BatteryRemainingRow(model, onBattery)
                        }
                    }
                }
                if (!otherShown) item(key = "noise", contentType = "section") { NoiseSection(model, buds) }
                if (!otherShown) item(key = "game-mode", contentType = "section") {
                    Section(null) {
                        OptionSwitch(model, buds, BudsOption.GAME_MODE, R.string.option_game_mode, R.string.option_game_mode_detail)
                    }
                }
            }
        }
    }
}

@Composable
fun statusText(c: Connection, buds: BudsState): String = when (c) {
    Connection.Starting -> stringResource(R.string.status_starting)
    Connection.NoPermission -> stringResource(R.string.status_no_permission)
    Connection.BluetoothOff -> stringResource(R.string.status_bluetooth_off)
    Connection.Unsupported -> stringResource(R.string.status_unsupported)
    Connection.Searching -> stringResource(R.string.status_searching)
    is Connection.Connecting -> stringResource(R.string.status_connecting)
    is Connection.Ready -> if (buds.isSilent) stringResource(R.string.status_no_answer)
        else buds.chip?.let { stringResource(R.string.status_connected_chip, it.shortName) }
            ?: stringResource(R.string.status_connected)
    is Connection.Reconnecting -> stringResource(R.string.status_reconnecting)
}

/** Earbuds in a Material shape; it turns slowly and a loading indicator morphs beside it while not connected. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatusCard(model: AppModel, c: Connection, buds: BudsState, onRequestPermission: () -> Unit) {
    val shows by model.showsConnected.collectAsStateWithLifecycle()
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val current by model.currentProfileID.collectAsStateWithLifecycle()
    val newEarbuds by model.newEarbuds.collectAsStateWithLifecycle()
    // Ready for the profile shown; another profile or new earbuds before "Add" read as not connected here.
    val ready = c is Connection.Ready && shows
    val profileName = profiles.firstOrNull { it.id == current }?.name
    val name = profileName ?: when (c) {
        is Connection.Ready -> c.name
        is Connection.Connecting -> c.name
        is Connection.Reconnecting -> c.name
        else -> stringResource(if (model.isHeadphones()) R.string.headphones else R.string.earbuds)
    }
    val offline = c is Connection.Ready && !shows && (newEarbuds != null || profileName != null)
    val status = if (offline || (profileName != null && c !is Connection.Ready && c !is Connection.Connecting)) offlineStatus(model) else statusText(c, buds)
    val spin = rememberInfiniteTransition(label = "spin")
    // States (not delegates) read only in graphicsLayer below, so the infinite
    // spin redraws the shape without recomposing the whole status card per frame.
    val angle = spin.animateFloat(0f, 360f, infiniteRepeatable(tween(12_000, easing = LinearEasing)), label = "angle")
    val settle = animateFloatAsState(if (ready) 0f else 1f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "settle")
    // toShape() is @Composable (reads LocalDensity), so it cannot sit inside remember { }.
    val cookieShape = MaterialShapes.Cookie9Sided.toShape()

    Card(colors = CardDefaults.cardColors(containerColor = paneColor())) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(52.dp).graphicsLayer { rotationZ = angle.value * settle.value }
                            .clip(cookieShape)
                            .background(if (ready) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                    Icon(if (model.isHeadphones()) Icons.Rounded.Headphones else Icons.Rounded.Earbuds, null, Modifier.size(26.dp),
                        tint = if (ready) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f)) {
                    if (profiles.isEmpty()) {
                        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    } else {
                        ProfileMenu(model) { open ->
                            TextButton(onClick = open, contentPadding = PaddingValues(0.dp)) {
                                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Icon(Icons.Rounded.UnfoldMore, null, Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.animation.AnimatedVisibility(c is Connection.Connecting || c is Connection.Searching || c is Connection.Reconnecting || c == Connection.Starting,
                    enter = popIn(), exit = popOut()) {
                    LoadingIndicator(Modifier.size(40.dp))
                }
            }
            if (!offline) Hint(model, c, buds, onRequestPermission)
        }
    }
}

@Composable
private fun Hint(model: AppModel, c: Connection, buds: BudsState, onRequestPermission: () -> Unit) {
    val chip = buds.chip
    val (icon, text) = when (c) {
        is Connection.Ready if buds.isSilent -> null to stringResource(R.string.hint_no_answer)
        is Connection.Ready if buds.chipUnknown -> Icons.Rounded.Lock to stringResource(R.string.notice_read_only_unknown)
        is Connection.Ready if chip != null && buds.writeAccess == WriteAccess.READ_ONLY ->
            Icons.Rounded.Lock to stringResource(R.string.notice_read_only, chip.shortName)
        is Connection.Ready if chip != null && buds.writeAccess == WriteAccess.EXPERIMENTAL ->
            Icons.Rounded.Science to stringResource(R.string.notice_experimental, chip.shortName)
        Connection.NoPermission -> null to stringResource(R.string.hint_permission)
        Connection.BluetoothOff -> null to stringResource(R.string.hint_bluetooth_off)
        Connection.Searching, is Connection.Reconnecting -> null to stringResource(R.string.hint_searching)
        else -> return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (c == Connection.NoPermission) {
        FilledTonalButton(onClick = onRequestPermission) { Text(stringResource(R.string.allow)) }
    }
    // Earbuds without RACE are never found: offer a read-only report on what the phone knows about them.
    val offersUnknown by model.offersUnknownReport.collectAsStateWithLifecycle()
    if (offersUnknown && c !is Connection.Ready) UnknownDevicesOffer(model)
    // Other earbuds: a read-only report helps to unlock them (GitHub issue).
    // Unverified buds whose chip name and SDP cache fit an HR build (BullSuper app, AT commands): offer the check.
    // Studio 2.1.4: also when the auto other-channel probe already found HR
    // while the TigerBuilder channel stays silent.
    val hrResult by model.hrResult.collectAsStateWithLifecycle()
    if (c is Connection.Ready && buds.writeAccess != WriteAccess.VERIFIED &&
        ((!buds.isSilent && model.mightBeHR(buds.chip?.name)) || hrResult?.isHR == true)) HRCheck(model)
    if (c is Connection.Ready && !buds.isSilent && buds.writeAccess != WriteAccess.VERIFIED) {
        val chip = buds.chip?.name
        cloneModelKey(chip)?.let { ModelPicker(model, it, CloneModels.candidates(chip), model.detectedModel()) }
        val export = rememberDiagnosticsExport(model)
        FilledTonalButton(onClick = export.start, enabled = !export.reading) {
            Text(stringResource(if (export.reading) R.string.diagnostics_reading else R.string.diagnostics_export))
        }
    }
}

/** A titled card (the Android counterpart of an inset-grouped list section). */
@Composable
fun Section(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Text(title, color = StudioDesign.text, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp))
        }
        StudioGlassSurface(Modifier.fillMaxWidth(), StudioGlassShape) {
            Column { content() }
        }
    }
}

@Composable
private fun BatteryRow(battery: Battery?, headphones: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        if (headphones) {
            // Over-ear headphones report their one battery in the right slot (Max V3 TB, checked against macOS).
            BatteryGauge(stringResource(R.string.battery_headphones), battery?.right, null)
        } else {
            BatteryGauge(stringResource(R.string.battery_left), battery?.left, null)
            BatteryGauge(stringResource(R.string.battery_right), battery?.right, null)
            BatteryGauge(stringResource(R.string.battery_case), battery?.case,
                battery?.let { stringResource(if (it.lidOpen) R.string.lid_open else R.string.lid_closed) })
        }
    }
}

/** Ring with the percentage inside; while charging it turns wavy (Material 3 Expressive) and shows a bolt. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BatteryGauge(label: String, level: Level?, detail: String?) {
    val progress by animateFloatAsState((level?.percent ?: 0) / 100f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "battery")
    val charging = level?.charging == true
    val value = level?.let {
        stringResource(if (it.charging) R.string.battery_value_charging else R.string.battery_value, it.percent)
    } ?: stringResource(R.string.unknown)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(96.dp).semantics(mergeDescendants = true) {
            contentDescription = label
            stateDescription = value
        },
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularWavyProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(68.dp),
                color = level?.let { AppColor.battery(it.percent) } ?: MaterialTheme.colorScheme.outline,
                // The wave means "charging" (and travels); otherwise a smooth ring at any level. The default
                // flattens only below 10 % / above 95 %, which looked random after switching tabs.
                amplitude = { if (charging) 1f else 0f },
                waveSpeed = if (charging) WavyProgressIndicatorDefaults.CircularWavelength else 0.dp,
            )
            // The digits roll in the direction of the change: up while charging, down while playing.
            val scheme = MaterialTheme.motionScheme
            androidx.compose.animation.AnimatedContent(level?.percent, label = "percent", transitionSpec = {
                val up = (targetState ?: 0) > (initialState ?: 0)
                (androidx.compose.animation.slideInVertically(scheme.fastSpatialSpec()) { if (up) it else -it } +
                    fadeIn(scheme.fastEffectsSpec())) togetherWith
                    (androidx.compose.animation.slideOutVertically(scheme.fastSpatialSpec()) { if (up) -it else it } +
                        fadeOut(scheme.fastEffectsSpec()))
            }) { percent ->
                Text(percent?.toString() ?: "–", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            androidx.compose.animation.AnimatedVisibility(level?.charging == true, Modifier.align(Alignment.TopEnd),
                enter = popIn(), exit = popOut()) {
                // The bolt breathes gently while charging (still with "Remove animations").
                val still = animationsOff()
                val breath = if (still) null else rememberInfiniteTransition(label = "bolt")
                    .animateFloat(1f, 0.55f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "breath")
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(Icons.Rounded.Bolt, null, Modifier.padding(2.dp).size(14.dp)
                        .graphicsLayer { alpha = breath?.value ?: 1f }, tint = AppColor.good)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(detail?.let { "$label · $it" } ?: label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun NoiseControl.icon(): ImageVector = when (this) {
    NoiseControl.OFF -> Icons.Rounded.NoiseControlOff
    NoiseControl.ANC -> Icons.Rounded.NoiseAware
    NoiseControl.TRANSPARENCY -> Icons.Rounded.Hearing
    NoiseControl.ADAPTIVE -> Icons.Rounded.AutoAwesome
}

fun NoiseControl.title(): Int = when (this) {
    NoiseControl.OFF -> R.string.noise_off
    NoiseControl.ANC -> R.string.noise_anc
    NoiseControl.TRANSPARENCY -> R.string.noise_transparency
    NoiseControl.ADAPTIVE -> R.string.noise_adaptive
}

fun ANCFilter.title(): Int = when (this) {
    ANCFilter.TRAFFIC -> R.string.anc_traffic
    ANCFilter.INDOOR -> R.string.anc_indoor
    ANCFilter.MEDITATION -> R.string.anc_meditation
}

/** Noise control as a connected button group; the ANC filter appears below while ANC is on. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NoiseSection(model: AppModel, buds: BudsState) {
    val pending by model.pendingNoise.collectAsStateWithLifecycle()
    val pendingOption by model.pendingOption.collectAsStateWithLifecycle()
    val current = pending ?: buds.noiseControl
    val enabled = AppModel.canWrite(buds)
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(buds.noiseControl) { if (buds.noiseControl != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }

    Section(stringResource(R.string.section_noise)) {
        Column(Modifier.padding(vertical = 12.dp)) {
            val all = model.noiseModes()
            val noisePresses = remember(all.size) { List(all.size) { MutableInteractionSource() } }
            ButtonGroup(
                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState = menuState) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                expandedRatio = 1f,
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                all.forEachIndexed { i, mode ->
                    customItem(
                        buttonGroupContent = {
                            ToggleButton(
                                checked = current == mode,
                                onCheckedChange = { model.setNoise(mode) },
                                enabled = enabled,
                                shapes = when (i) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    all.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                },
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.weight(1f).animateWidth(noisePresses[i]).height(56.dp),
                                contentPadding = PaddingValues(0.dp),
                                interactionSource = noisePresses[i],
                            ) {
                                Icon(mode.icon(), contentDescription = stringResource(mode.title()))
                            }
                        },
                        menuContent = {
                            DropdownMenuItem(
                                text = { Text(stringResource(mode.title())) },
                                onClick = { model.setNoise(mode) },
                                enabled = enabled,
                                interactionSource = noisePresses[i],
                            )
                        },
                    )
                }
            }
            Text(
                current?.let { stringResource(it.title()) } ?: "–",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            )
            androidx.compose.animation.AnimatedVisibility(current == NoiseControl.ANC, enter = expandIn(), exit = collapseOut()) {
                Column(Modifier.padding(top = 8.dp)) {
                    Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 8.dp)) {
                        ProvideTextStyle(MaterialTheme.typography.titleSmall) {
                            OptionTitle(BudsOption.ANC_FILTER, R.string.option_anc_filter, isSaved(model, BudsOption.ANC_FILTER))
                        }
                    }
                    val filter = model.shownValue(BudsOption.ANC_FILTER, buds, pendingOption)?.let(ANCFilter::of)
                    val canFilter = model.optionWritable(BudsOption.ANC_FILTER, buds)
                    val filterPresses = remember { List(ANCFilter.entries.size) { MutableInteractionSource() } }
                    ButtonGroup(
                        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState = menuState) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        expandedRatio = 1f,
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ANCFilter.entries.forEachIndexed { i, f ->
                            customItem(
                                buttonGroupContent = {
                                    FilledTonalToggleButton(
                                        checked = filter == f,
                                        onCheckedChange = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); model.setOption(BudsOption.ANC_FILTER, f.raw) },
                                        enabled = canFilter,
                                        shapes = when (i) {
                                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                            ANCFilter.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                        },
                                        modifier = Modifier.weight(1f).animateWidth(filterPresses[i]),
                                        interactionSource = filterPresses[i],
                                    ) { Text(stringResource(f.title()), maxLines = 1) }
                                },
                                menuContent = {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(f.title())) },
                                        onClick = { model.setOption(BudsOption.ANC_FILTER, f.raw) },
                                        enabled = canFilter,
                                        interactionSource = filterPresses[i],
                                    )
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            OptionSwitch(model, buds, BudsOption.CONVERSATION_AWARENESS, R.string.option_conversation, R.string.option_conversation_detail)
        }
    }
}

/** An on/off setting as a list row with a switch; disabled while another setting is being written. */
@Composable
fun OptionSwitch(model: AppModel, buds: BudsState, option: BudsOption, title: Int, detail: Int) {
    val pending by model.pendingOption.collectAsStateWithLifecycle()
    val shown = model.shownValue(option, buds, pending)
    val on = shown?.let { it == option.onValue }
    // Connected but the buds report no known value (e.g. FF): the function is missing, so the row is hidden.
    if (buds.isReady && buds.settings?.value(option)?.let { it in option.values } != true) return
    if (!model.optionShown(option)) return // not on this model (e.g. conversation awareness on the Max V3 TB)
    val enabled = model.optionWritable(option, buds) && on != null
    val haptics = LocalHapticFeedback.current
    ListItem(
        supportingContent = { Text(stringResource(detail)) },
        trailingContent = {
            // The row is the control (as in the system settings): the switch only shows the state.
            StudioLiquidToggle(checked = on == true, onCheckedChange = {}, enabled = enabled)
        },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.toggleable(value = on == true, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch) { v ->
            haptics.performHapticFeedback(if (v) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            model.setOption(option, if (v) option.onValue!! else option.offValue!!)
        },
    ) { OptionTitle(option, title, isSaved(model, option)) }
}

