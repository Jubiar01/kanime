package com.kanime.app.data.watchtogether

import com.kanime.app.data.api.CatalogConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

enum class WatchTogetherConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
}

sealed interface WatchTogetherTransportEvent {
    data object Opened : WatchTogetherTransportEvent
    data class Message(val envelope: WatchTogetherEnvelope) : WatchTogetherTransportEvent
    data class Disconnected(val willReconnect: Boolean, val attempt: Int = 0, val reason: String = "") : WatchTogetherTransportEvent
    data class Error(val message: String) : WatchTogetherTransportEvent
}

interface WatchTogetherTransport {
    val connectionState: StateFlow<WatchTogetherConnectionState>
    val events: SharedFlow<WatchTogetherTransportEvent>

    fun connect(url: String)
    fun send(envelope: WatchTogetherEnvelope): Boolean
    fun disconnect(reason: String = "Client closed")
}

/**
 * OkHttp WebSocket client for Watch Together with exponential backoff reconnect + jitter (1s..30s).
 * Never crashes playback when sockets fail or close unexpectedly.
 */
class WatchTogetherClient(
    baseHttpClient: OkHttpClient = CatalogConfig.httpClient,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val randomJitterUnit: () -> Double = { ThreadLocalRandom.current().nextDouble() },
) : WatchTogetherTransport {

    private val wsClient: OkHttpClient by lazy {
        baseHttpClient.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = Any()

    private val _connectionState = MutableStateFlow(WatchTogetherConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<WatchTogetherConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<WatchTogetherTransportEvent>(extraBufferCapacity = 128)
    override val events: SharedFlow<WatchTogetherTransportEvent> = _events.asSharedFlow()

    private var activeSocket: WebSocket? = null
    private var activeUrl: String? = null
    private var connectionGeneration: Long = 0L
    private var reconnectAttempt: Int = 0
    private var reconnectJob: Job? = null
    private var manualDisconnect: Boolean = false

    override fun connect(url: String) {
        val cleanUrl = validateWebSocketUrl(url)
        if (cleanUrl == null) {
            _connectionState.value = WatchTogetherConnectionState.DISCONNECTED
            _events.tryEmit(WatchTogetherTransportEvent.Error("Enter a valid ws:// or wss:// relay URL"))
            return
        }

        val generation: Long
        val previousSocket: WebSocket?
        synchronized(lock) {
            reconnectJob?.cancel()
            reconnectJob = null
            manualDisconnect = false
            activeUrl = cleanUrl
            reconnectAttempt = 0
            connectionGeneration += 1
            generation = connectionGeneration
            previousSocket = activeSocket
            activeSocket = null
        }

        runCatching { previousSocket?.close(1000, "Replacing connection") }
        openSocket(cleanUrl, generation, isReconnect = false)
    }

    override fun send(envelope: WatchTogetherEnvelope): Boolean {
        val socket = synchronized(lock) { activeSocket } ?: return false
        val encoded = runCatching { WatchTogetherMessages.encode(envelope) }.getOrNull() ?: return false
        if (encoded.toByteArray(Charsets.UTF_8).size > WatchTogetherProtocol.MAX_MESSAGE_BYTES) return false
        return runCatching { socket.send(encoded) }.getOrDefault(false)
    }

    override fun disconnect(reason: String) {
        val socketToClose: WebSocket?
        synchronized(lock) {
            manualDisconnect = true
            connectionGeneration += 1
            reconnectJob?.cancel()
            reconnectJob = null
            reconnectAttempt = 0
            activeUrl = null
            socketToClose = activeSocket
            activeSocket = null
        }
        _connectionState.value = WatchTogetherConnectionState.DISCONNECTED
        runCatching { socketToClose?.close(1000, reason.take(64)) }
    }

    private fun openSocket(url: String, generation: Long, isReconnect: Boolean) {
        val request = runCatching {
            Request.Builder().url(url).build()
        }.getOrElse {
            _connectionState.value = WatchTogetherConnectionState.DISCONNECTED
            _events.tryEmit(WatchTogetherTransportEvent.Error("Invalid relay URL"))
            return
        }

        _connectionState.value = if (isReconnect) {
            WatchTogetherConnectionState.RECONNECTING
        } else {
            WatchTogetherConnectionState.CONNECTING
        }

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val accepted = synchronized(lock) {
                    if (manualDisconnect || generation != connectionGeneration) {
                        false
                    } else {
                        reconnectAttempt = 0
                        true
                    }
                }
                if (!accepted) {
                    runCatching { webSocket.close(1000, "Stale socket") }
                    return
                }
                _connectionState.value = WatchTogetherConnectionState.CONNECTED
                _events.tryEmit(WatchTogetherTransportEvent.Opened)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val isCurrent = synchronized(lock) { !manualDisconnect && generation == connectionGeneration }
                if (!isCurrent) return
                val envelope = WatchTogetherMessages.decode(text) ?: return
                _events.tryEmit(WatchTogetherTransportEvent.Message(envelope))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                runCatching { webSocket.close(1000, null) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleSocketEnd(generation, reason = reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val message = t.message?.take(80).orEmpty().ifBlank { "Connection failed" }
                handleSocketEnd(generation, reason = message)
            }
        }

        val ws = runCatching { wsClient.newWebSocket(request, listener) }.getOrNull()
        if (ws == null) {
            handleSocketEnd(generation, reason = "Unable to open WebSocket")
            return
        }

        val keepSocket = synchronized(lock) {
            if (manualDisconnect || generation != connectionGeneration) {
                false
            } else {
                activeSocket = ws
                true
            }
        }
        if (!keepSocket) {
            runCatching { ws.close(1000, "Cancelled") }
        }
    }

    private fun handleSocketEnd(generation: Long, reason: String) {
        val scheduleUrl: String?
        val attemptNumber: Int
        val wasManual: Boolean
        synchronized(lock) {
            if (generation != connectionGeneration) return
            activeSocket = null
            wasManual = manualDisconnect
            if (wasManual || activeUrl == null) {
                scheduleUrl = null
                attemptNumber = 0
            } else {
                scheduleUrl = activeUrl
                attemptNumber = reconnectAttempt + 1
                reconnectAttempt = attemptNumber
            }
        }

        if (wasManual || scheduleUrl == null) {
            _connectionState.value = WatchTogetherConnectionState.DISCONNECTED
            _events.tryEmit(WatchTogetherTransportEvent.Disconnected(willReconnect = false, reason = reason))
            return
        }

        _connectionState.value = WatchTogetherConnectionState.RECONNECTING
        _events.tryEmit(
            WatchTogetherTransportEvent.Disconnected(
                willReconnect = true,
                attempt = attemptNumber,
                reason = reason,
            ),
        )

        val delayMs = computeReconnectDelayMs(attempt = attemptNumber - 1, jitterUnit = randomJitterUnit())
        synchronized(lock) {
            if (manualDisconnect || generation != connectionGeneration) return
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                delay(delayMs)
                val shouldOpen = synchronized(lock) {
                    !manualDisconnect && generation == connectionGeneration && activeUrl == scheduleUrl
                }
                if (shouldOpen) {
                    openSocket(scheduleUrl, generation, isReconnect = true)
                }
            }
        }
    }

    companion object {
        const val DEFAULT_RELAY_URL = "wss://kanime-po1e.onrender.com"
        const val MIN_RECONNECT_DELAY_MS = 1_000L
        const val MAX_RECONNECT_DELAY_MS = 30_000L

        fun validateWebSocketUrl(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            if (!trimmed.startsWith("ws://", ignoreCase = true) &&
                !trimmed.startsWith("wss://", ignoreCase = true)
            ) {
                return null
            }
            return trimmed.takeIf { it.length <= 256 }
        }

        fun computeReconnectDelayMs(attempt: Int, jitterUnit: Double = 0.5): Long {
            val cappedAttempt = attempt.coerceIn(0, 5)
            val base = (MIN_RECONNECT_DELAY_MS * (1L shl cappedAttempt)).coerceAtMost(MAX_RECONNECT_DELAY_MS)
            val clampedJitter = jitterUnit.coerceIn(0.0, 1.0)
            // Jitter in [0.80, 1.20], clamped inside [1s, 30s].
            val factor = 0.8 + (0.4 * clampedJitter)
            return (base.toDouble() * factor).roundToLong().coerceIn(MIN_RECONNECT_DELAY_MS, MAX_RECONNECT_DELAY_MS)
        }
    }
}
