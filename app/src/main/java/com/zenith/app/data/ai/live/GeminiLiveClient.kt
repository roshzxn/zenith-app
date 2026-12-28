package com.zenith.app.data.ai.live

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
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
                try {
                    val ws = httpClient.webSocketSession(url)
                    activeSession = ws

                    val setupJson = GeminiLiveProtocol.buildSetupMessage(
                        model = model,
                        voiceName = voiceName,
                        systemInstruction = systemInstruction,
                        toolDeclarations = toolDeclarations,
                        resumeHandle = lastResumptionHandle
                    )
                    ws.send(Frame.Text(setupJson))

                    for (frame in ws.incoming) {
                        val text = when (frame) {
                            is Frame.Text -> frame.readText()
                            is Frame.Binary -> frame.data.decodeToString()
                            else -> continue
                        }
                        val parsed = GeminiLiveProtocol.parseServerMessage(text)
                        for (evt in parsed) {
                            when (evt) {
                                is LiveServerEvent.SessionResumptionUpdate -> {
                                    if (evt.resumable) lastResumptionHandle = evt.newHandle
                                }
                                is LiveServerEvent.GoAway -> {
                                    if (!lastResumptionHandle.isNullOrBlank()) {
                                        shouldReconnect = true
                                    }
                                    _events.tryEmit(evt)
                                }
                                else -> _events.tryEmit(evt)
                            }
                        }
                    }

                    if (!userClosed && (shouldReconnect || !lastResumptionHandle.isNullOrBlank())) {
                        attempt++
                        continue
                    }
                    break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    if (userClosed) break
                    if (!lastResumptionHandle.isNullOrBlank() && attempt < 3) {
                        attempt++
                        continue
                    }
                    _events.tryEmit(
                        LiveServerEvent.Error(
                            code = null,
                            message = e.message ?: "Live voice connection lost."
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
}
