package com.zenith.app.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.ai.ParsedVoiceExpense
import com.zenith.app.data.models.TransactionType
import com.zenith.app.ui.theme.*
import com.zenith.app.ui.viewmodel.VoiceChatMessage
import java.util.*

enum class VoiceModalState {
    IDLE,
    LISTENING,
    PROCESSING,
    ERROR
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoiceAiModal(
    isProcessing: Boolean,
    parsedExpense: ParsedVoiceExpense?,
    voiceChatMessages: List<VoiceChatMessage> = emptyList(),
    currencySymbol: String,
    onDismiss: () -> Unit,
    onProcessPrompt: (String) -> Unit,
    onProcessAudio: (String) -> Unit = {},
    onResetParsedExpense: () -> Unit = {},
    onUserStartedEditing: () -> Unit = {},
    onConfirmSave: (title: String, amount: Double, category: String, paymentMethod: String) -> Unit = { _, _, _, _ -> },
    onConfirmSaveWithType: ((title: String, amount: Double, type: TransactionType, category: String, paymentMethod: String) -> Unit)? = null,
    onConfirmMessageTransaction: ((messageId: String, title: String, amount: Double, type: TransactionType, category: String, paymentMethod: String) -> Unit)? = null,
    onClearHistory: (() -> Unit)? = null,
    onOpenManualAdd: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current

    var modalState by remember { mutableStateOf(VoiceModalState.IDLE) }
    var recognizedSpokenText by remember { mutableStateOf("") }
    var bufferedSpeechText by remember { mutableStateOf("") }
    var rawInputText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var liveAudioLevel by remember { mutableFloatStateOf(0f) }
    val voicePrefs = remember(context) { context.getSharedPreferences("zenith_app_prefs", Context.MODE_PRIVATE) }
    var useTamilSpeechLocale by remember {
        mutableStateOf(voicePrefs.getBoolean("voice_tamil_locale", false))
    }
    var hasSubmittedCurrentSession by remember { mutableStateOf(false) }

    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var audioFocusRequest by remember { mutableStateOf<Any?>(null) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    var endOfSpeechRunnable by remember { mutableStateOf<Runnable?>(null) }

    fun cancelEndOfSpeechDebounce() {
        endOfSpeechRunnable?.let { mainHandler.removeCallbacks(it) }
        endOfSpeechRunnable = null
    }

    fun stopListeningSafely() {
        cancelEndOfSpeechDebounce()
        try {
            speechRecognizer?.setRecognitionListener(null)
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        speechRecognizer = null
        liveAudioLevel = 0f

        // Release audio focus cleanly
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                (audioFocusRequest as? AudioFocusRequest)?.let {
                    audioManager?.abandonAudioFocusRequest(it)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager?.abandonAudioFocus(null)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        audioFocusRequest = null
    }

    fun handleProcessQuery(query: String, forceSubmit: Boolean = false) {
        val clean = query.trim()
        if (clean.isBlank()) return
        if (!forceSubmit && hasSubmittedCurrentSession) return
        hasSubmittedCurrentSession = true
        stopListeningSafely()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        modalState = VoiceModalState.PROCESSING
        onProcessPrompt(clean)
    }

    // System voice recognition fallback
    val systemVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spokenResults = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val topSpoken = spokenResults?.firstOrNull()
            if (!topSpoken.isNullOrBlank()) {
                recognizedSpokenText = topSpoken
                bufferedSpeechText = topSpoken
                handleProcessQuery(topSpoken)
            } else {
                errorMessage = "Could not hear clearly. Please try again."
                modalState = VoiceModalState.ERROR
            }
        } else {
            errorMessage = "Voice recognition cancelled."
            modalState = VoiceModalState.ERROR
        }
    }

    fun launchSystemVoiceIntent() {
        try {
            val primaryLang = if (useTamilSpeechLocale) "ta-IN" else "en-IN"
            val defaultLocaleTag = Locale.getDefault().toLanguageTag()
        // Tamil -> English mode uses pure ta-IN so Android 16 GoogleTTSRecognitionService does not flip mid-phrase.
        val additionalLangs = if (useTamilSpeechLocale) {
            null
        } else if (defaultLocaleTag != "en-IN") {
            arrayOf("ta-IN", defaultLocaleTag, "en-US", "en-GB")
        } else {
            arrayOf("ta-IN", "en-US", "en-GB")
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLang)
            if (additionalLangs != null) {
                putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", additionalLangs)
            }
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (useTamilSpeechLocale) "Speak in Tamil (auto-saved in English)..."
                else "Speak expense or income in English or Tanglish..."
            )
        }
            systemVoiceLauncher.launch(intent)
        } catch (e: Exception) {
            errorMessage = "Voice recognition service unavailable."
            modalState = VoiceModalState.ERROR
        }
    }

    var triggerStartListening by remember { mutableStateOf(false) }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            errorMessage = null
            triggerStartListening = true
        } else {
            errorMessage = "Microphone permission is required for voice entry."
            modalState = VoiceModalState.ERROR
        }
    }

    fun startListening() {
        stopListeningSafely()
        hasSubmittedCurrentSession = false
        errorMessage = null
        recognizedSpokenText = ""
        bufferedSpeechText = ""

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            errorMessage = "Microphone permission is required."
            modalState = VoiceModalState.ERROR
            try {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            launchSystemVoiceIntent()
            return
        }

        // Tactile buzz on speech recording startup
        try {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Request exclusive audio focus to silence ambient background media during speech capture
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioManager?.requestAudioFocus(focusReq)
                audioFocusRequest = focusReq
            } else {
                @Suppress("DEPRECATION")
                audioManager?.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        try {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            val primaryLang = if (useTamilSpeechLocale) "ta-IN" else "en-IN"
            val defaultLocaleTag = Locale.getDefault().toLanguageTag()
            val additionalLangs = if (useTamilSpeechLocale) {
                null
            } else if (defaultLocaleTag != "en-IN") {
                arrayOf("ta-IN", defaultLocaleTag, "en-US", "en-GB")
            } else {
                arrayOf("ta-IN", "en-US", "en-GB")
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLang)
                if (additionalLangs != null) {
                    putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", additionalLangs)
                }
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                // Balanced silence window for natural English, Tanglish & Tamil phrasing without premature cutoffs
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(
                    RecognizerIntent.EXTRA_PROMPT,
                    if (useTamilSpeechLocale) "Speak in Tamil (auto-saved in English)..."
                    else "Speak expense or income in English or Tanglish..."
                )
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    modalState = VoiceModalState.LISTENING
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    liveAudioLevel = (rmsdB / 10f).coerceIn(0.1f, 1f)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    // Wait for final onResults() before falling back to partial transcript (prevents truncating Tanglish phrases)
                    cancelEndOfSpeechDebounce()
                    val candidate = bufferedSpeechText.ifBlank { recognizedSpokenText }
                    if (candidate.isNotBlank()) {
                        val runnable = Runnable {
                            endOfSpeechRunnable = null
                            if (modalState == VoiceModalState.LISTENING && !hasSubmittedCurrentSession) {
                                val current = bufferedSpeechText.ifBlank { recognizedSpokenText }
                                if (current.isNotBlank()) {
                                    handleProcessQuery(current)
                                }
                            }
                        }
                        endOfSpeechRunnable = runnable
                        mainHandler.postDelayed(runnable, 1800L)
                    }
                }
                override fun onError(error: Int) {
                    cancelEndOfSpeechDebounce()
                    if (hasSubmittedCurrentSession) return
                    // Resilient error handling: if speech was already buffered, recover it instead of dropping!
                    val fallbackText = bufferedSpeechText.ifBlank { recognizedSpokenText }
                    if (fallbackText.isNotBlank()) {
                        handleProcessQuery(fallbackText)
                        return
                    }

                    // Android 12/13+ language pack unavailable or disconnected: fall back to Google's full-screen voice prompt
                    if (error == 12 || error == 13 || error == 11) {
                        android.util.Log.w("VoiceAiModal", "SpeechRecognizer error=$error (locale=$primaryLang), falling back to system voice intent")
                        stopListeningSafely()
                        launchSystemVoiceIntent()
                        return
                    }

                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "No speech heard. Tap mic to try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out. Tap mic to speak."
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue. Please retry."
                        SpeechRecognizer.ERROR_NETWORK -> "Network issue. Please retry or type below."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                        else -> "Could not hear clearly (code $error). Tap mic to retry."
                    }
                    android.util.Log.w("VoiceAiModal", "SpeechRecognizer onError code=$error locale=$primaryLang")
                    errorMessage = msg
                    modalState = VoiceModalState.ERROR
                }
                override fun onResults(results: Bundle?) {
                    cancelEndOfSpeechDebounce()
                    if (hasSubmittedCurrentSession) return
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    // Pick the highest-scoring financial candidate across all 5 STT alternatives (not just matches[0]).
                    val bestCandidate = matches.maxByOrNull { candidate ->
                        val parsed = GeminiAiService.fallbackParseVoiceCommand(candidate)
                        var score = 0
                        if (parsed.amount > 0.0) score += 10
                        if (!parsed.title.equals("Expense", true) && !parsed.title.equals("Income", true)) score += 6
                        if (parsed.paymentMethod != "UPI") score += 1
                        score
                    } ?: bufferedSpeechText
                    val text = bestCandidate.ifBlank { bufferedSpeechText }
                    android.util.Log.w(
                        "VoiceAiModal",
                        "SpeechRecognizer onResults count=${matches.size} locale=$primaryLang hasTamil=${GeminiAiService.containsTamilScript(text)} len=${text.length}"
                    )
                    if (text.isNotBlank()) {
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        recognizedSpokenText = text
                        bufferedSpeechText = text
                        handleProcessQuery(text)
                    } else {
                        errorMessage = "Could not hear clearly. Please try again."
                        modalState = VoiceModalState.ERROR
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull() ?: ""
                    if (text.isNotBlank()) {
                        bufferedSpeechText = text
                        recognizedSpokenText = text
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            speechRecognizer = recognizer
            recognizer.startListening(intent)
            modalState = VoiceModalState.LISTENING
        } catch (e: Exception) {
            e.printStackTrace()
            launchSystemVoiceIntent()
        }
    }

    // Auto-start listening immediately on modal launch
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startListening()
        } else {
            try {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    LaunchedEffect(triggerStartListening) {
        if (triggerStartListening) {
            triggerStartListening = false
            startListening()
        }
    }

    // Sync processing state
    LaunchedEffect(isProcessing) {
        if (isProcessing) {
            modalState = VoiceModalState.PROCESSING
        } else if (modalState == VoiceModalState.PROCESSING) {
            modalState = VoiceModalState.IDLE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopListeningSafely()
        }
    }

    val examplePhrases = remember {
        listOf(
            "Spent 350 for lunch via UPI",
            "Innaiku movie ki 250 selavu",
            "Paid 1200 electricity bill cash",
            "House rent 15000 bank transfer",
            "500 petrol PhonePe",
            "Appavukku marundhu vanginen 450",
            "Received 50000 salary in bank",
            "Kadaila groceries 1200 selavu",
            "Got 200 cashback on Google Pay",
            "Dinner out 800 via UPI"
        )
    }

    val expenseCategories = remember {
        listOf(
            "Food & Dining",
            "Transportation",
            "Shopping",
            "Bills & Utilities",
            "Entertainment",
            "Housing & Rent",
            "Healthcare",
            "Education",
            "Other"
        )
    }

    val incomeCategories = remember {
        listOf(
            "Salary & Income",
            "Freelance / Business",
            "Investments",
            "Other"
        )
    }

    val focusManager = LocalFocusManager.current
    val editTitleFocus = remember { FocusRequester() }
    val paymentMethods = remember {
        listOf("UPI", "Cash", "Credit Card", "Debit Card", "Bank Transfer")
    }

    val requestKey = parsedExpense?.requestId ?: -1L
    var editTitle by remember(requestKey) { mutableStateOf(parsedExpense?.title ?: "") }
    var editAmount by remember(requestKey) {
        val amt = parsedExpense?.amount ?: 0.0
        mutableStateOf(
            when {
                amt <= 0.0 -> ""
                amt % 1.0 == 0.0 -> "${amt.toInt()}"
                else -> "$amt"
            }
        )
    }
    var editType by remember(requestKey) { mutableStateOf(parsedExpense?.type ?: TransactionType.EXPENSE) }
    var editCategory by remember(requestKey) { mutableStateOf(parsedExpense?.category ?: "Food & Dining") }
    var editPaymentMethod by remember(requestKey) { mutableStateOf(parsedExpense?.paymentMethod ?: "UPI") }

    // Auto-Save Countdown State (3-second timer; pauses automatically on low-confidence generic Expense/Income or missing amount)
    val isLowConfidenceInitial = parsedExpense != null && (
        parsedExpense.amount <= 0.0 ||
            parsedExpense.title.equals("Expense", ignoreCase = true) ||
            parsedExpense.title.equals("Income", ignoreCase = true)
        )
    var isAutoSavePaused by remember(requestKey) { mutableStateOf(isLowConfidenceInitial) }
    var autoSaveProgress by remember(requestKey) { mutableFloatStateOf(1f) }
    var remainingSeconds by remember(requestKey) { mutableIntStateOf(3) }

    // Apply refined Gemini AI translation/parsing updates live while the user has not edited manually.
    LaunchedEffect(parsedExpense) {
        val refined = parsedExpense ?: return@LaunchedEffect
        if (!isAutoSavePaused) {
            editTitle = refined.title
            editAmount = when {
                refined.amount <= 0.0 -> ""
                refined.amount % 1.0 == 0.0 -> "${refined.amount.toInt()}"
                else -> "${refined.amount}"
            }
            editType = refined.type
            editCategory = refined.category
            editPaymentMethod = refined.paymentMethod
        }
    }

    val pauseAndNotifyEditing: () -> Unit = {
        isAutoSavePaused = true
        onUserStartedEditing()
    }

    val executeSave: () -> Unit = {
        val parsed = parsedExpense
        if (parsed != null) {
            val amt = editAmount.replace(',', '.').toDoubleOrNull() ?: parsed.amount
            if (amt <= 0.0) {
                Toast.makeText(context, "Please enter a valid amount greater than 0", Toast.LENGTH_SHORT).show()
            } else {
                val finalTitle = editTitle.ifBlank { parsed.title }
                val finalCat = editCategory.ifBlank { parsed.category }
                val finalMethod = editPaymentMethod.ifBlank { parsed.paymentMethod }

                try {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                if (onConfirmSaveWithType != null) {
                    onConfirmSaveWithType(finalTitle, amt, editType, finalCat, finalMethod)
                } else {
                    onConfirmSave(finalTitle, amt, finalCat, finalMethod)
                }
                Toast.makeText(context, "Saved $currencySymbol$amt for $finalTitle", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 3-second Auto-Save Countdown Effect (keyed on requestId + pause state)
    LaunchedEffect(requestKey, isAutoSavePaused) {
        val parsed = parsedExpense ?: return@LaunchedEffect
        if (parsed.amount > 0.0 && !isAutoSavePaused) {
            val totalDurationMs = 3000L
            val startEpoch = System.currentTimeMillis()
            while (!isAutoSavePaused) {
                val elapsed = System.currentTimeMillis() - startEpoch
                val remaining = (totalDurationMs - elapsed).coerceAtLeast(0L)
                autoSaveProgress = (remaining.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                remainingSeconds = ((remaining + 999L) / 1000L).toInt()
                if (remaining <= 0L) {
                    executeSave()
                    break
                }
                kotlinx.coroutines.delay(40L)
            }
        }
    }

    ZenithFormDialogScaffold(
        onDismissRequest = {
            stopListeningSafely()
            onDismiss()
        },
        anchorBottom = true,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, ZenithTheme.accentCyan))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Voice Transaction Entry",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "English • Expense & Income Logging",
                            fontSize = 11.sp,
                            color = ZenithTheme.accentIndigo
                        )
                    }
                }

                IconButton(
                    onClick = {
                        stopListeningSafely()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("close_voice_modal")
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close",
                        tint = ZenithTheme.textSecondary
                    )
                }
            }
        },
        footer = if (parsedExpense != null) {
            {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            isAutoSavePaused = true
                            onResetParsedExpense()
                            startListening()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                        modifier = Modifier
                            .weight(0.38f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = ZenithTheme.textSecondary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Re-speak", fontSize = 11.sp, color = ZenithTheme.textSecondary, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            isAutoSavePaused = true
                            executeSave()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (editType == TransactionType.INCOME) LightIncomeGreen else MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(0.62f)
                            .height(48.dp)
                            .testTag("btn_confirm_voice_save")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Transaction", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        } else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Card View: Parsed Transaction (if available) OR Listening View
            if (parsedExpense != null) {

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ZenithTheme.cardVariantSurface,
                        border = BorderStroke(1.dp, if (editType == TransactionType.INCOME) ZenithTheme.accentGreen.copy(alpha = 0.5f) else ZenithTheme.accentRed.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            // ⚡ Auto-Save Countdown Banner (iOS-Luxury Pill)
                            if (!isAutoSavePaused && remainingSeconds > 0 && (parsedExpense.amount > 0.0 || (editAmount.toDoubleOrNull() ?: 0.0) > 0.0)) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ZenithTheme.accentIndigo.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, ZenithTheme.accentIndigo.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Default.Bolt,
                                                    contentDescription = null,
                                                    tint = ZenithTheme.accentIndigo,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Auto-saving in ${remainingSeconds}s...",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ZenithTheme.textPrimary
                                                )
                                            }

                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = ZenithTheme.cardSurface.copy(alpha = 0.9f),
                                                    border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                                    modifier = Modifier.clickable { pauseAndNotifyEditing() }
                                                ) {
                                                    Text(
                                                        text = "Edit Details",
                                                        fontSize = 10.5.sp,
                                                        color = ZenithTheme.textSecondary,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }

                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.clickable {
                                                        isAutoSavePaused = true
                                                        executeSave()
                                                    }
                                                ) {
                                                    Text(
                                                        text = "Save Now",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(7.dp))
                                        LinearProgressIndicator(
                                            progress = { autoSaveProgress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .clip(RoundedCornerShape(2.dp)),
                                            color = MaterialTheme.colorScheme.primary,
                                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                        )
                                    }
                                }
                            }
                            // Header & Type Selector Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "CONFIRM TRANSACTION",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textSecondary
                                )

                                // Income / Expense Chips
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (editType == TransactionType.EXPENSE) LightExpenseRed else Color.Transparent,
                                        border = BorderStroke(1.dp, if (editType == TransactionType.EXPENSE) LightExpenseRed else ZenithTheme.textSecondary.copy(alpha = 0.4f)),
                                        modifier = Modifier.clickable {
                                            pauseAndNotifyEditing()
                                            editType = TransactionType.EXPENSE
                                            if (!expenseCategories.contains(editCategory)) {
                                                editCategory = "Food & Dining"
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = "Expense",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (editType == TransactionType.EXPENSE) Color.White else ZenithTheme.textSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (editType == TransactionType.INCOME) LightIncomeGreen else Color.Transparent,
                                        border = BorderStroke(1.dp, if (editType == TransactionType.INCOME) LightIncomeGreen else ZenithTheme.textSecondary.copy(alpha = 0.4f)),
                                        modifier = Modifier.clickable {
                                            pauseAndNotifyEditing()
                                            editType = TransactionType.INCOME
                                            if (!incomeCategories.contains(editCategory)) {
                                                editCategory = "Salary & Income"
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = "Income",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (editType == TransactionType.INCOME) Color.White else ZenithTheme.textSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (isLowConfidenceInitial || ((parsedExpense.amount <= 0.0) && editAmount.isBlank())) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ZenithTheme.accentAmber.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, ZenithTheme.accentAmber.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                ) {
                                    Text(
                                        text = if (parsedExpense.amount <= 0.0 && editAmount.isBlank()) {
                                            "No amount detected — enter it below or tap Re-speak."
                                        } else {
                                            "Please verify the title & category before saving (paused auto-save)."
                                        },
                                        fontSize = 11.5.sp,
                                        color = ZenithTheme.accentAmber,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }

                            // Amount Input Field
                            OutlinedTextField(
                                value = editAmount,
                                onValueChange = {
                                    pauseAndNotifyEditing()
                                    editAmount = it
                                },
                                label = { Text("Amount ($currencySymbol)", fontSize = 11.sp) },
                                placeholder = { Text("Enter amount", fontSize = 13.sp, color = ZenithTheme.textMuted) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(onNext = { editTitleFocus.requestFocus() }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (editType == TransactionType.INCOME) ZenithTheme.accentGreen else ZenithTheme.accentRed,
                                    unfocusedBorderColor = ZenithTheme.borderColor,
                                    focusedTextColor = ZenithTheme.textPrimary,
                                    unfocusedTextColor = ZenithTheme.textPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus(remember { BringIntoViewRequester() })
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Title Input Field
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = {
                                    pauseAndNotifyEditing()
                                    editTitle = it
                                },
                                label = { Text("Title / Description", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ZenithTheme.accentCyan,
                                    unfocusedBorderColor = ZenithTheme.borderColor,
                                    focusedTextColor = ZenithTheme.textPrimary,
                                    unfocusedTextColor = ZenithTheme.textPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(editTitleFocus)
                                    .bringIntoViewOnFocus(remember { BringIntoViewRequester() })
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Category Selector
                            Text("Category", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            val activeCategories = if (editType == TransactionType.INCOME) incomeCategories else expenseCategories
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(activeCategories) { cat ->
                                    val isSelected = editCategory == cat
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            pauseAndNotifyEditing()
                                            editCategory = cat
                                        },
                                        label = { Text(cat, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (editType == TransactionType.INCOME) ZenithTheme.accentGreen.copy(alpha = 0.22f) else ZenithTheme.accentRed.copy(alpha = 0.22f),
                                            selectedLabelColor = ZenithTheme.textPrimary,
                                            labelColor = ZenithTheme.textSecondary
                                        ),
                                        modifier = Modifier.height(34.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Payment Method Selector
                            Text("Payment Method", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(paymentMethods) { method ->
                                    val isSelected = editPaymentMethod.equals(method, ignoreCase = true)
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            pauseAndNotifyEditing()
                                            editPaymentMethod = method
                                        },
                                        label = { Text(method, fontSize = 10.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ZenithTheme.accentCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = ZenithTheme.textPrimary,
                                            labelColor = ZenithTheme.textSecondary
                                        ),
                                        modifier = Modifier.height(34.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // --- LISTENING / PROMPT VIEW ---
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Central Glowing Microphone Button (infinite pulse runs only while actively listening)
                        val isActivelyListening = modalState == VoiceModalState.LISTENING
                        val pulseScale = if (isActivelyListening) {
                            val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                            infiniteTransition.animateFloat(
                                initialValue = 1f,
                                targetValue = 1.25f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(650, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "scale"
                            ).value
                        } else {
                            1f
                        }

                        Box(
                            contentAlignment = Alignment.Center
                        ) {
                            if (isActivelyListening) {
                                // Outer pulsing wave
                                Box(
                                    modifier = Modifier
                                        .size(92.dp)
                                        .scale(pulseScale)
                                        .clip(CircleShape)
                                        .background(ZenithTheme.accentCyan.copy(alpha = 0.20f))
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .scale(if (isActivelyListening) (pulseScale * 0.96f) else 1f)
                                    .clip(CircleShape)
                                    .background(
                                        if (isActivelyListening) {
                                            Brush.linearGradient(listOf(ZenithTheme.accentCyan, MaterialTheme.colorScheme.primary))
                                        } else {
                                            Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, LightIncomeGreen))
                                        }
                                    )
                                    .clickable {
                                        if (isActivelyListening) {
                                            val query = recognizedSpokenText.ifBlank { bufferedSpeechText }
                                            if (query.isNotBlank()) {
                                                handleProcessQuery(query)
                                            } else {
                                                stopListeningSafely()
                                                modalState = VoiceModalState.IDLE
                                            }
                                        } else {
                                            startListening()
                                        }
                                    }
                                    .testTag("mic_listen_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isActivelyListening) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = "Microphone",
                                    tint = ZenithTheme.onAccentFill,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Language Mode Selector
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            FilterChip(
                                selected = !useTamilSpeechLocale,
                                onClick = {
                                    if (useTamilSpeechLocale) {
                                        useTamilSpeechLocale = false
                                        voicePrefs.edit().putBoolean("voice_tamil_locale", false).apply()
                                        if (modalState == VoiceModalState.LISTENING) startListening()
                                    }
                                },
                                label = { Text("EN / Tanglish", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = ZenithTheme.filterChipColors(),
                                border = ZenithTheme.filterChipBorder(selected = !useTamilSpeechLocale),
                                modifier = Modifier.height(30.dp)
                            )
                            FilterChip(
                                selected = useTamilSpeechLocale,
                                onClick = {
                                    if (!useTamilSpeechLocale) {
                                        useTamilSpeechLocale = true
                                        voicePrefs.edit().putBoolean("voice_tamil_locale", true).apply()
                                        if (modalState == VoiceModalState.LISTENING) startListening()
                                    }
                                },
                                label = { Text("Tamil → English", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = ZenithTheme.filterChipColors(),
                                border = ZenithTheme.filterChipBorder(selected = useTamilSpeechLocale),
                                modifier = Modifier.height(30.dp)
                            )
                        }

                        when (modalState) {
                            VoiceModalState.LISTENING -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = ZenithTheme.accentIndigo.copy(alpha = 0.15f),
                                    border = BorderStroke(1.dp, ZenithTheme.accentIndigo.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .scale(pulseScale)
                                                .clip(CircleShape)
                                                .background(ZenithTheme.accentIndigo)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "LISTENING • Speak naturally",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZenithTheme.accentIndigo
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Dynamic 11-bar reactive soundwave equalizer
                                Row(
                                    modifier = Modifier.height(28.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val multipliers = listOf(0.3f, 0.5f, 0.8f, 1.1f, 1.4f, 1.6f, 1.4f, 1.1f, 0.8f, 0.5f, 0.3f)
                                    multipliers.forEach { factor ->
                                        val barHeight = (6.dp + (22.dp * liveAudioLevel * factor)).coerceIn(5.dp, 28.dp)
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(barHeight)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(ZenithTheme.accentRed, ZenithTheme.accentCyan)
                                                    )
                                                )
                                        )
                                    }
                                }

                                val speechPreview = recognizedSpokenText.ifBlank { bufferedSpeechText }
                                if (speechPreview.isNotBlank()) {
                                    val displayPreview = if (GeminiAiService.containsTamilScript(speechPreview)) {
                                        "Converting Tamil speech to English..."
                                    } else {
                                        "\"$speechPreview\""
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = ZenithTheme.cardVariantSurface,
                                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                        modifier = Modifier.fillMaxWidth(0.92f)
                                    ) {
                                        Text(
                                            text = displayPreview,
                                            fontSize = 13.5.sp,
                                            color = ZenithTheme.textPrimary,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Prominent dedicated Manual Stop Button
                                Button(
                                    onClick = {
                                        val query = recognizedSpokenText.ifBlank { bufferedSpeechText }
                                        if (query.isNotBlank()) {
                                            handleProcessQuery(query)
                                        } else {
                                            stopListeningSafely()
                                            modalState = VoiceModalState.IDLE
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LightExpenseRed,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .height(46.dp)
                                        .testTag("btn_manual_stop_voice")
                                ) {
                                    Icon(
                                        Icons.Default.Stop,
                                        contentDescription = "Stop",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Stop & Process Expense",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color.White
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                TextButton(
                                    onClick = {
                                        stopListeningSafely()
                                        modalState = VoiceModalState.IDLE
                                    }
                                ) {
                                    Text("Cancel listening", fontSize = 11.5.sp, color = ZenithTheme.textSecondary)
                                }
                            }
                            VoiceModalState.PROCESSING -> {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = ZenithTheme.cardVariantSurface,
                                    border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                    modifier = Modifier
                                        .fillMaxWidth(0.92f)
                                        .padding(vertical = 4.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        CircularProgressIndicator(
                                            color = ZenithTheme.accentIndigo,
                                            modifier = Modifier.size(32.dp),
                                            strokeWidth = 3.dp
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "Gemini AI is parsing financial entities...",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ZenithTheme.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Extracting title, amount, category and payment method",
                                            fontSize = 11.sp,
                                            color = ZenithTheme.textSecondary
                                        )
                                        val preview = recognizedSpokenText.ifBlank { bufferedSpeechText.ifBlank { rawInputText } }
                                        if (preview.isNotBlank()) {
                                            val displayPreview = if (GeminiAiService.containsTamilScript(preview)) {
                                                "Converting Tamil speech to English..."
                                            } else {
                                                "\"$preview\""
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = displayPreview,
                                                fontSize = 11.sp,
                                                color = ZenithTheme.accentCyan
                                            )
                                        }
                                    }
                                }
                            }
                            VoiceModalState.ERROR -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ZenithTheme.accentRed.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, ZenithTheme.accentRed.copy(alpha = 0.4f)),
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = ZenithTheme.accentRed,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = errorMessage ?: "Could not hear clearly. Tap mic to retry.",
                                                fontSize = 12.sp,
                                                color = ZenithTheme.accentRed,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { startListening() },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, ZenithTheme.accentRed.copy(alpha = 0.6f)),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, tint = ZenithTheme.accentRed, modifier = Modifier.size(13.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Tap to Retry", fontSize = 11.5.sp, color = ZenithTheme.accentRed, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            VoiceModalState.IDLE -> {
                                Text(
                                    text = "Tap mic to speak your transaction",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZenithTheme.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (useTamilSpeechLocale) {
                                        "Listening in Tamil → auto-saved in English"
                                    } else {
                                        "Supports English & Tanglish • Extended pause window active"
                                    },
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Example Suggestion Chips
                    Text(
                        text = "Quick Examples",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textSecondary,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(examplePhrases) { prompt ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZenithTheme.cardVariantSurface,
                                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                modifier = Modifier.clickable {
                                    handleProcessQuery(prompt, forceSubmit = true)
                                }
                            ) {
                                Text(
                                    text = prompt,
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bottom Manual Text Input Fallback
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ZenithTheme.cardVariantSurface, RoundedCornerShape(14.dp))
                        .border(1.dp, ZenithTheme.borderColor, RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = rawInputText,
                        onValueChange = { rawInputText = it },
                        placeholder = {
                            Text(
                                text = "Type transaction (e.g. Lunch 250 UPI)...",
                                fontSize = 11.sp,
                                color = ZenithTheme.textSecondary
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            keyboardController?.hide()
                            if (rawInputText.isNotBlank()) {
                                val query = rawInputText
                                rawInputText = ""
                                handleProcessQuery(query, forceSubmit = true)
                            }
                        }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = ZenithTheme.textPrimary,
                            unfocusedTextColor = ZenithTheme.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .bringIntoViewOnFocus(remember { BringIntoViewRequester() })
                            .testTag("voice_manual_text_input")
                    )

                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            if (rawInputText.isNotBlank()) {
                                val query = rawInputText
                                rawInputText = ""
                                handleProcessQuery(query, forceSubmit = true)
                            }
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("btn_parse_text")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = ZenithTheme.accentIndigo,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
