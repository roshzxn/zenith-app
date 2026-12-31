package com.zenith.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.ExtractedUpiPayment
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.FinanceInsights
import com.zenith.app.ui.components.BudgetProgressWidgetCard
import com.zenith.app.ui.components.CleanCard
import com.zenith.app.ui.components.CustomizeHomeWidgetsSheet
import com.zenith.app.ui.components.HomeWidgetConfigItem
import com.zenith.app.ui.components.LiquidGlassIconBadge
import com.zenith.app.ui.components.HomeWidgetPrefsStore
import com.zenith.app.ui.components.HomeWidgetType
import com.zenith.app.ui.components.MonthlyIncomeExpenseWidgetCard
import com.zenith.app.ui.components.RollingCounterText
import com.zenith.app.ui.components.TransactionDetailModal
import com.zenith.app.ui.components.TransactionItemCard
import com.zenith.app.ui.components.UserAvatarImage
import com.zenith.app.ui.components.WeeklySpendingOverviewWidgetCard
import com.zenith.app.ui.components.computeBudgetProgressItems
import com.zenith.app.ui.components.computeMonthlyCashflowSummary
import com.zenith.app.ui.components.computeWeeklySpendingSummary
import com.zenith.app.ui.components.pressScaleClickable
import com.zenith.app.ui.theme.ZenithTheme
import com.zenith.app.ui.theme.iosPressScale
import com.zenith.app.ui.viewmodel.CashFlowUiState
import com.zenith.app.ui.viewmodel.SyncUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(
    state: CashFlowUiState,
    totalIncome: Double,
    totalExpense: Double,
    netBalance: Double,
    onOpenAddTransaction: () -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onOpenReceiptScanner: () -> Unit,
    onOpenUpiPay: () -> Unit = {},
    onOpenUpiScanner: () -> Unit = {},
    onDeleteTransaction: (TransactionEntity) -> Unit,
    onNavigateToActivity: () -> Unit,
    onNavigateToAnalytics: () -> Unit = {},
    onNavigateToProfile: () -> Unit,
    onNavigateToBudgets: () -> Unit = {},
    onUpdateTransaction: ((TransactionEntity) -> Unit)? = null,
    currentUserName: String = "You",
    currentUserAvatarUrl: String? = null,
    syncUiState: SyncUiState = SyncUiState.Idle,
    onSyncNow: (() -> Unit)? = null,
    onToggleHideBalance: () -> Unit = {},
    pendingDetections: List<ExtractedUpiPayment> = emptyList(),
    onReviewPendingDetection: ((ExtractedUpiPayment) -> Unit)? = null,
    onQuickLogPendingDetection: ((ExtractedUpiPayment) -> Unit)? = null,
    onDismissPendingDetection: ((ExtractedUpiPayment) -> Unit)? = null,
    onDismissAllPendingDetections: (() -> Unit)? = null,
    financialContext: com.zenith.app.domain.FinancialContext = com.zenith.app.domain.FinancialContext(),
    onSelectFinancialMode: (com.zenith.app.domain.FinancialMode) -> Unit = {},
    onOpenFamilySetup: () -> Unit = {},
    onOpenFamilyChat: () -> Unit = {},
    onOpenScanFamilyQr: () -> Unit = {},
    onOpenFamilyInviteQr: () -> Unit = {},
    onOpenFamilyManage: () -> Unit = onNavigateToProfile,
    canModifyTransaction: (TransactionEntity) -> Boolean = { true },
    onUpdateFamilyTransaction: ((TransactionEntity, String?) -> Unit)? = null,
    homeWidgetConfigs: List<HomeWidgetConfigItem> = HomeWidgetPrefsStore.defaultLayout(),
    onToggleHomeWidgetVisibility: ((HomeWidgetType, Boolean) -> Unit)? = null,
    onMoveHomeWidget: ((HomeWidgetType, Int) -> Unit)? = null,
    onResetHomeWidgets: (() -> Unit)? = null,
    updateAvailableRelease: com.zenith.app.data.update.AppReleaseEntry? = null,
    onOpenUpdatePopup: (() -> Unit)? = null,
    onDismissUpdateBanner: ((String) -> Unit)? = null,
    bottomContentPadding: Dp = 116.dp
) {
    var selectedTransactionForDetails by remember { mutableStateOf<TransactionEntity?>(null) }
    var showMonthlyWrapped by remember { mutableStateOf(false) }
    var showCustomizeWidgetsSheet by remember { mutableStateOf(false) }
    var localWidgetConfigs by remember(homeWidgetConfigs) { mutableStateOf(homeWidgetConfigs) }
    val activeWidgetConfigs = if (onToggleHomeWidgetVisibility != null) homeWidgetConfigs else localWidgetConfigs
    val enabledWidgets = remember(activeWidgetConfigs) { activeWidgetConfigs.filter { it.enabled } }

    // Home always reflects allTransactions so Activity filters never alter the dashboard
    val displayedTransactions = state.allTransactions
    val monthlyCashflowSummary = remember(displayedTransactions) { computeMonthlyCashflowSummary(displayedTransactions) }
    val weeklySpendingSummary = remember(displayedTransactions) { computeWeeklySpendingSummary(displayedTransactions) }
    val budgetWidgetItems = remember(state.budgets, displayedTransactions) { computeBudgetProgressItems(state.budgets, displayedTransactions) }

    // Dynamic Spending Insight
    val spendingInsight = remember(displayedTransactions, totalExpense, totalIncome) {
        if (displayedTransactions.isEmpty()) {
            "Add a few transactions to unlock your spending insights."
        } else {
            val topCategory = displayedTransactions
                .filter { it.type == TransactionType.EXPENSE }
                .groupBy { it.category }
                .maxByOrNull { entry -> entry.value.sumOf { it.amount } }
            if (topCategory != null && totalExpense > 0) {
                val pct = ((topCategory.value.sumOf { it.amount } / totalExpense) * 100).toInt()
                "$pct% of your current spending is in ${topCategory.key}."
            } else if (totalIncome > 0) {
                val savingsRate = (((totalIncome - totalExpense) / totalIncome) * 100).toInt().coerceAtLeast(0)
                "Net savings rate is $savingsRate% this cycle."
            } else {
                "Track your daily cash flow to maintain financial clarity."
            }
        }
    }

    val formattedTodayDate = remember {
        SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())
    }

    val userInitial = remember(currentUserName) {
        currentUserName.trim().firstOrNull()?.uppercase() ?: "Y"
    }

    val upcomingBills = remember(state.autoPayReminders) {
        val now = System.currentTimeMillis()
        val sevenDaysLater = now + (7L * 24 * 60 * 60 * 1000)
        state.autoPayReminders.filter { !it.isPaused && it.nextDueDateMillis <= sevenDaysLater }
    }
    val recentTransactions = remember(displayedTransactions) {
        displayedTransactions.take(6)
    }
    val listState = rememberLazyListState()
    val openTransactionDetails = remember { { tx: TransactionEntity -> selectedTransactionForDetails = tx } }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = bottomContentPadding)
    ) {
        // --- 1. MINIMAL APPLE WALLET HEADER ---
        item(key = "home_header", contentType = "header") {
            val isCurrentlySyncing = syncUiState is SyncUiState.Syncing
            val syncDotColor = when (syncUiState) {
                is SyncUiState.Syncing -> ZenithTheme.accentCyan
                is SyncUiState.Success, is SyncUiState.Idle -> ZenithTheme.accentGreen
                is SyncUiState.Error -> ZenithTheme.accentAmber
            }
            val searchInteraction = remember { MutableInteractionSource() }
            val syncInteraction = remember { MutableInteractionSource() }
            val addInteraction = remember { MutableInteractionSource() }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onNavigateToProfile() }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                        .testTag("header_user_profile")
                ) {
                    Box(
                        modifier = Modifier.size(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.sweepGradient(
                                        listOf(
                                            ZenithTheme.accentGreen,
                                            ZenithTheme.accentIndigo,
                                            ZenithTheme.accentCyan,
                                            ZenithTheme.accentGreen
                                        )
                                    )
                                )
                                .padding(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(ZenithTheme.cardVariantSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                UserAvatarImage(
                                    avatarUrl = currentUserAvatarUrl,
                                    fallbackInitial = userInitial,
                                    fallbackFontSize = 18.sp,
                                    fallbackTextColor = ZenithTheme.textPrimary,
                                    contentDescription = "$currentUserName profile photo"
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(ZenithTheme.cardSurface)
                                .padding(1.5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(syncDotColor)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUserName,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.35).sp,
                            color = ZenithTheme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formattedTodayDate,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = ZenithTheme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ZenithTheme.cardGlassBackground,
                        border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                        modifier = Modifier
                            .size(40.dp)
                            .iosPressScale(searchInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .clickable(interactionSource = searchInteraction, indication = null) { onNavigateToActivity() }
                            .testTag("btn_header_search")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search Transactions",
                                tint = ZenithTheme.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Box(modifier = Modifier.size(40.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = ZenithTheme.cardGlassBackground,
                            border = BorderStroke(
                                0.75.dp,
                                if (isCurrentlySyncing) ZenithTheme.accentCyan.copy(alpha = 0.55f) else ZenithTheme.borderColor
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .iosPressScale(syncInteraction, pressedScale = 0.92f)
                                .clip(CircleShape)
                                .clickable(interactionSource = syncInteraction, indication = null) { onSyncNow?.invoke() }
                                .testTag("btn_header_sync")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isCurrentlySyncing) {
                                    SyncSpinningIcon()
                                } else {
                                    Icon(
                                        imageVector = if (syncUiState is SyncUiState.Error) Icons.Rounded.CloudOff else Icons.Rounded.Sync,
                                        contentDescription = if (syncUiState is SyncUiState.Error) "Offline — tap to retry sync" else "Sync Now",
                                        tint = if (syncUiState is SyncUiState.Error) ZenithTheme.accentAmber else ZenithTheme.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        if (!isCurrentlySyncing) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-1).dp, y = 1.dp)
                                    .clip(CircleShape)
                                    .background(ZenithTheme.scrimFloor)
                                    .padding(1.5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(syncDotColor)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = ZenithTheme.solidGreen,
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .size(40.dp)
                            .iosPressScale(addInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .clickable(interactionSource = addInteraction, indication = null) { onOpenAddTransaction() }
                            .testTag("btn_add_entry_header")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add Expense or Income",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        if (updateAvailableRelease != null && onOpenUpdatePopup != null) {
            item(key = "home_update_banner", contentType = "update_banner") {
                CleanCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clickable { onOpenUpdatePopup() }
                        .testTag("home_update_banner"),
                    backgroundColor = ZenithTheme.accentGreen.copy(alpha = 0.10f),
                    borderColor = ZenithTheme.accentGreen.copy(alpha = 0.34f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassIconBadge(
                                icon = Icons.Rounded.SystemUpdate,
                                tint = ZenithTheme.accentGreen,
                                size = 34.dp,
                                iconSize = 17.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Zuppi ${updateAvailableRelease.tagName} Available",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = updateAvailableRelease.title.ifBlank { "Tap to view highlights and update" },
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZenithTheme.solidGreen,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenUpdatePopup() }
                            ) {
                                Text(
                                    text = "Update",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            if (onDismissUpdateBanner != null) {
                                IconButton(
                                    onClick = { onDismissUpdateBanner(updateAvailableRelease.tagName) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss update banner",
                                        tint = ZenithTheme.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (financialContext.isFamilyEnabled) {
            item(key = "home_mode_switcher", contentType = "mode_switcher") {
                val isFamilyMode = financialContext.isFamilyModeActive
                val activeFamily = financialContext.activeFamily
                val motionDuration = ZenithTheme.motionSpec.durationMs(220)

                val personalPillBg by animateColorAsState(
                    targetValue = if (!isFamilyMode) ZenithTheme.solidIndigo else Color.Transparent,
                    animationSpec = tween(motionDuration),
                    label = "mode_personal_bg"
                )
                val personalPillText by animateColorAsState(
                    targetValue = if (!isFamilyMode) ZenithTheme.onAccentFill else ZenithTheme.textSecondary,
                    animationSpec = tween(motionDuration),
                    label = "mode_personal_txt"
                )
                val familyPillBg by animateColorAsState(
                    targetValue = if (isFamilyMode) ZenithTheme.solidGreen else Color.Transparent,
                    animationSpec = tween(motionDuration),
                    label = "mode_family_bg"
                )
                val familyPillText by animateColorAsState(
                    targetValue = if (isFamilyMode) Color.White else ZenithTheme.textSecondary,
                    animationSpec = tween(motionDuration),
                    label = "mode_family_txt"
                )

                // Tier 1: Full-width symmetric segmented toggle (360dp-safe)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = ZenithTheme.cardGlassBackground,
                    border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("home_mode_switcher")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(personalPillBg)
                                .pressScaleClickable {
                                    onSelectFinancialMode(com.zenith.app.domain.FinancialMode.PERSONAL)
                                }
                                .testTag("mode_chip_personal"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = personalPillText,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Personal",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (!isFamilyMode) FontWeight.Bold else FontWeight.Medium,
                                    color = personalPillText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(familyPillBg)
                                .pressScaleClickable {
                                    if (financialContext.familyMembershipStatus == com.zenith.app.domain.FamilyMembershipStatus.ACTIVE) {
                                        onSelectFinancialMode(com.zenith.app.domain.FinancialMode.FAMILY)
                                    } else {
                                        onOpenFamilySetup()
                                    }
                                }
                                .testTag("mode_chip_family"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeFamily != null) {
                                    Text(
                                        text = activeFamily.avatarEmoji,
                                        fontSize = 13.sp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Groups,
                                        contentDescription = null,
                                        tint = familyPillText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = activeFamily?.name ?: "Family Setup",
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isFamilyMode) FontWeight.Bold else FontWeight.Medium,
                                    color = familyPillText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Tier 2: Dedicated uniform labeled Family Action Bar (no orphan icon-only QR boxes)
                AnimatedVisibility(
                    visible = isFamilyMode || financialContext.familyMembershipStatus != com.zenith.app.domain.FamilyMembershipStatus.ACTIVE,
                    enter = expandVertically(tween(motionDuration)) + fadeIn(tween(motionDuration)),
                    exit = shrinkVertically(tween(motionDuration)) + fadeOut(tween(motionDuration))
                ) {
                    if (isFamilyMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("home_family_action_strip"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZenithTheme.cardSurface,
                                border = BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .pressScaleClickable { onOpenFamilyChat() }
                                    .testTag("btn_home_family_chat")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = "Family Chat",
                                        tint = ZenithTheme.accentCyan,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Chat",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZenithTheme.textPrimary,
                                        maxLines = 1
                                    )
                                    if (state.familyMessages.isNotEmpty()) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = ZenithTheme.accentCyan.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = state.familyMessages.size.coerceAtMost(99).toString(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ZenithTheme.accentCyan,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (financialContext.membershipRole?.canAdmin() == true) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ZenithTheme.cardSurface,
                                    border = BorderStroke(1.dp, ZenithTheme.accentGreen.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .pressScaleClickable { onOpenFamilyInviteQr() }
                                        .testTag("btn_home_family_invite_qr")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QrCode2,
                                            contentDescription = "Family Invite QR",
                                            tint = ZenithTheme.accentGreen,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Invite QR",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ZenithTheme.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZenithTheme.cardSurface,
                                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .pressScaleClickable { onOpenFamilyManage() }
                                    .testTag("btn_home_family_manage")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Group,
                                        contentDescription = "Manage Family",
                                        tint = ZenithTheme.accentIndigo,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Manage",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZenithTheme.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("home_family_action_strip"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZenithTheme.cardSurface,
                                border = BorderStroke(1.dp, ZenithTheme.accentGreen.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .pressScaleClickable { onOpenFamilySetup() }
                                    .testTag("btn_home_family_setup")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GroupAdd,
                                        contentDescription = "Create or Join Family",
                                        tint = ZenithTheme.accentGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Create / Join",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZenithTheme.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZenithTheme.cardSurface,
                                border = BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .pressScaleClickable { onOpenScanFamilyQr() }
                                    .testTag("btn_home_scan_family_qr")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCode2,
                                        contentDescription = "Scan Family QR",
                                        tint = ZenithTheme.accentCyan,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Join via QR",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZenithTheme.textPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isFamilyMode && financialContext.activeMembers.isNotEmpty(),
                    enter = expandVertically(tween(motionDuration)) + fadeIn(tween(motionDuration)),
                    exit = shrinkVertically(tween(motionDuration)) + fadeOut(tween(motionDuration))
                ) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("home_family_members_strip"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(
                            items = financialContext.activeMembers,
                            key = { it.userId },
                            contentType = { "family_member_chip" }
                        ) { member ->
                            val isSelf = member.userId == financialContext.currentUserId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelf) ZenithTheme.accentGreen.copy(alpha = 0.14f) else ZenithTheme.cardGlassBackground,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelf) ZenithTheme.accentGreen.copy(alpha = 0.35f) else ZenithTheme.borderColor
                                ),
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .pressScaleClickable { onOpenFamilyManage() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = member.avatarEmoji, fontSize = 13.sp)
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isSelf) "You" else member.displayName.substringBefore(" "),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZenithTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (member.memberLabel.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "• ${member.memberLabel}",
                                            fontSize = 10.5.sp,
                                            color = ZenithTheme.accentCyan,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 2. HERO BALANCE FIRST (when Total Balance is slot #1) + QUICK ACTIONS ---
        val heroIsFirst = enabledWidgets.firstOrNull()?.type == HomeWidgetType.TOTAL_BALANCE

        if (heroIsFirst) {
            item(key = "widget_total_balance", contentType = "hero_balance") {
                HeroNetBalanceCard(
                    state = state,
                    financialContext = financialContext,
                    displayedTransactions = displayedTransactions,
                    netBalance = netBalance,
                    totalIncome = totalIncome,
                    totalExpense = totalExpense,
                    onToggleHideBalance = onToggleHideBalance,
                    onNavigateToBudgets = onNavigateToBudgets
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        // Quick Actions Strip (sleek horizontal pill/icon dock directly under Hero Balance)
        item(key = "home_quick_actions", contentType = "quick_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionCard(
                    icon = Icons.Rounded.QrCodeScanner,
                    label = "Scan & Pay",
                    accentColor = ZenithTheme.accentCyan,
                    containerColor = ZenithTheme.accentCyan.copy(alpha = 0.14f),
                    testTag = "btn_scan_upi_qr",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenUpiScanner
                )

                QuickActionCard(
                    icon = Icons.Rounded.Payment,
                    label = "UPI Pay",
                    accentColor = ZenithTheme.accentGreen,
                    containerColor = ZenithTheme.accentGreen.copy(alpha = 0.14f),
                    testTag = "btn_pay_upi",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenUpiPay
                )

                QuickActionCard(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    label = "Receipt",
                    accentColor = ZenithTheme.accentAmber,
                    containerColor = ZenithTheme.accentAmber.copy(alpha = 0.14f),
                    testTag = "btn_scan_receipt",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenReceiptScanner
                )

                QuickActionCard(
                    icon = Icons.Rounded.GraphicEq,
                    label = "Quick Voice",
                    accentColor = ZenithTheme.accentPreset.swatchColor,
                    containerColor = ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.14f),
                    testTag = "btn_voice_entry",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenVoiceAssistant
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Proactive Monthly Wrapped Recap Entry Strip
            val wrappedPreview = remember(displayedTransactions) {
                FinanceInsights.computeMonthlyWrappedStats(displayedTransactions)
            }
            if (wrappedPreview.txCount > 0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ZenithTheme.cardSurface,
                    border = BorderStroke(0.75.dp, ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showMonthlyWrapped = true }
                        .testTag("home_wrapped_strip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = ZenithTheme.accentPreset.swatchColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${wrappedPreview.monthLabel} Wrapped is ready",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Top: ${wrappedPreview.topCategory} • ${wrappedPreview.txCount} entries",
                                fontSize = 11.sp,
                                color = ZenithTheme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "View →",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.accentPreset.swatchColor
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Dashboard Widgets Toolbar (co-composed with quick actions so scroll-to-customize always resolves)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        tint = ZenithTheme.accentIndigo,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Overview Widgets",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textSecondary,
                        letterSpacing = 0.3.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ZenithTheme.cardVariantSurface,
                    border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showCustomizeWidgetsSheet = true }
                        .testTag("btn_customize_widgets")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Customize Widgets",
                            tint = ZenithTheme.accentIndigo,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Customize",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenithTheme.textPrimary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (enabledWidgets.isEmpty()) {
            item(key = "home_widgets_empty", contentType = "widgets_empty") {
                CleanCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_widgets_card"),
                    backgroundColor = ZenithTheme.cardSurface,
                    borderColor = ZenithTheme.borderColor,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "All home widgets are hidden",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "Turn on Total Balance, Cash Flow, Weekly Spend, Budgets, or Recent Activity anytime.",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                        )
                        Button(
                            onClick = { showCustomizeWidgetsSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidIndigo)
                        ) {
                            Text("Customize Widgets", color = ZenithTheme.onAccentFill, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        // --- 3. CUSTOMIZABLE ORDERED WIDGETS ---
        val orderedWidgetsToRender = if (heroIsFirst) enabledWidgets.drop(1) else enabledWidgets
        orderedWidgetsToRender.forEach { widgetConfig ->
            when (widgetConfig.type) {
                HomeWidgetType.TOTAL_BALANCE -> {
                    item(key = "widget_total_balance", contentType = "hero_balance") {
                        HeroNetBalanceCard(
                            state = state,
                            financialContext = financialContext,
                            displayedTransactions = displayedTransactions,
                            netBalance = netBalance,
                            totalIncome = totalIncome,
                            totalExpense = totalExpense,
                            onToggleHideBalance = onToggleHideBalance,
                            onNavigateToBudgets = onNavigateToBudgets
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                HomeWidgetType.MONTHLY_INCOME_EXPENSE -> {
                    item(key = "widget_monthly_income_expense", contentType = "widget_monthly") {
                        MonthlyIncomeExpenseWidgetCard(
                            summary = monthlyCashflowSummary,
                            currencySymbol = state.currencySymbol,
                            isBalanceHidden = state.isBalanceHidden,
                            onOpenAnalytics = onNavigateToAnalytics
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                HomeWidgetType.WEEKLY_SPENDING_OVERVIEW -> {
                    item(key = "widget_weekly_spending", contentType = "widget_weekly") {
                        WeeklySpendingOverviewWidgetCard(
                            summary = weeklySpendingSummary,
                            currencySymbol = state.currencySymbol,
                            isBalanceHidden = state.isBalanceHidden,
                            onOpenAnalytics = onNavigateToAnalytics
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                HomeWidgetType.BUDGET_PROGRESS -> {
                    item(key = "widget_budget_progress", contentType = "widget_budget") {
                        BudgetProgressWidgetCard(
                            items = budgetWidgetItems,
                            currencySymbol = state.currencySymbol,
                            isBalanceHidden = state.isBalanceHidden,
                            warningThresholdPct = state.budgetAlertThresholdPct,
                            onOpenBudgets = onNavigateToBudgets
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }

                HomeWidgetType.RECENT_TRANSACTIONS -> {
                    item(key = "widget_recent_transactions_header", contentType = "recent_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("widget_recent_transactions"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Recent Activity",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textPrimary
                                )
                                Text(
                                    text = "Tap any entry for full breakdown",
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ZenithTheme.solidGreen,
                                    modifier = Modifier
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenAddTransaction() }
                                        .testTag("fab_add_transaction")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Add Transaction", tint = Color.White, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }

                                TextButton(
                                    onClick = onNavigateToActivity,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text(
                                        text = "See all →",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.accentGreen
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (displayedTransactions.isEmpty()) {
                        item(key = "widget_recent_transactions_empty", contentType = "recent_empty") {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = ZenithTheme.cardGlassBackground,
                                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(ZenithTheme.accentIndigo.copy(alpha = 0.14f))
                                            .border(1.dp, ZenithTheme.accentIndigo.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                            contentDescription = null,
                                            tint = ZenithTheme.accentIndigo,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No transactions yet",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.textPrimary
                                    )
                                    Text(
                                        text = "Track your income, daily spends, or scan a UPI QR code to get started.",
                                        fontSize = 12.sp,
                                        color = ZenithTheme.textSecondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                                    )
                                    Button(
                                        onClick = onOpenAddTransaction,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add Transaction", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    } else {
                        items(
                            items = recentTransactions,
                            key = { "recent_${it.id}" },
                            contentType = { "tx_item" }
                        ) { tx ->
                            com.zenith.app.ui.components.SwipeableTransactionRow(
                                txId = tx.id,
                                canDelete = canModifyTransaction(tx),
                                transactionTitle = tx.title,
                                formattedAmount = "${state.currencySymbol}${AmountFormatter.formatNumber(tx.amount, 2, ZenithTheme.numberFormat)}",
                                onOpenDetails = { openTransactionDetails(tx) },
                                onDelete = { onDeleteTransaction(tx) }
                            ) {
                                TransactionItemCard(
                                    transaction = tx,
                                    currencySymbol = state.currencySymbol,
                                    isMasked = state.isBalanceHidden,
                                    familyAttribution = tx.serverId?.let { state.txAttributionByServerId[it] },
                                    onClick = openTransactionDetails,
                                    onLongClick = openTransactionDetails
                                )
                            }
                        }
                        item(key = "widget_recent_transactions_spacer", contentType = "spacer") {
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }
        }

        // --- 3B. MISSED / PENDING DETECTED UPI PAYMENTS RECOVERY QUEUE ---
        if (pendingDetections.isNotEmpty()) {
            item(key = "home_pending_upi", contentType = "pending_upi") {
                val latest = pendingDetections.first()
                CleanCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onReviewPendingDetection?.invoke(latest) }
                        .testTag("card_pending_upi_detections"),
                    backgroundColor = ZenithTheme.accentCyan.copy(alpha = 0.10f),
                    borderColor = ZenithTheme.accentCyan.copy(alpha = 0.30f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassIconBadge(
                                icon = Icons.Rounded.NotificationsActive,
                                tint = ZenithTheme.accentCyan,
                                size = 36.dp,
                                iconSize = 18.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Pending UPI Detection",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.textPrimary
                                    )
                                    if (pendingDetections.size > 1) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = ZenithTheme.accentCyan.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = "${pendingDetections.size} queued",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ZenithTheme.accentCyan,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                val amtLabel = if (state.isBalanceHidden) {
                                    "${state.currencySymbol}••••"
                                } else {
                                    "${state.currencySymbol}${AmountFormatter.formatNumber(latest.amount, 0, ZenithTheme.numberFormat)}"
                                }
                                Text(
                                    text = "$amtLabel ${if (latest.isDebit) "at" else "from"} ${latest.payeeName} (${latest.sourceApp})",
                                    fontSize = 11.5.sp,
                                    color = ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onQuickLogPendingDetection?.invoke(latest) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Text(
                                    text = "Log",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.accentGreen
                                )
                            }
                            if (pendingDetections.size > 1 && onDismissAllPendingDetections != null) {
                                TextButton(
                                    onClick = { onDismissAllPendingDetections.invoke() },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text(
                                        text = "Clear",
                                        fontSize = 11.sp,
                                        color = ZenithTheme.textSecondary
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDismissPendingDetection?.invoke(latest) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss detection",
                                    tint = ZenithTheme.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        // --- 4. UPCOMING AUTO-PAY & BILLS SMART CARD ---
        if (upcomingBills.isNotEmpty()) {
            item(key = "home_upcoming_bills", contentType = "upcoming_bills") {
                val billsSummary = remember(upcomingBills) {
                    val total = upcomingBills.sumOf { it.amount }
                    val earliest = upcomingBills.minByOrNull { it.nextDueDateMillis }!!
                    val now = System.currentTimeMillis()
                    val diff = ((earliest.nextDueDateMillis - now) / (1000 * 60 * 60 * 24)).toInt()
                    Triple(total, earliest, diff)
                }
                val totalUpcomingAmt = billsSummary.first
                val earliestBill = billsSummary.second
                val diffDays = billsSummary.third
                val dueText = when {
                    diffDays < 0 -> "Overdue"
                    diffDays == 0 -> "Due today"
                    diffDays == 1 -> "Due tomorrow"
                    else -> "Due in $diffDays days"
                }

                CleanCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToBudgets() },
                    backgroundColor = ZenithTheme.accentPurple.copy(alpha = 0.10f),
                    borderColor = ZenithTheme.accentPurple.copy(alpha = 0.28f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            LiquidGlassIconBadge(
                                icon = Icons.Rounded.Schedule,
                                tint = ZenithTheme.accentPurple,
                                size = 38.dp,
                                iconSize = 20.dp
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Upcoming Auto-Pay & Bills",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val dueBadgeColor = if (diffDays <= 1) ZenithTheme.accentRed else ZenithTheme.accentAmber
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = dueBadgeColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = dueText,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = dueBadgeColor,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(
                                    text = "${earliestBill.title}${if (upcomingBills.size > 1) " + ${upcomingBills.size - 1} more" else ""} • Tap to view",
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (state.isBalanceHidden) "${state.currencySymbol}••••" else "${state.currencySymbol}${AmountFormatter.formatNumber(totalUpcomingAmt, 0, ZenithTheme.numberFormat)}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentPurple
                            )
                            Text(
                                text = "Committed",
                                fontSize = 10.sp,
                                color = ZenithTheme.accentPurple.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        // --- 5. SPENDING INSIGHT CARD ---
        item(key = "home_spending_insight", contentType = "insight") {
            CleanCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = ZenithTheme.cardGlassBackground,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconBadge(
                        icon = Icons.Rounded.Lightbulb,
                        tint = ZenithTheme.accentAmber,
                        size = 36.dp,
                        iconSize = 19.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart Insight",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = spendingInsight,
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        item(key = "home_bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (showCustomizeWidgetsSheet) {
        CustomizeHomeWidgetsSheet(
            configs = activeWidgetConfigs,
            onToggleVisibility = { type, enabled ->
                if (onToggleHomeWidgetVisibility != null) {
                    onToggleHomeWidgetVisibility(type, enabled)
                } else {
                    localWidgetConfigs = localWidgetConfigs.map {
                        if (it.type == type) it.copy(enabled = enabled) else it
                    }
                }
            },
            onMoveWidget = { type, dir ->
                if (onMoveHomeWidget != null) {
                    onMoveHomeWidget(type, dir)
                } else {
                    val mutable = localWidgetConfigs.toMutableList()
                    val idx = mutable.indexOfFirst { it.type == type }
                    if (idx != -1) {
                        val target = (idx + dir).coerceIn(0, mutable.lastIndex)
                        if (target != idx) {
                            val item = mutable.removeAt(idx)
                            mutable.add(target, item)
                            localWidgetConfigs = mutable
                        }
                    }
                }
            },
            onResetDefault = {
                if (onResetHomeWidgets != null) {
                    onResetHomeWidgets()
                } else {
                    localWidgetConfigs = HomeWidgetPrefsStore.defaultLayout()
                }
            },
            onDismiss = { showCustomizeWidgetsSheet = false }
        )
    }

    if (showMonthlyWrapped) {
        val wrappedStats = remember(displayedTransactions) {
            FinanceInsights.computeMonthlyWrappedStats(displayedTransactions)
        }
        com.zenith.app.ui.components.MonthlyWrappedModal(
            stats = wrappedStats,
            currencySymbol = state.currencySymbol,
            isMasked = state.isBalanceHidden,
            onDismiss = { showMonthlyWrapped = false }
        )
    }

    selectedTransactionForDetails?.let { tx ->
        val attr = tx.serverId?.let { state.txAttributionByServerId[it] }
        TransactionDetailModal(
            transaction = tx,
            currencySymbol = state.currencySymbol,
            onDismiss = { selectedTransactionForDetails = null },
            onDelete = {
                onDeleteTransaction(it)
                selectedTransactionForDetails = null
            },
            onUpdate = { updated ->
                onUpdateTransaction?.invoke(updated)
                selectedTransactionForDetails = null
            },
            familyAttribution = attr,
            canModify = canModifyTransaction(tx),
            familyMembers = if (financialContext.isFamilyModeActive) financialContext.activeMembers else emptyList(),
            availableCategories = state.categories,
            onUpdateWithPaidBy = { updated, paidById ->
                if (onUpdateFamilyTransaction != null) {
                    onUpdateFamilyTransaction.invoke(updated, paidById)
                } else {
                    onUpdateTransaction?.invoke(updated)
                }
                selectedTransactionForDetails = null
            }
        )
    }
}

@Composable
private fun SyncSpinningIcon() {
    val infiniteTransition = rememberInfiniteTransition(label = "sync_spin_home")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_home"
    )
    Icon(
        imageVector = Icons.Rounded.Sync,
        contentDescription = "Syncing",
        tint = ZenithTheme.accentCyan,
        modifier = Modifier
            .size(14.dp)
            .rotate(spinAngle)
    )
}

@Composable
private fun HeroNetBalanceCard(
    state: CashFlowUiState,
    financialContext: com.zenith.app.domain.FinancialContext,
    displayedTransactions: List<TransactionEntity>,
    netBalance: Double,
    totalIncome: Double,
    totalExpense: Double,
    onToggleHideBalance: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .testTag("net_balance_card")
    ) {
        val sparklinePoints = remember(displayedTransactions) {
            FinanceInsights.computeDailyBalanceSeries(displayedTransactions, days = 30)
        }
        val momDelta = remember(displayedTransactions) {
            FinanceInsights.computeMonthOverMonthDelta(displayedTransactions)
        }
        val sparkColor = if (netBalance >= 0) ZenithTheme.accentPreset.swatchColor else ZenithTheme.accentRed
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    brush = ZenithTheme.heroGradient,
                    shape = RoundedCornerShape(24.dp)
                )
                .border(0.75.dp, ZenithTheme.heroBorderColor, RoundedCornerShape(24.dp))
        ) {
            if (!state.isBalanceHidden && sparklinePoints.size >= 2) {
                com.zenith.app.ui.components.BalanceSparklineOverlay(
                    points = sparklinePoints,
                    lineColor = sparkColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .align(Alignment.BottomCenter)
                )
            }
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (financialContext.isFamilyModeActive && financialContext.activeFamily != null) {
                                "${financialContext.activeFamily.avatarEmoji} ${financialContext.activeFamily.name.uppercase()} BALANCE"
                            } else {
                                "TOTAL NET BALANCE"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = ZenithTheme.accentIndigo,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = onToggleHideBalance,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isBalanceHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle Balance Privacy",
                                tint = ZenithTheme.accentIndigo.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (displayedTransactions.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val badgeColor = if (netBalance >= 0) ZenithTheme.accentGreen else ZenithTheme.accentRed
                        Surface(
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.28f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (netBalance >= 0) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (netBalance >= 0) "Surplus" else "Deficit",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                RollingCounterText(
                    amount = netBalance,
                    currencySymbol = state.currencySymbol,
                    isMasked = state.isBalanceHidden,
                    decimalPlaces = 2,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    color = ZenithTheme.textPrimary,
                    letterSpacing = (-0.8).sp,
                    modifier = Modifier.fillMaxWidth()
                )

                val expDelta = momDelta.expenseDeltaPct
                if (!state.isBalanceHidden && expDelta != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val deltaGood = expDelta <= 0
                    val deltaColor = if (deltaGood) ZenithTheme.accentGreen else ZenithTheme.accentAmber
                    Text(
                        text = if (deltaGood) "▼ ${kotlin.math.abs(expDelta)}% lower spend vs last month"
                        else "▲ $expDelta% higher spend vs last month",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = deltaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ZenithTheme.cardSurface.copy(alpha = if (ZenithTheme.isDark) 0.65f else 0.90f),
                        border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ZenithTheme.accentGreen.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = ZenithTheme.accentGreen,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f, fill = true)) {
                                Text(
                                    "Income",
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                RollingCounterText(
                                    amount = totalIncome,
                                    currencySymbol = state.currencySymbol,
                                    prefix = "+",
                                    isMasked = state.isBalanceHidden,
                                    decimalPlaces = 0,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.accentGreen,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ZenithTheme.cardSurface.copy(alpha = if (ZenithTheme.isDark) 0.65f else 0.90f),
                        border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ZenithTheme.accentRed.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.ArrowUpward,
                                    contentDescription = null,
                                    tint = ZenithTheme.accentRed,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f, fill = true)) {
                                Text(
                                    "Spent",
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                RollingCounterText(
                                    amount = totalExpense,
                                    currencySymbol = state.currencySymbol,
                                    prefix = "-",
                                    isMasked = state.isBalanceHidden,
                                    decimalPlaces = 0,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.accentRed,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                if (totalIncome > 0.0 || totalExpense > 0.0) {
                    val flowVolume = (totalIncome + totalExpense).coerceAtLeast(1.0)
                    val inflowRatio = (totalIncome / flowVolume).toFloat().coerceIn(0.04f, 0.96f)
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.accentRed.copy(alpha = 0.38f))
                    ) {
                        if (totalIncome > 0.0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(if (totalExpense <= 0.0) 1f else inflowRatio)
                                    .clip(CircleShape)
                                    .background(ZenithTheme.accentGreen)
                            )
                        }
                    }
                }

                if (financialContext.isFamilyModeActive) {
                    val sharedLimit = remember(state.budgets, financialContext.activeFamily?.monthlyBudgetLimit) {
                        state.budgets.firstOrNull {
                            it.categoryName.equals("Overall", ignoreCase = true)
                        }?.monthlyLimit?.takeIf { it > 0.0 }
                            ?: financialContext.activeFamily?.monthlyBudgetLimit?.takeIf { it > 0.0 }
                            ?: state.budgets.sumOf { it.monthlyLimit }.takeIf { it > 0.0 }
                            ?: 0.0
                    }
                    if (sharedLimit > 0.0) {
                        val remaining = sharedLimit - totalExpense
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ZenithTheme.cardSurface.copy(alpha = if (ZenithTheme.isDark) 0.65f else 0.90f),
                            border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToBudgets() }
                                .testTag("home_shared_family_budget_strip")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Shared Family Budget",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZenithTheme.textSecondary
                                    )
                                    val numStyle = ZenithTheme.numberFormat
                                    val remainingLabel = if (state.isBalanceHidden) {
                                        "${state.currencySymbol}•••• left"
                                    } else if (remaining >= 0) {
                                        "${state.currencySymbol}${AmountFormatter.formatNumber(remaining, 0, numStyle)} left"
                                    } else {
                                        "Over by ${state.currencySymbol}${AmountFormatter.formatNumber(-remaining, 0, numStyle)}"
                                    }
                                    Text(
                                        text = remainingLabel,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (remaining >= 0) ZenithTheme.accentCyan else ZenithTheme.accentRed
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                val budgetProgress = (totalExpense / sharedLimit).toFloat().coerceIn(0f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(ZenithTheme.borderColor)
                                ) {
                                    if (budgetProgress > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(budgetProgress)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (remaining >= 0) ZenithTheme.accentCyan else ZenithTheme.accentRed)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuickActionCard(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    containerColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ZenithTheme.cardSurface,
        border = BorderStroke(0.75.dp, accentColor.copy(alpha = if (ZenithTheme.isDark) 0.22f else 0.28f)),
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(18.dp))
            .pressScaleClickable {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                onClick()
            }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LiquidGlassIconBadge(
                icon = icon,
                tint = accentColor,
                size = 34.dp,
                iconSize = 17.dp,
                contentDescription = label
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GlassActionButton(
    icon: ImageVector,
    contentDescription: String? = null,
    label: String? = null,
    modifier: Modifier = Modifier,
    accentColor: Color = ZenithTheme.accentGreen,
    onClick: () -> Unit
) {
    val description = contentDescription ?: label
    Surface(
        shape = CircleShape,
        color = ZenithTheme.glassCardBg,
        border = BorderStroke(1.dp, ZenithTheme.borderColor),
        modifier = modifier
            .fillMaxHeight()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = description,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
