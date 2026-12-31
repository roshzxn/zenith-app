package com.zenith.app

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.network.GoogleCredentialResult
import com.zenith.app.data.network.GoogleSignInHelper
import com.zenith.app.data.network.SupabaseClientConfig
import com.zenith.app.data.notifications.ReminderAlertEngine
import com.zenith.app.data.upi.UpiNotificationListenerService
import io.github.jan.supabase.auth.handleDeeplinks
import com.zenith.app.ui.components.AddTransactionDialog
import com.zenith.app.ui.components.InAppUpdateAndChangelogModal
import com.zenith.app.ui.components.ReceiptScanModal
import com.zenith.app.ui.components.ScannedItemsTrackerSheet
import com.zenith.app.ui.components.TransactionDetailModal
import com.zenith.app.ui.components.UPIPaySheet
import com.zenith.app.ui.components.UpdateAvailablePopup
import com.zenith.app.ui.components.UpiPaymentDetectedModal
import com.zenith.app.ui.components.UpiQrScanModal
import com.zenith.app.ui.components.VoiceAiModal
import com.zenith.app.ui.components.live.GeminiApiKeyDialog
import com.zenith.app.ui.components.live.ZenithLiveAssistantScreen
import com.zenith.app.ui.components.live.ZenithLiveMiniPill
import com.zenith.app.ui.components.ZenithFloatingNavigationBar
import com.zenith.app.ui.components.ZenithLogo
import com.zenith.app.ui.screens.*
import com.zenith.app.ui.theme.*
import com.zenith.app.ui.viewmodel.CashFlowViewModel
import kotlinx.coroutines.launch

enum class ZenithNavScreen {
    SPLASH,
    AUTH,
    MAIN
}

class MainActivity : ComponentActivity() {

    private val viewModel: CashFlowViewModel by viewModels()
    private var pendingQuickAction by mutableStateOf<String?>(null)
    private var pendingVoiceContextPrompt by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestHighRefreshRate()
        UpiNotificationListenerService.ensureListenerBound(this)
        handleSupabaseAuthDeeplinkIfPresent(intent)
        checkNotificationLaunch(intent)

        setContent {
            val isDarkMode by viewModel.isDarkMode.collectAsStateWithLifecycle()
            val isOledBlack by viewModel.isOledBlack.collectAsStateWithLifecycle()
            val isAppLockEnabled by viewModel.isAppLockEnabled.collectAsStateWithLifecycle()
            val accentPreset by viewModel.accentPreset.collectAsStateWithLifecycle()
            val motionSpec by viewModel.motionSpec.collectAsStateWithLifecycle()
            val cardDensity by viewModel.cardDensity.collectAsStateWithLifecycle()
            val numberFormatStyle by viewModel.numberFormatStyle.collectAsStateWithLifecycle()
            val fontPreset by viewModel.fontPreset.collectAsStateWithLifecycle()
            val recentsPrivacyEnabled by viewModel.recentsPrivacyEnabled.collectAsStateWithLifecycle()

            DisposableEffect(isAppLockEnabled, recentsPrivacyEnabled) {
                if (isAppLockEnabled || recentsPrivacyEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose {}
            }

            // Dynamically adapt system status/navigation bars across Light, Obsidian, and OLED modes
            DisposableEffect(isDarkMode, isOledBlack) {
                val darkSystemBars = isDarkMode || isOledBlack
                enableEdgeToEdge(
                    statusBarStyle = if (darkSystemBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (darkSystemBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
                onDispose {}
            }

            CashFlowTheme(
                isDarkMode = isDarkMode,
                isOledBlack = isOledBlack,
                accentPreset = accentPreset,
                motionSpec = motionSpec,
                cardDensity = cardDensity,
                numberFormatStyle = numberFormatStyle,
                fontPreset = fontPreset
            ) {
                val isAuthenticated by viewModel.isAuthenticated.collectAsStateWithLifecycle()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                var currentScreen by remember(isAuthenticated) {
                    mutableStateOf(if (isAuthenticated) ZenithNavScreen.MAIN else ZenithNavScreen.SPLASH)
                }
                var initialAuthIsSignUp by remember { mutableStateOf(false) }

                // App lock state: persist across rotation/recreation; lock only on startup or background return
                var isAppUnlocked by rememberSaveable(isAppLockEnabled) { mutableStateOf(!isAppLockEnabled) }
                var isUnlockPromptInFlight by remember { mutableStateOf(false) }
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner, isAppLockEnabled) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> viewModel.setAppForegrounded(true)
                            Lifecycle.Event.ON_STOP -> {
                                viewModel.setAppForegrounded(false)
                                if (isAppLockEnabled &&
                                    currentScreen == ZenithNavScreen.MAIN &&
                                    !isUnlockPromptInFlight &&
                                    !this@MainActivity.isChangingConfigurations
                                ) {
                                    isAppUnlocked = false
                                }
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val isVaultLocked = currentScreen == ZenithNavScreen.MAIN && isAppLockEnabled && !isAppUnlocked

                val context = LocalContext.current

                // Request Android 13+ notification permission gracefully on entering main experience
                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { /* User choice respected */ }

                LaunchedEffect(currentScreen) {
                    if (currentScreen == ZenithNavScreen.MAIN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val prefs = context.getSharedPreferences("zenith_app_prefs", Context.MODE_PRIVATE)
                        val alreadyPrompted = prefs.getBoolean("notification_prompted", false)
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted && !alreadyPrompted) {
                            prefs.edit().putBoolean("notification_prompted", true).apply()
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                // Safe Back Navigation Handler (never switches tabs behind App Lock)
                BackHandler(enabled = true) {
                    if (isVaultLocked) {
                        finish()
                        return@BackHandler
                    }
                    when (currentScreen) {
                        ZenithNavScreen.AUTH -> currentScreen = ZenithNavScreen.SPLASH
                        ZenithNavScreen.MAIN -> {
                            if (uiState.selectedTab != 0) {
                                viewModel.setTab(0)
                            } else {
                                finish()
                            }
                        }
                        ZenithNavScreen.SPLASH -> finish()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    var showColdStartIntro by rememberSaveable {
                        mutableStateOf(!Build.FINGERPRINT.equals("robolectric", ignoreCase = true))
                    }
                    LaunchedEffect(showColdStartIntro) {
                        if (showColdStartIntro) {
                            kotlinx.coroutines.delay(260L)
                            showColdStartIntro = false
                        }
                    }

                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(300)) + slideInVertically(animationSpec = tween(300)) { it / 6 })
                                .togetherWith(fadeOut(animationSpec = tween(250)))
                        },
                        label = "zenith_root_screen_transition"
                    ) { screen ->
                        when (screen) {
                            ZenithNavScreen.SPLASH -> {
                                var isGoogleSignInLoading by remember { mutableStateOf(false) }
                                val splashScope = rememberCoroutineScope()
                                SplashScreen(
                                    onNavigateToLogin = {
                                        initialAuthIsSignUp = false
                                        currentScreen = ZenithNavScreen.AUTH
                                    },
                                    onNavigateToRegister = {
                                        initialAuthIsSignUp = true
                                        currentScreen = ZenithNavScreen.AUTH
                                    },
                                    onContinueAsGuest = {
                                        viewModel.continueAsGuest()
                                        isAppUnlocked = true
                                        currentScreen = ZenithNavScreen.MAIN
                                    },
                                    isGoogleSignInLoading = isGoogleSignInLoading,
                                    onGoogleSignIn = {
                                        if (isGoogleSignInLoading) return@SplashScreen
                                        isGoogleSignInLoading = true
                                        splashScope.launch {
                                            when (val result = GoogleSignInHelper.requestGoogleIdToken(context)) {
                                                is GoogleCredentialResult.Success -> {
                                                    viewModel.signInWithGoogleIdToken(
                                                        idToken = result.idToken,
                                                        rawNonce = result.rawNonce,
                                                        fallbackEmail = result.email,
                                                        fallbackName = result.displayName,
                                                        fallbackAvatarUrl = result.avatarUrl
                                                    ) { res ->
                                                        isGoogleSignInLoading = false
                                                        res.onSuccess {
                                                            isAppUnlocked = true
                                                            currentScreen = ZenithNavScreen.MAIN
                                                        }.onFailure { err ->
                                                            android.widget.Toast.makeText(
                                                                context,
                                                                err.message ?: "Google Sign-In failed.",
                                                                android.widget.Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    }
                                                }
                                                is GoogleCredentialResult.FallbackToOAuth -> {
                                                    viewModel.signInWithGoogleOAuth { res ->
                                                        isGoogleSignInLoading = false
                                                        res.onSuccess { msg ->
                                                            android.widget.Toast.makeText(
                                                                context,
                                                                msg,
                                                                android.widget.Toast.LENGTH_SHORT
                                                            ).show()
                                                        }.onFailure { err ->
                                                            android.widget.Toast.makeText(
                                                                context,
                                                                err.message ?: "Google Sign-In failed (${result.reason}).",
                                                                android.widget.Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    }
                                                }
                                                is GoogleCredentialResult.Cancelled -> {
                                                    isGoogleSignInLoading = false
                                                }
                                                is GoogleCredentialResult.Error -> {
                                                    isGoogleSignInLoading = false
                                                    android.widget.Toast.makeText(
                                                        context,
                                                        result.message,
                                                        android.widget.Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                            ZenithNavScreen.AUTH -> {
                                AuthScreen(
                                    viewModel = viewModel,
                                    initialIsSignUp = initialAuthIsSignUp,
                                    onAuthSuccess = {
                                        isAppUnlocked = true
                                        currentScreen = ZenithNavScreen.MAIN
                                    },
                                    onBackToSplash = {
                                        currentScreen = ZenithNavScreen.SPLASH
                                    },
                                    onContinueAsGuest = {
                                        viewModel.continueAsGuest()
                                        isAppUnlocked = true
                                        currentScreen = ZenithNavScreen.MAIN
                                    }
                                )
                            }
                            ZenithNavScreen.MAIN -> {
                                CashFlowMainApp(
                                    viewModel = viewModel,
                                    quickAction = if (isVaultLocked) null else pendingQuickAction,
                                    voiceContextPrompt = if (isVaultLocked) null else pendingVoiceContextPrompt,
                                    onQuickActionConsumed = {
                                        pendingQuickAction = null
                                        pendingVoiceContextPrompt = null
                                    },
                                    isVaultLocked = isVaultLocked,
                                    isColdStartIntroVisible = showColdStartIntro
                                )
                            }
                        }
                    }

                    if (isVaultLocked) {
                        Dialog(
                            onDismissRequest = {},
                            properties = DialogProperties(
                                usePlatformDefaultWidth = false,
                                decorFitsSystemWindows = false,
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false
                            )
                        ) {
                            AppLockOverlay(
                                activity = this@MainActivity,
                                onPromptStateChanged = { inFlight -> isUnlockPromptInFlight = inFlight },
                                onUnlocked = {
                                    isUnlockPromptInFlight = false
                                    isAppUnlocked = true
                                }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showColdStartIntro,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(260))
                    ) {
                        ZenithColdStartIntroOverlay()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighRefreshRate()
        UpiNotificationListenerService.ensureListenerBound(this)
    }

    private fun requestHighRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display ?: @Suppress("DEPRECATION") windowManager.defaultDisplay
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val currentMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }

            val attrs = window.attributes
            var changed = false
            if (bestMode != null && bestMode.modeId != attrs.preferredDisplayModeId &&
                bestMode.refreshRate >= currentMode.refreshRate
            ) {
                attrs.preferredDisplayModeId = bestMode.modeId
                changed = true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val targetRate = bestMode?.refreshRate ?: 120f
                if (attrs.preferredRefreshRate != targetRate) {
                    attrs.preferredRefreshRate = targetRate
                    changed = true
                }
            }
            if (changed) {
                window.attributes = attrs
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSupabaseAuthDeeplinkIfPresent(intent)
        checkNotificationLaunch(intent)
    }

    private fun handleSupabaseAuthDeeplinkIfPresent(intent: Intent?) {
        val uri = intent?.data ?: return
        val isAuthCallback = uri.scheme == "zenith" && uri.host == "login-callback"
        if (isAuthCallback && SupabaseClientConfig.isConfigured) {
            runCatching { SupabaseClientConfig.supabase.handleDeeplinks(intent) }
        }
    }

    private fun checkNotificationLaunch(intent: Intent?) {
        if (intent == null) return
        if (intent.hasExtra("extra_open_tab")) {
            val targetTab = intent.getIntExtra("extra_open_tab", 0).coerceIn(0, 4)
            viewModel.setTab(targetTab)
            intent.removeExtra("extra_open_tab")
        }
        if (intent.hasExtra("extra_quick_action")) {
            val action = intent.getStringExtra("extra_quick_action")
            intent.removeExtra("extra_quick_action")
            if (!action.isNullOrBlank()) {
                pendingQuickAction = action
            }
        }
        if (intent.hasExtra(ReminderAlertEngine.EXTRA_VOICE_CONTEXT_PROMPT)) {
            val prompt = intent.getStringExtra(ReminderAlertEngine.EXTRA_VOICE_CONTEXT_PROMPT)
            intent.removeExtra(ReminderAlertEngine.EXTRA_VOICE_CONTEXT_PROMPT)
            if (!prompt.isNullOrBlank()) {
                pendingVoiceContextPrompt = prompt
                if (pendingQuickAction.isNullOrBlank()) {
                    pendingQuickAction = "voice"
                }
            }
        }
        if (intent.data != null) {
            val uri = intent.data!!
            if (uri.scheme == "zenith" && uri.host == "join") {
                val tokenOrCode = uri.getQueryParameter("token")
                    ?: uri.getQueryParameter("code")
                    ?: uri.lastPathSegment
                if (!tokenOrCode.isNullOrBlank()) {
                    viewModel.onFamilyInviteLinkReceived(tokenOrCode)
                }
            }
        }
        if (intent.hasExtra("extra_upi_amount")) {
            val amount = intent.getDoubleExtra("extra_upi_amount", 0.0)
            val payee = intent.getStringExtra("extra_upi_payee") ?: "Merchant"
            val category = intent.getStringExtra("extra_upi_category") ?: "Other"
            val utr = intent.getStringExtra("extra_upi_utr")
            val vpa = intent.getStringExtra("extra_upi_vpa")
            val app = intent.getStringExtra("extra_upi_app") ?: "UPI"
            val isDebit = intent.getBooleanExtra("extra_upi_is_debit", true)

            val payment = com.zenith.app.data.upi.ExtractedUpiPayment(
                amount = amount,
                payeeName = payee,
                detectedCategory = category,
                upiTransactionId = utr,
                upiId = vpa,
                sourceApp = app,
                isDebit = isDebit
            )
            viewModel.showDetectedUpiPayment(payment)
        }
    }
}

@Composable
private fun AppLockOverlay(
    activity: ComponentActivity,
    onPromptStateChanged: (Boolean) -> Unit = {},
    onUnlocked: () -> Unit
) {
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val legacyKeyguardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onPromptStateChanged(false)
        if (result.resultCode == Activity.RESULT_OK) {
            onUnlocked()
        } else {
            errorMsg = "Authentication cancelled. Tap Unlock to retry."
        }
    }

    fun triggerAuth() {
        errorMsg = null
        val keyguardManager = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguardManager?.isDeviceSecure != true) {
            // Device has no PIN/pattern/biometric enrolled; avoid permanently locking user out
            onPromptStateChanged(false)
            onUnlocked()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                onPromptStateChanged(true)
                val builder = BiometricPrompt.Builder(activity)
                    .setTitle("Unlock Zuppi")
                    .setSubtitle("Verify your identity to open your personal ledger")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    builder.setDeviceCredentialAllowed(true)
                } else {
                    builder.setNegativeButton("Use PIN", activity.mainExecutor) { _, _ ->
                        @Suppress("DEPRECATION")
                        val intent = keyguardManager.createConfirmDeviceCredentialIntent(
                            "Unlock Zuppi",
                            "Verify device credential"
                        )
                        if (intent != null) legacyKeyguardLauncher.launch(intent)
                        else onPromptStateChanged(false)
                    }
                }

                val prompt = builder.build()
                prompt.authenticate(
                    CancellationSignal(),
                    activity.mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            onPromptStateChanged(false)
                            onUnlocked()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            onPromptStateChanged(false)
                            errorMsg = errString?.toString() ?: "Authentication required"
                        }

                        override fun onAuthenticationFailed() {
                            errorMsg = "Biometric not recognized. Try again."
                        }
                    }
                )
                return
            } catch (_: Exception) {
                onPromptStateChanged(false)
                // Fall back to KeyguardManager below
            }
        }

        @Suppress("DEPRECATION")
        val confirmIntent = keyguardManager.createConfirmDeviceCredentialIntent(
            "Unlock Zuppi",
            "Verify your device credential"
        )
        if (confirmIntent != null) {
            onPromptStateChanged(true)
            legacyKeyguardLauncher.launch(confirmIntent)
        } else {
            onPromptStateChanged(false)
            onUnlocked()
        }
    }

    LaunchedEffect(Unit) {
        triggerAuth()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZenithTheme.backgroundBrush)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = ZenithTheme.cardSurface,
            border = BorderStroke(1.dp, ZenithTheme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ZenithLogo(size = 56.dp)
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(ZenithTheme.accentIndigo.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = ZenithTheme.accentIndigo,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Zuppi Vault Locked",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
                Text(
                    text = errorMsg ?: "Use your fingerprint, face, or device PIN to access your financial records.",
                    fontSize = 13.sp,
                    color = if (errorMsg != null) ZenithTheme.accentRed else ZenithTheme.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(modifier = Modifier.height(22.dp))
                Button(
                    onClick = { triggerAuth() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.accentPreset.solidFill),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = ZenithTheme.onAccentFill, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unlock Zuppi", fontWeight = FontWeight.Bold, color = ZenithTheme.onAccentFill)
                }
            }
        }
    }
}

@Composable
private fun ZenithColdStartIntroOverlay() {
    val logoScale = remember { Animatable(0.84f) }
    val logoAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, tween(240))
        logoScale.animateTo(1.0f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A3109),
                        Color(0xFF0A0F0A),
                        Color(0xFF0A0A0A)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = logoScale.value
                scaleY = logoScale.value
                alpha = logoAlpha.value
            }
        ) {
            com.zenith.app.ui.components.live.ZuppiMascot(
                sessionState = com.zenith.app.data.ai.live.LiveSessionState.Listening,
                userAudioLevel = 0.25f,
                modelAudioLevel = 0f,
                size = 128.dp,
                showRing = true
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "ZUPPI",
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 6.sp,
                color = Color(0xFFB6FF3B)
            )
            Text(
                text = "Your Money. Your Control.",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.8.sp,
                color = Color(0xFFF8FAFC).copy(alpha = 0.82f),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun CashFlowMainApp(
    viewModel: CashFlowViewModel,
    quickAction: String? = null,
    voiceContextPrompt: String? = null,
    onQuickActionConsumed: () -> Unit = {},
    isVaultLocked: Boolean = false,
    isColdStartIntroVisible: Boolean = false
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val financialContext by viewModel.financialContext.collectAsStateWithLifecycle()
    val pendingInviteInput by viewModel.pendingInviteInput.collectAsStateWithLifecycle()
    val isAuthenticated by viewModel.isAuthenticated.collectAsStateWithLifecycle()
    val pendingUpiDetections by viewModel.pendingUpiDetections.collectAsStateWithLifecycle()
    val recurringSuggestions by viewModel.recurringSuggestions.collectAsStateWithLifecycle()
    val homeWidgetConfigs by viewModel.homeWidgetConfigs.collectAsStateWithLifecycle()
    val syncUiState by viewModel.syncUiState.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val showUpdateModal by viewModel.showUpdateModal.collectAsStateWithLifecycle()
    val isLiveVoiceShowing by viewModel.isLiveVoiceModeShowing.collectAsStateWithLifecycle()
    val isLiveVoiceMinimized by viewModel.isLiveVoiceMinimized.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val hostActivity = LocalContext.current as? Activity
    var liveSelectedTransactionForDetail by remember { mutableStateOf<TransactionEntity?>(null) }
    val liveShowCaptions by viewModel.liveShowCaptions.collectAsStateWithLifecycle()
    val showApiKeyDialog by viewModel.showApiKeyDialog.collectAsStateWithLifecycle()
    val apiKeyDialogFromVoice by viewModel.apiKeyDialogFromVoice.collectAsStateWithLifecycle()
    val maskedUserGeminiKey by viewModel.maskedUserGeminiKey.collectAsStateWithLifecycle()
    val activeUserAvatarUrl by viewModel.activeUserAvatarUrl.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshUpdateInstallPermission()
            } else if (event == Lifecycle.Event.ON_STOP && isLiveVoiceShowing) {
                viewModel.closeLiveVoiceOverlay()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var showAddDialog by remember { mutableStateOf(false) }
    var activeFamilySetupTab by remember { mutableStateOf<com.zenith.app.ui.components.FamilySetupTab?>(null) }
    var showFamilyManageSheet by remember { mutableStateOf(false) }
    var showFamilyChatSheet by remember { mutableStateOf(false) }
    var showFamilyQuickQrScanner by remember { mutableStateOf(false) }
    var showFamilyInviteQrDialog by remember { mutableStateOf(false) }
    var quickInviteInfo by remember { mutableStateOf<com.zenith.app.domain.FamilyInvitationInfo?>(null) }
    var quickInviteLoading by remember { mutableStateOf(false) }
    var quickInviteError by remember { mutableStateOf<String?>(null) }
    var prefilledInviteCode by remember { mutableStateOf("") }
    var selectedChatSharedTransaction by remember { mutableStateOf<TransactionEntity?>(null) }

    LaunchedEffect(pendingInviteInput) {
        val code = pendingInviteInput
        if (!code.isNullOrBlank()) {
            prefilledInviteCode = code
            activeFamilySetupTab = com.zenith.app.ui.components.FamilySetupTab.JOIN
            viewModel.consumePendingInviteInput()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.prewarmLiveVoiceNetwork()
    }

    LaunchedEffect(quickAction, voiceContextPrompt) {
        when (quickAction) {
            "add" -> showAddDialog = true
            "upi_pay" -> viewModel.openUpiDialog()
            "scan_qr" -> viewModel.openUpiScanDialog()
            "voice" -> viewModel.openVoiceDialog(contextPrompt = voiceContextPrompt)
            "update" -> viewModel.openUpdateModal()
        }
        if (quickAction != null || voiceContextPrompt != null) {
            onQuickActionConsumed()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.exitAppEvents.collect {
            hostActivity?.finishAndRemoveTask()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.liveToolNavigationEvents.collect { tool ->
            when (tool) {
                "close_current_modal" -> {
                    showAddDialog = false
                    activeFamilySetupTab = null
                    showFamilyManageSheet = false
                    showFamilyChatSheet = false
                    showFamilyQuickQrScanner = false
                    showFamilyInviteQrDialog = false
                    selectedChatSharedTransaction = null
                    liveSelectedTransactionForDetail = null
                    viewModel.closeUpiDialog()
                    viewModel.closeUpiScanDialog()
                    viewModel.closeReceiptDialog()
                    viewModel.closeApiKeyDialog()
                    viewModel.dismissUpdateModal()
                }
                else -> {
                    viewModel.minimizeLiveVoiceOverlay()
                    when (tool) {
                        "manual_add" -> showAddDialog = true
                        "upi_pay" -> viewModel.openUpiDialog()
                        "scan_qr" -> viewModel.openUpiScanDialog()
                        "scan_receipt" -> viewModel.openReceiptDialog()
                        "family_manage" -> showFamilyManageSheet = true
                        "family_chat" -> if (financialContext.activeFamily != null) showFamilyChatSheet = true
                        "quick_voice" -> viewModel.openQuickVoiceEntry()
                        "notification_apps" -> viewModel.setTab(4)
                        "family_setup" -> activeFamilySetupTab = com.zenith.app.ui.components.FamilySetupTab.CREATE
                        "family_qr_scanner" -> showFamilyQuickQrScanner = true
                        "family_invite_qr" -> {
                            val famId = financialContext.activeFamily?.id
                            quickInviteInfo = famId?.let { viewModel.getCachedFamilyInvitation(it) }
                            quickInviteError = null
                            showFamilyInviteQrDialog = true
                            if (quickInviteInfo == null) {
                                quickInviteLoading = true
                                viewModel.getOrCreateQuickFamilyInvitation { res ->
                                    quickInviteLoading = false
                                    res.onSuccess { quickInviteInfo = it }
                                        .onFailure { quickInviteError = it.message ?: "Unable to generate Family QR." }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val hasCompetingModalOpen = showAddDialog ||
        activeFamilySetupTab != null ||
        showFamilyManageSheet ||
        showFamilyChatSheet ||
        showFamilyQuickQrScanner ||
        showFamilyInviteQrDialog ||
        selectedChatSharedTransaction != null ||
        uiState.isUpiDialogShowing ||
        uiState.isUpiScanDialogShowing ||
        uiState.detectedUpiPayment != null ||
        uiState.isVoiceDialogShowing ||
        isLiveVoiceShowing ||
        showApiKeyDialog ||
        uiState.isReceiptDialogShowing ||
        uiState.isScannedBarcodeSheetShowing ||
        showUpdateModal

    LaunchedEffect(
        uiState.selectedTab,
        isVaultLocked,
        isColdStartIntroVisible,
        hasCompetingModalOpen,
        appUpdateState.hasPendingHomePopup
    ) {
        if (appUpdateState.hasPendingHomePopup &&
            uiState.selectedTab == 0 &&
            !isVaultLocked &&
            !isColdStartIntroVisible &&
            !hasCompetingModalOpen
        ) {
            kotlinx.coroutines.delay(250L)
            viewModel.onHomeReadyForUpdatePopup()
        }
    }
    val context = LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Always compute global ledger totals from unfiltered Personal transactions (allTransactions)
    val totalIncome = remember(uiState.allTransactions) { viewModel.getTotalIncome(uiState.allTransactions) }
    val totalExpense = remember(uiState.allTransactions) { viewModel.getTotalExpense(uiState.allTransactions) }
    val netBalance = remember(uiState.allTransactions) { viewModel.getNetBalance(uiState.allTransactions) }

    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomBarClearance = navBottomInset + 88.dp

    val openAddDialog = remember { { showAddDialog = true } }
    val openVoiceDialog = remember(viewModel) { { viewModel.openVoiceDialog() } }
    val openQuickVoiceDialog = remember(viewModel) { { viewModel.openQuickVoiceEntry() } }
    val openReceiptDialog = remember(viewModel) { { viewModel.openReceiptDialog() } }
    val openUpiDialog = remember(viewModel) { { viewModel.openUpiDialog() } }
    val openUpiScanDialog = remember(viewModel) { { viewModel.openUpiScanDialog() } }
    val goHomeTab = remember(viewModel) { { viewModel.setTab(0) } }
    val goActivityTab = remember(viewModel) { { viewModel.setTab(1) } }
    val goBudgetsTab = remember(viewModel) { { viewModel.setTab(2) } }
    val goAnalyticsTab = remember(viewModel) { { viewModel.setTab(3) } }
    val goProfileTab = remember(viewModel) { { viewModel.setTab(4) } }
    val onSelectTab = remember(viewModel) { { idx: Int -> viewModel.setTab(idx) } }
    val onDeleteTxWithUndo = remember(viewModel, snackbarHostState, coroutineScope) {
        { tx: TransactionEntity ->
            viewModel.deleteTransactionWithReceipt(tx)
            coroutineScope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Transaction deleted",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    viewModel.undoDeleteTransaction(tx)
                } else {
                    viewModel.commitDeletedTransaction(tx)
                }
            }
            Unit
        }
    }
    val onUpdateTx = remember(viewModel) { { tx: TransactionEntity -> viewModel.updateTransaction(tx) } }
    val onUpdateFamilyTx = remember(viewModel) {
        { tx: TransactionEntity, paidById: String? -> viewModel.updateTransaction(tx, paidById) }
    }
    val onToggleHideBalance = remember(viewModel) { { viewModel.toggleBalanceHidden() } }
    val onSyncNow = remember(viewModel, context) {
        {
            viewModel.syncNow { success ->
                android.widget.Toast.makeText(
                    context,
                    if (success) "Cloud sync completed!" else "Offline / sync complete.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    val onSearchQueryChange = remember(viewModel) { { query: String -> viewModel.setSearchQuery(query) } }
    val onFilterTypeChange = remember(viewModel) { { type: TransactionType? -> viewModel.setFilterType(type) } }
    val onFilterCategoryChange = remember(viewModel) { { cat: String? -> viewModel.setFilterCategory(cat) } }
    val onSelectMemberFilter = remember(viewModel) { { memberId: String? -> viewModel.setFilterMemberId(memberId) } }
    val onSelectLabelFilter = remember(viewModel) { { label: String? -> viewModel.setFilterLabel(label) } }

    val liveReducedMotion = ZenithTheme.motionSpec.isReduced
    val isLiveVoiceFullscreen = isLiveVoiceShowing && !isLiveVoiceMinimized
    val appDepthScale by animateFloatAsState(
        targetValue = if (isLiveVoiceFullscreen && !liveReducedMotion) 0.955f else 1f,
        animationSpec = if (liveReducedMotion) tween(1) else spring(dampingRatio = 0.86f, stiffness = 360f),
        label = "ios_voice_depth_scale"
    )
    val appDepthCorner by animateDpAsState(
        targetValue = if (isLiveVoiceFullscreen && !liveReducedMotion) 24.dp else 0.dp,
        animationSpec = if (liveReducedMotion) tween(1) else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f),
        label = "ios_voice_depth_corner"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isLiveVoiceFullscreen) Color.Black else Color.Transparent)
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val safeCorner = appDepthCorner.coerceAtLeast(0.dp)
                    scaleX = appDepthScale
                    scaleY = appDepthScale
                    shape = RoundedCornerShape(safeCorner)
                    clip = safeCorner > 0.dp
                },
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 80.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ZenithTheme.cardVariantSurface,
                        contentColor = ZenithTheme.textPrimary,
                        actionColor = ZenithTheme.accentCyan,
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = ZenithTheme.backgroundBrush)
                    .statusBarsPadding()
            ) {
            val tabStateHolder = rememberSaveableStateHolder()
            val motionSpec = ZenithTheme.motionSpec
            AnimatedContent(
                targetState = uiState.selectedTab,
                transitionSpec = {
                    if (motionSpec.isReduced) {
                        fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                    } else {
                        val forward = targetState > initialState
                        val slideOffset: (Int) -> Int = { full -> if (forward) full / 16 else -full / 16 }
                        val exitOffset: (Int) -> Int = { full -> if (forward) -full / 20 else full / 20 }
                        val dur = motionSpec.durationMs(220)
                        (slideInHorizontally(tween(dur), initialOffsetX = slideOffset) +
                            fadeIn(tween(dur)) +
                            scaleIn(tween(dur), initialScale = 0.985f)) togetherWith
                            (slideOutHorizontally(tween(dur / 2), targetOffsetX = exitOffset) +
                                fadeOut(tween(dur / 2)))
                    }
                },
                label = "ios_tab_transition"
            ) { targetTab ->
                tabStateHolder.SaveableStateProvider(targetTab) {
                    when (targetTab) {
                    0 -> HomeScreen(
                        state = uiState,
                        totalIncome = totalIncome,
                        totalExpense = totalExpense,
                        netBalance = netBalance,
                        onOpenAddTransaction = openAddDialog,
                        onOpenVoiceAssistant = openQuickVoiceDialog,
                        onOpenReceiptScanner = openReceiptDialog,
                        onOpenUpiPay = openUpiDialog,
                        onOpenUpiScanner = openUpiScanDialog,
                        onDeleteTransaction = onDeleteTxWithUndo,
                        onUpdateTransaction = onUpdateTx,
                        onNavigateToActivity = goActivityTab,
                        onNavigateToAnalytics = goAnalyticsTab,
                        onNavigateToProfile = goProfileTab,
                        onNavigateToBudgets = goBudgetsTab,
                        homeWidgetConfigs = homeWidgetConfigs,
                        onToggleHomeWidgetVisibility = viewModel::setHomeWidgetVisibility,
                        onMoveHomeWidget = viewModel::moveHomeWidget,
                        onResetHomeWidgets = viewModel::resetHomeWidgetLayout,
                        currentUserName = viewModel.currentUserName,
                        currentUserAvatarUrl = activeUserAvatarUrl,
                        syncUiState = syncUiState,
                        onSyncNow = onSyncNow,
                        onToggleHideBalance = onToggleHideBalance,
                        pendingDetections = pendingUpiDetections,
                        onReviewPendingDetection = viewModel::showDetectedUpiPayment,
                        onQuickLogPendingDetection = viewModel::logPendingUpiDetection,
                        onDismissPendingDetection = viewModel::dismissPendingUpiDetection,
                        onDismissAllPendingDetections = viewModel::dismissAllPendingUpiDetections,
                        financialContext = financialContext,
                        onSelectFinancialMode = { targetMode ->
                            val switched = viewModel.selectFinancialMode(targetMode)
                            if (!switched && targetMode == com.zenith.app.domain.FinancialMode.FAMILY) {
                                activeFamilySetupTab = com.zenith.app.ui.components.FamilySetupTab.CREATE
                            }
                        },
                        onOpenFamilySetup = { activeFamilySetupTab = com.zenith.app.ui.components.FamilySetupTab.CREATE },
                        onOpenFamilyChat = { showFamilyChatSheet = true },
                        onOpenScanFamilyQr = { showFamilyQuickQrScanner = true },
                        onOpenFamilyInviteQr = {
                            val famId = financialContext.activeFamily?.id
                            quickInviteInfo = famId?.let { viewModel.getCachedFamilyInvitation(it) }
                            quickInviteError = null
                            showFamilyInviteQrDialog = true
                            if (quickInviteInfo == null) {
                                quickInviteLoading = true
                                viewModel.getOrCreateQuickFamilyInvitation { res ->
                                    quickInviteLoading = false
                                    res.onSuccess { quickInviteInfo = it }
                                        .onFailure { quickInviteError = it.message ?: "Unable to generate Family QR." }
                                }
                            }
                        },
                        onOpenFamilyManage = { showFamilyManageSheet = true },
                        canModifyTransaction = viewModel::canEditOrDeleteFamilyTransaction,
                        onUpdateFamilyTransaction = onUpdateFamilyTx,
                        updateAvailableRelease = if (appUpdateState.showHomeBanner) appUpdateState.latestRelease else null,
                        onOpenUpdatePopup = { viewModel.openUpdatePopupFromBanner() },
                        onDismissUpdateBanner = { tag -> viewModel.snoozeUpdatePrompt(tag) },
                        bottomContentPadding = bottomBarClearance
                    )
                    1 -> TransactionsScreen(
                        state = uiState,
                        onSearchQueryChange = onSearchQueryChange,
                        onFilterTypeChange = onFilterTypeChange,
                        onFilterCategoryChange = onFilterCategoryChange,
                        onDeleteTransaction = onDeleteTxWithUndo,
                        onUpdateTransaction = onUpdateTx,
                        onOpenAddTransaction = openAddDialog,
                        onOpenVoiceAssistant = openVoiceDialog,
                        canModifyTransaction = viewModel::canEditOrDeleteFamilyTransaction,
                        onUpdateFamilyTransaction = onUpdateFamilyTx,
                        onSelectMemberFilter = onSelectMemberFilter,
                        onSelectLabelFilter = onSelectLabelFilter,
                        bottomContentPadding = bottomBarClearance
                    )
                    2 -> BudgetsAndGoalsScreen(
                        state = uiState,
                        onSaveBudget = { cat, limit, periodType, customName, budgetId ->
                            viewModel.saveBudget(
                                categoryName = cat,
                                limit = limit,
                                periodType = periodType,
                                customPeriodName = customName,
                                budgetId = budgetId
                            )
                        },
                        onDeleteBudget = { budget -> viewModel.deleteBudget(budget) },
                        onSaveSavingsGoal = { goal ->
                            viewModel.saveSavingsGoalEntity(goal)
                        },
                        onDeleteSavingsGoal = { goal -> viewModel.deleteSavingsGoal(goal) },
                        onDepositToGoal = { goal, amount -> viewModel.updateGoalDeposit(goal, amount) },
                        onSaveAutoPayReminder = { title, amount, category, paymentMethod, frequency, dueDayOfMonth, nextDueDateMillis, isAutoDebit, reminderDaysBefore, notes, reminderId ->
                            viewModel.saveAutoPayReminder(
                                title, amount, category, paymentMethod, frequency, dueDayOfMonth, nextDueDateMillis, isAutoDebit, reminderDaysBefore, notes, reminderId
                            )
                        },
                        onDeleteAutoPayReminder = { reminder -> viewModel.deleteAutoPayReminder(reminder) },
                        onTogglePauseAutoPayReminder = { reminder -> viewModel.togglePauseAutoPayReminder(reminder) },
                        onMarkAutoPayPaid = { reminder -> viewModel.markAutoPayPaidAndLogTransaction(reminder) },
                        recurringSuggestions = recurringSuggestions,
                        onAddRecurringSuggestion = { suggestion ->
                            viewModel.acceptRecurringSuggestion(suggestion)
                            android.widget.Toast.makeText(context, "Added ${suggestion.title} to Auto-Pay reminders", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        onDismissRecurringSuggestion = { suggestion -> viewModel.dismissRecurringSuggestion(suggestion) },
                        onOpenFamilyChat = { showFamilyChatSheet = true },
                        bottomContentPadding = bottomBarClearance
                    )
                    3 -> AnalyticsScreen(
                        state = uiState,
                        totalIncome = totalIncome,
                        totalExpense = totalExpense,
                        onGenerateAiAdvice = { inc, exp, cat -> viewModel.generateAiCoachAdvice(inc, exp, cat) },
                        bottomContentPadding = bottomBarClearance
                    )
                    4 -> ProfileScreen(
                        state = uiState,
                        viewModel = viewModel,
                        onCurrencySelect = { curr -> viewModel.setCurrency(curr) },
                        onDeleteScannedItem = { item -> viewModel.deleteScannedItem(item) },
                        onNavigateToActivity = { viewModel.setTab(1) },
                        onOpenCreateFamily = {
                            prefilledInviteCode = ""
                            activeFamilySetupTab = com.zenith.app.ui.components.FamilySetupTab.CREATE
                        },
                        onOpenJoinFamily = {
                            prefilledInviteCode = ""
                            activeFamilySetupTab = com.zenith.app.ui.components.FamilySetupTab.JOIN
                        },
                        onOpenScanFamilyQr = { showFamilyQuickQrScanner = true },
                        onOpenFamilyManage = { showFamilyManageSheet = true },
                        onOpenFamilyChat = { showFamilyChatSheet = true },
                        onOpenFamilyInviteQr = {
                            val famId = financialContext.activeFamily?.id
                            quickInviteInfo = famId?.let { viewModel.getCachedFamilyInvitation(it) }
                            quickInviteError = null
                            showFamilyInviteQrDialog = true
                            if (quickInviteInfo == null) {
                                quickInviteLoading = true
                                viewModel.getOrCreateQuickFamilyInvitation { res ->
                                    quickInviteLoading = false
                                    res.onSuccess { quickInviteInfo = it }
                                        .onFailure { quickInviteError = it.message ?: "Unable to generate Family QR." }
                                }
                            }
                        },
                        bottomContentPadding = bottomBarClearance
                    )
                    }
                }
            }
        }
        }

        if (!showFamilyChatSheet) {
            ZenithFloatingNavigationBar(
                selectedTab = uiState.selectedTab,
                onTabSelected = onSelectTab,
                onVoiceClick = openVoiceDialog,
                showProfileBadge = appUpdateState.hasUnseenBadge,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        liveSelectedTransactionForDetail?.let { tx ->
            TransactionDetailModal(
                transaction = tx,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { liveSelectedTransactionForDetail = null },
                onDelete = { toDel ->
                    onDeleteTxWithUndo(toDel)
                    liveSelectedTransactionForDetail = null
                },
                onUpdate = onUpdateTx,
                availableCategories = uiState.categories
            )
        }

        activeFamilySetupTab?.let { startTab ->
            com.zenith.app.ui.components.FamilySetupModal(
                initialTab = startTab,
                initialInviteInput = prefilledInviteCode,
                currencySymbol = uiState.currencySymbol,
                currentUserName = viewModel.currentUserName,
                isAuthenticated = isAuthenticated,
                onCreateFamily = { name, emoji, budget, idempotencyKey, onComplete ->
                    viewModel.createFamilyAtomic(name, emoji, budget, idempotencyKey) { res ->
                        if (res.isSuccess) {
                            viewModel.setTab(0)
                        }
                        onComplete(res)
                    }
                },
                onJoinFamily = { codeOrLink, displayName, emoji, onComplete ->
                    viewModel.acceptFamilyInvitation(codeOrLink, displayName, emoji) { res ->
                        if (res.isSuccess) {
                            viewModel.setTab(0)
                        }
                        onComplete(res)
                    }
                },
                onDismiss = {
                    activeFamilySetupTab = null
                    prefilledInviteCode = ""
                },
                onCreateFamilyWithCustomProfile = { name, emoji, budget, idempotencyKey, familyLabel, creatorName, creatorEmoji, creatorLabel, onComplete ->
                    viewModel.createFamilyAtomic(
                        name = name,
                        avatarEmoji = emoji,
                        monthlyBudgetLimit = budget,
                        idempotencyKey = idempotencyKey,
                        familyLabel = familyLabel,
                        creatorName = creatorName,
                        creatorEmoji = creatorEmoji,
                        creatorLabel = creatorLabel
                    ) { res ->
                        if (res.isSuccess) {
                            viewModel.setTab(0)
                        }
                        onComplete(res)
                    }
                },
                onJoinFamilyWithLabel = { codeOrLink, displayName, emoji, memberLabel, onComplete ->
                    viewModel.acceptFamilyInvitation(
                        codeOrLink = codeOrLink,
                        displayName = displayName,
                        avatarEmoji = emoji,
                        memberLabel = memberLabel
                    ) { res ->
                        if (res.isSuccess) {
                            viewModel.setTab(0)
                        }
                        onComplete(res)
                    }
                }
            )
        }

        if (showFamilyManageSheet) {
            com.zenith.app.ui.components.FamilyManageSheet(
                financialContext = financialContext,
                onGenerateInvite = { email, role, onComplete ->
                    viewModel.generateFamilyInvitation(email, role, onComplete)
                },
                onUpdateMemberRole = { uid, role, onComplete ->
                    viewModel.updateFamilyMemberRole(uid, role, onComplete)
                },
                onRemoveMember = { uid, onComplete ->
                    viewModel.removeFamilyMember(uid, onComplete)
                },
                onTransferOwnership = { uid, onComplete ->
                    viewModel.transferFamilyOwnership(uid, onComplete)
                },
                onLeaveFamily = { onComplete ->
                    viewModel.leaveCurrentFamily(onComplete)
                },
                onCloseFamily = { onComplete ->
                    viewModel.closeCurrentFamily(onComplete)
                },
                onDisableFamilyFeature = { viewModel.setFamilyFeatureEnabled(false) },
                onDismiss = { showFamilyManageSheet = false },
                onUpdateFamilyProfile = { name, emoji, famLabel, onComplete ->
                    viewModel.updateFamilyProfile(name, emoji, famLabel, onComplete)
                },
                onUpdateMemberProfile = { targetUid, displayName, memLabel, memEmoji, onComplete ->
                    viewModel.updateFamilyMemberProfile(targetUid, displayName, memLabel, memEmoji, onComplete)
                },
                initialInvite = financialContext.activeFamily?.id?.let { viewModel.getCachedFamilyInvitation(it) }
            )
        }

        if (showFamilyQuickQrScanner) {
            com.zenith.app.ui.components.FamilyInviteQrScannerDialog(
                onInviteScanned = { invite ->
                    showFamilyQuickQrScanner = false
                    prefilledInviteCode = invite
                    activeFamilySetupTab = com.zenith.app.ui.components.FamilySetupTab.JOIN
                },
                onDismiss = { showFamilyQuickQrScanner = false }
            )
        }

        if (showFamilyInviteQrDialog && financialContext.activeFamily != null) {
            com.zenith.app.ui.components.FamilyInviteQrShareDialog(
                family = financialContext.activeFamily!!,
                invite = quickInviteInfo,
                isLoading = quickInviteLoading,
                errorMessage = quickInviteError,
                onGenerateNew = {
                    quickInviteLoading = true
                    quickInviteError = null
                    viewModel.generateFamilyInvitation("", com.zenith.app.domain.FamilyRole.MEMBER) { res ->
                        quickInviteLoading = false
                        res.onSuccess { quickInviteInfo = it }
                            .onFailure { quickInviteError = it.message ?: "Unable to generate Family QR." }
                    }
                },
                onDismiss = { showFamilyInviteQrDialog = false }
            )
        }

        AnimatedVisibility(
            visible = showFamilyChatSheet && financialContext.activeFamily != null,
            enter = slideInVertically(tween(ZenithTheme.motionSpec.durationMs(240))) { it / 5 } +
                fadeIn(tween(ZenithTheme.motionSpec.durationMs(220))),
            exit = slideOutVertically(tween(ZenithTheme.motionSpec.durationMs(190))) { it / 6 } +
                fadeOut(tween(ZenithTheme.motionSpec.durationMs(170)))
        ) {
            financialContext.activeFamily?.let { activeFamily ->
                androidx.activity.compose.BackHandler {
                    selectedChatSharedTransaction = null
                    showFamilyChatSheet = false
                }
                com.zenith.app.ui.components.FamilyChatContent(
                    family = activeFamily,
                    members = financialContext.activeMembers,
                    messages = uiState.familyMessages,
                    familyTransactions = uiState.allTransactions,
                    txAttributionByServerId = uiState.txAttributionByServerId,
                    currentUserId = viewModel.currentUserId,
                    currentUserRole = financialContext.membershipRole,
                    currencySymbol = uiState.currencySymbol,
                    isRealtimeConnected = uiState.isFamilyRealtimeConnected,
                    onSendMessage = { body, replyId, txId ->
                        viewModel.sendFamilyChatMessage(
                            body = body,
                            replyToMessageId = replyId,
                            relatedTransactionId = txId
                        )
                    },
                    onDeleteMessage = { msg -> viewModel.deleteFamilyChatMessage(msg) },
                    onOpenManageFamily = {
                        showFamilyChatSheet = false
                        showFamilyManageSheet = true
                    },
                    onDismiss = {
                        selectedChatSharedTransaction = null
                        showFamilyChatSheet = false
                    },
                    onViewSharedTransaction = { sharedTx ->
                        selectedChatSharedTransaction = sharedTx
                    }
                )
            }
        }

        selectedChatSharedTransaction?.let { chatTx ->
            val attr = chatTx.serverId?.let { uiState.txAttributionByServerId[it] }
            TransactionDetailModal(
                transaction = chatTx,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { selectedChatSharedTransaction = null },
                onDelete = { tx ->
                    viewModel.deleteTransactionWithReceipt(tx)
                    viewModel.commitDeletedTransaction(tx)
                    selectedChatSharedTransaction = null
                },
                onUpdate = { updated ->
                    viewModel.updateTransaction(updated)
                    selectedChatSharedTransaction = null
                },
                familyAttribution = attr,
                canModify = viewModel.canEditOrDeleteFamilyTransaction(chatTx),
                familyMembers = if (financialContext.isFamilyModeActive) financialContext.activeMembers else emptyList(),
                availableCategories = uiState.categories,
                onUpdateWithPaidBy = { updated, paidById ->
                    viewModel.updateTransaction(updated, paidById)
                    selectedChatSharedTransaction = null
                }
            )
        }

        if (showAddDialog) {
            AddTransactionDialog(
                categories = uiState.categories,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { showAddDialog = false },
                onAdd = { title, amount, type, category, dateMillis, note, paymentMethod ->
                    viewModel.addTransaction(
                        title = title,
                        amount = amount,
                        type = type,
                        category = category,
                        paymentMethod = paymentMethod,
                        note = note,
                        dateMillis = dateMillis
                    )
                    showAddDialog = false
                },
                familyMembers = if (financialContext.isFamilyModeActive) financialContext.activeMembers else emptyList(),
                currentUserId = viewModel.currentUserId,
                isFamilyMode = financialContext.isFamilyModeActive,
                onAddWithPaidBy = { title, amount, type, category, dateMillis, note, paymentMethod, paidById ->
                    viewModel.addTransaction(
                        title = title,
                        amount = amount,
                        type = type,
                        category = category,
                        paymentMethod = paymentMethod,
                        note = note,
                        dateMillis = dateMillis,
                        paidByUserId = paidById
                    )
                    showAddDialog = false
                },
                onAddWithLabel = { title, amount, type, category, dateMillis, note, paymentMethod, paidById, customLabel ->
                    viewModel.addTransaction(
                        title = title,
                        amount = amount,
                        type = type,
                        category = category,
                        paymentMethod = paymentMethod,
                        note = note,
                        dateMillis = dateMillis,
                        paidByUserId = paidById,
                        customLabel = customLabel
                    )
                    showAddDialog = false
                },
                onAddCustomCategory = if (!financialContext.isFamilyModeActive || financialContext.membershipRole?.canAdmin() == true) {
                    { name, colorHex -> viewModel.addCategory(name, colorHex) }
                } else {
                    null
                },
                defaultPaymentMethod = uiState.defaultPaymentMethod
            )
        }

        if (uiState.isUpiDialogShowing) {
            UPIPaySheet(
                currencySymbol = uiState.currencySymbol,
                onDismiss = { viewModel.closeUpiDialog() },
                onOpenScanQr = {
                    viewModel.closeUpiDialog()
                    viewModel.openUpiScanDialog()
                },
                onSaveTransaction = { title, amount, category, upiId, upiTransactionId ->
                    viewModel.addUpiTransaction(
                        title = title,
                        amount = amount,
                        category = category,
                        upiId = upiId,
                        upiTransactionId = upiTransactionId,
                        scopeToFamily = financialContext.isFamilyModeActive
                    )
                    viewModel.closeUpiDialog()
                }
            )
        }

        if (uiState.isUpiScanDialogShowing) {
            UpiQrScanModal(
                currencySymbol = uiState.currencySymbol,
                onDismiss = { viewModel.closeUpiScanDialog() },
                availableCategories = uiState.categories.map { it.name },
                onOpenScanReceipt = {
                    viewModel.closeUpiScanDialog()
                    viewModel.openReceiptDialog()
                },
                onSaveTransaction = { title, amount, category, upiId, upiTransactionId ->
                    viewModel.addUpiTransaction(
                        title = title,
                        amount = amount,
                        category = category,
                        upiId = upiId,
                        upiTransactionId = upiTransactionId,
                        scopeToFamily = financialContext.isFamilyModeActive
                    )
                    viewModel.closeUpiScanDialog()
                }
            )
        }

        uiState.detectedUpiPayment?.let { detectedPayment ->
            UpiPaymentDetectedModal(
                payment = detectedPayment,
                currencySymbol = uiState.currencySymbol,
                availableCategories = uiState.categories.map { it.name },
                onDismiss = { viewModel.dismissDetectedUpiPayment(keepPendingForLater = true) },
                onConfirmSave = { title, amount, category, upiId, upiTransactionId ->
                    viewModel.confirmDetectedUpiPayment(
                        title = title,
                        amount = amount,
                        category = category,
                        upiId = upiId,
                        upiTransactionId = upiTransactionId,
                        scopeToFamily = financialContext.isFamilyModeActive
                    )
                }
            )
        }

        ZenithLiveMiniPill(
            visible = isLiveVoiceShowing && isLiveVoiceMinimized,
            state = liveVoiceState,
            onExpand = viewModel::expandLiveVoiceOverlay,
            onToggleMute = viewModel::toggleLiveVoiceMute,
            onEnd = viewModel::closeLiveVoiceOverlay,
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = isLiveVoiceShowing && !isLiveVoiceMinimized,
            enter = if (liveReducedMotion) {
                fadeIn(tween(1))
            } else {
                slideInVertically(spring(dampingRatio = 0.86f, stiffness = 360f)) { it / 4 } +
                    scaleIn(tween(260), initialScale = 0.94f) +
                    fadeIn(tween(200))
            },
            exit = if (liveReducedMotion) {
                fadeOut(tween(1))
            } else {
                fadeOut(tween(180)) +
                    slideOutVertically(tween(220, easing = FastOutLinearInEasing)) { it / 6 }
            }
        ) {
            ZenithLiveAssistantScreen(
                state = liveVoiceState,
                isFamilyMode = financialContext.isFamilyModeActive,
                showCaptions = liveShowCaptions,
                onToggleCaptions = viewModel::toggleLiveCaptions,
                onSelectVoice = viewModel::setLiveVoiceOption,
                onStartSession = { viewModel.startLiveVoiceSession(forceRestart = false) },
                onRetrySession = { viewModel.startLiveVoiceSession(forceRestart = true) },
                onToggleMute = viewModel::toggleLiveVoiceMute,
                onSendText = viewModel::sendLiveVoiceText,
                onConfirmCard = viewModel::confirmLiveVoiceCard,
                onUndoLoggedCard = viewModel::undoLiveVoiceCard,
                onUndoSettingCard = viewModel::undoLiveSettingCard,
                onOpenTransaction = { txId ->
                    val found = uiState.allTransactions.firstOrNull { it.id == txId && !it.isDeleted }
                    if (found != null) {
                        viewModel.minimizeLiveVoiceOverlay()
                        liveSelectedTransactionForDetail = found
                    }
                },
                onMinimize = viewModel::minimizeLiveVoiceOverlay,
                onDismissCard = viewModel::dismissLiveVoiceCard,
                onOpenApiKeySettings = {
                    viewModel.minimizeLiveVoiceOverlay()
                    viewModel.openApiKeyDialog(fromVoiceButton = true)
                },
                onSwitchToOffline = viewModel::switchLiveToOfflineVoice,
                onDismiss = viewModel::closeLiveVoiceOverlay
            )
        }

        if (showApiKeyDialog) {
            GeminiApiKeyDialog(
                maskedSavedKey = maskedUserGeminiKey,
                launchedFromVoiceButton = apiKeyDialogFromVoice,
                onKeySaved = viewModel::saveUserGeminiKey,
                onKeyRemoved = viewModel::clearUserGeminiKey,
                onContinueOffline = { viewModel.switchLiveToOfflineVoice() },
                onDismiss = viewModel::closeApiKeyDialog
            )
        }

        if (uiState.isVoiceDialogShowing) {
            VoiceAiModal(
                isProcessing = uiState.isVoiceProcessing,
                parsedExpense = uiState.parsedVoiceExpense,
                voiceChatMessages = uiState.voiceChatMessages,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { viewModel.closeVoiceDialog() },
                onProcessPrompt = { prompt -> viewModel.processVoicePrompt(prompt) },
                onProcessAudio = { audioBase64 -> viewModel.processAudioPrompt(audioBase64) },
                onResetParsedExpense = { viewModel.resetVoiceParsed() },
                onUserStartedEditing = { viewModel.markVoiceEditingStarted() },
                onConfirmSave = { title, amount, category, paymentMethod ->
                    viewModel.confirmVoiceExpenseWithEdits(title, amount, TransactionType.EXPENSE, category, paymentMethod)
                },
                onConfirmSaveWithType = { title, amount, type, category, paymentMethod ->
                    viewModel.confirmVoiceExpenseWithEdits(title, amount, type, category, paymentMethod)
                },
                onClearHistory = {
                    viewModel.clearVoiceAssistantHistory()
                },
                onOpenManualAdd = {
                    viewModel.closeVoiceDialog()
                    showAddDialog = true
                }
            )
        }

        if (uiState.isReceiptDialogShowing) {
            ReceiptScanModal(
                isProcessing = uiState.isReceiptProcessing,
                parsedReceipt = uiState.parsedReceipt,
                currencySymbol = uiState.currencySymbol,
                onDismiss = { viewModel.closeReceiptDialog() },
                onProcessReceipt = { text -> viewModel.processReceiptText(text) },
                onProcessReceiptImage = { imageBase64, ocrText -> viewModel.processReceiptImage(imageBase64, ocrText) },
                onConfirmSave = { viewModel.confirmReceiptExpense() },
                onSaveReceiptDetails = { merchant, amount, category, paymentMethod, dateStr, timeStr, receiptNumber, subtotal, discount, tax, items, imageUri, rawText ->
                    viewModel.saveReceiptExpense(
                        merchant, amount, category, paymentMethod, dateStr, timeStr, receiptNumber, subtotal, discount, tax, items, imageUri, rawText
                    )
                },
                onBarcodeScanned = { barcode -> viewModel.openScannedBarcodeSheet(barcode) },
                defaultPaymentMethod = uiState.defaultPaymentMethod,
                onOpenManualAdd = {
                    viewModel.closeReceiptDialog()
                    showAddDialog = true
                }
            )
        }

        if (uiState.isScannedBarcodeSheetShowing) {
            ScannedItemsTrackerSheet(
                scannedItems = uiState.scannedItems,
                allTransactions = uiState.allTransactions,
                currencySymbol = uiState.currencySymbol,
                preselectedBarcode = uiState.scannedBarcodeValue,
                onAddScannedItem = { barcode, productName ->
                    viewModel.addScannedItem(barcode, productName)
                },
                onDeleteScannedItem = { item ->
                    viewModel.deleteScannedItem(item)
                },
                onLogQuickExpense = { title, amount, barcode ->
                    viewModel.addTransaction(
                        title = title,
                        amount = amount,
                        type = TransactionType.EXPENSE,
                        category = "Shopping",
                        paymentMethod = uiState.defaultPaymentMethod,
                        note = "Barcode $barcode"
                    )
                },
                onDismiss = { viewModel.closeScannedBarcodeSheet() }
            )
        }

        if (appUpdateState.showHomePopup && appUpdateState.latestRelease != null && !showUpdateModal) {
            UpdateAvailablePopup(
                state = appUpdateState,
                release = appUpdateState.latestRelease!!,
                onUpdateNow = { viewModel.downloadAndInstallUpdate() },
                onInstallDownloaded = { viewModel.installDownloadedUpdate() },
                onGrantInstallPermission = {
                    com.zenith.app.data.update.AppUpdateService.openUnknownAppSourcesSettings(context)
                },
                onLater = { tag -> viewModel.snoozeUpdatePrompt(tag) },
                onSkipVersion = { tag -> viewModel.skipUpdateVersion(tag) },
                onOpenFullChangelog = { viewModel.openFullChangelogFromPopup() },
                onDismiss = { viewModel.dismissHomeUpdatePopup() }
            )
        }

        if (showUpdateModal) {
            InAppUpdateAndChangelogModal(
                state = appUpdateState,
                onCheckNow = { viewModel.checkForAppUpdates(force = true) },
                onDownloadAndInstall = { viewModel.downloadAndInstallUpdate() },
                onInstallDownloaded = { viewModel.installDownloadedUpdate() },
                onGrantInstallPermission = {
                    com.zenith.app.data.update.AppUpdateService.openUnknownAppSourcesSettings(context)
                },
                onSkipVersion = { tag -> viewModel.skipUpdateVersion(tag) },
                onDismiss = { viewModel.dismissUpdateModal() }
            )
        }
    }
}
