package io.github.janhurn9400.flyeq.race

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** Transport-neutral identity. [idHash] must be an app-local hash, never a raw Bluetooth address. */
data class EarbudDevice(val idHash: String, val displayLabel: String, val transport: TransportKind)

enum class TransportKind { BLE_GATT, CLASSIC_SPP, SIMULATED }
enum class TransportState { DISCONNECTED, CONNECTING, CONNECTED, FAILED }

/** Byte stream contract shared by BLE GATT, RFCOMM and simulators. Frames may be fragmented on [incoming]. */
interface EarbudTransport {
    val kind: TransportKind
    val state: StateFlow<TransportState>
    val incoming: SharedFlow<ByteArray>
    suspend fun connect(device: EarbudDevice)
    suspend fun write(bytes: ByteArray)
    suspend fun close()
}

sealed interface Capability {
    data class Battery(val case: Boolean) : Capability
    data class NoiseControl(val modes: Set<String>, val strength: Boolean = false) : Capability
    data class Equalizer(val bands: Int, val persistentSlots: Int = 0) : Capability
    data class Gestures(val remappable: Boolean) : Capability
    data object Identity : Capability
    data object Diagnostics : Capability
}

data class EarbudCapabilities(val items: Set<Capability> = emptySet()) {
    fun supports(capability: Capability): Boolean = capability in items
}

enum class CommandTier { READ_ONLY, REVERSIBLE, PERSISTENT, DANGEROUS }
data class SessionCommand(val name: String, val tier: CommandTier, val frame: ByteArray)
data class SessionEvent(val direction: Direction, val byteCount: Int, val note: String) {
    enum class Direction { TX, RX, STATE }
}

/**
 * Phase 1 serialized command gate. It deliberately does not identify devices or generate protocol bytes;
 * only registered drivers may create commands, and dangerous commands are always refused here.
 */
class EarbudSessionManager(
    private val transport: EarbudTransport,
    scope: CoroutineScope,
    private val timeoutMillis: Long = 3_000,
) {
    private val queue = Channel<PendingCommand>(Channel.UNLIMITED)
    private val commandLock = Mutex()
    private val _events = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()
    val transportState: StateFlow<TransportState> = transport.state

    private data class PendingCommand(val command: SessionCommand, val result: kotlinx.coroutines.CompletableDeferred<Unit>)

    init {
        scope.launch {
            for (pending in queue) {
                try {
                    require(pending.command.tier != CommandTier.DANGEROUS) { "Dangerous commands are disabled" }
                    check(transport.state.value == TransportState.CONNECTED) { "Not connected" }
                    commandLock.withLock {
                        withTimeout(timeoutMillis) { transport.write(pending.command.frame) }
                    }
                    _events.emit(SessionEvent(SessionEvent.Direction.TX, pending.command.frame.size, pending.command.tier.name))
                    pending.result.complete(Unit)
                } catch (error: Throwable) {
                    pending.result.completeExceptionally(error)
                }
            }
        }
        scope.launch {
            transport.incoming.collect { bytes ->
                _events.emit(SessionEvent(SessionEvent.Direction.RX, bytes.size, "Received data"))
            }
        }
    }

    suspend fun connect(device: EarbudDevice) {
        require(device.transport == transport.kind) { "Transport does not match device" }
        transport.connect(device)
    }

    suspend fun execute(command: SessionCommand) {
        val result = kotlinx.coroutines.CompletableDeferred<Unit>()
        queue.send(PendingCommand(command, result))
        result.await()
    }

    suspend fun close() {
        queue.close()
        transport.close()
    }
}

/** Test/demo byte transport with explicit connect/disconnect and observable writes. */
class SimulatedTransport(override val kind: TransportKind = TransportKind.SIMULATED) : EarbudTransport {
    private val _state = MutableStateFlow(TransportState.DISCONNECTED)
    override val state: StateFlow<TransportState> = _state.asStateFlow()
    private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 32)
    override val incoming: SharedFlow<ByteArray> = _incoming.asSharedFlow()
    val written = mutableListOf<ByteArray>()

    override suspend fun connect(device: EarbudDevice) { _state.value = TransportState.CONNECTED }
    override suspend fun write(bytes: ByteArray) {
        check(state.value == TransportState.CONNECTED) { "Not connected" }
        written += bytes.copyOf()
    }
    override suspend fun close() { _state.value = TransportState.DISCONNECTED }
    suspend fun emit(bytes: ByteArray) { _incoming.emit(bytes.copyOf()) }
    fun disconnect() { _state.value = TransportState.DISCONNECTED }
}
