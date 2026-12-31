package io.github.ilay33.airrepsstudio.race.protocol

import io.github.ilay33.airrepsstudio.race.device.CloneModels
import io.github.ilay33.airrepsstudio.race.device.Diagnostics
import io.github.ilay33.airrepsstudio.race.device.ExtraSetting
import io.github.ilay33.airrepsstudio.race.device.IdentityCheck
import io.github.ilay33.airrepsstudio.race.device.rawName
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareCatalog
import io.github.ilay33.airrepsstudio.race.firmware.FirmwareFileVerify
import io.github.ilay33.airrepsstudio.race.firmware.FotaChannel
import io.github.ilay33.airrepsstudio.race.firmware.FotaFlash
import io.github.ilay33.airrepsstudio.race.firmware.FotaPackageInfo
import io.github.ilay33.airrepsstudio.race.firmware.FotaProgress
import io.github.ilay33.airrepsstudio.race.firmware.InstalledFirmwareVerify
import io.github.ilay33.airrepsstudio.race.firmware.MaxFlash
import io.github.ilay33.airrepsstudio.race.firmware.MaxPreflight
import io.github.ilay33.airrepsstudio.race.firmware.NodCorrection
import io.github.ilay33.airrepsstudio.race.firmware.S52Channel
import io.github.ilay33.airrepsstudio.race.firmware.S52SoundRestore
import io.github.ilay33.airrepsstudio.race.firmware.S52Sounds
import io.github.ilay33.airrepsstudio.race.firmware.TestBuilds
import io.github.ilay33.airrepsstudio.race.firmware.TwoDevices
import io.github.ilay33.airrepsstudio.race.help.LabPacketConsole
import io.github.ilay33.airrepsstudio.race.sound.AirohaPEQ
import io.github.ilay33.airrepsstudio.race.sound.CustomSlot
import io.github.ilay33.airrepsstudio.race.sound.CustomSlotContent
import io.github.ilay33.airrepsstudio.race.sound.DspControls
import io.github.ilay33.airrepsstudio.race.sound.OldLayoutSlots
import io.github.ilay33.airrepsstudio.race.sound.PEQBand
import io.github.ilay33.airrepsstudio.race.sound.PEQSlots
import io.github.ilay33.airrepsstudio.race.sound.StockCurve
import io.github.ilay33.airrepsstudio.race.sound.TransparencyGain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

// State and commands for one pair of buds. Mirror of RaceKit/BudsSession.swift, UI-free.

/** Byte pipe to the buds: RFCOMM on the phone, a mock in tests, demo buds without Bluetooth. */
interface EarbudTransport {
    /** Called once the link can send, with raw received bytes (may hold partial or several frames), and on loss. */
    fun attach(listener: Listener)
    val isReady: Boolean

    /** Sends one complete frame. Implementations must refuse frames the guard does not allow. */
    fun write(frame: ByteArray)

    interface Listener {
        fun onReady()
        fun onData(bytes: ByteArray)
        fun onDisconnect()
    }
}

/** A transport that can open an auxiliary RFCOMM protocol channel for a session-owned read-only probe. */
interface ReadOnlyProtocolChannelProvider {
    val activeAddress: String?
    suspend fun openReadOnlyChannel(address: String, serviceUuid: String): ReadOnlyProtocolChannel
}

/** Raw channel I/O only. BudsSession validates frames, serializes exchanges, and matches protocol replies. */
interface ReadOnlyProtocolChannel : AutoCloseable {
    suspend fun write(frame: ByteArray)
    suspend fun read(timeoutMillis: Long): ByteArray?
    override fun close()
}

data class HuilianProbeAnswer(val cmd: Int, val label: String, val raw: ByteArray?, val payload: ByteArray?)
data class BluetrumProbeAnswer(val query: String, val label: String, val raw: ByteArray?)
data class HrProbeResult(val raw: String, val answer: Map<String, String>) {
    val isHR: Boolean get() = HR.isHR(answer)
}

class TransportException(message: String) : Exception(message)

sealed class BudsError(message: String) : Exception(message) {
    object NotConnected : BudsError("not connected")
    class Blocked(val reason: String) : BudsError("blocked: $reason")
    object Timeout : BudsError("no answer")
    object Rejected : BudsError("rejected")
    class VerificationFailed(val what: String) : BudsError(what)

    /** The buds report a chip the write commands were not verified on; the session stays read only. */
    class UnverifiedChip(val chip: String) : BudsError("chip $chip not verified")
}

/** What the buds report about themselves (NVKEY `0x1002` chip name, `0xFC06` firmware, read only). */
data class ChipInfo(val name: String, val firmware: String? = null) {
    /** Writes are allowed only for a verified family. */
    val isVerified: Boolean
        get() = if (name.all { it.code <= 0x7F }) {
            // ASCII fast path: case-insensitive prefix == uppercase() prefix,
            // without allocating the uppercased name on every access.
            VERIFIED_FAMILIES.any { name.startsWith(it, ignoreCase = true) }
        } else {
            VERIFIED_FAMILIES.any { name.uppercase().startsWith(it) }
        }

    /** Short form for the UI, e.g. "AB1571AM" from "AB1571AM_Earbuds". */
    val shortName: String get() = name.substringBefore('_')

    companion object {
        const val NAME_KEY = 0x1002
        const val FIRMWARE_KEY = 0xFC06

        /** Chip families whose write commands were verified on real buds (AB1571AM; Flycc treats AB157x alike). */
        val VERIFIED_FAMILIES = listOf("AB157")

        fun text(bytes: ByteArray): String? {
            var end = 0
            while (end < bytes.size && bytes[end].toInt() != 0) {
                if ((bytes[end].toInt() and 0xFF) !in 0x20..0x7E) return null
                end++
            }
            if (end == 0) return null
            return String(bytes, 0, end, Charsets.US_ASCII)
        }
    }
}

data class LogEntry(val time: Long, val direction: Direction, val text: String, val bytes: ByteArray) {
    enum class Direction { TX, RX, INFO }

    // Unique list key only; a counter avoids a SecureRandom UUID per packet.
    val id: String = "log-${counter.incrementAndGet()}"

    companion object {
        private val counter = java.util.concurrent.atomic.AtomicLong()
    }
}

/** How far this session may write: verified chip, another chip with the Flycc layout (experimental), or read only. */
enum class WriteAccess { VERIFIED, EXPERIMENTAL, READ_ONLY }

/**
 * Studio 2.5.2: on S705/S865 switching Hey Siri can drop the connection for
 * a few seconds. A drop this soon after a confirmed change is shown as that
 * reconnect, not a mystery disconnect. Simulated only - not tried on
 * hardware here.
 */
object HeySiriReconnect {
    const val WINDOW_MILLIS = 4_000L
    fun isWithin(confirmedAtMillis: Long?, droppedAtMillis: Long): Boolean =
        confirmedAtMillis != null &&
            droppedAtMillis - confirmedAtMillis in 0..WINDOW_MILLIS
}

data class BudsState(
    val isReady: Boolean = false,
    val battery: Battery? = null,
    val settings: DeviceSettings? = null,
    /** Chip name and firmware, read once per connection before anything is written. */
    val chip: ChipInfo? = null,
    /** Set when the chip could not be read; writes stay blocked then as well. */
    val chipUnknown: Boolean = false,
    /** The custom EQ curve currently on the buds (sent with `0x0E03`), null while a preset is active. */
    val customEQ: List<PEQBand>? = null,
    /** The four custom EQ slots stored on the buds, null until read on this connection. */
    val customSlots: List<CustomSlot>? = null,
    /**
     * Connected, but the buds answered nothing since: usually another device (FlyEQ on a computer or tablet, or
     * Flycc) holds their control channel. Clears itself, and everything is read, as soon as anything arrives.
     */
    val isSilent: Boolean = false,
    /** Firmware build (`0x1E08`), read once per connection after the chip; null when the buds do not answer it. */
    val buildInfo: BuildInfo? = null,
    /** The audio stream as last read ([BudsSession.readAudioLink]); null while nothing plays or when not answered. */
    val audioLink: AudioLink? = null,
    /** Set by the app: the model the user picked has its live EQ confirmed (`CloneModel.liveEQ`). */
    val liveEQUnlocked: Boolean = false,
    /** Transparency level in 0.01 dB ([TransparencyGain]), null until read or on chips without it. */
    val transparencyGain: Int? = null,
    /** The last `0x2100/09` info answer (payload from `09`): byte 1 is Flycc's project id ([CloneModels.detect]). */
    val deviceInfo: ByteArray? = null,
    /** FOTA company from AE info `0x1C09`, read once per connection; null until read or unanswered. */
    val fotaCompany: String? = null,
    /**
     * The link dropped within [HeySiriReconnect.WINDOW_MILLIS] of a confirmed
     * Hey Siri change (Studio 2.5.2): the reconnect UI names that reason
     * instead of a generic search. Clears on the next link.
     */
    val heySiriReconnecting: Boolean = false,
    /**
     * Last earbuds this session actually read (chip + firmware only, never
     * serial/MAC/custom name). Survives [BudsSession] link loss so a report
     * sent after the drop still names the earbuds (Studio 2.5.2).
     */
    val lastKnownChip: ChipInfo? = null,
    /**
     * The name copies on the earbuds (Bluetooth / LE / Apple, both buds)
     * disagree (Studio 2.5.3 nameMismatch): an update may have reset only
     * the phone-visible one. Null = not read / inconclusive, never guessed.
     * Kept apart from the reported Bluetooth name.
     */
    val nameMismatch: Boolean? = null,
    /** Bluetooth name as read from the earbuds (NVKEY 0xF203), null when unread. */
    val reportedBluetoothName: String? = null,
) {
    /** Borrowed TigerBuilder version number: no update offer or flash (see FirmwareCatalog). */
    val borrowsVersion: Boolean get() = FirmwareCatalog.borrowsVersion(fotaCompany)
    val noiseControl: NoiseControl? get() = settings?.noiseControl
    /** Whether this chip has the transparency level (firmware traced: AB1571 only). */
    val supportsTransparencyGain: Boolean get() = TransparencyGain.isSupported(chip)
    val eqPreset: EQPreset? get() = settings?.eqPreset

    /** The selected EQ group (1–5 factory presets, 6+ custom slots). */
    val eqSelection: Int? get() = settings?.eqSelection

    val writeAccess: WriteAccess
        get() {
            val chip = chip ?: return WriteAccess.READ_ONLY
            if (chip.isVerified) return WriteAccess.VERIFIED
            return if (settings?.looksLikeFlycc == true) WriteAccess.EXPERIMENTAL else WriteAccess.READ_ONLY
        }

    /**
     * Custom EQ (`0x0E03`): verified chips, unverified ones with the full AB1571AM settings layout, or an
     * experimental chip whose picked model has its live EQ confirmed ([liveEQUnlocked], e.g. the Max V3 TB).
     */
    val allowsCustomEQ: Boolean
        get() = chip?.isVerified == true || (chip != null && settings?.hasFullFlyccLayout == true) ||
            (writeAccess == WriteAccess.EXPERIMENTAL && liveEQUnlocked)
}

/**
 * One pair of buds. All state changes run on [scope] (the main thread in the app), so the state needs no locks.
 * Transport callbacks may come from any thread; they are moved onto [scope].
 */
class BudsSession(
    private val transport: EarbudTransport,
    private val scope: CoroutineScope,
    /** Re-read settings this often while connected (buds go quiet when idle). 0 = off. */
    var keepAliveMillis: Long = 30_000,
    var requestTimeoutMillis: Long = 3_000,
    /** Where the PEQ maths runs (off the main thread in the app). */
    private val compute: kotlin.coroutines.CoroutineContext = Dispatchers.Default,
) {
    private val _state = MutableStateFlow(BudsState())
    val state: StateFlow<BudsState> = _state.asStateFlow()
    private val _log = MutableStateFlow<List<LogEntry>>(emptyList())
    val log: StateFlow<List<LogEntry>> = _log.asStateFlow()
    // Before init attaches the transport: an unconfined scope can append during construction.
    private val logLock = Any()
    var logLimit = 500

    /**
     * Additive opt-out for the packet log: while false, entries are dropped
     * and their text/bytes are not even built (describe/redaction skipped).
     * Default true = today's behavior; the UI may set it false while no log
     * surface is visible, accepting a gap in the diagnostics log for that
     * span. Nothing in the session depends on the log being complete.
     */
    @Volatile var logEnabled: Boolean = true

    /** Called each time the link is ready and the first refresh finished (also after reconnects). */
    var onConnected: (() -> Unit)? = null

    /**
     * The app's say on writes: false while the connected earbuds are not recognised yet, or another device profile
     * is shown, so no path (screen, widget, tile) sends one profile's settings to other earbuds. Reads go on.
     */
    var writesAllowed: () -> Boolean = { true }

    /** Messages the buds sent on their own (nothing was waiting for them), newest last. */
    /** Messages the buds sent on their own (no request waiting for them), with the raw frame, newest last. */
    val unsolicited = ArrayDeque<Unsolicited>()

    data class Unsolicited(val time: Long, val message: FlyccMessage, val bytes: ByteArray)

    private val stream = RaceStream()

    private class Waiter(val match: (FlyccMessage) -> Boolean, val result: CompletableDeferred<FlyccMessage>)

    private val waiters = mutableListOf<Waiter>()
    /** One request owns the command/response channel until its matching reply or timeout. */
    private val requestLock = Mutex()

    /** One test-build command at a time, or one would take the other's report. */
    private val testCommandLock = Mutex()
    // A channel, not a deferred: on v1.9T1 a second report can follow
    // once the other earbud has had its say (saved state unknown first).
    private var pendingNodReports: Channel<NodCorrection.Report>? = null
    private var pendingTwoDevicesLine: CompletableDeferred<TwoDevices.Line>? = null

    private val _twoDevicesLog = MutableStateFlow<List<TwoDevices.Line>>(emptyList())

    /** Every `0D 44` two-devices line heard on this connection, newest last (capped). */
    val twoDevicesLog: StateFlow<List<TwoDevices.Line>> = _twoDevicesLog.asStateFlow()

    fun clearTwoDevicesLog() {
        _twoDevicesLog.value = emptyList()
    }

    /** Mark this moment in the two-devices log: play was pressed and
     * the sound did not move. Local only, nothing is sent. */
    fun markTwoDevicesPlayDidntMove() {
        _twoDevicesLog.update { log ->
            (log + TwoDevices.markerLine()).takeLast(TWO_DEVICES_LOG_LIMIT)
        }
    }
    private var keepAlive: Job? = null
    private var refreshTask: Deferred<Unit>? = null
    private var batteryTask: Deferred<Unit>? = null
    private var chipTask: Deferred<Unit>? = null
    /** Any packet arrived since the link became ready. */
    private var heardOnThisLink = false

    /** NVKEY answers do not name their key, so NVKEY reads run one after another (never two in flight). */
    private val nvkeyLock = Mutex()

    /**
     * User-started Huilian read-only probe: basic + extended setting reads only
     * (allowlisted [Huilian.Guard] frames; the StarFun auth handshake runs only in
     * the experimental write path). Positive SDP identity is mandatory before any
     * SPP channel is opened. Identity/settings: [Huilian.parseSettings].
     */
    suspend fun probeHuilian(address: String, serviceUuids: List<String>?): List<HuilianProbeAnswer> =
        requestLock.withLock {
            if (!Huilian.looksLikeHuilian(serviceUuids)) throw BudsError.Blocked("Huilian service identifiers not confirmed")
            val provider = transport as? ReadOnlyProtocolChannelProvider
                ?: throw TransportException("read-only protocol channel unavailable")
            provider.openReadOnlyChannel(address, Huilian.SPP_UUID).use { channel ->
                Huilian.allProbeReads.map { (cmd, label) ->
                    var (raw, payload) = huilianExchange(channel, Huilian.readFrame(cmd), cmd)
                    // Studio 2.1.4: ask a second time before giving up. The model
                    // read is the identification ask; a silent first answer is not
                    // yet a verdict on these earbuds, so it is asked once more on
                    // the same channel. Other reads keep their single ask.
                    if (cmd == 0x03 && payload == null) {
                        val (rawAgain, payloadAgain) =
                            huilianExchange(channel, Huilian.readFrame(cmd), cmd)
                        if (payloadAgain != null) { raw = rawAgain; payload = payloadAgain }
                    }
                    HuilianProbeAnswer(cmd, label, raw, payload)
                }
            }
        }

    private fun huilianRandomAscii(len: Int): ByteArray {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val random = java.security.SecureRandom()
        return ByteArray(len) { chars[random.nextInt(chars.length)].code.toByte() }
    }

    /** StarFun auth (Studio handshakeAndRead steps 1-2). Throws before any write on mismatch. */
    private suspend fun huilianHandshake(channel: ReadOnlyProtocolChannel) {
        // Studio 2.1.4: a silent first ask is asked once more (fresh handshake)
        // before giving up, and the earbuds are not blamed for it. A wrong or
        // unverifiable answer is never retried.
        for (attempt in 0..1) {
            val hs = Huilian.handshake { huilianRandomAscii(it) }
            if (!Huilian.WriteGuard.check(hs.first) || !Huilian.WriteGuard.check(hs.second)) {
                throw BudsError.Blocked("Huilian handshake allowlist")
            }
            val firstReply = huilianExchangeFrame(channel, hs.first, 0x01)
            if (firstReply == null) {
                if (attempt == 0) continue
                throw BudsError.Blocked(
                    "No answer from the earbuds after asking twice. Nothing was modified.")
            }
            if (!hs.firstOk(firstReply)) {
                throw BudsError.Blocked("Device did not answer the Huilian StarFun handshake. Nothing was modified.")
            }
            val secondReply = huilianExchangeFrame(channel, hs.second, 0x02)
                ?: throw BudsError.Blocked("Huilian verification: no answer. Nothing was modified.")
            if (!hs.verify(secondReply)) throw BudsError.Blocked("Huilian LFSR verification mismatch. Nothing was modified.")
            return
        }
    }

    /** Sends one guarded Huilian frame; returns raw bytes + reply payload (null = no complete reply). */
    private suspend fun huilianExchange(
        channel: ReadOnlyProtocolChannel, frame: ByteArray, cmd: Int,
    ): Pair<ByteArray?, ByteArray?> {
        if (!Huilian.Guard.check(frame) && !Huilian.WriteGuard.check(frame) &&
            !HuilianEq.guardCheck(frame)) {
            throw BudsError.Blocked("Huilian frame allowlist")
        }
        channel.write(frame)
        val reader = Huilian.ReplyReader()
        val raw = java.io.ByteArrayOutputStream()
        var payload: ByteArray? = null
        var deadline = System.nanoTime() + Huilian.TIMEOUT_MS * 1_000_000
        while (System.nanoTime() < deadline && raw.size() < 8192) {
            val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(1)
            val bytes = channel.read(left) ?: break
            raw.write(bytes, 0, minOf(bytes.size, 8192 - raw.size()))
            if (payload == null) {
                payload = reader.feed(bytes, cmd)
                if (payload != null) deadline = System.nanoTime() + 200_000_000
            }
        }
        return raw.toByteArray().takeIf { it.isNotEmpty() } to payload
    }

    private suspend fun huilianExchangeFrame(
        channel: ReadOnlyProtocolChannel, frame: ByteArray, cmd: Int,
    ): ByteArray? {
        if (!Huilian.WriteGuard.check(frame)) throw BudsError.Blocked("Huilian frame allowlist")
        channel.write(frame)
        val reader = Huilian.ReplyReader()
        var deadline = System.nanoTime() + Huilian.TIMEOUT_MS * 1_000_000
        while (System.nanoTime() < deadline) {
            val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(1)
            val bytes = channel.read(left) ?: break
            reader.feedFrame(bytes, cmd)?.let { return it }
        }
        return null
    }

    /**
     * One experimental Huilian write. Gate, in order: known family re-probed on this
     * channel (model/product), explicit confirmation for that identity, exact-shape
     * allowlist, read-before, write, read-back verify where the protocol allows.
     * Any failure throws and stops — the write is never retried.
     */
    suspend fun writeHuilian(
        address: String, serviceUuids: List<String>?,
        confirmation: ExperimentalConfirmation?, spec: Huilian.WriteSpec,
    ): Huilian.Settings = requestLock.withLock {
        if (!Huilian.looksLikeHuilian(serviceUuids)) throw BudsError.Blocked("Huilian service identifiers not confirmed")
        if (!Huilian.WriteGuard.check(spec.frame)) throw BudsError.Blocked("Huilian write allowlist")
        val provider = transport as? ReadOnlyProtocolChannelProvider
            ?: throw TransportException("read-only protocol channel unavailable")
        provider.openReadOnlyChannel(address, Huilian.SPP_UUID).use { channel ->
            huilianHandshake(channel)
            suspend fun read(cmd: Int) = huilianExchange(channel, Huilian.readFrame(cmd), cmd).second
            val before = Huilian.parseSettings(mapOf(
                0x03 to read(0x03), 0x04 to read(0x04), spec.readCmd to read(spec.readCmd)))
            ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.HUILIAN, before.identity)
            val writeCmd = spec.frame[1].toInt() and 0xFF
            val (_, ack) = huilianExchange(channel, spec.frame, writeCmd)
            if (ack != null && ack.isNotEmpty()) {
                val status = ack[0].toInt() and 0xFF
                if (status != 0 && status != 1) {
                    throw BudsError.VerificationFailed("Huilian write rejected (status 0x${status.toString(16)}). Stopped.")
                }
            }
            val afterPayload = read(spec.readCmd)
            if (spec.expectedByte != null) {
                val actual = afterPayload?.firstOrNull()?.toInt()?.and(0xFF)
                val ok = actual == spec.expectedByte ||
                    (spec.readCmd == 0x59 && spec.expectedByte == 3 && actual == 5)
                if (!ok) throw BudsError.VerificationFailed(
                    "Huilian read-back mismatch (expected ${spec.expectedByte}, got ${actual ?: "no answer"}). Stopped, not retried.")
            }
            val payloads = mutableMapOf<Int, ByteArray?>()
            for ((cmd, _) in Huilian.allProbeReads) payloads[cmd] = read(cmd)
            Huilian.parseSettings(payloads)
        }
    }

    /** Saved Huilian sound; [checked] false = earbuds kept nothing readable to verify. */
    data class HuilianSaveResult(
        val settings: Huilian.Settings, val checked: Boolean, val builtOnOriginal: Boolean)

    /**
     * Save own sound on Huilian earbuds: read caps + stored file first
     * (layout = where fixed bands sit; refuse when fixed bands are
     * unknown rather than guessing), fit curve to those bands, write
     * StarFun UDEQ form sending every packet whatever the earbuds answer
     * (stopping halfway left half a file), then read back and verify
     * what was kept before choosing the custom preset. With
     * [buildOnOriginal] (Studio 2.7.0, on by default) the curve is
     * added to the maker's factory sound read from EQ2P; a maker sound
     * that cannot be read whole is never built on, the curve then goes
     * on its own. After a refusal the stored file is re-read before
     * failure is reported (Studio 2.6.0): a refusal with nothing
     * readable back is "unchecked", not failure.
     */
    suspend fun saveHuilianEq(
        address: String, serviceUuids: List<String>?,
        confirmation: ExperimentalConfirmation?,
        curve: List<PEQBand>, preGainDb: Double = 0.0,
        buildOnOriginal: Boolean = true,
    ): HuilianSaveResult = requestLock.withLock {
        if (!Huilian.looksLikeHuilian(serviceUuids)) throw BudsError.Blocked("Huilian service identifiers not confirmed")
        val provider = transport as? ReadOnlyProtocolChannelProvider
            ?: throw TransportException("read-only protocol channel unavailable")
        provider.openReadOnlyChannel(address, Huilian.SPP_UUID).use { channel ->
            huilianHandshake(channel)
            suspend fun read(cmd: Int) = huilianExchange(channel, Huilian.readFrame(cmd), cmd).second
            val before = Huilian.parseSettings(mapOf(
                0x03 to read(0x03), 0x04 to read(0x04), 0x92 to read(0x92)))
            ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.HUILIAN, before.identity)
            val caps = before.customEqCaps
                ?: throw BudsError.Blocked("These earbuds did not say they take an own sound. Nothing was modified.")
            suspend fun readFile(): ByteArray? {
                val lenPayload = huilianExchange(channel, HuilianEq.readLengthFrame(), 0x93).second
                    ?: return null
                if (lenPayload.size < 4) return null
                val total = (lenPayload[0].toInt() and 0xFF) or
                    ((lenPayload[1].toInt() and 0xFF) shl 8) or
                    ((lenPayload[2].toInt() and 0xFF) shl 16) or
                    ((lenPayload[3].toInt() and 0xFF) shl 24)
                if (total == 0 || total > 16384) return null
                val file = ByteArray(total)
                var received = 0
                var packet = 0
                while (received < total) {
                    val wanted = minOf(200, total - received)
                    val part = huilianExchange(channel, HuilianEq.readChunkFrame(wanted, packet), 0x94)
                        .second?.drop(1)?.take(wanted)?.toByteArray()
                    if (part == null || part.isEmpty()) return null
                    part.copyInto(file, received)
                    received += part.size
                    packet++
                }
                return file
            }
            val existing = readFile()?.let { HuilianEq.parse(it, caps) }
            val layout = existing?.layout
            if (caps.hasFixedBands && layout == null) throw BudsError.Blocked(
                "Could not read where these earbuds' fixed bands sit, so the sound was not saved.")
            // Maker's factory sound from EQ2P (read-only C0 83).
            suspend fun readFlash(addr: Int, length: Int): ByteArray? {
                val out = java.io.ByteArrayOutputStream()
                var at = addr
                while (out.size() < length) {
                    val wanted = minOf(200, length - out.size())
                    val payload = huilianExchange(
                        channel, HuilianMaker.readFlashFrame(at, wanted), 0x83).second
                        ?: return null
                    if (payload.size < 8 + wanted) return null
                    val echoedAddr = (payload[0].toInt() and 0xFF) or
                        ((payload[1].toInt() and 0xFF) shl 8) or
                        ((payload[2].toInt() and 0xFF) shl 16) or
                        ((payload[3].toInt() and 0xFF) shl 24)
                    val echoedLen = (payload[4].toInt() and 0xFF) or
                        ((payload[5].toInt() and 0xFF) shl 8) or
                        ((payload[6].toInt() and 0xFF) shl 16) or
                        ((payload[7].toInt() and 0xFF) shl 24)
                    if (echoedAddr != at || echoedLen != wanted) return null
                    out.write(payload, 8, wanted)
                    at += wanted
                }
                return out.toByteArray()
            }
            val maker = if (!buildOnOriginal) null else runCatching {
                val index = readFlash(HuilianMaker.INDEX_ADDRESS, HuilianMaker.INDEX_BYTES)
                val eq2p = index?.let { HuilianMaker.eq2pPartition(it) }
                if (eq2p == null) null else {
                    val head = readFlash(eq2p.offset, HuilianMaker.HEAD_BYTES)
                    val range = head?.let { HuilianMaker.firstList(it) }
                    if (head == null || range == null) null else {
                        val rest = if (range.last + 1 <= head.size) ByteArray(0)
                            else readFlash(eq2p.offset + head.size, range.last + 1 - head.size)
                        if (rest == null) null else HuilianMaker.parse(head + rest)
                    }
                }
            }.getOrNull()
            val combined = maker?.let { HuilianMaker.bandsOnTop(it, curve, caps, layout) }
            val bands = combined?.bands ?: HuilianEq.bandsFor(curve, caps, layout).first
            val level = combined?.let {
                maxOf(HuilianMaker.LOWEST_LEVEL_DB, it.gainDb) } ?: (existing?.preGain ?: preGainDb)
            val file = HuilianEq.build(level, bands, caps, layout)
            var refusal = 0
            for (frame in HuilianEq.saveFrames(file)) {
                val ack = huilianExchange(channel, frame, 0xA4).second
                val status = ack?.firstOrNull()?.toInt()?.and(0xFF) ?: 0
                if (refusal == 0) refusal = status
                delay(500)
            }
            // Re-read before reporting failure (Studio 2.6.0): a refusal
            // is sometimes answered while the file was kept anyway.
            var saved: HuilianEq.EqFile? = null
            var answered = false
            for (attempt in 0 until 3) {
                if (attempt > 0) delay(500)
                huilianExchange(channel, HuilianEq.readLengthFrame(), 0x93)
                delay(500)
                val raw = readFile()
                if (raw != null) answered = true
                saved = raw?.let { HuilianEq.parse(it, caps) }
                if (HuilianEq.verify(saved?.bands, bands)) break
            }
            val kept = HuilianEq.verify(saved?.bands, bands) &&
                (!caps.supportsPreGain || saved?.preGain == null ||
                    kotlin.math.abs(saved.preGain!! - level) < 0.01)
            if (!kept && answered) {
                throw BudsError.VerificationFailed(
                    if (refusal != 0) "The earbuds refused to store the sound (status 0x${refusal.toString(16)}). Save again to put it right."
                    else "The earbuds did not keep the saved sound. Save again to put it right.")
            }
            val preset = Huilian.eqPresetSpec(HuilianEq.CUSTOM_PRESET_ID)
            huilianExchange(channel, preset.frame, 0xA0)
            val payloads = mutableMapOf<Int, ByteArray?>()
            for ((cmd, _) in Huilian.allProbeReads) payloads[cmd] = read(cmd)
            HuilianSaveResult(Huilian.parseSettings(payloads),
                checked = kept, builtOnOriginal = combined != null)
        }
    }

    /**
     * User-started HR identity probe: `AT+CB` first, then the extended setting
     * reads. Studio 2.3.3: the first correct answer line is accepted even when
     * the `CB=` version line arrives late (see [HR.isHR]); it is still read
     * when it comes. Serials are never requested and are dropped by [HR.parse].
     */
    suspend fun probeHr(serviceUuids: List<String>?): HrProbeResult = requestLock.withLock {
        val chipName = _state.value.chip?.name
        if (!HR.mightBeHR(chipName, serviceUuids)) throw BudsError.Blocked("HR chip/SPP eligibility not confirmed")
        probeHrLocked()
    }

    /**
     * Studio 2.1.4 auto-fallback: the TigerBuilder channel is listed but the
     * earbuds never answered on it ([BudsState.isSilent]), so the other (SPP)
     * channel is tried by itself. Read-only, same allowlist as [probeHr];
     * eligibility is re-checked here, not only by the caller.
     */
    suspend fun probeHrOtherChannel(serviceUuids: List<String>?): HrProbeResult = requestLock.withLock {
        val s = _state.value
        if (!HR.shouldAutoTryOtherChannel(s.chip?.name, serviceUuids, s.isSilent)) {
            throw BudsError.Blocked("HR other-channel eligibility not confirmed")
        }
        probeHrLocked()
    }

    private suspend fun probeHrLocked(): HrProbeResult {
        val provider = transport as? ReadOnlyProtocolChannelProvider
            ?: throw TransportException("read-only protocol channel unavailable")
        val address = provider.activeAddress
            ?: throw TransportException("connected device address unavailable")
        return provider.openReadOnlyChannel(address, HR.SPP_UUID).use { channel ->
            val raw = StringBuilder()
            for (cmd in HRControls.probeReads) {
                val frame = HRControls.readFrame(cmd)
                if (!HR.Guard.check(frame)) throw BudsError.Blocked("HR read allowlist")
                channel.write(frame)
                val key = cmd.removePrefix("AT+") + "="
                var deadline = System.nanoTime() + HR.TIMEOUT_MS * 1_000_000
                while (System.nanoTime() < deadline && raw.length < 8192) {
                    val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(1)
                    val bytes = channel.read(left) ?: break
                    raw.append(String(bytes, Charsets.US_ASCII))
                    if (HR.parse(raw.toString()).containsKey(key.dropLast(1))) break
                    // Studio 2.3.3: do not wait only for the CB= version line;
                    // the first correct answer line accepts the handshake, and
                    // a late CB= is picked up by the reads that follow.
                    if (cmd == "AT+CB" && HR.handshakeAccepted(raw.toString())) break
                }
                if (cmd == "AT+CB" && !HR.handshakeAccepted(raw.toString())) break
            }
            // Accepted on another line but CB= still has not arrived: give the
            // late version line one more window, sending nothing new. Without
            // it the buds are still HR, only the write identity stays unknown.
            if (HR.handshakeAccepted(raw.toString()) &&
                !HR.parse(raw.toString()).containsKey("CB")
            ) {
                val deadline = System.nanoTime() + HR.TIMEOUT_MS * 1_000_000
                while (System.nanoTime() < deadline && raw.length < 8192) {
                    val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(1)
                    val bytes = channel.read(left) ?: break
                    raw.append(String(bytes, Charsets.US_ASCII))
                    if (HR.parse(raw.toString()).containsKey("CB")) break
                }
            }
            HrProbeResult(raw.toString(), HR.parse(raw.toString()))
        }
    }

    /**
     * Experimental HR writes (one or a complementary pair, in order). Gate: known family
     * re-probed on this channel, explicit confirmation for that identity, exact-shape
     * allowlist, read-before, write, read-back verify. Failure stops; never retried.
     */
    suspend fun writeHr(
        serviceUuids: List<String>?,
        confirmation: ExperimentalConfirmation?, specs: List<HRControls.WriteSpec>,
    ): Map<String, String> = requestLock.withLock {
        val chipName = _state.value.chip?.name
        // Also the 2.1.4 other-channel case: TigerBuilder listed but silent,
        // HR found on SPP. Identity is still re-probed and confirmed below.
        if (!HR.mightBeHR(chipName, serviceUuids) &&
            !HR.shouldAutoTryOtherChannel(chipName, serviceUuids, _state.value.isSilent)) {
            throw BudsError.Blocked("HR chip/SPP eligibility not confirmed")
        }
        if (specs.isEmpty() || specs.any { !HRControls.WriteGuard.check(it.frame) }) {
            throw BudsError.Blocked("HR write allowlist")
        }
        val provider = transport as? ReadOnlyProtocolChannelProvider
            ?: throw TransportException("read-only protocol channel unavailable")
        val address = provider.activeAddress
            ?: throw TransportException("connected device address unavailable")
        provider.openReadOnlyChannel(address, HR.SPP_UUID).use { channel ->
            suspend fun exchange(frame: ByteArray, wantKey: String?): Map<String, String> {
                channel.write(frame)
                val raw = StringBuilder()
                var deadline = System.nanoTime() + HR.TIMEOUT_MS * 1_000_000
                while (System.nanoTime() < deadline && raw.length < 8192) {
                    val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(1)
                    val bytes = channel.read(left) ?: break
                    raw.append(String(bytes, Charsets.US_ASCII))
                    val parsed = HR.parse(raw.toString())
                    if (wantKey == null || parsed.containsKey(wantKey)) return parsed
                }
                return HR.parse(raw.toString())
            }
            val identityAnswer = exchange(HR.READ_STATUS, "CB")
            val identity = HRControls.knownFamily(chipName, identityAnswer)
            ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.HR, identity)
            var latest = identityAnswer
            for (spec in specs) {
                // Read-before (also proves the key answers on this hardware).
                if (spec.readKey in listOf("CA", "CC", "CD", "CE", "CF", "CG", "CH", "CI", "CJ", "CK", "CL", "CO")) {
                    val readFrame = HRControls.readFrame("AT+" + spec.readKey)
                    if (!HR.Guard.check(readFrame)) throw BudsError.Blocked("HR read allowlist")
                    latest = latest + exchange(readFrame, spec.readKey)
                }
                latest = latest + exchange(spec.frame, spec.readKey)
                // Read-back verify where the protocol allows (YES/NO/VAD/HEAD have no read).
                if (spec.expected != null &&
                    spec.readKey in listOf("CA", "CD", "CE", "CF", "CG", "CH", "CI", "CJ", "CK", "CL", "CO")
                ) {
                    val readFrame = HRControls.readFrame("AT+" + spec.readKey)
                    val back = exchange(readFrame, spec.readKey)
                    latest = latest + back
                    val actual = back[spec.readKey]?.trim()
                    if (actual != spec.expected) throw BudsError.VerificationFailed(
                        "HR read-back mismatch for ${spec.readKey} (expected ${spec.expected}, got ${actual ?: "no answer"}). Stopped, not retried.")
                }
            }
            latest
        }
    }

    /** User-started Bluetrum read-only probe (EQ caps, ANC presence, DRC, AEC). FOT magic never sent. */
    suspend fun probeBluetrum(address: String): List<BluetrumProbeAnswer> = requestLock.withLock {
        val provider = transport as? ReadOnlyProtocolChannelProvider
            ?: throw TransportException("read-only protocol channel unavailable")
        provider.openReadOnlyChannel(address, Bluetrum.SPP_UUID).use { channel ->
            Bluetrum.probeReads.map { (frame, label) ->
                if (!Bluetrum.Guard.check(frame)) throw BudsError.Blocked("Bluetrum read allowlist")
                BluetrumProbeAnswer(String(frame, Charsets.US_ASCII), label,
                    bluetrumExchange(channel, frame) { Bluetrum.describe(label, it) != null })
            }
        }
    }

    private suspend fun bluetrumExchange(
        channel: ReadOnlyProtocolChannel, frame: ByteArray, complete: (ByteArray) -> Boolean,
    ): ByteArray? {
        if (!Bluetrum.Guard.check(frame) && !BluetrumControls.WriteGuard.check(frame)) {
            throw BudsError.Blocked("Bluetrum frame allowlist")
        }
        channel.write(frame)
        val raw = java.io.ByteArrayOutputStream()
        // Absolute cap: the 150 ms trailing grace starts once, when the reply
        // first looks complete. Resetting it on every complete-looking chunk
        // let a streaming device hold the exchange (and grow raw) forever.
        val hardDeadline = System.nanoTime() + (Bluetrum.TIMEOUT_MS + 150) * 1_000_000
        var deadline = System.nanoTime() + Bluetrum.TIMEOUT_MS * 1_000_000
        var graceStarted = false
        while (System.nanoTime() < deadline && raw.size() < 8192) {
            val left = ((deadline - System.nanoTime()) / 1_000_000).coerceAtLeast(1)
            val bytes = channel.read(left) ?: break
            raw.write(bytes, 0, minOf(bytes.size, 8192 - raw.size()))
            if (!graceStarted && complete(raw.toByteArray())) {
                graceStarted = true
                deadline = minOf(hardDeadline, System.nanoTime() + 150_000_000)
            }
        }
        return raw.toByteArray().takeIf { it.isNotEmpty() }
    }

    /**
     * One experimental Bluetrum write (ANC / live EQ / AEC, all RAM-only). Gate: known
     * family re-probed on this channel, explicit confirmation, exact-shape allowlist,
     * ACK or read-back verify. Failure stops; never retried. FOT magic stays blocked.
     */
    suspend fun writeBluetrum(
        address: String, confirmation: ExperimentalConfirmation?, frame: ByteArray,
    ): BluetrumControls.Settings = requestLock.withLock {
        if (!BluetrumControls.WriteGuard.check(frame)) throw BudsError.Blocked("Bluetrum write allowlist")
        val provider = transport as? ReadOnlyProtocolChannelProvider
            ?: throw TransportException("read-only protocol channel unavailable")
        provider.openReadOnlyChannel(address, Bluetrum.SPP_UUID).use { channel ->
            suspend fun read(label: String): ByteArray? {
                val (f, _) = Bluetrum.probeReads.first { it.second == label }
                return bluetrumExchange(channel, f) { Bluetrum.describe(label, it) != null }
            }
            val before = BluetrumControls.parseSettings(
                read("EQ"), read("Noise control"), read("Dynamic range (DRC)"), read("Call mic / AEC"))
            ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.BLUETRUM, before.identity)
            val isAnc = frame.size == 16 && frame[0] == 0x41.toByte()
            val isEq = frame.size >= 26 && frame[0] == 0x45.toByte()
            val reply = bluetrumExchange(channel, frame) { bytes ->
                when {
                    isAnc -> BluetrumControls.parseAncAck(bytes) != null
                    isEq -> BluetrumControls.parseEqAck(bytes) != null
                    else -> BluetrumControls.isAecOk(bytes)
                }
            }
            val ackOk = when {
                reply == null -> null
                isAnc -> BluetrumControls.parseAncAck(reply)
                isEq -> BluetrumControls.parseEqAck(reply)
                else -> BluetrumControls.isAecOk(reply)
            }
            if (ackOk != true) throw BudsError.VerificationFailed(
                "Bluetrum write was not acknowledged. Stopped, not retried.")
            // Read-back: AEC params must match what was written; EQ/ANC have no mode read.
            if (!isAnc && !isEq) {
                val back = read("Call mic / AEC")?.let { Bluetrum.parseAec(it) }
                val want = Bluetrum.parseAec(frame + byteArrayOf(0))
                if (back == null || want == null || back != want) throw BudsError.VerificationFailed(
                    "Bluetrum AEC read-back mismatch. Stopped, not retried.")
            }
            BluetrumControls.parseSettings(
                read("EQ"), read("Noise control"), read("Dynamic range (DRC)"), read("Call mic / AEC"))
        }
    }

    init {
        transport.attach(object : EarbudTransport.Listener {
            override fun onReady() { scope.launch { linkReady() } }
            override fun onData(bytes: ByteArray) { scope.launch { receive(bytes) } }
            override fun onDisconnect() { scope.launch { linkLost() } }
        })
        if (transport.isReady) scope.launch { linkReady() }
    }

    // ---- Public API

    /** Reads device info (incl. battery) and all settings, as Flycc does on connect. Concurrent calls share one read. */
    suspend fun refresh() {
        refreshTask?.let { return it.await() }
        val task = scope.async {
            ensureChip()
            readBattery()
            readSettings()
            readBuildInfoOnce()
            readFotaCompanyOnce()
            Unit
        }
        refreshTask = task
        try { task.await() } finally { if (refreshTask === task) refreshTask = null }
    }

    /** Reads only the device info (battery levels and the case lid). Concurrent calls share one read. */
    suspend fun readBattery() {
        batteryTask?.let { return it.await() }
        val task = scope.async {
            val info = request(FlyccCommand.requestInfo()) { it is FlyccMessage.Info } as FlyccMessage.Info
            FlyccMessage.batteryFromInfo(info.data)?.let { b -> _state.update { it.copy(battery = b) } }
            Unit
        }
        batteryTask = task
        try { task.await() } finally { if (batteryTask === task) batteryTask = null }
    }

    suspend fun readSettings(): DeviceSettings {
        val msg = request(FlyccCommand.requestSettings()) { it is FlyccMessage.Settings } as FlyccMessage.Settings
        _state.update { it.copy(settings = msg.settings) }
        return msg.settings
    }

    private var buildInfoRead = false

    /** Reads the firmware build once per connection (read only; buds that do not answer it are asked once). */
    private suspend fun readBuildInfoOnce() {
        if (buildInfoRead || _state.value.chip == null) return
        buildInfoRead = true
        val msg = runCatching {
            request(FlyccCommand.requestBuildInfo(), 1_500) { it is FlyccMessage.Other && it.packet.id == RaceID.BUILD_INFO }
        }.getOrNull() as? FlyccMessage.Other
        msg?.let { m -> _state.update { it.copy(buildInfo = BuildInfo.parse(m.packet.payload)) } }
    }

    private var fotaCompanyRead = false

    /**
     * Reads the FOTA company once per connection (AE info `0x1C09`, read
     * only, exact shape already allowlisted for the S52 check; buds that
     * do not answer it are asked once). A company naming no TigerBuilder
     * project means the version number is borrowed (see FirmwareCatalog).
     */
    private suspend fun readFotaCompanyOnce() {
        if (fotaCompanyRead || _state.value.chip == null) return
        fotaCompanyRead = true
        val msg = runCatching {
            request(RaceFrame.encode(RaceType.COMMAND, S52Sounds.CMD_AE_INFO, bytesOf(0x01, 0xFF)), 1_500) {
                it is FlyccMessage.Other && it.packet.id == S52Sounds.CMD_AE_INFO &&
                    it.packet.type == RaceType.INDICATION
            }
        }.getOrNull() as? FlyccMessage.Other
        val company = msg?.let { S52Sounds.parseAeInfo(it.packet.payload).first }
        if (company != null) _state.update { it.copy(fotaCompany = company) }
    }

    /** Borrowed-version refusal, after a last chance to read the company. */
    private suspend fun requireNotBorrowed() {
        readFotaCompanyOnce()
        val company = _state.value.fotaCompany
        if (FirmwareCatalog.borrowsVersion(company))
            throw BudsError.Blocked(FirmwareCatalog.borrowedVersionReason(company))
    }

    /**
     * Reads codec, bit rate and latency of the audio stream (read only). Null while nothing plays (the buds answer
     * with status 1 then) or when they do not support it.
     */
    suspend fun readAudioLink(): AudioLink? {
        if (!_state.value.isReady) return null
        val msg = runCatching {
            request(FlyccCommand.requestAudioLink(), 1_500) { it is FlyccMessage.Other && it.packet.id == RaceID.AUDIO_LINK }
        }.getOrNull() as? FlyccMessage.Other
        val link = msg?.let { AudioLink.parse(it.packet.payload) }
        _state.update { it.copy(audioLink = link) }
        return link
    }

    /** Reads the transparency level (`0x0901` module 7, read only). */
    suspend fun readTransparencyGain(): Int? {
        val s = _state.value
        if (!s.isReady || !s.supportsTransparencyGain) return null
        val msg = runCatching {
            request(TransparencyGain.readFrame(), 1_500) {
                it is FlyccMessage.Other && it.packet.id == RaceID.EQ_CURRENT && it.packet.type == RaceType.RESPONSE &&
                    it.packet.payload.size >= 2 && it.packet.payload.u8(0) == 7
            }
        }.getOrNull() as? FlyccMessage.Other
        val g = msg?.let { TransparencyGain.parseRead(it.packet.payload) } ?: return _state.value.transparencyGain
        _state.update { it.copy(transparencyGain = g) }
        return g
    }

    /** Sets the transparency level (RAM; the buds store it on power-off) and verifies it by reading it back. */
    suspend fun setTransparencyGain(centi: Int) {
        checkWritable()
        // Only in transparency: the buds apply the gain to the mode that plays (and store it for that mode on power-off).
        val s = _state.value
        if (!s.supportsTransparencyGain || !TransparencyGain.isAllowed(centi) || s.noiseControl != NoiseControl.TRANSPARENCY) {
            throw BudsError.Rejected
        }
        val msg = request(TransparencyGain.setFrame(centi), 3_000) {
            it is FlyccMessage.Other && it.packet.id == TransparencyGain.ANC_ID && it.packet.type == RaceType.RESPONSE
        } as? FlyccMessage.Other
        if (msg == null || TransparencyGain.parseSetAnswer(msg.packet.payload) != centi) throw BudsError.Rejected
        // The buds answer before the audio side has taken the value over, so an immediate read can still give the old
        // one: read back a few times (the CLI test read after 2 s).
        repeat(8) {
            delay(250)
            if (readTransparencyGain() == centi) return
        }
        throw BudsError.VerificationFailed("Transparency level not applied")
    }

    /** Reads the chip once per connection; concurrent callers share one read. */
    internal suspend fun ensureChip() {
        val s = _state.value
        if (s.chip != null || s.chipUnknown) return
        chipTask?.let { return it.await() }
        val task = scope.async { readChip() }
        chipTask = task
        try { task.await() } finally { if (chipTask === task) chipTask = null }
    }

    /** Reads chip name and firmware (both read only). A failure leaves the session read only. */
    private suspend fun readChip() {
        try {
            val name = ChipInfo.text(readNVKey(ChipInfo.NAME_KEY)) ?: throw BudsError.Rejected
            val firmware = runCatching { ChipInfo.text(readNVKey(ChipInfo.FIRMWARE_KEY)) }.getOrNull()
            val info = ChipInfo(name, firmware)
            // Name copies (Studio 2.5.3): read-only, best effort. A copy
            // that does not answer is inconclusive, only an observed
            // disagreement counts. Never logged (the name is private).
            val nameCopies = readNameCopies()
            _state.update { it.copy(chip = info, chipUnknown = false, lastKnownChip = info,
                nameMismatch = nameCopies?.let { copies -> copies.distinct().size > 1 },
                reportedBluetoothName = nameCopies?.firstOrNull()) }
            append(LogEntry.Direction.INFO, "Chip ${info.name}, Firmware ${info.firmware ?: "?"}" +
                if (info.isVerified) "" else " (not verified)")
        } catch (_: BudsError.Timeout) {
            // No answer (yet): leave it open, the next refresh or write asks again.
            append(LogEntry.Direction.INFO, "Chip not read yet (no answer)")
        } catch (e: BudsError.NotConnected) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(chipUnknown = true) }
            append(LogEntry.Direction.INFO, "Chip not readable, read only")
        }
    }

    /** Writes go to a verified chip, or experimentally to another chip whose settings have the Flycc layout. */
    internal suspend fun checkWritable() {
        if (!writesAllowed()) throw BudsError.Blocked("earbuds not recognised yet")
        ensureChip()
        val s = _state.value
        if (s.chip == null && !s.chipUnknown) throw BudsError.Timeout // no answer; not a verdict on the chip
        val chip = s.chip ?: throw BudsError.UnverifiedChip("unknown")
        if (chip.isVerified) return
        if (s.settings == null) runCatching { readSettings() }
        if (_state.value.settings?.looksLikeFlycc != true) throw BudsError.UnverifiedChip(chip.shortName)
    }

    /** Sets noise control and verifies it by reading the settings back. */
    suspend fun setNoiseControl(value: NoiseControl) {
        checkWritable()
        setAndVerify(FlyccCommand.set(value), SettingID.NOISE_CONTROL, value.logName) { it.noiseControl == value }
    }

    /**
     * Sets the EQ preset and verifies it by reading the settings back. Replaces an active custom EQ: if the buds
     * still report the same preset, it switches via a neighbour so the firmware reloads it.
     */
    suspend fun setEQPreset(value: EQPreset) {
        checkWritable()
        val s = _state.value
        val all = EQPreset.entries.take(if (s.chip?.isVerified == true) 5 else s.settings?.eqPresetCount ?: 5)
        if (value !in all) throw BudsError.Rejected
        if (s.customEQ != null && s.settings?.eqPreset == value) {
            val other = all[(all.indexOf(value) + 1) % all.size]
            setAndVerify(FlyccCommand.set(other), SettingID.EQ_PRESET, other.displayName) { it.eqPreset == other }
        }
        setAndVerify(FlyccCommand.set(value), SettingID.EQ_PRESET, value.displayName) { it.eqPreset == value }
        _state.update { it.copy(customEQ = null) }
    }

    /** Sets a further setting and verifies it by reading back. Refused unless approved in [OutgoingGuard]. */
    /**
     * The name copies Studio compares (F203 Bluetooth first, then F202 LE,
     * 3901 Apple) on this bud and, when reachable, the partner. Null when
     * nothing answered; missing copies are left out, not guessed.
     */
    private suspend fun readNameCopies(): List<String>? {
        fun decode(bytes: ByteArray): String? =
            bytes.takeWhile { it.toInt() != 0 }.toByteArray()
                .toString(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
        val partner = runCatching { partnerAddress() }.getOrNull()
        val copies = mutableListOf<String>()
        for (key in listOf(0xF203, 0xF202, 0x3901)) {
            runCatching { decode(readNVKey(key)) }.getOrNull()?.let { copies += it }
            if (partner != null) {
                runCatching { decode(readNVKeyVia(key, partner)) }.getOrNull()?.let { copies += it }
            }
        }
        return copies.takeIf { it.isNotEmpty() }
    }

    /** Bluetooth name change like Studio: F203/F202/3901 on both buds, read-before-write + read-back. */
    suspend fun setBluetoothName(name: String) {
        checkWritable(); checkSlotsWritable()
        val clean = name.trim(); val bytes = clean.toByteArray(Charsets.UTF_8)
        require(bytes.isNotEmpty() && bytes.size <= 32 && !clean.contains('\u0000')) { "Name must be 1-32 UTF-8 bytes" }
        val partner = partnerAddress() ?: throw BudsError.VerificationFailed("Both earbuds must be connected")
        val keys = listOf(0xF203, 0xF202, 0x3901).filter { k ->
            val a = readNVKey(k); val b = readNVKeyVia(k, partner)
            k == 0xF203 || a.isNotEmpty() || b.isNotEmpty()
        }
        for (k in keys) writeNVKey(k, bytes, partner)
        for (k in keys) {
            if (!readNVKey(k).contentEquals(bytes)) throw BudsError.VerificationFailed("Name not applied (0x%04X)".format(k))
            if (!readNVKeyVia(k, partner).contentEquals(bytes)) throw BudsError.VerificationFailed("Name not applied on second bud (0x%04X)".format(k))
        }
    }

    enum class FindMyResult { RINGING, STOPPED, REFUSED, UNCONFIRMED }

    /** [attempts]: target (2=both, 0=left, 1=right) to reply status byte, null = no reply. */
    data class FindMyOutcome(val result: FindMyResult, val attempts: List<Pair<Int, Int?>>)

    /**
     * Find My Buds (Studio RACE_FIND_ME 0x2C01): [blink, ring, target 0=left 1=right 2=both].
     * Frame verified byte-identical to upstream (right+blink = 05 5A 05 00 01 2C 01 01 01).
     * On S705 "both" can be refused while a single side is accepted yet silent, so every
     * target is always tried and each status is reported for diagnosis.
     */
    suspend fun findMyBuds(enable: Boolean): FindMyOutcome {
        checkWritable()
        suspend fun attempt(target: Int): Int? = try {
            val v = if (enable) 1 else 0
            val msg = request(RaceFrame.encode(RaceType.COMMAND, 0x2C01, bytesOf(v, v, target)), 1_500) {
                it is FlyccMessage.Other && it.packet.id == 0x2C01 && it.packet.type == RaceType.RESPONSE
            } as FlyccMessage.Other
            msg.packet.payload.firstOrNull()?.let { it.toInt() and 0xFF }
        } catch (_: BudsError.Timeout) { null }
        val attempts = listOf(2, 0, 1).map { it to attempt(it) }
        val result = when {
            attempts.any { it.second == 0 } -> if (enable) FindMyResult.RINGING else FindMyResult.STOPPED
            attempts.any { it.second == null } -> FindMyResult.UNCONFIRMED
            else -> FindMyResult.REFUSED
        }
        return FindMyOutcome(result, attempts)
    }

    /** Chime/prompt volume (NVKEY 0xE084: level, curve percent, approx. dB); null when unsupported. */
    suspend fun readChimeLevel(): ChimeVolume.Config? = try {
        ChimeVolume.parse(readNVKey(ChimeVolume.KEY))
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /**
     * Partner presence at the start of a both-buds write. The partner is
     * re-looked-up right before the write and again before the partner
     * read-back ([partnerBeforeWrite]/[partnerBeforeReadBack]): a partner
     * that was there at the start but is gone at write time fails the
     * write instead of silently writing one bud, and a partner gone at
     * read-back fails verification instead of being skipped. A partner
     * absent at the start keeps the old single-bud behaviour.
     */
    private suspend fun partnerAtStart(): ByteArray? =
        runCatching { partnerAddress() }.getOrNull()

    private suspend fun partnerBeforeWrite(initial: ByteArray?, label: String): ByteArray? {
        val now = runCatching { partnerAddress() }.getOrNull()
        if (initial != null && now == null) throw BudsError.VerificationFailed(
            "$label: second earbud disappeared before the write — nothing was written")
        return now
    }

    private suspend fun partnerBeforeReadBack(written: ByteArray?, label: String): ByteArray? {
        if (written == null) return null
        val now = runCatching { partnerAddress() }.getOrNull()
            ?: throw BudsError.VerificationFailed(
                "$label: second earbud disappeared before read-back — not verified on both buds")
        return now
    }

    /** Set chime level on both buds, read-back verified; only byte[1] of the record read from the buds changes. */
    suspend fun setChimeLevel(level: Int): ChimeVolume.Config {
        checkWritable()
        val initialPartner = partnerAtStart()
        val before = readNVKey(ChimeVolume.KEY)
        val next = ChimeVolume.encode(before, level) ?: throw BudsError.Rejected
        val partner = partnerBeforeWrite(initialPartner, "Chime level")
        writeNVKey(ChimeVolume.KEY, next, partner)
        val back = readNVKey(ChimeVolume.KEY)
        if (!back.contentEquals(next)) throw BudsError.VerificationFailed("Chime level not applied")
        val readBackPartner = partnerBeforeReadBack(partner, "Chime level")
        if (readBackPartner != null && !readNVKeyVia(ChimeVolume.KEY, readBackPartner).contentEquals(next))
            throw BudsError.VerificationFailed("Chime level not applied on second bud")
        return ChimeVolume.parse(back) ?: throw BudsError.Rejected
    }

    /** ANC/transparency gain trim (NVKEY 0xE1E0); null when unsupported. */
    suspend fun readAncGain(): DspControls.AncGain? = try {
        DspControls.parseAncGain(readNVKey(DspControls.ANC_STATUS_KEY))
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    /** Apply live (0x0E06/0x0F, active-mode gain) + persist bytes 4..7 both buds, read-back. */
    suspend fun setAncGain(ancCentiDb: Int, passthruCentiDb: Int): DspControls.AncGain {
        checkWritable()
        val initialPartner = partnerAtStart()
        val before = readNVKey(DspControls.ANC_STATUS_KEY)
        val next = DspControls.encodeAncGain(before, ancCentiDb, passthruCentiDb)
            ?: throw BudsError.Rejected
        val live = if (before.u8(1) >= 5) passthruCentiDb else ancCentiDb
        runCatching {
            request(DspControls.ancGainFrame(live), 2_000) {
                it is FlyccMessage.Other && it.packet.id == DspControls.ANC_ID &&
                    it.packet.type == RaceType.RESPONSE && it.packet.payload.size >= 2 &&
                    it.packet.payload.u8(1) == 0x0F
            }
        }
        val partner = partnerBeforeWrite(initialPartner, "ANC gain")
        writeNVKey(DspControls.ANC_STATUS_KEY, next, partner)
        val back = readNVKey(DspControls.ANC_STATUS_KEY)
        if (!back.contentEquals(next)) throw BudsError.VerificationFailed("ANC gain not applied")
        val readBackPartner = partnerBeforeReadBack(partner, "ANC gain")
        if (readBackPartner != null && !readNVKeyVia(DspControls.ANC_STATUS_KEY, readBackPartner).contentEquals(next))
            throw BudsError.VerificationFailed("ANC gain not applied on second bud")
        return DspControls.parseAncGain(back) ?: throw BudsError.Rejected
    }

    /** A2DP latency (NVKEY 0xE440); null when unsupported. */
    suspend fun readA2dpLatency(): DspControls.A2dpLatency? = try {
        DspControls.parseA2dp(readNVKey(DspControls.A2DP_LATENCY_KEY))
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    suspend fun setA2dpLatency(normalMs: Int, gameMs: Int): DspControls.A2dpLatency {
        checkWritable()
        val initialPartner = partnerAtStart()
        val before = readNVKey(DspControls.A2DP_LATENCY_KEY)
        val next = DspControls.encodeA2dp(before, normalMs, gameMs) ?: throw BudsError.Rejected
        val partner = partnerBeforeWrite(initialPartner, "Latency")
        writeNVKey(DspControls.A2DP_LATENCY_KEY, next, partner)
        val back = readNVKey(DspControls.A2DP_LATENCY_KEY)
        if (!back.contentEquals(next)) throw BudsError.VerificationFailed("Latency not applied")
        val readBackPartner = partnerBeforeReadBack(partner, "Latency")
        if (readBackPartner != null && !readNVKeyVia(DspControls.A2DP_LATENCY_KEY, readBackPartner).contentEquals(next))
            throw BudsError.VerificationFailed("Latency not applied on second bud")
        return DspControls.parseA2dp(back) ?: throw BudsError.Rejected
    }

    // ---- Test builds (setting 33): nod v1.8T8/v1.9 family, two devices v1.8T12.
    // On every other firmware setting 33 is Conversation Awareness, so the
    // exact firmware is checked before any test frame is built, and the
    // guard re-checks it with firmware context on send.

    private suspend fun checkTestBuild(nod: Boolean) {
        checkWritable()
        val firmware = _state.value.chip?.firmware
        val ok = if (nod) TestBuilds.isNodFirmware(firmware)
            else TestBuilds.isTwoDevicesFirmware(firmware)
        if (!ok) throw BudsError.Blocked(
            "Refusing a ${if (nod) "nod" else "two-devices"} command on firmware " +
                "${firmware ?: "unknown"}: only " +
                "${if (nod) TestBuilds.NOD_FIRMWARE + " / " + TestBuilds.NOD_TEST1_FIRMWARE + " / " + TestBuilds.NOD_SAVE_FIRMWARE else TestBuilds.TWO_DEVICES_FIRMWARE} " +
                "knows it. Nothing was sent.")
    }

    /** One setting-33 test command; the report line arrives just before/after the ack. */
    private suspend fun sendTestSetting(code: Int) {
        val ack = request(
            FlyccCommand.set(TestBuilds.SETTING_ID, code), 2_000,
        ) { it is FlyccMessage.SetAck && it.setting == TestBuilds.SETTING_ID } as FlyccMessage.SetAck
        if (!ack.ok) throw BudsError.Rejected
    }

    private suspend fun nodCommand(code: Int): NodCorrection.Report {
        require(code in NodCorrection.ALL_VALUES) { "No such nod command: $code" }
        return testCommandLock.withLock {
            val pending = Channel<NodCorrection.Report>(Channel.UNLIMITED)
            pendingNodReports = pending
            try {
                sendTestSetting(code)
                val first = withTimeoutOrNull(500) { pending.receive() }
                    ?: throw BudsError.VerificationFailed(
                        "The earbuds took the command but sent no report")
                // v1.9 family, ask/save/clear: the same report comes once more
                // when the other earbud has had its say, if it was unknown.
                if (code >= NodCorrection.ASK && first.savedOwn != null &&
                    first.savedOther == null) {
                    withTimeoutOrNull(700) { pending.receive() } ?: first
                } else first
            } finally {
                if (pendingNodReports === pending) pendingNodReports = null
                pending.close()
            }
        }
    }

    private suspend fun twoDevicesCommand(code: Int): TwoDevices.Line {
        require(code in TwoDevices.VALUES) { "No such two-devices command: $code" }
        return testCommandLock.withLock {
            val pending = CompletableDeferred<TwoDevices.Line>()
            pendingTwoDevicesLine = pending
            try {
                sendTestSetting(code)
                withTimeoutOrNull(500) { pending.await() }
                    ?: throw BudsError.VerificationFailed(
                        "The earbuds took the command but sent no report")
            } finally {
                if (pendingTwoDevicesLine === pending) pendingTwoDevicesLine = null
            }
        }
    }

    /** Current nod correction (v1.8T8/v1.9 family); asking changes nothing. */
    suspend fun nodState(): NodCorrection.Report {
        checkTestBuild(nod = true)
        return nodCommand(NodCorrection.ASK)
    }

    /**
     * Set nod correction parts (v1.8T8/v1.9 family; saved only via [saveNod]).
     * Null parts are left as they are; no parts at all just asks.
     * Angles: -60..60 degrees in 5-degree steps.
     */
    suspend fun setNod(
        upright: Boolean? = null, left: Int? = null, right: Int? = null,
    ): NodCorrection.Report {
        checkTestBuild(nod = true)
        val commands = try {
            NodCorrection.commands(upright, left, right)
        } catch (e: IllegalArgumentException) {
            throw BudsError.Rejected
        }
        if (commands.isEmpty()) return nodCommand(NodCorrection.ASK)
        var report: NodCorrection.Report? = null
        for (code in commands) report = nodCommand(code)
        return report!!
    }

    private suspend fun checkNodSave() {
        checkWritable()
        val firmware = _state.value.chip?.firmware
        if (!TestBuilds.savesNods(firmware)) throw BudsError.Blocked(
            "Refusing a nod save on firmware ${firmware ?: "unknown"}: only " +
                "${TestBuilds.NOD_TEST1_FIRMWARE} / ${TestBuilds.NOD_SAVE_FIRMWARE} " +
                "knows it. Nothing was sent.")
    }

    /** Both earbuds save the nod correction in use (v1.9 family only). */
    suspend fun saveNod(): NodCorrection.Report {
        checkNodSave()
        return nodCommand(NodCorrection.SAVE)
    }

    /** Everything off in both earbuds, nothing saved (v1.9 family only). */
    suspend fun clearNod(): NodCorrection.Report {
        checkNodSave()
        return nodCommand(NodCorrection.CLEAR)
    }

    /** Ask for one two-devices line (v1.8T12 only); changes nothing. */
    suspend fun twoDevicesState(): TwoDevices.Line {
        checkTestBuild(nod = false)
        return twoDevicesCommand(TwoDevices.ASK_LINE)
    }

    /**
     * Set a two-devices test round 1..4 (v1.8T12 only, RAM-only switches,
     * per earbud). Returns the answer line of the last switch command;
     * every line heard is also captured in [twoDevicesLog].
     */
    suspend fun setTwoDevicesRound(round: Int): TwoDevices.Line {
        checkTestBuild(nod = false)
        val commands = try {
            TwoDevices.roundCommands(round)
        } catch (e: IllegalArgumentException) {
            throw BudsError.Rejected
        }
        var line: TwoDevices.Line? = null
        for (code in commands) line = twoDevicesCommand(code)
        return line!!
    }

    /** Ear tip fit test (0x0E13). Experimental on AB1571AM (site warning); caller confirms first. */
    suspend fun runEarFitTest(): DspControls.EarFit {
        checkWritable()
        val agentIsRight = false // no audio-channel read in app; agent assumed left (site default)
        return try {
            val msg = request(DspControls.leakageFrame(true), 12_000) {
                it is FlyccMessage.Other &&
                    DspControls.parseEarFit(it.packet.id, it.packet.type.raw, it.packet.payload, agentIsRight) != null
            } as FlyccMessage.Other
            DspControls.parseEarFit(msg.packet.id, msg.packet.type.raw, msg.packet.payload, agentIsRight)
                ?: DspControls.EarFit(DspControls.Fit.UNKNOWN, DspControls.Fit.UNKNOWN)
        } catch (_: BudsError.Timeout) {
            runCatching { request(DspControls.leakageFrame(false), 1_000) { false } }
            DspControls.EarFit(DspControls.Fit.UNKNOWN, DspControls.Fit.UNKNOWN)
        } catch (e: CancellationException) {
            // Cancel while running (site abort): best-effort stop frame, then propagate.
            withContext(NonCancellable) {
                runCatching { request(DspControls.leakageFrame(false), 1_000) { false } }
            }
            throw e
        }
    }

    /** Ambient/wind telemetry (0x0E15, read-only); null when unsupported. */
    suspend fun readEnv(): DspControls.Env? {
        if (!_state.value.isReady) return null
        val ambient = runCatching {
            val m = request(DspControls.envFrame(3), 1_500) {
                it is FlyccMessage.Other && it.packet.id == DspControls.ENV_ID &&
                    it.packet.type == RaceType.RESPONSE && it.packet.payload.size >= 2 &&
                    it.packet.payload.u8(1) == 3
            } as FlyccMessage.Other
            DspControls.parseAmbient(m.packet.payload)
        }.getOrNull()
        val wind = runCatching {
            val m = request(DspControls.envFrame(2), 800) {
                it is FlyccMessage.Other && it.packet.id == DspControls.ENV_ID &&
                    it.packet.type == RaceType.RESPONSE && it.packet.payload.size >= 2 &&
                    it.packet.payload.u8(1) == 2
            } as FlyccMessage.Other
            DspControls.parseWind(m.packet.payload)
        }.getOrNull()
        if (ambient == null && wind == null) return null
        return DspControls.Env(ambient?.first ?: 0, ambient?.second,
            wind?.let { kotlin.math.abs(it) > 1 }, wind)
    }

    suspend fun setOption(option: BudsOption, value: Int) {
        checkWritable()
        if (value !in option.values) throw BudsError.Rejected
        // Unverified chips: only settings their answer carries (the Max V3 TB's is shorter), and only from a value we
        // know, so the old one can always be written back.
        val s = _state.value
        if (s.chip?.isVerified != true && s.settings?.value(option)?.let { it in option.values } != true) throw BudsError.Rejected
        // Max colour: refuse, never clamp or cross tables. 0..4 stays 0..4 (picked Max V3 / Gen 1 included);
        // 5..9 only from a current 5..9 on project 0x81 with info flags2 bit 6, and never back down to 0..4.
        // An unknown current colour refuses too: the band cannot be proven. The guard re-checks at send.
        if (option == BudsOption.MAX_COLOR &&
            !ExtraSetting.maxColorWriteAllowed(s.settings?.value(option), value, s.deviceInfo))
            throw BudsError.Blocked("Max colour $value refused from current " +
                "${s.settings?.value(option)}: 0..4 and 5..9 never cross")
        val effective = value
        // Studio 2.5.2: a new Hey Siri change clears the old timestamp first;
        // it is set again only after the write + read-back confirm below, so
        // a failed or unconfirmed switch never explains a later drop.
        if (option == BudsOption.HEY_SIRI) heySiriConfirmedAtMillis = null
        setAndVerify(FlyccCommand.set(option, effective), option.raw,
            "${option.logName} → $effective") { it.value(option) == effective }
        if (option == BudsOption.HEY_SIRI)
            heySiriConfirmedAtMillis = System.nanoTime() / 1_000_000
    }

    /** Sends a custom EQ curve (`0x0E03`, RAM only, replaces the preset curve) and waits for status 00. */
    /** Sends a custom EQ curve (`0x0E03`, RAM only, replaces the preset curve) and waits for status 00. */
    suspend fun setCustomEQ(bands: List<PEQBand>, masterGain: Double = 0.0) {
        checkWritable()
        if (!_state.value.allowsCustomEQ) throw BudsError.UnverifiedChip(_state.value.chip?.shortName ?: "unknown")
        val frame = withContext(compute) { FlyccCommand.realtimePEQ(bands, masterGain) }
        val ack = request(frame) { it is FlyccMessage.PeqAck } as FlyccMessage.PeqAck
        if (!ack.ok) throw BudsError.Rejected
        _state.update { it.copy(customEQ = bands) }
    }

    /** Reads a preset's factory tuning (NVKEY `0xE410 + preset`, `0x0A00`, read only). */
    suspend fun readStockCurve(preset: EQPreset): StockCurve =
        StockCurve.parse(readStockCurveData(preset)) ?: throw BudsError.Rejected

    /** The raw NVKEY value behind [readStockCurve] (the app caches it). */
    suspend fun readStockCurveData(preset: EQPreset): ByteArray {
        val s = _state.value
        val key = if (s.chip?.isVerified == true || s.settings?.hasFullFlyccLayout == true) {
            StockCurve.NVKEY_BASE + preset.raw
        } else {
            // Old layout (Max V3 TB): 0xF233 audio path → group list (0xF234) → 0xF260 + n, presets the buds announce.
            if (preset.raw >= (s.settings?.eqPresetCount ?: 0)) throw BudsError.Rejected
            val list = StockCurve.oldLayoutGroupList(readNVKey(StockCurve.OLD_AUDIO_PATH_KEY)) ?: throw BudsError.Rejected
            val keys = PEQSlots.parseGroupList(readNVKey(list))?.map { it.firstOrNull()?.key } ?: throw BudsError.Rejected
            keys.getOrNull(preset.raw) ?: throw BudsError.Rejected
        }
        return readNVKey(key)
    }

    /** Set by the app from the picked model (`CloneModel.liveEQ`); kept across reconnects. */
    fun setLiveEQUnlocked(on: Boolean) {
        _state.update { it.copy(liveEQUnlocked = on) }
    }

    /** Forgets the custom curve marker (after another app or the buds changed the EQ). */
    fun clearCustomEQ() {
        _state.update { it.copy(customEQ = null) }
    }

    // ---- Custom EQ slots (PeqSlots.kt). Every write goes to the partner bud first (relay 0x0D01), then to the
    // agent, and is read back from both. Approved + verified with the CLI 2026-12-05. Mirror of BudsSession+Slots.swift.

    /** Reads the four custom slots (group list + UI data, agent only). */
    suspend fun readSlots(): List<CustomSlot> {
        val list = readNVKey(PEQSlots.GROUP_LIST)
        if (PEQSlots.parseGroupList(list) == null) throw BudsError.Rejected
        val slots = (0 until PEQSlots.COUNT).map { i ->
            val selection = PEQSlots.selectionIndex(list, i)
            var content: CustomSlotContent = CustomSlotContent.Empty
            if (selection != null) {
                val bands = PEQSlots.decodeUI(readNVKey(PEQSlots.keys(i).ui))
                content = when {
                    bands == null || bands.isEmpty() -> CustomSlotContent.Unknown
                    bands.all { it.gain == 0.0 } -> CustomSlotContent.Flat
                    else -> CustomSlotContent.Bands(bands)
                }
            }
            CustomSlot(i, content, selection)
        }
        _state.update { it.copy(customSlots = slots) }
        return slots
    }

    /**
     * Saves bands to a slot like Flycc's "Save" (overwrites it), activates it and verifies on both buds.
     * With [select] false the previous selection is restored afterwards (used for resetting a slot).
     */
    suspend fun saveSlot(slot: Int, bands: List<PEQBand>, masterGain: Double = 0.0, select: Boolean = true) {
        checkWritable()
        checkSlotsWritable()
        if (slot !in 0 until PEQSlots.COUNT) throw BudsError.Rejected
        AirohaPEQ.validate(bands)
        val keys = PEQSlots.keys(slot)
        val coef = withContext(compute) { PEQSlots.coefficientData(bands, masterGain) }
        val data = mutableListOf(
            keys.ui to PEQSlots.uiData(bands),
            keys.extra to PEQSlots.extraData(slot, bands.size),
            keys.coef to coef,
        )
        val previous = readEQSelection()
        val partner = partnerAddress()
        val list = readNVKey(PEQSlots.GROUP_LIST)
        val newList = PEQSlots.groupList(list, slot) ?: throw BudsError.Rejected
        val index = PEQSlots.selectionIndex(newList, slot) ?: throw BudsError.Rejected
        if (!newList.contentEquals(list)) {
            if (partner != null && !readNVKeyVia(PEQSlots.GROUP_LIST, partner).contentEquals(list)) {
                throw BudsError.VerificationFailed("EQ list differs between the buds")
            }
            data += PEQSlots.GROUP_LIST to newList
        }
        for ((key, value) in data) writeNVKey(key, value, partner)
        for ((key, value) in data) {
            if (!readNVKey(key).contentEquals(value)) throw BudsError.VerificationFailed("NVKEY 0x%04X not applied".format(key))
            if (partner != null && !readNVKeyVia(key, partner).contentEquals(value)) {
                throw BudsError.VerificationFailed("NVKEY 0x%04X not applied on the second bud".format(key))
            }
        }
        applySlot(slot, partner)
        selectEQ(index)
        if (!select && previous != null && previous != index) selectEQ(previous)
        _state.update { it.copy(customEQ = null) }
        readSlots()
    }

    /** Writes the flat curve: the slot shows as free afterwards. */
    suspend fun resetSlot(slot: Int) = saveSlot(slot, PEQSlots.flatBands, select = false)

    /**
     * Slots are written only on verified chips: other layouts keep their curves under other keys (the Max V3 TB uses
     * `0xF27C + i, i = 0…3`, see docs/protocol.md), so FlyEQ's AB1571AM keys would land in the wrong place.
     */
    private fun checkSlotsWritable() {
        val chip = _state.value.chip
        if (chip?.isVerified != true) throw BudsError.UnverifiedChip(chip?.shortName ?: "unknown")
    }

    /** Activates a saved slot (`0x0900`, read back with `0x0901`). */
    suspend fun selectSlot(slot: Int) {
        checkWritable()
        checkSlotsWritable()
        val index = _state.value.customSlots?.firstOrNull { it.index == slot }?.selection ?: throw BudsError.Rejected
        selectEQ(index)
        _state.update { it.copy(customEQ = null) }
    }

    /**
     * Which `0x0900` group plays now (`0x0901`, read only). Used by the function test on the Max V3 TB to learn how its
     * groups are numbered before slots are ever written there. Mirror of RaceKit's `readEQGroup`.
     */
    suspend fun readEQGroup(): Int? = readEQSelection()

    /**
     * Switches to one of the factory groups the settings announce (`0x0900`, read back with `0x0901`). Only
     * 1…`eqPresetCount`, so nothing but an existing factory curve can be picked; custom slots stay with [selectSlot].
     * Approved by the maintainer 2026-12-15 for the function test on the Max V3 TB.
     */
    suspend fun selectFactoryGroup(index: Int) {
        checkWritable()
        val count = _state.value.settings?.eqPresetCount ?: 0
        if (index < 1 || index > count) throw BudsError.Rejected
        selectEQ(index)
        _state.update { it.copy(customEQ = null) }
    }

    /** What the save trial changed, so it can be undone. */
    data class OldLayoutTrial(
        val groupList: ByteArray, val coef: ByteArray, val previousGroup: Int?, val group: Int,
        /** 0-based slot the trial writes (slot 1 by default; slot 2 = index 1). */
        val slot: Int = 0,
    )

    /**
     * Function test on the Max V3 TB, first half: checks and backs up (reads only). Only when `0xF233` points to
     * `0xF234`, the slot is empty and not in the list yet. Keep the result to undo the trial even if saving fails.
     * Mirror of RaceKit's `prepareOldLayoutTrial`.
     */
    suspend fun prepareOldLayoutTrial(slot: Int = 0): OldLayoutTrial {
        checkWritable()
        if (slot !in OldLayoutSlots.MAX_SAVE_SLOTS) throw BudsError.Rejected
        val s = _state.value
        if (s.chip?.isVerified == true || s.settings?.hasFullFlyccLayout == true || !s.allowsCustomEQ) throw BudsError.Rejected
        checkOldLayoutPath()
        val list = readNVKey(OldLayoutSlots.GROUP_LIST)
        val added = OldLayoutSlots.groupList(list, slot)
            ?: throw BudsError.VerificationFailed("EQ group list unreadable or already holds slot ${slot + 1}")
        val coef = readNVKey(OldLayoutSlots.coefKey(slot))
        if (!coef.contentEquals(OldLayoutSlots.EMPTY)) {
            throw BudsError.VerificationFailed("Custom slot ${slot + 1} is not empty")
        }
        return OldLayoutTrial(list, coef, readEQSelection(), added.second, slot)
    }

    /** The old layout is only ever touched when the A2DP audio path `0xF233` really points at the group list `0xF234`. */
    private suspend fun checkOldLayoutPath() {
        if (StockCurve.oldLayoutGroupList(readNVKey(StockCurve.OLD_AUDIO_PATH_KEY)) != OldLayoutSlots.GROUP_LIST) {
            throw BudsError.VerificationFailed("EQ audio path is not 0xF234")
        }
    }

    /** NVKEY prepare + group apply (`00 <key>`) for one old-layout coefficient key (headphones: no relay). */
    private suspend fun applyOldLayoutKey(key: Int) {
        expect(response(RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_PREPARE, bytesOf(6, 0))), bytesOf(1))
        expect(response(RaceFrame.encode(RaceType.COMMAND, RaceID.PEQ_GROUP_APPLY, bytesOf(0) + le16(key))), bytesOf(0))
    }

    /**
     * Second half (approved by the maintainer 2026-12-15): saves [bands] to custom slot 1 the way the Airoha SDK does on
     * the old layout: `0x0A03` + `0x0A01` coefficients to `0xF27C`, the group list `0xF234` with `0xF27C` appended,
     * `0x09FD 00 7C F2`, then `0x0900` to the new group. Every write is read back. Headphones: nothing is relayed.
     */
    suspend fun oldLayoutTrialSave(trial: OldLayoutTrial, bands: List<PEQBand>, masterGain: Double) {
        checkWritable()
        AirohaPEQ.validate(bands)
        if (trial.slot !in OldLayoutSlots.MAX_SAVE_SLOTS) throw BudsError.Rejected
        val key = OldLayoutSlots.coefKey(trial.slot)
        val added = OldLayoutSlots.groupList(trial.groupList, trial.slot)
        if (added == null || added.second != trial.group || !readNVKey(OldLayoutSlots.GROUP_LIST).contentEquals(trial.groupList) ||
            !readNVKey(key).contentEquals(trial.coef)) {
            throw BudsError.VerificationFailed("Headphones changed since the backup")
        }
        val data = withContext(Dispatchers.Default) { OldLayoutSlots.coefficientData(bands, masterGain) }
        writeNVKey(key, data, null)
        if (!readNVKey(key).contentEquals(data)) {
            throw BudsError.VerificationFailed("NVKEY 0x%04X not applied".format(key))
        }
        writeNVKey(OldLayoutSlots.GROUP_LIST, added.first, null)
        if (!readNVKey(OldLayoutSlots.GROUP_LIST).contentEquals(added.first)) throw BudsError.VerificationFailed("NVKEY 0xF234 not applied")
        applyOldLayoutKey(key)
        selectEQ(added.second)
        _state.update { it.copy(customEQ = null) }
    }

    /**
     * Undoes the save trial: back to the group that played before, then the group list and slot 1 as they were, each
     * read back. Safe after a trial that stopped halfway. Does not ask [checkWritable]: with group 5 playing, the
     * settings EQ byte can point past the announced presets and the layout check would block the undo.
     */
    suspend fun undoOldLayoutTrial(trial: OldLayoutTrial) {
        // Layout check stays bypassed (see above), but the app's profile gate
        // does not: never write one profile's backup to other earbuds.
        if (!writesAllowed()) throw BudsError.Blocked("earbuds not recognised yet")
        ensureChip()
        if (_state.value.chip == null) throw BudsError.NotConnected
        val count = _state.value.settings?.eqPresetCount ?: 0
        selectEQ(trial.previousGroup?.takeIf { it in 1..count } ?: 1)
        val key = OldLayoutSlots.coefKey(trial.slot)
        if (!readNVKey(OldLayoutSlots.GROUP_LIST).contentEquals(trial.groupList)) {
            writeNVKey(OldLayoutSlots.GROUP_LIST, trial.groupList, null)
            if (!readNVKey(OldLayoutSlots.GROUP_LIST).contentEquals(trial.groupList)) throw BudsError.VerificationFailed("NVKEY 0xF234 not restored")
        }
        if (!readNVKey(key).contentEquals(trial.coef)) {
            writeNVKey(key, trial.coef, null)
            if (!readNVKey(key).contentEquals(trial.coef)) {
                throw BudsError.VerificationFailed("NVKEY 0x%04X not restored".format(key))
            }
        }
    }

    // ---- Experimental Max V3 TB slot save / Bass Fix (old layout, slots 1–2 only)
    //
    // Safety-first and deliberately narrow: this never ungates general slot writes on unverified chips
    // ([checkSlotsWritable]/[saveSlot] stay verified-only). A save runs only when the app picked the Max V3 TB
    // model (its live EQ unlocked, [BudsState.liveEQUnlocked]), the chip is the old layout (not verified, not the
    // full Flycc layout), `0xF233` points at `0xF234`, and the user explicitly confirmed for this exact identity
    // ([ExperimentalGate], family MAX). The exact group list, slot coefficients and previous selection are backed
    // up before any write, every write is read back, and a failure after the first write restores the backup.
    // Headphones are one unit, so nothing is relayed to a partner; both cups share the one stored curve.

    private suspend fun checkMaxSlotGate(slot: Int, confirmation: ExperimentalConfirmation?, identity: String?) {
        if (slot !in OldLayoutSlots.MAX_SAVE_SLOTS) {
            throw BudsError.Blocked("Max save is only for slots 1 and 2")
        }
        checkWritable()
        val s = _state.value
        if (s.chip?.isVerified == true || s.settings?.hasFullFlyccLayout == true ||
            !s.liveEQUnlocked || !s.allowsCustomEQ
        ) {
            throw BudsError.Blocked("Max slot save needs the picked Max V3 TB model with its live EQ unlocked")
        }
        ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.MAX, identity)
    }

    /**
     * Reads and backs up everything a Max slot save would change (reads only). Refuses a malformed group list,
     * malformed slot coefficients (they could not be written back exactly), a full list, or a selection outside
     * the list. An occupied slot is fine: its exact bytes are the backup. Persist the result before saving.
     */
    suspend fun prepareMaxSlotSave(
        slot: Int,
        confirmation: ExperimentalConfirmation?,
        identity: String?,
    ): OldLayoutSlots.Backup {
        checkMaxSlotGate(slot, confirmation, identity)
        checkOldLayoutPath()
        val list = readNVKey(OldLayoutSlots.GROUP_LIST)
        if (!OldLayoutSlots.isWellFormedGroupList(list)) {
            throw BudsError.VerificationFailed("EQ group list is malformed — nothing was changed")
        }
        val after = OldLayoutSlots.groupListForSave(list, slot)
            ?: throw BudsError.VerificationFailed("EQ group list is full — nothing was changed")
        val coef = readNVKey(OldLayoutSlots.coefKey(slot))
        if (!OldLayoutSlots.isRestorableCoef(coef)) {
            throw BudsError.VerificationFailed(
                "Slot ${slot + 1} holds coefficients that cannot be backed up exactly — nothing was changed")
        }
        val backup = OldLayoutSlots.Backup(
            slot = slot, identity = identity!!, groupList = list, coef = coef,
            previousGroup = readEQSelection(), group = after.second, groupListAfter = after.first,
        )
        backup.refusal()?.let { throw BudsError.VerificationFailed("$it — nothing was changed") }
        return backup
    }

    /**
     * Saves [bands] to the backed-up Max slot and selects it, verifying every write by read-back. The headphones
     * must still hold exactly the backup; on any failure after the first write the backup is restored (exact
     * bytes and selection) before the error is reported. Returns the backup with the written bytes recorded.
     */
    suspend fun saveMaxSlot(
        backup: OldLayoutSlots.Backup,
        bands: List<PEQBand>,
        masterGain: Double,
        confirmation: ExperimentalConfirmation?,
    ): OldLayoutSlots.Backup {
        checkMaxSlotGate(backup.slot, confirmation, backup.identity)
        AirohaPEQ.validate(bands)
        backup.refusal()?.let { throw BudsError.Blocked(it) }
        checkOldLayoutPath()
        val key = OldLayoutSlots.coefKey(backup.slot)
        if (!readNVKey(OldLayoutSlots.GROUP_LIST).contentEquals(backup.groupList) ||
            !readNVKey(key).contentEquals(backup.coef)
        ) {
            throw BudsError.VerificationFailed("Headphones changed since the backup — nothing was changed")
        }
        val data = withContext(compute) { OldLayoutSlots.coefficientData(bands, masterGain) }
        val written = backup.withWrittenCoef(data)
        var wrote = false
        try {
            writeNVKey(key, data, null); wrote = true
            if (!readNVKey(key).contentEquals(data)) {
                throw BudsError.VerificationFailed("NVKEY 0x%04X not applied".format(key))
            }
            if (!backup.groupListAfter.contentEquals(backup.groupList)) {
                writeNVKey(OldLayoutSlots.GROUP_LIST, backup.groupListAfter, null)
                if (!readNVKey(OldLayoutSlots.GROUP_LIST).contentEquals(backup.groupListAfter)) {
                    throw BudsError.VerificationFailed("NVKEY 0xF234 not applied")
                }
            }
            applyOldLayoutKey(key)
            selectEQ(backup.group)
        } catch (e: Exception) {
            if (wrote) {
                val restored = withContext(NonCancellable) {
                    runCatching { restoreMaxSlotLocked(written) }.isSuccess
                }
                if (e is CancellationException) throw e
                throw BudsError.VerificationFailed(
                    "${e.message ?: "Max slot save failed"}; " +
                        if (restored) "the exact backup was restored"
                        else "RESTORE FAILED — use Restore backup before retrying")
            }
            throw e
        }
        _state.update { it.copy(customEQ = null) }
        return written
    }

    /**
     * Restores a Max slot backup exactly (group list, coefficient bytes, previous selection), each read back.
     * Refuses when the headphones hold anything other than the backup or the save's bytes. Like the trial undo
     * this does not ask [checkWritable]/the picked model — a backup must stay restorable — but the profile gate,
     * the explicit confirmation for the backup's identity, and the `0xF233` → `0xF234` path all still apply.
     */
    suspend fun restoreMaxSlot(backup: OldLayoutSlots.Backup, confirmation: ExperimentalConfirmation?) {
        if (!writesAllowed()) throw BudsError.Blocked("earbuds not recognised yet")
        ensureChip()
        val s = _state.value
        if (s.chip == null) throw BudsError.NotConnected
        if (s.chip.isVerified || s.settings?.hasFullFlyccLayout == true) {
            throw BudsError.Blocked("Max slot backup does not belong to this chip layout")
        }
        ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.MAX, backup.identity)
        backup.refusal()?.let { throw BudsError.Blocked(it) }
        checkOldLayoutPath()
        restoreMaxSlotLocked(backup)
        _state.update { it.copy(customEQ = null) }
    }

    private suspend fun restoreMaxSlotLocked(backup: OldLayoutSlots.Backup) {
        val key = OldLayoutSlots.coefKey(backup.slot)
        val currentList = readNVKey(OldLayoutSlots.GROUP_LIST)
        val currentCoef = readNVKey(key)
        when (val decision = OldLayoutSlots.restoreDecision(currentList, currentCoef, backup)) {
            is OldLayoutSlots.RestoreDecision.Refuse ->
                throw BudsError.VerificationFailed("${decision.reason} — nothing was changed")
            OldLayoutSlots.RestoreDecision.AlreadyRestored, OldLayoutSlots.RestoreDecision.Restore -> Unit
        }
        val previous = backup.previousGroup
        val currentSelection = readEQSelection()
        // Move off the slot before removing it from the list (appended-slot case); indices of the groups that
        // were already listed do not move, so the previous selection stays valid throughout.
        if (previous != null && previous != backup.group && currentSelection == backup.group &&
            !currentList.contentEquals(backup.groupList)
        ) {
            selectEQ(previous)
        }
        if (!currentList.contentEquals(backup.groupList)) {
            writeNVKey(OldLayoutSlots.GROUP_LIST, backup.groupList, null)
            if (!readNVKey(OldLayoutSlots.GROUP_LIST).contentEquals(backup.groupList)) {
                throw BudsError.VerificationFailed("NVKEY 0xF234 not restored")
            }
        }
        if (!currentCoef.contentEquals(backup.coef)) {
            writeNVKey(key, backup.coef, null)
            if (!readNVKey(key).contentEquals(backup.coef)) {
                throw BudsError.VerificationFailed("NVKEY 0x%04X not restored".format(key))
            }
            // The slot was already listed before the save: reload its restored curve.
            if (OldLayoutSlots.slotGroupIndex(backup.groupList, backup.slot) != null) applyOldLayoutKey(key)
        }
        if (previous != null && readEQSelection() != previous) selectEQ(previous)
    }

    private suspend fun readEQSelection(): Int? {
        val d = response(RaceFrame.encode(RaceType.COMMAND, RaceID.EQ_CURRENT, bytesOf(0, 0)))
        return if (d.size >= 4) d.u8(3) else null
    }

    private suspend fun selectEQ(index: Int) {
        response(RaceFrame.encode(RaceType.COMMAND, RaceID.EQ_SELECT, bytesOf(0, 0, index)))
        val now = readEQSelection()
        runCatching { readSettings() }
        if (now != index) throw BudsError.VerificationFailed("EQ selection not applied")
    }

    /** Partner bud's Apple-mode byte (0xFB00 via relay), null when partner unreachable. */
    suspend fun readPartnerAppleMode(): Int? = runCatching {
        val partner = partnerAddress() ?: return null
        val b = readNVKeyVia(0xFB00, partner)
        if (b.isEmpty()) null else b[0].toInt() and 0xFF
    }.getOrNull()

    /**
     * Enable Apple mode: writes exactly [0x01] to 0xFB00 on buds whose
     * mode != 1. Gated to S865 ULTRA / S705 ULTRA v1.7+ on BOTH buds
     * (never stock there), or the Pro 2 V5.2 TB (S505) on 505.190,
     * official or not (Studio 2.6.0; its partner version cannot be
     * asked, and both buds must take their details from the known
     * records - 0xFB15 must not say otherwise). Fresh check first;
     * verified by read-back.
     */
    suspend fun enableAppleMode(): IdentityCheck.Result {
        checkWritable()
        requireNotBorrowed()
        val chip = _state.value.chip
        val project = FirmwareFileVerify.extractProjectCode(chip?.firmware)
        if (!IdentityCheck.checkApplies(project, chip?.firmware))
            throw BudsError.Blocked("Apple Mode repair is only available for Pro 3 V7 TB (S865), Pro 2 V5.3 TB (S705) and Pro 2 V5.2 TB (S505) on 505.190")
        if (!IdentityCheck.repairFirmwareOk(project, chip?.firmware))
            throw BudsError.Blocked("Apple Mode repair requires ULTRA firmware (S705: v1.7.0+) — never stock")
        val partner = partnerAddress()
            ?: throw BudsError.VerificationFailed("Both earbuds must be connected and readable")
        if (project == "S505") {
            // With 1 in 0xFB15 a bud takes its details from 0xFB10/0xFB11;
            // nobody has seen what the switch does then (Studio 2.6.0).
            val stored = listOf(
                runCatching { readNVKey(IdentityCheck.OTHER_IDENTITY_KEY, 1500) }.getOrNull(),
                runCatching { readNVKeyVia(IdentityCheck.OTHER_IDENTITY_KEY, partner) }.getOrNull(),
            )
            if (stored.any { it?.firstOrNull()?.toInt() == 1 })
                throw BudsError.VerificationFailed(
                    "At least one earbud takes its details from another place in its memory. " +
                        "Nobody has tried Apple mode that way yet, so nothing was changed. Please send a report.")
            if (stored.any { it == null })
                throw BudsError.VerificationFailed(
                    "Could not check where both earbuds take their details from — nothing was changed")
        } else {
            val partnerFw = runCatching {
                ChipInfo.text(readNVKeyVia(ChipInfo.FIRMWARE_KEY, partner))
            }.getOrNull()
            if (partnerFw == null || !IdentityCheck.repairFirmwareOk(project, chip?.firmware, partnerFw))
                throw BudsError.VerificationFailed(
                    "Partner earbud firmware not confirmed ULTRA — nothing was changed")
        }
        val before = IdentityCheck.run(this)
        if (!before.appleModeOnlyFault)
            throw BudsError.VerificationFailed(
                if (before.mode == 1 && before.partnerMode == 1) "Apple Mode is already enabled on both earbuds"
                else "Cannot enable automatically: identity records missing/unreadable")
        val one = byteArrayOf(1)
        if (before.mode != 1) writeNVKey(0xFB00, one, null)
        if (before.partnerMode != 1) {
            val prep = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_PREPARE, le16(1))
            val write = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_WRITE, le16(0xFB00) + one)
            expect(relay(prep, partner), bytesOf(1))
            expect(relay(write, partner), bytesOf(0))
        }
        val after = IdentityCheck.run(this)
        if (after.mode != 1 || after.partnerMode != 1)
            throw BudsError.VerificationFailed("Apple mode not verified on both buds after write")
        return after
    }

    /** Previous identity values (hex) from both buds, captured before a Lab write. */
    data class LabIdentityBackup(val key: Int, val agentHex: String, val partnerHex: String)

    /** Result of a verified Lab identity write; [backup] holds the values it replaced. */
    data class LabIdentityResult(val key: Int, val backup: LabIdentityBackup, val verified: Boolean)

    /**
     * Current identity record on both buds (agent, partner) for the Lab's masked
     * display. Partner is required; unreadable/empty on either bud throws.
     * Callers must never show or log the full serial.
     */
    suspend fun labReadIdentity(key: Int): Pair<ByteArray, ByteArray> {
        if (key !in PEQSlots.IDENTITY_WRITE_KEYS)
            throw BudsError.Blocked("NVKEY 0x%04X is not a Lab identity key".format(key))
        val partner = partnerAddress()
            ?: throw BudsError.VerificationFailed("Both earbuds must be connected and readable")
        val agent = readNVKey(key)
        val other = readNVKeyVia(key, partner)
        if (agent.isEmpty() || other.isEmpty())
            throw BudsError.VerificationFailed("Identity record unreadable on a bud — nothing was changed")
        return agent to other
    }

    /**
     * Gated serial/NVKEY write (Advanced Lab only, experimental). Same value is
     * relayed to the partner first, then written to the agent (like the site),
     * including for FB17/FB18 — both buds end up holding the same L/R serial
     * value. Read-before-write on BOTH buds (partner required), mismatch between
     * buds stops before writing (except FB17/FB18, which legitimately differ),
     * [onBackup] runs with the previous values before any write (the UI saves
     * them to a file there; throwing aborts), then read-back on both buds must
     * be byte-equal to [data] or this throws — no partial success is claimed.
     * Verified chip only ([checkSlotsWritable]); per-project lengths enforced:
     * main serial <= 12 everywhere, L/R serial <= 12 on S705, <= 18 on S865,
     * unknown/other project refuses L/R serial writes. Studio v2.3.1: a
     * shorter serial/maker value is filled up with trailing spaces to the
     * exact length the record has to have ([IdentityCheck.padToExpected])
     * before the guard, the write and the read-back check.
     */
    suspend fun labWriteIdentity(
        key: Int,
        data: ByteArray,
        onBackup: (LabIdentityBackup) -> Unit = {},
    ): LabIdentityResult {
        checkWritable(); checkSlotsWritable()
        val project = FirmwareFileVerify.extractProjectCode(_state.value.chip?.firmware)
        if (key == 0xFB17 || key == 0xFB18) {
            val max = when (project) {
                "S705" -> 12
                "S865" -> 18
                else -> throw BudsError.Blocked(
                    "L/R serial write needs a known project (S705/S865); firmware project is ${project ?: "unknown"}")
            }
            if (data.size > max)
                throw BudsError.Blocked("Serial too long for $project (max $max)")
        }
        val writeData = IdentityCheck.padToExpected(key, data, project)
        PEQSlots.checkIdentityWrite(key, writeData)?.let { throw BudsError.Blocked(it) }
        val partner = partnerAddress()
            ?: throw BudsError.VerificationFailed("Both earbuds must be connected and readable")
        if (key == 0xFB17 || key == 0xFB18) {
            val partnerProject = runCatching {
                FirmwareFileVerify.extractProjectCode(ChipInfo.text(readNVKeyVia(ChipInfo.FIRMWARE_KEY, partner)))
            }.getOrNull()
            if (partnerProject != project)
                throw BudsError.VerificationFailed(
                    "Partner project not confirmed as $project — nothing was changed")
        }
        val (agentBefore, partnerBefore) = labReadIdentity(key)
        if (key != 0xFB17 && key != 0xFB18 && !agentBefore.contentEquals(partnerBefore))
            throw BudsError.VerificationFailed(
                "Identity record differs between buds — nothing was changed")
        val backup = LabIdentityBackup(key, agentBefore.hexCompact(), partnerBefore.hexCompact())
        onBackup(backup)
        writeNVKey(key, writeData, partner)
        val agentAfter = readNVKey(key)
        val partnerAfter = readNVKeyVia(key, partner)
        if (!agentAfter.contentEquals(writeData) || !partnerAfter.contentEquals(writeData))
            throw BudsError.VerificationFailed(
                "Identity write not verified on both buds (agent ${agentAfter.size} bytes, " +
                    "partner ${partnerAfter.size} bytes) — check both buds before retrying")
        return LabIdentityResult(key, backup, verified = true)
    }

    /** Result of one Lab packet-console frame; hex/describe are already masked for private NVKEYs. */
    data class LabPacketResult(
        val describe: String,
        val requestHex: String,
        val responseDescribe: String?,
        val responseHex: String?,
        val guardReason: String,
        val readOnly: Boolean,
        /** Frame was sent but nothing answered in time (a write may still have applied). */
        val timedOut: Boolean,
    )

    /**
     * Lab packet console (additive): sends one user-entered frame ONLY when
     * [OutgoingGuard]/[PEQSlots] already allow that exact frame — the guard
     * is re-checked here and again in [send], so the UI cannot widen it.
     * Read-only frames ([LabPacketConsole.Kind.READ_ONLY]) go as-is; writes
     * need the same gates as [labWriteIdentity]: [writeConfirmed] (the
     * experimental confirm dialog) + the typed [LabPacketConsole.Parsed.ackText]
     * acknowledgement, then [checkWritable] + [checkSlotsWritable] (verified
     * chip only). Private NVKEY values are masked in the session log (TX via
     * [redactedForLog], RX via [maskNVKeyReply]) and in the returned result.
     */
    suspend fun labSendPacket(
        frame: ByteArray,
        writeConfirmed: Boolean = false,
        typedAck: String? = null,
    ): LabPacketResult {
        val parsed = LabPacketConsole.parseFrame(frame)
            ?: throw BudsError.Blocked("not a valid RACE command frame")
        if (!parsed.allowed) throw BudsError.Blocked(parsed.guardReason)
        val readOnly = parsed.kind == LabPacketConsole.Kind.READ_ONLY
        if (!readOnly) {
            if (!writeConfirmed || typedAck?.trim() != parsed.ackText)
                throw BudsError.Blocked("experimental write confirmation required")
            checkWritable(); checkSlotsWritable()
        }
        suspend fun exchange(): LabPacketResult {
            maskNVKeyReply = parsed.privateKey != null
            try {
                val msg = request(frame, 4_000) { labResponseMatches(parsed.packet, it) }
                val response = labResponsePacket(parsed.packet, msg)
                return LabPacketResult(
                    describe = parsed.describe,
                    requestHex = parsed.maskedHex,
                    responseDescribe = response?.let { describe(it) },
                    responseHex = response?.let { LabPacketConsole.maskedResponseHex(parsed.packet, it) },
                    guardReason = parsed.guardReason,
                    readOnly = readOnly,
                    timedOut = false,
                )
            } catch (_: BudsError.Timeout) {
                return LabPacketResult(parsed.describe, parsed.maskedHex, null, null,
                    parsed.guardReason, readOnly, timedOut = true)
            } finally {
                if (maskNVKeyReply) keepMaskingPrivateReply()
                maskNVKeyReply = false
            }
        }
        // NVKEY answers name no key: never overlap another NVKEY read/write exchange.
        val nvkey = parsed.packet.id in setOf(RaceID.NVKEY_READ, RaceID.NVKEY_WRITE,
            RaceID.NVKEY_PREPARE, RaceID.RELAY)
        return if (nvkey) nvkeyLock.withLock { exchange() } else exchange()
    }

    /** Whether [msg] plausibly answers a console frame (parsed answers included). */
    private fun labResponseMatches(req: RacePacket, msg: FlyccMessage): Boolean = when (msg) {
        is FlyccMessage.Other -> {
            val p = msg.packet
            if (req.id == RaceID.RELAY) {
                p.id == RaceID.RELAY && p.type == RaceType.INDICATION &&
                    p.payload.size > 2 && RaceFrame.decodeOrNullAt(p.payload, 2) != null
            } else {
                p.id == req.id && p.type != RaceType.COMMAND && p.type != RaceType.COMMAND_NO_RESPONSE
            }
        }
        is FlyccMessage.NvkeyValue -> req.id == RaceID.NVKEY_READ
        is FlyccMessage.Info -> req.id == RaceID.VENDOR && req.payload.isNotEmpty() &&
            req.payload.u8(0) == VendorSub.INFO
        is FlyccMessage.Settings -> req.id == RaceID.VENDOR && req.payload.isNotEmpty() &&
            req.payload.u8(0) == VendorSub.SETTINGS
        is FlyccMessage.SetAck -> req.id == RaceID.VENDOR && req.payload.size >= 5 &&
            req.payload.u8(0) == VendorSub.SET
        is FlyccMessage.PeqAck -> req.id == RaceID.PEQ_REALTIME
        else -> false
    }

    /** The answering packet (rebuilt for parsed answers), for describe/masked hex. */
    private fun labResponsePacket(req: RacePacket, msg: FlyccMessage): RacePacket? = when (msg) {
        is FlyccMessage.Other -> msg.packet
        is FlyccMessage.NvkeyValue -> RacePacket(RaceType.RESPONSE, RaceID.NVKEY_READ,
            le16(msg.value.size) + msg.value)
        is FlyccMessage.Info -> RacePacket(RaceType.RESPONSE, RaceID.VENDOR, msg.data)
        is FlyccMessage.Settings -> RacePacket(RaceType.RESPONSE, RaceID.VENDOR, msg.settings.raw)
        is FlyccMessage.SetAck -> RacePacket(RaceType.RESPONSE, RaceID.VENDOR,
            bytesOf(VendorSub.SET, msg.setting, if (msg.ok) 1 else 0, 0, 0))
        is FlyccMessage.PeqAck -> RacePacket(RaceType.RESPONSE, RaceID.PEQ_REALTIME,
            bytesOf(if (msg.ok) 0 else 1))
        else -> null
    }

    /** Partner bud address from `0x0D00` (null when only one bud is connected). */
    private suspend fun partnerAddress(): ByteArray? {
        val msg = request(RaceFrame.encode(RaceType.COMMAND, RaceID.TARGETS, ByteArray(0))) {
            it is FlyccMessage.Other && it.packet.id == RaceID.TARGETS && it.packet.type == RaceType.RESPONSE
        } as FlyccMessage.Other
        val p = msg.packet.payload
        return if (p.size >= 2) p.copyOfRange(0, 2) else null
    }

    /** [partnerAddress] for callers already holding [requestLock] (S52 engine). */
    private suspend fun partnerAddressLocked(timeoutMillis: Long): ByteArray? {
        val msg = requestLocked(
            RaceFrame.encode(RaceType.COMMAND, RaceID.TARGETS, ByteArray(0)), timeoutMillis,
        ) {
            it is FlyccMessage.Other && it.packet.id == RaceID.TARGETS && it.packet.type == RaceType.RESPONSE
        } as FlyccMessage.Other
        val p = msg.packet.payload
        return if (p.size >= 2) p.copyOfRange(0, 2) else null
    }

    /**
     * Relay for callers holding [requestLock]: returns the partner's inner
     * packet matching [match]; a relay rejection fails at once instead of
     * waiting for an indication that will not come.
     */
    private suspend fun relayPacketLocked(
        inner: ByteArray, partner: ByteArray, timeoutMillis: Long,
        match: (RacePacket) -> Boolean,
    ): RacePacket {
        fun innerOf(m: FlyccMessage): RacePacket? {
            val p = (m as? FlyccMessage.Other)?.packet ?: return null
            if (p.id != RaceID.RELAY || p.type != RaceType.INDICATION || p.payload.size < 8) return null
            return RaceFrame.decodeOrNullAt(p.payload, 2)
        }
        fun rejected(m: FlyccMessage): Boolean {
            val p = (m as? FlyccMessage.Other)?.packet ?: return false
            return p.id == RaceID.RELAY && p.type == RaceType.RESPONSE &&
                p.payload.size == 1 && p.payload.u8(0) != 0
        }
        val msg = requestLocked(
            RaceFrame.encode(RaceType.COMMAND, RaceID.RELAY, partner + inner), timeoutMillis,
        ) { m -> rejected(m) || innerOf(m)?.let(match) == true }
        if (rejected(msg)) throw BudsError.Rejected
        return innerOf(msg) ?: throw BudsError.Rejected
    }

    private suspend fun writeNVKey(key: Int, data: ByteArray, partner: ByteArray?) {
        val prep = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_PREPARE, le16(data.size))
        val write = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_WRITE, le16(key) + data)
        if (partner != null) {
            expect(relay(prep, partner), bytesOf(1))
            expect(relay(write, partner), bytesOf(0))
        }
        expect(response(prep), bytesOf(1))
        expect(response(write), bytesOf(0))
    }

    private suspend fun applySlot(slot: Int, partner: ByteArray?) {
        val prep = RaceFrame.encode(RaceType.COMMAND, RaceID.NVKEY_PREPARE, bytesOf(6, 0))
        val apply = RaceFrame.encode(RaceType.COMMAND, RaceID.PEQ_GROUP_APPLY, bytesOf(0) + le16(PEQSlots.keys(slot).coef))
        expect(response(prep), bytesOf(1))
        if (partner != null) expect(relay(apply, partner), bytesOf(0))
        expect(response(apply), bytesOf(0))
    }

    private suspend fun readNVKeyVia(key: Int, partner: ByteArray): ByteArray = nvkeyLock.withLock {
        maskNVKeyReply = key in PRIVATE_NVKEYS
        try {
            val d = relay(FlyccCommand.requestNVKey(key), partner)
            if (d.size < 2) throw BudsError.Rejected
            val n = d.u16(0)
            if (d.size >= 2 + n && n >= 1) d.copyOfRange(2, 2 + n) else ByteArray(0)
        } finally {
            if (maskNVKeyReply) keepMaskingPrivateReply()
            maskNVKeyReply = false
        }
    }

    private fun expect(got: ByteArray, wanted: ByteArray) {
        if (!got.contentEquals(wanted)) throw BudsError.Rejected
    }

    /** Payload of the agent's response to one command. */
    private suspend fun response(frame: ByteArray): ByteArray {
        val id = frame.u16(4)
        val msg = request(frame, 4_000) { it is FlyccMessage.Other && it.packet.id == id && it.packet.type == RaceType.RESPONSE }
        return (msg as FlyccMessage.Other).packet.payload
    }

    /** Payload of the partner's answer to a relayed command (indication `0x0D01`: address + inner response frame). */
    private suspend fun relay(inner: ByteArray, partner: ByteArray): ByteArray {
        val id = inner.u16(4)
        fun innerOf(m: FlyccMessage): RacePacket? {
            val p = (m as? FlyccMessage.Other)?.packet ?: return null
            if (p.id != RaceID.RELAY || p.type != RaceType.INDICATION || p.payload.size < 8) return null
            return RaceFrame.decodeOrNullAt(p.payload, 2)
        }
        val msg = request(RaceFrame.encode(RaceType.COMMAND, RaceID.RELAY, partner + inner), 4_000) { innerOf(it)?.id == id }
        return innerOf(msg)?.payload ?: throw BudsError.Rejected
    }

    // ---- Diagnostics (read only)

    /** Reads everything for a diagnostic report. Only read commands; unanswered reads are recorded as such. */
    suspend fun collectDiagnostics(platform: String? = null): Diagnostics {
        runCatching { ensureChip() }
        val info = runCatching {
            (request(FlyccCommand.requestInfo()) { it is FlyccMessage.Info } as FlyccMessage.Info).data.hex()
        }.getOrNull()
        val settings = runCatching { readSettings().raw.hex() }.getOrNull()
        val short = minOf(requestTimeoutMillis, 1_500)
        val nvkeys = linkedMapOf<String, String>()
        for ((key, label) in Diagnostics.nvKeys) {
            nvkeys["0x%04X %s".format(key, label)] = try {
                readNVKey(key, short).let {
                    when {
                        it.isEmpty() -> "empty"
                        key in PRIVATE_NVKEYS -> "set, ${it.size} bytes (content hidden)"
                        else -> it.hex()
                    }
                }
            } catch (e: BudsError.NotConnected) {
                throw e
            } catch (_: Exception) {
                "no answer"
            }
        }
        val mmi = linkedMapOf<String, String>()
        for ((module, label) in Diagnostics.mmiModules) {
            mmi["Module $module $label"] = try {
                val msg = request(FlyccCommand.requestMMIConfig(module), short) {
                    it is FlyccMessage.Other && it.packet.id == RaceID.MMI_CONFIG_GET
                }
                (msg as FlyccMessage.Other).packet.payload.hex()
            } catch (e: BudsError.NotConnected) {
                throw e
            } catch (_: Exception) {
                "no answer"
            }
        }
        val queries = linkedMapOf<String, String>()
        for ((name, frame, id) in listOf(Triple("0x1E08 Build info", FlyccCommand.requestBuildInfo(), RaceID.BUILD_INFO),
                Triple("0x0CCF Audio link", FlyccCommand.requestAudioLink(), RaceID.AUDIO_LINK))) {
            queries[name] = try {
                (request(frame, short) { it is FlyccMessage.Other && it.packet.id == id } as FlyccMessage.Other).packet.payload.hex()
            } catch (e: BudsError.NotConnected) {
                throw e
            } catch (_: Exception) {
                "no answer"
            }
        }
        val s = _state.value
        val entries = _log.value
        val log = ArrayList<String>(minOf(200, entries.size))
        for (i in maxOf(0, entries.size - 200) until entries.size) {
            val e = entries[i]
            log += "${java.time.Instant.ofEpochMilli(e.time)} ${e.direction.name} ${e.text}" +
                if (e.bytes.isEmpty()) "" else " | " + e.bytes.hex()
        }
        return Diagnostics(
            created = java.time.Instant.now(), chip = s.chip?.name, firmware = s.chip?.firmware,
            access = s.writeAccess.rawName, info = info, settings = settings, nvkeys = nvkeys, mmiConfig = mmi, queries = queries,
            log = log, platform = platform,
        )
    }

    // ---- Internals

    /** One NVKEY read (`0x0A00`), queued behind any other NVKEY read. */
    suspend fun readNVKey(key: Int, timeoutMillis: Long? = null): ByteArray = nvkeyLock.withLock {
        nvkeyQuietUntil?.let { until ->
            val wait = until - System.nanoTime() / 1_000_000
            if (wait > 0) delay(wait)
        }
        nvkeyQuietUntil = null
        maskNVKeyReply = key in PRIVATE_NVKEYS
        try {
            val msg = request(FlyccCommand.requestNVKey(key), timeoutMillis) { it is FlyccMessage.NvkeyValue }
            (msg as FlyccMessage.NvkeyValue).value
        } catch (e: BudsError.Timeout) {
            // A late answer lands as unsolicited during the pause instead of answering the next read.
            nvkeyQuietUntil = System.nanoTime() / 1_000_000 + NVKEY_LATE_GRACE_MILLIS
            throw e
        } finally {
            if (maskNVKeyReply) keepMaskingPrivateReply()
            maskNVKeyReply = false
        }
    }

    /** Set while a private NVKEY is being read: its answer is logged without content. */
    private var maskNVKeyReply = false

    /**
     * Masking stays on this long after a private exchange ends: a late answer
     * (after a timeout, or a duplicate) lands unsolicited and must not be
     * logged in full just because the exchange already returned.
     */
    private var maskNVKeyReplyUntilMillis = 0L

    private fun keepMaskingPrivateReply() {
        maskNVKeyReplyUntilMillis = System.nanoTime() / 1_000_000 + NVKEY_LATE_GRACE_MILLIS
    }

    private fun maskingPrivateReply(): Boolean =
        maskNVKeyReply || System.nanoTime() / 1_000_000 < maskNVKeyReplyUntilMillis
    /** No NVKEY read before this (after a timeout, see [NVKEY_LATE_GRACE_MILLIS]). */
    private var nvkeyQuietUntil: Long? = null

    private suspend fun setAndVerify(frame: ByteArray, setting: Int, label: String, check: (DeviceSettings) -> Boolean) {
        val ack = request(frame) { it is FlyccMessage.SetAck && it.setting == setting } as FlyccMessage.SetAck
        if (!ack.ok) throw BudsError.Rejected
        val after = readSettings()
        if (!check(after)) throw BudsError.VerificationFailed("$label not applied")
    }

    /** Sends [frame] and waits for the first message that [match]es. Must run on [scope]'s thread. */
    suspend fun request(frame: ByteArray, timeoutMillis: Long? = null, match: (FlyccMessage) -> Boolean): FlyccMessage =
        requestLock.withLock { requestLocked(frame, timeoutMillis, match) }

    private suspend fun requestLocked(frame: ByteArray, timeoutMillis: Long?, match: (FlyccMessage) -> Boolean): FlyccMessage {
        val waiter = Waiter(match, CompletableDeferred())
        waiters += waiter
        try {
            send(frame)
            return withTimeout(timeoutMillis ?: requestTimeoutMillis) { waiter.result.await() }
        } catch (_: TimeoutCancellationException) {
            throw BudsError.Timeout
        } finally {
            waiters.remove(waiter)
        }
    }

    /**
     * Flashes a verified AB157x TWS FOTA package to both buds ([FotaFlash]).
     * Holds the request lock for the whole update and pauses the keep-alive,
     * so no settings read can interleave with FOTA frames.
     */
    /** Read-only: hash active CM4+ROFS (0x0431) and match Studio's catalog. */
    suspend fun verifyInstalledFirmware(): InstalledFirmwareVerify.Result {
        // Borrowed version: no catalog entry fits these earbuds.
        readFotaCompanyOnce()
        if (_state.value.borrowsVersion)
            return InstalledFirmwareVerify.classify(null, null, null)
        val project = FirmwareFileVerify.extractProjectCode(_state.value.chip?.firmware)
        val cm4Length = InstalledFirmwareVerify.ENTRIES.firstOrNull { it.project == project }?.cm4Length
            ?: return InstalledFirmwareVerify.classify(project, null, null)
        suspend fun hash(addr: Int, len: Int): String? {
            val q = ByteArray(10); q[1] = 0
            le32(addr.toLong()).copyInto(q, 2); le32(len.toLong()).copyInto(q, 6)
            repeat(2) {
                try {
                    val msg = request(RaceFrame.encode(RaceType.COMMAND, 0x0431, q),
                        maxOf(8000L, (len / 65536 + 1) * 1000L)) {
                        it is FlyccMessage.Other && it.packet.id == 0x0431 &&
                            it.packet.type == RaceType.INDICATION && it.packet.payload.size >= 43
                    }
                    val p = (msg as FlyccMessage.Other).packet.payload
                    if (p[0].toInt() == 0) return p.hexCompact(11, 43)
                } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }
            return null
        }
        val rofs = hash(InstalledFirmwareVerify.ROFS_ADDR, InstalledFirmwareVerify.ROFS_LENGTH)
        val cm4 = if (rofs != null) hash(InstalledFirmwareVerify.CM4_ADDR, cm4Length) else null
        return InstalledFirmwareVerify.classify(project, cm4, rofs, _state.value.chip?.firmware)
    }

    /** Lab Firmware Dumper (site parity): read-only flash pages via 0x0403. */
    suspend fun dumpFlash(startAddr: Int, length: Int, onProgress: (Int, Int) -> Unit): ByteArray {
        require(startAddr % 256 == 0 && length % 256 == 0 && length > 0 && startAddr + length <= 0x01000000)
        val pages = length / 256; val out = ByteArray(length)
        for (i in 0 until pages) {
            val addr = startAddr + i * 256
            val q = ByteArray(6); q[1] = 1; le32(addr.toLong()).copyInto(q, 2)
            var done = false
            repeat(3) {
                if (!done) try {
                    val msg = request(RaceFrame.encode(RaceType.COMMAND, 0x0403, q), 5000) {
                        it is FlyccMessage.Other && it.packet.id == 0x0403 && it.packet.payload.size >= 8
                    }
                    val p = (msg as FlyccMessage.Other).packet.payload
                    if (p[0].toInt() == 0 && p.size == 8 + 256) {
                        p.copyOfRange(8, 8 + 256).copyInto(out, i * 256); done = true
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }
            if (!done) error("Flash read failed at 0x${addr.toString(16)}")
            if (i % 8 == 0 || i + 1 == pages) onProgress(i + 1, pages)
        }
        return out
    }

    // ---- S52 sound restore (chimes only; generic S52 flashing stays blocked).
    // The caller supplies the sound image bytes (download is outside race
    // logic); the engine verifies the pinned SHA-256, both buds' identity,
    // partitions, update state and existing sounds before writing, and can
    // only erase/write inside the sound area. Holds the request lock and
    // pauses keep-alive for the whole operation, like a flash.

    private fun s52Channel(): S52Channel = object : S52Channel {
        override val connected: Boolean get() = _state.value.isReady
        override suspend fun request(
            frame: ByteArray, timeoutMillis: Long, match: (RacePacket) -> Boolean,
        ): RacePacket {
            val msg = requestLocked(frame, timeoutMillis) {
                it is FlyccMessage.Other && match(it.packet)
            }
            return (msg as FlyccMessage.Other).packet
        }
        override suspend fun relay(
            frame: ByteArray, partner: ByteArray, timeoutMillis: Long,
            match: (RacePacket) -> Boolean,
        ): RacePacket = relayPacketLocked(frame, partner, timeoutMillis, match)
        override suspend fun partner(): ByteArray? = partnerAddressLocked(1_500)
    }

    private suspend fun <T> withS52Lock(block: suspend () -> T): T {
        if (!_state.value.isReady) throw BudsError.NotConnected
        keepAlive?.cancel(); keepAlive = null
        try {
            return requestLock.withLock { block() }
        } finally {
            if (_state.value.isReady && keepAliveMillis > 0) {
                keepAlive = scope.launch {
                    while (isActive) {
                        delay(keepAliveMillis)
                        if (!_state.value.isReady) return@launch
                        runCatching { readSettings() }
                    }
                }
            }
        }
    }

    /** Read-only S52 sound check: which bud lacks its sounds, may they be restored? */
    suspend fun checkS52Sounds(
        image: ByteArray, onProgress: (FotaProgress) -> Unit = {},
    ): S52Sounds.Check {
        ensureChip()
        requireNotBorrowed()
        return withS52Lock { S52SoundRestore(s52Channel(), onProgress).check(image) }
    }

    /**
     * Restore S52 chimes from the pinned sound [image] (caller downloads
     * it). Refuses before writing on any identity/partition/update-state/
     * other-sounds/battery problem; see [S52Sounds].
     */
    suspend fun restoreS52Sounds(
        image: ByteArray, onProgress: (FotaProgress) -> Unit = {},
    ): S52Sounds.Result {
        if (!writesAllowed()) throw BudsError.Blocked("earbuds not recognised yet")
        ensureChip()
        requireNotBorrowed()
        val battery = _state.value.battery
        fun level(percent: Int?) = percent?.takeIf { it in 1..100 }
        val charging = battery?.left?.charging == true || battery?.right?.charging == true
        return withS52Lock {
            S52SoundRestore(s52Channel(), onProgress).restore(
                image,
                batteryConnected = level(battery?.left?.percent)
                    ?: level(battery?.right?.percent),
                batteryPartner = level(battery?.right?.percent)
                    ?: level(battery?.left?.percent),
                charging = charging,
            )
        }
    }

    suspend fun flashFirmware(
        data: ByteArray, fileName: String? = null,
        onProgress: (FotaProgress) -> Unit,
    ): FotaPackageInfo {
        checkWritable()
        requireNotBorrowed()
        val s = _state.value
        val chip = s.chip ?: throw BudsError.UnverifiedChip("unknown")
        if (!chip.isVerified) throw BudsError.UnverifiedChip(chip.shortName)
        if (!s.isReady) throw BudsError.NotConnected
        val battery = s.battery
        fun level(percent: Int?) = percent?.takeIf { it in 1..100 }
        keepAlive?.cancel(); keepAlive = null
        try {
            return requestLock.withLock {
                // Only rejections arriving during THIS flash count: an old
                // 0x1C11 rejection still in the unsolicited deque (from an
                // earlier attempt) must not fail a commit that succeeded.
                val rejectionBaseline = unsolicited.lastOrNull()
                val channel = object : FotaChannel {
                    override val connected: Boolean get() = _state.value.isReady
                    override suspend fun request(
                        frame: ByteArray, timeoutMillis: Long, match: (RacePacket) -> Boolean,
                    ): RacePacket {
                        val msg = requestLocked(frame, timeoutMillis) {
                            it is FlyccMessage.Other && match(it.packet)
                        }
                        return (msg as FlyccMessage.Other).packet
                    }
                    override fun send(frame: ByteArray) = this@BudsSession.send(frame)
                    override fun commitRejection(): Int? {
                        // Newest matching unsolicited packet, scanned in place
                        // (was map + filterIsInstance + lastOrNull: two lists).
                        for (i in unsolicited.indices.reversed()) {
                            if (unsolicited[i] === rejectionBaseline) break
                            val p = (unsolicited[i].message as? FlyccMessage.Other)?.packet ?: continue
                            if (p.id == 0x1C11 && p.payload.isNotEmpty() && p.payload.u8(0) != 0) {
                                return p.payload.u8(0)
                            }
                        }
                        return null
                    }
                }
                FotaFlash(channel, onProgress).flash(
                    data, chip.firmware,
                    level(battery?.left?.percent), level(battery?.right?.percent),
                    company = s.fotaCompany, fileName = fileName,
                )
            }
        } finally {
            if (_state.value.isReady && keepAliveMillis > 0) {
                keepAlive = scope.launch {
                    while (isActive) {
                        delay(keepAliveMillis)
                        if (!_state.value.isReady) return@launch
                        runCatching { readSettings() }
                    }
                }
            }
        }
    }

    /**
     * Experimental single-unit Max flashing (H20/H230/H23). Gate: explicit confirmation
     * for the exact connected project + [MaxPreflight] (held/tester/mismatch/dual-cup/
     * chip/battery) enforced again inside [MaxFlash]. Holds the request lock throughout.
     */
    suspend fun flashMaxFirmware(
        data: ByteArray, fileName: String?,
        confirmation: ExperimentalConfirmation?,
        onProgress: (FotaProgress) -> Unit,
    ): FotaPackageInfo {
        if (!writesAllowed()) throw BudsError.Blocked("earbuds not recognised yet")
        ensureChip()
        // Borrowed first: a confirmed Max project does not lift it.
        requireNotBorrowed()
        val s = _state.value
        val chip = s.chip ?: throw BudsError.UnverifiedChip("unknown")
        if (!s.isReady) throw BudsError.NotConnected
        val deviceProject = FirmwareFileVerify.extractProjectCode(chip.firmware)
        ExperimentalGate.requireConfirmed(confirmation, ExperimentalFamily.MAX, deviceProject)
        fun level(percent: Int?) = percent?.takeIf { it in 1..100 }
        val battery = level(s.battery?.left?.percent) ?: level(s.battery?.right?.percent)
        keepAlive?.cancel(); keepAlive = null
        try {
            return requestLock.withLock {
                // See flashFirmware: ignore rejections from before this flash.
                val rejectionBaseline = unsolicited.lastOrNull()
                val channel = object : FotaChannel {
                    override val connected: Boolean get() = _state.value.isReady
                    override suspend fun request(
                        frame: ByteArray, timeoutMillis: Long, match: (RacePacket) -> Boolean,
                    ): RacePacket {
                        val msg = requestLocked(frame, timeoutMillis) {
                            it is FlyccMessage.Other && match(it.packet)
                        }
                        return (msg as FlyccMessage.Other).packet
                    }
                    override fun send(frame: ByteArray) = this@BudsSession.send(frame)
                    override fun commitRejection(): Int? {
                        for (i in unsolicited.indices.reversed()) {
                            if (unsolicited[i] === rejectionBaseline) break
                            val p = (unsolicited[i].message as? FlyccMessage.Other)?.packet ?: continue
                            if ((p.id == 0x1C11 || p.id == 0x1C02) &&
                                p.payload.isNotEmpty() && p.payload.u8(0) != 0 &&
                                p.payload.u8(0) != 0xD0 && p.payload.u8(0) != 0xD1
                            ) return p.payload.u8(0)
                        }
                        return null
                    }
                }
                MaxFlash(channel, onProgress).flashSingle(
                    data, deviceProject, chip.name, chip.firmware, fileName, battery, confirmation,
                    company = s.fotaCompany)
            }
        } finally {
            if (_state.value.isReady && keepAliveMillis > 0) {
                keepAlive = scope.launch {
                    while (isActive) {
                        delay(keepAliveMillis)
                        if (!_state.value.isReady) return@launch
                        runCatching { readSettings() }
                    }
                }
            }
        }
    }

    private fun send(frame: ByteArray) {
        val chip = _state.value.chip
        // Max colour context for the guard: info answer + colour read now, so setting 27 cannot cross tables
        // even on a path that did not go through setOption (backup restore, lab).
        val verdict = OutgoingGuard.check(frame, chip?.firmware, chip?.name,
            deviceInfo = _state.value.deviceInfo,
            currentMaxColor = _state.value.settings?.value(BudsOption.MAX_COLOR))
        if (!verdict.allowed) throw BudsError.Blocked(verdict.reason)
        try {
            transport.write(frame)
        } catch (e: TransportException) {
            throw if (e.message?.startsWith("blocked") == true) BudsError.Blocked(e.message!!) else BudsError.NotConnected
        } catch (_: Exception) {
            throw BudsError.NotConnected
        }
        appendLazy(LogEntry.Direction.TX,
            { RaceFrame.decodeOrNull(frame)?.let(::describe) ?: "?" },
            { redactedForLog(frame) })
    }

    private fun receive(chunk: ByteArray) {
        for (item in stream.feed(chunk)) {
            when (item) {
                is StreamItem.Packet -> {
                    heardOnThisLink = true
                    if (_state.value.isSilent) {
                        _state.update { it.copy(isSilent = false) }
                        append(LogEntry.Direction.INFO, "The earbuds answer again")
                        scope.launch {
                            runCatching { refresh() }
                            if (_state.value.isReady) onConnected?.invoke()
                        }
                    }
                    val p = item.packet
                    val msg = FlyccMessage.of(p)
                    // Test-build reports ride in the vendor status channel
                    // (0D 43 / 0D 44); capture them before waiter matching,
                    // which only sees the usual setting ack.
                    if (p.id == RaceID.VENDOR && p.type != RaceType.COMMAND) {
                        NodCorrection.parseReport(p.payload)?.let {
                            pendingNodReports?.trySend(it)
                        }
                        TwoDevices.parseLine(p.payload)?.let { line ->
                            _twoDevicesLog.update { log ->
                                (log + line).takeLast(TWO_DEVICES_LOG_LIMIT)
                            }
                            if (line.step == TwoDevices.STEP_ANSWER) {
                                pendingTwoDevicesLine?.complete(line)
                            }
                        }
                    }
                    // Encoded once for log + unsolicited; skipped entirely
                    // while the log is off and a waiter takes the packet.
                    val frameBytes = if (logEnabled) p.bytes else null
                    if (maskingPrivateReply() && (msg is FlyccMessage.NvkeyValue || p.id == RaceID.RELAY)) {
                        // Private NVKEY (name/serial/identity): keep header and length, not the content.
                        val size = (msg as? FlyccMessage.NvkeyValue)?.value?.size
                        appendLazy(LogEntry.Direction.RX,
                            { describe(p, msg) + ", content hidden" + (size?.let { " ($it bytes)" } ?: "") },
                            { redactedForLog(frameBytes ?: p.bytes, maskReply = true) })
                    } else {
                        appendLazy(LogEntry.Direction.RX,
                            { describe(p, msg) },
                            { redactedForLog(frameBytes ?: p.bytes) })
                    }
                    apply(msg)
                    val w = waiters.firstOrNull { it.match(msg) }
                    if (w != null) {
                        waiters.remove(w)
                        w.result.complete(msg)
                    } else {
                        unsolicited.addLast(Unsolicited(System.currentTimeMillis(), msg, frameBytes ?: p.bytes))
                        while (unsolicited.size > 50) unsolicited.removeFirst()
                    }
                }
                // While a private answer may still be arriving, a split/junk
                // chunk can carry its bytes: log the fact, not the content.
                is StreamItem.Junk -> append(LogEntry.Direction.RX, "No complete RACE frame",
                    if (maskingPrivateReply()) null else item.bytes)
                is StreamItem.Incomplete -> append(LogEntry.Direction.RX, "No complete RACE frame",
                    if (maskingPrivateReply()) null else item.bytes)
            }
        }
    }

    private fun apply(msg: FlyccMessage) {
        when (msg) {
            is FlyccMessage.BatteryMsg -> _state.update { it.copy(battery = msg.battery) }
            is FlyccMessage.Settings -> _state.update { it.copy(settings = msg.settings) }
            is FlyccMessage.Info -> _state.update { if (it.deviceInfo?.contentEquals(msg.data) == true) it else it.copy(deviceInfo = msg.data) }
            // Pushed when changed on the bud itself; re-read to keep the whole state consistent.
            is FlyccMessage.NoiseControlChanged -> scope.launch { runCatching { readSettings() } }
            is FlyccMessage.ConversationAwarenessChanged -> {
                _state.update { s -> s.settings?.let { cur ->
                    if (cur.raw.size > BudsOption.CONVERSATION_AWARENESS.raw)
                        s.copy(settings = cur.with(BudsOption.CONVERSATION_AWARENESS.raw, if (msg.on) 1 else 2)) else s
                } ?: s }
                scope.launch { runCatching { readSettings() } }
            }
            // Lid opened or closed (or buds in/out of the case): the push carries no levels, so read them.
            is FlyccMessage.StatusEvent -> if (msg.event == CASE_EVENT) scope.launch { runCatching { readBattery() } }
            else -> {}
        }
    }

    private fun linkReady() {
        heySiriConfirmedAtMillis = null
        _state.update { it.copy(isReady = true, isSilent = false, heySiriReconnecting = false) }
        heardOnThisLink = false
        stream.reset()
        append(LogEntry.Direction.INFO, "Connected")
        scope.launch {
            // Right after connecting the buds sometimes miss the first request; try the initial read a few times.
            for (attempt in 0 until 3) {
                try {
                    refresh()
                    break
                } catch (_: Exception) {
                    // Two tries and not a single packet: say so now (the keep-alive keeps asking, `receive`
                    // takes it from there) instead of after the third.
                    if (attempt >= 2 || !_state.value.isReady || (attempt > 0 && !heardOnThisLink)) break
                    delay(600)
                }
            }
            if (!_state.value.isReady) return@launch
            if (!heardOnThisLink) {
                _state.update { it.copy(isSilent = true) }
                append(LogEntry.Direction.INFO, "The earbuds do not answer")
                return@launch
            }
            onConnected?.invoke()
        }
        keepAlive?.cancel()
        val interval = keepAliveMillis
        if (interval <= 0) return
        keepAlive = scope.launch {
            while (isActive) {
                // Ask more often while the buds stay silent, so they come back quickly once they are free.
                delay(if (_state.value.isSilent) minOf(interval, 5_000) else interval)
                if (!_state.value.isReady) return@launch
                runCatching { readSettings() }
            }
        }
    }

    /** When a Hey Siri write + read-back last confirmed (monotonic ms). */
    private var heySiriConfirmedAtMillis: Long? = null

    private fun linkLost() {
        // Custom curve unknown after a reconnect (RAM only), other buds may connect next.
        // lastKnownChip deliberately survives: a report after the drop still
        // names the earbuds (model/chip/firmware only).
        val heySiri = HeySiriReconnect.isWithin(
            heySiriConfirmedAtMillis, System.nanoTime() / 1_000_000)
        heySiriConfirmedAtMillis = null
        val lastKnown = _state.value.lastKnownChip
        _state.update {
            it.copy(isReady = false, isSilent = false, customEQ = null, customSlots = null, chip = null, chipUnknown = false, deviceInfo = null,
                buildInfo = null, audioLink = null, transparencyGain = null, fotaCompany = null,
                heySiriReconnecting = heySiri)
        }
        buildInfoRead = false
        fotaCompanyRead = false
        keepAlive?.cancel()
        append(LogEntry.Direction.INFO, "Disconnected" +
            (lastKnown?.let { " (last known: ${it.name}, firmware ${it.firmware ?: "?"})" } ?: "") +
            if (heySiri) " - Hey Siri was just switched, reconnecting" else "")
        for (w in waiters.toList()) w.result.completeExceptionally(BudsError.NotConnected)
        waiters.clear()
    }

    /**
     * Frame bytes safe for the session log / packet export: a private NVKEY
     * write (TX, incl. relayed to the partner) keeps only header + key, never
     * the value — so a serial being written is not logged in full. A masked
     * NVKEY reply (RX, [maskReply]) keeps only its header. Everything else is
     * logged unchanged.
     */
    internal fun redactedForLog(frame: ByteArray, maskReply: Boolean = false): ByteArray {
        // Header-only parse in place: decodeOrNull copied the payload of
        // every TX/RX frame just to read its id and first payload bytes.
        // Payload of the outer frame starts at HEADER_SIZE; a relayed inner
        // frame starts 2 bytes into that payload (frame offset 8), its
        // payload at frame offset 14.
        val id = RaceFrame.completeFrameIdAt(frame, 0) ?: return frame
        val payloadSize = frame.size - RaceFrame.HEADER_SIZE
        if (maskReply && id == RaceID.NVKEY_READ) return frame.copyOf(minOf(8, frame.size))
        if (id == RaceID.NVKEY_WRITE && payloadSize >= 2 &&
            frame.u16(RaceFrame.HEADER_SIZE) in PRIVATE_NVKEYS)
            return frame.copyOf(minOf(8, frame.size)) // header + key only
        if (id == RaceID.RELAY && payloadSize > 2) {
            val innerId = relayInnerId(frame) ?: return frame
            if (maskReply && innerId == RaceID.NVKEY_READ)
                return frame.copyOf(minOf(16, frame.size)) // outer header + addr + inner header + length
            val innerPayloadSize = payloadSize - 2 - RaceFrame.HEADER_SIZE
            if (innerId == RaceID.NVKEY_WRITE && innerPayloadSize >= 2 &&
                frame.u16(14) in PRIVATE_NVKEYS)
                return frame.copyOf(minOf(16, frame.size)) // outer header + addr + inner header + key
        }
        return frame
    }

    /** Id of the frame relayed inside [frame] (at frame offset 8), else null. No copies. */
    private fun relayInnerId(frame: ByteArray): Int? {
        val at = RaceFrame.HEADER_SIZE + 2
        if (frame.size - at < RaceFrame.HEADER_SIZE) return null
        if (frame.u8(at) != RaceFrame.START && frame.u8(at) != RaceFrame.START_FOTA) return null
        if (RaceType.of(frame.u8(at + 1)) == null) return null
        val len = frame.u16(at + 2)
        if (len < 2 || frame.size - at != 4 + len) return null
        return frame.u16(at + 4)
    }

    /** [append] building text/bytes only when the log is on (packet path). */
    private inline fun appendLazy(
        dir: LogEntry.Direction, text: () -> String, bytes: () -> ByteArray,
    ) {
        if (!logEnabled) return
        append(dir, text(), bytes())
    }

    private fun append(dir: LogEntry.Direction, text: String, bytes: ByteArray? = null) {
        if (!logEnabled) return
        val entry = LogEntry(System.currentTimeMillis(), dir, text, bytes ?: EMPTY_BYTES)
        // One list copy per entry (was two once full), and no StateFlow CAS
        // retry copies when TX/RX append from different threads.
        synchronized(logLock) {
            val cur = _log.value
            _log.value = when {
                cur.size < logLimit -> cur + entry
                logLimit <= 0 -> emptyList()
                else -> ArrayList<LogEntry>(logLimit).apply {
                    addAll(cur.subList(cur.size - logLimit + 1, cur.size))
                    add(entry)
                }
            }
        }
    }

    companion object {
        private val EMPTY_BYTES = ByteArray(0)

        /** Status event `0D 06`: case lid / case state changed (sonabud). */
        const val CASE_EVENT = 0x06

        /** Captured two-devices lines kept in [twoDevicesLog]. */
        const val TWO_DEVICES_LOG_LIMIT = 500

        /**
         * NVKEYs that may hold what the user typed (the earbuds' name): the session log and the diagnostics report
         * show only their length, since reports often end up in public GitHub issues. Mirror of RaceKit.
         */
        val PRIVATE_NVKEYS = setOf(0xF203, 0xF202, 0x3901, 0xFB00, 0xFB01, 0xFB15, 0xFB17, 0xFB18, 0xFB02, 0xFB07, 0xFB19, 0xFB24)

        /**
         * After an NVKEY read timed out, the next one waits this long: the answer names no key, so a late answer to
         * the first would otherwise be taken for the second (AirReps Studio hit the same with late flash page replies).
         */
        const val NVKEY_LATE_GRACE_MILLIS = 1_000L

        fun describe(p: RacePacket): String = describe(p, null)

        /** [parsed] is the message receive() already built from [p]; describing must not parse it a second time. */
        internal fun describe(p: RacePacket, parsed: FlyccMessage?): String {
            val prefix = "${p.type.shortName} ${hexPrefixed(p.id, 4)}"
            val d = p.payload
            if (p.type == RaceType.COMMAND && p.id == RaceID.VENDOR && d.size >= 5 && d.u8(0) == VendorSub.SET) {
                val v = d.u8(4)
                return when (d.u8(1)) {
                    SettingID.NOISE_CONTROL -> "$prefix Noise Control → ${NoiseControl.of(v)?.logName ?: v}"
                    SettingID.EQ_PRESET -> "$prefix EQ-Preset → ${EQPreset.of(v)?.displayName ?: v}"
                    else -> BudsOption.of(d.u8(1))?.let { "$prefix ${it.logName} → $v" }
                        ?: "$prefix Setting ${hexPrefixed(d.u8(1), 2)} → $v"
                }
            }
            if (p.type == RaceType.COMMAND) {
                if (p.id == RaceID.VENDOR && d.isNotEmpty()) {
                    when (d.u8(0)) {
                        VendorSub.INFO -> return "$prefix Request device info"
                        VendorSub.SETTINGS -> return "$prefix Read settings"
                    }
                }
                if (p.id == RaceID.PEQ_REALTIME) {
                    AirohaPEQ.parseRealtimePayload(d)?.let { b ->
                        return "$prefix Custom EQ: ${b.firstOrNull()?.shorts?.firstOrNull() ?: 0} band(s), ${b.size} rates"
                    }
                }
                if (p.id == RaceID.NVKEY_READ && d.size == 4) return "$prefix Read NVKEY ${hexPrefixed(d.u16(0), 4)}"
                when (p.id) {
                    RaceID.NVKEY_PREPARE -> if (d.size == 2) return "$prefix Prepare NVKEY write (${d.u16(0)} bytes)"
                    RaceID.NVKEY_WRITE -> if (d.size >= 2) return "$prefix Write NVKEY ${hexPrefixed(d.u16(0), 4)} (EQ slot)"
                    RaceID.PEQ_GROUP_APPLY -> if (d.size == 3) return "$prefix Apply EQ slot (${hexPrefixed(d.u16(1), 4)})"
                    RaceID.EQ_SELECT -> if (d.size == 3) return "$prefix Select EQ group ${d.u8(2)}"
                    RaceID.EQ_CURRENT -> return "$prefix Read selected EQ group"
                    RaceID.TARGETS -> return "$prefix Request buds"
                    RaceID.RELAY -> if (d.size >= 8) {
                        RaceFrame.decodeOrNullAt(d, 2)?.let { return "$prefix to second bud: ${describe(it)}" }
                    }
                }
                return prefix
            }
            fun f(l: Level) = "${l.percent} %${if (l.charging) " ⚡" else ""}"
            return when (val m = parsed ?: FlyccMessage.of(p)) {
                is FlyccMessage.BatteryMsg -> m.battery.let {
                    "$prefix Battery L ${f(it.left)}, R ${f(it.right)}, Case ${f(it.case)}, lid ${if (it.lidOpen) "open" else "closed"}"
                }
                is FlyccMessage.Settings ->
                    "$prefix Settings: ${m.settings.noiseControl?.logName ?: "?"}, EQ ${m.settings.eqPreset?.displayName
                        ?: m.settings.eqSelection?.let { if (it > EQPreset.entries.size) "group $it (custom slot)" else null } ?: "?"}"
                is FlyccMessage.SetAck -> "$prefix Set ${hexPrefixed(m.setting, 2)}: ${if (m.ok) "OK" else "rejected"}"
                is FlyccMessage.NoiseControlChanged -> "$prefix Noise Control on the bud → ${m.value.logName}"
                is FlyccMessage.GameModeChanged -> "$prefix Gaming mode ${if (m.on) "on" else "off"}"
                is FlyccMessage.ConversationAwarenessChanged -> "$prefix Conversation Awareness ${if (m.on) "on" else "off"}"
                is FlyccMessage.StatusEvent -> "$prefix Status-Event ${hexPrefixed(m.event, 2)}"
                is FlyccMessage.Info -> "$prefix Device info"
                is FlyccMessage.NvkeyValue -> "$prefix NVKEY value (${m.value.size} bytes)"
                is FlyccMessage.PeqAck -> "$prefix Custom EQ: ${if (m.ok) "OK" else "rejected"}"
                is FlyccMessage.Other -> prefix
            }
        }
    }
}
