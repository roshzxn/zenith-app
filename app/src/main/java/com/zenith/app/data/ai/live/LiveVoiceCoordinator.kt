package com.zenith.app.data.ai.live

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.Immutable
import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.models.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

@Immutable
data class LiveVoiceUiState(
    val isActive: Boolean = false,
    val sessionState: LiveSessionState = LiveSessionState.Idle,
    val connectingHint: String = "Starting mic & connecting…",
    val isSlowNetwork: Boolean = false,
    val userAudioLevel: Float = 0f,
    val modelAudioLevel: Float = 0f,
    val isMicMuted: Boolean = false,
    val isMicSilenced: Boolean = false,
    val liveUserCaption: String = "",
    val liveAssistantCaption: String = "",
    val transcriptHistory: List<LiveTranscriptEntry> = emptyList(),
    val activeActionCards: List<LiveActionCard> = emptyList(),
    val activeVoice: LiveVoiceOption = LiveVoiceOption.ZEPHYR,
    val authModeLabel: String = "",
    val errorMessage: String? = null
)

/**
 * Orchestrates the real-time Gemini Live session with zero-latency instant connect:
 * - Starts AudioRecord immediately in parallel with WebSocket handshake using a 2.5s pre-roll PCM buffer.
 * - Flushes pre-roll frames and queued text/starter-chip prompts the moment SetupComplete arrives.
 * - Progressive connecting status + 8s timeout + mic-busy detection + subtle ready chime.
 */
class LiveVoiceCoordinator(
    private val context: Context,
    private val toolHost: ZenithLiveToolHost,
    private val categoriesProvider: () -> List<String>,
    private val userNameProvider: () -> String,
    private val onFallbackToOffline: () -> Unit
) {
    private val client = GeminiLiveClient()
    private val audioEngine = LiveAudioEngine(context)
    private val toolExecutor = ZenithLiveToolExecutor(toolHost)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var eventCollectorJob: Job? = null
    private var micForwardJob: Job? = null
    private var levelCollectorJob: Job? = null
    private var connectProgressJob: Job? = null

    private val _uiState = MutableStateFlow(LiveVoiceUiState())
    val uiState: StateFlow<LiveVoiceUiState> = _uiState.asStateFlow()

    private val userCaptionBuffer = StringBuilder()
    private val assistantCaptionBuffer = StringBuilder()

    // Bounded 2.5s pre-roll ring buffer (~64 frames x 40ms @ 16kHz PCM)
    private val preRollLock = Any()
    private val preRollBuffer = ArrayDeque<ByteArray>()
    private val maxPreRollFrames = 64

    @Volatile
    private var isSetupComplete: Boolean = false
    private val pendingTextQueue = ArrayDeque<String>()

    fun prewarmNetwork() {
        client.prewarm()
    }

    fun startSession(
        voice: LiveVoiceOption,
        allowDevDirectKey: Boolean,
        initialContextPrompt: String? = null
    ) {
        stopSession()
        userCaptionBuffer.clear()
        assistantCaptionBuffer.clear()
        synchronized(preRollLock) { preRollBuffer.clear() }
        pendingTextQueue.clear()
        isSetupComplete = false

        if (!initialContextPrompt.isNullOrBlank()) {
            pendingTextQueue.addLast(initialContextPrompt.trim())
        }

        _uiState.value = LiveVoiceUiState(
            isActive = true,
            sessionState = LiveSessionState.Connecting,
            connectingHint = "Starting mic & connecting…",
            activeVoice = voice,
            authModeLabel = GeminiLiveTokenProvider.describeAuthMode(context, allowDevDirectKey)
        )

        // Start mic capture immediately so first words are captured in the pre-roll buffer!
        observeAudioLevels()
        startMicCapture()
        startConnectProgressTimer()

        scope.launch {
            val auth = GeminiLiveTokenProvider.resolve(context, allowDevDirectKey)
            if (auth is LiveAuthResult.Unavailable) {
                stopSession()
                _uiState.update {
                    it.copy(
                        isActive = false,
                        sessionState = LiveSessionState.Error(auth.reason, recoverable = false),
                        errorMessage = auth.reason
                    )
                }
                onFallbackToOffline()
                return@launch
            }

            val isFamily = toolHost.financialContext.isFamilyModeActive
            val systemInstruction = ZenithLiveToolRegistry.buildSystemInstruction(
                currencySymbol = toolHost.currencySymbol,
                financialContext = toolHost.financialContext,
                userName = userNameProvider(),
                confirmThreshold = toolHost.confirmThreshold,
                availableCategories = categoriesProvider()
            )
            val tools = ZenithLiveToolRegistry.buildToolDeclarations(isFamily)

            observeServerEvents()

            client.connect(
                auth = auth,
                voiceName = voice.voiceName,
                systemInstruction = systemInstruction,
                toolDeclarations = tools,
                onReconnecting = {
                    isSetupComplete = false
                    _uiState.update { it.copy(sessionState = LiveSessionState.Reconnecting) }
                }
            )
        }
    }

    fun startMicCapture() {
        if (!_uiState.value.isActive) return
        val ok = audioEngine.start()
        if (!ok) {
            // Do not kill live session if mic is busy — user can still type seamlessly!
            _uiState.update { it.copy(isMicSilenced = true) }
            return
        }
        micForwardJob?.cancel()
        micForwardJob = scope.launch(Dispatchers.IO) {
            audioEngine.micFrames.collect { frame ->
                if (isSetupComplete) {
                    client.sendAudioChunk(frame)
                } else {
                    synchronized(preRollLock) {
                        if (preRollBuffer.size >= maxPreRollFrames) {
                            preRollBuffer.removeFirst()
                        }
                        preRollBuffer.addLast(frame)
                    }
                }
            }
        }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMicMuted
        audioEngine.setMicMuted(next)
        _uiState.update {
            it.copy(
                isMicMuted = next,
                sessionState = when {
                    next && it.sessionState is LiveSessionState.Listening -> LiveSessionState.Muted
                    !next && it.sessionState is LiveSessionState.Muted -> LiveSessionState.Listening
                    else -> it.sessionState
                }
            )
        }
    }

    fun sendTextTurn(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        audioEngine.flushPlayback()
        _uiState.update {
            it.copy(
                sessionState = if (isSetupComplete) LiveSessionState.Thinking else it.sessionState,
                liveUserCaption = clean,
                liveAssistantCaption = "",
                transcriptHistory = it.transcriptHistory + LiveTranscriptEntry(isUser = true, text = clean)
            )
        }
        assistantCaptionBuffer.clear()
        if (!isSetupComplete) {
            pendingTextQueue.addLast(clean)
            return
        }
        scope.launch(Dispatchers.IO) {
            client.sendTextMessage(clean)
        }
    }

    fun confirmPendingCard(cardId: String) {
        val card = _uiState.value.activeActionCards
            .filterIsInstance<LiveActionCard.PendingConfirmation>()
            .firstOrNull { it.cardId == cardId && !it.isResolved }
            ?: return

        val payload = runCatching { JSONObject(card.payloadJson) }.getOrDefault(JSONObject())
        val resolutionLabel = when (card.kind) {
            PendingConfirmKind.LOG_TRANSACTION -> {
                val title = payload.optString("title", "Voice Entry")
                val amount = payload.optDouble("amount", 0.0)
                val type = if (payload.optString("type") == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE
                val category = payload.optString("category", "Other")
                val method = payload.optString("payment_method", "UPI")
                val note = payload.optString("note", "Confirmed via Zenith Live")
                if (amount > 0.0) {
                    toolHost.addTransaction(title, amount, type, category, method, note)
                    "Saved"
                } else "Invalid amount"
            }
            PendingConfirmKind.UNDO_TRANSACTION -> {
                val txId = payload.optLong("tx_id", -1L)
                val tx = toolHost.allTransactions.firstOrNull { it.id == txId && !it.isDeleted }
                if (tx != null) {
                    toolHost.deleteTransaction(tx)
                    "Deleted"
                } else "Already removed"
            }
            PendingConfirmKind.MARK_BILL_PAID -> {
                val remId = payload.optLong("reminder_id", -1L)
                val rem = toolHost.autoPayReminders.firstOrNull { it.id == remId && !it.isDeleted }
                if (rem != null) {
                    toolHost.markBillPaid(rem)
                    "Marked Paid"
                } else "Not found"
            }
            PendingConfirmKind.SET_BUDGET -> "Updated"
        }

        _uiState.update { state ->
            state.copy(
                activeActionCards = state.activeActionCards.map { c ->
                    if (c is LiveActionCard.PendingConfirmation && c.cardId == cardId) {
                        c.copy(isResolved = true, resolutionLabel = resolutionLabel)
                    } else c
                }
            )
        }
    }

    fun dismissCard(cardId: String) {
        _uiState.update { state ->
            state.copy(activeActionCards = state.activeActionCards.filterNot { it.cardId == cardId })
        }
    }

    fun undoLoggedCard(cardId: String) {
        val card = _uiState.value.activeActionCards
            .filterIsInstance<LiveActionCard.LoggedTransaction>()
            .firstOrNull { it.cardId == cardId && !it.isUndone }
            ?: return
        val match = toolHost.allTransactions.lastOrNull {
            !it.isDeleted &&
                it.title.equals(card.title, ignoreCase = true) &&
                kotlin.math.abs(it.amount - card.amount) < 0.01
        }
        if (match != null) {
            toolHost.deleteTransaction(match)
        }
        _uiState.update { state ->
            state.copy(
                activeActionCards = state.activeActionCards.map { c ->
                    if (c is LiveActionCard.LoggedTransaction && c.cardId == cardId) c.copy(isUndone = true) else c
                }
            )
        }
    }

    fun stopSession() {
        connectProgressJob?.cancel()
        eventCollectorJob?.cancel()
        micForwardJob?.cancel()
        levelCollectorJob?.cancel()
        connectProgressJob = null
        eventCollectorJob = null
        micForwardJob = null
        levelCollectorJob = null
        isSetupComplete = false
        synchronized(preRollLock) { preRollBuffer.clear() }
        pendingTextQueue.clear()

        audioEngine.stop()
        client.disconnect()
        userCaptionBuffer.clear()
        assistantCaptionBuffer.clear()

        _uiState.update {
            it.copy(
                isActive = false,
                sessionState = LiveSessionState.Idle,
                isSlowNetwork = false,
                userAudioLevel = 0f,
                modelAudioLevel = 0f,
                isMicMuted = false,
                isMicSilenced = false,
                liveUserCaption = "",
                liveAssistantCaption = ""
            )
        }
    }

    fun destroy() {
        stopSession()
        client.destroy()
        scope.cancel()
    }

    private fun startConnectProgressTimer() {
        connectProgressJob?.cancel()
        connectProgressJob = scope.launch {
            delay(1500L)
            if (!isSetupComplete && _uiState.value.isActive) {
                _uiState.update { it.copy(connectingHint = "Almost ready — go ahead and speak…") }
            }
            delay(2500L)
            if (!isSetupComplete && _uiState.value.isActive) {
                _uiState.update {
                    it.copy(
                        connectingHint = "Slow network — still connecting…",
                        isSlowNetwork = true
                    )
                }
            }
            delay(4500L)
            if (!isSetupComplete && _uiState.value.isActive && _uiState.value.sessionState is LiveSessionState.Connecting) {
                audioEngine.stop()
                client.disconnect()
                _uiState.update {
                    it.copy(
                        sessionState = LiveSessionState.Error("Connection timed out. Tap Retry or switch to Offline.", recoverable = true),
                        errorMessage = "Connection timed out."
                    )
                }
            }
        }
    }

    private fun playSoftReadyChime() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
            val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 22)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
            scope.launch(Dispatchers.IO) {
                delay(180L)
                runCatching { tg.release() }
            }
        }
    }

    private fun observeAudioLevels() {
        levelCollectorJob?.cancel()
        levelCollectorJob = scope.launch {
            launch {
                audioEngine.userAudioLevel.collect { lvl ->
                    _uiState.update { it.copy(userAudioLevel = lvl) }
                }
            }
            launch {
                audioEngine.modelAudioLevel.collect { lvl ->
                    _uiState.update { it.copy(modelAudioLevel = lvl) }
                }
            }
            launch {
                audioEngine.isMicSilencedBySystem.collect { silenced ->
                    _uiState.update { it.copy(isMicSilenced = silenced) }
                }
            }
        }
    }

    private fun observeServerEvents() {
        eventCollectorJob?.cancel()
        eventCollectorJob = scope.launch {
            client.events.collect { event ->
                when (event) {
                    is LiveServerEvent.SetupComplete -> {
                        connectProgressJob?.cancel()
                        isSetupComplete = true
                        _uiState.update {
                            it.copy(
                                sessionState = if (it.isMicMuted) LiveSessionState.Muted else LiveSessionState.Listening,
                                isSlowNetwork = false,
                                errorMessage = null
                            )
                        }
                        playSoftReadyChime()

                        // Flush buffered pre-roll speech frames so first words are never dropped!
                        val framesToFlush = synchronized(preRollLock) {
                            val list = preRollBuffer.toList()
                            preRollBuffer.clear()
                            list
                        }
                        val queuedTexts = pendingTextQueue.toList()
                        pendingTextQueue.clear()

                        scope.launch(Dispatchers.IO) {
                            for (chunk in framesToFlush) {
                                client.sendAudioChunk(chunk)
                            }
                            for (prompt in queuedTexts) {
                                client.sendTextMessage(prompt)
                            }
                        }
                    }
                    is LiveServerEvent.AudioChunk -> {
                        audioEngine.enqueuePlayback(event.pcm24kHz)
                        _uiState.update { it.copy(sessionState = LiveSessionState.Speaking) }
                    }
                    is LiveServerEvent.InputTranscript -> {
                        val clean = GeminiAiService.sanitizeToEnglishText(event.text, "")
                        if (clean.isNotBlank()) {
                            userCaptionBuffer.append(if (userCaptionBuffer.isNotEmpty()) " " else "").append(clean)
                            _uiState.update { it.copy(liveUserCaption = userCaptionBuffer.toString()) }
                        }
                    }
                    is LiveServerEvent.OutputTranscript -> {
                        commitUserCaptionIfPending()
                        val clean = GeminiAiService.sanitizeToEnglishText(event.text, "")
                        if (clean.isNotBlank()) {
                            assistantCaptionBuffer.append(if (assistantCaptionBuffer.isNotEmpty()) " " else "").append(clean)
                            _uiState.update { it.copy(liveAssistantCaption = assistantCaptionBuffer.toString()) }
                        }
                    }
                    is LiveServerEvent.ToolCalls -> {
                        commitUserCaptionIfPending()
                        val label = ZenithLiveToolRegistry.humanLabelForTool(event.calls.first().name)
                        _uiState.update { it.copy(sessionState = LiveSessionState.ToolCalling(label)) }

                        val responses = mutableListOf<LiveToolResponse>()
                        val newCards = mutableListOf<LiveActionCard>()
                        for (call in event.calls) {
                            val result = toolExecutor.execute(call)
                            responses.add(result.toolResponse)
                            result.emittedCard?.let { newCards.add(it) }
                        }
                        if (newCards.isNotEmpty()) {
                            _uiState.update { state ->
                                state.copy(activeActionCards = (newCards + state.activeActionCards).take(3))
                            }
                        }
                        scope.launch(Dispatchers.IO) {
                            client.sendToolResponses(responses)
                        }
                    }
                    is LiveServerEvent.Interrupted -> {
                        audioEngine.flushPlayback()
                        commitAssistantCaptionIfPending()
                        _uiState.update {
                            it.copy(
                                sessionState = if (it.isMicMuted) LiveSessionState.Muted else LiveSessionState.Listening
                            )
                        }
                    }
                    is LiveServerEvent.TurnComplete -> {
                        commitUserCaptionIfPending()
                        commitAssistantCaptionIfPending()
                        _uiState.update {
                            it.copy(
                                sessionState = if (it.isMicMuted) LiveSessionState.Muted else LiveSessionState.Listening
                            )
                        }
                    }
                    is LiveServerEvent.GoAway -> {
                        _uiState.update { it.copy(sessionState = LiveSessionState.Reconnecting) }
                    }
                    is LiveServerEvent.SessionResumptionUpdate -> Unit
                    is LiveServerEvent.Error -> {
                        connectProgressJob?.cancel()
                        audioEngine.stop()
                        _uiState.update {
                            it.copy(
                                sessionState = LiveSessionState.Error(event.message, recoverable = true),
                                errorMessage = event.message
                            )
                        }
                    }
                }
            }
        }
    }

    private fun commitUserCaptionIfPending() {
        val text = userCaptionBuffer.toString().trim()
        if (text.isNotBlank()) {
            userCaptionBuffer.clear()
            _uiState.update {
                it.copy(transcriptHistory = it.transcriptHistory + LiveTranscriptEntry(isUser = true, text = text))
            }
        }
    }

    private fun commitAssistantCaptionIfPending() {
        val text = assistantCaptionBuffer.toString().trim()
        if (text.isNotBlank()) {
            assistantCaptionBuffer.clear()
            _uiState.update {
                it.copy(transcriptHistory = it.transcriptHistory + LiveTranscriptEntry(isUser = false, text = text))
            }
        }
    }
}
