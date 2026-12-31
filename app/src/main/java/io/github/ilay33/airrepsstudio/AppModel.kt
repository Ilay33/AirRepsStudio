package io.github.ilay33.airrepsstudio

import io.github.ilay33.airrepsstudio.race.device.CloneModel
import io.github.ilay33.airrepsstudio.race.device.BackupChange
import io.github.ilay33.airrepsstudio.race.device.BackupItem
import io.github.ilay33.airrepsstudio.race.device.BackupMatch
import io.github.ilay33.airrepsstudio.race.device.EarbudSettingsBackup
import io.github.ilay33.airrepsstudio.race.device.UnknownDevice
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
import io.github.ilay33.airrepsstudio.race.device.RestoreItemResult
import io.github.ilay33.airrepsstudio.race.device.RestoreStatus
import io.github.ilay33.airrepsstudio.race.protocol.ChimeVolume
import io.github.ilay33.airrepsstudio.race.sound.DspControls
import android.media.AudioPlaybackConfiguration
import android.media.AudioManager
import android.media.AudioAttributes
import android.app.Application
import androidx.core.content.edit
import io.github.ilay33.airrepsstudio.bt.DemoHuilian
import io.github.ilay33.airrepsstudio.race.protocol.HR
import io.github.ilay33.airrepsstudio.race.protocol.Huilian
import io.github.ilay33.airrepsstudio.race.protocol.Bluetrum
import io.github.ilay33.airrepsstudio.race.protocol.BluetrumControls
import io.github.ilay33.airrepsstudio.race.device.DemoBluetrumBuds
import io.github.ilay33.airrepsstudio.race.device.DemoHrBuds
import io.github.ilay33.airrepsstudio.race.device.DemoHuilianBuds
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalConfirmation
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalFamily
import io.github.ilay33.airrepsstudio.race.protocol.ExperimentalGate
import io.github.ilay33.airrepsstudio.race.protocol.HRControls
import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.device.DeviceProfile
import io.github.ilay33.airrepsstudio.race.device.NameRestore
import io.github.ilay33.airrepsstudio.race.device.ProfileMatch
import io.github.ilay33.airrepsstudio.bt.SppLink
import io.github.ilay33.airrepsstudio.race.protocol.BudsError
import io.github.ilay33.airrepsstudio.race.protocol.BudsOption
import io.github.ilay33.airrepsstudio.race.protocol.BudsSession
import io.github.ilay33.airrepsstudio.race.protocol.BudsState
import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.CustomEQ
import io.github.ilay33.airrepsstudio.race.sound.FoundSound
import io.github.ilay33.airrepsstudio.race.sound.PreferenceSearch
import io.github.ilay33.airrepsstudio.race.sound.EQMode
import io.github.ilay33.airrepsstudio.race.sound.CustomSlot
import io.github.ilay33.airrepsstudio.race.sound.CustomSlotContent
import io.github.ilay33.airrepsstudio.race.sound.OldLayoutSlots
import io.github.ilay33.airrepsstudio.race.sound.PEQSlots
import io.github.ilay33.airrepsstudio.race.device.DemoBuds
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import io.github.ilay33.airrepsstudio.race.sound.PEQFit
import io.github.ilay33.airrepsstudio.race.device.DemoStock
import io.github.ilay33.airrepsstudio.race.protocol.EQPreset
import io.github.ilay33.airrepsstudio.race.sound.StockCurve
import io.github.ilay33.airrepsstudio.race.sound.SoundAxes
import io.github.ilay33.airrepsstudio.race.sound.ToneEQ
import io.github.ilay33.airrepsstudio.race.protocol.hex
import io.github.ilay33.airrepsstudio.race.protocol.hexBytes
import io.github.ilay33.airrepsstudio.race.protocol.NoiseControl
import io.github.ilay33.airrepsstudio.race.firmware.NodCorrection
import io.github.ilay33.airrepsstudio.race.firmware.TestBuilds
import io.github.ilay33.airrepsstudio.race.protocol.OutgoingGuard
import io.github.ilay33.airrepsstudio.race.sound.PEQError
import io.github.ilay33.airrepsstudio.race.protocol.WriteAccess
import io.github.ilay33.airrepsstudio.race.sound.PresetError
import io.github.ilay33.airrepsstudio.race.sound.PresetLibrary
import io.github.ilay33.airrepsstudio.race.sound.SoundMatch
import io.github.ilay33.airrepsstudio.race.sound.SharedPreset
import io.github.ilay33.airrepsstudio.race.sound.EQTextImport
import io.github.ilay33.airrepsstudio.race.sound.from
import io.github.ilay33.airrepsstudio.race.sound.shared
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the screens show about the link, derived from the RFCOMM state and the session. */
sealed interface Connection {
    data object Starting : Connection
    data object NoPermission : Connection
    data object BluetoothOff : Connection
    data object Unsupported : Connection
    data object Searching : Connection
    data class Connecting(val name: String) : Connection
    data class Ready(val name: String) : Connection
    /** [heySiri]: the drop followed a confirmed Hey Siri switch (Studio 2.5.2). */
    data class Reconnecting(val name: String, val heySiri: Boolean = false) : Connection
}

/**
 * Owns the Bluetooth link and the session; UI, widget and tile actions go through here. One per process
 * ([AirRepsStudioApp.model]), so the widget and the Quick Settings tile share it with the screens.
 * Mirror of studio/Sources/AppModel.swift.
 */
class AppModel(private val app: Application) {
    private val viewModelScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Suppress("UNCHECKED_CAST")
    private fun <T : Application> getApplication(): T = app as T
    val isDemo: Boolean = DemoMode.enabled
    private val link: SppLink? = if (isDemo) null else SppLink(app, viewModelScope)
    private val demo: DemoBuds? = if (isDemo) DemoBuds(viewModelScope, nvkeys = DemoStock.nvkeys).apply {
        seedForeignSlot()
        // HR demo: another Airoha chip whose settings answer is not Flycc's layout, so the app shows "read only".
        if (DemoMode.hr) { chipName = "AB1562AE_HR"; settings = byteArrayOf(0x0A, 0x00) }
        // Connected, but nothing answers (as when another device holds the buds).
        if (DemoMode.silent) silent = true
    } else null
    val session = BudsSession(link ?: demo!!, viewModelScope)

    val buds: StateFlow<BudsState> = session.state
    val log = session.log

    // ---- Device profiles (one per pair of earbuds; mirror of AppModel+Profiles on iOS and the Mac)
    //
    // Each pair keeps its own EQs, Personal Tuning, factory tunings, model choice and battery log. Known earbuds open
    // their profile when they connect; new ones are offered ("Add"). Another profile can be viewed and edited
    // offline; nothing is written to the connected earbuds then (`session.writesAllowed`). On Android the earbuds are
    // told apart by their Bluetooth address, so two identical pairs keep two profiles.

    private val profileStore = ProfileStore(app, isDemo)
    private val _profiles = MutableStateFlow(profileStore.migrateIfNeeded(app.getString(R.string.profile_my_earbuds)))
    val profiles: StateFlow<List<DeviceProfile>> = _profiles.asStateFlow()
    private val _currentProfileID = MutableStateFlow(
        profileStore.currentID?.takeIf { id -> _profiles.value.any { it.id == id } } ?: _profiles.value.firstOrNull()?.id
    )
    /** The profile shown: the connected earbuds' one, or any other one to look at and edit offline. */
    val currentProfileID: StateFlow<String?> = _currentProfileID.asStateFlow()
    private val _connectedProfileID = MutableStateFlow<String?>(null)
    /** The profile of the earbuds connected now; null while none are connected or new ones wait for "Add". */
    val connectedProfileID: StateFlow<String?> = _connectedProfileID.asStateFlow()

    /** Earbuds connected that no profile knows yet, waiting for "Add" (or "Are these your …?"). */
    data class NewEarbuds(
        val linkID: String, val bluetoothName: String, val chip: String?, val chipShort: String?,
        val model: CloneModel?, val suggestion: String?,
    )
    private val _newEarbuds = MutableStateFlow<NewEarbuds?>(null)
    val newEarbuds: StateFlow<NewEarbuds?> = _newEarbuds.asStateFlow()
    /** Known earbuds connected while something runs for the profile shown: offered instead of switching at once. */
    private val _switchOffer = MutableStateFlow<String?>(null)
    val switchOffer: StateFlow<String?> = _switchOffer.asStateFlow()
    /** The connected earbuds are recognised and their profile is the one shown: only then is anything written. */
    private val _showsConnected = MutableStateFlow(false)
    val showsConnected: StateFlow<Boolean> = _showsConnected.asStateFlow()

    private fun updateShown() {
        _showsConnected.value = _connectedProfileID.value != null && _connectedProfileID.value == _currentProfileID.value
    }

    fun currentProfile(): DeviceProfile? = _profiles.value.firstOrNull { it.id == _currentProfileID.value }
    fun connectedProfile(): DeviceProfile? = _profiles.value.firstOrNull { it.id == _connectedProfileID.value }
    /** EQs belong to a pair of earbuds: none can be made or imported before the first earbuds were added. */
    fun hasProfile(): Boolean = _currentProfileID.value != null

    val connection: StateFlow<Connection> =
        (link?.state ?: MutableStateFlow(SppLink.State.Ready(DemoMode.name))).combine(session.state) { l, s ->
            when (l) {
                SppLink.State.Idle -> Connection.Starting
                SppLink.State.NoPermission -> Connection.NoPermission
                SppLink.State.BluetoothOff -> Connection.BluetoothOff
                SppLink.State.Unsupported -> Connection.Unsupported
                SppLink.State.Searching -> Connection.Searching
                is SppLink.State.Connecting -> Connection.Connecting(l.name)
                is SppLink.State.Ready -> if (s.isReady) Connection.Ready(l.name) else Connection.Connecting(l.name)
                is SppLink.State.Disconnected -> Connection.Reconnecting(l.name, s.heySiriReconnecting)
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, Connection.Starting)

    private val _pendingNoise = MutableStateFlow<NoiseControl?>(null)
    val pendingNoise: StateFlow<NoiseControl?> = _pendingNoise.asStateFlow()
    /** A setting being written, with the value the controls already show (the buds confirm by reading back). */
    data class OptionWrite(val option: BudsOption, val value: Int)
    private val _pendingOption = MutableStateFlow<OptionWrite?>(null)
    val pendingOption: StateFlow<OptionWrite?> = _pendingOption.asStateFlow()
    /** Picked while another setting was being written; sent right after it. */
    private var queuedOption: OptionWrite? = null
    /** Transparency level (0.01 dB) being written. */
    private val _pendingTransparency = MutableStateFlow<Int?>(null)
    val pendingTransparency: StateFlow<Int?> = _pendingTransparency.asStateFlow()
    /** The setting the buds just confirmed: a check shows briefly next to its title. */
    private val _savedOption = MutableStateFlow<BudsOption?>(null)
    val savedOption: StateFlow<BudsOption?> = _savedOption.asStateFlow()
    private var savedJob: Job? = null

    /** The value a setting's controls show: the one being written, else what the buds report. */
    fun shownValue(option: BudsOption, s: BudsState, pending: OptionWrite?): Int? =
        queuedOption?.takeIf { it.option == option }?.value
            ?: pending?.takeIf { it.option == option }?.value
            ?: s.settings?.value(option)

    private val _pendingEQ = MutableStateFlow<EQPreset?>(null)
    val pendingEQ: StateFlow<EQPreset?> = _pendingEQ.asStateFlow()

    /** Factory tuning per preset (NVKEY `0xE410 + n`, read only), cached for one pair of buds and firmware. */
    private var prefs = profileStore.stockPrefs(_currentProfileID.value)
    private val _stockCurves = MutableStateFlow(loadStock())
    val stockCurves: StateFlow<Map<EQPreset, StockCurve>> = _stockCurves.asStateFlow()

    /** One message at a time, shown as a snackbar. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /**
     * Audio started playing (any app). The buds refuse a live curve while nothing plays and load their stored EQ
     * when the stream starts, so whatever should play live (own EQ, compensated preset, outdated slot) is sent again,
     * a moment after the start (a preset switch right at the stream start hung the firmware; this waits it out).
     */
    private var resendJob: Job? = null

    private fun audioStarted() {
        resendJob?.cancel()
        resendJob = viewModelScope.launch {
            delay(1500)
            // Another device may have chosen an EQ since: read what the buds play before sending ours over it.
            if (activeCustomID.value != null) runCatching { session.readSettings() }
            resendLiveCurve()
        }
    }

    /** Sends the live curve that should play now again; nothing when a preset or a current slot plays as stored. */
    private fun resendLiveCurve() {
        val s = buds.value
        if (!canWrite(s) || hearingSuspended || _pendingEQ.value != null || _pendingSlot.value != null) return
        val active = if (keepActiveCustom()) activeCustomID.value?.let(::customEQ) else null
        val slot = activeSlot(s)
        val preview = preview
        when {
            preview != null -> send(preview.first, preview.second)
            active != null -> send(active)
            slot != null -> slotOwner(slot)?.let { if (budsState(it, s) != BudsSlotState.Saved(slot.index)) send(it) }
            else -> s.eqPreset?.let(::sendCompensatedPreset)
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        private var playing = false
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val now = configs.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA || it.audioAttributes.usage == AudioAttributes.USAGE_GAME }
            if (now && !playing) audioStarted()
            playing = now
        }
    }

    init {
        app.getSystemService(AudioManager::class.java)
            ?.registerAudioPlaybackCallback(playbackCallback, android.os.Handler(android.os.Looper.getMainLooper()))
    }

    init {
        // Once per connection, after the chip is known: read the factory curves the app does not have yet.
        viewModelScope.launch {
            // Keyed on the live EQ too: picking a model that unlocks it (Max V3 TB) reads its factory tunings then.
            buds.combine(_showsConnected) { b, shown -> shown && b.isReady && b.chip != null && b.allowsCustomEQ }
                .distinctUntilChanged().filter { it }.collect {
                readStockCurves()
                // The buds keep a custom curve in RAM only: send the active one again.
                if (keepActiveCustom()) activeCustomID.value?.let(::customEQ)?.let(::send)
                readSlots()
                if (activeCustomID.value == null && hearingBands().isNotEmpty()) applyHearing()
                rememberCapabilities()
            }
        }
        // The transparency level, once per connection after the chip is known.
        // FlyEQ 0.9.24: the earbuds can lose the level in the case / on a new
        // link, so a level the user chose is set again after connect and
        // whenever transparency becomes the playing mode again.
        viewModelScope.launch {
            buds.combine(_showsConnected) { b, shown -> shown && b.isReady && b.supportsTransparencyGain }
                .distinctUntilChanged().filter { it }.collect {
                session.readTransparencyGain()
                resetTransparencyGainIfNeeded()
            }
        }
        viewModelScope.launch {
            buds.map { it.isReady && it.noiseControl == NoiseControl.TRANSPARENCY }
                .distinctUntilChanged().filter { it }.collect {
                resetTransparencyGainIfNeeded()
            }
        }
    }

    fun start() {
        releaseJob?.cancel()
        link?.start()
    }

    // ---- Widget and Quick Settings tile
    //
    // Their taps start [io.github.ilay33.airrepsstudio.widget.BudsActionService], which connects if needed, runs the
    // action through the same paths as the screens, and lets go of the channel afterwards (so Flycc can use it),
    // unless a screen is open or a live curve plays: the buds keep that one in RAM only, so the link stays then.

    /** A screen of the app is visible (between the activity's onStart and onStop). */
    var uiVisible = false
        set(value) {
            field = value
            if (value) start() else batteryLog.save()
        }

    /** Battery readings of the connected buds, for remaining time and battery health (Overview › Battery). */
    val batteryLog = BatteryLog(app, isDemo, viewModelScope)

    init {
        // Every battery reading while connected; the log drops repeats itself.
        viewModelScope.launch {
            // The battery page shows the history of the profile shown, also offline.
            currentProfile()?.let { batteryLog.use("profile:${it.id}", it.bluetoothName) }
            // Only for the recognised earbuds shown now, so a reading never lands in another profile's history.
            combine(connection, buds, _showsConnected) { c, b, shown -> Triple(shown && c is Connection.Ready, b.battery, b.noiseControl) }
                .collect { (ok, battery, noise) ->
                    val profile = currentProfile()
                    if (!ok || battery == null || profile == null) return@collect
                    batteryLog.use("profile:${profile.id}", profile.bluetoothName)
                    batteryLog.record(battery, noise, single = isHeadphones())
                }
        }
    }
    private var releaseJob: Job? = null

    /** Waits until the buds are connected and known (chip, and the slots on a tested chip); false on timeout. */
    suspend fun awaitReady(timeoutMillis: Long): Boolean = kotlinx.coroutines.withTimeoutOrNull(timeoutMillis) {
        buds.first { it.isReady && (it.chip != null || it.chipUnknown) && (it.chip?.isVerified != true || it.customSlots != null) }
        true
    } ?: false

    /** Waits until no write of the app is in flight. */
    suspend fun awaitIdle(timeoutMillis: Long = 10_000) {
        kotlinx.coroutines.withTimeoutOrNull(timeoutMillis) {
            combine(_pendingNoise, _pendingEQ, _pendingSlot, _isSendingCustom, _pendingOption) { a, b, c, d, e ->
                a == null && b == null && c == null && !d && e == null
            }.first { it }
        }
    }

    /** The next mode of the tile: noise cancelling → transparency → off → noise cancelling (adaptive goes to off). */
    fun nextNoise(current: NoiseControl?): NoiseControl = when (current) {
        NoiseControl.ANC -> NoiseControl.TRANSPARENCY
        NoiseControl.TRANSPARENCY, NoiseControl.ADAPTIVE -> NoiseControl.OFF
        NoiseControl.OFF, null -> NoiseControl.ANC
    }

    /** Switches to the custom EQ [offset] places from the playing one (wraps around). */
    fun stepCustom(offset: Int) {
        val list = _customEQs.value
        if (list.isEmpty()) return
        val current = (choice(buds.value) as? Choice.Custom)?.id
        val i = list.indexOfFirst { it.id == current }
        val next = if (i < 0) (if (offset >= 0) 0 else list.size - 1) else Math.floorMod(i + offset, list.size)
        applyCustom(list[next].id)
    }

    /** After a widget or tile action: frees the channel a little later, if nothing needs it. */
    fun releaseWhenIdle(delayMillis: Long = 15_000) {
        releaseJob?.cancel()
        releaseJob = viewModelScope.launch {
            delay(delayMillis)
            awaitIdle()
            if (!uiVisible && _activeCustomID.value == null) link?.stop()
        }
    }

    fun permissionGranted() {
        link?.retry()
    }

    fun dismissError() {
        _error.value = null
    }

    /** Read-only report for a GitHub issue (chip, firmware, raw answers, log); null when not connected. */
    suspend fun makeDiagnostics(
        functionTest: io.github.ilay33.airrepsstudio.race.device.FunctionTestReport? = null,
    ): io.github.ilay33.airrepsstudio.race.device.Diagnostics? {
        if (!buds.value.isReady) return null
        val platform = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), " +
            "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, studio ${BuildConfig.VERSION_NAME}"
        return runCatching { session.collectDiagnostics(platform) }.onFailure { report(it) }.getOrNull()
            ?.let { d -> hrResultValue?.let { d.copy(hrProbe = it.report) } ?: d }
            ?.let { d -> d.copy(model = cloneModelKey(d.chip)?.let { _cloneModels.value[it] } ?: detectedModel()?.id) }
            ?.copy(functionTest = functionTest)
    }

    /** Result of the HR check: whether the buds answered like BullSuper's HR builds, and what goes into the report. */
    data class HRResult(val isHR: Boolean, val answer: Map<String, String>, val report: Map<String, String>)

    private val _hrResult = MutableStateFlow<HRResult?>(null)
    val hrResult: StateFlow<HRResult?> = _hrResult
    /** Address the HR other-channel auto-fallback already ran for on this link. */
    private var hrAutoTriedFor: String? = null
    private val hrResultValue get() = _hrResult.value

    // Experimental family controls (Huilian/HR/Bluetrum): settings from the read-only
    // probes; writes need an ExperimentalConfirmation for the probed identity.
    private val demoHuilianBuds = DemoHuilianBuds()
    private val demoHrBuds = DemoHrBuds()
    private val demoBluetrumBuds = DemoBluetrumBuds()
    private val _huilianSettings = MutableStateFlow<Huilian.Settings?>(null)
    val huilianSettings: StateFlow<Huilian.Settings?> = _huilianSettings.asStateFlow()
    private val _hrSettings = MutableStateFlow<HRControls.Settings?>(null)
    val hrSettings: StateFlow<HRControls.Settings?> = _hrSettings.asStateFlow()
    private val _bluetrumSettings = MutableStateFlow<BluetrumControls.Settings?>(null)
    val bluetrumSettings: StateFlow<BluetrumControls.Settings?> = _bluetrumSettings.asStateFlow()

    /**
     * HR check on the connected buds (user's tap): the session sends only `AT+CB`. The answer (without
     * serials) is kept for the diagnostics export. Throws with the reason when the channel cannot be opened.
     */
    /** Chip name and SDP cache fit an HR build (nothing sent): the check is offered. */
    fun mightBeHR(chipName: String?): Boolean = HR.mightBeHR(chipName, link?.connectedUuids)

    suspend fun probeHR(autoFallback: Boolean = false): HRResult {
        // Report row kind, never the name (Studio 2.1.4).
        val rowKind = UnknownDevice.pickedRowKind(
            (link?.state?.value as? SppLink.State.Ready)?.name)
        val text = try {
            if (DemoMode.hr) { delay(800); demoHrBuds.answer().entries.joinToString("") { "${it.key}=${it.value}\r\n" } }
            else if (autoFallback) session.probeHrOtherChannel(link?.connectedUuids).raw
            else session.probeHr(link?.connectedUuids).raw
        } catch (e: Exception) {
            _hrResult.value = HRResult(false, emptyMap(), mapOf(
                "AT+CB" to "channel not open: ${e.message ?: e.javaClass.simpleName}",
                "rowKind" to rowKind))
            throw e
        }
        val answer = io.github.ilay33.airrepsstudio.race.protocol.HR.parse(text)
        val result = HRResult(io.github.ilay33.airrepsstudio.race.protocol.HR.isHR(answer), answer,
            answer.ifEmpty { mapOf(
                "AT+CB" to if (text.isBlank()) "no answer" else "no KEY=value lines",
                "rowKind" to rowKind) })
        _hrResult.value = result
        _hrSettings.value = HRControls.parseSettings(buds.value.chip?.name, answer)
        return result
    }

    /** One experimental HR write batch; gate + read-back enforced in the session (demo: simulated buds). */
    suspend fun writeHR(
        confirmation: ExperimentalConfirmation?, specs: List<HRControls.WriteSpec>,
    ): HRControls.Settings {
        val answer = if (DemoMode.hr) {
            val identity = HRControls.knownFamily("AB1562AE_HR", demoHrBuds.answer())
            ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.HR, identity)
            for (spec in specs) {
                if (!HRControls.WriteGuard.check(spec.frame)) throw BudsError.Blocked("HR write allowlist")
                demoHrBuds.handle(spec.frame)
                    ?: throw BudsError.VerificationFailed("HR demo write refused. Stopped.")
                val actual = demoHrBuds.values[spec.readKey]
                if (spec.expected != null && actual != spec.expected) {
                    throw BudsError.VerificationFailed("HR read-back mismatch. Stopped, not retried.")
                }
            }
            demoHrBuds.answer()
        } else {
            session.writeHr(link?.connectedUuids, confirmation, specs)
        }
        val settings = HRControls.parseSettings(buds.value.chip?.name, answer)
        _hrSettings.value = settings
        return settings
    }

    /** One experimental Huilian write; gate + handshake + read-back enforced in the session. */
    suspend fun writeHuilian(
        address: String, confirmation: ExperimentalConfirmation?, spec: Huilian.WriteSpec,
    ): Huilian.Settings {
        val settings = if (DemoMode.huilian && address == DemoHuilian.ADDRESS) {
            ExperimentalGate.requireConfirmed(
                confirmation, ExperimentalFamily.HUILIAN, demoHuilianBuds.settings().identity)
            if (!Huilian.WriteGuard.check(spec.frame)) throw BudsError.Blocked("Huilian write allowlist")
            demoHuilianBuds.handle(spec.frame)
                ?: throw BudsError.VerificationFailed("Huilian demo write refused. Stopped.")
            val after = demoHuilianBuds.settings()
            if (spec.expectedByte != null) {
                val actual = demoHuilianBuds.values[spec.readCmd]
                if (actual != spec.expectedByte) {
                    throw BudsError.VerificationFailed("Huilian read-back mismatch. Stopped, not retried.")
                }
            }
            after
        } else {
            val device = (link ?: throw java.io.IOException("Bluetooth not available"))
                .unknownDeviceEntries().firstOrNull { it.first == address }?.second
            if (device?.connected != true) throw java.io.IOException("Device not connected")
            session.writeHuilian(address, device.uuids, confirmation, spec)
        }
        _huilianSettings.value = settings
        return settings
    }

    /**
     * Save own sound on Huilian earbuds; gate + verify in session.
     * [buildOnOriginal] (Studio 2.7.0) is on by default: the curve is
     * added to the maker's factory sound. Result says whether the
     * saved file could be checked back (Studio 2.6.0 unchecked case).
     */
    suspend fun saveHuilianEq(
        address: String, confirmation: ExperimentalConfirmation?,
        curve: List<PEQBand>, preGainDb: Double = 0.0,
        buildOnOriginal: Boolean = true,
    ): BudsSession.HuilianSaveResult {
        val result = if (DemoMode.huilian && address == DemoHuilian.ADDRESS) {
            ExperimentalGate.requireConfirmed(
                confirmation, ExperimentalFamily.HUILIAN, demoHuilianBuds.settings().identity)
            BudsSession.HuilianSaveResult(demoHuilianBuds.settings(),
                checked = true, builtOnOriginal = buildOnOriginal)
        } else {
            val device = (link ?: throw java.io.IOException("Bluetooth not available"))
                .unknownDeviceEntries().firstOrNull { it.first == address }?.second
            if (device?.connected != true) throw java.io.IOException("Device not connected")
            session.saveHuilianEq(address, device.uuids, confirmation, curve, preGainDb,
                buildOnOriginal)
        }
        _huilianSettings.value = result.settings
        return result
    }

    /** One experimental Bluetrum write (ANC/EQ/AEC frame); gate + ACK enforced in the session. */
    suspend fun writeBluetrum(
        address: String, confirmation: ExperimentalConfirmation?, frame: ByteArray,
    ): BluetrumControls.Settings {
        val settings = if (isDemo) {
            ExperimentalGate.requireConfirmed(
                confirmation, ExperimentalFamily.BLUETRUM, demoBluetrumBuds.settings().identity)
            if (!BluetrumControls.WriteGuard.check(frame)) throw BudsError.Blocked("Bluetrum write allowlist")
            demoBluetrumBuds.handle(frame)
                ?: throw BudsError.VerificationFailed("Bluetrum demo write refused. Stopped.")
            demoBluetrumBuds.settings()
        } else {
            session.writeBluetrum(address, confirmation, frame)
        }
        _bluetrumSettings.value = settings
        return settings
    }

    /**
     * Report for earbuds without RACE (read only): the paired audio devices with their cached SDP UUIDs and class.
     * Null in demo mode or without Bluetooth access.
     */
    /** Devices an issue was already opened for (`UnknownDevicesReport.reportKeys`), so the report isn't sent twice. */
    fun reportedUnknown(): Set<String> = ui.getStringSet("reportedUnknownEarbuds", emptySet()) ?: emptySet()

    fun markUnknownReported(keys: List<String>) {
        ui.edit { putStringSet("reportedUnknownEarbuds", reportedUnknown() + keys) }
    }

    fun makeUnknownDevicesReport(earbuds: String, clone: String? = null): io.github.ilay33.airrepsstudio.race.device.Diagnostics? {
        if (link == null && !DemoMode.huilian) return null
        val platform = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), " +
            "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, studio ${BuildConfig.VERSION_NAME}"
        val entries = unknownDeviceEntries()
        val report = io.github.ilay33.airrepsstudio.race.device.UnknownDevicesReport(
            methods = buildList {
                add("bonded")
                if (entries.any { probeKinds[it.first] == "huilian" }) add("huilian-read")
                if (entries.any { probeKinds[it.first] == "bluetrum" }) add("bluetrum-read")
                if (entries.any { probeKinds[it.first] == "bes" }) add("bes-read")
            },
            devices = entries.map { (address, d) ->
                val withProbe = probeResults[address]?.let { d.copy(probe = it, probeKind = probeKinds[address]) } ?: d
                when {
                    probeKinds[address] == "bes" && withProbe.probe != null -> withProbe.copy(guess = "bes")
                    probeKinds[address] == "bluetrum" && withProbe.probe != null -> withProbe.copy(guess = "xiaobai")
                    else -> withProbe
                }
            },
            earbuds = earbuds.trim().ifEmpty { null },
            clone = clone,
        )
        return io.github.ilay33.airrepsstudio.race.device.Diagnostics.forUnknownDevices(report, java.time.Instant.now(), platform)
            .copy(model = when {
                entries.any { it.second.guess == "huilian" } -> _cloneModels.value["huilian"]
                entries.any { it.second.guess == "xiaobai" } -> "jenny-pro3-se"
                else -> null
            })
    }

    /** Paired audio devices for the report dialog, with their address (memory only, never in the report). */
    fun unknownDeviceEntries(): List<Pair<String, io.github.ilay33.airrepsstudio.race.device.UnknownDevice>> =
        (if (DemoMode.huilian) listOf(DemoHuilian.ADDRESS to DemoHuilian.device) else emptyList()) +
            link?.unknownDeviceEntries().orEmpty()

    /** Results of a read test (Huilian or BES) by device address; memory only, merged into the report as `probe`. */
    private val probeResults = mutableMapOf<String, Map<String, String>>()

    /** Which family ran last per address (`huilian`/`bes`/`bluetrum`): probeResults holds only that run's answers. */
    private val probeKinds = mutableMapOf<String, String>()

    /**
     * Runs the harmless Huilian read test on one connected device (user's tap, serialized by [session]) and keeps
     * the answers for the report. Returns them readable for the dialog, or throws with the reason.
     */
    suspend fun probeHuilian(address: String): List<SppLink.ProbeAnswer> {
        // Report row kind, never the name (Studio 2.1.4).
        val rowKind = UnknownDevice.pickedRowKind(
            link?.unknownDeviceEntries()?.firstOrNull { it.first == address }?.second?.name)
        val answers = try {
            if (DemoMode.huilian && address == DemoHuilian.ADDRESS) DemoHuilian.probe()
            else {
                val device = (link ?: throw java.io.IOException("Bluetooth not available"))
                    .unknownDeviceEntries().firstOrNull { it.first == address }?.second
                if (device?.connected != true) throw java.io.IOException("Device not connected")
                val ids = device.uuids
                if (!Huilian.looksLikeHuilian(ids)) throw BudsError.Blocked("Huilian service identifiers not confirmed")
                session.probeHuilian(address, ids).map { SppLink.ProbeAnswer(it.cmd, it.label, it.raw, it.payload) }
            }
        } catch (e: Exception) {
            probeResults[address] = mapOf(
                "SPP" to "could not connect: ${e.message ?: e.javaClass.simpleName}",
                "rowKind" to rowKind)
            throw e
        }
        probeResults[address] = answers.associate { a ->
            "C0 %02X %s".format(a.cmd, a.label) to (a.raw?.joinToString(" ") { "%02X".format(it) } ?: "no answer")
        }
        probeKinds[address] = "huilian"
        _huilianSettings.value = Huilian.parseSettings(answers.associate { it.cmd to it.payload })
        return answers
    }

    /**
     * Best-effort BES2600 read test (issue #13) over BLE GATT on one connected device (user's tap, see [SppLink.probeBes])
     * and keeps the answers for the report. Returns the result for the dialog, or throws with the reason.
     */
    suspend fun probeBes(address: String): io.github.ilay33.airrepsstudio.bt.BesGatt.Result {
        val link = link ?: throw java.io.IOException("Bluetooth not available")
        val result = try {
            link.probeBes(address)
        } catch (e: Exception) {
            probeResults[address] = mapOf("GATT" to "could not connect: ${e.message ?: e.javaClass.simpleName}")
            probeKinds[address] = "bes"
            throw e
        }
        probeResults[address] = result.answers.associate { a ->
            val frameHex = a.read.frame.joinToString(" ") { "%02X".format(it) }
            "${a.read.label} [$frameHex]" to (a.raw?.joinToString(" ") { "%02X".format(it) } ?: "no answer")
        }
        probeKinds[address] = "bes"
        return result
    }

    /**
     * Runs the harmless Bluetrum read test (Pro 3 SE / XiaoBai, issue #11) over classic SPP on one connected device
     * (user's tap, see [SppLink.probeBluetrum]) and keeps the answers for the report. The FOT/OTA magic is never sent.
     * Returns the answers readable for the dialog, or throws with the reason.
     */
    suspend fun probeBluetrum(address: String): List<SppLink.BluetrumAnswer> {
        val answers = try {
            if (isDemo) {
                Bluetrum.probeReads.map { (frame, label) ->
                    SppLink.BluetrumAnswer(String(frame, Charsets.US_ASCII), label,
                        demoBluetrumBuds.handle(frame))
                }
            } else {
                val device = (link ?: throw java.io.IOException("Bluetooth not available"))
                    .unknownDeviceEntries().firstOrNull { it.first == address }?.second
                if (device?.connected != true) throw java.io.IOException("Device not connected")
                session.probeBluetrum(address).map { SppLink.BluetrumAnswer(it.query, it.label, it.raw) }
            }
        } catch (e: Exception) {
            probeResults[address] = mapOf("SPP" to "could not connect: ${e.message ?: e.javaClass.simpleName}")
            probeKinds[address] = "bluetrum"
            throw e
        }
        probeResults[address] = answers.associate { a ->
            "${a.query} ${a.label}" to (a.raw?.joinToString(" ") { "%02X".format(it) } ?: "no answer")
        }
        probeKinds[address] = "bluetrum"
        fun raw(label: String) = answers.firstOrNull { it.label == label }?.raw
        _bluetrumSettings.value = BluetrumControls.parseSettings(
            raw("EQ"), raw("Noise control"), raw("Dynamic range (DRC)"), raw("Call mic / AEC"))
        return answers
    }

    /** Still no RACE buds some seconds after the search began: the UI offers the report for unknown earbuds. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val offersUnknownReport: StateFlow<Boolean> = connection
        .map { DemoMode.huilian || it == Connection.Searching || it is Connection.Reconnecting }
        .distinctUntilChanged()
        .transformLatest { searching ->
            if (searching) {
                delay(8_000)
                emit(true)
            } else emit(false)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun refresh() {
        viewModelScope.launch { runCatching { session.refresh() }.onFailure { report(it) } }
    }

    private var resumeRefreshJob: kotlinx.coroutines.Job? = null
    /** Studio v1.17.2: re-read settings when returning to the app (CA may change elsewhere). */
    fun onForeground() {
        resumeRefreshJob?.cancel()
        if (!buds.value.isReady) return
        resumeRefreshJob = viewModelScope.launch {
            runCatching { session.readSettings() }
        }
    }
    fun onBackground() { resumeRefreshJob?.cancel(); resumeRefreshJob = null }

    fun setNoise(value: NoiseControl) {
        if (_pendingNoise.value != null || value == buds.value.noiseControl) return
        _pendingNoise.value = value
        viewModelScope.launch {
            try {
                session.setNoiseControl(value)
                _error.value = null
            } catch (e: Exception) {
                report(e)
            } finally {
                _pendingNoise.value = null
            }
        }
    }

    fun setEQ(value: EQPreset) {
        val s = buds.value
        // Same preset again only when the hearing compensation has to be added or removed.
        if (_pendingEQ.value != null || (value == s.eqPreset && (s.customEQ != null) == hearingBands().isNotEmpty() &&
                _activeCustomID.value == null && activeSlot(s) == null)) return
        _pendingEQ.value = value
        viewModelScope.launch {
            try {
                // A custom curve still on its way would land after the preset and override it: drop the queued one
                // and let the one in flight finish first.
                queuedCurve = null
                sendJob?.join()
                session.setEQPreset(value)
                setActive(null)
                _error.value = null
                sendCompensatedPreset(value)
            } catch (e: Exception) {
                report(e)
            } finally {
                _pendingEQ.value = null
            }
        }
    }

    // ---- Custom EQ

    /** The shown profile's EQs and tuning ("none": nothing is kept before the first earbuds were added). */
    private var store = CustomEQStore(app, isDemo, _currentProfileID.value ?: "none")
    private val _customEQs = MutableStateFlow(store.load())
    val customEQs: StateFlow<List<CustomEQ>> = _customEQs.asStateFlow()

    /** The user's choice: a custom curve (null = Flycc preset). Re-sent on every connect (the buds keep it in RAM only). */
    private val _activeCustomID = MutableStateFlow(store.activeID?.takeIf { id -> _customEQs.value.any { it.id == id } })
    val activeCustomID: StateFlow<String?> = _activeCustomID.asStateFlow()
    private val _isSendingCustom = MutableStateFlow(false)
    val isSendingCustom: StateFlow<Boolean> = _isSendingCustom.asStateFlow()
    private var queuedCurve: Pair<CustomEQ, Double>? = null
    /** "Find my sound" plays its variants live; sent again when audio starts, instead of the active EQ. */
    private var preview: Pair<CustomEQ, Double>? = null
    private var sendJob: Job? = null

    fun customEQ(id: String): CustomEQ? = _customEQs.value.firstOrNull { it.id == id }

    private fun setList(list: List<CustomEQ>) {
        _customEQs.value = list
        store.save(list)
    }

    private fun setActive(id: String?) {
        if (id == null) store.activeOverSelection = null
        // Chosen for earbuds that are not connected: it plays as soon as they connect.
        else if (!_showsConnected.value) store.activeOverSelection = null
        else if (id != _activeCustomID.value) store.activeOverSelection = buds.value.eqSelection
        _activeCustomID.value = id
        store.activeID = id
    }

    /**
     * The buds still play what this app chose last. The live curve lies over the preset or slot they reported when it
     * was chosen; when they report another one now, another device or app chose an EQ meanwhile and the active custom
     * EQ is let go instead of sent over it (two FlyEQs would otherwise take turns overriding each other).
     */
    private fun keepActiveCustom(): Boolean {
        if (_activeCustomID.value == null) return false
        val then = store.activeOverSelection ?: return true
        val now = buds.value.eqSelection ?: return true
        if (then == now) return true
        setActive(null)
        return false
    }

    /** Makes a custom curve the active EQ and sends it. */
    fun applyCustom(id: String) {
        val eq = customEQ(id) ?: return
        if (_pendingEQ.value != null) return
        val state = budsState(eq, buds.value)
        if (state is BudsSlotState.Saved && canUseSlots(buds.value)) {
            // Stored on the buds (with the current hearing compensation): just switch there, nothing is written. An
            // outdated slot is sent live instead, so what plays is always current.
            selectSlot(state.slot)
            return
        }
        setActive(id)
        send(eq)
    }

    /** Stores an edited curve; sends it right away when it is the active one (coalesced while dragging). */
    fun updateCustom(eq: CustomEQ) {
        val clean = eq.sanitized
        if (untouchedNewCustom?.id == clean.id && clean != untouchedNewCustom)
            untouchedNewCustom = null
        val list = _customEQs.value
        val i = list.indexOfFirst { it.id == clean.id }.takeIf { it >= 0 } ?: return
        setList(list.toMutableList().also { it[i] = clean })
        // Also when it plays from its slot: edits are heard live (the slot is updated with the buds button).
        if (_activeCustomID.value == clean.id || (_activeCustomID.value == null && choice(buds.value) == Choice.Custom(clean.id))) {
            setActive(clean.id)
            send(clean)
        }
    }

    /** Room for one more own EQ; otherwise says why not (the one limit for every way of adding one). */
    fun canAddEQ(): Boolean = _customEQs.value.size < MAX_EQS

    private fun checkRoom(): Boolean {
        if (!hasProfile()) {
            _error.value = getApplication<Application>().getString(R.string.profile_connect_first)
            return false
        }
        if (canAddEQ()) return true
        _error.value = getApplication<Application>().getString(R.string.import_full, MAX_EQS)
        return false
    }

    /**
     * The factory tuning that plays now, the starting point of a new EQ: the base of the EQ playing (live or from its
     * slot), else the preset the buds report. Null (flat) when it plays without a base, or on chips whose factory
     * tunings the app cannot read, where a base could not be sent anyway.
     */
    fun currentBase(): EQPreset? {
        val s = buds.value
        if (s.chip != null && !s.allowsCustomEQ) return null
        return when (val c = choice(s)) {
            is Choice.Preset -> c.preset
            is Choice.Custom -> customEQ(c.id)?.base
            is Choice.Slot -> null // another app's curve, the factory tuning already inside
            null -> EQPreset.SL_EQ
        }
    }

    /**
     * FlyEQ 0.9.24: a brand-new EQ the user never touched disappears again
     * when its editor is left, instead of piling up flat "My EQ" copies.
     * Any edit (curve, base, mode, rename, described change) keeps it.
     */
    private var untouchedNewCustom: CustomEQ? = null

    /** A new flat EQ on top of what plays now (also when an EQ plays from its slot). */
    fun newCustom(): String? {
        if (!checkRoom()) return null
        val c = getApplication<Application>()
        var n = _customEQs.value.size + 1
        while (_customEQs.value.any { it.name == c.getString(R.string.my_eq, n) }) n++
        val eq = CustomEQ.new(c.getString(R.string.my_eq, n), currentBase())
        setList(_customEQs.value + eq)
        untouchedNewCustom = eq
        return eq.id
    }

    /** Leaving the editor of a still-untouched new EQ removes it again. */
    fun discardUntouchedNewCustom(id: String) {
        val snapshot = untouchedNewCustom ?: return
        if (snapshot.id != id) return
        untouchedNewCustom = null
        if (customEQ(id) == snapshot) deleteCustom(id, undoable = false)
    }

    fun renameCustom(id: String, name: String) {
        if (untouchedNewCustom?.id == id) untouchedNewCustom = null
        val trimmed = name.take(MAX_NAME_LENGTH)
        setList(_customEQs.value.map { if (it.id == id) it.copy(name = trimmed) else it })
    }

    // Shared presets (step 5): received by link, QR code or file, shown for confirmation before anything is stored.

    /** A preset waiting for confirmation (import sheet). */
    private val _incomingPreset = MutableStateFlow<SharedPreset?>(null)
    val incomingPreset: StateFlow<SharedPreset?> = _incomingPreset.asStateFlow()
    /** What an EQ text import left out or changed, shown in the preview. */
    private val _incomingNote = MutableStateFlow<String?>(null)
    val incomingNote: StateFlow<String?> = _incomingNote.asStateFlow()
    private fun offer(p: SharedPreset?, note: String? = null) {
        if (p != null && !hasProfile()) {
            _error.value = getApplication<Application>().getString(R.string.profile_connect_first)
            return
        }
        _incomingNote.value = note; _incomingPreset.value = p
    }

    /** A collection of EQs from another device, waiting for confirmation. */
    data class IncomingLibrary(
        val library: PresetLibrary, val warn: Boolean, val existing: Int,
        /** The other device's Personal Tuning, when it can come along (own transfer, differs from the one here). */
        val tuning: PresetLibrary.Tuning? = null,
        /** This device has a Personal Tuning of its own, which taking the other one replaces. */
        val replacesTuning: Boolean = false,
    ) {
        val count get() = library.presets.size
        val new get() = count - existing
        val canAdd get() = new > 0 || tuning != null
        /** The tuning needs its own button: it would replace this device's, or the collection did not come as a transfer. */
        val tuningOnRequest get() = replacesTuning || warn
        /** Tuning the main button takes along. */
        val confirmTuning get() = if (tuningOnRequest && new > 0) null else tuning
    }
    private val _incomingLibrary = MutableStateFlow<IncomingLibrary?>(null)
    val incomingLibrary: StateFlow<IncomingLibrary?> = _incomingLibrary.asStateFlow()
    fun dismissIncoming() { offer(null); _incomingLibrary.value = null }

    /** A preset from the gallery: the same import preview as a link or file. */
    fun showIncoming(preset: SharedPreset) { offer(preset) }

    private val ui = app.getSharedPreferences("ui", 0)

    // ---- Nod correction values kept by the app (Studio v2.4.1-v2.4.5)
    // A firmware update resets the correction saved in the earbuds, so
    // the app keeps the last applied/saved values and sends them back
    // when finished v1.9.0 (or Test 1) connects; with nothing stored
    // the Studio starting values go back instead, even if this app
    // never saw these earbuds before. The user then saves again in
    // the earbuds (hint in the Lab panel). An explicitly stored OFF
    // is respected and nothing is sent.
    private val _nodSaveAgainHint = MutableStateFlow(false)
    val nodSaveAgainHint: StateFlow<Boolean> = _nodSaveAgainHint.asStateFlow()

    /** Values this app last applied/saved, or null if it never did. */
    fun storedNod(): NodCorrection.Setting? =
        if (!ui.getBoolean("nodStored", false)) null else NodCorrection.Setting(
            upright = ui.getBoolean("nodUpright", false),
            left = ui.getInt("nodLeft", NodCorrection.DEFAULT.left),
            right = ui.getInt("nodRight", NodCorrection.DEFAULT.right),
        )

    fun storeNod(setting: NodCorrection.Setting) {
        ui.edit {
            putBoolean("nodStored", true)
            putBoolean("nodUpright", setting.upright)
            putInt("nodLeft", setting.left)
            putInt("nodRight", setting.right)
        }
        _nodSaveAgainHint.value = false
    }

    private suspend fun resendStoredNod() {
        val stored = storedNod()
        val wanted = stored ?: NodCorrection.DEFAULT
        if (NodCorrection.isOff(wanted)) return
        runCatching {
            val now = session.nodState()
            val own = now.savedOwn
            val other = now.savedOther
            val savedBoth = own != null && own.any && own.same &&
                other != null && other.any && other.same
            if (savedBoth && stored == null) {
                // The earbuds already hold their own saved correction
                // and this app never saw them: adopt it, never clobber.
                storeNod(now.setting)
                return@runCatching
            }
            if (savedBoth && now.setting == wanted) return@runCatching
            if (now.setting != wanted) {
                session.setNod(
                    upright = wanted.upright, left = wanted.left, right = wanted.right)
            }
            storeNod(wanted)
            _nodSaveAgainHint.value = true
        }
    }

    init {
        // Once per connection to the v1.9 family, after the earbuds are
        // recognised and shown (the session refuses writes otherwise).
        viewModelScope.launch {
            buds.combine(_showsConnected) { b, shown ->
                if (shown && canWrite(b) && TestBuilds.savesNods(b.chip?.firmware)) {
                    b.chip?.firmware
                } else null
            }.distinctUntilChanged().filter { it != null }.collect {
                resendStoredNod()
            }
        }
    }

    /**
     * The model the user picked from the community table ([CloneModels]) or [CloneModels.UNKNOWN], per key: the chip
     * family (e.g. "AB1562AE") or the detection guess ("huilian"). Goes into the diagnostics report; on a model marked
     * `liveEQ` it also unlocks the live custom EQ.
     */
    private val _cloneModels = MutableStateFlow(loadCloneModels())

    /**
     * The model choices of the profile shown (`cloneModel.<chip>@<profile>`): earbuds with the same chip can be
     * different models. Huilian buds (the unknown-earbuds report) have no profile and keep one choice.
     */
    private fun loadCloneModels(): Map<String, String> {
        val suffix = _currentProfileID.value?.let { "@$it" }
        return ui.all.mapNotNull { (k, v) ->
            if (!k.startsWith("cloneModel.") || v !is String) return@mapNotNull null
            val key = k.removePrefix("cloneModel.")
            when {
                key == "huilian" -> key to v
                suffix == null -> if ('@' in key) null else key to v
                key.endsWith(suffix) -> key.removeSuffix(suffix) to v
                else -> null
            }
        }.toMap()
    }
    val cloneModels: StateFlow<Map<String, String>> = _cloneModels.asStateFlow()
    /**
     * The model the user picked in the community table ([CloneModels] id), for the chip connected now or, offline, the
     * only one ever picked.
     */
    fun myModel(): String? {
        val picked = _cloneModels.value
        val shown = _showsConnected.value
        val chip = if (shown) buds.value.chip?.name else currentProfile()?.chip ?: buds.value.chip?.name
        cloneModelKey(chip)?.let { key ->
            picked[key]?.takeIf { CloneModels.model(it) != null }?.let { return it }
            // Offline, what the profile's earbuds gave away last time (the connected ones may be others).
            (if (shown) detectedModel()?.id else currentProfile()?.detectedModel)?.let { return it }
            // A chip only one model uses needs no question.
            return CloneModels.candidates(chip).singleOrNull()?.id
        }
        return picked.values.filter { CloneModels.model(it) != null }.toSet().singleOrNull()
    }

    /**
     * Where a shared EQ is made: the picked model's name, else the chip (never the Bluetooth name, which often holds the
     * owner's name), and the fingerprint of the factory tuning it builds on. Null before the buds were read.
     */
    /**
     * The model the buds give away themselves (Flycc's project id, the firmware's project number), null unless exactly one
     * of the chip's models fits.
     */
    fun detectedModel(): CloneModel? = buds.value.let {
        // After link loss the live chip is cleared; the last-known snapshot
        // (chip + firmware only) still names the earbuds for a report.
        val chip = it.chip ?: it.lastKnownChip
        CloneModels.detect(chip?.name, chip?.firmware, if (it.chip != null) it.deviceInfo else null)
    }

    /** Over-ear headphones (a "Max" model picked in the table): one battery, no case lid. */
    fun isHeadphones(): Boolean = CloneModels.model(myModel())?.headphones == true

    /**
     * Which models to ask about where the model matters (sharing, the gallery's "My earbuds"): only while the user has not
     * answered for this chip and the chip fits more than one model.
     */
    fun modelQuestion(): Pair<String, List<CloneModel>>? {
        val chip = buds.value.chip?.name
        if (!buds.value.isReady) return null
        val key = cloneModelKey(chip) ?: return null
        val candidates = CloneModels.candidates(chip)
        return if (candidates.size > 1 && detectedModel() == null && _cloneModels.value[key].isNullOrEmpty()) key to candidates else null
    }

    fun presetOrigin(base: EQPreset?): SharedPreset.Origin? {
        val m = CloneModels.model(myModel())
        val device = m?.name ?: cloneModelKey(buds.value.chip?.name) ?: return null
        return SharedPreset.Origin(device, base?.let { _stockCurves.value[it]?.fingerprint }, m?.id)
    }

    init {
        // Declared after `_cloneModels`, which it reads. The session asks whether the picked model has its live EQ
        // confirmed (Max V3 TB): follow chip, what the buds give away about their model, and choice.
        viewModelScope.launch {
            val identity = buds.map { Triple(it.chip?.name, it.chip?.firmware, it.deviceInfo?.getOrNull(1)) }.distinctUntilChanged()
            kotlinx.coroutines.flow.combine(identity, _cloneModels) { _, _ ->
                modelHasLiveEQ()
            }.distinctUntilChanged().collect { session.setLiveEQUnlocked(it) }
        }
    }

    fun chooseCloneModel(key: String, id: String) {
        _cloneModels.value = _cloneModels.value + (key to id)
        val profile = _currentProfileID.value
        ui.edit { putString(if (key == "huilian" || profile == null) "cloneModel.$key" else "cloneModel.$key@$profile", id) }
    }
    private val _shareAuthor = MutableStateFlow(ui.getString("shareAuthor", "") ?: "")
    val shareAuthor: StateFlow<String> = _shareAuthor.asStateFlow()
    fun setShareAuthor(a: String) {
        _shareAuthor.value = a.take(SharedPreset.MAX_NAME_LENGTH)
        ui.edit { putString("shareAuthor", _shareAuthor.value) }
    }

    fun setTheme(id: String, theme: Int) {
        setList(_customEQs.value.map { if (it.id == id) it.copy(theme = theme) else it })
    }

    /**
     * A `studio://preset` or `studio://library` link. Only parses and validates; nothing is stored or sent yet.
     * `transfer`: opened from "Transfer to another device"; a collection that arrives any other way comes with a warning.
     */
    fun openLink(link: String, transfer: Boolean = false) = receive(transfer) {
        if (!transfer && link.contains("#eq=2.", ignoreCase = true)) {
            importEQText(link); return@receive
        }
        if (PresetLibrary.isLibraryLink(link)) return@receive receive(PresetLibrary.fromLink(link), transfer)
        if (transfer) throw PresetError.NotAPreset
        offer(SharedPreset.fromLink(link))
    }

    /**
     * A `.studio` or `.flyeqlib` file (content of at most 512 KB), or a text file with Equalizer APO / AutoEQ filters
     * ([name]: the file name without extension, the EQ's name then).
     */
    fun openFile(data: ByteArray, transfer: Boolean = false, name: String? = null) = receive(transfer) {
        val single = runCatching { SharedPreset.fromFileData(data) }
        if (single.isSuccess && !transfer) { offer(single.getOrThrow()); return@receive }
        val library = runCatching { PresetLibrary.fromFileData(data) }
        if (library.isSuccess) return@receive receive(library.getOrThrow(), transfer)
        if (!transfer) {
            val text = String(data, Charsets.UTF_8)
            if (runCatching { EQTextImport.parse(text) }.isSuccess) { importEQText(text, name); return@receive }
        }
        throw if (transfer) PresetError.NotAPreset else single.exceptionOrNull()!!
    }

    /**
     * Equalizer APO / AutoEQ / Squiglink filters or an AirReps Studio code, as text (pasted or from a file). Like every
     * import it only fills the preview; nothing is stored or sent before the user confirms.
     */
    fun importEQText(text: String?, name: String? = null) {
        val c = getApplication<Application>()
        if (text.isNullOrBlank()) { _error.value = c.getString(R.string.eq_text_empty); return }
        try {
            val r = EQTextImport.parse(text, name)
            val parts = mutableListOf(c.getString(if (r.source == EQTextImport.Source.AIRREPS_CODE) R.string.eq_text_from_code else R.string.eq_text_from_filters))
            if (r.dropped > 0) parts += c.resources.getQuantityString(R.plurals.eq_text_dropped, r.dropped, r.dropped)
            if (r.unsupported > 0) parts += c.resources.getQuantityString(R.plurals.eq_text_unsupported, r.unsupported, r.unsupported)
            if (r.switchedOff > 0) parts += c.resources.getQuantityString(R.plurals.eq_text_off, r.switchedOff, r.switchedOff)
            if (r.preamp != null) parts += c.getString(R.string.eq_text_preamp)
            offer(r.preset, parts.joinToString(" "))
        } catch (f: EQTextImport.Failure) {
            _error.value = c.getString(when (f.id) {
                "graphicEQ" -> R.string.eq_text_graphic
                "onlyUnsupported" -> R.string.eq_text_unsupported_only
                "brokenCode" -> R.string.eq_text_broken_code
                "tooLong" -> R.string.eq_text_too_long
                else -> R.string.eq_text_nothing
            })
        }
    }

    fun reportImportError(message: String) { _error.value = message }

    private fun receive(transfer: Boolean, block: () -> Unit) {
        try {
            block()
        } catch (e: PresetError) {
            _error.value = if (transfer && e is PresetError.NotAPreset) getApplication<Application>().getString(R.string.import_not_transfer)
            else presetMessage(e)
        }
    }

    private fun receive(library: PresetLibrary, transfer: Boolean) {
        if (!hasProfile()) {
            _error.value = getApplication<Application>().getString(R.string.profile_connect_first)
            return
        }
        // Personal Tuning when it differs from the one here. Outside "Transfer to another device" (a collection that came
        // the preset way) it is only ever taken with its own button, never by default.
        val tuning = library.tuning?.takeIf { it != _hearing.value?.transferTuning() }
        _incomingLibrary.value = IncomingLibrary(library, warn = !transfer, existing = library.presets.count(::hasEQ),
            tuning = tuning, replacesTuning = tuning != null && _hearing.value != null)
    }

    fun presetMessage(e: PresetError): String {
        val c = getApplication<Application>()
        return when (e) {
            PresetError.NotAPreset -> c.getString(R.string.import_not_preset)
            PresetError.Checksum -> c.getString(R.string.import_checksum)
            is PresetError.UnsupportedVersion -> c.getString(R.string.import_newer, e.version)
            is PresetError.Invalid -> c.getString(R.string.import_invalid, e.why)
        }
    }

    /**
     * All own EQs for another device, with this device's Personal Tuning (the same person: the other device should
     * sound the same, and slots saved with it baked in are recognised there); null without any EQ.
     */
    fun libraryForTransfer(): PresetLibrary? = _customEQs.value.takeIf { it.isNotEmpty() }
        ?.let { list -> PresetLibrary(list.take(PresetLibrary.MAX_COUNT).map { it.shared(null) }, _hearing.value?.transferTuning()) }

    /** An EQ with this name and curve is already in the app. */
    private fun hasEQ(p: SharedPreset): Boolean {
        val eq = CustomEQ.from(p)
        return _customEQs.value.any { it.name == eq.name && it.bands == eq.bands && it.base == eq.base && it.mode == eq.mode }
    }

    private fun uniqueName(name: String): String {
        var n = name
        var i = 2
        while (_customEQs.value.any { it.name == n }) n = "$name ${i++}"
        return n
    }

    /** Stores a confirmed preset as a new custom EQ (name made unique). */
    fun importPreset(p: SharedPreset): String? {
        offer(null)
        if (!checkRoom()) return null
        val eq = CustomEQ.from(p).let { it.copy(name = uniqueName(it.name)) }
        setList(_customEQs.value + eq)
        viewModelScope.launch { matchSlotsByCurve() }
        return eq.id
    }

    /**
     * Adds the EQs that are not in the app yet, and with [tuning] the other device's Personal Tuning. Nothing is
     * written to the buds: EQs already there are recognised (also those saved with that tuning baked in).
     */
    fun importLibrary(library: PresetLibrary, tuning: PresetLibrary.Tuning? = null) {
        _incomingLibrary.value = null
        if (!hasProfile()) return
        val before = _hearing.value
        if (tuning != null) setHearing(HearingCompensation.fromTransfer(tuning))
        val added = mutableListOf<String>()
        for (p in library.presets) {
            if (hasEQ(p) || !canAddEQ()) continue
            val eq = CustomEQ.from(p).let { it.copy(name = uniqueName(it.name)) }
            setList(_customEQs.value + eq)
            added += eq.id
        }
        if (added.isEmpty() && tuning == null) return
        viewModelScope.launch { matchSlotsByCurve() }
        val c = getApplication<Application>()
        offerUndo(when {
            added.isEmpty() -> c.getString(R.string.tuning_taken)
            tuning != null -> c.getString(R.string.import_added_with_tuning, added.size)
            else -> c.resources.getQuantityString(R.plurals.import_added, added.size, added.size)
        }) {
            if (_activeCustomID.value in added) setActive(null)
            setList(_customEQs.value.filter { it.id !in added })
            if (tuning != null) setHearing(before)
        }
    }

    fun duplicateCustom(id: String) {
        val eq = customEQ(id) ?: return
        if (!checkRoom()) return
        val copy = CustomEQ(name = getApplication<Application>().getString(R.string.eq_copy, eq.name), bands = eq.bands,
            mode = eq.mode, tone = eq.tone, base = eq.base, theme = eq.theme)
        // FlyEQ: the copy lands directly below the original, not at the end of the list.
        val list = _customEQs.value
        val at = list.indexOfFirst { it.id == id }
        setList(if (at < 0) list + copy else list.toMutableList().apply { add(at + 1, copy) })
    }

    /** Deletes a curve; undoable for a while. If it was playing, the buds go back to its factory tuning. */
    // ---- Hearing test

    /** The factory tuning the hearing test plays through: what plays now, without the user's own changes. */
    fun hearingTestBase(): EQPreset = when (val c = choice(buds.value)) {
        is Choice.Preset -> c.preset
        is Choice.Custom -> customEQ(c.id)?.base ?: EQPreset.SL_EQ
        else -> buds.value.eqPreset ?: EQPreset.SL_EQ
    }

    /**
     * The hearing test plays the factory tuning [preset] live (`0x0E03`), without the compensation. No preset switch
     * on the buds: switching while their audio stream starts hung the firmware (AB1571AM, Mac and Android,
     * 2026-12-06). Falls back to the preset switch when the factory curve is unknown.
     */
    /** The live curve the hearing test laid over the buds, to restore it after a slot write. */
    private var hearingCurve: CustomEQ? = null

    fun playForHearingTest(preset: EQPreset) {
        if (_stockCurves.value[preset] == null) { setEQ(preset); return }
        val eq = CustomEQ(name = "", bands = emptyList(), mode = EQMode.GRAPHIC, base = preset)
        hearingCurve = eq
        sendWhenSlotFree(eq, 0.0)
    }

    /** Hearing test / Find my sound wait for a running slot write instead of racing it. */
    private fun sendWhenSlotFree(eq: CustomEQ, trim: Double) {
        if (_pendingSlot.value == null) { send(eq, trim); return }
        viewModelScope.launch {
            while (_pendingSlot.value != null) delay(100)
            if (preview?.first == eq || hearingCurve == eq) send(eq, trim)
        }
    }

    // ---- Find my sound

    /**
     * Plays a "Find my sound" setting (bass, vocals, treble, [SoundAxes]) on the factory tuning [base] live, with the hearing compensation on
     * top, [trim] dB quieter (A/B level matching). Stays the live curve until [endPreview], also when audio starts.
     */
    fun previewSound(tone: List<Double>, base: EQPreset, trim: Double = 0.0) {
        val eq = CustomEQ(name = "", bands = SoundAxes.bands(tone), mode = EQMode.GRAPHIC, base = base)
        preview = eq to trim
        sendWhenSlotFree(eq, trim)
    }

    /**
     * Result page of a found EQ: plays the EQ [id] or its factory tuning, both at the level of the quieter one.
     * `null` ends the comparison and plays the EQ as usual.
     */
    fun compareFound(id: String, factory: Boolean?) {
        val eq = customEQ(id) ?: return
        if (factory == null) { endPreview(); applyCustom(id); return }
        val flat = CustomEQ(name = "", bands = ToneEQ.bands(listOf(0.0, 0.0, 0.0)), mode = EQMode.BASIC, base = eq.base)
        val trims = PreferenceSearch.levelTrims(AirohaPEQ.responseDB(eq.bands, PEQFit.grid), AirohaPEQ.responseDB(flat.bands, PEQFit.grid))
        val next = if (factory) flat to trims.second else eq to trims.first
        preview = next
        sendWhenSlotFree(next.first, next.second)
    }

    /** The A/B test is over; what plays next is up to the caller ([restore] or [applyCustom]). */
    fun endPreview() { preview = null }

    /** Something plays now (a hint for the UI: the buds take a live curve only while audio streams). */
    /** Something plays now. Screenshot mode (`--es demoName`) pretends it does, so no "start your music" hints show. */
    fun isMusicPlaying(): Boolean = DemoMode.screenshots ||
        getApplication<Application>().getSystemService(AudioManager::class.java).isMusicActive

    /** Stores the result of "Find my sound" ([SoundAxes]) as a graphic EQ on [base] and plays it. */
    fun addFoundEQ(tone: List<Double>, base: EQPreset, chosen: List<Double>? = null): String? {
        if (!checkRoom()) return null
        val c = getApplication<Application>()
        fun name(n: Int) = if (n == 1) c.getString(R.string.my_sound) else c.getString(R.string.my_sound_n, n)
        var n = 1
        while (_customEQs.value.any { it.name == name(n) }) n++
        val eq = CustomEQ(name = name(n), bands = SoundAxes.bands(tone), mode = EQMode.GRAPHIC, base = base).sanitized
            .copy(found = FoundSound(tone, base, System.currentTimeMillis(), tuningBands(), chosen = chosen))
        setList(_customEQs.value + eq)
        endPreview()
        applyCustom(eq.id)
        return eq.id
    }

    /** An EQ command is on its way (preset, live curve, slot or noise control). */
    fun isSendingCommands(): Boolean = _pendingEQ.value != null || _pendingNoise.value != null ||
        _pendingSlot.value != null || _isSendingCustom.value

    /** Plays [choice] again (after the hearing test, or when it was cancelled or its result discarded). */
    fun restore(choice: Choice?) {
        hearingCurve = null
        when (choice) {
            // The buds still have this preset; the test only laid a live curve over it: send it again with the
            // compensation (or back to the plain preset when it is off).
            is Choice.Preset -> if (choice.preset == buds.value.eqPreset && _activeCustomID.value == null) applyHearing()
                else setEQ(choice.preset)
            is Choice.Custom -> applyCustom(choice.id)
            is Choice.Slot -> selectSlot(choice.index)
            null -> Unit
        }
    }

    /** Hearing compensation from the hearing test, laid over every EQ while enabled. */
    private val _hearing = MutableStateFlow(store.hearing)
    val hearing: StateFlow<HearingCompensation?> = _hearing.asStateFlow()
    /** The hearing test itself plays without the compensation. */
    var hearingSuspended = false

    fun setHearing(value: HearingCompensation?) {
        val old = _hearing.value
        _hearing.value = value
        store.hearing = value
        if (old?.enabled != value?.enabled || old?.bands != value?.bands) {
            applyHearing()
            // A slot saved with this compensation baked in (on another device) can be recognised now.
            viewModelScope.launch { matchSlotsByCurve() }
        }
    }

    /** The bands added on top of every EQ now (empty when off, during the hearing test, or without a result). */
    fun hearingBands(): List<PEQBand> {
        val h = _hearing.value
        return if (hearingSuspended || h == null || !h.enabled) emptyList() else h.bands
    }

    /** Personal Tuning as it plays outside the hearing test (empty when off or without a result). */
    fun tuningBands(): List<PEQBand> = _hearing.value?.takeIf { it.enabled }?.bands ?: emptyList()

    /**
     * A found sound was chosen with another Personal Tuning than the one playing now (switched, changed strength or a
     * new test): the two now add up, or the sound misses what the tuning used to give. 1 dB anywhere counts.
     */
    fun tuningChanged(found: FoundSound): Boolean {
        val then = found.tuning ?: return false
        val f = SoundMatch.frequencies
        val a = AirohaPEQ.responseDB(then, f)
        val b = AirohaPEQ.responseDB(tuningBands(), f)
        return a.indices.any { kotlin.math.abs(a[it] - b[it]) >= 1.0 }
    }

    /**
     * Hearing compensation needs the live EQ and the factory curves for presets: verified chips, and chips whose live
     * EQ is unlocked (their factory tunings come from the old layout).
     */
    fun canUseHearing(s: BudsState) = canWrite(s) && s.allowsCustomEQ

    /** Sends what plays now again, with or without the hearing compensation (it was switched or changed). */
    fun applyHearing() {
        val s = buds.value
        if (!canWrite(s) || _pendingEQ.value != null) return
        val active = _activeCustomID.value
        val slot = activeSlot(s)
        when {
            active != null -> applyCustom(active)
            // A slot written with another compensation plays live until it is updated (buds button).
            slot != null -> slotOwner(slot)?.let { if (budsState(it, s) != BudsSlotState.Saved(slot.index)) applyCustom(it.id) }
            else -> s.eqPreset?.let { p ->
                if (hearingBands().isEmpty()) { if (s.customEQ != null) setEQ(p) } else sendCompensatedPreset(p)
            }
        }
    }

    /** Noise control after the EQ command (so the two do not overlap); outlives the screen that asked. */
    fun setNoiseLater(value: NoiseControl) {
        viewModelScope.launch { delay(600); setNoise(value) }
    }

    /** A factory preset plus the hearing compensation, sent live (needs the preset's factory curve). */
    private fun sendCompensatedPreset(preset: EQPreset) {
        if (hearingBands().isEmpty() || _stockCurves.value[preset] == null) return
        send(CustomEQ(name = "", bands = emptyList(), mode = EQMode.GRAPHIC, base = preset))
    }

    /**
     * [undoable] false (making room for a new EQ, confirmed in its own dialog): gone at once, as undo would bring the
     * list over the limit again.
     */
    fun deleteCustom(id: String, undoable: Boolean = true) {
        val list = _customEQs.value
        val index = list.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
        val eq = list[index]
        val playing = choice(buds.value) == Choice.Custom(id)
        val slot = if (canUseSlots(buds.value)) savedSlot(eq, buds.value) else null
        setList(list - eq)
        // Back to its factory tuning (a slot reports no preset), else the preset the buds report.
        if (playing && canWrite(buds.value)) setEQ(eq.base ?: buds.value.eqPreset ?: EQPreset.SL_EQ)
        else if (_activeCustomID.value == id) setActive(null) // not connected: the live curve was RAM only
        // The slot is freed (flat curve) only when the undo time is up, and only if it still holds this curve.
        val commit = {
            val now = buds.value.customSlots?.firstOrNull { it.index == slot?.index }
            if (slot != null && canUseSlots(buds.value) && now?.content == slot.content && slotOwner(now) == null) freeSlot(slot.index)
        }
        if (!undoable) return commit()
        offerUndo(getApplication<Application>().getString(R.string.eq_deleted, eq.name), commit = commit) {
            if (_customEQs.value.any { it.id == id }) return@offerUndo
            setList(_customEQs.value.toMutableList().also { it.add(minOf(index, it.size), eq) })
            if (playing) applyCustom(id)
        }
    }

    /**
     * What is sent: the factory tuning plus [user] (own bands and the hearing compensation), fitted into ≤ 10 bands,
     * and the master gain that keeps it at the factory tuning's level.
     */
    /** [trim]: extra master gain (≤ 0), so two A/B variants play equally loud. */
    private fun curveToSend(user: List<PEQBand>, base: StockCurve?, warm: List<PEQBand>?, trim: Double = 0.0): Pair<List<PEQBand>, Double> {
        val b = when {
            base != null -> PEQFit.tuned(base, user, warm)
            user.size in 1..AirohaPEQ.MAX_BANDS && user.all { it.isPlainPeaking } -> user
            // More than 10 bands, shelves or switched-off bands: the library takes only peaking bands, so fit.
            else -> PEQFit.fit(PEQFit.targetDB(null, user), AirohaPEQ.MAX_BANDS)
        }
        val target = PEQFit.targetDB(base, user)
        var bands = b
        var matched = PEQFit.levelMatchedMaster(bands, target)
        if (matched <= AirohaPEQ.MASTER_MIN) {
            // Too loud for the master range: within 5 dB the fit gives
            // way (gains scale down) instead of playing too loud.
            val scale = PEQFit.giveWayScale(PEQFit.uncoercedMaster(bands, target))
            if (scale < 1.0) {
                bands = bands.map { it.copy(gain = it.gain * scale) }
                matched = PEQFit.levelMatchedMaster(bands, target)
            }
        }
        return bands to (matched + minOf(0.0, trim)).coerceIn(AirohaPEQ.MASTER_MIN, AirohaPEQ.MASTER_MAX)
    }

    /** Sends the newest curve; while one is in flight only the latest waiting curve is kept. */
    private fun send(eq: CustomEQ, trim: Double = 0.0) {
        // re-sent on connect; chips whose EQ format is unknown (Max V3 TB) get presets only, like read-only ones.
        if (!canWrite(buds.value) || !buds.value.allowsCustomEQ) return
        queuedCurve = eq to trim
        if (sendJob?.isActive == true) return
        _isSendingCustom.value = true
        sendJob = viewModelScope.launch {
            while (true) {
                val (next, trim) = queuedCurve ?: break
                queuedCurve = null
                val base = next.base?.let { _stockCurves.value[it] }
                if (next.base != null && base == null) {
                    _error.value = getApplication<Application>().getString(
                        if (buds.value.allowsCustomEQ) R.string.error_stock_pending else R.string.error_stock_unknown)
                }
                val extra = hearingBands()
                // No warm start from the previous EQ: the same EQ always
                // fits the same way, whatever played before it.
                val (bands, master) = withContext(Dispatchers.Default) { curveToSend(next.bands + extra, base, null, trim) }
                try {
                    try {
                        session.setCustomEQ(bands, master)
                    } catch (_: BudsError.Timeout) {
                        delay(400) // one retry: a single missed answer should not show an error
                        session.setCustomEQ(bands, master)
                    }
                    if (base != null || next.base == null) _error.value = null
                } catch (_: BudsError.Rejected) {
                    // Refused while no audio streams to the buds (their sound processor is idle): not an error,
                    // audioStarted() sends it again once something plays.
                } catch (e: Exception) {
                    report(e)
                }
            }
            _isSendingCustom.value = false
        }
    }

    // ---- Slots on the buds
    //
    // Own EQs live in the app; the four slots on the buds are copies that play without the app and survive a restart.
    // The buds button in an EQ's row writes or updates it. Curves other apps stored are not listed; they only come up
    // when a slot has to be replaced. Mirror of the slot part of studio/Sources/AppModel.swift.

    sealed interface BudsSlotState {
        /** Slots not read (not connected, or a chip whose layout is unknown). */
        data object Unknown : BudsSlotState
        data object AppOnly : BudsSlotState
        data class Saved(val slot: Int) : BudsSlotState
        /** On the buds, but edited since. */
        data class Outdated(val slot: Int) : BudsSlotState
        data object Saving : BudsSlotState
    }

    /** What the EQ list shows as selected. */
    sealed interface Choice {
        data class Preset(val preset: EQPreset) : Choice
        data class Custom(val id: String) : Choice
        /** A slot no EQ of the app matches (saved by another app). */
        data class Slot(val index: Int) : Choice
    }

    private val _pendingSlot = MutableStateFlow<Int?>(null)
    val pendingSlot: StateFlow<Int?> = _pendingSlot.asStateFlow()
    private val _savingEQ = MutableStateFlow<String?>(null)
    val savingEQ: StateFlow<String?> = _savingEQ.asStateFlow()

    /** All four slots are taken: the user picks which one to replace (the EQ's id). */
    private val _slotChoice = MutableStateFlow<String?>(null)
    val slotChoice: StateFlow<String?> = _slotChoice.asStateFlow()
    fun dismissSlotChoice() { _slotChoice.value = null }

    fun canUseSlots(s: BudsState) =
        canWrite(s) && s.chip?.isVerified == true && !s.customSlots.isNullOrEmpty() && _pendingSlot.value == null

    fun choice(s: BudsState): Choice? {
        _pendingEQ.value?.let { return Choice.Preset(it) }
        _activeCustomID.value?.let { return Choice.Custom(it) }
        activeSlot(s)?.let { slot -> return slotOwner(slot)?.let { Choice.Custom(it.id) } ?: Choice.Slot(slot.index) }
        return s.eqPreset?.let { Choice.Preset(it) }
    }

    /** The slot the buds play from (selected and not overridden by a live curve). */
    private fun activeSlot(s: BudsState): CustomSlot? {
        if (s.customEQ != null) return null
        val sel = s.eqSelection ?: return null
        return s.customSlots?.firstOrNull { it.selection == sel }
    }

    /**
     * The app's EQ whose curve is on this slot: the one studio saved there, or, for an EQ without factory base,
     * identical values.
     */
    fun slotOwner(slot: CustomSlot): CustomEQ? {
        val bands = (slot.content as? CustomSlotContent.Bands)?.bands ?: return null
        val list = _customEQs.value
        return list.firstOrNull { it.slotBands == bands }
            ?: list.firstOrNull { it.base == null && PEQSlots.decodeUI(PEQSlots.uiData(it.bands)) == bands }
    }

    fun savedSlot(eq: CustomEQ, s: BudsState): CustomSlot? = s.customSlots?.firstOrNull { slotOwner(it)?.id == eq.id }

    fun budsState(eq: CustomEQ, s: BudsState): BudsSlotState {
        if (_savingEQ.value == eq.id) return BudsSlotState.Saving
        if (s.chip?.isVerified != true || s.customSlots == null) return BudsSlotState.Unknown
        val slot = savedSlot(eq, s) ?: return BudsSlotState.AppOnly
        // Also outdated when the hearing compensation changed since the slot was written (it is baked in).
        val current = eq.slotBands == null ||
            (eq.slotSource == eq.bands && eq.slotBase == eq.base && (eq.slotHearing ?: emptyList()) == hearingBands())
        return if (current) BudsSlotState.Saved(slot.index) else BudsSlotState.Outdated(slot.index)
    }

    /** "On the buds" block (at most four); without a connection the last known state is used. */
    fun isOnBuds(eq: CustomEQ, s: BudsState): Boolean = when (budsState(eq, s)) {
        is BudsSlotState.Saved, is BudsSlotState.Outdated -> true
        BudsSlotState.Unknown, BudsSlotState.Saving -> eq.slotBands != null
        BudsSlotState.AppOnly -> false
    }

    private suspend fun readSlots() {
        if (buds.value.chip?.isVerified != true) return
        repeat(2) { if (buds.value.customSlots == null) runCatching { session.readSlots() } }
        matchSlotsByCurve()
    }

    /**
     * Recognises slots that hold an EQ studio saved on another device (or before a reinstall): the curve on the buds
     * is recomputed from the EQ and the factory tuning, the same way it was saved. Nothing is written.
     */
    private suspend fun matchSlotsByCurve() {
        val slots = buds.value.customSlots ?: return
        val open = slots.filter { slotOwner(it) == null }.mapNotNull { (it.content as? CustomSlotContent.Bands)?.bands }
        if (open.isEmpty()) return
        // Saved with or without the hearing compensation baked in (it goes along while it is on).
        val hearing = hearingBands()
        val variants = if (hearing.isEmpty()) listOf(emptyList()) else listOf(emptyList(), hearing)
        // Also EQs whose recorded slot was overwritten since (by another device) and EQs without factory base.
        for (eq in _customEQs.value.filter { savedSlot(it, buds.value) == null }) {
            val curve = eq.base?.let { _stockCurves.value[it] }
            if (eq.base != null && curve == null) continue
            for (extra in variants) {
                val stored = withContext(Dispatchers.Default) {
                    PEQSlots.decodeUI(PEQSlots.uiData(curveToSend(eq.bands + extra, curve, null).first))
                } ?: continue
                if (stored !in open || slots.any { slotOwner(it) != null && it.content == CustomSlotContent.Bands(stored) }) continue
                if (customEQ(eq.id)?.let { savedSlot(it, buds.value) } != null) break
                setList(_customEQs.value.map {
                    if (it.id == eq.id) it.copy(slotBands = stored, slotSource = eq.bands, slotBase = eq.base,
                        slotHearing = extra.ifEmpty { null }) else it
                })
                break
            }
        }
    }

    /** The buds button: its own slot, else a free one, else the user picks one to replace. */
    fun writeToBuds(id: String) {
        val eq = customEQ(id) ?: return
        val s = buds.value
        if (!canUseSlots(s)) return
        savedSlot(eq, s)?.let { return saveToSlot(id, it.index) }
        val slots = s.customSlots!!
        slots.firstOrNull { it.content.isFree }?.let { return saveToSlot(id, it.index) }
        // A second copy of a curve that is already in another slot loses nothing when overwritten.
        slots.firstOrNull { isDuplicate(it, slots) }?.let { return saveToSlot(id, it.index) }
        _slotChoice.value = id
    }

    /** One of the four slots as the list shows it. */
    sealed interface SlotEntry {
        val slot: CustomSlot
        data class Own(override val slot: CustomSlot, val eq: CustomEQ) : SlotEntry
        /** A curve studio did not save (Flycc, another app). */
        data class Foreign(override val slot: CustomSlot, val bands: List<PEQBand>) : SlotEntry
        /** Saved, but the layout could not be read. */
        data class Unknown(override val slot: CustomSlot) : SlotEntry
        data class Free(override val slot: CustomSlot) : SlotEntry
    }

    /** All four slots in order (copies of a curve shown above count as free); null while they are not known (not read, or a chip whose layout is unknown). */
    fun slotEntries(s: BudsState): List<SlotEntry>? {
        if (s.chip?.isVerified != true) return null
        val slots = s.customSlots ?: return null
        return slots.map { slot ->
            val c = slot.content
            when {
                // A second copy of a curve shown above is overwritten like a free slot, so it is shown as one.
                c.isFree || isDuplicate(slot, slots) -> SlotEntry.Free(slot)
                c is CustomSlotContent.Bands -> slotOwner(slot)?.let { SlotEntry.Own(slot, it) } ?: SlotEntry.Foreign(slot, c.bands)
                else -> SlotEntry.Unknown(slot)
            }
        }
    }

    /** Plays a slot that no EQ of the app owns (stored there by Flycc or another app). */
    fun playSlot(index: Int) {
        if (preview != null || hearingSuspended) return
        if (_pendingEQ.value != null || !canUseSlots(buds.value)) return
        selectSlot(index)
    }

    /**
     * Turns a curve stored by another device or app into an own EQ (flat base, the stored bands). It then owns that
     * slot; nothing is written. While the hearing compensation is on, this device's compensation is taken out again:
     * what is left is the EQ as if the compensation did not exist, as shared presets are, and it is not added twice
     * when the EQ plays. The level stored with the curve cannot be read back, so it may play a little louder or
     * quieter when sent live.
     */
    fun importSlot(index: Int) {
        val slot = buds.value.customSlots?.firstOrNull { it.index == index } ?: return
        val bands = (slot.content as? CustomSlotContent.Bands)?.bands ?: return
        if (!checkRoom()) return
        val c = getApplication<Application>()
        var name = c.getString(R.string.slot_import_name, index + 1)
        var n = 2
        while (_customEQs.value.any { it.name == name }) name = c.getString(R.string.slot_import_name, index + 1) + " ${n++}"
        val hearing = hearingBands()
        val own = if (hearing.isEmpty()) bands else withoutHearing(bands, hearing)
        val eq = CustomEQ(name = name, bands = own, mode = io.github.ilay33.airrepsstudio.race.sound.EQMode.PARAMETRIC, base = null).sanitized
        setList(_customEQs.value + eq.copy(slotBands = bands, slotSource = eq.bands, slotBase = null,
            slotHearing = hearing.ifEmpty { null }))
    }

    /**
     * [stored] minus the hearing compensation, fitted back into the bands the buds take. A peaking filter with the
     * negated gain undoes one with the same frequency and Q, so the target is exact; only the fit approximates.
     */
    private fun withoutHearing(stored: List<PEQBand>, hearing: List<PEQBand>): List<PEQBand> {
        val inverse = hearing.map { PEQBand(it.frequency, -it.gain, it.q) }
        return PEQFit.fit(PEQFit.targetDB(null, stored + inverse), AirohaPEQ.MAX_BANDS, stored, 120)
    }

    /** Frees a slot (flat curve). The caller confirms first: a curve from another app is gone afterwards. */
    fun clearSlot(index: Int) {
        if (!canUseSlots(buds.value)) return
        freeSlot(index)
    }

    /** The same curve as a slot with a lower number. */
    private fun isDuplicate(slot: CustomSlot, slots: List<CustomSlot>): Boolean =
        slot.content is CustomSlotContent.Bands && slots.any { it.index < slot.index && it.content == slot.content }

    /** For the replace dialog: what a slot holds now. */
    fun slotDescription(slot: CustomSlot): String {
        val c = getApplication<Application>()
        return slotOwner(slot)?.let { c.getString(R.string.slot_swap_with, slot.index + 1, it.name) }
            ?: c.getString(R.string.slot_replace_foreign, slot.index + 1)
    }

    /** Stores the curve the app also sends live (factory base + own bands, fitted) on the buds and activates it. */
    fun saveToSlot(id: String, index: Int) {
        val eq = customEQ(id) ?: return
        if (_pendingSlot.value != null) return
        val activeBefore = _activeCustomID.value
        _slotChoice.value = null
        val replaced = buds.value.customSlots?.firstOrNull { it.index == index }?.let(::slotOwner)?.takeIf { it.id != id }
        _pendingSlot.value = index
        _savingEQ.value = id
        viewModelScope.launch {
            try {
                queuedCurve = null
                sendJob?.join()
                storeInSlot(eq, index, select = true)
                val chosenDuring = _activeCustomID.value
                when {
                    // An EQ chosen while the slot was writing wins over
                    // the slot selection: play it again, keep it active.
                    chosenDuring != null && chosenDuring != activeBefore ->
                        applyCustom(chosenDuring)
                    // Find my sound / hearing test was playing: restore
                    // that sound, also when it came from a slot.
                    preview != null -> send(preview!!.first, preview!!.second)
                    hearingCurve != null -> send(hearingCurve!!)
                    else -> setActive(null)
                }
                _error.value = null
                if (replaced != null) {
                    offerUndo(getApplication<Application>().getString(R.string.slot_replaced, replaced.name)) {
                        saveToSlot(replaced.id, index)
                    }
                }
            } catch (e: Exception) {
                report(e)
            } finally {
                _pendingSlot.value = null
                _savingEQ.value = null
            }
        }
    }

    /**
     * Writes [eq] to slot [index] as it sounds now (factory base, own bands and, while it is on, the hearing
     * compensation baked in, so the slot plays it without the app) and records what the slot holds.
     */
    private suspend fun storeInSlot(eq: CustomEQ, index: Int, select: Boolean) {
        val base = eq.base?.let { _stockCurves.value[it] }
        val hearing = hearingBands()
        val (fitted, master) = withContext(Dispatchers.Default) { curveToSend(eq.bands + hearing, base, null) }
        // Exactly what the buds will hold (two decimals), so the slot can be matched to this EQ later.
        val stored = PEQSlots.decodeUI(PEQSlots.uiData(fitted)) ?: throw BudsError.Rejected
        session.saveSlot(index, stored, master, select)
        setList(_customEQs.value.map {
            when {
                it.id == eq.id -> it.copy(slotBands = stored, slotSource = eq.bands, slotBase = eq.base,
                    slotHearing = hearing.ifEmpty { null })
                it.slotBands == stored -> it.copy(slotBands = null)
                else -> it
            }
        })
    }

    /**
     * EQs on the buds that are outdated only because Personal Tuning changed since they were written (switched,
     * strength, new test): the buds play them with the old tuning when studio is not connected.
     */
    fun slotsWithOldTuning(s: BudsState): List<Pair<CustomEQ, Int>> {
        if (!canUseSlots(s)) return emptyList()
        return _customEQs.value.mapNotNull { eq ->
            val st = budsState(eq, s) as? BudsSlotState.Outdated ?: return@mapNotNull null
            if (eq.slotSource == eq.bands && eq.slotBase == eq.base) eq to st.slot else null
        }
    }

    /** Writes those slots again with the tuning playing now. What plays stays: a slot that was playing is selected again. */
    fun updateSlotsForTuning() {
        val s = buds.value
        val todo = slotsWithOldTuning(s)
        if (todo.isEmpty() || _pendingSlot.value != null) return
        val playing = (choice(s) as? Choice.Custom)?.let { c -> todo.firstOrNull { it.first.id == c.id }?.second }
        _pendingSlot.value = todo.first().second
        viewModelScope.launch {
            try {
                queuedCurve = null
                sendJob?.join()
                for ((eq, index) in todo) {
                    _pendingSlot.value = index
                    _savingEQ.value = eq.id
                    storeInSlot(eq, index, select = false)
                }
                // Writing goes back to the selection the buds had, without the live curve: play on as before.
                val active = _activeCustomID.value?.let(::customEQ)
                when {
                    playing != null -> { session.selectSlot(playing); setActive(null) }
                    active != null -> send(active)
                    else -> { _pendingSlot.value = null; applyHearing() }
                }
                _error.value = null
            } catch (e: Exception) {
                report(e)
            } finally {
                _pendingSlot.value = null
                _savingEQ.value = null
            }
        }
    }

    /** Plays a slot (stored on the buds, stays after a restart). */
    private fun selectSlot(index: Int) {
        if (_pendingSlot.value != null) return
        _pendingSlot.value = index
        viewModelScope.launch {
            try {
                queuedCurve = null
                sendJob?.join()
                session.selectSlot(index)
                setActive(null)
                _error.value = null
            } catch (e: Exception) {
                report(e)
            } finally {
                _pendingSlot.value = null
            }
        }
    }

    /** Writes a flat curve: the slot counts as free again (the buds cannot delete a slot). */
    private fun freeSlot(index: Int) {
        if (_pendingSlot.value != null) return
        _pendingSlot.value = index
        viewModelScope.launch {
            try {
                sendJob?.join()
                session.resetSlot(index)
                // Writing switches to the slot and back, which drops a live curve (own EQ, compensated preset):
                // send what should play again.
                _pendingSlot.value = null
                resendLiveCurve()
            } catch (e: Exception) {
                report(e)
            } finally {
                _pendingSlot.value = null
            }
        }
    }

    // ---- Experimental Max V3 TB slot save / Bass Fix (old layout, slots 1–2)
    //
    // Narrow on purpose: only the picked Max V3 TB model with its live EQ unlocked, only with the user's explicit
    // experimental confirmation for this identity, and the session re-checks the old layout (`0xF233` → `0xF234`)
    // at the point of execution. General slot writes ([canUseSlots]) stay verified-chip-only. The exact backup is
    // persisted before the first write, so Restore stays available after a failure or an app restart.

    /** The user explicitly picked the Max V3 TB in the model table for the connected chip (not merely detected). */
    fun maxV3Picked(): Boolean =
        cloneModelKey(buds.value.chip?.name)?.let { _cloneModels.value[it] } == MAX_V3_MODEL_ID

    /**
     * Identity the experimental confirmation binds to, or null when the Max save gate is not met: picked Max V3 TB,
     * writable, live EQ unlocked, and not a verified chip (those use the normal slots).
     */
    fun maxSlotIdentity(s: BudsState = buds.value): String? {
        val chip = s.chip ?: return null
        if (!maxV3Picked() || !canWrite(s) || !s.liveEQUnlocked || chip.isVerified) return null
        return "$MAX_V3_MODEL_ID:${chip.name}"
    }

    fun canMaxSlotSave(s: BudsState = buds.value): Boolean =
        maxSlotIdentity(s) != null && _pendingSlot.value == null

    private val _maxSlotBackup = MutableStateFlow(loadMaxSlotBackup())
    /** The last Max slot backup (exact group list + coefficients + previous selection), for Restore. */
    val maxSlotBackup: StateFlow<OldLayoutSlots.Backup?> = _maxSlotBackup.asStateFlow()

    private fun loadMaxSlotBackup(): OldLayoutSlots.Backup? {
        val raw = ui.getString(MAX_SLOT_BACKUP_KEY, null) ?: return null
        val parts = raw.split("|")
        if (parts.size != 8) return null
        val slot = parts[0].toIntOrNull() ?: return null
        val group = parts[2].toIntOrNull() ?: return null
        val backup = OldLayoutSlots.Backup(
            slot = slot,
            identity = parts[3],
            groupList = hexBytes(parts[4]) ?: return null,
            coef = hexBytes(parts[5]) ?: return null,
            previousGroup = parts[1].toIntOrNull(),
            group = group,
            groupListAfter = hexBytes(parts[6]) ?: return null,
            writtenCoef = parts[7].takeIf { it.isNotEmpty() }?.let(::hexBytes),
        )
        return backup.takeIf { it.refusal() == null }
    }

    private fun storeMaxSlotBackup(backup: OldLayoutSlots.Backup?) {
        _maxSlotBackup.value = backup
        ui.edit {
            if (backup == null) remove(MAX_SLOT_BACKUP_KEY)
            else putString(
                MAX_SLOT_BACKUP_KEY,
                listOf(
                    backup.slot.toString(),
                    backup.previousGroup?.toString() ?: "",
                    backup.group.toString(),
                    backup.identity,
                    backup.groupList.hex(),
                    backup.coef.hex(),
                    backup.groupListAfter.hex(),
                    backup.writtenCoef?.hex() ?: "",
                ).joinToString("|"),
            )
        }
    }

    /**
     * Saves [eq] (as it sounds now: factory base + own bands + hearing compensation, fitted like a live send) to
     * Max slot [slot] (0 or 1) and selects it. Throws with nothing changed when the gate, the backup, or the
     * read-back checks refuse; a failure after writing restores the exact backup first (see BudsSession).
     */
    suspend fun saveEqToMaxSlot(id: String, slot: Int, confirmation: ExperimentalConfirmation) {
        val eq = customEQ(id) ?: throw BudsError.Blocked("EQ not found")
        val base = eq.base?.let { _stockCurves.value[it] }
        if (eq.base != null && base == null) {
            throw BudsError.Blocked("factory tuning not read yet — nothing was changed")
        }
        val (fitted, master) = withContext(Dispatchers.Default) {
            curveToSend(eq.bands + hearingBands(), base, null)
        }
        saveBandsToMaxSlot(slot, fitted, master, confirmation)
    }

    /**
     * Bass Fix: saves the conservative Clean Bass curve ([OldLayoutSlots.CLEAN_BASS_BANDS]) over the factory tuning
     * of the preset playing now to Max slot [slot] and selects it. Same gate/backup/restore as [saveEqToMaxSlot].
     */
    suspend fun saveCleanBassToMaxSlot(slot: Int, confirmation: ExperimentalConfirmation) {
        val preset = buds.value.eqPreset
            ?: throw BudsError.Blocked("no factory preset is playing — nothing was changed")
        val base = _stockCurves.value[preset]
            ?: throw BudsError.Blocked("factory tuning not read yet — nothing was changed")
        val (fitted, master) = withContext(Dispatchers.Default) {
            curveToSend(OldLayoutSlots.CLEAN_BASS_BANDS + hearingBands(), base, null)
        }
        saveBandsToMaxSlot(slot, fitted, master, confirmation)
    }

    private suspend fun saveBandsToMaxSlot(
        slot: Int,
        bands: List<PEQBand>,
        master: Double,
        confirmation: ExperimentalConfirmation,
    ) {
        val identity = maxSlotIdentity()
            ?: throw BudsError.Blocked("Max slot save needs the picked Max V3 TB model with its live EQ unlocked")
        if (_pendingSlot.value != null) throw BudsError.Blocked("another slot write is running")
        _pendingSlot.value = slot
        try {
            queuedCurve = null
            sendJob?.join()
            val backup = session.prepareMaxSlotSave(slot, confirmation, identity)
            // Persist before the first write: Restore must survive a failure or the app dying mid-save.
            storeMaxSlotBackup(backup)
            val written = session.saveMaxSlot(backup, bands, master, confirmation)
            storeMaxSlotBackup(written)
            // FlyEQ 0.9.24 Bass Fix re-read: refresh what the headphones
            // report as playing after the slot save, not just the backup.
            runCatching { session.readSettings() }
            setActive(null)
            _error.value = null
        } finally {
            _pendingSlot.value = null
        }
    }

    /** Restores the persisted Max slot backup exactly and clears it. The chip must still be the backup's chip. */
    suspend fun restoreMaxSlotBackup(confirmation: ExperimentalConfirmation) {
        val backup = _maxSlotBackup.value ?: throw BudsError.Blocked("no Max slot backup")
        val chip = buds.value.chip ?: throw BudsError.NotConnected
        if (backup.identity != "$MAX_V3_MODEL_ID:${chip.name}") {
            throw BudsError.Blocked("this backup belongs to different headphones — nothing was changed")
        }
        if (_pendingSlot.value != null) throw BudsError.Blocked("another slot write is running")
        _pendingSlot.value = backup.slot
        try {
            queuedCurve = null
            sendJob?.join()
            session.restoreMaxSlot(backup, confirmation)
            storeMaxSlotBackup(null)
            runCatching { session.readSettings() }
            setActive(null)
            _error.value = null
        } finally {
            _pendingSlot.value = null
        }
    }

    // ---- Undo

    /** The last destructive action, undoable for [UNDO_MILLIS]. Only one at a time: a new one finalises the previous. */
    class UndoOffer(val title: String, val until: Long, val undo: () -> Unit, val commit: (() -> Unit)?)

    private val _undo = MutableStateFlow<UndoOffer?>(null)
    val undoOffer: StateFlow<UndoOffer?> = _undo.asStateFlow()

    fun offerUndo(title: String, commit: (() -> Unit)? = null, undo: () -> Unit) {
        _undo.value?.commit?.invoke()
        val offer = UndoOffer(title, System.currentTimeMillis() + UNDO_MILLIS, undo, commit)
        _undo.value = offer
        viewModelScope.launch {
            delay(UNDO_MILLIS)
            if (_undo.value === offer) {
                _undo.value = null
                offer.commit?.invoke()
            }
        }
    }

    fun performUndo() {
        val offer = _undo.value ?: return
        _undo.value = null
        offer.undo()
    }

    fun dismissUndo() {
        val offer = _undo.value ?: return
        _undo.value = null
        offer.commit?.invoke()
    }

    /**
     * Names by the picked model where the table knows them (Flycc's names differ per model, the buds only report the
     * index), else Flycc's names on tested chips, else neutral numbers.
     */
    fun presetName(preset: EQPreset, state: BudsState): String =
        CloneModels.model(myModel())?.presetNames?.getOrNull(preset.raw)
            ?: if (state.chip?.isVerified == true) preset.displayName
            else getApplication<Application>().getString(io.github.ilay33.airrepsstudio.R.string.preset_number, preset.raw + 1)

    private suspend fun readStockCurves() {
        val chip = buds.value.chip ?: return
        // AB157x keys on verified chips, the old layout on chips whose live EQ is unlocked (e.g. the Max V3 TB).
        if (!buds.value.allowsCustomEQ) return
        // The cached curves belong to one pair of buds: other buds (or new firmware) may be tuned differently.
        val owner = "${chip.name} ${chip.firmware ?: "?"}"
        if (prefs.getString("owner", null) != owner) {
            prefs.edit { clear(); putString("owner", owner) }
            _stockCurves.value = emptyMap()
        }
        for (preset in availablePresets(buds.value)) {
            repeat(2) {
                if (_stockCurves.value.containsKey(preset) || !buds.value.isReady) return@repeat
                val data = runCatching { session.readStockCurveData(preset) }.getOrNull() ?: return@repeat
                val curve = StockCurve.parse(data) ?: return@repeat
                _stockCurves.value += preset to curve
                prefs.edit { putString(preset.name, data.hex()) }
            }
        }
    }

    /** The transparency level slider (Settings): on chips whose firmware has it (AB1571). */
    fun showsTransparencyLevel(s: BudsState): Boolean = canWrite(s) && s.supportsTransparencyGain

    /** Picked while another level was being written; sent right after it. */
    private var queuedTransparency: Int? = null

    /** The transparency level the user last chose, kept across case/link. */
    private fun desiredTransparencyGain(): Int? =
        app.getSharedPreferences("ui", 0).let {
            if (it.contains("transparencyGainDesired"))
                it.getInt("transparencyGainDesired", 0) else null
        }

    /** Re-set the chosen level when the earbuds report a different one. */
    private fun resetTransparencyGainIfNeeded() {
        val desired = desiredTransparencyGain() ?: return
        val s = buds.value
        if (!showsTransparencyLevel(s) || s.noiseControl != NoiseControl.TRANSPARENCY) return
        if (s.transparencyGain == desired || _pendingTransparency.value != null) return
        setTransparencyGain(desired)
    }

    fun setTransparencyGain(centi: Int) {
        // Only in transparency: the buds apply the gain to the mode that plays.
        if (buds.value.noiseControl != NoiseControl.TRANSPARENCY) return
        if (_pendingTransparency.value != null) {
            // The slider stays usable while one level is written: the latest pick follows right after.
            queuedTransparency = centi
            _pendingTransparency.value = centi
            return
        }
        if (centi == buds.value.transparencyGain) return
        _pendingTransparency.value = centi
        viewModelScope.launch {
            try {
                session.setTransparencyGain(centi)
                app.getSharedPreferences("ui", 0).edit {
                    putInt("transparencyGainDesired", centi)
                }
                _error.value = null
            } catch (e: Exception) {
                report(e)
                session.readTransparencyGain()
            } finally {
                _pendingTransparency.value = null
                queuedTransparency?.let { queuedTransparency = null; setTransparencyGain(it) }
            }
        }
    }

    private fun loadStock(): Map<EQPreset, StockCurve> = EQPreset.entries.mapNotNull { p ->
        prefs.getString(p.name, null)?.let(::hexBytes)?.let(StockCurve::parse)?.let { p to it }
    }.toMap()

    /** A further setting can be changed: buds writable and the command approved (tested with the CLI). */
    fun optionWritable(option: BudsOption, state: BudsState): Boolean =
        canWrite(state) && OutgoingGuard.isApproved(option) && optionShown(option)

    /** The picked model's settings as Flycc shows them (no stem or head-tracking settings on the Max V3 TB). */
    fun optionShown(option: BudsOption): Boolean = CloneModels.model(myModel())?.options?.contains(option) ?: true

    /** The noise modes the picked model has (the Max V3 TB has no adaptive mode). */
    fun noiseModes(): List<NoiseControl> = CloneModels.model(myModel())?.noiseModes ?: NoiseControl.entries

    /** The picked model has its live EQ confirmed (`CloneModel.liveEQ`); the session lets custom EQs through then. */
    fun modelHasLiveEQ(): Boolean = CloneModels.model(myModel())?.liveEQ == true

    /** Saved name an update reset (in part or whole), offered again (Studio 2.5.3). */
    fun pendingNameRestore(): String? = connectedProfile()?.pendingNameRestore

    /** Owner kept the name the earbuds report now: stop offering the saved one. */
    fun keepPendingName() {
        val profile = connectedProfile() ?: return
        val current = buds.value.reportedBluetoothName ?: profile.bluetoothName ?: return
        updateProfile(profile.id) { NameRestore.kept(it, current) }
    }

    fun setBluetoothName(name: String, done: (Boolean) -> Unit) {
        viewModelScope.launch { try { session.setBluetoothName(name)
            currentProfile()?.let { p -> updateProfile(p.id) { NameRestore.finished(it, name) } }
            _error.value = null; done(true) }
            catch (e: Exception) { report(e); done(false) } }
    }

    private var findMyJob: Job? = null

    fun findMyBuds(enable: Boolean, done: (String) -> Unit) {
        findMyJob?.cancel(); findMyJob = null
        viewModelScope.launch {
            try {
                val outcome = session.findMyBuds(enable)
                val detail = outcome.attempts.joinToString(" ") { (t, st) ->
                    val name = when (t) { 2 -> "both"; 0 -> "left"; else -> "right" }
                    "$name:" + (st?.let { "0x%X".format(it) } ?: "no-reply")
                }
                done(when (outcome.result) {
                    BudsSession.FindMyResult.RINGING -> app.getString(R.string.panel_ringing)
                    BudsSession.FindMyResult.STOPPED -> app.getString(R.string.panel_stopped)
                    BudsSession.FindMyResult.REFUSED -> app.getString(R.string.panel_find_refused)
                    BudsSession.FindMyResult.UNCONFIRMED -> app.getString(R.string.panel_find_unconfirmed)
                } + " ($detail)")
                if (enable && outcome.result == BudsSession.FindMyResult.RINGING) {
                    // Some firmware accepts once but stays silent / stops early: re-send
                    // every 5s, auto-stop after 60s like the site.
                    findMyJob = viewModelScope.launch {
                        repeat(11) { delay(5_000); runCatching { session.findMyBuds(true) } }
                        delay(5_000); runCatching { session.findMyBuds(false) }
                    }
                }
            } catch (e: Exception) { report(e); done(app.getString(R.string.panel_find_failed)) }
        }
    }

    /** Chime/prompt volume, read on demand; null = unsupported or not read yet (see [chimeChecked]). */
    private val _chimeLevel = MutableStateFlow<ChimeVolume.Config?>(null)
    val chimeLevel: StateFlow<ChimeVolume.Config?> = _chimeLevel.asStateFlow()
    /** A chime read finished for the connected buds: null level then means "not reported". */
    private val _chimeChecked = MutableStateFlow(false)
    val chimeChecked: StateFlow<Boolean> = _chimeChecked.asStateFlow()
    private var chimeLoadJob: Job? = null
    fun loadChimeLevel(force: Boolean = false) {
        if (!buds.value.isReady || (!force && _chimeChecked.value)) return
        chimeLoadJob?.cancel()
        chimeLoadJob = viewModelScope.launch {
            try { _chimeLevel.value = session.readChimeLevel() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _chimeLevel.value = null }
            _chimeChecked.value = true
        }
    }
    fun setChimeLevel(level: Int) {
        viewModelScope.launch {
            try { _chimeLevel.value = session.setChimeLevel(level); _chimeChecked.value = true; _error.value = null }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                report(e)
                _chimeLevel.value = runCatching { session.readChimeLevel() }.getOrNull()
                _chimeChecked.value = true
            }
        }
    }

    /** Pro DSP (Studio dspControls): gain trim, A2DP latency, ear fit, ambient/wind. */
    private val _ancGain = MutableStateFlow<DspControls.AncGain?>(null)
    val ancGain: StateFlow<DspControls.AncGain?> = _ancGain.asStateFlow()
    private val _a2dpLatency = MutableStateFlow<DspControls.A2dpLatency?>(null)
    val a2dpLatency: StateFlow<DspControls.A2dpLatency?> = _a2dpLatency.asStateFlow()
    private val _earFit = MutableStateFlow<DspControls.EarFit?>(null)
    val earFit: StateFlow<DspControls.EarFit?> = _earFit.asStateFlow()
    private val _env = MutableStateFlow<DspControls.Env?>(null)
    val env: StateFlow<DspControls.Env?> = _env.asStateFlow()
    private var dspLoadJob: Job? = null
    private var earFitJob: Job? = null
    /** Reads gain + latency; [force] re-reads even when values are already shown (refresh/reconnect). */
    fun loadDsp(force: Boolean = false) {
        if (!buds.value.isReady) return
        dspLoadJob?.cancel()
        dspLoadJob = viewModelScope.launch {
            if (force || _ancGain.value == null) {
                // Keep last value on failure (never blank the section); one retry for a flaky read.
                var read = runCatching { session.readAncGain() }.getOrNull()
                if (read == null) { delay(600); read = runCatching { session.readAncGain() }.getOrNull() }
                if (read != null) _ancGain.value = read
            }
            if (force || _a2dpLatency.value == null) {
                try { _a2dpLatency.value = session.readA2dpLatency() }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { _a2dpLatency.value = null }
            }
        }
    }
    /** Refresh button: re-read DSP + chime from the buds, discarding stale/unsaved values. */
    fun refreshDsp() {
        loadDsp(force = true)
        loadChimeLevel(force = true)
    }
    /**
     * Drops every DSP/chime reading (reconnect, profile change, buds gone) so the next
     * load reads the buds now connected instead of showing the previous pair's values.
     */
    private fun resetDspState() {
        dspLoadJob?.cancel(); dspLoadJob = null
        chimeLoadJob?.cancel(); chimeLoadJob = null
        earFitJob?.cancel(); earFitJob = null
        _chimeLevel.value = null; _chimeChecked.value = false
        _ancGain.value = null; _a2dpLatency.value = null
        _earFit.value = null; _env.value = null
    }
    fun setAncGain(ancCentiDb: Int, passthruCentiDb: Int) {
        viewModelScope.launch {
            try { _ancGain.value = session.setAncGain(ancCentiDb, passthruCentiDb); _error.value = null }
            catch (e: Exception) { report(e); runCatching { session.readAncGain() }.getOrNull()?.let { _ancGain.value = it } }
        }
    }
    fun setA2dpLatency(normalMs: Int, gameMs: Int) {
        viewModelScope.launch {
            try { _a2dpLatency.value = session.setA2dpLatency(normalMs, gameMs); _error.value = null }
            catch (e: Exception) { report(e); _a2dpLatency.value = runCatching { session.readA2dpLatency() }.getOrNull() }
        }
    }
    // ---- Earbud settings backup / restore (Studio settingsBackup, identity-free)

    /** Last exported/imported earbud backup, kept in app storage for the post-flash offer. Demo keeps its own. */
    private val earbudBackupPrefs =
        app.getSharedPreferences(if (isDemo) "earbudBackupDemo" else "earbudBackup", 0)
    private val _storedEarbudBackup = MutableStateFlow(loadStoredEarbudBackup())
    val storedEarbudBackup: StateFlow<EarbudSettingsBackup?> = _storedEarbudBackup.asStateFlow()
    private val _postFlashRestorePending = MutableStateFlow(
        earbudBackupPrefs.getBoolean("postFlashPending", false) && _storedEarbudBackup.value != null)
    /** A flash succeeded while a stored backup exists: offer to restore it (banner on Controls/Firmware). */
    val postFlashRestorePending: StateFlow<Boolean> = _postFlashRestorePending.asStateFlow()
    private var earbudRestoreBusy = false

    private fun loadStoredEarbudBackup(): EarbudSettingsBackup? =
        earbudBackupPrefs.getString("json", null)?.let {
            runCatching { EarbudSettingsBackup.parse(it) }.getOrNull()
        }

    /** Remembers [backup] as the last one, so a later flash can offer to restore it. */
    fun saveStoredEarbudBackup(backup: EarbudSettingsBackup) {
        earbudBackupPrefs.edit { putString("json", backup.toJson()) }
        _storedEarbudBackup.value = backup
    }

    /** Call after a successful flash: with a stored backup, the restore offer appears. */
    fun noteFlashSucceeded() {
        if (_storedEarbudBackup.value == null) return
        earbudBackupPrefs.edit { putBoolean("postFlashPending", true) }
        _postFlashRestorePending.value = true
    }

    fun dismissPostFlashRestore() {
        earbudBackupPrefs.edit { putBoolean("postFlashPending", false) }
        _postFlashRestorePending.value = false
    }

    /** True when the backup was made on another project than the connected earbuds. */
    fun earbudBackupProjectMismatch(backup: EarbudSettingsBackup): Boolean {
        val current = FirmwareFileVerify.extractProjectCode(buds.value.chip?.firmware)
        return backup.project != null && current != null && backup.project != current
    }

    /**
     * How [backup] stands against the connected earbuds. [BackupMatch.NAME_ONLY]
     * (only the model/name matches) is not proof the backup is theirs
     * (Studio 2.1.4) and must be said so before restoring.
     */
    fun earbudBackupMatch(backup: EarbudSettingsBackup): BackupMatch = backup.matchAgainst(
        currentModel = myModel(),
        currentProject = FirmwareFileVerify.extractProjectCode(buds.value.chip?.firmware),
        currentChip = buds.value.chip?.name,
    )

    private suspend fun captureEarbudBackupWithChime(): Pair<EarbudSettingsBackup, ChimeVolume.Config?> {
        val settings = session.readSettings()
        val chime = session.readChimeLevel()
        _chimeLevel.value = chime; _chimeChecked.value = true
        val gain = session.readAncGain(); _ancGain.value = gain
        val latency = session.readA2dpLatency(); _a2dpLatency.value = latency
        val backup = EarbudSettingsBackup.capture(
            settings, java.time.Instant.now().toString(),
            model = myModel(),
            project = FirmwareFileVerify.extractProjectCode(buds.value.chip?.firmware),
            chip = buds.value.chip?.name, firmware = buds.value.chip?.firmware,
            chimeLevel = chime?.level, ancGain = gain, a2dpLatency = latency,
        )
        return backup to chime
    }

    /** Reads the current earbud settings fresh; [saveStored] also keeps the copy for the post-flash offer. */
    suspend fun captureEarbudBackup(saveStored: Boolean): EarbudSettingsBackup {
        val backup = captureEarbudBackupWithChime().first
        if (saveStored) saveStoredEarbudBackup(backup)
        return backup
    }

    data class EarbudRestorePreview(
        val backup: EarbudSettingsBackup,
        val current: EarbudSettingsBackup,
        val entries: List<BackupChange>,
    ) {
        val changes: List<BackupChange> get() = entries.filter { !it.unchanged }
    }

    /** Fresh current-vs-backup comparison for the confirm dialog; writes nothing. */
    suspend fun previewEarbudRestore(backup: EarbudSettingsBackup): EarbudRestorePreview {
        val (current, chime) = captureEarbudBackupWithChime()
        val entries = backup.entries(
            current,
            eqPresetCount = buds.value.settings?.eqPresetCount,
            noiseSupported = backup.noiseControl == null || backup.noiseControl in noiseModes(),
            unsupportedOptions = EarbudSettingsBackup.BACKED_UP_OPTIONS
                .filter { !optionShown(it) }.toSet(),
            chimeMaxLevel = chime?.maxLevel,
        )
        return EarbudRestorePreview(backup, current, entries)
    }

    /**
     * Restores [backup] item by item through the existing exact-guard write
     * paths, verifying each by reading it back. Stops at the first failure:
     * the result names every item (restored / unchanged / skipped / failed /
     * not attempted), so a partial restore is never silent.
     */
    suspend fun restoreEarbudBackup(backup: EarbudSettingsBackup): List<RestoreItemResult> {
        check(!earbudRestoreBusy) { "restore already running" }
        // Whole-file validation again, even for a backup built in code.
        val validated = EarbudSettingsBackup.parse(backup.toJson())
        earbudRestoreBusy = true
        try {
            val preview = previewEarbudRestore(validated)
            val results = mutableListOf<RestoreItemResult>()
            var stopped = false
            for (entry in preview.entries) {
                when {
                    stopped -> results += RestoreItemResult(entry.item, RestoreStatus.NOT_ATTEMPTED)
                    entry.unchanged -> results += RestoreItemResult(entry.item, RestoreStatus.UNCHANGED)
                    !entry.supported -> results += RestoreItemResult(entry.item, RestoreStatus.SKIPPED)
                    else -> try {
                        writeBackupEntry(entry)
                        results += RestoreItemResult(entry.item, RestoreStatus.RESTORED)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        results += RestoreItemResult(entry.item, RestoreStatus.FAILED, message(e))
                        stopped = true
                    }
                }
            }
            if (results.none { it.status == RestoreStatus.FAILED }) dismissPostFlashRestore()
            loadDsp(force = true); loadChimeLevel(force = true)
            return results
        } finally {
            earbudRestoreBusy = false
        }
    }

    private suspend fun writeBackupEntry(entry: BackupChange) {
        when (val item = entry.item) {
            is BackupItem.Option -> {
                session.setOption(item.option, entry.backup[0])
                if (session.readSettings().value(item.option) != entry.backup[0])
                    throw BudsError.VerificationFailed("${item.option.logName} not applied")
            }
            BackupItem.ListeningMode -> {
                val mode = NoiseControl.of(entry.backup[0]) ?: throw BudsError.Rejected
                session.setNoiseControl(mode)
                if (session.readSettings().noiseControl != mode)
                    throw BudsError.VerificationFailed("Listening mode not applied")
            }
            BackupItem.EqPreset -> {
                val preset = EQPreset.of(entry.backup[0]) ?: throw BudsError.Rejected
                session.setEQPreset(preset)
                if (session.readSettings().eqPreset != preset)
                    throw BudsError.VerificationFailed("EQ preset not applied")
            }
            BackupItem.ChimeVolume -> {
                session.setChimeLevel(entry.backup[0])
                if (session.readChimeLevel()?.level != entry.backup[0])
                    throw BudsError.VerificationFailed("Chime volume not applied")
            }
            BackupItem.AncGain -> {
                session.setAncGain(entry.backup[0], entry.backup[1])
                val back = session.readAncGain()
                if (back?.ancCentiDb != entry.backup[0] || back.passthruCentiDb != entry.backup[1])
                    throw BudsError.VerificationFailed("ANC gain not applied")
            }
            BackupItem.A2dpLatency -> {
                session.setA2dpLatency(entry.backup[0], entry.backup[1])
                val back = session.readA2dpLatency()
                if (back?.normalMs != entry.backup[0] || back.gameMs != entry.backup[1])
                    throw BudsError.VerificationFailed("A2DP latency not applied")
            }
        }
    }

    fun runEarFit(done: () -> Unit) {
        if (earFitJob?.isActive == true) return
        earFitJob = viewModelScope.launch {
            try { _earFit.value = session.runEarFitTest(); _error.value = null }
            catch (e: CancellationException) { throw e } // cancelled: stop frame sent by the session
            catch (e: Exception) { report(e) } finally { done() }
        }
    }
    /** Cancels a running ear tip fit test; the session sends the leakage stop frame. */
    fun cancelEarFit() {
        earFitJob?.cancel(); earFitJob = null
    }
    fun loadEnv(done: () -> Unit) {
        viewModelScope.launch {
            try { _env.value = session.readEnv() } catch (e: Exception) { report(e) } finally { done() }
        }
    }

    fun setOption(option: BudsOption, value: Int) {
        val write = OptionWrite(option, value)
        if (_pendingOption.value != null) {
            // The controls stay usable while one setting is written: the latest pick follows right after.
            queuedOption = write
            _pendingOption.value = _pendingOption.value?.copy() // recompose with the queued value
            return
        }
        if (buds.value.settings?.value(option) == value) return
        _pendingOption.value = write
        viewModelScope.launch {
            try {
                session.setOption(option, value)
                _error.value = null
                _savedOption.value = option
                savedJob?.cancel()
                savedJob = viewModelScope.launch { delay(1_500); _savedOption.value = null }
            } catch (e: Exception) {
                report(e)
            } finally {
                _pendingOption.value = null
                queuedOption?.let { queuedOption = null; setOption(it.option, it.value) }
            }
        }
    }

    // ---- Device profiles: recognising, adding, switching

    init {
        // Nothing is written unless the connected earbuds are recognised and shown (widget and tile included).
        session.writesAllowed = { _showsConnected.value }
        // Once the earbuds answered (chip read, or found unreadable): whose are they? Gone: forget which profile.
        viewModelScope.launch {
            buds.map { it.isReady && !it.isSilent && (it.chip != null || it.chipUnknown) }.distinctUntilChanged().collect { known ->
                if (known) resolveProfile() else if (!buds.value.isReady) earbudsGone()
            }
        }
        // Studio 2.1.4: HR earbuds list the TigerBuilder channel but never answer
        // on it. When the link is silent and both channels are listed, try the
        // other (SPP) channel by itself, once per link. Read-only probe; a
        // failure just leaves the manual check as it was.
        viewModelScope.launch {
            buds.map { it.isReady to it.isSilent }.distinctUntilChanged().collect { (ready, silent) ->
                if (!ready) { hrAutoTriedFor = null; return@collect }
                if (!silent) return@collect
                val address = link?.connectedAddress ?: return@collect
                if (hrAutoTriedFor == address) return@collect
                if (!HR.shouldAutoTryOtherChannel(
                        buds.value.chip?.name, link?.connectedUuids, raceSilent = true)) {
                    return@collect
                }
                hrAutoTriedFor = address
                runCatching { probeHR(autoFallback = true) }
            }
        }
    }

    /** The link's id of the connected earbuds: their Bluetooth address; demo mode has none, the name stands in. */
    private fun linkID(name: String): String? =
        if (link == null) "name:$name" else link.connectedAddress?.let { "bt:" + it.lowercase() }

    private fun resolveProfile() {
        val s = buds.value
        val name = (link?.state?.value as? SppLink.State.Ready)?.name ?: if (link == null) DemoMode.name else return
        // A real link always has an address when it is ready; without one nothing is recognised.
        val linkID = linkID(name) ?: return
        val chip = s.chip?.name
        when (val match = ProfileMatch.find(linkID, name, chip, _profiles.value)) {
            is ProfileMatch.Known, is ProfileMatch.Adopt -> {
                val id = if (match is ProfileMatch.Known) match.id else (match as ProfileMatch.Adopt).id
                updateProfile(id) { p ->
                    // The profile from older data ("My Earbuds") takes the earbuds' name when they claim it.
                    val named = if (p.nameIsAuto || p.isUnclaimed) p.copy(name = name, nameIsAuto = true) else p
                    // Interrupted name restore still recognises the pair;
                    // a restored name is never asked about again (2.1.2).
                    NameRestore.onSeen(named, name, s.nameMismatch).copy(
                        linkIDs = if (linkID in p.linkIDs) p.linkIDs else p.linkIDs + linkID,
                        chip = chip ?: p.chip, firmware = s.chip?.firmware ?: p.firmware,
                        fotaCompany = s.fotaCompany ?: p.fotaCompany,
                        lastSeen = System.currentTimeMillis(),
                    )
                }
                _connectedProfileID.value = id
                _newEarbuds.value = null
                if (_currentProfileID.value == id) {
                    // Reconnect of the shown pair: never keep the previous session's DSP values.
                    resetDspState(); updateShown(); refreshDsp(); return
                }
                if (isBusyWithEarbuds()) { resetDspState(); _switchOffer.value = id; updateShown(); return }
                switchProfile(id)
            }
            is ProfileMatch.Ask, ProfileMatch.New -> {
                resetDspState()
                _connectedProfileID.value = null
                updateShown()
                val candidates = CloneModels.candidates(chip)
                val new = NewEarbuds(linkID, name, chip, s.chip?.shortName,
                    detectedModel() ?: candidates.singleOrNull(), suggestion = null)
                // Earbuds the phone forgot and paired again get a new address only rarely on Android, but a pair
                // with the same name is suggested all the same; only one it may be assigned to, so "Yes" works.
                val fitting = profilesFor(new)
                val suggestion = (match as? ProfileMatch.Ask)?.id?.takeIf { id -> fitting.any { it.id == id } } ?: fitting.firstOrNull()?.id
                _newEarbuds.value = new.copy(suggestion = suggestion)
            }
        }
    }

    /** The connected earbuds' features, so their profile shows the same controls offline. */
    private fun rememberCapabilities() {
        val id = _connectedProfileID.value ?: return
        if (!_showsConnected.value) return
        val s = buds.value
        updateProfile(id) {
            it.copy(presetCount = availablePresets(s).size, hasSlots = s.customSlots != null,
                detectedModel = detectedModel()?.id, lastSeen = System.currentTimeMillis())
        }
    }

    private fun earbudsGone() {
        resetDspState()
        _connectedProfileID.value = null
        _newEarbuds.value = null
        _switchOffer.value = null
        updateShown()
    }

    /** A slot write or Find My Sound runs for the profile shown: no switching until it is done. */
    fun isBusyWithEarbuds(): Boolean = _pendingSlot.value != null || preview != null

    /** The profiles [new] may be assigned to: same chip, same model when both are known; likeliest first. */
    fun profilesFor(new: NewEarbuds): List<DeviceProfile> {
        val models = _profiles.value.mapNotNull { p ->
            val picked = cloneModelKey(p.chip)?.let { ui.getString("cloneModel.$it@${p.id}", null) }?.takeIf { CloneModels.model(it) != null }
            (picked ?: p.detectedModel)?.let { p.id to it }
        }.toMap()
        return ProfileMatch.candidates(new.bluetoothName, new.chip, new.model?.id, _profiles.value, models)
    }

    /** The name the card suggests, with a number when a profile has it already ("Pro 3", "Pro 3 (2)"). */
    fun suggestedName(new: NewEarbuds): String {
        val base = new.model?.name ?: new.bluetoothName
        val taken = _profiles.value.map { it.name }.toSet()
        if (base !in taken) return base
        return (2..99).map { "$base ($it)" }.firstOrNull { it !in taken } ?: base
    }

    fun addNewEarbuds(name: String) {
        val new = _newEarbuds.value ?: return
        val trimmed = name.trim().take(40)
        val profile = DeviceProfile(
            name = trimmed.ifEmpty { new.bluetoothName }, nameIsAuto = trimmed.isEmpty() || trimmed == new.bluetoothName,
            linkIDs = listOf(new.linkID), bluetoothName = new.bluetoothName, chip = new.chip,
            firmware = buds.value.chip?.firmware, fotaCompany = buds.value.fotaCompany, lastSeen = System.currentTimeMillis(),
        )
        setProfiles(_profiles.value + profile)
        _newEarbuds.value = null
        _connectedProfileID.value = profile.id
        switchProfile(profile.id)
    }

    /** The new earbuds are ones a profile already has (e.g. after pairing them again): they open that profile. */
    fun assignNewEarbuds(id: String) {
        val new = _newEarbuds.value ?: return
        // Never onto a profile of another chip or model (a Max profile on in-ears).
        if (profilesFor(new).none { it.id == id }) return
        updateProfile(id) {
            it.copy(linkIDs = if (new.linkID in it.linkIDs) it.linkIDs else it.linkIDs + new.linkID,
                bluetoothName = new.bluetoothName, chip = new.chip ?: it.chip, lastSeen = System.currentTimeMillis())
        }
        _newEarbuds.value = null
        _connectedProfileID.value = id
        switchProfile(id)
    }

    /** Shows another profile. Nothing is sent: its earbuds get their EQ when they connect. */
    fun switchProfile(id: String) {
        if (_profiles.value.none { it.id == id }) return
        if (isBusyWithEarbuds() && id != _currentProfileID.value) return
        _switchOffer.value = null
        val changed = _currentProfileID.value != id
        _currentProfileID.value = id
        profileStore.currentID = id
        if (changed) loadProfileData()
        // Back on the connected earbuds: the readers above run again (factory tunings, active EQ, slots).
        updateShown()
    }

    fun renameProfile(id: String, name: String) {
        val trimmed = name.trim().take(40)
        if (trimmed.isEmpty()) return
        updateProfile(id) { it.copy(name = trimmed, nameIsAuto = false) }
    }

    /** The profile of connected earbuds stays (it would come back as new earbuds at once). */
    fun canDeleteProfile(id: String): Boolean = id != _connectedProfileID.value

    fun deleteProfile(id: String) {
        if (!canDeleteProfile(id)) return
        setProfiles(_profiles.value.filter { it.id != id })
        profileStore.removeData(id)
        batteryLog.remove("profile:$id")
        if (_currentProfileID.value != id) return
        val next = _connectedProfileID.value ?: _profiles.value.firstOrNull()?.id
        if (next != null) switchProfile(next) else {
            _currentProfileID.value = null
            profileStore.currentID = null
            loadProfileData()
            updateShown()
        }
    }

    private fun setProfiles(list: List<DeviceProfile>) {
        _profiles.value = list
        profileStore.save(list)
    }

    private fun updateProfile(id: String, change: (DeviceProfile) -> DeviceProfile) {
        val list = _profiles.value
        val i = list.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
        val p = change(list[i])
        if (p != list[i]) setProfiles(list.toMutableList().also { it[i] = p })
    }

    /** Puts the shown profile's EQs, tuning, factory tunings and model choice in place. Sends nothing. */
    private fun loadProfileData() {
        // Undo belongs to the profile it was offered on: switching ends it
        // (finalising it) instead of undoing into the other profile.
        dismissUndo()
        // DSP/chime readings belong to the previous profile's buds: drop and re-read if shown.
        resetDspState()
        val id = _currentProfileID.value
        if (id != null && id == _connectedProfileID.value && buds.value.isReady) refreshDsp()
        store = CustomEQStore(app, isDemo, id ?: "none")
        prefs = profileStore.stockPrefs(id)
        queuedCurve = null
        _customEQs.value = store.load()
        _activeCustomID.value = store.activeID?.takeIf { a -> _customEQs.value.any { it.id == a } }
        _hearing.value = store.hearing
        _stockCurves.value = loadStock()
        _cloneModels.value = loadCloneModels()
        currentProfile()?.let { batteryLog.use("profile:${it.id}", it.bluetoothName) }
    }

    private fun report(e: Throwable) {
        if (e is BudsError.Blocked && e.reason == NOT_RECOGNISED) return
        _error.value = message(e)
    }

    fun message(e: Throwable): String {
        val c = getApplication<Application>()
        return when (e) {
            is BudsError.NotConnected -> c.getString(R.string.error_not_connected)
            is BudsError.Timeout -> c.getString(R.string.error_timeout)
            is BudsError.Rejected -> c.getString(R.string.error_rejected)
            is BudsError.VerificationFailed -> c.getString(R.string.error_not_applied)
            is BudsError.Blocked -> c.getString(R.string.error_blocked, e.reason)
            is BudsError.UnverifiedChip -> c.getString(R.string.error_unverified_chip, e.chip)
            is PEQError.Invalid -> c.getString(R.string.error_eq_invalid, e.message)
            is PEQError.LibraryRefused -> c.getString(R.string.error_eq_library)
            else -> e.message ?: e.toString()
        }
    }


    init {
        // Last in the class: every flow it reads is initialised by now.
        io.github.ilay33.airrepsstudio.widget.WidgetState.observe(this, app, viewModelScope)
    }

    companion object {
        const val UNDO_MILLIS = 10_000L
        const val MAX_NAME_LENGTH = 40
        const val MAX_EQS = 30

        /** CloneModels id of the Max V3 TB: the only model the experimental Max slot save is gated to. */
        const val MAX_V3_MODEL_ID = "tb-max-v3"
        private const val MAX_SLOT_BACKUP_KEY = "maxSlotBackup.v1"

        fun canWrite(s: BudsState) = s.isReady && s.writeAccess != WriteAccess.READ_ONLY

        /** The factory presets the buds have: all five on verified chips, else as many as their settings announce. */
        const val NOT_RECOGNISED = "earbuds not recognised yet"

        fun availablePresets(s: BudsState): List<EQPreset> =
            if (s.chip?.isVerified == true) EQPreset.entries
            else EQPreset.entries.take(s.settings?.eqPresetCount ?: EQPreset.entries.size)
    }
}

/** Debug builds: `adb shell am start -n io.github.ilay33.airrepsstudio.debug/io.github.ilay33.airrepsstudio.MainActivity --ez demo true`. */
/** Debug (`--ez demoHR true`): what simulated HR buds answer to `AT+CB` (serial line on purpose, it must be dropped). */
private const val DEMO_HR_ANSWER = "CB=03E,1\r\nCA=Pro 2 HR (Demo)\r\nCC=80,75,40\r\nCE=1\r\nSN=DEMO123\r\nVER=1.4.2\r\nOK\r\n"

object DemoMode {
    var enabled = false
    /** Debug: demo buds that look like an HR build (Airoha 1562, no Flycc settings) and answer the HR check. */
    var hr = false
    /** Debug: simulated Huilian earbuds in the report for unknown earbuds (no Bluetooth involved). */
    var huilian = false
    /** Debug: the simulated buds' name; for screenshots also hides the "Demo" badge when set (`--es demoName …`). */
    var name = "Demo-Buds"
    var screenshots = false
    /** Debug: the demo buds answer nothing (`--ez demoSilent true`), to see the "no answer" hint. */
    var silent = false
}

/** Key for the model choice: the chip family ("AB1562AE" from "AB1562AE_Earbuds"), or null without a chip name. */
fun cloneModelKey(chipName: String?): String? = chipName?.substringBefore('_')?.uppercase()?.takeIf { it.isNotEmpty() }
