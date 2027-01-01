package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.Connection
import io.github.ilay33.airrepsstudio.R
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.ui.model.EarbudShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Home tab, matching the Studio site v2 Home in site order: hero
 * ("Your AirReps, fully unlocked." + supported families + Connect /
 * Browse firmware), "Before you connect", "Can't find your earbuds?",
 * "What do you want to do?" six cards, "Which AirReps do I have?" and
 * "Help and questions". When connected, the case/buds pictures and the
 * glance stay first, and the pre-connection sections (hero,
 * "Before you connect", "Can't find your earbuds?") hide.
 * Title scrolls away.
 * [onTab] indices match HomeScreen's Tab order:
 * 0 Home, 1 Controls, 2 Sound, 3 Firmware, 4 Device.
 */
@Composable
internal fun StudioHomeScreen(
    model: AppModel,
    buds: BudsState,
    connection: Connection,
    padding: PaddingValues,
    onTab: (Int) -> Unit,
    onConnect: () -> Unit,
    onShowAllDevices: () -> Unit,
    onSettings: () -> Unit,
    onAdvanced: () -> Unit,
) {
    val connected = buds.isReady && connection is Connection.Ready
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val connectedProfileID by model.connectedProfileID.collectAsStateWithLifecycle()
    val connectedProfile = profiles.firstOrNull { it.id == connectedProfileID }
    var modelsOpen by remember { mutableStateOf(false) }
    // Incremented by the Help card so HelpPanel opens even if it was
    // collapsed again after a previous tap.
    var helpSignal by rememberSaveable { mutableIntStateOf(0) }
    // First connect only: open the welcome sheet once per install.
    // The shown flag is persisted the moment it opens, so dismissing
    // it (button or swipe) or reconnecting never shows it again.
    val welcomeShown by Appearance.welcomeShown.collectAsStateWithLifecycle()
    var welcomeOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(connected, welcomeShown) {
        if (connected && !welcomeShown) {
            welcomeOpen = true
            Appearance.markWelcomeShown()
        }
    }
    Column(
        Modifier.fillMaxSize().background(StudioDesign.background).statusBarsPadding()
            .padding(horizontal = 18.dp).verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.studio_tab_home), Modifier.weight(1f),
                color = StudioDesign.text, fontSize = 28.sp, fontWeight = FontWeight.Bold,
            )
            Box {
                StudioGlassSurface(Modifier.size(40.dp), CircleShape) {
                    Box(
                        Modifier.fillMaxSize().clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onSettings),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Settings,
                            stringResource(R.string.studio_language_settings),
                            Modifier.size(22.dp), tint = StudioDesign.accent,
                        )
                    }
                }
                UpdateSettingsDot(Modifier.align(Alignment.TopEnd))
            }
        }
        if (connected) {
            // Case and buds pictures first, battery rings under their artwork.
            BatteryOverview(
                buds,
                bluetoothName = (connection as? Connection.Ready)?.name
                    ?.takeIf { it.isNotBlank() } ?: connectedProfile?.bluetoothName,
                bluetoothAddress = connectedProfile?.linkIDs
                    ?.firstOrNull { it.startsWith("bt:") }
                    ?.removePrefix("bt:")?.uppercase(),
                headphones = model.isHeadphones(),
            )
            Spacer(Modifier.height(16.dp))
            HomeGlanceCard(buds)
            Spacer(Modifier.height(13.dp))
            // Fast 3D/classic switch right under At a glance; the
            // same toggle also stays in Settings > Appearance.
            Home3DToggle()
            Spacer(Modifier.height(13.dp))
        }
        // Site hero: pre-connection only. Once connected it is intro
        // text plus a dead Connected button, and Browse firmware is
        // already the Firmware tab, so it hides with the other
        // pre-connection sections.
        if (!connected) StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(18.dp)) {
                Image(
                    painterResource(R.drawable.studio_icon), null,
                    Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.panel_home_site_hero),
                    color = StudioDesign.text, fontSize = 26.sp, lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.panel_home_site_support),
                    color = StudioDesign.secondary, fontSize = 14.sp, lineHeight = 20.sp,
                )
                if (!connected) {
                    val searching = connection is Connection.Connecting ||
                        connection is Connection.Reconnecting
                    val hint = when {
                        searching -> stringResource(R.string.studio_searching)
                        connection == Connection.NoPermission ->
                            stringResource(R.string.studio_hint_no_permission)
                        connection == Connection.BluetoothOff ->
                            stringResource(R.string.studio_hint_bluetooth_off)
                        connection == Connection.Unsupported ->
                            stringResource(R.string.studio_hint_unsupported)
                        else -> null
                    }
                    hint?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        ActionPill(
                            stringResource(R.string.studio_connect),
                            onConnect, primary = true, enabled = true, compact = true,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        ActionPill(
                            stringResource(R.string.panel_home_site_browse_firmware),
                            { onTab(3) }, primary = false, enabled = true, compact = true,
                        )
                    }
                }
            }
        }
        if (!connected) {
            Spacer(Modifier.height(13.dp))
            HomeSafetyNote(Icons.Rounded.Lock, stringResource(R.string.studio_safety_read_only))
            Spacer(Modifier.height(10.dp))
            HomeSafetyNote(Icons.Rounded.WifiTethering, stringResource(R.string.studio_safety_audio))
        }
        // Connected: glance already left 13dp, top up to the usual
        // 22dp section gap. Disconnected: full gap after the hero.
        Spacer(Modifier.height(if (connected) 9.dp else 22.dp))
        // Pre-connection help only: once connected these steps are done,
        // so they hide instead of sitting under the hero.
        if (!connected) {
            // Before you connect.
            Text(
                stringResource(R.string.panel_home_site_before_title),
                color = StudioDesign.text, fontSize = 19.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BeforeStep(1, stringResource(R.string.panel_home_site_before_pair))
                    BeforeStep(2, stringResource(R.string.panel_home_site_before_both_out))
                    BeforeStep(3, stringResource(R.string.panel_home_site_before_close_app))
                }
            }
            Spacer(Modifier.height(13.dp))
            CantFindPanel(onShowAllDevices)
            Spacer(Modifier.height(22.dp))
        }
        // What do you want to do?
        Text(
            stringResource(R.string.panel_home_site_want_title),
            color = StudioDesign.text, fontSize = 19.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WantCard(
                Icons.Rounded.Devices,
                stringResource(R.string.panel_home_site_card_iphone_pair),
                Modifier.weight(1f),
            ) { onTab(4) }
            WantCard(
                Icons.Rounded.Headphones,
                stringResource(R.string.panel_home_site_card_popup),
                Modifier.weight(1f),
            ) { onTab(1) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WantCard(
                Icons.Rounded.MusicNote,
                stringResource(R.string.panel_home_site_card_better_sound),
                Modifier.weight(1f),
            ) { onTab(2) }
            WantCard(
                Icons.Rounded.TouchApp,
                stringResource(R.string.panel_home_site_card_taps),
                Modifier.weight(1f),
            ) { onTab(1) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WantCard(
                Icons.Rounded.Bolt,
                stringResource(R.string.panel_home_site_card_update),
                Modifier.weight(1f),
            ) { onTab(3) }
            WantCard(
                Icons.Rounded.BugReport,
                stringResource(R.string.panel_home_site_card_wrong),
                Modifier.weight(1f),
            ) { onAdvanced() }
        }
        Spacer(Modifier.height(13.dp))
        // Which AirReps do I have? / Help and questions.
        HomeLinkRow(
            Icons.Rounded.Earbuds,
            stringResource(R.string.panel_home_site_which),
            stringResource(R.string.panel_home_site_which_sub),
        ) { modelsOpen = true }
        Spacer(Modifier.height(10.dp))
        HomeLinkRow(
            Icons.Rounded.Tune,
            stringResource(R.string.panel_home_site_help_questions),
            stringResource(R.string.panel_home_site_help_questions_sub),
        ) { helpSignal++ }
        Spacer(Modifier.height(13.dp))
        HelpPanel(model, helpSignal)
        Spacer(Modifier.height(8.dp + padding.calculateBottomPadding()))
    }
    if (modelsOpen) {
        ModelsDrawer(
            catalogNames = FirmwareCatalog.packages,
            activeGroup = "All",
            currentModelId = model.detectedModel()?.id,
            onSelectGroup = { modelsOpen = false; onTab(3) },
            onDismiss = { modelsOpen = false },
        )
    }
    if (welcomeOpen) {
        WelcomeSheet(
            deviceName = (connection as? Connection.Ready)?.name
                ?.takeIf { it.isNotBlank() } ?: connectedProfile?.bluetoothName,
            headphones = model.isHeadphones(),
            earbudShape = EarbudShape.ofName(
                (model.detectedModel() ?: CloneModels.model(model.myModel()))?.name,
            ),
            onDismiss = { welcomeOpen = false },
        )
    }
}

@Composable
private fun HomeSafetyNote(icon: ImageVector, text: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp).padding(top = 1.dp), tint = StudioDesign.accent)
        Text(text, color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun BeforeStep(number: Int, text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(26.dp).clip(CircleShape)
                .background(StudioDesign.accent.copy(alpha = .22f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                number.toString(), color = StudioDesign.accent,
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text, Modifier.weight(1f).padding(top = 3.dp),
            color = StudioDesign.text, fontSize = 14.sp, lineHeight = 19.sp,
        )
    }
}

@Composable
private fun CantFindPanel(onShowAllDevices: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.panel_home_site_cant_find),
                    Modifier.weight(1f),
                    color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(
                        if (expanded) R.string.panel_help_hide else R.string.panel_help_show,
                    ),
                    color = StudioDesign.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.panel_home_site_cant_find_body),
                    color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 19.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.panel_help_empty_list_body),
                    color = StudioDesign.secondary, fontSize = 13.sp, lineHeight = 19.sp,
                )
                Spacer(Modifier.height(12.dp))
                ActionPill(
                    stringResource(R.string.studio_show_all_devices),
                    onShowAllDevices, primary = false, enabled = true, compact = true,
                )
            }
        }
    }
}

/** 3D/classic artwork switch under At a glance (also in Appearance). */
@Composable
private fun Home3DToggle() {
    val use3D by Appearance.use3D.collectAsStateWithLifecycle()
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.appearance_3d),
                    color = StudioDesign.text, fontSize = 15.sp,
                )
                Text(
                    stringResource(R.string.appearance_3d_footer),
                    color = StudioDesign.secondary, fontSize = 13.sp,
                )
            }
            StudioLiquidToggle(use3D, Appearance::setUse3D)
        }
    }
}

@Composable
private fun WantCard(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    StudioGlassSurface(modifier, RoundedCornerShape(21.dp)) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 96.dp)
                .clip(RoundedCornerShape(21.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = StudioDesign.accent)
            Text(
                label, color = StudioDesign.text, fontSize = 15.sp, lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun HomeLinkRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    StudioGlassSurface(Modifier.fillMaxWidth(), RoundedCornerShape(21.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = StudioDesign.accent)
            Column(Modifier.weight(1f)) {
                Text(title, color = StudioDesign.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(sub, color = StudioDesign.secondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}
