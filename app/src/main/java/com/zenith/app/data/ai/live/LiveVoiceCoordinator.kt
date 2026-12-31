package com.zenith.app.data.ai.live

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.runtime.Immutable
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
    val detectedLanguage: LiveDetectedLanguage = LiveDetectedLanguage.AUTO,
    val liveUserCaption: String = "",
    val liveAssistantCaption: String = "",
    val transcriptHistory: List<LiveTranscriptEntry> = emptyList(),
    val activeActionCards: List<LiveActionCard> = emptyList(),
    val suggestedFollowUps: List<String> = emptyList(),
    val activeVoice: LiveVoiceOption = LiveVoiceOption.ZEPHYR,
    val authModeLabel: String = "",
    val errorMessage: String? = null
)

/**
 * Orchestrates the real-time Gemini Live session with:
 * - Zero-latency 2.5s pre-roll PCM capture in parallel with handshake.
 * - Whole-buffer Tamil -> Romanized Tanglish caption transliteration (zero Tamil script in UI).
 * - Auto-detected language indicator (AUTO / EN / TAMIL).
 * - Graceful 3-level exit (close modal, end voice after farewell, or exit full app).
 * - Reversible 1-tap Undo for setting and transaction edits + confirmation-gated deletions.
 */
class LiveVoiceCoordinator(
    private val context: Context,
    private val toolHost: ZenithLiveToolHost,
    private val categoriesProvider: () -> List<String>,
    private val userNameProvider: () -> String,
    private val screenContextProvider: () -> String = { "" },
    private val onFallbackToOffline: () -> Unit,
    private val onEndSessionRequested: (closeApp: Boolean) -> Unit = { _ -> }
) {
    private val client = GeminiLiveClient()
    private val audioEngine = LiveAudioEngine(context)
    private val toolExecutor = ZenithLiveToolExecutor(toolHost)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var eventCollectorJob: Job? = null
    private var micForwardJob: Job? = null
    private var levelCollectorJob: Job? = null
    private var connectProgressJob: Job? = null
    private var closingFallbackJob: Job? = null

    private val _uiState = MutableStateFlow(LiveVoiceUiState())
    val uiState: StateFlow<LiveVoiceUiState> = _uiState.asStateFlow()

    // Raw streaming buffers transliterated as whole buffers to avoid split Tamil vowel signs
    private val userRawCaptionBuffer = StringBuilder()
    private val assistantRawCaptionBuffer = StringBuilder()

    // Bounded 2.5s pre-roll ring buffer (~64 frames x 40ms @ 16kHz PCM)
    private val preRollLock = Any()
    private val preRollBuffer = ArrayDeque<ByteArray>()
    private val maxPreRollFrames = 64

    @Volatile
    private var isSetupComplete: Boolean = false
    @Volatile
    private var pendingEndSession: Boolean = false
    @Volatile
    private var pendingCloseFullApp: Boolean = false
    private val pendingTextQueue = ArrayDeque<String>()

    fun prewarmNetwork() {
        client.prewarm()
    }

    fun requestGracefulExit(closeApp: Boolean, reason: String = "bye") {
        if (pendingEndSession) return
        pendingEndSession = true
        pendingCloseFullApp = closeApp
        val isTamil = _uiState.value.detectedLanguage == LiveDetectedLanguage.TAMIL
        val farewell = when {
            closeApp && isTamil -> "Zuppi close panren, paarkalam!"
            closeApp -> "Closing Zuppi. See you soon!"
            isTamil -> "Sari, paarkalam!"
            else -> "Bye! See you soon."
        }
        _uiState.update {
            it.copy(
                sessionState = LiveSessionState.Closing(farewellText = farewell, closeApp = closeApp),
                liveUserCaption = "",
                liveAssistantCaption = ""
            )
        }
        closingFallbackJob?.cancel()
        closingFallbackJob = scope.launch {
            delay(4_000L)
            if (pendingEndSession) {
                finalizeGracefulExit()
            }
        }
    }

    private fun finalizeGracefulExit() {
        val shouldCloseApp = pendingCloseFullApp
        pendingEndSession = false
        pendingCloseFullApp = false
        closingFallbackJob?.cancel()
        closingFallbackJob = null
        stopSession()
        onEndSessionRequested(shouldCloseApp)
    }

    fun startSession(
        voice: LiveVoiceOption,
        allowDevDirectKey: Boolean,
        initialContextPrompt: String? = null
    ) {
        stopSession()
        userRawCaptionBuffer.clear()
        assistantRawCaptionBuffer.clear()
        synchronized(preRollLock) { preRollBuffer.clear() }
        pendingTextQueue.clear()
        isSetupComplete = false
        pendingEndSession = false
        pendingCloseFullApp = false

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
                availableCategories = categoriesProvider(),
                screenContext = screenContextProvider()
            )
            val tools = ZenithLiveToolRegistry.buildToolDeclarations(isFamily)

            observeServerEvents()
            startConnectProgressTimer()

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
            _uiState.update { it.copy(isMicSilenced = true) }
            return
        }
        micForwardJob?.cancel()
        micForwardJob = scope.launch(Dispatchers.IO) {
            audioEngine.micFrames.collect { chunk ->
                if (_uiState.value.isMicMuted || pendingEndSession) return@collect
                if (isSetupComplete) {
                    client.sendAudioChunk(chunk)
                } else {
                    synchronized(preRollLock) {
                        if (preRollBuffer.size >= maxPreRollFrames) {
                            preRollBuffer.removeFirst()
                        }
                        preRollBuffer.addLast(chunk)
                    }
                }
            }
        }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMicMuted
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
        val normalized = clean.lowercase().replace(Regex("[.!?]+$"), "").trim()

        // Fast-path exact standalone farewells for instant, zero-lag closing
        if (normalized in FULL_APP_EXIT_PHRASES) {
            requestGracefulExit(closeApp = true, reason = "close_app")
            scope.launch {
                delay(650L)
                if (pendingEndSession) finalizeGracefulExit()
            }
            return
        }
        if (normalized in VOICE_EXIT_PHRASES) {
            requestGracefulExit(closeApp = false, reason = "bye")
            scope.launch {
                delay(650L)
                if (pendingEndSession) finalizeGracefulExit()
            }
            return
        }

        // Zero-latency local safety nets for unambiguous clear/confirm/cancel turns
        if (normalized in CLEAR_CHAT_PHRASES) {
            clearConversation("ALL")
            _uiState.update {
                it.copy(
                    liveAssistantCaption = if (it.detectedLanguage == LiveDetectedLanguage.TAMIL) {
                        "Ellam clear pannitten!"
                    } else {
                        "Cleared! Fresh slate."
                    }
                )
            }
            if (isSetupComplete) {
                scope.launch(Dispatchers.IO) { client.sendTextMessage(clean) }
            }
            return
        }
        val hasPendingConfirm = _uiState.value.activeActionCards.any {
            it is LiveActionCard.PendingConfirmation && !it.isResolved
        }
        if (hasPendingConfirm && normalized in CONFIRM_PHRASES) {
            val outcome = confirmLatestPendingCard()
            if (outcome != null) {
                _uiState.update {
                    it.copy(
                        liveUserCaption = clean,
                        liveAssistantCaption = "${outcome.resolution}!",
                        suggestedFollowUps = listOf("Daily briefing", "Show budgets")
                    )
                }
            }
            return
        }
        if (hasPendingConfirm && normalized in CANCEL_PHRASES) {
            val outcome = cancelLatestPendingCard()
            if (outcome != null) {
                _uiState.update {
                    it.copy(
                        liveUserCaption = clean,
                        liveAssistantCaption = "Cancelled.",
                        suggestedFollowUps = listOf("Monthly summary", "Daily briefing")
                    )
                }
            }
            return
        }

        val displayClean = TamilTransliterator.sanitizeCaptionForUi(clean).ifBlank { clean }
        audioEngine.flushPlayback()
        _uiState.update {
            it.copy(
                sessionState = if (isSetupComplete) LiveSessionState.Thinking else it.sessionState,
                liveUserCaption = displayClean,
                liveAssistantCaption = "",
                detectedLanguage = detectLanguageFromRaw(clean, it.detectedLanguage),
                transcriptHistory = it.transcriptHistory + LiveTranscriptEntry(isUser = true, text = displayClean)
            )
        }
        assistantRawCaptionBuffer.clear()
        if (!isSetupComplete) {
            pendingTextQueue.addLast(clean)
            return
        }
        scope.launch(Dispatchers.IO) {
            client.sendTextMessage(clean)
        }
    }

    fun confirmPendingCard(cardId: String) {
        confirmLatestPendingCard(cardId)
    }

    fun confirmLatestPendingCard(cardId: String? = null): PendingConfirmOutcome? {
        val unresolved = _uiState.value.activeActionCards
            .filterIsInstance<LiveActionCard.PendingConfirmation>()
            .filterNot { it.isResolved }
        val card = if (!cardId.isNullOrBlank()) {
            unresolved.firstOrNull { it.cardId == cardId }
        } else {
            unresolved.firstOrNull()
        } ?: return null

        val payload = runCatching { JSONObject(card.payloadJson) }.getOrDefault(JSONObject())
        val resolutionLabel = when (card.kind) {
            PendingConfirmKind.LOG_TRANSACTION -> {
                val title = payload.optString("title", "Voice Entry")
                val amount = payload.optDouble("amount", 0.0)
                val type = if (payload.optString("type") == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE
                val category = payload.optString("category", "Other")
                val method = payload.optString("payment_method", "UPI")
                val note = payload.optString("note", "Confirmed via Zuppi Live")
                if (amount > 0.0) {
                    toolHost.addTransaction(title, amount, type, category, method, note)
                    "Saved"
                } else "Invalid amount"
            }
            PendingConfirmKind.UNDO_TRANSACTION, PendingConfirmKind.DELETE_TRANSACTION -> {
                val txId = payload.optLong("tx_id", -1L)
                val tx = toolHost.allTransactions.firstOrNull { it.id == txId && !it.isDeleted }
                if (tx != null) {
                    toolHost.deleteTransaction(tx)
                    "Deleted"
                } else "Already removed"
            }
            PendingConfirmKind.DELETE_BUDGET -> {
                val budgetId = payload.optLong("budget_id", -1L)
                val budget = toolHost.budgets.firstOrNull { it.id == budgetId && !it.isDeleted }
                if (budget != null) {
                    toolHost.deleteBudget(budget)
                    "Deleted"
                } else "Already removed"
            }
            PendingConfirmKind.DELETE_GOAL -> {
                val goalId = payload.optLong("goal_id", -1L)
                val goal = toolHost.savingsGoals.firstOrNull { it.id == goalId && !it.isDeleted }
                if (goal != null) {
                    toolHost.deleteSavingsGoal(goal)
                    "Deleted"
                } else "Already removed"
            }
            PendingConfirmKind.DELETE_BILL -> {
                val remId = payload.optLong("reminder_id", -1L)
                val rem = toolHost.autoPayReminders.firstOrNull { it.id == remId && !it.isDeleted }
                if (rem != null) {
                    toolHost.deleteBill(rem)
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
            PendingConfirmKind.SEND_FAMILY_MESSAGE -> {
                val msg = payload.optString("text", "").trim()
                if (msg.isNotBlank()) {
                    toolHost.sendFamilyMessage(msg)
                    "Sent"
                } else "Empty"
            }
            PendingConfirmKind.SET_BUDGET -> "Updated"
        }

        _uiState.update { state ->
            state.copy(
                activeActionCards = state.activeActionCards.map { c ->
                    if (c is LiveActionCard.PendingConfirmation && c.cardId == card.cardId) {
                        c.copy(isResolved = true, resolutionLabel = resolutionLabel)
                    } else c
                }
            )
        }
        return PendingConfirmOutcome(cardId = card.cardId, title = card.title, resolution = resolutionLabel)
    }

    fun cancelLatestPendingCard(cardId: String? = null): PendingConfirmOutcome? {
        val unresolved = _uiState.value.activeActionCards
            .filterIsInstance<LiveActionCard.PendingConfirmation>()
            .filterNot { it.isResolved }
        val card = if (!cardId.isNullOrBlank()) {
            unresolved.firstOrNull { it.cardId == cardId }
        } else {
            unresolved.firstOrNull()
        } ?: return null

        _uiState.update { state ->
            state.copy(
                activeActionCards = state.activeActionCards.map { c ->
                    if (c is LiveActionCard.PendingConfirmation && c.cardId == card.cardId) {
                        c.copy(isResolved = true, resolutionLabel = "Cancelled")
                    } else c
                }
            )
        }
        return PendingConfirmOutcome(cardId = card.cardId, title = card.title, resolution = "Cancelled")
    }

    fun clearConversation(scope: String = "ALL"): ClearConversationOutcome {
        val normalized = scope.uppercase()
        val clearCards = normalized == "ALL" || normalized == "CARDS_ONLY"
        val clearChat = normalized == "ALL" || normalized == "CHAT_ONLY"
        var removedCards = 0
        var removedMessages = 0
        if (clearChat) {
            userRawCaptionBuffer.clear()
            assistantRawCaptionBuffer.clear()
        }
        _uiState.update { state ->
            if (clearCards) removedCards = state.activeActionCards.size
            if (clearChat) removedMessages = state.transcriptHistory.size
            state.copy(
                activeActionCards = if (clearCards) emptyList() else state.activeActionCards,
                transcriptHistory = if (clearChat) emptyList() else state.transcriptHistory,
                liveUserCaption = if (clearChat) "" else state.liveUserCaption,
                liveAssistantCaption = if (clearChat) "" else state.liveAssistantCaption,
                suggestedFollowUps = if (clearCards || clearChat) emptyList() else state.suggestedFollowUps
            )
        }
        return ClearConversationOutcome(clearedCards = removedCards, clearedMessages = removedMessages)
    }

    fun undoSettingCard(cardId: String) {
        val card = _uiState.value.activeActionCards
            .filterIsInstance<LiveActionCard.SettingChanged>()
            .firstOrNull { it.cardId == cardId && !it.isUndone }
            ?: return
        val payload = runCatching { JSONObject(card.undoPayloadJson) }.getOrDefault(JSONObject())
        if (card.settingKey.startsWith("tx_edit_")) {
            val txId = payload.optLong("tx_id", -1L)
            val existing = toolHost.allTransactions.firstOrNull { it.id == txId && !it.isDeleted }
            if (existing != null) {
                toolHost.updateTransaction(
                    existing.copy(
                        title = payload.optString("title", existing.title),
                        amount = payload.optDouble("amount", existing.amount),
                        category = payload.optString("category", existing.category),
                        paymentMethod = payload.optString("payment_method", existing.paymentMethod),
                        type = if (payload.optString("type") == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE,
                        note = payload.optString("note", existing.note),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        } else {
            val key = payload.optString("key", card.settingKey)
            val rawOld = payload.optString("raw_old_value", "")
            if (key.isNotBlank() && rawOld.isNotBlank()) {
                toolHost.applySetting(key, rawOld)
            }
        }
        _uiState.update { state ->
            state.copy(
                activeActionCards = state.activeActionCards.map { c ->
                    if (c is LiveActionCard.SettingChanged && c.cardId == cardId) c.copy(isUndone = true) else c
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
        closingFallbackJob?.cancel()
        connectProgressJob?.cancel()
        eventCollectorJob?.cancel()
        micForwardJob?.cancel()
        levelCollectorJob?.cancel()
        closingFallbackJob = null
        connectProgressJob = null
        eventCollectorJob = null
        micForwardJob = null
        levelCollectorJob = null
        isSetupComplete = false
        pendingEndSession = false
        pendingCloseFullApp = false
        synchronized(preRollLock) { preRollBuffer.clear() }
        pendingTextQueue.clear()

        audioEngine.stop()
        client.disconnect()
        userRawCaptionBuffer.clear()
        assistantRawCaptionBuffer.clear()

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
                runCatching { android.util.Log.w("GeminiLiveCoord", "Connect timed out at 8.5s (isSetupComplete=$isSetupComplete)") }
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
                        if (!pendingEndSession) {
                            _uiState.update { it.copy(sessionState = LiveSessionState.Speaking) }
                        }
                    }
                    is LiveServerEvent.InputTranscript -> {
                        TamilTransliterator.appendChunk(userRawCaptionBuffer, event.text)
                        val rawFull = userRawCaptionBuffer.toString()
                        val display = TamilTransliterator.sanitizeCaptionForUi(rawFull)
                        if (display.isNotBlank()) {
                            _uiState.update {
                                it.copy(
                                    liveUserCaption = display,
                                    detectedLanguage = detectLanguageFromRaw(rawFull, it.detectedLanguage)
                                )
                            }
                        }
                    }
                    is LiveServerEvent.OutputTranscript -> {
                        commitUserCaptionIfPending()
                        TamilTransliterator.appendChunk(assistantRawCaptionBuffer, event.text)
                        val rawFull = assistantRawCaptionBuffer.toString()
                        val display = TamilTransliterator.sanitizeCaptionForUi(rawFull)
                        if (display.isNotBlank()) {
                            _uiState.update {
                                it.copy(
                                    liveAssistantCaption = display,
                                    detectedLanguage = detectLanguageFromRaw(rawFull, it.detectedLanguage)
                                )
                            }
                        }
                    }
                    is LiveServerEvent.ToolCalls -> {
                        commitUserCaptionIfPending()
                        val totalCalls = event.calls.size
                        val seenKeys = mutableSetOf<String>()
                        val responses = mutableListOf<LiveToolResponse>()
                        val newCards = mutableListOf<LiveActionCard>()
                        for ((idx, call) in event.calls.withIndex()) {
                            val baseLabel = ZenithLiveToolRegistry.humanLabelForTool(call.name)
                            val stepLabel = if (totalCalls > 1) "${idx + 1}/$totalCalls • $baseLabel" else baseLabel
                            if (!pendingEndSession) {
                                _uiState.update { it.copy(sessionState = LiveSessionState.ToolCalling(stepLabel)) }
                            }
                            val dedupKey = "${call.name}:${call.args}"
                            if (!seenKeys.add(dedupKey)) {
                                responses.add(
                                    LiveToolResponse(
                                        id = call.id,
                                        name = call.name,
                                        response = org.json.JSONObject().put("status", "duplicate_skipped")
                                    )
                                )
                                continue
                            }
                            val result = toolExecutor.execute(call)
                            responses.add(result.toolResponse)
                            result.emittedCard?.let { newCards.add(it) }
                        }
                        if (newCards.isNotEmpty()) {
                            val followUps = deriveFollowUpsForCard(newCards.first())
                            _uiState.update { state ->
                                val incomingKeys = newCards.map(::cardDedupKey).toSet()
                                val dedupedExisting = state.activeActionCards.filterNot { existing ->
                                    if (existing is LiveActionCard.PendingConfirmation) {
                                        !existing.isResolved &&
                                            newCards.any { incoming ->
                                                incoming is LiveActionCard.PendingConfirmation &&
                                                    incoming.title == existing.title &&
                                                    incoming.subtitle == existing.subtitle
                                            }
                                    } else {
                                        cardDedupKey(existing) in incomingKeys
                                    }
                                }
                                state.copy(
                                    activeActionCards = (newCards + dedupedExisting).take(4),
                                    suggestedFollowUps = followUps
                                )
                            }
                        }
                        scope.launch(Dispatchers.IO) {
                            client.sendToolResponses(responses)
                        }
                    }
                    is LiveServerEvent.Interrupted -> {
                        audioEngine.flushPlayback()
                        commitAssistantCaptionIfPending()
                        if (!pendingEndSession) {
                            _uiState.update {
                                it.copy(
                                    sessionState = if (it.isMicMuted) LiveSessionState.Muted else LiveSessionState.Listening
                                )
                            }
                        }
                    }
                    is LiveServerEvent.TurnComplete -> {
                        commitUserCaptionIfPending()
                        commitAssistantCaptionIfPending()
                        if (pendingEndSession) {
                            scope.launch {
                                delay(450L)
                                if (pendingEndSession) finalizeGracefulExit()
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    sessionState = if (it.isMicMuted) LiveSessionState.Muted else LiveSessionState.Listening
                                )
                            }
                        }
                    }
                    is LiveServerEvent.GoAway -> {
                        if (!pendingEndSession) {
                            _uiState.update { it.copy(sessionState = LiveSessionState.Reconnecting) }
                        }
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

    private fun detectLanguageFromRaw(raw: String, current: LiveDetectedLanguage): LiveDetectedLanguage {
        if (TamilTransliterator.containsTamilScript(raw)) return LiveDetectedLanguage.TAMIL
        val asciiLetters = raw.count { it in 'a'..'z' || it in 'A'..'Z' }
        return if (asciiLetters >= 4) LiveDetectedLanguage.ENGLISH else current
    }

    private fun commitUserCaptionIfPending() {
        val raw = userRawCaptionBuffer.toString().trim()
        if (raw.isNotBlank()) {
            userRawCaptionBuffer.clear()
            val latin = TamilTransliterator.sanitizeCaptionForUi(raw)
            if (latin.isNotBlank()) {
                _uiState.update {
                    it.copy(transcriptHistory = it.transcriptHistory + LiveTranscriptEntry(isUser = true, text = latin))
                }
            }
        }
    }

    private fun commitAssistantCaptionIfPending() {
        val raw = assistantRawCaptionBuffer.toString().trim()
        if (raw.isNotBlank()) {
            assistantRawCaptionBuffer.clear()
            val latin = TamilTransliterator.sanitizeCaptionForUi(raw)
            if (latin.isNotBlank()) {
                _uiState.update {
                    it.copy(transcriptHistory = it.transcriptHistory + LiveTranscriptEntry(isUser = false, text = latin))
                }
            }
        }
    }

    private fun cardDedupKey(card: LiveActionCard): String = when (card) {
        is LiveActionCard.TransactionList -> "tx_list:${card.heading.lowercase()}"
        is LiveActionCard.MetricSummary -> "metric:${card.heading.lowercase()}"
        is LiveActionCard.CategoryChart -> "cat_chart:${card.periodLabel.lowercase()}"
        is LiveActionCard.FamilyChart -> "fam_chart:${card.heading.lowercase()}"
        is LiveActionCard.BudgetsOverview -> "budgets_overview"
        is LiveActionCard.GoalsOverview -> "goals_overview"
        is LiveActionCard.BillsList -> "bills_list"
        is LiveActionCard.QuickStatus -> "quick:${card.title.lowercase()}"
        else -> card.cardId
    }

    private fun deriveFollowUpsForCard(card: LiveActionCard): List<String> = when (card) {
        is LiveActionCard.PendingConfirmation -> if (card.isResolved) {
            listOf("Daily briefing", "Monthly summary")
        } else {
            listOf("Confirm", "Cancel")
        }
        is LiveActionCard.LoggedTransaction -> listOf("Check ${card.category} budget", "Today's spend", "Undo last")
        is LiveActionCard.MetricSummary -> listOf("Category breakdown", "Upcoming bills", "AI savings tip")
        is LiveActionCard.CategoryChart -> listOf("Daily briefing", "Show budgets", "Filter activity")
        is LiveActionCard.BudgetsOverview, is LiveActionCard.BudgetStatus -> listOf("Daily briefing", "Upcoming bills", "Open budgets")
        is LiveActionCard.GoalsOverview, is LiveActionCard.GoalStatus -> listOf("Daily briefing", "Monthly summary")
        is LiveActionCard.BillsList -> listOf("Daily briefing", "Show budgets")
        else -> listOf("Daily briefing", "Clear chat")
    }

    companion object {
        private val VOICE_EXIT_PHRASES = setOf(
            "bye", "goodbye", "good bye", "see you", "exit", "close",
            "close voice", "stop", "stop listening", "poitu varen", "mudichikalam"
        )
        private val FULL_APP_EXIT_PHRASES = setOf(
            "close app", "close the app", "exit app", "exit zuppi",
            "close zuppi", "exit zenith", "close zenith", "app close pannu", "quit app"
        )
        private val CONFIRM_PHRASES = setOf(
            "confirm", "yes confirm", "save it", "save pannu", "confirm pannu", "ok confirm", "yes save"
        )
        private val CANCEL_PHRASES = setOf(
            "cancel", "cancel it", "vendam", "dont save", "don't save", "no cancel"
        )
        private val CLEAR_CHAT_PHRASES = setOf(
            "clear chat", "clear the chat", "clear screen", "clear all", "clear cards",
            "reset chat", "chat clear pannu", "ella clear pannu", "ellam clear pannu"
        )
    }
}
