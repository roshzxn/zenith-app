package com.zenith.app.data.ai.live

import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readReason
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

/**
 * Persistent bidirectional WebSocket client for Gemini Live API using Ktor OkHttp engine.
 * Supports ephemeral token & dev API key auth, transparent session resumption, and keep-alive pings.
 */
class GeminiLiveClient {

    private val httpClient = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(10, TimeUnit.SECONDS)
                readTimeout(0, TimeUnit.SECONDS) // streaming socket
                pingInterval(20, TimeUnit.SECONDS)
            }
        }
        install(WebSockets) {
            pingIntervalMillis = 20_000
        }
    }

    private var sessionScope: CoroutineScope? = null
    private var socketJob: Job? = null
    @Volatile
    private var activeSession: DefaultClientWebSocketSession? = null
    @Volatile
    private var userClosed: Boolean = false
    @Volatile
    private var lastResumptionHandle: String? = null

    private val _events = MutableSharedFlow<LiveServerEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<LiveServerEvent> = _events.asSharedFlow()

    val isConnected: Boolean
        get() = activeSession?.isActive == true

    /**
     * Pre-resolves DNS and warms TLS for generativelanguage.googleapis.com to shave ~300-600ms off connect.
     */
    fun prewarm() {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val client = OkHttpClient.Builder()
                    .connectTimeout(4, TimeUnit.SECONDS)
                    .readTimeout(4, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/")
                    .head()
                    .build()
                client.newCall(req).execute().use { /* connection warmed */ }
            }
        }
    }

    fun connect(
        auth: LiveAuthResult,
        voiceName: String,
        systemInstruction: String,
        toolDeclarations: JSONArray,
        onReconnecting: () -> Unit = {}
    ) {
        disconnect()
        userClosed = false
        lastResumptionHandle = null

        val url = when (auth) {
            is LiveAuthResult.EphemeralToken -> GeminiLiveProtocol.buildConstrainedWsUrl(auth.token)
            is LiveAuthResult.DirectApiKey -> GeminiLiveProtocol.buildDirectKeyWsUrl(auth.apiKey)
            is LiveAuthResult.Unavailable -> {
                _events.tryEmit(LiveServerEvent.Error(null, auth.reason))
                return
            }
        }
        val model = when (auth) {
            is LiveAuthResult.EphemeralToken -> auth.model
            is LiveAuthResult.DirectApiKey -> auth.model
            is LiveAuthResult.Unavailable -> GEMINI_LIVE_DEFAULT_MODEL
        }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        sessionScope = scope
        socketJob = scope.launch {
            var attempt = 0
            while (isActive && !userClosed && attempt <= 3) {
                if (attempt > 0) {
                    onReconnecting()
                    delay(minOf(4000L, 600L * (1 shl attempt)))
                }
                var shouldReconnect = false
                var receivedSetupComplete = false
                var emittedError = false
                val authLabel = when (auth) {
                    is LiveAuthResult.EphemeralToken -> "EPHEMERAL"
                    is LiveAuthResult.DirectApiKey -> "DIRECT_KEY"
                    is LiveAuthResult.Unavailable -> "UNAVAILABLE"
                }
                val connectStartMs = System.currentTimeMillis()
                try {
                    safeLogI("Connecting attempt=${attempt + 1} auth=$authLabel model=$model tools=${toolDeclarations.length()}")
                    val ws = httpClient.webSocketSession(url)
                    activeSession = ws

                    val setupJson = GeminiLiveProtocol.buildSetupMessage(
                        model = model,
                        voiceName = voiceName,
                        systemInstruction = systemInstruction,
                        toolDeclarations = toolDeclarations,
                        resumeHandle = lastResumptionHandle
                    )
                    safeLogI("WS open (${System.currentTimeMillis() - connectStartMs}ms); sending setup bytes=${setupJson.toByteArray(Charsets.UTF_8).size}")
                    ws.send(Frame.Text(setupJson))

                    for (frame in ws.incoming) {
                        val text = when (frame) {
                            is Frame.Text -> frame.readText()
                            is Frame.Binary -> frame.data.decodeToString()
                            is Frame.Close -> {
                                safeLogW("Received Close frame: ${frame.readReasonSummary()}")
                                continue
                            }
                            else -> continue
                        }
                        val parsed = GeminiLiveProtocol.parseServerMessage(text)
                        for (evt in parsed) {
                            when (evt) {
                                is LiveServerEvent.SetupComplete -> {
                                    receivedSetupComplete = true
                                    safeLogI("SetupComplete received (${System.currentTimeMillis() - connectStartMs}ms)")
                                    _events.tryEmit(evt)
                                }
                                is LiveServerEvent.SessionResumptionUpdate -> {
                                    if (evt.resumable) lastResumptionHandle = evt.newHandle
                                }
                                is LiveServerEvent.GoAway -> {
                                    safeLogW("GoAway timeLeftMs=${evt.timeLeftMs}")
                                    if (!lastResumptionHandle.isNullOrBlank()) {
                                        shouldReconnect = true
                                    }
                                    _events.tryEmit(evt)
                                }
                                is LiveServerEvent.Error -> {
                                    emittedError = true
                                    safeLogE("Server error code=${evt.code} msg=${sanitizeErrorMessage(evt.message)}")
                                    _events.tryEmit(evt.copy(message = sanitizeErrorMessage(evt.message)))
                                }
                                else -> _events.tryEmit(evt)
                            }
                        }
                    }

                    val closeReason = withTimeoutOrNull(800L) {
                        runCatching { ws.closeReason.await() }.getOrNull()
                    }
                    safeLogW("WS incoming ended userClosed=$userClosed setupComplete=$receivedSetupComplete shouldReconnect=$shouldReconnect closeCode=${closeReason?.code} closeMsg=${sanitizeErrorMessage(closeReason?.message)}")

                    if (!userClosed && (shouldReconnect || (!lastResumptionHandle.isNullOrBlank() && receivedSetupComplete))) {
                        attempt++
                        continue
                    }
                    if (!userClosed && !emittedError) {
                        val code = closeReason?.code?.toInt()
                        val msg = formatCloseError(closeReason, receivedSetupComplete)
                        _events.tryEmit(LiveServerEvent.Error(code = code, message = msg))
                    }
                    break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    val safeMsg = sanitizeErrorMessage(e.message)
                    safeLogE("WS exception ${e.javaClass.simpleName}: $safeMsg")
                    if (userClosed) break
                    if (!lastResumptionHandle.isNullOrBlank() && receivedSetupComplete && attempt < 3) {
                        attempt++
                        continue
                    }
                    _events.tryEmit(
                        LiveServerEvent.Error(
                            code = null,
                            message = safeMsg.ifBlank { "Live voice connection lost." }
                        )
                    )
                    break
                } finally {
                    activeSession = null
                }
            }
        }
    }

    suspend fun sendAudioChunk(pcm16kHz: ByteArray) {
        val ws = activeSession ?: return
        if (!ws.isActive || pcm16kHz.isEmpty()) return
        runCatching {
            ws.send(Frame.Text(GeminiLiveProtocol.buildRealtimeAudioMessage(pcm16kHz)))
        }
    }

    suspend fun sendTextMessage(text: String) {
        val ws = activeSession ?: return
        if (!ws.isActive || text.isBlank()) return
        runCatching {
            ws.send(Frame.Text(GeminiLiveProtocol.buildClientTextMessage(text)))
        }
    }

    suspend fun sendToolResponses(responses: List<LiveToolResponse>) {
        val ws = activeSession ?: return
        if (!ws.isActive || responses.isEmpty()) return
        runCatching {
            ws.send(Frame.Text(GeminiLiveProtocol.buildToolResponseMessage(responses)))
        }
    }

    fun disconnect() {
        userClosed = true
        val ws = activeSession
        activeSession = null
        socketJob?.cancel()
        socketJob = null
        sessionScope?.launch {
            runCatching { ws?.close() }
        }
        sessionScope?.cancel()
        sessionScope = null
    }

    fun destroy() {
        disconnect()
        runCatching { httpClient.close() }
    }

    companion object {
        private const val TAG = "GeminiLiveClient"
        private val SECRET_QUERY_REGEX = Regex("""(?i)(key|access_token|token|apikey)=[^&\s]+""")
        private val WS_URL_REGEX = Regex("""wss?://\S+""")

        internal fun sanitizeErrorMessage(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            return raw
                .replace(WS_URL_REGEX, "wss://[redacted]")
                .replace(SECRET_QUERY_REGEX) { "${it.groupValues[1]}=[redacted]" }
                .trim()
        }

        internal fun formatCloseError(reason: CloseReason?, receivedSetupComplete: Boolean): String {
            val code = reason?.code?.toInt()
            val detail = sanitizeErrorMessage(reason?.message)
            return when {
                !detail.isBlank() && code != null -> "Live voice closed ($code): $detail"
                !detail.isBlank() -> "Live voice closed: $detail"
                code != null && !receivedSetupComplete -> "Live voice rejected setup (code $code)."
                code != null -> "Live voice disconnected (code $code)."
                !receivedSetupComplete -> "Live voice closed before setup completed."
                else -> "Live voice connection closed."
            }
        }

        private fun Frame.Close.readReasonSummary(): String {
            val parsed = runCatching { readReason() }.getOrNull()
            return "code=${parsed?.code} msg=${sanitizeErrorMessage(parsed?.message)}"
        }

        private fun safeLogI(msg: String) {
            runCatching { Log.i(TAG, msg) }
        }

        private fun safeLogW(msg: String) {
            runCatching { Log.w(TAG, msg) }
        }

        private fun safeLogE(msg: String) {
            runCatching { Log.e(TAG, msg) }
        }
    }
}
