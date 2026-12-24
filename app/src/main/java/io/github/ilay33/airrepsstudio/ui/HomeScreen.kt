package io.github.ilay33.airrepsstudio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.CompositionLocalProvider
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.animation.SharedTransitionLayout
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import io.github.ilay33.airrepsstudio.ui.share.IncomingSheets
import io.github.ilay33.airrepsstudio.ui.share.ScannerScreen
import io.github.ilay33.airrepsstudio.ui.share.ShareScreen
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.ui.graphics.Color
import io.github.ilay33.airrepsstudio.studioUpdater
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ilay33.airrepsstudio.AppModel
import io.github.ilay33.airrepsstudio.Connection
import io.github.ilay33.airrepsstudio.R

private enum class Tab(val title: String) { CONTROLS("Controls"), EQ("EQ"), IDENTITY("Identity"), FIRMWARE("Firmware"), ADVANCED("Advanced") }

/** Three tabs like the iPhone app (overview, equalizer, settings); the debug log opens over them. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(model: AppModel, onRequestPermission: () -> Unit, initialTask: String? = null) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val undoHost = remember { SnackbarHostState() }
    val error by model.error.collectAsStateWithLifecycle()
    val undo by model.undoOffer.collectAsStateWithLifecycle()
    val buds by model.buds.collectAsStateWithLifecycle()
    val connection by model.connection.collectAsStateWithLifecycle()
    val undoLabel = stringResource(R.string.undo)

    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        snackbar.showSnackbar(message, withDismissAction = true)
        model.dismissError()
    }
    // The undo bar stays until it is used, dismissed or the 10 s are up (then the offer goes and this is cancelled).
    LaunchedEffect(undo) {
        val offer = undo ?: return@LaunchedEffect
        when (undoHost.showSnackbar(offer.title, actionLabel = undoLabel, withDismissAction = true, duration = SnackbarDuration.Indefinite)) {
            SnackbarResult.ActionPerformed -> model.performUndo()
            SnackbarResult.Dismissed -> model.dismissUndo()
        }
    }

    // Updates from the GitHub releases: at most once a day, while the automatic check is on.
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { if (!model.isDemo) context.studioUpdater.checkIfDue() }
    // The pages over the tabs, as a back stack: "home", "log", "eq:<id>" (the editor; "new:<id>" when the button for
    // a new EQ opened it), "share:<id>", "settings:<SettingsPage>", "hearing", "hearing:adjust", "sound", "scan", "scan:transfer".
    val stack = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { mutableStateListOf(HOME) }
    // Pages turn into cards only along the back gesture (as the system does between screens), not when a button
    // opens or closes them.
    var backGesture by remember { mutableStateOf(false) }
    val dispatcher = androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    LaunchedEffect(dispatcher) {
        dispatcher?.transitionState?.collect { if (it is androidx.navigationevent.NavigationEventTransitionState.InProgress) backGesture = true }
    }
    fun open(page: String) { backGesture = false; stack.add(page) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    // The system's back (gesture or button): always the card animation. A quick flick reaches NavDisplay without
    // gesture progress and would otherwise get the plain pop (a short slide and fade), so the card plays by itself.
    fun systemBack() { backGesture = true; pop() }
    fun close() { backGesture = false; pop() }
    // The tabs keep their scroll position (and that of each tab when switching) while a page is open over them.
    val saved = rememberSaveableStateHolder()
    // The hearing test and Find my sound open as a sheet over the app: "hearing", "hearing:adjust" or "sound".
    var task by rememberSaveable { mutableStateOf(initialTask) }
    val scheme = MaterialTheme.motionScheme
    val distance = sharedAxisDistance()

    Box(Modifier.fillMaxSize().background(StudioDesign.background)) {
        val look = LocalAppLook.current
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedTransition provides this) {
                NavDisplay(
                    backStack = stack,
                    onBack = ::systemBack,
                    sharedTransitionScope = this,
                    // Pages slide along the shared X axis; the back gesture shrinks the page (Material predictive back).
                    transitionSpec = { sharedAxisX(scheme, distance, forward = true) },
                    popTransitionSpec = {
                        if (backGesture) predictiveBackPop(androidx.navigationevent.NavigationEvent.EDGE_LEFT)
                        else sharedAxisX(scheme, distance, forward = false)
                    },
                    predictivePopTransitionSpec = { edge -> predictiveBackPop(edge) },
                    entryProvider = { page ->
                        val metadata = when {
                            // Pages that grow out of the element that opened them, and the camera, fade through.
                            containerKey(page) != null || page.startsWith("scan") ->
                                NavDisplay.transitionSpec { fadeThrough(scheme) } + NavDisplay.popTransitionSpec { fadeThrough(scheme) }
                            else -> emptyMap()
                        }
                        NavEntry(page, metadata = metadata) {
                            CompositionLocalProvider(LocalPageAnimation provides androidx.navigation3.ui.LocalNavAnimatedContentScope.current,
                                LocalBackGesture provides backGesture) {
                            // Every page stands on its own background (in the Aura look its own aura), so it moves as a
                            // whole in transitions and along the back gesture.
                            Box(Modifier.fillMaxSize().then(containerKey(page)?.let { Modifier.containerTransform(it) } ?: Modifier)
                                .backGestureCard().background(LocalPageColor.current)) {
                                look.aura?.let { AppAuraBackground(it, look.dark, look.glow) }
                                Page(page, model, onRequestPermission, saved, tab, { tab = it }, ::open, ::close, { task = it })
                            }
                            }
                        }
                    },
                )
            }
        }
        task?.let { t ->
            // key: the hearing result opens Find my sound as a new sheet in its place.
            androidx.compose.runtime.key(t) {
                TaskSheet(
                    onDismiss = { task = null },
                    containerColor = StudioDesign.background,
                ) { guard, closeSheet ->
                    if (t == "sound") StudioPalette { SoundFinderScreen(model, guard, onBack = closeSheet) }
                    else if (t == "soundcheck") StudioPalette { SoundCheckLabScreen(onBack = closeSheet) }
                    else StudioPalette { HearingTestScreen(model, adjust = t == "hearing:adjust", guard, onBack = closeSheet,
                        onFindSound = { task = "sound" }, sample = t == "hearing:sample") }
                }
            }
        }
        StudioPalette { IncomingSheets(model) }
        // Site-parity banners over the home tabs (also while disconnected, so the
        // tester reminder survives the post-flash reboot). Glass, dismissible.
        if (stack.size == 1) {
            Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TesterResultReminderBanner(refreshKey = buds.isReady)
                if (buds.isReady && connection is Connection.Ready) {
                    AppleModeHintBanner(model, buds) { tab = Tab.IDENTITY.ordinal }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (stack.size == 1) 72.dp else 8.dp),
        ) {
            SnackbarHost(undoHost)
            SnackbarHost(snackbar)
        }
    }
}

private const val HOME = "home"

/**
 * The element a page grows out of (container transform), by the page it opens; null: the page slides in on the
 * shared X axis. Material keeps the container transform for cards and buttons (the New EQ button); a list row
 * that grows into a whole page distorts the page, so rows open their pages on the shared axis.
 */
private fun containerKey(page: String): String? = if (page.startsWith("new:")) "new-eq" else null

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Page(
    page: String, model: AppModel, onRequestPermission: () -> Unit, saved: SaveableStateHolder,
    tab: Int, onTab: (Int) -> Unit, open: (String) -> Unit, close: () -> Unit, openTask: (String) -> Unit,
) {
    val buds by model.buds.collectAsStateWithLifecycle()
    val connection by model.connection.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    when {
        page == "studio-settings" -> StudioPalette { StudioSettingsScreen(onBack = close) }
        page == "log" -> StudioPalette { LogScreen(model, onBack = close) }
        page == "battery" -> StudioPalette { BatteryScreen(model, onBack = close) }
        page == "gallery" -> StudioPalette { io.github.ilay33.airrepsstudio.ui.share.GalleryScreen(model, onBack = close, onFindSound = { openTask("sound") }) }
        page.startsWith("settings:") -> StudioPalette {
            SettingsPageScreen(model, SettingsPage.valueOf(page.removePrefix("settings:")), onBack = close,
                onShowLog = { open("log") }, onScanTransfer = { open("scan:transfer") })
        }
        page.startsWith("eq:") || page.startsWith("new:") -> StudioPalette {
            EQEditorScreen(model, page.substringAfter(':'), onBack = close, onShare = { open("share:$it") }, onFindSound = { openTask("sound") }) }
        page.startsWith("share:") -> StudioPalette { ShareScreen(model, page.removePrefix("share:"), onBack = close) }
        page == "scan" || page == "scan:transfer" -> {
            val transfer = page == "scan:transfer"
            ScannerScreen(if (transfer) R.string.scan_hint_transfer else R.string.scan_hint,
                onFound = { close(); model.openLink(it, transfer) }, onBack = close)
        }
        else -> if (!buds.isReady || connection !is Connection.Ready) {
            DisconnectedStudioScreen(
                connection = connection,
                onConnect = { if (connection == Connection.NoPermission) onRequestPermission() else model.start() },
                onShowAllDevices = {
                    runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
                },
                onSettings = { open("studio-settings") },
                selectedTab = tab,
                onTab = onTab,
            )
        } else Box(Modifier.fillMaxSize()) {
            // iOS Liquid Glass: the tab bar floats OVER the scrolling content,
            // which stays visible through the translucent glass.
            val padding = remember { PaddingValues(bottom = 110.dp) }
            val showLog = remember(open) { { open("log") } }
            val scheme = MaterialTheme.motionScheme
            // No fade between tabs: both screens transparent mid-fade flashed the background.
            val backdrop = rememberLayerBackdrop()
            val controlBackdrop = rememberLayerBackdrop()
            Box(Modifier.fillMaxSize().layerBackdrop(controlBackdrop).background(StudioDesign.background))
            CompositionLocalProvider(LocalControlBackdrop provides controlBackdrop) {
            Box(Modifier.layerBackdrop(backdrop)) { val current = tab
                saved.SaveableStateProvider(Tab.entries[current].name) { when (Tab.entries[current]) {
                    Tab.CONTROLS -> StudioControlsScreen(model, connection, buds, onSettings = { open("studio-settings") },
                        onIdentity = { onTab(Tab.IDENTITY.ordinal) }, padding = padding)
                    Tab.EQ -> StudioPalette {
                        Box(Modifier.fillMaxSize().background(StudioDesign.background)) {
                        EqualizerScreen(model, padding, onShowLog = showLog, onEdit = { open("eq:$it") },
                            onNew = { open("new:$it") }, onShare = { open("share:$it") }, onScan = { open("scan") },
                            onFindSound = { openTask("sound") }, onGallery = { open("gallery") },
                            onSoundCheck = { openTask("soundcheck") })
                        }
                    }
                    Tab.FIRMWARE -> StudioPalette { StudioFirmwareScreen(model, connection, padding) }
                    Tab.IDENTITY -> StudioPalette { StudioIdentityScreen(model, connection, padding, showLog) }
                    Tab.ADVANCED -> StudioPalette {
                        Box(Modifier.fillMaxSize().background(StudioDesign.background)) {
                        SettingsScreen(model, padding, onShowLog = showLog,
                            onOpen = { open("settings:${it.name}") },
                            onHearing = { openTask(if (it) "hearing:adjust" else "hearing") },
                            onFindSound = { openTask("sound") })
                        }
                    }
                } }
            } }
            CompositionLocalProvider(LocalStudioBackdrop provides backdrop) { StudioTabBar(
                tab, onTab,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(start = 18.dp, end = 18.dp, top = 7.dp, bottom = 24.dp),
            ) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(title: String, onBack: () -> Unit, scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior? = null) {
    TopAppBar(
        colors = barColors(),
        scrollBehavior = scrollBehavior,
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        },
    )
}

@Composable
fun LogAction(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Rounded.Terminal, contentDescription = stringResource(R.string.debug_log), tint = StudioDesign.text)
    }
}
