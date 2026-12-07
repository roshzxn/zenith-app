package com.zenith.app.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.CategoryPredictionSource
import com.zenith.app.data.upi.ExtractedUpiPayment
import com.zenith.app.data.upi.PendingUpiDetectionStore
import com.zenith.app.data.upi.UpiAttemptEvent
import com.zenith.app.data.upi.UpiNotificationListenerService
import com.zenith.app.data.upi.UpiPaymentBus
import com.zenith.app.data.upi.UpiPaymentStatus
import com.zenith.app.data.upi.UpiService
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

enum class UpiModalStep {
    REDIRECT_CHOOSER,
    ANALYZING_RETURN,
    RETURN_CONFIRM_OR_FAILED,
    ENTER_EXPENSE
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UpiQrScanModal(
    currencySymbol: String = "₹",
    onDismiss: () -> Unit,
    onSaveTransaction: (
        title: String,
        amount: Double,
        category: String,
        upiId: String?,
        upiTransactionId: String?
    ) -> Unit = { _, _, _, _, _ -> },
    availableCategories: List<String> = emptyList(),
    onOpenScanReceipt: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()

    var modalStep by remember { mutableStateOf(UpiModalStep.REDIRECT_CHOOSER) }
    var awaitingUpiReturn by remember { mutableStateOf(false) }
    var autoRedirectAttempted by remember { mutableStateOf(false) }
    var launchStartedAt by remember { mutableStateOf(System.currentTimeMillis()) }
    var launchedAppName by remember { mutableStateOf("UPI app") }
    val modalOpenedAt = remember { System.currentTimeMillis() }

    // Transaction form states (ENTER_EXPENSE after returning from UPI app or Direct Entry)
    var enteredTitle by remember { mutableStateOf("UPI Payment") }
    var enteredAmount by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Food & Dining") }
    var detectedUtr by remember { mutableStateOf<String?>(null) }
    var detectedVpa by remember { mutableStateOf<String?>(null) }
    var detectedSourceApp by remember { mutableStateOf<String?>(null) }
    var amountError by remember { mutableStateOf<String?>(null) }
    var defaultUpiPackage by remember { mutableStateOf(UpiService.getDefaultUpiAppPackage(context)) }

    var hasUserEditedTitle by remember { mutableStateOf(false) }
    var hasManuallySelectedCategory by remember { mutableStateOf(false) }
    var isAiAnalyzing by remember { mutableStateOf(false) }
    var aiBadgeLabel by remember { mutableStateOf<String?>(null) }
    var failedAttempt by remember { mutableStateOf<UpiAttemptEvent?>(null) }
    var capturedPayment by remember { mutableStateOf<ExtractedUpiPayment?>(null) }
    var duplicateDetectedNotice by remember { mutableStateOf(false) }

    val hasNotificationAccess = remember { UpiNotificationListenerService.isPermissionGranted(context) }

    val categories = remember(availableCategories) {
        val base = listOf(
            "Food & Dining",
            "Shopping",
            "Transportation",
            "Bills & Utilities",
            "Entertainment",
            "Housing & Rent",
            "Healthcare",
            "Education",
            "Subscriptions",
            "Personal Care",
            "Travel",
            "Investments",
            "Other"
        )
        (base + availableCategories).distinct()
    }

    val installedUpiApps = remember { UpiService.installedUpiApps(context) }
    val isGPayInstalled = remember { UpiService.isGooglePayInstalled(context) }
    val isPhonePeInstalled = remember { UpiService.isPhonePeInstalled(context) }
    val isPaytmInstalled = remember { UpiService.isPaytmInstalled(context) }
    val isBhimInstalled = remember { UpiService.isBhimInstalled(context) }

    suspend fun applyDetectedPayment(payment: ExtractedUpiPayment) {
        capturedPayment = payment
        failedAttempt = null
        duplicateDetectedNotice = UpiPaymentBus.wasRecentlyRecorded(payment.amount, payment.upiTransactionId)
        if (enteredAmount.isBlank()) {
            enteredAmount = if (payment.amount % 1.0 == 0.0) {
                payment.amount.toInt().toString()
            } else {
                String.format(Locale.US, "%.2f", payment.amount)
            }
        }
        if (!hasUserEditedTitle && (enteredTitle == "UPI Payment" || enteredTitle.isBlank())) {
            enteredTitle = payment.payeeName.ifBlank { "UPI Payment" }
        }
        if (!payment.upiTransactionId.isNullOrBlank()) {
            detectedUtr = payment.upiTransactionId
        }
        if (!payment.upiId.isNullOrBlank()) {
            detectedVpa = payment.upiId
        }
        detectedSourceApp = payment.sourceApp

        isAiAnalyzing = true
        val analyzed = UpiTransactionIntelligence.analyzeUpiPayment(
            rawTitle = payment.payeeName,
            rawText = payment.rawText,
            vpa = payment.upiId,
            availableCategories = categories,
            isDebit = payment.isDebit,
            allowAi = true
        )
        if (!hasUserEditedTitle && analyzed.cleanTitle.isNotBlank()) {
            enteredTitle = analyzed.cleanTitle
        }
        if (!hasManuallySelectedCategory && analyzed.suggestedCategory.isNotBlank()) {
            selectedCategory = analyzed.suggestedCategory
        }
        aiBadgeLabel = when (analyzed.source) {
            CategoryPredictionSource.AI_MODEL -> "AI Suggested"
            CategoryPredictionSource.LEARNED_RULE -> "Learned"
            CategoryPredictionSource.MCC_CODE, CategoryPredictionSource.KEYWORD_RULE -> "Auto-detected"
            else -> null
        }
        isAiAnalyzing = false
        modalStep = UpiModalStep.ENTER_EXPENSE
    }

    // Listen for background payment detections & failed/cancelled attempts
    LaunchedEffect(Unit) {
        launch {
            UpiPaymentBus.detectedPayments.collect { payment ->
                if (payment.isDebit &&
                    payment.timestamp >= (modalOpenedAt - 5_000L) &&
                    (awaitingUpiReturn || modalStep != UpiModalStep.ENTER_EXPENSE || capturedPayment == null)
                ) {
                    applyDetectedPayment(payment)
                }
            }
        }
        launch {
            UpiPaymentBus.attemptEvents.collect { attempt ->
                if (attempt.timestamp >= (launchStartedAt - 3_000L) &&
                    (attempt.status == UpiPaymentStatus.FAILED || attempt.status == UpiPaymentStatus.CANCELLED)
                ) {
                    failedAttempt = attempt
                    if (modalStep == UpiModalStep.ANALYZING_RETURN) {
                        modalStep = UpiModalStep.RETURN_CONFIRM_OR_FAILED
                    }
                }
            }
        }
    }

    // Handle return from external Google Pay / UPI app via ON_RESUME
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingUpiReturn) {
                awaitingUpiReturn = false
                if (capturedPayment != null) {
                    modalStep = UpiModalStep.ENTER_EXPENSE
                } else if (failedAttempt != null) {
                    modalStep = UpiModalStep.RETURN_CONFIRM_OR_FAILED
                } else {
                    modalStep = UpiModalStep.ANALYZING_RETURN
                    coroutineScope.launch {
                        // Brief catch window for GPay / bank notification arriving just after app switch
                        delay(850L)
                        if (modalStep == UpiModalStep.ANALYZING_RETURN) {
                            val recentPending = PendingUpiDetectionStore.pendingDetections.value.firstOrNull {
                                it.isDebit && it.timestamp >= (launchStartedAt - 5_000L)
                            }
                            if (recentPending != null) {
                                applyDetectedPayment(recentPending)
                            } else {
                                modalStep = UpiModalStep.RETURN_CONFIRM_OR_FAILED
                            }
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Real-time auto category detection while user types/edits expense title manually
    LaunchedEffect(enteredTitle, modalStep) {
        if (modalStep != UpiModalStep.ENTER_EXPENSE) return@LaunchedEffect
        val trimmed = enteredTitle.trim()
        if (trimmed.length < 2 || trimmed.equals("UPI Payment", ignoreCase = true)) return@LaunchedEffect

        val local = UpiTransactionIntelligence.predictCategoryForTypedExpense(
            title = trimmed,
            type = TransactionType.EXPENSE,
            availableCategories = categories
        )
        if (!hasManuallySelectedCategory && local.source != CategoryPredictionSource.DEFAULT) {
            selectedCategory = local.category
            aiBadgeLabel = if (local.source == CategoryPredictionSource.LEARNED_RULE) "Learned" else "Auto-detected"
        }
        if (local.source == CategoryPredictionSource.DEFAULT && trimmed.length >= 3) {
            delay(500L)
            val refined = UpiTransactionIntelligence.refineTypedCategoryWithAi(
                title = trimmed,
                type = TransactionType.EXPENSE,
                availableCategories = categories
            )
            if (!hasManuallySelectedCategory && refined.source != CategoryPredictionSource.DEFAULT) {
                selectedCategory = refined.category
                aiBadgeLabel = "AI Suggested"
            }
        }
    }

    fun launchUpiApp(targetPackage: String?) {
        try {
            launchStartedAt = System.currentTimeMillis()
            failedAttempt = null
            capturedPayment = null
            launchedAppName = when (targetPackage) {
                UpiService.GOOGLE_PAY_PACKAGE -> "Google Pay"
                UpiService.PHONEPE_PACKAGE -> "PhonePe"
                UpiService.PAYTM_PACKAGE -> "Paytm"
                UpiService.BHIM_PACKAGE -> "BHIM"
                else -> installedUpiApps.firstOrNull { it.packageName == targetPackage }?.label ?: "UPI app"
            }
            awaitingUpiReturn = true
            val intent = UpiService.buildUpiScannerIntent(context, targetPackage)
            context.startActivity(intent)
        } catch (e: Exception) {
            awaitingUpiReturn = false
            Toast.makeText(context, "Could not open UPI app: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // Immediately redirect to default UPI app (or Android's chooser if UPI apps are installed)
    LaunchedEffect(Unit) {
        if (!autoRedirectAttempted) {
            autoRedirectAttempted = true
            val autoTarget = defaultUpiPackage
                ?: installedUpiApps.singleOrNull()?.packageName
            if (!autoTarget.isNullOrBlank()) {
                launchUpiApp(autoTarget)
            } else if (installedUpiApps.isNotEmpty()) {
                launchUpiApp(null)
            }
        }
    }

    val amountBringIntoView = remember { BringIntoViewRequester() }
    val titleBringIntoView = remember { BringIntoViewRequester() }
    val titleFocusRequester = remember { FocusRequester() }

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("upi_qr_scan_modal"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                when (modalStep) {
                                    UpiModalStep.REDIRECT_CHOOSER -> ZenithTheme.accentCyan.copy(alpha = 0.18f)
                                    UpiModalStep.ANALYZING_RETURN -> ZenithTheme.accentIndigo.copy(alpha = 0.18f)
                                    UpiModalStep.RETURN_CONFIRM_OR_FAILED ->
                                        if (failedAttempt != null) ZenithTheme.accentRed.copy(alpha = 0.18f)
                                        else ZenithTheme.accentAmber.copy(alpha = 0.18f)
                                    UpiModalStep.ENTER_EXPENSE -> ZenithTheme.accentGreen.copy(alpha = 0.18f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (modalStep) {
                                UpiModalStep.REDIRECT_CHOOSER -> Icons.AutoMirrored.Filled.OpenInNew
                                UpiModalStep.ANALYZING_RETURN -> Icons.Default.AutoAwesome
                                UpiModalStep.RETURN_CONFIRM_OR_FAILED ->
                                    if (failedAttempt != null) Icons.Default.ErrorOutline else Icons.Default.HelpOutline
                                UpiModalStep.ENTER_EXPENSE -> Icons.Default.CheckCircle
                            },
                            contentDescription = null,
                            tint = when (modalStep) {
                                UpiModalStep.REDIRECT_CHOOSER -> ZenithTheme.accentCyan
                                UpiModalStep.ANALYZING_RETURN -> ZenithTheme.accentIndigo
                                UpiModalStep.RETURN_CONFIRM_OR_FAILED ->
                                    if (failedAttempt != null) ZenithTheme.accentRed else ZenithTheme.accentAmber
                                UpiModalStep.ENTER_EXPENSE -> ZenithTheme.accentGreen
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when (modalStep) {
                                UpiModalStep.REDIRECT_CHOOSER -> "Open UPI App Scanner"
                                UpiModalStep.ANALYZING_RETURN -> "Checking Payment Status"
                                UpiModalStep.RETURN_CONFIRM_OR_FAILED ->
                                    if (failedAttempt != null) "Payment Not Completed" else "Confirm $launchedAppName Payment"
                                UpiModalStep.ENTER_EXPENSE ->
                                    if (capturedPayment != null) "Review Detected Expense" else "Enter Expense Details"
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = when (modalStep) {
                                UpiModalStep.REDIRECT_CHOOSER -> "Redirects to your UPI app, then analyzes on return"
                                UpiModalStep.ANALYZING_RETURN -> "Reading payment confirmation & categorizing..."
                                UpiModalStep.RETURN_CONFIRM_OR_FAILED ->
                                    if (failedAttempt != null) "Cancelled or unsuccessful payment detected"
                                    else "Only log if your payment succeeded"
                                UpiModalStep.ENTER_EXPENSE ->
                                    if (detectedSourceApp != null) "Captured via $detectedSourceApp"
                                    else "Record your completed UPI transaction"
                            },
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close",
                        tint = ZenithTheme.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    ) {
        AnimatedContent(
            targetState = modalStep,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "upi_step_transition"
        ) { currentStep ->
            when (currentStep) {
                UpiModalStep.REDIRECT_CHOOSER -> {
                    Column {
                        Button(
                            onClick = { launchUpiApp(defaultUpiPackage) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("btn_launch_upi_chooser"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidIndigo,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (defaultUpiPackage != null) {
                                    val defLabel = installedUpiApps.firstOrNull { it.packageName == defaultUpiPackage }?.label ?: "Default UPI App"
                                    "Open $defLabel"
                                } else {
                                    "Open Default UPI App"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "INSTALLED UPI APPS (TAP TO OPEN OR SET DEFAULT)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = ZenithTheme.textSecondary
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            UpiAppRedirectTile(
                                appName = "Google Pay",
                                badge = if (isGPayInstalled) "Installed" else "Available",
                                isDefault = defaultUpiPackage == UpiService.GOOGLE_PAY_PACKAGE,
                                canSetDefault = isGPayInstalled,
                                icon = Icons.Default.Payment,
                                accentColor = Color(0xFF4285F4),
                                onToggleDefault = {
                                    val next = if (defaultUpiPackage == UpiService.GOOGLE_PAY_PACKAGE) null else UpiService.GOOGLE_PAY_PACKAGE
                                    UpiService.setDefaultUpiAppPackage(context, next)
                                    defaultUpiPackage = next
                                },
                                onClick = { launchUpiApp(UpiService.GOOGLE_PAY_PACKAGE) }
                            )

                            UpiAppRedirectTile(
                                appName = "PhonePe",
                                badge = if (isPhonePeInstalled) "Installed" else "Available",
                                isDefault = defaultUpiPackage == UpiService.PHONEPE_PACKAGE,
                                canSetDefault = isPhonePeInstalled,
                                icon = Icons.Default.AccountBalanceWallet,
                                accentColor = Color(0xFF5F259F),
                                onToggleDefault = {
                                    val next = if (defaultUpiPackage == UpiService.PHONEPE_PACKAGE) null else UpiService.PHONEPE_PACKAGE
                                    UpiService.setDefaultUpiAppPackage(context, next)
                                    defaultUpiPackage = next
                                },
                                onClick = { launchUpiApp(UpiService.PHONEPE_PACKAGE) }
                            )

                            UpiAppRedirectTile(
                                appName = "Paytm",
                                badge = if (isPaytmInstalled) "Installed" else "Available",
                                isDefault = defaultUpiPackage == UpiService.PAYTM_PACKAGE,
                                canSetDefault = isPaytmInstalled,
                                icon = Icons.Default.AccountBalanceWallet,
                                accentColor = Color(0xFF00BAF2),
                                onToggleDefault = {
                                    val next = if (defaultUpiPackage == UpiService.PAYTM_PACKAGE) null else UpiService.PAYTM_PACKAGE
                                    UpiService.setDefaultUpiAppPackage(context, next)
                                    defaultUpiPackage = next
                                },
                                onClick = { launchUpiApp(UpiService.PAYTM_PACKAGE) }
                            )

                            if (isBhimInstalled) {
                                UpiAppRedirectTile(
                                    appName = "BHIM UPI",
                                    badge = "Installed",
                                    isDefault = defaultUpiPackage == UpiService.BHIM_PACKAGE,
                                    canSetDefault = true,
                                    icon = Icons.Default.AccountBalance,
                                    accentColor = Color(0xFF00897B),
                                    onToggleDefault = {
                                        val next = if (defaultUpiPackage == UpiService.BHIM_PACKAGE) null else UpiService.BHIM_PACKAGE
                                        UpiService.setDefaultUpiAppPackage(context, next)
                                        defaultUpiPackage = next
                                    },
                                    onClick = { launchUpiApp(UpiService.BHIM_PACKAGE) }
                                )
                            }

                            installedUpiApps.filter { app ->
                                app.packageName !in listOf(
                                    UpiService.GOOGLE_PAY_PACKAGE,
                                    UpiService.PHONEPE_PACKAGE,
                                    UpiService.PAYTM_PACKAGE,
                                    UpiService.BHIM_PACKAGE
                                )
                            }.forEach { customApp ->
                                UpiAppRedirectTile(
                                    appName = customApp.label,
                                    badge = "Installed",
                                    isDefault = defaultUpiPackage == customApp.packageName,
                                    canSetDefault = true,
                                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                                    accentColor = ZenithTheme.accentIndigo,
                                    onToggleDefault = {
                                        val next = if (defaultUpiPackage == customApp.packageName) null else customApp.packageName
                                        UpiService.setDefaultUpiAppPackage(context, next)
                                        defaultUpiPackage = next
                                    },
                                    onClick = { launchUpiApp(customApp.packageName) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedButton(
                            onClick = { modalStep = UpiModalStep.ENTER_EXPENSE },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("btn_enter_upi_directly"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ZenithTheme.borderColor)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp), tint = ZenithTheme.accentCyan)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enter Expense Directly", fontSize = 12.sp, color = ZenithTheme.textPrimary)
                        }
                    }
                }

                UpiModalStep.ANALYZING_RETURN -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = ZenithTheme.accentCyan, modifier = Modifier.size(38.dp))
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Analyzing $launchedAppName payment...",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "Extracting merchant title, amount & matching category",
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                UpiModalStep.RETURN_CONFIRM_OR_FAILED -> {
                    val failure = failedAttempt
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (failure != null) ZenithTheme.accentRed.copy(alpha = 0.12f) else ZenithTheme.accentAmber.copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                if (failure != null) ZenithTheme.accentRed.copy(alpha = 0.4f) else ZenithTheme.accentAmber.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (failure != null) {
                                        if (failure.status == UpiPaymentStatus.CANCELLED) "Payment Cancelled" else "Payment Failed / Declined"
                                    } else {
                                        "No automatic confirmation captured"
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (failure != null) ZenithTheme.accentRed else ZenithTheme.accentAmber
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = failure?.reason ?: if (hasNotificationAccess) {
                                        "Did you complete the payment in $launchedAppName? If you backed out or cancelled, close without logging."
                                    } else {
                                        "Notification Access is off, so Zenith couldn't read the payment receipt automatically. Confirm below only if paid."
                                    },
                                    fontSize = 12.sp,
                                    color = ZenithTheme.textSecondary,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (failure == null) {
                            Button(
                                onClick = { modalStep = UpiModalStep.ENTER_EXPENSE },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_confirm_paid_manual_review"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Yes, I Paid — Review & Save", fontWeight = FontWeight.Bold, color = Color.White)
                            }

                            if (onOpenScanReceipt != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenScanReceipt.invoke()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("btn_scan_gpay_screenshot"),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.5f))
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Scan GPay Screenshot (OCR)", fontWeight = FontWeight.SemiBold, color = ZenithTheme.accentCyan)
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    failedAttempt = null
                                    modalStep = UpiModalStep.REDIRECT_CHOOSER
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidIndigo)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Try Another UPI App", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_cancel_upi_return")
                        ) {
                            Text(
                                text = "Cancelled / Not Paid — Don't Save",
                                color = ZenithTheme.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                UpiModalStep.ENTER_EXPENSE -> {
                    Column {
                        Surface(
                            color = if (duplicateDetectedNotice) {
                                ZenithTheme.accentAmber.copy(alpha = 0.14f)
                            } else {
                                ZenithTheme.accentGreen.copy(alpha = 0.12f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (duplicateDetectedNotice) ZenithTheme.accentAmber.copy(alpha = 0.45f)
                                else ZenithTheme.accentGreen.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (duplicateDetectedNotice) Icons.Default.Warning else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = if (duplicateDetectedNotice) ZenithTheme.accentAmber else ZenithTheme.accentGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (duplicateDetectedNotice) {
                                            "This payment looks already recorded (duplicate check)."
                                        } else if (capturedPayment != null) {
                                            "Payment detected via ${detectedSourceApp ?: launchedAppName}! Review title & category below."
                                        } else {
                                            "Payment complete? Log the expense below to keep your ledger accurate."
                                        },
                                        fontSize = 11.5.sp,
                                        color = ZenithTheme.textPrimary
                                    )
                                    if (!detectedUtr.isNullOrBlank()) {
                                        Text(
                                            text = "Ref / UTR: $detectedUtr",
                                            fontSize = 10.5.sp,
                                            color = ZenithTheme.accentCyan,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedTextField(
                            value = enteredAmount,
                            onValueChange = { input ->
                                val clean = input.replace(',', '.').filter { it.isDigit() || it == '.' }
                                if (clean.count { it == '.' } <= 1) {
                                    enteredAmount = clean
                                    amountError = null
                                    duplicateDetectedNotice = false
                                }
                            },
                            label = { Text("Amount ($currencySymbol)") },
                            placeholder = { Text("0.00") },
                            singleLine = true,
                            isError = amountError != null,
                            supportingText = amountError?.let { { Text(it, color = ZenithTheme.accentRed) } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { titleFocusRequester.requestFocus() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus(amountBringIntoView)
                                .testTag("upi_expense_amount_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = enteredTitle,
                            onValueChange = {
                                enteredTitle = it
                                hasUserEditedTitle = true
                            },
                            label = { Text("Title / Payee") },
                            placeholder = { Text("e.g. Lunch, Grocery, Chai") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(titleFocusRequester)
                                .bringIntoViewOnFocus(titleBringIntoView)
                                .testTag("upi_expense_title_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        UpiCategoryChipsRow(
                            categories = categories,
                            selectedCategory = selectedCategory,
                            aiBadgeLabel = aiBadgeLabel,
                            isAnalyzing = isAiAnalyzing,
                            onSelect = {
                                hasManuallySelectedCategory = true
                                selectedCategory = it
                            }
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                val amt = enteredAmount.replace(',', '.').toDoubleOrNull()
                                if (amt == null || amt <= 0.0) {
                                    amountError = "Please enter a valid amount"
                                    return@Button
                                }
                                if (UpiPaymentBus.wasRecentlyRecorded(amt, detectedUtr)) {
                                    duplicateDetectedNotice = true
                                    Toast.makeText(context, "Already recorded recently — skipped duplicate.", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                    return@Button
                                }
                                val finalTitle = enteredTitle.trim().ifBlank { "UPI Payment" }
                                onSaveTransaction(
                                    finalTitle,
                                    amt,
                                    selectedCategory,
                                    detectedVpa,
                                    detectedUtr
                                )
                                Toast.makeText(context, "Saved $currencySymbol$amt for $finalTitle", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("btn_save_upi_expense"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidGreen,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Expense & Proceed", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpiCategoryChipsRow(
    categories: List<String>,
    selectedCategory: String,
    aiBadgeLabel: String? = null,
    isAnalyzing: Boolean = false,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "CATEGORY",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = ZenithTheme.textSecondary
        )
        AnimatedVisibility(visible = isAnalyzing || aiBadgeLabel != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ZenithTheme.accentCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isAnalyzing) {
                        CircularProgressIndicator(modifier = Modifier.size(10.dp), strokeWidth = 1.5.dp, color = ZenithTheme.accentCyan)
                        Text("Analyzing...", fontSize = 10.sp, color = ZenithTheme.accentCyan)
                    } else if (aiBadgeLabel != null) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(11.dp))
                        Text(aiBadgeLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentCyan)
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(end = 16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(categories) { cat ->
            val isSelected = selectedCategory == cat
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(cat) },
                label = { Text(cat, fontSize = 11.sp, maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ZenithTheme.accentCyan.copy(alpha = 0.22f),
                    selectedLabelColor = ZenithTheme.textPrimary,
                    labelColor = ZenithTheme.textSecondary
                ),
                shape = RoundedCornerShape(10.dp)
            )
        }
    }
}

@Composable
fun UpiAppRedirectTile(
    appName: String,
    badge: String,
    icon: ImageVector,
    accentColor: Color,
    isDefault: Boolean = false,
    canSetDefault: Boolean = false,
    onToggleDefault: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ZenithTheme.cardVariantSurface.copy(alpha = 0.72f),
        border = BorderStroke(
            1.dp,
            if (isDefault) ZenithTheme.accentGreen.copy(alpha = 0.65f) else ZenithTheme.borderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = appName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary
                    )
                    Text(
                        text = "Tap to open scanner & pay",
                        fontSize = 10.5.sp,
                        color = ZenithTheme.textSecondary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canSetDefault && onToggleDefault != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isDefault) ZenithTheme.accentGreen.copy(alpha = 0.18f) else ZenithTheme.cardSurface,
                        border = BorderStroke(
                            1.dp,
                            if (isDefault) ZenithTheme.accentGreen.copy(alpha = 0.5f) else ZenithTheme.borderColor
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleDefault() }
                    ) {
                        Text(
                            text = if (isDefault) "✓ Default" else "Set Default",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDefault) ZenithTheme.accentGreen else ZenithTheme.textSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                } else {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = ZenithTheme.textMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
