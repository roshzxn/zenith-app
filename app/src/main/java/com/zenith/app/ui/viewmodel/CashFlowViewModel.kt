package com.zenith.app.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.ai.GeminiApiKeyStore
import com.zenith.app.data.ai.ParsedReceipt
import com.zenith.app.data.ai.ParsedVoiceExpense
import com.zenith.app.data.ai.VoiceAssistantIntent
import com.zenith.app.data.ai.VoiceAssistantResponse
import com.zenith.app.data.ai.live.GeminiLiveTokenProvider
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.ai.live.LiveVoiceCoordinator
import com.zenith.app.data.ai.live.LiveVoiceOption
import com.zenith.app.data.ai.live.LiveVoiceUiState
import com.zenith.app.data.ai.live.ZenithLiveToolHost
import com.zenith.app.data.database.CashFlowDatabase
import com.zenith.app.data.models.*
import com.zenith.app.data.network.ActiveFamilyBundle
import com.zenith.app.data.network.AuthResult
import com.zenith.app.data.network.FamilyRealtimeBroadcastPayload
import com.zenith.app.data.network.FamilyRealtimeEvents
import com.zenith.app.data.network.FamilyRealtimeManager
import com.zenith.app.data.network.FamilySupabaseClient
import com.zenith.app.data.network.SupabaseClientConfig
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import com.zenith.app.data.repository.CashFlowRepository
import com.zenith.app.data.repository.FamilyRepository
import com.zenith.app.data.repository.FamilyTxAttribution
import com.zenith.app.data.repository.ScopedMappers
import com.zenith.app.data.notifications.ReminderAlertEngine
import com.zenith.app.data.update.AppUpdateService
import com.zenith.app.data.update.AppUpdateUiState
import com.zenith.app.data.update.UpdateNotificationManager
import com.zenith.app.data.update.UpdateNotificationPolicy
import com.zenith.app.data.upi.ExtractedUpiPayment
import com.zenith.app.data.upi.MerchantCategoryRules
import com.zenith.app.data.upi.NotificationAppPolicyStore
import com.zenith.app.data.upi.PendingUpiDetectionStore
import com.zenith.app.data.upi.RecurringPatternDetector
import com.zenith.app.data.upi.RecurringSuggestion
import com.zenith.app.data.upi.UpiNotificationListenerService
import com.zenith.app.data.upi.UpiPaymentBus
import com.zenith.app.data.upi.UpiService
import com.zenith.app.data.util.CategoryIconHelper
import com.zenith.app.data.util.NumberFormatStyle
import com.zenith.app.domain.FamilyInfo
import com.zenith.app.domain.FamilyInvitationInfo
import com.zenith.app.domain.FamilyMemberInfo
import com.zenith.app.domain.FamilyMembershipStatus
import com.zenith.app.domain.FamilyRole
import com.zenith.app.domain.FinancialContext
import com.zenith.app.domain.FinancialMode
import com.zenith.app.ui.components.HomeWidgetConfigItem
import com.zenith.app.ui.components.HomeWidgetPrefsStore
import com.zenith.app.ui.components.HomeWidgetType
import com.zenith.app.ui.theme.ZenithAccentPreset
import com.zenith.app.ui.theme.ZenithCardDensity
import com.zenith.app.ui.theme.ZenithFontPreset
import com.zenith.app.ui.theme.ZenithMotionSpec
import com.zenith.app.widget.ZenithWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.*

enum class MessageSender {
    USER,
    ASSISTANT
}

data class VoiceChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val parsedExpense: ParsedVoiceExpense? = null,
    val isActionCompleted: Boolean = false,
    val intent: VoiceAssistantIntent = VoiceAssistantIntent.LOG_TRANSACTION
)

sealed interface SyncUiState {
    object Idle : SyncUiState
    object Syncing : SyncUiState
    data class Success(val lastSyncedTimeMillis: Long) : SyncUiState
    data class Error(val message: String) : SyncUiState
}

@Immutable
data class CashFlowUiState(
    val transactions: List<TransactionEntity> = emptyList(),
    val allTransactions: List<TransactionEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val scannedItems: List<ScannedItemEntity> = emptyList(),
    val currencySymbol: String = "₹",
    val searchQuery: String = "",
    val selectedFilterType: TransactionType? = null,
    val selectedFilterCategory: String? = null,
    val isVoiceDialogShowing: Boolean = false,
    val isVoiceProcessing: Boolean = false,
    val parsedVoiceExpense: ParsedVoiceExpense? = null,
    val voiceChatMessages: List<VoiceChatMessage> = emptyList(),
    val latestAssistantResponse: VoiceAssistantResponse? = null,
    val isUpiDialogShowing: Boolean = false,
    val isUpiScanDialogShowing: Boolean = false,
    val isReceiptDialogShowing: Boolean = false,
    val isReceiptProcessing: Boolean = false,
    val parsedReceipt: ParsedReceipt? = null,
    val aiCoachAdvice: String? = null,
    val isAiCoachLoading: Boolean = false,
    val selectedTab: Int = 0,
    val scannedBarcodeValue: String? = null,
    val isScannedBarcodeSheetShowing: Boolean = false,
    val hasCompletedOnboarding: Boolean = true,
    val defaultPaymentMethod: String = "UPI",
    val defaultTransactionType: TransactionType = TransactionType.EXPENSE,
    val budgetAlertThresholdPct: Int = 85,
    val isHapticEnabled: Boolean = true,
    val isNotificationEnabled: Boolean = true,
    val detectedUpiPayment: ExtractedUpiPayment? = null,
    val isBalanceHidden: Boolean = false,
    val autoPayReminders: List<AutoPayReminderEntity> = emptyList(),
    val activeMode: FinancialMode = FinancialMode.PERSONAL,
    val activeFamily: FamilyInfo? = null,
    val activeFamilyMembers: List<FamilyMemberInfo> = emptyList(),
    val activeFamilyRole: FamilyRole? = null,
    val txAttributionByServerId: Map<String, FamilyTxAttribution> = emptyMap(),
    val familyMessages: List<FamilyMessageEntity> = emptyList(),
    val selectedFilterMemberId: String? = null,
    val selectedFilterLabel: String? = null,
    val isFamilyRealtimeConnected: Boolean = false
)

class CashFlowViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: CashFlowRepository
    private val familyRepository: FamilyRepository
    private val familyRealtimeManager = FamilyRealtimeManager()

    private val prefs = application.getSharedPreferences("zenith_prefs", android.content.Context.MODE_PRIVATE)

    private val _searchQuery = MutableStateFlow("")
    private val _filterType = MutableStateFlow<TransactionType?>(null)
    private val _filterCategory = MutableStateFlow<String?>(null)
    private val _filterMemberId = MutableStateFlow<String?>(null)
    private val _filterLabel = MutableStateFlow<String?>(null)
    private val _currencySymbol = MutableStateFlow(prefs.getString("currency_symbol", "₹") ?: "₹")
    private val _defaultStartTab = MutableStateFlow(prefs.getInt("default_start_tab", 0).coerceIn(0, 3))
    val defaultStartTab: StateFlow<Int> = _defaultStartTab.asStateFlow()
    private val _selectedTab = MutableStateFlow(prefs.getInt("default_start_tab", 0).coerceIn(0, 3))

    private val _voiceDialogShowing = MutableStateFlow(false)
    private val _isLiveVoiceModeShowing = MutableStateFlow(false)
    val isLiveVoiceModeShowing: StateFlow<Boolean> = _isLiveVoiceModeShowing.asStateFlow()
    private val _isLiveVoiceMinimized = MutableStateFlow(false)
    val isLiveVoiceMinimized: StateFlow<Boolean> = _isLiveVoiceMinimized.asStateFlow()
    private val _pendingProfileModal = MutableStateFlow<String?>(null)
    val pendingProfileModal: StateFlow<String?> = _pendingProfileModal.asStateFlow()
    private val _exitAppEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val exitAppEvents: SharedFlow<Unit> = _exitAppEvents.asSharedFlow()
    private val _liveVoiceName = MutableStateFlow(
        LiveVoiceOption.fromName(prefs.getString("live_voice_name", LiveVoiceOption.ZEPHYR.name))
    )
    val liveVoiceName: StateFlow<LiveVoiceOption> = _liveVoiceName.asStateFlow()
    private val _liveShowCaptions = MutableStateFlow(prefs.getBoolean("live_show_captions", true))
    val liveShowCaptions: StateFlow<Boolean> = _liveShowCaptions.asStateFlow()
    private val _liveConfirmThreshold = MutableStateFlow(
        prefs.getFloat("live_confirm_threshold", 2000f).toDouble()
    )
    val liveConfirmThreshold: StateFlow<Double> = _liveConfirmThreshold.asStateFlow()
    private val _liveAllowDevDirectKey = MutableStateFlow(
        prefs.getBoolean("live_allow_dev_direct_key", com.zenith.app.BuildConfig.DEBUG)
    )
    val liveAllowDevDirectKey: StateFlow<Boolean> = _liveAllowDevDirectKey.asStateFlow()
    private val _liveToolNavigationEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val liveToolNavigationEvents: SharedFlow<String> = _liveToolNavigationEvents.asSharedFlow()
    private val _showApiKeyDialog = MutableStateFlow(false)
    val showApiKeyDialog: StateFlow<Boolean> = _showApiKeyDialog.asStateFlow()
    private val _apiKeyDialogFromVoice = MutableStateFlow(false)
    val apiKeyDialogFromVoice: StateFlow<Boolean> = _apiKeyDialogFromVoice.asStateFlow()
    val hasUserGeminiKey: StateFlow<Boolean> = GeminiApiKeyStore.hasUserKey
    val maskedUserGeminiKey: StateFlow<String?> = GeminiApiKeyStore.maskedUserKey

    private val _voiceProcessing = MutableStateFlow(false)
    private val _parsedVoice = MutableStateFlow<ParsedVoiceExpense?>(null)
    private val _voiceUserEditing = MutableStateFlow(false)
    private val _voiceChatMessages = MutableStateFlow<List<VoiceChatMessage>>(emptyList())
    private val _latestAssistantResponse = MutableStateFlow<VoiceAssistantResponse?>(null)

    private val _upiDialogShowing = MutableStateFlow(false)
    private val _upiScanDialogShowing = MutableStateFlow(false)
    private val _detectedUpiPayment = MutableStateFlow<ExtractedUpiPayment?>(null)

    private val _receiptDialogShowing = MutableStateFlow(false)
    private val _receiptProcessing = MutableStateFlow(false)
    private val _parsedReceipt = MutableStateFlow<ParsedReceipt?>(null)

    private val _aiCoachAdvice = MutableStateFlow<String?>(null)
    private val _aiCoachLoading = MutableStateFlow(false)

    private val _scannedBarcodeValue = MutableStateFlow<String?>(null)
    private val _isScannedBarcodeSheetShowing = MutableStateFlow(false)

    private val syncEngine: com.zenith.app.data.network.SyncEngine
    private val userProfileRepository: com.zenith.app.data.repository.UserProfileRepository
    val authService: com.zenith.app.data.network.AuthService = com.zenith.app.data.network.SupabaseAuthService()

    private val authServiceInitialized = MutableStateFlow(false)
    private val authSessionSyncMutex = Mutex()
    private val _isAppForegrounded = MutableStateFlow(true)
    private var voiceRefineJob: Job? = null

    fun setAppForegrounded(foregrounded: Boolean) {
        _isAppForegrounded.value = foregrounded
    }

    val currentMonthYear: String
        get() {
            val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
            return sdf.format(Date())
        }

    private val _isAuthenticated = MutableStateFlow(prefs.getBoolean("is_authenticated", false))
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private val _activeUserEmail = MutableStateFlow(prefs.getString("user_email", null))
    val activeUserEmail: StateFlow<String?> = _activeUserEmail.asStateFlow()

    private val _activeUserName = MutableStateFlow(prefs.getString("user_name", null))
    val activeUserName: StateFlow<String?> = _activeUserName.asStateFlow()

    private val _activeUserAvatarUrl = MutableStateFlow(prefs.getString("user_avatar_url", null))
    val activeUserAvatarUrl: StateFlow<String?> = _activeUserAvatarUrl.asStateFlow()

    private val _isGuestMode = MutableStateFlow(prefs.getBoolean("is_guest_mode", false))
    val isGuestMode: StateFlow<Boolean> = _isGuestMode.asStateFlow()

    private val _defaultPaymentMethod = MutableStateFlow(prefs.getString("default_payment_method", "UPI") ?: "UPI")
    val defaultPaymentMethod: StateFlow<String> = _defaultPaymentMethod.asStateFlow()

    private val _isDarkMode = MutableStateFlow(prefs.getBoolean("is_dark_mode", true))
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    private val _isOledBlack = MutableStateFlow(prefs.getBoolean("is_oled_black", false))
    val isOledBlack: StateFlow<Boolean> = _isOledBlack.asStateFlow()

    private val _isHapticsEnabled = MutableStateFlow(prefs.getBoolean("is_haptics_enabled", true))
    val isHapticsEnabled: StateFlow<Boolean> = _isHapticsEnabled.asStateFlow()

    private val _isNotificationsEnabled = MutableStateFlow(prefs.getBoolean("is_notifications_enabled", true))
    val isNotificationsEnabled: StateFlow<Boolean> = _isNotificationsEnabled.asStateFlow()

    private val _isAppLockEnabled = MutableStateFlow(prefs.getBoolean("app_lock_enabled", false))
    val isAppLockEnabled: StateFlow<Boolean> = _isAppLockEnabled.asStateFlow()

    private val _accentPreset = MutableStateFlow(
        ZenithAccentPreset.fromName(prefs.getString("accent_preset", ZenithAccentPreset.ZUPPI_LIME.name))
    )
    val accentPreset: StateFlow<ZenithAccentPreset> = _accentPreset.asStateFlow()

    private val _motionSpec = MutableStateFlow(
        ZenithMotionSpec.fromName(prefs.getString("motion_spec", ZenithMotionSpec.FLUID.name))
    )
    val motionSpec: StateFlow<ZenithMotionSpec> = _motionSpec.asStateFlow()

    private val _cardDensity = MutableStateFlow(
        ZenithCardDensity.fromName(prefs.getString("card_density", ZenithCardDensity.COMFORTABLE.name))
    )
    val cardDensity: StateFlow<ZenithCardDensity> = _cardDensity.asStateFlow()

    private val _numberFormatStyle = MutableStateFlow(
        NumberFormatStyle.fromName(prefs.getString("number_format_style", NumberFormatStyle.INTERNATIONAL.name))
    )
    val numberFormatStyle: StateFlow<NumberFormatStyle> = _numberFormatStyle.asStateFlow()

    private val _fontPreset = MutableStateFlow(
        ZenithFontPreset.fromName(prefs.getString("font_preset", ZenithFontPreset.ZENITH_SANS.name))
    )
    val fontPreset: StateFlow<ZenithFontPreset> = _fontPreset.asStateFlow()

    private val _maskBalancesOnLaunch = MutableStateFlow(prefs.getBoolean("mask_balances_on_launch", false))
    val maskBalancesOnLaunch: StateFlow<Boolean> = _maskBalancesOnLaunch.asStateFlow()

    private val _recentsPrivacyEnabled = MutableStateFlow(prefs.getBoolean("recents_privacy_enabled", false))
    val recentsPrivacyEnabled: StateFlow<Boolean> = _recentsPrivacyEnabled.asStateFlow()

    private val _appUpdateState = MutableStateFlow(
        AppUpdateUiState(
            lastCheckedMillis = prefs.getLong("last_update_check_millis", 0L)
        )
    )
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()

    private val _showUpdateModal = MutableStateFlow(false)
    val showUpdateModal: StateFlow<Boolean> = _showUpdateModal.asStateFlow()

    private var updateDownloadJob: Job? = null
    @Volatile
    private var dismissedPopupTagThisSession: String? = null

    private val _budgetAlertThresholdPct = MutableStateFlow(prefs.getInt("budget_alert_threshold_pct", 85).coerceIn(50, 100))
    val budgetAlertThresholdPct: StateFlow<Int> = _budgetAlertThresholdPct.asStateFlow()

    private val _defaultUpiAppPackage = MutableStateFlow(UpiService.getDefaultUpiAppPackage(application))
    val defaultUpiAppPackage: StateFlow<String?> = _defaultUpiAppPackage.asStateFlow()

    private val _isBalanceHidden = MutableStateFlow(
        prefs.getBoolean("is_balance_hidden", false) || prefs.getBoolean("mask_balances_on_launch", false)
    )
    val isBalanceHidden: StateFlow<Boolean> = _isBalanceHidden.asStateFlow()

    fun toggleBalanceHidden() {
        val newVal = !_isBalanceHidden.value
        _isBalanceHidden.value = newVal
        prefs.edit().putBoolean("is_balance_hidden", newVal).apply()
    }

    private val _isUpiAutoDetectionEnabled = MutableStateFlow(
        UpiNotificationListenerService.isAutoDetectionEnabled(application)
    )
    val isUpiAutoDetectionEnabled: StateFlow<Boolean> = _isUpiAutoDetectionEnabled.asStateFlow()

    private val _isUpiInstantAutoSaveEnabled = MutableStateFlow(
        UpiNotificationListenerService.isInstantAutoSaveEnabled(application)
    )
    val isUpiInstantAutoSaveEnabled: StateFlow<Boolean> = _isUpiInstantAutoSaveEnabled.asStateFlow()

    val pendingUpiDetections: StateFlow<List<ExtractedUpiPayment>> = PendingUpiDetectionStore.pendingDetections

    private val _homeWidgetConfigs = MutableStateFlow(HomeWidgetPrefsStore.load(application))
    val homeWidgetConfigs: StateFlow<List<HomeWidgetConfigItem>> = _homeWidgetConfigs.asStateFlow()

    private val _dismissedRecurringKeys = MutableStateFlow(
        prefs.getStringSet("dismissed_recurring_keys", emptySet())?.toSet() ?: emptySet()
    )

    private val _userSupabaseId = MutableStateFlow(prefs.getString("user_supabase_id", null))
    val userSupabaseId: StateFlow<String?> = _userSupabaseId.asStateFlow()

    private val _syncUiState = MutableStateFlow<SyncUiState>(SyncUiState.Idle)
    val syncUiState: StateFlow<SyncUiState> = _syncUiState.asStateFlow()

    val currentUserId: String
        get() = authService.currentUser.value?.id
            ?: _userSupabaseId.value
            ?: "local_user_1"
    val currentUserName: String
        get() = _activeUserName.value ?: authService.currentUser.value?.email?.substringBefore("@") ?: "You"

    private fun isValidUuidString(uid: String?): Boolean {
        if (uid.isNullOrBlank()) return false
        return runCatching { UUID.fromString(uid) }.isSuccess
    }

    private fun familyEnabledPrefKey(uid: String): String =
        if (isValidUuidString(uid)) "family_mode_enabled_$uid" else "family_mode_enabled_guest"

    private val _financialContext = MutableStateFlow(
        FinancialContext(
            mode = FinancialMode.PERSONAL,
            isFamilyEnabled = prefs.getBoolean(
                familyEnabledPrefKey(_userSupabaseId.value ?: "local_user_1"),
                false
            ),
            currentUserId = _userSupabaseId.value ?: "local_user_1",
            familyMembershipStatus = if (prefs.getBoolean(
                    familyEnabledPrefKey(_userSupabaseId.value ?: "local_user_1"),
                    false
                )
            ) {
                FamilyMembershipStatus.NONE
            } else {
                FamilyMembershipStatus.DISABLED
            }
        )
    )
    val financialContext: StateFlow<FinancialContext> = _financialContext.asStateFlow()

    init {
        val database = CashFlowDatabase.getDatabase(application)
        repository = CashFlowRepository(
            transactionDao = database.transactionDao(),
            categoryDao = database.categoryDao(),
            budgetDao = database.budgetDao(),
            savingsGoalDao = database.savingsGoalDao(),
            scannedItemDao = database.scannedItemDao(),
            receiptDao = database.receiptDao(),
            autoPayReminderDao = database.autoPayReminderDao()
        )
        syncEngine = com.zenith.app.data.network.SyncEngine(
            transactionDao = database.transactionDao(),
            authService = authService,
            budgetDao = database.budgetDao(),
            savingsGoalDao = database.savingsGoalDao(),
            autoPayReminderDao = database.autoPayReminderDao()
        )

        userProfileRepository = com.zenith.app.data.repository.UserProfileRepository(database.userProfileDao())
        familyRepository = FamilyRepository(database.familyDao())

        viewModelScope.launch(Dispatchers.IO) {
            MerchantCategoryRules.init(application)
            NotificationAppPolicyStore.init(application)
            PendingUpiDetectionStore.init(application)
            authService.restoreSession()
            authService.currentUser.collect { user ->
                if (user != null) {
                    bindAuthenticatedUserSession(
                        userId = user.id,
                        email = user.email ?: "",
                        fullName = user.fullName ?: user.email?.substringBefore("@").orEmpty(),
                        isGuest = false,
                        avatarUrl = user.avatarUrl
                    )
                }
            }
        }

        if (SupabaseClientConfig.isConfigured) {
            viewModelScope.launch(Dispatchers.IO) {
                SupabaseClientConfig.supabase.auth.sessionStatus.collect { status ->
                    if (status is SessionStatus.Authenticated) {
                        val user = status.session.user
                        val metaAvatar = user?.userMetadata?.get("avatar_url")?.toString()?.trim('"')?.takeIf { it.startsWith("https://") }
                            ?: user?.userMetadata?.get("picture")?.toString()?.trim('"')?.takeIf { it.startsWith("https://") }
                        if (user != null && !metaAvatar.isNullOrBlank() && _activeUserAvatarUrl.value != metaAvatar) {
                            _activeUserAvatarUrl.value = metaAvatar
                            prefs.edit().putString("user_avatar_url", metaAvatar).apply()
                        }
                        if (user != null && (authService.currentUser.value?.id != user.id || _userSupabaseId.value != user.id || _isGuestMode.value)) {
                            val email = user.email.orEmpty()
                            val metaName = user.userMetadata?.get("full_name")?.toString()?.trim('"')?.takeIf { it.isNotBlank() }
                                ?: user.userMetadata?.get("name")?.toString()?.trim('"')?.takeIf { it.isNotBlank() }
                            val cleanName = metaName ?: email.substringBefore("@").ifBlank { "Zuppi User" }
                            bindAuthenticatedUserSession(
                                userId = user.id,
                                email = email,
                                fullName = cleanName,
                                isGuest = false,
                                avatarUrl = metaAvatar
                            )
                        }
                    }
                }
            }
        }

        // Background cloud synchronization loop (every 15s when authenticated and foregrounded)
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(15000)
                if (!_isAppForegrounded.value) continue
                val uid = authService.currentUser.value?.id ?: _userSupabaseId.value
                if (!uid.isNullOrBlank() && syncEngine.isValidUuid(uid)) {
                    try {
                        syncEngine.syncAll(uid)
                        val ctx = _financialContext.value
                        if (ctx.isFamilyEnabled && !ctx.activeFamilyId.isNullOrBlank() && ctx.familyMembershipStatus == FamilyMembershipStatus.ACTIVE) {
                            syncAndBroadcastFamilyWorkspace(ctx.activeFamilyId, ctx.activeMembers)
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }

        // Listen to real-time background UPI payment detections without duplicating in-app UPI flows
        viewModelScope.launch(Dispatchers.IO) {
            UpiPaymentBus.detectedPayments.collect { payment ->
                if (_upiDialogShowing.value || _upiScanDialogShowing.value) {
                    return@collect
                }
                if (UpiPaymentBus.wasRecentlyRecorded(payment.amount, payment.upiTransactionId)) {
                    return@collect
                }
                val normalizedUtr = payment.upiTransactionId?.trim()?.takeIf { it.isNotBlank() }
                val dupByUtr = normalizedUtr?.let {
                    repository.getTransactionByUtr(it)
                }
                val expectedType = if (payment.isDebit) TransactionType.EXPENSE else TransactionType.INCOME
                val dupNearby = repository.findPotentialDuplicates(
                    amount = payment.amount,
                    type = expectedType,
                    scope = FinanceScope.PERSONAL,
                    startMillis = payment.timestamp - 300_000L,
                    endMillis = payment.timestamp + 300_000L
                ).firstOrNull { candidate ->
                    val candidateUtr = candidate.upiTransactionId?.trim()?.takeIf { it.isNotBlank() }
                    normalizedUtr == null || candidateUtr == null || candidateUtr.equals(normalizedUtr, ignoreCase = true)
                }
                if (dupByUtr == null && dupNearby == null) {
                    _detectedUpiPayment.value = payment
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.commitPendingUndoDeletes()
                repository.deduplicateTransactions()
                if (!android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
                    ReminderAlertEngine.checkAndNotify(getApplication())
                    syncFamilyEnabledPreferenceForUser(currentUserId)
                    val lastCheck = prefs.getLong(UpdateNotificationManager.KEY_LAST_CHECK, 0L)
                    if (System.currentTimeMillis() - lastCheck >= UpdateNotificationPolicy.COLD_START_CHECK_INTERVAL_MS) {
                        checkForAppUpdatesInternal(queueHomePopup = true, force = false)
                    }
                }
            }
        }

        // Bind private Supabase Realtime broadcast channel lifecycle to verified active family
        viewModelScope.launch(Dispatchers.IO) {
            _financialContext.collect { ctx ->
                val famId = ctx.activeFamilyId
                if (ctx.isFamilyEnabled && !famId.isNullOrBlank() &&
                    ctx.familyMembershipStatus == FamilyMembershipStatus.ACTIVE &&
                    SupabaseClientConfig.isConfigured &&
                    isValidUuidString(currentUserId)
                ) {
                    familyRealtimeManager.connectToFamily(
                        familyId = famId,
                        onRemoteEvent = { event ->
                            handleIncomingFamilyBroadcast(event)
                        },
                        onReconcileNeeded = { reconnectedFamilyId ->
                            reconcileFamilyFromCloud(reconnectedFamilyId)
                        }
                    )
                } else {
                    familyRealtimeManager.disconnect()
                }
            }
        }
    }

    private suspend fun handleIncomingFamilyBroadcast(payload: FamilyRealtimeBroadcastPayload) {
        if (payload.actorUserId == currentUserId) return
        when (payload.event) {
            FamilyRealtimeEvents.MEMBER_JOINED,
            FamilyRealtimeEvents.MEMBER_REMOVED -> {
                refreshFamilyMembership()
                reconcileFamilyFromCloud(payload.familyId)
            }
            else -> {
                reconcileFamilyFromCloud(payload.familyId)
            }
        }
    }

    private suspend fun reconcileFamilyFromCloud(familyId: String) {
        val ctx = _financialContext.value
        if (!ctx.isFamilyEnabled || ctx.activeFamilyId != familyId) return
        familyRepository.syncFamilyWorkspace(familyId, ctx.activeMembers)
    }

    private suspend fun syncAndBroadcastFamilyWorkspace(
        familyId: String,
        members: List<FamilyMemberInfo>
    ): Boolean {
        val result = familyRepository.syncFamilyWorkspace(familyId, members)
        if (result.syncedOk) {
            familyRealtimeManager.emitSyncResultBroadcasts(familyId, currentUserId, result)
        }
        return result.syncedOk
    }

    override fun onCleared() {
        liveVoiceCoordinator.destroy()
        familyRealtimeManager.disconnect()
        super.onCleared()
    }

    fun setFamilyFeatureEnabled(enabled: Boolean) {
        val uid = currentUserId
        prefs.edit().putBoolean(familyEnabledPrefKey(uid), enabled).apply()
        if (!enabled) {
            clearScopedTransientState()
            _financialContext.value = _financialContext.value.copy(
                mode = FinancialMode.PERSONAL,
                isFamilyEnabled = false,
                currentUserId = uid,
                familyMembershipStatus = FamilyMembershipStatus.DISABLED,
                membershipError = null
            )
            return
        }

        _financialContext.value = _financialContext.value.copy(
            isFamilyEnabled = true,
            currentUserId = uid,
            familyMembershipStatus = if (syncEngine.isValidUuid(uid) && SupabaseClientConfig.isConfigured) {
                FamilyMembershipStatus.LOADING
            } else {
                FamilyMembershipStatus.NONE
            },
            membershipError = null
        )
        refreshFamilyMembership()
    }

    private fun clearScopedTransientState() {
        _searchQuery.value = ""
        _filterType.value = null
        _filterCategory.value = null
        _filterMemberId.value = null
        _filterLabel.value = null
        _aiCoachAdvice.value = null
    }

    fun selectFinancialMode(targetMode: FinancialMode): Boolean {
        val currentCtx = _financialContext.value
        if (targetMode == FinancialMode.PERSONAL) {
            if (currentCtx.mode != FinancialMode.PERSONAL) {
                clearScopedTransientState()
            }
            _financialContext.value = currentCtx.copy(mode = FinancialMode.PERSONAL)
            return true
        }
        if (!currentCtx.isFamilyEnabled) return false
        if (currentCtx.familyMembershipStatus != FamilyMembershipStatus.ACTIVE || currentCtx.activeFamilyId.isNullOrBlank()) {
            return false
        }
        if (currentCtx.mode != FinancialMode.FAMILY) {
            clearScopedTransientState()
        }
        _financialContext.value = currentCtx.copy(mode = FinancialMode.FAMILY)
        triggerFamilyBackgroundSync()
        return true
    }

    /**
     * Test-only / explicit workspace override for unit testing mode isolation cleanly
     * without requiring live network auth.
     */
    internal fun applyLocalCachedFamilyContextForTest(
        family: FamilyInfo,
        members: List<FamilyMemberInfo>,
        role: FamilyRole,
        enterFamilyMode: Boolean = true
    ) {
        val uid = currentUserId
        prefs.edit().putBoolean(familyEnabledPrefKey(uid), true).apply()
        clearScopedTransientState()
        _financialContext.value = FinancialContext(
            mode = if (enterFamilyMode) FinancialMode.FAMILY else FinancialMode.PERSONAL,
            isFamilyEnabled = true,
            activeFamilyId = family.id,
            activeFamily = family,
            activeMembers = members,
            currentUserId = uid,
            membershipRole = role,
            familyMembershipStatus = FamilyMembershipStatus.ACTIVE,
            membershipError = null
        )
    }

    fun refreshFamilyMembership() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshFamilyMembershipSuspend()
        }
    }

    private suspend fun refreshFamilyMembershipSuspend() {
        val uid = currentUserId
        if (!_financialContext.value.isFamilyEnabled) {
            _financialContext.value = _financialContext.value.copy(
                mode = FinancialMode.PERSONAL,
                currentUserId = uid,
                familyMembershipStatus = FamilyMembershipStatus.DISABLED
            )
            return
        }
        if (!_isAuthenticated.value || _isGuestMode.value || !syncEngine.isValidUuid(uid)) {
            _financialContext.value = _financialContext.value.copy(
                mode = FinancialMode.PERSONAL,
                currentUserId = uid,
                activeFamilyId = null,
                activeFamily = null,
                activeMembers = emptyList(),
                membershipRole = null,
                familyMembershipStatus = FamilyMembershipStatus.NONE,
                membershipError = null
            )
            return
        }

        // Hydrate cached offline membership first if present so offline restarts retain safe cache
        val cachedFamily = familyRepository.getActiveFamilyForUserOnce(uid)
        val cachedMembers = cachedFamily?.let { familyRepository.getActiveMembersOnce(it.id) }.orEmpty()
        val cachedSelf = cachedMembers.firstOrNull { it.userId == uid }
        if (cachedFamily != null && cachedSelf != null) {
            val mappedMembers = cachedMembers.map { m ->
                FamilyMemberInfo(
                    id = m.id,
                    familyId = m.familyId,
                    userId = m.userId,
                    displayName = m.displayName,
                    avatarEmoji = m.avatarEmoji,
                    avatarColor = m.avatarColor,
                    role = FamilyRole.fromString(m.role),
                    status = m.status,
                    memberLabel = m.memberLabel
                )
            }
            _financialContext.value = _financialContext.value.copy(
                currentUserId = uid,
                activeFamilyId = cachedFamily.id,
                activeFamily = FamilyInfo(
                    id = cachedFamily.id,
                    name = cachedFamily.name,
                    avatarEmoji = cachedFamily.avatarEmoji,
                    ownerId = cachedFamily.ownerId.takeIf { it.isNotBlank() },
                    monthlyBudgetLimit = cachedFamily.monthlyBudgetLimit,
                    familyLabel = cachedFamily.familyLabel
                ),
                activeMembers = mappedMembers,
                membershipRole = FamilyRole.fromString(cachedSelf.role),
                familyMembershipStatus = FamilyMembershipStatus.ACTIVE,
                membershipError = null
            )
        } else if (!SupabaseClientConfig.isConfigured) {
            _financialContext.value = _financialContext.value.copy(
                mode = FinancialMode.PERSONAL,
                currentUserId = uid,
                familyMembershipStatus = FamilyMembershipStatus.NONE,
                membershipError = null
            )
            return
        } else {
            _financialContext.value = _financialContext.value.copy(
                currentUserId = uid,
                familyMembershipStatus = FamilyMembershipStatus.LOADING,
                membershipError = null
            )
        }

        if (!SupabaseClientConfig.isConfigured) {
            return
        }

        val result = FamilySupabaseClient.fetchMyActiveFamily()
        result.onSuccess { bundle ->
            if (bundle == null) {
                familyRepository.wipeAllFamilyData()
                clearFamilyMembershipState()
            } else {
                familyRepository.cacheActiveBundle(bundle)
                applyActiveBundle(bundle, enterFamilyMode = _financialContext.value.mode == FinancialMode.FAMILY)
                familyRepository.syncFamilyWorkspace(bundle.family.id, bundle.members)
            }
        }.onFailure { err ->
            if (cachedFamily != null && cachedSelf != null) {
                _financialContext.value = _financialContext.value.copy(
                    membershipError = err.message ?: "Offline mode — showing cached family ledger."
                )
            } else {
                _financialContext.value = _financialContext.value.copy(
                    mode = FinancialMode.PERSONAL,
                    familyMembershipStatus = FamilyMembershipStatus.ERROR,
                    membershipError = err.message ?: "Unable to verify family membership."
                )
            }
        }
    }

    private fun syncFamilyEnabledPreferenceForUser(uid: String) {
        val enabled = prefs.getBoolean(familyEnabledPrefKey(uid), false)
        if (!enabled) {
            _financialContext.value = FinancialContext(
                mode = FinancialMode.PERSONAL,
                isFamilyEnabled = false,
                currentUserId = uid,
                familyMembershipStatus = FamilyMembershipStatus.DISABLED
            )
        } else {
            _financialContext.value = _financialContext.value.copy(
                isFamilyEnabled = true,
                currentUserId = uid
            )
            refreshFamilyMembership()
        }
    }

    private suspend fun syncFamilyEnabledPreferenceAndMembershipSuspend(uid: String) {
        val enabled = prefs.getBoolean(familyEnabledPrefKey(uid), false)
        if (!enabled) {
            _financialContext.value = FinancialContext(
                mode = FinancialMode.PERSONAL,
                isFamilyEnabled = false,
                currentUserId = uid,
                familyMembershipStatus = FamilyMembershipStatus.DISABLED
            )
        } else {
            _financialContext.value = _financialContext.value.copy(
                isFamilyEnabled = true,
                currentUserId = uid
            )
            refreshFamilyMembershipSuspend()
        }
    }

    private val _pendingInviteInput = MutableStateFlow<String?>(null)
    val pendingInviteInput: StateFlow<String?> = _pendingInviteInput.asStateFlow()

    private val familyActionMutex = Mutex()

    fun onFamilyInviteLinkReceived(rawInvite: String) {
        val clean = rawInvite.trim()
        if (clean.isBlank()) return
        if (!_financialContext.value.isFamilyEnabled) {
            setFamilyFeatureEnabled(true)
        }
        _pendingInviteInput.value = clean
    }

    fun consumePendingInviteInput() {
        _pendingInviteInput.value = null
    }

    private fun validateAuthenticatedFamilyActor(): Result<String> {
        val uid = currentUserId
        if (!_isAuthenticated.value || _isGuestMode.value || !isValidUuidString(uid)) {
            return Result.failure(IllegalStateException("Sign in with a verified Zuppi account to continue."))
        }
        return Result.success(uid)
    }

    private fun applyActiveBundle(bundle: ActiveFamilyBundle, enterFamilyMode: Boolean) {
        val uid = currentUserId
        prefs.edit().putBoolean(familyEnabledPrefKey(uid), true).apply()
        _financialContext.value = FinancialContext(
            mode = if (enterFamilyMode) FinancialMode.FAMILY else _financialContext.value.mode,
            isFamilyEnabled = true,
            activeFamilyId = bundle.family.id,
            activeFamily = bundle.family,
            activeMembers = bundle.members,
            currentUserId = uid,
            membershipRole = bundle.membership.role,
            familyMembershipStatus = FamilyMembershipStatus.ACTIVE,
            membershipError = null
        )
    }

    private fun clearFamilyMembershipState() {
        val uid = currentUserId
        _financialContext.value = _financialContext.value.copy(
            mode = FinancialMode.PERSONAL,
            activeFamilyId = null,
            activeFamily = null,
            activeMembers = emptyList(),
            currentUserId = uid,
            membershipRole = null,
            familyMembershipStatus = if (_financialContext.value.isFamilyEnabled) {
                FamilyMembershipStatus.NONE
            } else {
                FamilyMembershipStatus.DISABLED
            },
            membershipError = null
        )
    }

    fun createFamilyAtomic(
        name: String,
        avatarEmoji: String,
        monthlyBudgetLimit: Double,
        idempotencyKey: String,
        familyLabel: String = "",
        creatorName: String = "",
        creatorEmoji: String = "🙂",
        creatorLabel: String = "",
        onComplete: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val res = familyActionMutex.withLock {
                val authCheck = validateAuthenticatedFamilyActor()
                if (authCheck.isFailure) {
                    return@withLock Result.failure<String>(authCheck.exceptionOrNull()!!)
                }
                val cleanName = name.trim()
                if (cleanName.isBlank()) {
                    return@withLock Result.failure(IllegalArgumentException("Family name is required."))
                }
                val result = FamilySupabaseClient.createFamilyAtomic(
                    name = cleanName,
                    avatarEmoji = avatarEmoji,
                    creatorName = creatorName.trim().ifBlank { currentUserName },
                    idempotencyKey = idempotencyKey,
                    monthlyBudgetLimit = monthlyBudgetLimit,
                    familyLabel = familyLabel.trim(),
                    creatorLabel = creatorLabel.trim(),
                    creatorEmoji = creatorEmoji.ifBlank { "🙂" }
                )
                result.map { bundle ->
                    familyRepository.cacheActiveBundle(bundle)
                    applyActiveBundle(bundle, enterFamilyMode = true)
                    syncAndBroadcastFamilyWorkspace(bundle.family.id, bundle.members)
                    familyRealtimeManager.emitCommittedEvent(
                        FamilyRealtimeBroadcastPayload(
                            event = FamilyRealtimeEvents.MEMBER_JOINED,
                            familyId = bundle.family.id,
                            actorUserId = currentUserId,
                            entityId = currentUserId
                        )
                    )
                    bundle.family.id
                }
            }
            onComplete(res)
        }
    }

    fun acceptFamilyInvitation(
        codeOrLink: String,
        displayName: String,
        avatarEmoji: String,
        memberLabel: String = "",
        onComplete: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val res = familyActionMutex.withLock {
                val authCheck = validateAuthenticatedFamilyActor()
                if (authCheck.isFailure) {
                    return@withLock Result.failure<String>(authCheck.exceptionOrNull()!!)
                }
                val clean = codeOrLink.trim()
                if (clean.isBlank()) {
                    return@withLock Result.failure(IllegalArgumentException("Invitation code or link is required."))
                }
                val result = FamilySupabaseClient.acceptFamilyInvitation(
                    codeOrToken = clean,
                    displayName = displayName.ifBlank { currentUserName },
                    avatarEmoji = avatarEmoji,
                    memberLabel = memberLabel.trim()
                )
                result.map { bundle ->
                    familyRepository.cacheActiveBundle(bundle)
                    applyActiveBundle(bundle, enterFamilyMode = true)
                    syncAndBroadcastFamilyWorkspace(bundle.family.id, bundle.members)
                    familyRealtimeManager.emitCommittedEvent(
                        FamilyRealtimeBroadcastPayload(
                            event = FamilyRealtimeEvents.MEMBER_JOINED,
                            familyId = bundle.family.id,
                            actorUserId = currentUserId,
                            entityId = currentUserId
                        )
                    )
                    bundle.family.id
                }
            }
            onComplete(res)
        }
    }

    fun updateFamilyProfile(
        name: String,
        avatarEmoji: String,
        familyLabel: String,
        onComplete: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family.")))
            val cleanName = name.trim()
            if (cleanName.isBlank()) {
                return@launch onComplete(Result.failure(IllegalArgumentException("Family name cannot be blank.")))
            }
            val res = FamilySupabaseClient.updateFamilyProfile(famId, cleanName, avatarEmoji, familyLabel)
            if (res.isSuccess) {
                refreshFamilyMembership()
                familyRealtimeManager.emitCommittedEvent(
                    FamilyRealtimeBroadcastPayload(FamilyRealtimeEvents.MEMBER_JOINED, famId, currentUserId)
                )
            }
            onComplete(res)
        }
    }

    fun updateFamilyMemberProfile(
        targetUserId: String,
        displayName: String,
        memberLabel: String,
        avatarEmoji: String? = null,
        onComplete: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family.")))
            val cleanName = displayName.trim()
            if (cleanName.isBlank()) {
                return@launch onComplete(Result.failure(IllegalArgumentException("Member name cannot be blank.")))
            }
            val res = FamilySupabaseClient.updateFamilyMemberProfile(famId, targetUserId, cleanName, memberLabel, avatarEmoji)
            if (res.isSuccess) {
                refreshFamilyMembership()
                familyRealtimeManager.emitCommittedEvent(
                    FamilyRealtimeBroadcastPayload(FamilyRealtimeEvents.MEMBER_JOINED, famId, currentUserId, targetUserId)
                )
            }
            onComplete(res)
        }
    }

    private fun cacheFamilyInvitation(invite: FamilyInvitationInfo) {
        prefs.edit()
            .putString("cached_inv_id_${invite.familyId}", invite.id)
            .putString("cached_inv_code_${invite.familyId}", invite.inviteCode)
            .putString("cached_inv_token_${invite.familyId}", invite.inviteToken)
            .putString("cached_inv_role_${invite.familyId}", invite.role.name)
            .putInt("cached_inv_max_uses_${invite.familyId}", invite.maxUses)
            .putInt("cached_inv_uses_${invite.familyId}", invite.usesCount)
            .putLong("cached_inv_cached_at_${invite.familyId}", System.currentTimeMillis())
            .apply()
    }

    fun getCachedFamilyInvitation(familyId: String): FamilyInvitationInfo? {
        val code = prefs.getString("cached_inv_code_$familyId", null)?.trim().orEmpty()
        val token = prefs.getString("cached_inv_token_$familyId", null)?.trim().orEmpty()
        if (code.isBlank() || token.isBlank()) return null
        val cachedAt = prefs.getLong("cached_inv_cached_at_$familyId", 0L)
        val isStale = cachedAt > 0L && (System.currentTimeMillis() - cachedAt) > (6L * 24 * 60 * 60 * 1000)
        val maxUses = prefs.getInt("cached_inv_max_uses_$familyId", 5).coerceAtLeast(1)
        val usesCount = prefs.getInt("cached_inv_uses_$familyId", 0).coerceAtLeast(0)
        if (isStale || usesCount >= maxUses) {
            return null
        }
        val id = prefs.getString("cached_inv_id_$familyId", null) ?: code
        val role = prefs.getString("cached_inv_role_$familyId", null)
            ?.let { FamilyRole.fromString(it) } ?: FamilyRole.MEMBER
        return FamilyInvitationInfo(
            id = id,
            familyId = familyId,
            inviteCode = code,
            inviteToken = token,
            role = role,
            maxUses = maxUses,
            usesCount = usesCount
        )
    }

    fun getOrCreateQuickFamilyInvitation(onComplete: (Result<FamilyInvitationInfo>) -> Unit) {
        val famId = _financialContext.value.activeFamilyId
            ?: return onComplete(Result.failure(IllegalStateException("No active family selected.")))
        getCachedFamilyInvitation(famId)?.let { cached ->
            onComplete(Result.success(cached))
            return
        }
        generateFamilyInvitation("", FamilyRole.MEMBER, onComplete)
    }

    fun generateFamilyInvitation(
        invitedEmail: String,
        role: FamilyRole,
        onComplete: (Result<FamilyInvitationInfo>) -> Unit
    ) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family selected.")))
            val res = FamilySupabaseClient.createFamilyInvitation(famId, invitedEmail, role)
            res.onSuccess { cacheFamilyInvitation(it) }
            onComplete(res)
        }
    }

    fun updateFamilyMemberRole(
        targetUserId: String,
        newRole: FamilyRole,
        onComplete: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family.")))
            val res = FamilySupabaseClient.updateMemberRole(famId, targetUserId, newRole)
            if (res.isSuccess) {
                refreshFamilyMembership()
                familyRealtimeManager.emitCommittedEvent(
                    FamilyRealtimeBroadcastPayload(FamilyRealtimeEvents.MEMBER_JOINED, famId, currentUserId, targetUserId)
                )
            }
            onComplete(res)
        }
    }

    fun removeFamilyMember(
        targetUserId: String,
        onComplete: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family.")))
            val res = FamilySupabaseClient.removeMember(famId, targetUserId)
            if (res.isSuccess) {
                refreshFamilyMembership()
                familyRealtimeManager.emitCommittedEvent(
                    FamilyRealtimeBroadcastPayload(FamilyRealtimeEvents.MEMBER_REMOVED, famId, currentUserId, targetUserId)
                )
            }
            onComplete(res)
        }
    }

    fun transferFamilyOwnership(
        newOwnerUserId: String,
        onComplete: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family.")))
            val res = FamilySupabaseClient.transferOwnership(famId, newOwnerUserId)
            if (res.isSuccess) {
                refreshFamilyMembership()
                familyRealtimeManager.emitCommittedEvent(
                    FamilyRealtimeBroadcastPayload(FamilyRealtimeEvents.MEMBER_JOINED, famId, currentUserId, newOwnerUserId)
                )
            }
            onComplete(res)
        }
    }

    fun leaveCurrentFamily(onComplete: (Result<Boolean>) -> Unit) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family.")))
            val res = FamilySupabaseClient.leaveFamily(famId)
            if (res.isSuccess) {
                familyRealtimeManager.emitCommittedEvent(
                    FamilyRealtimeBroadcastPayload(FamilyRealtimeEvents.MEMBER_REMOVED, famId, currentUserId, currentUserId)
                )
                familyRealtimeManager.disconnect()
                familyRepository.wipeAllFamilyData()
                clearFamilyMembershipState()
            }
            onComplete(res)
        }
    }

    fun closeCurrentFamily(onComplete: (Result<Boolean>) -> Unit) {
        viewModelScope.launch {
            val famId = _financialContext.value.activeFamilyId
                ?: return@launch onComplete(Result.failure(IllegalStateException("No active family.")))
            val res = FamilySupabaseClient.closeFamily(famId)
            if (res.isSuccess) {
                familyRealtimeManager.emitCommittedEvent(
                    FamilyRealtimeBroadcastPayload(FamilyRealtimeEvents.MEMBER_REMOVED, famId, currentUserId, famId)
                )
                familyRealtimeManager.disconnect()
                familyRepository.wipeAllFamilyData()
                clearFamilyMembershipState()
            }
            onComplete(res)
        }
    }

    fun setDefaultPaymentMethod(method: String) {
        _defaultPaymentMethod.value = method
        prefs.edit().putString("default_payment_method", method).apply()
    }

    fun setHomeWidgetVisibility(type: HomeWidgetType, enabled: Boolean) {
        _homeWidgetConfigs.value = HomeWidgetPrefsStore.setVisibility(getApplication(), type, enabled)
    }

    fun moveHomeWidget(type: HomeWidgetType, direction: Int) {
        _homeWidgetConfigs.value = HomeWidgetPrefsStore.move(getApplication(), type, direction)
    }

    fun resetHomeWidgetLayout() {
        _homeWidgetConfigs.value = HomeWidgetPrefsStore.reset(getApplication())
    }

    fun setDarkMode(enabled: Boolean) {
        _isDarkMode.value = enabled
        val editor = prefs.edit().putBoolean("is_dark_mode", enabled)
        if (!enabled && _isOledBlack.value) {
            _isOledBlack.value = false
            editor.putBoolean("is_oled_black", false)
        }
        editor.apply()
    }

    fun setOledBlack(enabled: Boolean) {
        _isOledBlack.value = enabled
        val editor = prefs.edit().putBoolean("is_oled_black", enabled)
        if (enabled && !_isDarkMode.value) {
            _isDarkMode.value = true
            editor.putBoolean("is_dark_mode", true)
        }
        editor.apply()
    }

    fun setHapticsEnabled(enabled: Boolean) {
        _isHapticsEnabled.value = enabled
        prefs.edit().putBoolean("is_haptics_enabled", enabled).apply()
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        _isNotificationsEnabled.value = enabled
        prefs.edit().putBoolean("is_notifications_enabled", enabled).apply()
        val app = getApplication<Application>()
        if (enabled) {
            ReminderAlertEngine.ensureChannel(app)
            ReminderAlertEngine.scheduleDailyCheck(app)
            viewModelScope.launch(Dispatchers.IO) {
                ReminderAlertEngine.checkAndNotify(app)
            }
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        _isAppLockEnabled.value = enabled
        prefs.edit().putBoolean("app_lock_enabled", enabled).apply()
    }

    fun setAccentPreset(preset: ZenithAccentPreset) {
        _accentPreset.value = preset
        prefs.edit().putString("accent_preset", preset.name).apply()
    }

    fun setMotionSpec(spec: ZenithMotionSpec) {
        _motionSpec.value = spec
        prefs.edit().putString("motion_spec", spec.name).apply()
    }

    fun setCardDensity(density: ZenithCardDensity) {
        _cardDensity.value = density
        prefs.edit().putString("card_density", density.name).apply()
    }

    fun setNumberFormatStyle(style: NumberFormatStyle) {
        _numberFormatStyle.value = style
        prefs.edit().putString("number_format_style", style.name).apply()
    }

    fun setFontPreset(preset: ZenithFontPreset) {
        _fontPreset.value = preset
        prefs.edit().putString("font_preset", preset.name).apply()
    }

    fun setDefaultStartTab(tabIndex: Int) {
        val safe = tabIndex.coerceIn(0, 3)
        _defaultStartTab.value = safe
        prefs.edit().putInt("default_start_tab", safe).apply()
    }

    fun setMaskBalancesOnLaunch(enabled: Boolean) {
        _maskBalancesOnLaunch.value = enabled
        prefs.edit().putBoolean("mask_balances_on_launch", enabled).apply()
        if (enabled && !_isBalanceHidden.value) {
            _isBalanceHidden.value = true
            prefs.edit().putBoolean("is_balance_hidden", true).apply()
        }
    }

    fun setRecentsPrivacyEnabled(enabled: Boolean) {
        _recentsPrivacyEnabled.value = enabled
        prefs.edit().putBoolean("recents_privacy_enabled", enabled).apply()
    }

    fun setBudgetAlertThresholdPct(thresholdPct: Int) {
        val safe = thresholdPct.coerceIn(50, 100)
        _budgetAlertThresholdPct.value = safe
        prefs.edit().putInt("budget_alert_threshold_pct", safe).apply()
    }

    fun setDefaultUpiAppPackage(packageName: String?) {
        UpiService.setDefaultUpiAppPackage(getApplication(), packageName)
        _defaultUpiAppPackage.value = packageName?.takeIf { it.isNotBlank() }
    }

    fun refreshDefaultUpiAppPreference() {
        _defaultUpiAppPackage.value = UpiService.getDefaultUpiAppPackage(getApplication())
    }

    fun setUpiAutoDetectionEnabled(enabled: Boolean) {
        _isUpiAutoDetectionEnabled.value = enabled
        UpiNotificationListenerService.setAutoDetectionEnabled(getApplication<Application>(), enabled)
    }

    fun setUpiInstantAutoSaveEnabled(enabled: Boolean) {
        _isUpiInstantAutoSaveEnabled.value = enabled
        UpiNotificationListenerService.setInstantAutoSaveEnabled(getApplication<Application>(), enabled)
    }

    fun simulateTestUpiPayment(
        amount: Double = 150.0,
        payeeName: String = "Chai Point",
        sourceApp: String = "Google Pay"
    ) {
        UpiNotificationListenerService.simulateTestPayment(getApplication<Application>(), amount, payeeName, sourceApp)
    }

    fun simulateTestShadeNotification(
        amount: Double = 150.0,
        payeeName: String = "Chai Point",
        sourceApp: String = "Google Pay"
    ): Boolean {
        return UpiNotificationListenerService.simulateShadeNotification(getApplication<Application>(), amount, payeeName, sourceApp)
    }

    fun logPendingUpiDetection(payment: ExtractedUpiPayment) {
        MerchantCategoryRules.learn(payment.payeeName, payment.upiId, payment.detectedCategory)
        addUpiTransaction(
            title = payment.payeeName,
            amount = payment.amount,
            category = payment.detectedCategory,
            upiId = payment.upiId,
            upiTransactionId = payment.upiTransactionId,
            dateMillis = payment.timestamp,
            note = if (payment.isDebit) "Logged from missed UPI alerts" else "Credited from missed UPI alerts",
            type = if (payment.isDebit) TransactionType.EXPENSE else TransactionType.INCOME
        )
    }

    fun dismissPendingUpiDetection(payment: ExtractedUpiPayment) {
        PendingUpiDetectionStore.removeItem(payment, getApplication())
        UpiNotificationListenerService.cancelNotificationFor(getApplication(), payment.amount, payment.payeeName)
    }

    fun dismissAllPendingUpiDetections() {
        PendingUpiDetectionStore.clearAll(getApplication())
    }

    fun acceptRecurringSuggestion(suggestion: RecurringSuggestion) {
        val cal = Calendar.getInstance().apply { timeInMillis = suggestion.nextEstimatedDueMillis }
        saveAutoPayReminder(
            title = suggestion.title,
            amount = suggestion.amount,
            category = suggestion.category,
            paymentMethod = suggestion.paymentMethod,
            frequency = suggestion.frequency,
            dueDayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
            nextDueDateMillis = suggestion.nextEstimatedDueMillis,
            isAutoDebit = suggestion.paymentMethod.contains("UPI", ignoreCase = true) ||
                suggestion.paymentMethod.contains("Pay", ignoreCase = true),
            reminderDaysBefore = 2,
            notes = "Auto-detected (${suggestion.occurrenceCount} matching payments)"
        )
    }

    fun dismissRecurringSuggestion(suggestion: RecurringSuggestion) {
        val key = RecurringPatternDetector.normalizeKey(suggestion.title)
        val updated = _dismissedRecurringKeys.value + key
        _dismissedRecurringKeys.value = updated
        prefs.edit().putStringSet("dismissed_recurring_keys", updated).apply()
    }

    fun updateUserName(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isNotBlank()) {
            _activeUserName.value = trimmed
            prefs.edit().putString("user_name", trimmed).apply()
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val baseDataState: Flow<BaseData> = _financialContext.flatMapLatest { ctx ->
        if (ctx.isFamilyModeActive) {
            val famId = ctx.activeFamilyId!!
            combine(
                familyRepository.observeFamilyTransactions(famId),
                familyRepository.observeFamilyCategories(famId),
                familyRepository.observeFamilyBudgets(famId),
                familyRepository.observeFamilyMessages(famId)
            ) { famTxs, famCats, famBudgets, famMsgs ->
                val memberLabels = ctx.activeMembers.associate { it.userId to it.memberLabel }
                BaseData(
                    transactions = famTxs.map(ScopedMappers::toUiTransaction),
                    categories = famCats.map(ScopedMappers::toUiCategory),
                    budgets = famBudgets.map(ScopedMappers::toUiBudget),
                    savingsGoals = emptyList(),
                    scannedItems = emptyList(),
                    autoPayReminders = emptyList(),
                    activeMode = FinancialMode.FAMILY,
                    activeFamily = ctx.activeFamily,
                    activeFamilyMembers = ctx.activeMembers,
                    activeFamilyRole = ctx.membershipRole,
                    txAttributionByServerId = famTxs.associate { it.id to ScopedMappers.toAttribution(it, memberLabels) },
                    familyMessages = famMsgs
                )
            }
        } else {
            combine(
                combine(
                    repository.getTransactionsByScope(FinanceScope.PERSONAL),
                    repository.allCategories,
                    repository.getBudgetsByScope(FinanceScope.PERSONAL),
                    ::Triple
                ),
                combine(
                    repository.getGoalsByScope(FinanceScope.PERSONAL),
                    repository.allScannedItems,
                    repository.getAutoPayRemindersByScope(FinanceScope.PERSONAL),
                    ::Triple
                )
            ) { (txList, catList, budgetList), (goalList, scannedList, autoPayList) ->
                BaseData(
                    transactions = txList,
                    categories = catList,
                    budgets = budgetList,
                    savingsGoals = goalList,
                    scannedItems = scannedList,
                    autoPayReminders = autoPayList,
                    activeMode = FinancialMode.PERSONAL,
                    activeFamily = ctx.activeFamily,
                    activeFamilyMembers = ctx.activeMembers,
                    activeFamilyRole = ctx.membershipRole,
                    txAttributionByServerId = emptyMap(),
                    familyMessages = emptyList()
                )
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val recurringSuggestions: StateFlow<List<RecurringSuggestion>> = _financialContext.flatMapLatest { ctx ->
        if (ctx.isFamilyModeActive) {
            flowOf(emptyList())
        } else {
            combine(
                repository.getTransactionsByScope(FinanceScope.PERSONAL),
                repository.getAutoPayRemindersByScope(FinanceScope.PERSONAL),
                _dismissedRecurringKeys
            ) { txs, reminders, dismissed ->
                RecurringPatternDetector.detectSuggestions(
                    transactions = txs,
                    existingReminders = reminders,
                    dismissedKeys = dismissed
                )
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val txFilterParams: Flow<TxFilterParams> = combine(
        _searchQuery,
        _filterType,
        _filterCategory,
        _filterMemberId,
        _filterLabel
    ) { search, type, cat, memberId, label ->
        TxFilterParams(search, type, cat, memberId, label)
    }
        .distinctUntilChanged()

    private val filteredTransactionsFlow: Flow<List<TransactionEntity>> = combine(
        baseDataState,
        txFilterParams
    ) { base, params ->
        val hasAnyFilter = params.search.isNotBlank() ||
            params.type != null ||
            params.category != null ||
            params.memberId != null ||
            !params.label.isNullOrBlank()
        if (!hasAnyFilter) {
            base.transactions
        } else {
            base.transactions.filter { tx ->
                val matchesSearch = params.search.isBlank() ||
                    tx.title.contains(params.search, ignoreCase = true) ||
                    tx.category.contains(params.search, ignoreCase = true) ||
                    tx.paymentMethod.contains(params.search, ignoreCase = true) ||
                    tx.note.contains(params.search, ignoreCase = true) ||
                    tx.customLabel.contains(params.search, ignoreCase = true)

                val matchesType = params.type == null || tx.type == params.type
                val matchesCat = params.category == null || tx.category == params.category
                val matchesMember = params.memberId == null || run {
                    val attr = tx.serverId?.let { base.txAttributionByServerId[it] }
                    attr?.paidByUserId == params.memberId || attr?.createdByUserId == params.memberId
                }
                val matchesLabel = params.label.isNullOrBlank() || tx.customLabel.equals(params.label, ignoreCase = true)

                matchesSearch && matchesType && matchesCat && matchesMember && matchesLabel
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()

    private val filterState: Flow<FilterState> = combine(
        txFilterParams,
        combine(_currencySymbol, _selectedTab, _isBalanceHidden) { currency, tab, hidden ->
            Triple(currency, tab, hidden)
        },
        familyRealtimeManager.isConnected
    ) { params, (currency, tab, hidden), rtConnected ->
        FilterState(params.search, params.type, params.category, params.memberId, currency, tab, hidden, params.label, rtConnected)
    }

    private val voiceState: Flow<VoiceState> = combine(
        combine(_voiceDialogShowing, _voiceProcessing, _parsedVoice, ::Triple),
        combine(_voiceChatMessages, _latestAssistantResponse, ::Pair),
        combine(_upiDialogShowing, _upiScanDialogShowing, _detectedUpiPayment, ::Triple)
    ) { (voiceShow, voiceProc, voiceParsed), (messages, latestResp), (upiShow, upiScanShow, detectedPayment) ->
        VoiceState(voiceShow, voiceProc, voiceParsed, messages, latestResp, upiShow, upiScanShow, detectedPayment)
    }

    private val aiState: Flow<AiState> = combine(
        _receiptDialogShowing,
        _receiptProcessing,
        _parsedReceipt,
        _aiCoachAdvice,
        _aiCoachLoading
    ) { receiptShow, receiptProc, receiptParsed, coachAdvice, coachLoading ->
        AiState(receiptShow, receiptProc, receiptParsed, coachAdvice, coachLoading)
    }

    private val scannedItemState: Flow<ScannedItemState> = combine(
        _scannedBarcodeValue,
        _isScannedBarcodeSheetShowing,
        _defaultPaymentMethod,
        _budgetAlertThresholdPct
    ) { barcodeValue, sheetShowing, defPayMethod, alertThreshold ->
        ScannedItemState(barcodeValue, sheetShowing, defPayMethod, alertThreshold)
    }

    val uiState: StateFlow<CashFlowUiState> = combine(
        combine(baseDataState, filteredTransactionsFlow, ::Pair),
        filterState,
        voiceState,
        aiState,
        scannedItemState
    ) { (base, filteredTx), filter, voice, ai, scannedItem ->
        CashFlowUiState(
            transactions = filteredTx,
            allTransactions = base.transactions,
            categories = base.categories,
            budgets = base.budgets,
            savingsGoals = base.savingsGoals,
            scannedItems = base.scannedItems,
            currencySymbol = filter.currency,
            searchQuery = filter.search,
            selectedFilterType = filter.type,
            selectedFilterCategory = filter.category,
            isVoiceDialogShowing = voice.voiceShow,
            isVoiceProcessing = voice.voiceProc,
            parsedVoiceExpense = voice.voiceParsed,
            voiceChatMessages = voice.voiceMessages,
            latestAssistantResponse = voice.latestAssistantResponse,
            isUpiDialogShowing = voice.upiShow,
            isUpiScanDialogShowing = voice.upiScanShow,
            isReceiptDialogShowing = ai.receiptShow,
            isReceiptProcessing = ai.receiptProc,
            parsedReceipt = ai.receiptParsed,
            aiCoachAdvice = ai.coachAdvice,
            isAiCoachLoading = ai.coachLoading,
            selectedTab = filter.tab,
            scannedBarcodeValue = scannedItem.barcodeValue,
            isScannedBarcodeSheetShowing = scannedItem.sheetShowing,
            defaultPaymentMethod = scannedItem.defaultPaymentMethod,
            budgetAlertThresholdPct = scannedItem.budgetAlertThresholdPct,
            detectedUpiPayment = voice.detectedPayment,
            isBalanceHidden = filter.isBalanceHidden,
            autoPayReminders = base.autoPayReminders,
            activeMode = base.activeMode,
            activeFamily = base.activeFamily,
            activeFamilyMembers = base.activeFamilyMembers,
            activeFamilyRole = base.activeFamilyRole,
            txAttributionByServerId = base.txAttributionByServerId,
            familyMessages = base.familyMessages,
            selectedFilterMemberId = filter.memberId,
            selectedFilterLabel = filter.label,
            isFamilyRealtimeConnected = filter.isRealtimeConnected
        )
    }
        .flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = CashFlowUiState()
        )

    fun getTotalIncome(transactions: List<TransactionEntity>): Double {
        return transactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    }

    fun getTotalExpense(transactions: List<TransactionEntity>): Double {
        return transactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    }

    fun getNetBalance(transactions: List<TransactionEntity>): Double {
        return getTotalIncome(transactions) - getTotalExpense(transactions)
    }

    fun setTab(index: Int) {
        _selectedTab.value = index
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilterType(type: TransactionType?) {
        _filterType.value = type
    }

    fun setFilterCategory(category: String?) {
        _filterCategory.value = category
    }

    fun setFilterMemberId(memberId: String?) {
        _filterMemberId.value = memberId
    }

    fun setFilterLabel(label: String?) {
        _filterLabel.value = label
    }

    fun setCurrency(symbol: String) {
        _currencySymbol.value = symbol
        prefs.edit().putString("currency_symbol", symbol).apply()
    }

    fun updateUserDisplayName(newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        _activeUserName.value = clean
        prefs.edit().putString("user_name", clean).apply()
        viewModelScope.launch(Dispatchers.IO) {
            val uid = authService.currentUser.value?.id ?: _userSupabaseId.value
            if (!uid.isNullOrBlank()) {
                runCatching {
                    val db = CashFlowDatabase.getDatabase(getApplication())
                    val existing = db.userProfileDao().getProfile(uid)
                    db.userProfileDao().insertProfile(
                        (existing ?: UserProfileEntity(
                            id = uid,
                            fullName = clean,
                            email = _activeUserEmail.value.orEmpty()
                        )).copy(
                            fullName = clean,
                            syncStatus = "PENDING_UPDATE",
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    userProfileRepository.syncProfile(uid)
                }
            }
        }
    }

    val currentUser = authService.currentUser

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val localUserProfile: StateFlow<UserProfileEntity?> = authService.currentUser.flatMapLatest { user ->
        if (user != null) {
            userProfileRepository.getProfileFlow(user.id)
        } else {
            flowOf(null)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setAuthenticatedUser(
        email: String,
        name: String,
        userId: String? = null,
        isGuest: Boolean = false,
        avatarUrl: String? = null
    ) {
        val cleanAvatar = avatarUrl?.trim()?.takeIf { it.startsWith("https://") }
        val editor = prefs.edit()
            .putBoolean("is_authenticated", true)
            .putBoolean("is_guest_mode", isGuest)
            .putString("user_email", email)
            .putString("user_name", name)
        if (cleanAvatar != null) {
            editor.putString("user_avatar_url", cleanAvatar)
        } else if (isGuest) {
            editor.remove("user_avatar_url")
        }
        if (userId != null) {
            editor.putString("user_supabase_id", userId)
        } else if (isGuest) {
            editor.remove("user_supabase_id")
        }
        editor.apply()

        _isAuthenticated.value = true
        _isGuestMode.value = isGuest
        _activeUserEmail.value = email
        _activeUserName.value = name
        if (cleanAvatar != null) {
            _activeUserAvatarUrl.value = cleanAvatar
        } else if (isGuest) {
            _activeUserAvatarUrl.value = null
        }
        if (userId != null) {
            _userSupabaseId.value = userId
        } else if (isGuest) {
            _userSupabaseId.value = null
        }
        syncFamilyEnabledPreferenceForUser(userId ?: "local_user_1")
    }

    suspend fun clearLocalUserCache() = withContext(Dispatchers.IO) {
        try {
            val app: Application = getApplication()
            val db = CashFlowDatabase.getDatabase(app)
            repository.wipeLocalDatabase()
            familyRepository.wipeAllFamilyData()
            repository.reseedDefaultCategories()
            db.userProfileDao().deleteAllProfiles()
            MerchantCategoryRules.clear()
            PendingUpiDetectionStore.clearAll(app)
            ZenithWidgetUpdater.requestAllUpdates(app)
            Log.d("CashFlowVM", "clearLocalUserCache: Local user data purged successfully.")
        } catch (e: Exception) {
            Log.w("CashFlowVM", "clearLocalUserCache failed: ${e.message}")
        }
    }

    suspend fun restoreAllCloudData(userId: String): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClientConfig.isConfigured || !syncEngine.isValidUuid(userId)) {
            _syncUiState.value = SyncUiState.Success(System.currentTimeMillis())
            return@withContext true
        }
        _syncUiState.value = SyncUiState.Syncing
        var success = true
        try {
            userProfileRepository.syncProfile(userId)
            val personalSyncSuccess = syncEngine.syncAll(userId)
            if (!personalSyncSuccess) success = false
            syncFamilyEnabledPreferenceAndMembershipSuspend(userId)
            val ctx = _financialContext.value
            if (ctx.isFamilyEnabled && !ctx.activeFamilyId.isNullOrBlank() && ctx.familyMembershipStatus == FamilyMembershipStatus.ACTIVE) {
                val famSyncOk = syncAndBroadcastFamilyWorkspace(ctx.activeFamilyId, ctx.activeMembers)
                if (!famSyncOk) success = false
            }
            if (success) {
                _syncUiState.value = SyncUiState.Success(System.currentTimeMillis())
            } else {
                _syncUiState.value = SyncUiState.Error("Offline or partial sync — local changes saved safely.")
            }
        } catch (e: Exception) {
            Log.e("CashFlowVM", "restoreAllCloudData error: ${e.message}", e)
            _syncUiState.value = SyncUiState.Error("Sync failed: ${e.message}")
            success = false
        }
        success
    }

    private suspend fun bindAuthenticatedUserSession(
        userId: String,
        email: String,
        fullName: String,
        isGuest: Boolean,
        avatarUrl: String? = null
    ) {
        authSessionSyncMutex.withLock {
            val cleanName = fullName.ifBlank { email.substringBefore("@").ifBlank { "Zuppi User" } }
            val prevId = prefs.getString("last_authenticated_user_id", null)
            if (prevId != null && prevId != userId) {
                clearLocalUserCache()
            }
            prefs.edit()
                .putString("last_authenticated_user_id", userId)
                .apply()
            setAuthenticatedUser(email, cleanName, userId = userId, isGuest = isGuest, avatarUrl = avatarUrl)
            if (syncEngine.isValidUuid(userId)) {
                repository.reassignPersonalTransactionsToUser(userId)
                restoreAllCloudData(userId)
            }
            if (!android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
                checkForAppUpdatesOnLogin()
            }
        }
    }

    fun signIn(email: String, pass: String, onResult: (AuthResult) -> Unit) {
        viewModelScope.launch {
            val result = authService.signIn(email, pass)
            if (result.success) {
                val user = result.user ?: authService.currentUser.value
                val cleanName = user?.fullName?.ifBlank { null }
                    ?: user?.email?.substringBefore("@")
                    ?: email.substringBefore("@")
                val userId = user?.id
                if (userId != null) {
                    bindAuthenticatedUserSession(userId, email.trim(), cleanName, isGuest = false)
                } else {
                    setAuthenticatedUser(email.trim(), cleanName, userId = null, isGuest = false)
                }
            }
            onResult(result)
        }
    }

    fun signUp(email: String, pass: String, name: String, onResult: (AuthResult) -> Unit) {
        viewModelScope.launch {
            val result = authService.signUp(email, pass, name)
            if (result.success && !result.requiresEmailConfirmation) {
                val user = result.user ?: authService.currentUser.value
                val cleanName = user?.fullName?.ifBlank { null } ?: name.ifBlank { email.substringBefore("@") }
                val userId = user?.id
                if (userId != null) {
                    bindAuthenticatedUserSession(userId, email.trim(), cleanName, isGuest = false)
                } else {
                    setAuthenticatedUser(email.trim(), cleanName, userId = null, isGuest = false)
                }
            }
            onResult(result)
        }
    }

    fun signInWithGoogleIdToken(
        idToken: String,
        rawNonce: String? = null,
        fallbackEmail: String? = null,
        fallbackName: String? = null,
        fallbackAvatarUrl: String? = null,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val result = authService.signInWithGoogleIdToken(
                idToken = idToken,
                rawNonce = rawNonce,
                fallbackEmail = fallbackEmail,
                fallbackName = fallbackName,
                fallbackAvatarUrl = fallbackAvatarUrl
            )
            if (result.success) {
                val user = result.user ?: authService.currentUser.value
                val resolvedEmail = (user?.email ?: fallbackEmail.orEmpty()).trim()
                val resolvedAvatar = user?.avatarUrl ?: fallbackAvatarUrl
                val cleanName = user?.fullName?.ifBlank { null }
                    ?: fallbackName?.ifBlank { null }
                    ?: resolvedEmail.substringBefore("@").ifBlank { "Zuppi User" }
                val userId = user?.id
                if (userId != null) {
                    bindAuthenticatedUserSession(userId, resolvedEmail, cleanName, isGuest = false, avatarUrl = resolvedAvatar)
                } else {
                    setAuthenticatedUser(resolvedEmail, cleanName, userId = null, isGuest = false, avatarUrl = resolvedAvatar)
                }
                onResult(Result.success(result.message ?: "Signed in with Google!"))
            } else {
                onResult(Result.failure(IllegalStateException(result.message ?: "Google Sign-In failed.")))
            }
        }
    }

    fun signInWithGoogleOAuth(onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = authService.signInWithGoogleOAuth()
            if (result.success) {
                onResult(Result.success(result.message ?: "Complete Google Sign-In in your browser."))
            } else {
                onResult(Result.failure(IllegalStateException(result.message ?: "Google Sign-In failed.")))
            }
        }
    }

    fun resetPassword(email: String, onResult: (AuthResult) -> Unit) {
        viewModelScope.launch {
            val result = authService.resetPassword(email)
            onResult(result)
        }
    }

    fun continueAsGuest() {
        setAuthenticatedUser("guest@zenith.vault", "Guest Explorer", userId = null, isGuest = true)
        if (!android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            checkForAppUpdatesOnLogin()
        }
    }

    fun signOut() {
        viewModelScope.launch {
            // 1. Best-effort flush of pending mutations before revoking session / wiping local cache
            val uid = authService.currentUser.value?.id ?: _userSupabaseId.value
            if (!uid.isNullOrBlank() && syncEngine.isValidUuid(uid) && SupabaseClientConfig.isConfigured) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        withTimeoutOrNull(4000L) {
                            repository.commitPendingUndoDeletes()
                            syncEngine.syncAll(uid)
                            val ctx = _financialContext.value
                            if (ctx.isFamilyEnabled && !ctx.activeFamilyId.isNullOrBlank()) {
                                familyRepository.syncFamilyWorkspace(ctx.activeFamilyId, ctx.activeMembers)
                            }
                        }
                    }
                }
            }
            familyRealtimeManager.disconnect()
            authService.signOut()
            resetSessionStateAfterSignOut()
        }
    }

    fun deleteAccount(onResult: (AuthResult) -> Unit) {
        viewModelScope.launch {
            familyRealtimeManager.disconnect()
            val result = authService.deleteAccount()
            if (result.success) {
                resetSessionStateAfterSignOut(clearAllCustomPrefs = true)
            } else {
                // Reconnect family workspace if deletion was blocked (e.g. multi-member owner guard)
                refreshFamilyMembership()
            }
            onResult(result)
        }
    }

    private suspend fun resetSessionStateAfterSignOut(clearAllCustomPrefs: Boolean = false) {
        val editor = prefs.edit()
            .putBoolean("is_authenticated", false)
            .putBoolean("is_guest_mode", false)
            .remove("user_email")
            .remove("user_name")
            .remove("user_avatar_url")
            .remove("user_supabase_id")
            .remove("last_authenticated_user_id")
            .remove("currency_symbol")
            .remove("dismissed_recurring_keys")
        prefs.all.keys
            .filter { it.startsWith("cached_inv_") }
            .forEach { editor.remove(it) }
        if (clearAllCustomPrefs) {
            editor.remove("selected_family_id")
        }
        editor.apply()
        _dismissedRecurringKeys.value = emptySet()
        _isAuthenticated.value = false
        _isGuestMode.value = false
        _activeUserEmail.value = null
        _activeUserName.value = null
        _activeUserAvatarUrl.value = null
        _userSupabaseId.value = null
        com.zenith.app.ui.components.GoogleAvatarLoader.clearCache(getApplication())
        _currencySymbol.value = "₹"
        _selectedTab.value = _defaultStartTab.value.coerceIn(0, 3)
        _voiceDialogShowing.value = false
        _upiDialogShowing.value = false
        _upiScanDialogShowing.value = false
        _receiptDialogShowing.value = false
        _detectedUpiPayment.value = null
        _parsedVoice.value = null
        _parsedReceipt.value = null
        clearScopedTransientState()
        _syncUiState.value = SyncUiState.Idle
        _financialContext.value = FinancialContext(
            mode = FinancialMode.PERSONAL,
            isFamilyEnabled = false,
            currentUserId = "local_user_1",
            familyMembershipStatus = FamilyMembershipStatus.DISABLED
        )
        clearLocalUserCache()
    }

    fun syncNow(onComplete: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val userId = authService.currentUser.value?.id ?: _userSupabaseId.value
            val success = if (!userId.isNullOrBlank() && syncEngine.isValidUuid(userId)) {
                restoreAllCloudData(userId)
            } else {
                executeSync()
            }
            withContext(Dispatchers.Main) {
                onComplete?.invoke(success)
            }
        }
    }

    suspend fun executeSync(): Boolean = withContext(Dispatchers.IO) {
        if (!SupabaseClientConfig.isConfigured) {
            _syncUiState.value = SyncUiState.Success(System.currentTimeMillis())
            return@withContext true
        }
        val userId = authService.currentUser.value?.id ?: _userSupabaseId.value
        if (userId.isNullOrBlank() || !syncEngine.isValidUuid(userId)) {
            _syncUiState.value = SyncUiState.Error("Please sign in with a Zuppi account to sync.")
            return@withContext false
        }
        return@withContext restoreAllCloudData(userId)
    }

    private fun triggerBackgroundSync() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                syncEngine.syncAll(currentUserId)
            } catch (_: Exception) {
            }
        }
    }

    private fun triggerFamilyBackgroundSync() {
        val ctx = _financialContext.value
        val famId = ctx.activeFamilyId ?: return
        if (!ctx.isFamilyEnabled || ctx.familyMembershipStatus != FamilyMembershipStatus.ACTIVE) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                syncAndBroadcastFamilyWorkspace(famId, ctx.activeMembers)
            } catch (_: Exception) {
            }
        }
    }

    fun canEditOrDeleteFamilyTransaction(tx: TransactionEntity): Boolean {
        if (tx.financeScope != FinanceScope.FAMILY) return true
        val ctx = _financialContext.value
        if (ctx.membershipRole?.canAdmin() == true) return true
        val attr = tx.serverId?.let { uiState.value.txAttributionByServerId[it] }
        return tx.createdByUserId == currentUserId || attr?.paidByUserId == currentUserId
    }

    fun sendFamilyChatMessage(
        body: String,
        replyToMessageId: String? = null,
        relatedTransactionId: String? = null,
        messageType: String = if (relatedTransactionId != null) "EXPENSE_SHARE" else "TEXT"
    ) {
        val cleanBody = body.trim()
        if (cleanBody.isBlank()) return
        val ctx = _financialContext.value
        val famId = ctx.activeFamilyId ?: return
        if (!ctx.isFamilyEnabled || ctx.familyMembershipStatus != FamilyMembershipStatus.ACTIVE) return
        val uid = currentUserId
        val senderMember = ctx.activeMembers.firstOrNull { it.userId == uid }
        viewModelScope.launch {
            familyRepository.enqueueMessage(
                FamilyMessageEntity(
                    id = UUID.randomUUID().toString(),
                    familyId = famId,
                    senderUserId = uid,
                    senderName = senderMember?.displayName ?: currentUserName,
                    senderAvatar = senderMember?.avatarEmoji ?: "🙂",
                    messageType = messageType,
                    body = cleanBody,
                    relatedTransactionId = relatedTransactionId,
                    replyToMessageId = replyToMessageId,
                    clientMsgId = UUID.randomUUID().toString(),
                    syncStatus = "PENDING_CREATE"
                )
            )
            triggerFamilyBackgroundSync()
        }
    }

    fun deleteFamilyChatMessage(message: FamilyMessageEntity) {
        val ctx = _financialContext.value
        val uid = currentUserId
        val canDelete = message.senderUserId == uid || ctx.membershipRole?.canAdmin() == true
        if (!canDelete) return
        viewModelScope.launch {
            familyRepository.softDeleteMessage(message.id)
            triggerFamilyBackgroundSync()
        }
    }

    fun addTransaction(
        title: String,
        amount: Double,
        type: TransactionType,
        category: String,
        paymentMethod: String,
        note: String,
        dateMillis: Long = System.currentTimeMillis(),
        upiId: String? = null,
        upiTransactionId: String? = null,
        paidByUserId: String? = null,
        customLabel: String = ""
    ) {
        viewModelScope.launch {
            val cleanCustomLabel = customLabel.trim()
            val ctx = _financialContext.value
            if (ctx.isFamilyModeActive && !ctx.activeFamilyId.isNullOrBlank()) {
                val famId = ctx.activeFamilyId
                val actorId = currentUserId
                val resolvedPaidBy = paidByUserId?.takeIf { id ->
                    ctx.activeMembers.any { it.userId == id }
                } ?: actorId
                val creatorMember = ctx.activeMembers.firstOrNull { it.userId == actorId }
                val paidMember = ctx.activeMembers.firstOrNull { it.userId == resolvedPaidBy }
                val generatedId = UUID.randomUUID().toString()
                val generatedClientId = UUID.randomUUID().toString()
                familyRepository.addOrUpdateTransaction(
                    FamilyTransactionEntity(
                        id = generatedId,
                        familyId = famId,
                        createdBy = actorId,
                        paidBy = resolvedPaidBy,
                        createdByName = creatorMember?.displayName ?: currentUserName,
                        paidByName = paidMember?.displayName ?: creatorMember?.displayName ?: currentUserName,
                        transactionType = type,
                        amount = amount,
                        categoryName = category.ifBlank { "Other" },
                        title = title.ifBlank { category.ifBlank { "Transaction" } },
                        description = note,
                        paymentMethod = paymentMethod.ifBlank { "UPI" },
                        upiId = upiId,
                        upiTransactionId = upiTransactionId,
                        transactionDateMillis = dateMillis,
                        clientTxId = generatedClientId,
                        syncStatus = "PENDING_CREATE",
                        customLabel = cleanCustomLabel
                    )
                )
                triggerFamilyBackgroundSync()
                return@launch
            }

            val iconName = CategoryIconHelper.iconNameForCategory(category)
            val generatedTxServerId = UUID.randomUUID().toString()

            repository.addTransaction(
                TransactionEntity(
                    title = title,
                    amount = amount,
                    type = type,
                    category = category,
                    categoryIconName = iconName,
                    paymentMethod = paymentMethod,
                    note = note,
                    financeScope = FinanceScope.PERSONAL,
                    familyId = null,
                    createdByUserId = currentUserId,
                    dateMillis = dateMillis,
                    upiId = upiId,
                    upiTransactionId = upiTransactionId,
                    serverId = generatedTxServerId,
                    syncStatus = "PENDING_CREATE",
                    customLabel = cleanCustomLabel
                )
            )
            ZenithWidgetUpdater.requestAllUpdates(getApplication())
            viewModelScope.launch(Dispatchers.IO) {
                ReminderAlertEngine.checkAndNotify(getApplication())
            }
            triggerBackgroundSync()
        }
    }

    private val upiInsertMutex = Mutex()

    fun addUpiTransaction(
        title: String,
        amount: Double,
        category: String,
        upiId: String?,
        upiTransactionId: String?,
        dateMillis: Long = System.currentTimeMillis(),
        note: String = "UPI Payment",
        type: TransactionType = TransactionType.EXPENSE,
        scopeToFamily: Boolean = false
    ) {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return
        UpiPaymentBus.tryClaimRecording(amount, upiTransactionId)
        viewModelScope.launch {
            upiInsertMutex.withLock {
                val targetFamilyMode = scopeToFamily && _financialContext.value.isFamilyModeActive
                val targetScope = if (targetFamilyMode) FinanceScope.FAMILY else FinanceScope.PERSONAL
                val famTxs = if (targetFamilyMode) {
                    _financialContext.value.activeFamilyId?.let { famId ->
                        familyRepository.observeFamilyTransactions(famId).first()
                    }.orEmpty()
                } else {
                    emptyList()
                }
                val normalizedUtr = upiTransactionId?.trim()?.takeIf { it.isNotBlank() }
                val existingByUtr: Any? = if (!targetFamilyMode) {
                    normalizedUtr?.let { repository.getTransactionByUtr(it) }
                } else {
                    normalizedUtr?.let { utr ->
                        famTxs.firstOrNull { !it.isDeleted && it.upiTransactionId.equals(utr, ignoreCase = true) }
                    }
                }
                val existingNearby: Any? = if (!targetFamilyMode) {
                    repository.findPotentialDuplicates(
                        amount = amount,
                        type = type,
                        scope = targetScope,
                        startMillis = dateMillis - 300_000L,
                        endMillis = dateMillis + 300_000L
                    ).firstOrNull { candidate ->
                        val candidateUtr = candidate.upiTransactionId?.trim()?.takeIf { it.isNotBlank() }
                        normalizedUtr == null || candidateUtr == null || candidateUtr.equals(normalizedUtr, ignoreCase = true)
                    }
                } else {
                    famTxs.firstOrNull { tx ->
                        val txUtr = tx.upiTransactionId?.trim()?.takeIf { it.isNotBlank() }
                        val utrCompatible = normalizedUtr == null || txUtr == null || txUtr.equals(normalizedUtr, ignoreCase = true)
                        !tx.isDeleted &&
                            tx.transactionType == type &&
                            utrCompatible &&
                            kotlin.math.abs(tx.amount - amount) < 0.01 &&
                            tx.transactionDateMillis in (dateMillis - 300_000L)..(dateMillis + 300_000L)
                    }
                }

                if (existingByUtr == null && existingNearby == null) {
                    if (targetFamilyMode) {
                        addTransaction(
                            title = title,
                            amount = amount,
                            type = type,
                            category = category,
                            paymentMethod = "UPI",
                            note = note,
                            dateMillis = dateMillis,
                            upiId = upiId,
                            upiTransactionId = upiTransactionId,
                            paidByUserId = currentUserId
                        )
                    } else {
                        val iconName = CategoryIconHelper.iconNameForCategory(category)
                        repository.addTransaction(
                            TransactionEntity(
                                title = title,
                                amount = amount,
                                type = type,
                                category = category,
                                categoryIconName = iconName,
                                paymentMethod = "UPI",
                                note = note,
                                financeScope = FinanceScope.PERSONAL,
                                familyId = null,
                                createdByUserId = currentUserId,
                                dateMillis = dateMillis,
                                upiId = upiId,
                                upiTransactionId = upiTransactionId,
                                serverId = UUID.randomUUID().toString(),
                                syncStatus = "PENDING_CREATE"
                            )
                        )
                        triggerBackgroundSync()
                    }
                    try {
                        Log.d(
                            "CashFlowViewModel",
                            "Recorded UPI ${type.name} amount=$amount maskedVpa=${com.zenith.app.data.upi.UpiService.maskVpa(upiId)} hasRef=${!upiTransactionId.isNullOrBlank()}"
                        )
                    } catch (_: Throwable) {
                    }
                }
                UpiPaymentBus.markRecorded(amount, upiTransactionId)
                PendingUpiDetectionStore.markResolved(amount, upiTransactionId, getApplication())
                MerchantCategoryRules.learn(title, upiId, category)
                UpiNotificationListenerService.cancelNotificationFor(getApplication(), amount, title)
                ZenithWidgetUpdater.requestAllUpdates(getApplication())
                viewModelScope.launch(Dispatchers.IO) {
                    ReminderAlertEngine.checkAndNotify(getApplication())
                }
                _detectedUpiPayment.value = null
            }
        }
    }

    fun dismissDetectedUpiPayment(keepPendingForLater: Boolean = false) {
        if (!keepPendingForLater) {
            _detectedUpiPayment.value?.let {
                PendingUpiDetectionStore.removeItem(it, getApplication())
            }
        }
        _detectedUpiPayment.value = null
        UpiPaymentBus.clearPending()
    }

    fun showDetectedUpiPayment(payment: ExtractedUpiPayment) {
        _detectedUpiPayment.value = payment
    }

    fun confirmDetectedUpiPayment(
        title: String,
        amount: Double,
        category: String,
        upiId: String?,
        upiTransactionId: String?,
        scopeToFamily: Boolean = false,
        type: TransactionType? = null
    ) {
        val detected = _detectedUpiPayment.value
        val ts = detected?.timestamp ?: System.currentTimeMillis()
        val txnType = type ?: if (detected?.isDebit != false) TransactionType.EXPENSE else TransactionType.INCOME
        val noteText = if (txnType == TransactionType.EXPENSE) "UPI Payment" else "UPI Credit"
        addUpiTransaction(
            title = title,
            amount = amount,
            category = category,
            upiId = upiId,
            upiTransactionId = upiTransactionId,
            dateMillis = ts,
            note = noteText,
            type = txnType,
            scopeToFamily = scopeToFamily
        )
    }

    fun updateTransaction(transaction: TransactionEntity, updatedPaidByUserId: String? = null) {
        viewModelScope.launch {
            if (transaction.financeScope == FinanceScope.FAMILY) {
                val serverId = transaction.serverId ?: return@launch
                if (!canEditOrDeleteFamilyTransaction(transaction)) return@launch
                val existing = familyRepository.getTransactionById(serverId) ?: return@launch
                val ctx = _financialContext.value
                val nextPaidBy = updatedPaidByUserId ?: existing.paidBy
                val nextPaidName = ctx.activeMembers.firstOrNull { it.userId == nextPaidBy }?.displayName
                    ?: existing.paidByName
                familyRepository.addOrUpdateTransaction(
                    existing.copy(
                        title = transaction.title,
                        amount = transaction.amount,
                        transactionType = transaction.type,
                        categoryName = transaction.category.ifBlank { "Other" },
                        description = transaction.note,
                        paymentMethod = transaction.paymentMethod,
                        transactionDateMillis = transaction.dateMillis,
                        paidBy = nextPaidBy,
                        paidByName = nextPaidName,
                        customLabel = transaction.customLabel.trim()
                    )
                )
                triggerFamilyBackgroundSync()
                return@launch
            }
            MerchantCategoryRules.learn(transaction.title, transaction.upiId, transaction.category)
            repository.updateTransaction(
                transaction.copy(
                    categoryIconName = CategoryIconHelper.iconNameForCategory(transaction.category),
                    syncStatus = "PENDING_UPDATE"
                )
            )
            ZenithWidgetUpdater.requestAllUpdates(getApplication())
            triggerBackgroundSync()
        }
    }

    fun deleteTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            if (transaction.financeScope == FinanceScope.FAMILY) {
                val serverId = transaction.serverId ?: return@launch
                if (!canEditOrDeleteFamilyTransaction(transaction)) return@launch
                familyRepository.softDeleteTransaction(serverId)
                triggerFamilyBackgroundSync()
                return@launch
            }
            repository.deleteTransaction(transaction)
            ZenithWidgetUpdater.requestAllUpdates(getApplication())
            triggerBackgroundSync()
        }
    }

    fun importTransactions(transactions: List<TransactionEntity>) {
        viewModelScope.launch {
            transactions.forEach { tx ->
                repository.addTransaction(
                    tx.copy(
                        financeScope = FinanceScope.PERSONAL,
                        familyId = null,
                        createdByUserId = currentUserId,
                        serverId = tx.serverId ?: UUID.randomUUID().toString(),
                        syncStatus = "PENDING_CREATE"
                    )
                )
            }
            triggerBackgroundSync()
        }
    }

    fun restoreFullBackup(
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        goals: List<SavingsGoalEntity>
    ) {
        viewModelScope.launch {
            transactions.forEach {
                repository.addTransaction(
                    it.copy(
                        financeScope = FinanceScope.PERSONAL,
                        familyId = null,
                        createdByUserId = currentUserId,
                        serverId = it.serverId ?: UUID.randomUUID().toString(),
                        syncStatus = "PENDING_CREATE"
                    )
                )
            }
            budgets.forEach {
                repository.saveBudget(
                    it.copy(
                        financeScope = FinanceScope.PERSONAL,
                        familyId = null,
                        serverId = it.serverId ?: UUID.randomUUID().toString(),
                        syncStatus = "PENDING_CREATE"
                    )
                )
            }
            goals.forEach {
                repository.saveSavingsGoal(
                    it.copy(
                        financeScope = FinanceScope.PERSONAL,
                        familyId = null,
                        serverId = it.serverId ?: UUID.randomUUID().toString(),
                        syncStatus = "PENDING_CREATE"
                    )
                )
            }
            triggerBackgroundSync()
        }
    }

    fun saveBudget(
        categoryName: String,
        limit: Double,
        periodType: String = "MONTHLY",
        customPeriodName: String = "",
        budgetId: Long = 0,
        budgetServerId: String? = null
    ) {
        viewModelScope.launch {
            val ctx = _financialContext.value
            if (ctx.isFamilyModeActive && !ctx.activeFamilyId.isNullOrBlank()) {
                if (ctx.membershipRole?.canAdmin() != true) return@launch
                val famId = ctx.activeFamilyId
                val existing = when {
                    !budgetServerId.isNullOrBlank() -> familyRepository.getBudgetById(budgetServerId)
                    budgetId != 0L -> uiState.value.budgets.firstOrNull { it.id == budgetId }?.serverId?.let {
                        familyRepository.getBudgetById(it)
                    }
                    else -> null
                }
                val targetMonth = existing?.monthYear?.takeIf { it.isNotBlank() } ?: currentMonthYear
                val id = existing?.id ?: UUID.nameUUIDFromBytes(
                    "fambud_${famId}_${categoryName.trim().lowercase()}_${targetMonth}_${periodType}".toByteArray()
                ).toString()
                familyRepository.saveBudget(
                    id = id,
                    familyId = famId,
                    categoryId = existing?.categoryId,
                    categoryName = categoryName,
                    monthlyLimit = limit,
                    monthYear = targetMonth,
                    periodType = periodType,
                    updatedBy = currentUserId,
                    customPeriodName = customPeriodName
                )
                if (categoryName.equals("Overall", ignoreCase = true)) {
                    familyRepository.updateLocalMonthlyBudgetLimit(famId, limit)
                    ctx.activeFamily?.let { fam ->
                        _financialContext.value = _financialContext.value.copy(
                            activeFamily = fam.copy(monthlyBudgetLimit = limit.coerceAtLeast(0.0))
                        )
                    }
                    if (SupabaseClientConfig.isConfigured) {
                        FamilySupabaseClient.updateFamilyMonthlyBudgetLimit(famId, limit)
                    }
                }
                triggerFamilyBackgroundSync()
                return@launch
            }

            val existing = if (budgetId > 0L) repository.getBudgetById(budgetId) else null
            val preservedServerId = existing?.serverId ?: UUID.randomUUID().toString()
            val status = if (existing?.serverId != null) "PENDING_UPDATE" else "PENDING_CREATE"

            repository.saveBudget(
                BudgetEntity(
                    id = budgetId,
                    categoryName = categoryName,
                    monthlyLimit = limit,
                    monthYear = existing?.monthYear?.takeIf { it.isNotBlank() } ?: currentMonthYear,
                    periodType = periodType,
                    customPeriodName = customPeriodName,
                    financeScope = FinanceScope.PERSONAL,
                    familyId = null,
                    serverId = preservedServerId,
                    syncStatus = status,
                    updatedAt = System.currentTimeMillis()
                )
            )
            triggerBackgroundSync()
        }
    }

    fun saveBudgetEntity(budget: BudgetEntity) {
        viewModelScope.launch {
            val ctx = _financialContext.value
            if (budget.financeScope == FinanceScope.FAMILY || ctx.isFamilyModeActive) {
                if (ctx.membershipRole?.canAdmin() != true) return@launch
                val famId = budget.familyId ?: ctx.activeFamilyId ?: return@launch
                val targetId = budget.serverId ?: UUID.nameUUIDFromBytes(
                    "fambud_${famId}_${budget.categoryName.trim().lowercase()}_${budget.monthYear}_${budget.periodType}".toByteArray()
                ).toString()
                familyRepository.saveBudget(
                    id = targetId,
                    familyId = famId,
                    categoryId = null,
                    categoryName = budget.categoryName,
                    monthlyLimit = budget.monthlyLimit,
                    monthYear = budget.monthYear,
                    periodType = budget.periodType,
                    updatedBy = currentUserId,
                    customPeriodName = budget.customPeriodName
                )
                triggerFamilyBackgroundSync()
                return@launch
            }
            val serverId = budget.serverId ?: UUID.randomUUID().toString()
            val status = if (budget.serverId != null) "PENDING_UPDATE" else "PENDING_CREATE"
            repository.saveBudget(
                budget.copy(
                    financeScope = FinanceScope.PERSONAL,
                    familyId = null,
                    serverId = serverId,
                    syncStatus = status,
                    updatedAt = System.currentTimeMillis()
                )
            )
            triggerBackgroundSync()
        }
    }

    fun deleteBudget(budget: BudgetEntity) {
        viewModelScope.launch {
            if (budget.financeScope == FinanceScope.FAMILY) {
                if (_financialContext.value.membershipRole?.canAdmin() != true) return@launch
                val serverId = budget.serverId ?: return@launch
                familyRepository.softDeleteBudget(serverId)
                triggerFamilyBackgroundSync()
                return@launch
            }
            repository.deleteBudget(budget.copy(syncStatus = "PENDING_DELETE", isDeleted = true))
            triggerBackgroundSync()
        }
    }

    fun saveSavingsGoal(
        title: String,
        targetAmount: Double,
        currentAmount: Double,
        goalId: Long = 0
    ) {
        viewModelScope.launch {
            val existing = if (goalId > 0L) repository.getGoalById(goalId) else null
            val serverId = existing?.serverId ?: UUID.randomUUID().toString()
            val status = if (existing?.serverId != null) "PENDING_UPDATE" else "PENDING_CREATE"
            repository.saveSavingsGoal(
                SavingsGoalEntity(
                    id = goalId,
                    title = title,
                    targetAmount = targetAmount,
                    currentAmount = currentAmount,
                    financeScope = FinanceScope.PERSONAL,
                    familyId = null,
                    serverId = serverId,
                    syncStatus = status,
                    updatedAt = System.currentTimeMillis()
                )
            )
            triggerBackgroundSync()
        }
    }

    fun saveSavingsGoalEntity(goal: SavingsGoalEntity) {
        viewModelScope.launch {
            val serverId = goal.serverId ?: UUID.randomUUID().toString()
            val status = if (goal.serverId != null) "PENDING_UPDATE" else "PENDING_CREATE"
            repository.saveSavingsGoal(
                goal.copy(
                    financeScope = FinanceScope.PERSONAL,
                    familyId = null,
                    serverId = serverId,
                    syncStatus = status,
                    updatedAt = System.currentTimeMillis()
                )
            )
            triggerBackgroundSync()
        }
    }

    fun deleteSavingsGoal(goal: SavingsGoalEntity) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(goal.copy(syncStatus = "PENDING_DELETE", isDeleted = true))
            triggerBackgroundSync()
        }
    }

    fun updateGoalDeposit(goal: SavingsGoalEntity, addedAmount: Double) {
        viewModelScope.launch {
            val serverId = goal.serverId ?: UUID.randomUUID().toString()
            val status = if (goal.serverId != null) "PENDING_UPDATE" else "PENDING_CREATE"
            val updated = goal.copy(
                currentAmount = goal.currentAmount + addedAmount,
                serverId = serverId,
                syncStatus = status,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveSavingsGoal(updated)
            triggerBackgroundSync()
        }
    }

    fun addCategory(name: String, colorHex: String) {
        viewModelScope.launch {
            val ctx = _financialContext.value
            if (ctx.isFamilyModeActive && !ctx.activeFamilyId.isNullOrBlank()) {
                if (ctx.membershipRole?.canAdmin() != true) return@launch
                familyRepository.addCategory(
                    familyId = ctx.activeFamilyId,
                    name = name,
                    iconName = "Star",
                    colorHex = colorHex,
                    type = TransactionType.EXPENSE,
                    createdBy = currentUserId
                )
                triggerFamilyBackgroundSync()
                return@launch
            }
            repository.addCategory(
                CategoryEntity(
                    name = name,
                    iconName = "Star",
                    colorHex = colorHex,
                    type = TransactionType.EXPENSE,
                    isDefault = false
                )
            )
        }
    }

    // --- AUTO-PAY & RECURRING BILL REMINDER METHODS ---
    fun saveAutoPayReminder(
        title: String,
        amount: Double,
        category: String,
        paymentMethod: String,
        frequency: String = "MONTHLY",
        dueDayOfMonth: Int = 1,
        nextDueDateMillis: Long = System.currentTimeMillis(),
        isAutoDebit: Boolean = true,
        reminderDaysBefore: Int = 2,
        notes: String = "",
        reminderId: Long = 0L
    ) {
        viewModelScope.launch {
            val existing = if (reminderId > 0L) repository.getAutoPayReminderById(reminderId) else null
            val preservedServerId = existing?.serverId ?: UUID.randomUUID().toString()
            val status = if (existing?.serverId != null) "PENDING_UPDATE" else "PENDING_CREATE"

            val reminder = AutoPayReminderEntity(
                id = reminderId,
                title = title.trim(),
                amount = amount,
                category = category,
                paymentMethod = paymentMethod,
                frequency = frequency,
                dueDayOfMonth = dueDayOfMonth,
                nextDueDateMillis = nextDueDateMillis,
                isAutoDebit = isAutoDebit,
                reminderDaysBefore = reminderDaysBefore,
                financeScope = FinanceScope.PERSONAL,
                familyId = null,
                isPaused = existing?.isPaused ?: false,
                lastPaidDateMillis = existing?.lastPaidDateMillis,
                notes = notes.trim(),
                serverId = preservedServerId,
                syncStatus = status,
                updatedAt = System.currentTimeMillis()
            )
            repository.saveAutoPayReminder(reminder)
            ZenithWidgetUpdater.requestAllUpdates(getApplication())
            viewModelScope.launch(Dispatchers.IO) {
                ReminderAlertEngine.checkAndNotify(getApplication())
            }
            triggerBackgroundSync()
        }
    }

    fun deleteAutoPayReminder(reminder: AutoPayReminderEntity) {
        viewModelScope.launch {
            repository.deleteAutoPayReminder(reminder)
            ZenithWidgetUpdater.requestAllUpdates(getApplication())
            triggerBackgroundSync()
        }
    }

    fun togglePauseAutoPayReminder(reminder: AutoPayReminderEntity) {
        viewModelScope.launch {
            repository.togglePauseAutoPayReminder(reminder.id, !reminder.isPaused)
            triggerBackgroundSync()
        }
    }

    fun markAutoPayPaidAndLogTransaction(reminder: AutoPayReminderEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val tx = TransactionEntity(
                title = reminder.title,
                amount = reminder.amount,
                type = TransactionType.EXPENSE,
                category = reminder.category,
                categoryIconName = CategoryIconHelper.iconNameForCategory(reminder.category),
                paymentMethod = reminder.paymentMethod,
                dateMillis = now,
                note = if (reminder.notes.isNotBlank()) "Auto-Pay: ${reminder.notes}" else "Auto-Pay: ${reminder.title}",
                financeScope = FinanceScope.PERSONAL,
                familyId = null,
                createdByUserId = currentUserId,
                serverId = UUID.randomUUID().toString(),
                syncStatus = "PENDING_CREATE",
                updatedAt = now
            )
            repository.insertTransaction(tx)

            val cal = Calendar.getInstance().apply { timeInMillis = reminder.nextDueDateMillis }
            when (reminder.frequency.uppercase()) {
                "WEEKLY" -> cal.add(Calendar.WEEK_OF_YEAR, 1)
                "QUARTERLY" -> {
                    cal.add(Calendar.MONTH, 3)
                    cal.set(Calendar.DAY_OF_MONTH, reminder.dueDayOfMonth.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
                }
                "YEARLY" -> {
                    cal.add(Calendar.YEAR, 1)
                    cal.set(Calendar.DAY_OF_MONTH, reminder.dueDayOfMonth.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
                }
                "ONE_TIME" -> repository.togglePauseAutoPayReminder(reminder.id, true)
                else -> {
                    cal.add(Calendar.MONTH, 1)
                    cal.set(Calendar.DAY_OF_MONTH, reminder.dueDayOfMonth.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
                }
            }
            val nextDate = cal.timeInMillis
            repository.markAutoPayPaid(reminder.id, nextDate, now)
            triggerBackgroundSync()
        }
    }

    // --- LIVE AI VOICE ASSISTANT (Gemini Live) & OFFLINE FALLBACK ---
    private val liveToolHost = object : ZenithLiveToolHost {
        override val currencySymbol: String get() = _currencySymbol.value
        override val financialContext: FinancialContext get() = _financialContext.value
        override val allTransactions: List<TransactionEntity> get() = uiState.value.allTransactions
        override val budgets: List<BudgetEntity> get() = uiState.value.budgets
        override val savingsGoals: List<SavingsGoalEntity> get() = uiState.value.savingsGoals
        override val autoPayReminders: List<AutoPayReminderEntity> get() = uiState.value.autoPayReminders
        override val txAttributionByServerId: Map<String, FamilyTxAttribution>
            get() = uiState.value.txAttributionByServerId
        override val confirmThreshold: Double get() = _liveConfirmThreshold.value

        override fun addTransaction(
            title: String,
            amount: Double,
            type: TransactionType,
            category: String,
            paymentMethod: String,
            note: String
        ) {
            this@CashFlowViewModel.addTransaction(
                title = title,
                amount = amount,
                type = type,
                category = category,
                paymentMethod = paymentMethod,
                note = note
            )
        }

        override fun saveBudget(categoryName: String, limit: Double, periodType: String) {
            this@CashFlowViewModel.saveBudget(
                categoryName = categoryName,
                limit = limit,
                periodType = periodType
            )
        }

        override fun createSavingsGoal(title: String, targetAmount: Double) {
            this@CashFlowViewModel.saveSavingsGoal(
                title = title,
                targetAmount = targetAmount,
                currentAmount = 0.0
            )
        }

        override fun depositSavingsGoal(goal: SavingsGoalEntity, amount: Double) {
            this@CashFlowViewModel.updateGoalDeposit(goal, amount)
        }

        override fun addBillReminder(
            title: String,
            amount: Double,
            category: String,
            dueDayOfMonth: Int,
            frequency: String,
            isAutoDebit: Boolean
        ) {
            val cal = Calendar.getInstance()
            val clampedDay = dueDayOfMonth.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
            if (cal.get(Calendar.DAY_OF_MONTH) > clampedDay) {
                cal.add(Calendar.MONTH, 1)
            }
            cal.set(Calendar.DAY_OF_MONTH, clampedDay.coerceIn(1, cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            this@CashFlowViewModel.saveAutoPayReminder(
                title = title,
                amount = amount,
                category = category,
                paymentMethod = _defaultPaymentMethod.value,
                frequency = frequency,
                dueDayOfMonth = dueDayOfMonth,
                nextDueDateMillis = cal.timeInMillis,
                isAutoDebit = isAutoDebit
            )
        }

        override fun markBillPaid(reminder: AutoPayReminderEntity) {
            this@CashFlowViewModel.markAutoPayPaidAndLogTransaction(reminder)
        }

        override fun deleteTransaction(tx: TransactionEntity) {
            this@CashFlowViewModel.deleteTransactionWithReceipt(tx)
        }

        override fun undoDeleteTransaction(tx: TransactionEntity) {
            this@CashFlowViewModel.undoDeleteTransaction(tx)
        }

        override fun navigate(
            screen: String,
            filterCategory: String?,
            filterQuery: String?,
            filterType: TransactionType?
        ) {
            when (screen.lowercase()) {
                "home" -> setTab(0)
                "activity", "transactions" -> {
                    if (filterCategory != null) setFilterCategory(filterCategory)
                    if (filterQuery != null) setSearchQuery(filterQuery)
                    if (filterType != null) setFilterType(filterType)
                    setTab(1)
                }
                "budgets", "goals" -> setTab(2)
                "analytics", "insights" -> setTab(3)
                "profile", "settings" -> setTab(4)
                else -> _liveToolNavigationEvents.tryEmit(screen.lowercase())
            }
        }

        override fun setBalanceHidden(hidden: Boolean) {
            if (_isBalanceHidden.value != hidden) {
                toggleBalanceHidden()
            }
        }

        override fun switchMode(mode: FinancialMode): Boolean = selectFinancialMode(mode)

        override fun updateTransaction(updated: TransactionEntity) {
            this@CashFlowViewModel.updateTransaction(updated)
        }

        override fun deleteBudget(budget: BudgetEntity) {
            this@CashFlowViewModel.deleteBudget(budget)
        }

        override fun updateSavingsGoalTarget(goal: SavingsGoalEntity, newTarget: Double) {
            this@CashFlowViewModel.saveSavingsGoalEntity(
                goal.copy(
                    targetAmount = newTarget,
                    updatedAt = System.currentTimeMillis(),
                    syncStatus = if (goal.serverId != null) "PENDING_UPDATE" else "PENDING_CREATE"
                )
            )
        }

        override fun deleteSavingsGoal(goal: SavingsGoalEntity) {
            this@CashFlowViewModel.deleteSavingsGoal(goal)
        }

        override fun togglePauseBill(reminder: AutoPayReminderEntity, paused: Boolean) {
            if (reminder.isPaused != paused) {
                this@CashFlowViewModel.togglePauseAutoPayReminder(reminder)
            }
        }

        override fun deleteBill(reminder: AutoPayReminderEntity) {
            this@CashFlowViewModel.deleteAutoPayReminder(reminder)
        }

        override fun createCategory(name: String, colorHex: String) {
            this@CashFlowViewModel.addCategory(name, colorHex)
        }

        override fun getSettingsSnapshot(): Map<String, String> = mapOf(
            "theme_mode" to when {
                !_isDarkMode.value -> "LIGHT"
                _isOledBlack.value -> "OLED_BLACK"
                else -> "OBSIDIAN_NAVY"
            },
            "accent_color" to _accentPreset.value.name,
            "font_preset" to _fontPreset.value.name,
            "motion_speed" to _motionSpec.value.name,
            "card_density" to _cardDensity.value.name,
            "currency" to _currencySymbol.value,
            "number_format" to _numberFormatStyle.value.name,
            "default_start_tab" to _defaultStartTab.value.toString(),
            "default_payment_method" to _defaultPaymentMethod.value,
            "budget_alert_threshold_pct" to _budgetAlertThresholdPct.value.toString(),
            "haptics_enabled" to _isHapticsEnabled.value.toString(),
            "notifications_enabled" to _isNotificationsEnabled.value.toString(),
            "mask_balances_on_launch" to _maskBalancesOnLaunch.value.toString(),
            "recents_privacy_enabled" to _recentsPrivacyEnabled.value.toString(),
            "upi_auto_detection_enabled" to _isUpiAutoDetectionEnabled.value.toString(),
            "upi_instant_auto_save_enabled" to _isUpiInstantAutoSaveEnabled.value.toString(),
            "family_feature_enabled" to _financialContext.value.isFamilyEnabled.toString(),
            "live_voice_persona" to _liveVoiceName.value.name,
            "live_captions_enabled" to _liveShowCaptions.value.toString(),
            "live_confirm_threshold" to _liveConfirmThreshold.value.toLong().toString(),
            "balance_hidden" to _isBalanceHidden.value.toString(),
            "display_name" to currentUserName
        )

        override fun applySetting(key: String, rawValue: String): com.zenith.app.data.ai.live.SettingChangeOutcome? {
            val clean = rawValue.trim()
            val asBool = when (clean.lowercase()) {
                "true", "on", "yes", "enable", "enabled", "1" -> true
                "false", "off", "no", "disable", "disabled", "0" -> false
                else -> null
            }
            return when (key.lowercase()) {
                "theme_mode" -> {
                    val oldRaw = when {
                        !_isDarkMode.value -> "LIGHT"
                        _isOledBlack.value -> "OLED_BLACK"
                        else -> "OBSIDIAN_NAVY"
                    }
                    val target = when (clean.uppercase()) {
                        "LIGHT", "DAY", "WHITE" -> "LIGHT"
                        "OLED", "OLED_BLACK", "BLACK", "PURE_BLACK" -> "OLED_BLACK"
                        "DARK", "OBSIDIAN", "OBSIDIAN_NAVY", "NAVY" -> "OBSIDIAN_NAVY"
                        else -> return null
                    }
                    when (target) {
                        "LIGHT" -> setDarkMode(false)
                        "OLED_BLACK" -> { setDarkMode(true); setOledBlack(true) }
                        else -> { setDarkMode(true); setOledBlack(false) }
                    }
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Theme", oldRaw, target, oldRaw)
                }
                "accent_color" -> {
                    val old = _accentPreset.value
                    val next = com.zenith.app.ui.theme.ZenithAccentPreset.entries.firstOrNull {
                        it.name.equals(clean, true) || it.displayName.equals(clean, true)
                    } ?: when (clean.lowercase()) {
                        "zuppi", "lime", "zuppi lime", "neon green" -> com.zenith.app.ui.theme.ZenithAccentPreset.ZUPPI_LIME
                        "ocean", "blue" -> com.zenith.app.ui.theme.ZenithAccentPreset.CYAN
                        "purple", "violet" -> com.zenith.app.ui.theme.ZenithAccentPreset.ROSHZEN
                        "gold", "yellow" -> com.zenith.app.ui.theme.ZenithAccentPreset.AMBER
                        else -> null
                    } ?: return null
                    setAccentPreset(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Accent Color", old.displayName, next.displayName, old.name)
                }
                "font_preset" -> {
                    val old = _fontPreset.value
                    val next = ZenithFontPreset.entries.firstOrNull {
                        it.name.equals(clean, true) || it.label.equals(clean, true)
                    } ?: when (clean.lowercase()) {
                        "inter", "sans" -> ZenithFontPreset.ZENITH_SANS
                        "mono", "monospace", "code" -> ZenithFontPreset.TECHNICAL
                        "serif", "classic" -> ZenithFontPreset.EDITORIAL
                        else -> return null
                    }
                    setFontPreset(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("App Font", old.label, next.label, old.name)
                }
                "motion_speed" -> {
                    val old = _motionSpec.value
                    val next = ZenithMotionSpec.entries.firstOrNull {
                        it.name.equals(clean, true) || it.label.equals(clean, true)
                    } ?: return null
                    setMotionSpec(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Motion", old.label, next.label, old.name)
                }
                "card_density" -> {
                    val old = _cardDensity.value
                    val next = ZenithCardDensity.entries.firstOrNull {
                        it.name.equals(clean, true) || it.label.equals(clean, true)
                    } ?: return null
                    setCardDensity(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Card Density", old.label, next.label, old.name)
                }
                "currency" -> {
                    val old = _currencySymbol.value
                    val next = when (clean.uppercase()) {
                        "INR", "RUPEE", "RUPEES", "₹" -> "₹"
                        "USD", "DOLLAR", "DOLLARS", "$" -> "$"
                        "EUR", "EURO", "EUROS", "€" -> "€"
                        "GBP", "POUND", "POUNDS", "£" -> "£"
                        "JPY", "YEN", "¥" -> "¥"
                        else -> return null
                    }
                    setCurrency(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Currency", old, next, old)
                }
                "number_format" -> {
                    val old = _numberFormatStyle.value
                    val next = when (clean.uppercase()) {
                        "INDIAN", "LAKHS", "CRORES", "IN" -> NumberFormatStyle.INDIAN
                        "INTERNATIONAL", "GLOBAL", "US", "STANDARD" -> NumberFormatStyle.INTERNATIONAL
                        else -> return null
                    }
                    setNumberFormatStyle(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Number Format", old.name, next.name, old.name)
                }
                "default_start_tab" -> {
                    val names = listOf("Home", "Activity", "Budgets", "Analytics")
                    val oldIdx = _defaultStartTab.value.coerceIn(0, 3)
                    val nextIdx = when (clean.lowercase()) {
                        "0", "home" -> 0
                        "1", "activity", "transactions" -> 1
                        "2", "budgets", "goals" -> 2
                        "3", "analytics", "insights" -> 3
                        else -> return null
                    }
                    setDefaultStartTab(nextIdx)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Start Tab", names[oldIdx], names[nextIdx], oldIdx.toString())
                }
                "default_payment_method" -> {
                    val old = _defaultPaymentMethod.value
                    val next = when (clean.lowercase()) {
                        "upi", "gpay", "phonepe", "paytm" -> "UPI"
                        "cash" -> "Cash"
                        "credit card", "credit" -> "Credit Card"
                        "debit card", "debit" -> "Debit Card"
                        "bank transfer", "bank" -> "Bank Transfer"
                        else -> clean
                    }
                    setDefaultPaymentMethod(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Payment Method", old, next, old)
                }
                "budget_alert_threshold_pct" -> {
                    val old = _budgetAlertThresholdPct.value
                    val next = clean.removeSuffix("%").toIntOrNull()?.coerceIn(50, 100) ?: return null
                    setBudgetAlertThresholdPct(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Alert Threshold", "$old%", "$next%", old.toString())
                }
                "haptics_enabled" -> {
                    val v = asBool ?: return null
                    val old = _isHapticsEnabled.value
                    setHapticsEnabled(v)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Haptics", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "notifications_enabled" -> {
                    val v = asBool ?: return null
                    val old = _isNotificationsEnabled.value
                    setNotificationsEnabled(v)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Notifications", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "mask_balances_on_launch" -> {
                    val v = asBool ?: return null
                    val old = _maskBalancesOnLaunch.value
                    setMaskBalancesOnLaunch(v)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Mask on Launch", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "recents_privacy_enabled" -> {
                    val v = asBool ?: return null
                    val old = _recentsPrivacyEnabled.value
                    setRecentsPrivacyEnabled(v)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Recents Blur", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "upi_auto_detection_enabled" -> {
                    val v = asBool ?: return null
                    val old = _isUpiAutoDetectionEnabled.value
                    setUpiAutoDetectionEnabled(v)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("UPI Detection", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "upi_instant_auto_save_enabled" -> {
                    val v = asBool ?: return null
                    val old = _isUpiInstantAutoSaveEnabled.value
                    setUpiInstantAutoSaveEnabled(v)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("UPI Auto-Save", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "family_feature_enabled" -> {
                    val v = asBool ?: return null
                    val old = _financialContext.value.isFamilyEnabled
                    setFamilyFeatureEnabled(v)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Family Feature", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "live_voice_persona" -> {
                    val old = _liveVoiceName.value
                    val next = LiveVoiceOption.fromName(clean)
                    _liveVoiceName.value = next
                    prefs.edit().putString("live_voice_name", next.name).apply()
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Voice Persona", old.displayLabel, next.displayLabel, old.name)
                }
                "live_captions_enabled" -> {
                    val v = asBool ?: return null
                    val old = _liveShowCaptions.value
                    if (old != v) toggleLiveCaptions()
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Live Captions", if (old) "On" else "Off", if (v) "On" else "Off", old.toString())
                }
                "live_confirm_threshold" -> {
                    val old = _liveConfirmThreshold.value
                    val next = clean.toDoubleOrNull()?.coerceAtLeast(0.0) ?: return null
                    setLiveConfirmThreshold(next)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Confirm Above", "${_currencySymbol.value}${old.toLong()}", "${_currencySymbol.value}${next.toLong()}", old.toString())
                }
                "balance_hidden" -> {
                    val v = asBool ?: return null
                    val old = _isBalanceHidden.value
                    if (old != v) toggleBalanceHidden()
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Balance Privacy", if (old) "Hidden" else "Visible", if (v) "Hidden" else "Visible", old.toString())
                }
                "display_name" -> {
                    if (clean.isBlank()) return null
                    val old = currentUserName
                    updateUserDisplayName(clean)
                    com.zenith.app.data.ai.live.SettingChangeOutcome("Display Name", old, clean, old)
                }
                "default_upi_app" -> {
                    val app = getApplication<Application>()
                    val installed = com.zenith.app.data.upi.UpiService.installedUpiApps(app)
                    val oldPkg = _defaultUpiAppPackage.value
                    val oldLabel = installed.firstOrNull { it.packageName == oldPkg }?.label ?: "System Chooser"
                    if (clean.equals("system", true) || clean.equals("chooser", true) || clean.equals("default", true)) {
                        setDefaultUpiAppPackage(null)
                        com.zenith.app.data.ai.live.SettingChangeOutcome("Default UPI App", oldLabel, "System Chooser", oldPkg ?: "system")
                    } else {
                        val match = installed.firstOrNull {
                            it.label.contains(clean, true) || it.packageName.contains(clean, true)
                        } ?: return null
                        setDefaultUpiAppPackage(match.packageName)
                        com.zenith.app.data.ai.live.SettingChangeOutcome("Default UPI App", oldLabel, match.label, oldPkg ?: "system")
                    }
                }
                else -> null
            }
        }

        override fun manageHomeWidget(action: String, widgetName: String?): String? {
            return when (action.uppercase()) {
                "RESET" -> {
                    resetHomeWidgetLayout()
                    "Reset all Home widgets to default"
                }
                "SHOW", "HIDE", "MOVE_UP", "MOVE_DOWN" -> {
                    val type = HomeWidgetType.entries.firstOrNull {
                        it.name.equals(widgetName, true) || it.title.equals(widgetName, true)
                    } ?: return null
                    when (action.uppercase()) {
                        "SHOW" -> { setHomeWidgetVisibility(type, true); "Shown ${type.title}" }
                        "HIDE" -> { setHomeWidgetVisibility(type, false); "Hidden ${type.title}" }
                        "MOVE_UP" -> { moveHomeWidget(type, -1); "Moved ${type.title} up" }
                        else -> { moveHomeWidget(type, 1); "Moved ${type.title} down" }
                    }
                }
                else -> null
            }
        }

        override fun runAppAction(action: String): String? {
            return when (action.lowercase()) {
                "sync_now" -> {
                    syncNow()
                    "Cloud sync started"
                }
                "clear_filters" -> {
                    setSearchQuery("")
                    setFilterCategory(null)
                    setFilterType(null)
                    setFilterLabel(null)
                    setFilterMemberId(null)
                    "Cleared all filters"
                }
                "generate_ai_advice" -> {
                    val txs = uiState.value.allTransactions.filter { !it.isDeleted }
                    val inc = txs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
                    val exp = txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                    val topCat = txs.filter { it.type == TransactionType.EXPENSE }
                        .groupBy { it.category }
                        .maxByOrNull { it.value.sumOf { t -> t.amount } }?.key ?: "Other"
                    generateAiCoachAdvice(inc, exp, topCat)
                    setTab(3)
                    "Generating AI Coach advice"
                }
                "check_updates" -> {
                    openUpdateModal()
                    "Checking for updates"
                }
                "open_widget_customizer" -> {
                    _pendingProfileModal.value = "widgets"
                    setTab(4)
                    "Opened widget customizer"
                }
                "open_export" -> {
                    _pendingProfileModal.value = "export"
                    setTab(4)
                    "Opened Export Data"
                }
                "open_backup" -> {
                    _pendingProfileModal.value = "backup"
                    setTab(4)
                    "Opened Backup & Restore"
                }
                "open_family_manage" -> {
                    _liveToolNavigationEvents.tryEmit("family_manage")
                    "Opened Family Manage"
                }
                "open_family_chat" -> {
                    _liveToolNavigationEvents.tryEmit("family_chat")
                    "Opened Family Chat"
                }
                "open_api_key_settings" -> {
                    openApiKeyDialog(fromVoiceButton = false)
                    "Opened API Key settings"
                }
                "pin_voice_widget" -> {
                    com.zenith.app.ui.components.requestPinVoiceLauncherWidget(getApplication())
                    "Opened widget pin prompt"
                }
                "minimize_voice" -> {
                    minimizeLiveVoiceOverlay()
                    "Minimized Voice Assistant"
                }
                "close_current_modal" -> {
                    _pendingProfileModal.value = "close"
                    _liveToolNavigationEvents.tryEmit("close_current_modal")
                    "Closed open modal"
                }
                else -> null
            }
        }

        override fun onNavigateRedirect() {
            minimizeLiveVoiceOverlay()
        }

        override fun onRequestEndSession(closeApp: Boolean, reason: String) {
            liveVoiceCoordinator.requestGracefulExit(closeApp = closeApp, reason = reason)
        }

        override fun onConfirmPendingAction(cardId: String?) =
            liveVoiceCoordinator.confirmLatestPendingCard(cardId)

        override fun onCancelPendingAction(cardId: String?) =
            liveVoiceCoordinator.cancelLatestPendingCard(cardId)

        override fun onClearConversation(scope: String) =
            liveVoiceCoordinator.clearConversation(scope)

        override val budgetAlertThresholdPct: Int
            get() = _budgetAlertThresholdPct.value

        override fun getPendingUpiSummary(): List<String> =
            pendingUpiDetections.value.map { "${it.payeeName} • ${_currencySymbol.value}${it.amount.toLong()}" }

        override fun managePendingUpi(action: String): String? {
            val list = pendingUpiDetections.value
            return when (action.uppercase()) {
                "LOG_LATEST" -> {
                    val first = list.firstOrNull() ?: return null
                    logPendingUpiDetection(first)
                    "Logged ${first.payeeName}"
                }
                "DISMISS_LATEST" -> {
                    val first = list.firstOrNull() ?: return null
                    dismissPendingUpiDetection(first)
                    "Dismissed ${first.payeeName}"
                }
                "DISMISS_ALL" -> {
                    if (list.isEmpty()) return null
                    dismissAllPendingUpiDetections()
                    "Dismissed ${list.size} alerts"
                }
                else -> null
            }
        }

        override fun getRecurringSuggestionsSummary(): List<String> =
            recurringSuggestions.value.map { "${it.title} • ${_currencySymbol.value}${it.amount.toLong()}" }

        override fun manageRecurringSuggestion(action: String, title: String?): String? {
            val target = recurringSuggestions.value.firstOrNull {
                title.isNullOrBlank() || it.title.contains(title, true)
            } ?: return null
            return when (action.uppercase()) {
                "ACCEPT" -> {
                    acceptRecurringSuggestion(target)
                    "Added ${target.title} bill"
                }
                "DISMISS" -> {
                    dismissRecurringSuggestion(target)
                    "Dismissed ${target.title}"
                }
                else -> null
            }
        }

        override fun applyActivityFilters(query: String?, type: TransactionType?, category: String?, clear: Boolean) {
            if (clear) {
                setSearchQuery("")
                setFilterType(null)
                setFilterCategory(null)
                setFilterLabel(null)
                setFilterMemberId(null)
            }
            if (query != null) setSearchQuery(query)
            if (type != null) setFilterType(type)
            if (category != null) setFilterCategory(category)
        }

        override fun openAppFeature(feature: String): String? = when (feature.lowercase()) {
            "scan_and_pay" -> { _liveToolNavigationEvents.tryEmit("scan_qr"); "Opened Scan & Pay" }
            "upi_pay" -> { _liveToolNavigationEvents.tryEmit("upi_pay"); "Opened UPI Pay" }
            "receipt_scanner" -> { _liveToolNavigationEvents.tryEmit("scan_receipt"); "Opened Receipt Scanner" }
            "quick_voice" -> { _liveToolNavigationEvents.tryEmit("quick_voice"); "Opened Quick Voice" }
            "add_transaction" -> { _liveToolNavigationEvents.tryEmit("manual_add"); "Opened Add Transaction" }
            "notification_apps" -> { _liveToolNavigationEvents.tryEmit("notification_apps"); "Opened Settings" }
            "family_setup" -> { _liveToolNavigationEvents.tryEmit("family_setup"); "Opened Family Setup" }
            "family_invite_qr" -> { _liveToolNavigationEvents.tryEmit("family_invite_qr"); "Opened Family QR" }
            "family_qr_scanner" -> { _liveToolNavigationEvents.tryEmit("family_qr_scanner"); "Opened Family Scanner" }
            "budgets_tab", "goals_tab", "autopay_tab" -> { setTab(2); "Opened Budgets & Goals" }
            else -> null
        }

        override fun sendFamilyMessage(text: String) {
            sendFamilyChatMessage(text)
        }
    }

    private val liveVoiceCoordinator: LiveVoiceCoordinator = LiveVoiceCoordinator(
        context = application,
        toolHost = liveToolHost,
        categoriesProvider = { uiState.value.categories.map { it.name } },
        userNameProvider = { currentUserName },
        screenContextProvider = {
            val tabName = when (_selectedTab.value) {
                0 -> "Home"
                1 -> "Activity"
                2 -> "Budgets & Goals"
                3 -> "Analytics"
                4 -> "Profile & Settings"
                else -> "Home"
            }
            val pendingAlerts = pendingUpiDetections.value.size
            val recs = recurringSuggestions.value.size
            "Active tab: $tabName; Pending UPI alerts: $pendingAlerts; Bill suggestions: $recs"
        },
        onFallbackToOffline = { switchLiveToOfflineVoice() },
        onEndSessionRequested = { closeApp ->
            _isLiveVoiceModeShowing.value = false
            _isLiveVoiceMinimized.value = false
            if (closeApp) {
                _exitAppEvents.tryEmit(Unit)
            }
        }
    )
    val liveVoiceState: StateFlow<LiveVoiceUiState> = liveVoiceCoordinator.uiState

    fun setLiveVoiceOption(option: LiveVoiceOption) {
        _liveVoiceName.value = option
        prefs.edit().putString("live_voice_name", option.name).apply()
        if (_isLiveVoiceModeShowing.value) {
            liveVoiceCoordinator.startSession(option, _liveAllowDevDirectKey.value)
        }
    }

    fun toggleLiveCaptions() {
        val next = !_liveShowCaptions.value
        _liveShowCaptions.value = next
        prefs.edit().putBoolean("live_show_captions", next).apply()
    }

    fun setLiveConfirmThreshold(amount: Double) {
        val safe = amount.coerceAtLeast(0.0)
        _liveConfirmThreshold.value = safe
        prefs.edit().putFloat("live_confirm_threshold", safe.toFloat()).apply()
    }

    fun setLiveAllowDevDirectKey(enabled: Boolean) {
        _liveAllowDevDirectKey.value = enabled
        prefs.edit().putBoolean("live_allow_dev_direct_key", enabled).apply()
    }

    fun getLiveVoiceAuthModeLabel(): String =
        GeminiLiveTokenProvider.describeAuthMode(getApplication(), _liveAllowDevDirectKey.value)

    fun openApiKeyDialog(fromVoiceButton: Boolean = false) {
        _apiKeyDialogFromVoice.value = fromVoiceButton
        _showApiKeyDialog.value = true
    }

    fun closeApiKeyDialog() {
        _showApiKeyDialog.value = false
        _apiKeyDialogFromVoice.value = false
    }

    fun saveUserGeminiKey(rawKey: String): Boolean {
        val ok = GeminiApiKeyStore.saveUserApiKey(rawKey)
        if (ok && _apiKeyDialogFromVoice.value) {
            _isLiveVoiceModeShowing.value = true
        }
        return ok
    }

    fun clearUserGeminiKey() {
        GeminiApiKeyStore.clearUserApiKey()
    }

    private var pendingVoiceContextPrompt: String? = null

    fun prewarmLiveVoiceNetwork() {
        liveVoiceCoordinator.prewarmNetwork()
    }

    fun startLiveVoiceSession(forceRestart: Boolean = false) {
        val contextPrompt = pendingVoiceContextPrompt
        pendingVoiceContextPrompt = null
        val currentState = liveVoiceCoordinator.uiState.value
        val hasResumableSession = currentState.isActive ||
            currentState.sessionState !is LiveSessionState.Idle ||
            currentState.transcriptHistory.isNotEmpty() ||
            currentState.activeActionCards.isNotEmpty()
        if (!forceRestart && hasResumableSession) {
            if (!contextPrompt.isNullOrBlank() && currentState.sessionState !is LiveSessionState.Error) {
                liveVoiceCoordinator.sendTextTurn(contextPrompt)
            }
            return
        }
        liveVoiceCoordinator.startSession(
            voice = _liveVoiceName.value,
            allowDevDirectKey = _liveAllowDevDirectKey.value,
            initialContextPrompt = contextPrompt
        )
    }

    fun toggleLiveVoiceMute() = liveVoiceCoordinator.toggleMute()
    fun sendLiveVoiceText(text: String) = liveVoiceCoordinator.sendTextTurn(text)
    fun confirmLiveVoiceCard(cardId: String) = liveVoiceCoordinator.confirmPendingCard(cardId)
    fun undoLiveVoiceCard(cardId: String) = liveVoiceCoordinator.undoLoggedCard(cardId)
    fun undoLiveSettingCard(cardId: String) = liveVoiceCoordinator.undoSettingCard(cardId)
    fun dismissLiveVoiceCard(cardId: String) = liveVoiceCoordinator.dismissCard(cardId)
    fun consumePendingProfileModal() { _pendingProfileModal.value = null }

    fun minimizeLiveVoiceOverlay() {
        if (_isLiveVoiceModeShowing.value) {
            _isLiveVoiceMinimized.value = true
        }
    }

    fun expandLiveVoiceOverlay() {
        if (_isLiveVoiceModeShowing.value) {
            _isLiveVoiceMinimized.value = false
        }
    }

    fun switchLiveToOfflineVoice() {
        liveVoiceCoordinator.stopSession()
        _isLiveVoiceModeShowing.value = false
        _isLiveVoiceMinimized.value = false
        _voiceDialogShowing.value = true
        _parsedVoice.value = null
        _voiceUserEditing.value = false
        _voiceChatMessages.value = emptyList()
    }

    fun closeLiveVoiceOverlay() {
        liveVoiceCoordinator.stopSession()
        _isLiveVoiceModeShowing.value = false
        _isLiveVoiceMinimized.value = false
    }

    fun openQuickVoiceEntry() {
        if (_isLiveVoiceModeShowing.value) {
            liveVoiceCoordinator.stopSession()
            _isLiveVoiceModeShowing.value = false
            _isLiveVoiceMinimized.value = false
        }
        pendingVoiceContextPrompt = null
        _voiceDialogShowing.value = true
        _parsedVoice.value = null
        _voiceUserEditing.value = false
        _voiceChatMessages.value = emptyList()
    }

    fun openVoiceDialog(contextPrompt: String? = null) {
        if (_isLiveVoiceModeShowing.value && _isLiveVoiceMinimized.value) {
            _isLiveVoiceMinimized.value = false
            if (!contextPrompt.isNullOrBlank()) {
                liveVoiceCoordinator.sendTextTurn(contextPrompt.trim())
            }
            return
        }
        val isOnline = GeminiLiveTokenProvider.isNetworkConnected(getApplication())
        val isRobolectric = android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        if (!isRobolectric && isOnline) {
            if (GeminiLiveTokenProvider.hasAnyKeyOrTokenCapability(_liveAllowDevDirectKey.value)) {
                pendingVoiceContextPrompt = contextPrompt?.takeIf { it.isNotBlank() }
                _voiceDialogShowing.value = false
                _isLiveVoiceMinimized.value = false
                _isLiveVoiceModeShowing.value = true
                return
            } else {
                // Public release / no key yet: invite user to paste their free Gemini key or continue offline
                pendingVoiceContextPrompt = null
                openApiKeyDialog(fromVoiceButton = true)
                return
            }
        }
        pendingVoiceContextPrompt = null
        _isLiveVoiceModeShowing.value = false
        _voiceDialogShowing.value = true
        _parsedVoice.value = null
        _voiceUserEditing.value = false
        _voiceChatMessages.value = emptyList()
    }

    fun closeVoiceDialog() {
        voiceRefineJob?.cancel()
        _voiceDialogShowing.value = false
        _voiceProcessing.value = false
        _parsedVoice.value = null
        _voiceUserEditing.value = false
    }

    fun resetVoiceParsed() {
        voiceRefineJob?.cancel()
        _parsedVoice.value = null
        _voiceProcessing.value = false
        _voiceUserEditing.value = false
    }

    fun markVoiceEditingStarted() {
        _voiceUserEditing.value = true
    }

    fun processVoicePrompt(promptText: String) {
        val trimmed = promptText.trim()
        if (trimmed.isBlank()) return

        voiceRefineJob?.cancel()
        val reqId = UUID.randomUUID().toString()
        _voiceUserEditing.value = false
        val instantPreParsed = GeminiAiService.fallbackParseVoiceCommand(trimmed).copy(requestId = reqId)
        _parsedVoice.value = instantPreParsed
        val needsRemoteResolution = instantPreParsed.amount <= 0.0
        _voiceProcessing.value = needsRemoteResolution

        voiceRefineJob = viewModelScope.launch {
            try {
                val parsed = GeminiAiService.parseVoiceCommand(trimmed)
                // Preserve requestId so VoiceAiModal does not abruptly restart countdown on refinement
                if (parsed.amount > 0 && _parsedVoice.value?.requestId == reqId && !_voiceUserEditing.value) {
                    _parsedVoice.value = parsed.copy(requestId = reqId)
                }
            } catch (_: Exception) {
            } finally {
                if (needsRemoteResolution && _parsedVoice.value?.requestId == reqId) {
                    _voiceProcessing.value = false
                }
            }
        }
    }

    fun processAudioPrompt(audioBase64: String) {
        viewModelScope.launch {
            _voiceUserEditing.value = false
            _voiceProcessing.value = true
            val parsed = GeminiAiService.parseAudioCommand(audioBase64)
            _parsedVoice.value = parsed
            _voiceProcessing.value = false
        }
    }

    fun confirmVoiceExpense() {
        val parsed = _parsedVoice.value ?: return
        addTransaction(
            title = parsed.title,
            amount = parsed.amount,
            type = parsed.type,
            category = parsed.category,
            paymentMethod = parsed.paymentMethod,
            note = parsed.note
        )
        closeVoiceDialog()
    }

    fun confirmVoiceExpenseWithEdits(
        title: String,
        amount: Double,
        type: TransactionType = TransactionType.EXPENSE,
        category: String,
        paymentMethod: String
    ) {
        val parsed = _parsedVoice.value
        addTransaction(
            title = title.ifBlank { parsed?.title ?: (if (type == TransactionType.INCOME) "Income" else "Expense") },
            amount = if (amount > 0) amount else (parsed?.amount ?: 0.0),
            type = type,
            category = category.ifBlank { parsed?.category ?: (if (type == TransactionType.INCOME) "Salary & Income" else "Food & Dining") },
            paymentMethod = paymentMethod.ifBlank { parsed?.paymentMethod ?: "UPI" },
            note = parsed?.note ?: "Voice Entry"
        )
        closeVoiceDialog()
    }

    fun clearVoiceAssistantHistory() {
        _voiceChatMessages.value = emptyList()
        _parsedVoice.value = null
        _voiceUserEditing.value = false
        _latestAssistantResponse.value = null
    }

    fun openUpiDialog() {
        _upiDialogShowing.value = true
    }

    fun closeUpiDialog() {
        _upiDialogShowing.value = false
    }

    fun openUpiScanDialog() {
        _upiScanDialogShowing.value = true
    }

    fun closeUpiScanDialog() {
        _upiScanDialogShowing.value = false
    }

    fun openReceiptDialog() {
        _receiptDialogShowing.value = true
        _parsedReceipt.value = null
    }

    fun clearParsedReceipt() {
        _parsedReceipt.value = null
        _receiptProcessing.value = false
    }

    fun closeReceiptDialog() {
        _receiptDialogShowing.value = false
        _receiptProcessing.value = false
        _parsedReceipt.value = null
    }

    fun processReceiptText(sampleReceiptText: String) {
        viewModelScope.launch {
            _receiptProcessing.value = true
            val parsed = GeminiAiService.parseReceiptOcr(sampleReceiptText)
            _parsedReceipt.value = parsed
            _receiptProcessing.value = false
        }
    }

    fun processReceiptImage(imageBase64: String, ocrFallbackText: String = "") {
        viewModelScope.launch {
            _receiptProcessing.value = true
            val parsed = GeminiAiService.parseReceiptImage(
                imageBase64 = imageBase64,
                ocrFallbackText = ocrFallbackText
            )
            _parsedReceipt.value = parsed
            _receiptProcessing.value = false
        }
    }

    fun getReceiptForTransaction(transactionId: Long): Flow<ReceiptEntity?> = repository.getReceiptForTransaction(transactionId)
    fun getItemsForTransaction(transactionId: Long): Flow<List<ReceiptItemEntity>> = repository.getItemsForTransaction(transactionId)

    private fun parseReceiptDateMillis(dateStr: String, timeStr: String?): Long {
        val combined = listOfNotNull(dateStr.trim().takeIf { it.isNotBlank() && !it.equals("Today", true) }, timeStr?.trim()?.takeIf { it.isNotBlank() })
            .joinToString(" ")
        if (combined.isBlank()) return System.currentTimeMillis()
        val patterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd",
            "dd/MM/yyyy HH:mm:ss",
            "dd/MM/yyyy HH:mm",
            "dd/MM/yyyy",
            "dd-MM-yyyy HH:mm:ss",
            "dd-MM-yyyy HH:mm",
            "dd-MM-yyyy",
            "dd MMM yyyy HH:mm",
            "dd MMM yyyy",
            "MMM dd, yyyy"
        )
        for (pattern in patterns) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(combined)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }

    fun saveReceiptExpense(
        merchant: String,
        amount: Double,
        category: String,
        paymentMethod: String,
        dateStr: String,
        timeStr: String?,
        receiptNumber: String?,
        subtotal: Double,
        discount: Double,
        tax: Double,
        items: List<ReceiptItemEntity>,
        imageUri: String?,
        rawText: String?
    ) {
        val parsedDateMillis = parseReceiptDateMillis(dateStr, timeStr)
        val summaryNote = buildString {
            when {
                items.isNotEmpty() -> {
                    append("${items.size} item${if (items.size > 1) "s" else ""}")
                    if (!receiptNumber.isNullOrBlank()) append(" • Bill #$receiptNumber")
                    append(": ")
                    append(items.take(3).joinToString { it.name })
                }
                !receiptNumber.isNullOrBlank() -> append("Bill #$receiptNumber")
                else -> append("Scanned Bill")
            }
        }
        if (_financialContext.value.isFamilyModeActive) {
            val itemDetail = if (items.isNotEmpty()) {
                " | Items: " + items.take(6).joinToString("; ") { "${it.name} (${it.totalPrice})" }
            } else ""
            addTransaction(
                title = merchant.ifBlank { "Receipt Purchase" },
                amount = amount,
                type = TransactionType.EXPENSE,
                category = category,
                paymentMethod = paymentMethod,
                note = (summaryNote + itemDetail).take(450),
                dateMillis = parsedDateMillis,
                paidByUserId = currentUserId
            )
            closeReceiptDialog()
            return
        }
        viewModelScope.launch {
            val iconName = CategoryIconHelper.iconNameForCategory(category)

            val tx = TransactionEntity(
                title = merchant.ifBlank { "Receipt Purchase" },
                amount = amount,
                type = TransactionType.EXPENSE,
                category = category,
                categoryIconName = iconName,
                paymentMethod = paymentMethod,
                note = summaryNote,
                receiptImageUri = imageUri,
                financeScope = FinanceScope.PERSONAL,
                familyId = null,
                createdByUserId = currentUserId,
                dateMillis = parsedDateMillis,
                serverId = UUID.randomUUID().toString(),
                syncStatus = "PENDING_CREATE"
            )
            val txId: Long = repository.addTransaction(tx)
            val receipt = ReceiptEntity(
                transactionId = txId,
                merchantName = merchant.ifBlank { "Receipt Purchase" },
                receiptNumber = receiptNumber,
                receiptDate = dateStr,
                receiptTime = timeStr,
                subtotal = subtotal,
                discount = discount,
                tax = tax,
                total = amount,
                currency = _currencySymbol.value,
                paymentMethod = paymentMethod,
                imageUri = imageUri,
                rawText = rawText
            )
            val mappedItems = items.map { it.copy(transactionId = txId) }
            repository.saveReceiptWithItems(receipt, mappedItems)
            closeReceiptDialog()
            triggerBackgroundSync()
        }
    }

    fun updateTransactionAndReceipt(
        transaction: TransactionEntity,
        receipt: ReceiptEntity?,
        items: List<ReceiptItemEntity>
    ) {
        viewModelScope.launch {
            updateTransaction(transaction)
            if (receipt != null) {
                repository.updateReceiptWithItems(receipt, items)
            }
        }
    }

    /**
     * Soft-deletes immediately for responsive UI and holds off syncing until the Snackbar Undo window closes.
     */
    fun deleteTransactionWithReceipt(transaction: TransactionEntity) {
        viewModelScope.launch {
            if (transaction.financeScope == FinanceScope.FAMILY) {
                val serverId = transaction.serverId ?: return@launch
                if (!canEditOrDeleteFamilyTransaction(transaction)) return@launch
                familyRepository.softDeleteTransaction(serverId)
                return@launch
            }
            repository.softDeleteForUndo(transaction)
        }
    }

    fun commitDeletedTransaction() {
        viewModelScope.launch {
            repository.commitPendingUndoDeletes()
            if (_financialContext.value.isFamilyModeActive) {
                triggerFamilyBackgroundSync()
            } else {
                triggerBackgroundSync()
            }
        }
    }

    fun commitDeletedTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            if (transaction.financeScope == FinanceScope.FAMILY) {
                triggerFamilyBackgroundSync()
            } else {
                repository.commitPendingUndoDelete(transaction.id)
                triggerBackgroundSync()
            }
        }
    }

    fun undoDeleteTransaction(transaction: TransactionEntity) {
        viewModelScope.launch {
            if (transaction.financeScope == FinanceScope.FAMILY) {
                val serverId = transaction.serverId ?: return@launch
                familyRepository.restoreTransaction(serverId)
                triggerFamilyBackgroundSync()
                return@launch
            }
            repository.restoreTransaction(transaction)
            triggerBackgroundSync()
        }
    }

    fun confirmReceiptExpense() {
        val parsed = _parsedReceipt.value ?: return
        val itemsList = parsed.items.map {
            ReceiptItemEntity(
                transactionId = 0,
                name = it.name,
                quantity = it.quantity,
                unitPrice = it.unitPrice,
                totalPrice = it.totalPrice
            )
        }
        saveReceiptExpense(
            merchant = parsed.merchantName,
            amount = parsed.totalAmount,
            category = parsed.category,
            paymentMethod = parsed.paymentMethod,
            dateStr = parsed.dateString,
            timeStr = parsed.timeString,
            receiptNumber = parsed.receiptNumber,
            subtotal = parsed.subtotal,
            discount = parsed.discount,
            tax = parsed.tax,
            items = itemsList,
            imageUri = null,
            rawText = parsed.rawText
        )
    }

    fun generateAiCoachAdvice(totalIncome: Double, totalExpense: Double, topCat: String) {
        if (_aiCoachLoading.value) return
        viewModelScope.launch {
            _aiCoachLoading.value = true
            try {
                val advice = GeminiAiService.getFinancialCoachAdvice(
                    totalIncome = totalIncome,
                    totalExpense = totalExpense,
                    topExpenseCategory = topCat,
                    currencySymbol = _currencySymbol.value
                )
                _aiCoachAdvice.value = advice
            } finally {
                _aiCoachLoading.value = false
            }
        }
    }

    fun addScannedItem(barcodeValue: String, productName: String) {
        viewModelScope.launch {
            repository.addScannedItem(
                ScannedItemEntity(
                    barcodeValue = barcodeValue,
                    productName = productName
                )
            )
        }
    }

    fun deleteScannedItem(item: ScannedItemEntity) {
        viewModelScope.launch {
            repository.deleteScannedItem(item)
        }
    }

    fun openScannedBarcodeSheet(barcodeValue: String) {
        _scannedBarcodeValue.value = barcodeValue
        _isScannedBarcodeSheetShowing.value = true
    }

    fun closeScannedBarcodeSheet() {
        _isScannedBarcodeSheetShowing.value = false
        _scannedBarcodeValue.value = null
    }

    fun clearAllLocalData(alsoClearCloud: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = _financialContext.value
            if (ctx.isFamilyModeActive && !ctx.activeFamilyId.isNullOrBlank()) {
                val famId = ctx.activeFamilyId
                val isAdmin = ctx.membershipRole?.canAdmin() == true
                val clearedCloud = familyRepository.clearFamilyTransactionsEverywhere(
                    familyId = famId,
                    userId = currentUserId,
                    isAdmin = isAdmin,
                    alsoClearCloud = alsoClearCloud
                )
                if (clearedCloud && alsoClearCloud) {
                    familyRealtimeManager.emitCommittedEvent(
                        FamilyRealtimeBroadcastPayload(
                            event = FamilyRealtimeEvents.TRANSACTION_DELETED,
                            familyId = famId,
                            actorUserId = currentUserId
                        )
                    )
                }
                return@launch
            }

            val uid = authService.currentUser.value?.id ?: _userSupabaseId.value
            val isCloudSignedIn = !uid.isNullOrBlank() && syncEngine.isValidUuid(uid) && SupabaseClientConfig.isConfigured
            if (alsoClearCloud && isCloudSignedIn) {
                val cloudCleared = syncEngine.clearCloudPersonalLedger(uid)
                if (cloudCleared) {
                    repository.wipeLocalDatabase()
                    repository.reseedDefaultCategories()
                } else {
                    // Offline or cloud clear deferred: retain PENDING_DELETE tombstones so sync deletes cloud rows cleanly on reconnect without regaining
                    repository.markAllPersonalCloudDataPendingDelete()
                }
            } else {
                repository.wipeLocalDatabase()
                repository.reseedDefaultCategories()
            }
            MerchantCategoryRules.clear()
            PendingUpiDetectionStore.clearAll(getApplication())
            ZenithWidgetUpdater.requestAllUpdates(getApplication())
        }
    }

    fun exportTransactionsCsv(): String {
        val state = uiState.value
        val txs = state.allTransactions.ifEmpty { state.transactions }
        val isFamily = state.activeMode == FinancialMode.FAMILY
        val header = if (isFamily) {
            "Date,Title,Category,Type,Amount,PaymentMethod,EnteredBy,PaidBy,Note\n"
        } else {
            "Date,Title,Category,Type,Amount,PaymentMethod,Note\n"
        }
        val sb = StringBuilder(header)
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val esc = com.zenith.app.data.export.ExportImportService::escapeCsv
        txs.forEach { tx ->
            val dateStr = sdf.format(Date(tx.dateMillis))
            if (isFamily) {
                val attr = tx.serverId?.let { state.txAttributionByServerId[it] }
                val entered = attr?.createdByName ?: "Member"
                val paid = attr?.paidByName ?: entered
                sb.append(
                    listOf(
                        esc(dateStr), esc(tx.title), esc(tx.category), esc(tx.type.name),
                        tx.amount.toString(), esc(tx.paymentMethod), esc(entered), esc(paid), esc(tx.note)
                    ).joinToString(",")
                ).append('\n')
            } else {
                sb.append(
                    listOf(
                        esc(dateStr), esc(tx.title), esc(tx.category), esc(tx.type.name),
                        tx.amount.toString(), esc(tx.paymentMethod), esc(tx.note)
                    ).joinToString(",")
                ).append('\n')
            }
        }
        return sb.toString()
    }

    fun openUpdateModal() {
        refreshUpdateInstallPermission()
        _appUpdateState.value = _appUpdateState.value.copy(
            showHomePopup = false,
            hasPendingHomePopup = false
        )
        _showUpdateModal.value = true
        if (_appUpdateState.value.lastCheckedMillis == 0L) {
            checkForAppUpdates(force = false)
        }
    }

    fun openUpdatePopupFromBanner() {
        refreshUpdateInstallPermission()
        val state = _appUpdateState.value
        if (state.isUpdateAvailable && state.latestRelease != null) {
            _appUpdateState.value = state.copy(showHomePopup = true, hasPendingHomePopup = false)
        } else {
            openUpdateModal()
        }
    }

    fun openFullChangelogFromPopup() {
        _appUpdateState.value = _appUpdateState.value.copy(
            showHomePopup = false,
            hasPendingHomePopup = false
        )
        _showUpdateModal.value = true
    }

    fun onHomeReadyForUpdatePopup() {
        val current = _appUpdateState.value
        val latest = current.latestRelease ?: return
        if (!current.hasPendingHomePopup || current.showHomePopup || _showUpdateModal.value) return
        val now = System.currentTimeMillis()
        val skippedTag = prefs.getString(UpdateNotificationManager.KEY_SKIPPED_TAG, null)
        val snoozedTag = prefs.getString(UpdateNotificationManager.KEY_SNOOZED_TAG, null)
        val snoozedUntil = prefs.getLong(UpdateNotificationManager.KEY_SNOOZED_UNTIL, 0L)
        if (UpdateNotificationPolicy.shouldShowHomePopup(
                latestTag = latest.tagName,
                installedVersion = current.currentVersion,
                skippedTag = skippedTag,
                snoozedTag = snoozedTag,
                snoozedUntilMillis = snoozedUntil,
                shownInSessionTag = dismissedPopupTagThisSession,
                nowMillis = now,
                isPrerelease = latest.isPrerelease
            )
        ) {
            _appUpdateState.value = current.copy(
                showHomePopup = true,
                hasPendingHomePopup = false
            )
        } else {
            _appUpdateState.value = current.copy(hasPendingHomePopup = false)
        }
    }

    fun dismissHomeUpdatePopup() {
        val tag = _appUpdateState.value.latestRelease?.tagName
        if (!tag.isNullOrBlank()) {
            snoozeUpdatePrompt(tag)
        } else {
            _appUpdateState.value = _appUpdateState.value.copy(showHomePopup = false, hasPendingHomePopup = false)
        }
    }

    fun snoozeUpdatePrompt(tag: String) {
        val now = System.currentTimeMillis()
        dismissedPopupTagThisSession = tag
        prefs.edit()
            .putString(UpdateNotificationManager.KEY_SNOOZED_TAG, tag)
            .putLong(UpdateNotificationManager.KEY_SNOOZED_UNTIL, now + UpdateNotificationPolicy.SNOOZE_DURATION_MS)
            .apply()
        _appUpdateState.value = _appUpdateState.value.copy(
            showHomePopup = false,
            showHomeBanner = false,
            hasPendingHomePopup = false
        )
    }

    fun dismissUpdateModal() {
        _showUpdateModal.value = false
    }

    fun refreshUpdateInstallPermission() {
        val current = _appUpdateState.value
        if (current.needsInstallPermission && AppUpdateService.canInstallPackages(getApplication())) {
            _appUpdateState.value = current.copy(needsInstallPermission = false)
        }
    }

    fun checkForAppUpdatesOnLogin() {
        if (_appUpdateState.value.isChecking) return
        val now = System.currentTimeMillis()
        val lastCheck = prefs.getLong(UpdateNotificationManager.KEY_LAST_CHECK, 0L)
        if (!UpdateNotificationPolicy.shouldRunLoginCheck(lastCheck, now)) {
            val cachedLatest = _appUpdateState.value.latestRelease
            if (cachedLatest != null) {
                applyUpdateAvailabilityUiState(cachedLatest, queueHomePopup = true, nowMillis = now)
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            checkForAppUpdatesInternal(queueHomePopup = true, force = true)
        }
    }

    fun checkForAppUpdates(force: Boolean = true) {
        if (_appUpdateState.value.isChecking) return
        viewModelScope.launch(Dispatchers.IO) {
            checkForAppUpdatesInternal(queueHomePopup = false, force = force)
        }
    }

    private fun applyUpdateAvailabilityUiState(
        latest: com.zenith.app.data.update.AppReleaseEntry?,
        queueHomePopup: Boolean,
        nowMillis: Long
    ) {
        val current = _appUpdateState.value
        val currentVer = current.currentVersion
        val isNewer = UpdateNotificationPolicy.isStableNewerRelease(latest, currentVer)
        if (!isNewer || latest == null) {
            _appUpdateState.value = current.copy(
                isChecking = false,
                latestRelease = latest,
                isUpdateAvailable = false,
                showHomePopup = false,
                showHomeBanner = false,
                hasUnseenBadge = false,
                hasPendingHomePopup = false,
                downloadedApkPath = null,
                errorMessage = null
            )
            return
        }

        val skippedTag = prefs.getString(UpdateNotificationManager.KEY_SKIPPED_TAG, null)
        val snoozedTag = prefs.getString(UpdateNotificationManager.KEY_SNOOZED_TAG, null)
        val snoozedUntil = prefs.getLong(UpdateNotificationManager.KEY_SNOOZED_UNTIL, 0L)
        val showBadge = UpdateNotificationPolicy.shouldShowBadge(
            latestTag = latest.tagName,
            installedVersion = currentVer,
            skippedTag = skippedTag,
            isPrerelease = latest.isPrerelease
        )
        val showBanner = UpdateNotificationPolicy.shouldShowHomeBanner(
            latestTag = latest.tagName,
            installedVersion = currentVer,
            skippedTag = skippedTag,
            snoozedTag = snoozedTag,
            snoozedUntilMillis = snoozedUntil,
            nowMillis = nowMillis,
            isPrerelease = latest.isPrerelease
        )
        val shouldQueuePopup = queueHomePopup && UpdateNotificationPolicy.shouldShowHomePopup(
            latestTag = latest.tagName,
            installedVersion = currentVer,
            skippedTag = skippedTag,
            snoozedTag = snoozedTag,
            snoozedUntilMillis = snoozedUntil,
            shownInSessionTag = dismissedPopupTagThisSession,
            nowMillis = nowMillis,
            isPrerelease = latest.isPrerelease
        )

        _appUpdateState.value = current.copy(
            isChecking = false,
            latestRelease = latest,
            isUpdateAvailable = true,
            showHomeBanner = showBanner,
            hasUnseenBadge = showBadge,
            hasPendingHomePopup = shouldQueuePopup || current.hasPendingHomePopup,
            errorMessage = null
        )

        if (showBadge) {
            UpdateNotificationManager.postUpdateNotificationIfNeeded(getApplication(), latest, currentVer)
        }
    }

    private suspend fun checkForAppUpdatesInternal(queueHomePopup: Boolean, force: Boolean = true) {
        val now = System.currentTimeMillis()
        if (!force && now - _appUpdateState.value.lastCheckedMillis < 60_000L) return
        _appUpdateState.value = _appUpdateState.value.copy(isChecking = true, errorMessage = null)
        AppUpdateService.fetchReleases().fold(
            onSuccess = { (latest, mergedLog) ->
                prefs.edit().putLong(UpdateNotificationManager.KEY_LAST_CHECK, now).apply()
                _appUpdateState.value = _appUpdateState.value.copy(
                    upgradeLog = mergedLog,
                    lastCheckedMillis = now
                )
                applyUpdateAvailabilityUiState(latest, queueHomePopup = queueHomePopup, nowMillis = now)
            },
            onFailure = {
                _appUpdateState.value = _appUpdateState.value.copy(
                    isChecking = false,
                    errorMessage = "Unable to check for updates right now. Please try again later."
                )
            }
        )
    }

    fun downloadAndInstallUpdate() {
        val release = _appUpdateState.value.latestRelease ?: return
        if (_appUpdateState.value.isDownloading) return
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            _appUpdateState.value = _appUpdateState.value.copy(
                isDownloading = true,
                downloadProgress = 0f,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes,
                errorMessage = null
            )
            AppUpdateService.downloadApk(
                context = getApplication(),
                release = release,
                onProgress = { downloaded, total ->
                    val pct = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    _appUpdateState.value = _appUpdateState.value.copy(
                        downloadProgress = pct,
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                }
            ).fold(
                onSuccess = { apkFile ->
                    val canInstall = AppUpdateService.canInstallPackages(getApplication())
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isDownloading = false,
                        downloadProgress = 1f,
                        downloadedApkPath = apkFile.absolutePath,
                        needsInstallPermission = !canInstall
                    )
                    if (canInstall) {
                        withContext(Dispatchers.Main) {
                            AppUpdateService.launchApkInstaller(getApplication(), apkFile).onFailure { err ->
                                _appUpdateState.value = _appUpdateState.value.copy(
                                    errorMessage = err.message ?: "Unable to launch package installer"
                                )
                            }
                        }
                    }
                },
                onFailure = { err ->
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isDownloading = false,
                        errorMessage = err.message ?: "APK download failed"
                    )
                }
            )
        }
    }

    fun installDownloadedUpdate() {
        val path = _appUpdateState.value.downloadedApkPath ?: return
        val file = java.io.File(path)
        if (!file.exists()) {
            _appUpdateState.value = _appUpdateState.value.copy(
                downloadedApkPath = null,
                errorMessage = "Downloaded APK expired; please download again."
            )
            return
        }
        val app = getApplication<Application>()
        if (!AppUpdateService.canInstallPackages(app)) {
            _appUpdateState.value = _appUpdateState.value.copy(needsInstallPermission = true)
            AppUpdateService.openUnknownAppSourcesSettings(app)
            return
        }
        _appUpdateState.value = _appUpdateState.value.copy(needsInstallPermission = false)
        AppUpdateService.launchApkInstaller(app, file).onFailure { err ->
            _appUpdateState.value = _appUpdateState.value.copy(
                errorMessage = err.message ?: "Unable to launch package installer"
            )
        }
    }

    fun skipUpdateVersion(tag: String) {
        dismissedPopupTagThisSession = tag
        prefs.edit().putString(UpdateNotificationManager.KEY_SKIPPED_TAG, tag).apply()
        UpdateNotificationManager.cancelUpdateNotification(getApplication())
        _appUpdateState.value = _appUpdateState.value.copy(
            showHomePopup = false,
            showHomeBanner = false,
            hasUnseenBadge = false,
            hasPendingHomePopup = false
        )
        _showUpdateModal.value = false
    }
}

private data class BaseData(
    val transactions: List<TransactionEntity>,
    val categories: List<CategoryEntity>,
    val budgets: List<BudgetEntity>,
    val savingsGoals: List<SavingsGoalEntity>,
    val scannedItems: List<ScannedItemEntity>,
    val autoPayReminders: List<AutoPayReminderEntity> = emptyList(),
    val activeMode: FinancialMode = FinancialMode.PERSONAL,
    val activeFamily: FamilyInfo? = null,
    val activeFamilyMembers: List<FamilyMemberInfo> = emptyList(),
    val activeFamilyRole: FamilyRole? = null,
    val txAttributionByServerId: Map<String, FamilyTxAttribution> = emptyMap(),
    val familyMessages: List<FamilyMessageEntity> = emptyList()
)

private data class TxFilterParams(
    val search: String,
    val type: TransactionType?,
    val category: String?,
    val memberId: String?,
    val label: String?
)

private data class FilterState(
    val search: String,
    val type: TransactionType?,
    val category: String?,
    val memberId: String?,
    val currency: String,
    val tab: Int,
    val isBalanceHidden: Boolean,
    val label: String? = null,
    val isRealtimeConnected: Boolean = false
)

private data class VoiceState(
    val voiceShow: Boolean,
    val voiceProc: Boolean,
    val voiceParsed: ParsedVoiceExpense?,
    val voiceMessages: List<VoiceChatMessage>,
    val latestAssistantResponse: VoiceAssistantResponse?,
    val upiShow: Boolean,
    val upiScanShow: Boolean,
    val detectedPayment: ExtractedUpiPayment? = null
)

private data class AiState(
    val receiptShow: Boolean,
    val receiptProc: Boolean,
    val receiptParsed: ParsedReceipt?,
    val coachAdvice: String?,
    val coachLoading: Boolean
)

private data class ScannedItemState(
    val barcodeValue: String?,
    val sheetShowing: Boolean,
    val defaultPaymentMethod: String = "UPI",
    val budgetAlertThresholdPct: Int = 85
)
