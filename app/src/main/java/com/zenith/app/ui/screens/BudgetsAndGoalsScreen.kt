package com.zenith.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zenith.app.data.models.AutoPayReminderEntity
import com.zenith.app.data.models.BudgetEntity
import com.zenith.app.data.models.CategoryEntity
import com.zenith.app.data.models.SavingsGoalEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.repository.FamilyTxAttribution
import com.zenith.app.data.upi.RecurringSuggestion
import com.zenith.app.domain.FamilyMemberInfo
import com.zenith.app.domain.FinancialMode
import com.zenith.app.ui.components.AddAutoPayReminderDialog
import com.zenith.app.ui.components.CleanCard
import com.zenith.app.ui.components.GlassCard
import com.zenith.app.ui.components.ZenithFormDialogScaffold
import com.zenith.app.ui.components.bringIntoViewOnFocus
import com.zenith.app.ui.theme.ZenithTheme
import com.zenith.app.ui.viewmodel.CashFlowUiState
import java.text.SimpleDateFormat
import java.util.*

private val BUDGET_MONTH_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM", Locale.US)
}
private val BUDGET_YEAR_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy", Locale.US)
}

internal data class BudgetOverviewTotals(
    val totalBudgeted: Double,
    val totalSpent: Double,
    val hasOverallCap: Boolean
)

internal data class MemberSpendContribution(
    val userId: String,
    val displayName: String,
    val emoji: String,
    val amount: Double
)

private val BUDGET_DUE_DATE_FMT = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
}

private fun weekWindowBounds(nowMillis: Long): LongRange {
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
    }
    val start = cal.timeInMillis
    cal.add(Calendar.WEEK_OF_YEAR, 1)
    return start until cal.timeInMillis
}

private fun TransactionEntity.matchesBudgetWindow(
    budget: BudgetEntity,
    sdfMonth: SimpleDateFormat,
    sdfYear: SimpleDateFormat,
    weekBounds: LongRange
): Boolean {
    if (type != TransactionType.EXPENSE) return false
    if (!budget.categoryName.equals("Overall", ignoreCase = true) && category != budget.categoryName) {
        return false
    }
    return when (budget.periodType) {
        "MONTHLY" -> budget.monthYear.isNotBlank() && sdfMonth.format(Date(dateMillis)) == budget.monthYear
        "YEARLY" -> budget.monthYear.length >= 4 && sdfYear.format(Date(dateMillis)) == budget.monthYear.take(4)
        "WEEKLY" -> dateMillis in weekBounds
        else -> true
    }
}

/**
 * Computes total expenses for [budget] inside its configured period window
 * (`MONTHLY`, `WEEKLY`, `YEARLY`, or `CUSTOM`).
 */
internal fun calculateBudgetSpent(
    budget: BudgetEntity,
    transactions: List<TransactionEntity>,
    nowMillis: Long = System.currentTimeMillis()
): Double {
    val sdfMonth = BUDGET_MONTH_FMT.get()!!
    val sdfYear = BUDGET_YEAR_FMT.get()!!
    val weekBounds = weekWindowBounds(nowMillis)

    return transactions
        .asSequence()
        .filter { it.matchesBudgetWindow(budget, sdfMonth, sdfYear, weekBounds) }
        .sumOf { it.amount }
}

internal fun calculateBudgetSpentByMember(
    budget: BudgetEntity,
    transactions: List<TransactionEntity>,
    attributionByServerId: Map<String, FamilyTxAttribution>,
    members: List<FamilyMemberInfo>,
    nowMillis: Long = System.currentTimeMillis()
): List<MemberSpendContribution> {
    val sdfMonth = BUDGET_MONTH_FMT.get()!!
    val sdfYear = BUDGET_YEAR_FMT.get()!!
    val weekBounds = weekWindowBounds(nowMillis)
    val memberByUserId = members.associateBy { it.userId }
    val totals = LinkedHashMap<String, MemberSpendContribution>()

    transactions.forEach { tx ->
        if (!tx.matchesBudgetWindow(budget, sdfMonth, sdfYear, weekBounds)) return@forEach
        val attr = tx.serverId?.let { attributionByServerId[it] }
        val userId = attr?.paidByUserId ?: tx.createdByUserId ?: "unknown"
        val member = memberByUserId[userId]
        val name = (member?.displayName ?: attr?.paidByName ?: "Member").trim().ifBlank { "Member" }
        val emoji = member?.avatarEmoji ?: "🙂"
        val prev = totals[userId]
        totals[userId] = if (prev == null) {
            MemberSpendContribution(userId = userId, displayName = name, emoji = emoji, amount = tx.amount)
        } else {
            prev.copy(amount = prev.amount + tx.amount)
        }
    }
    return totals.values.sortedByDescending { it.amount }
}

internal fun computeBudgetOverviewTotals(
    filteredBudgets: List<BudgetEntity>,
    transactions: List<TransactionEntity>,
    isFamilyMode: Boolean,
    familyFallbackOverall: Double?,
    selectedPeriodFilter: String,
    nowMillis: Long = System.currentTimeMillis()
): BudgetOverviewTotals {
    val sdfMonth = BUDGET_MONTH_FMT.get()!!
    val currentMonthYear = sdfMonth.format(Date(nowMillis))
    val overallBudgets = filteredBudgets.filter { it.categoryName.equals("Overall", ignoreCase = true) }
    val categoryBudgets = filteredBudgets.filterNot { it.categoryName.equals("Overall", ignoreCase = true) }

    val explicitOverall = overallBudgets.firstOrNull()
    if (explicitOverall != null) {
        val categoryLimitSum = categoryBudgets.sumOf { it.monthlyLimit }
        return BudgetOverviewTotals(
            totalBudgeted = maxOf(explicitOverall.monthlyLimit, categoryLimitSum),
            totalSpent = calculateBudgetSpent(explicitOverall, transactions, nowMillis),
            hasOverallCap = true
        )
    }

    if (familyFallbackOverall != null && (selectedPeriodFilter == "ALL" || selectedPeriodFilter == "MONTHLY")) {
        val fallbackBudget = BudgetEntity(
            categoryName = "Overall",
            monthlyLimit = familyFallbackOverall,
            monthYear = currentMonthYear,
            periodType = "MONTHLY"
        )
        return BudgetOverviewTotals(
            totalBudgeted = maxOf(familyFallbackOverall, categoryBudgets.sumOf { it.monthlyLimit }),
            totalSpent = calculateBudgetSpent(fallbackBudget, transactions, nowMillis),
            hasOverallCap = true
        )
    }

    if (categoryBudgets.isNotEmpty()) {
        return BudgetOverviewTotals(
            totalBudgeted = categoryBudgets.sumOf { it.monthlyLimit },
            totalSpent = categoryBudgets.sumOf { calculateBudgetSpent(it, transactions, nowMillis) },
            hasOverallCap = false
        )
    }

    val familyMonthSpend = if (isFamilyMode) {
        calculateBudgetSpent(
            BudgetEntity(
                categoryName = "Overall",
                monthlyLimit = 0.0,
                monthYear = currentMonthYear,
                periodType = "MONTHLY"
            ),
            transactions,
            nowMillis
        )
    } else 0.0

    return BudgetOverviewTotals(
        totalBudgeted = 0.0,
        totalSpent = familyMonthSpend,
        hasOverallCap = false
    )
}

@Composable
fun BudgetsAndGoalsScreen(
    state: CashFlowUiState,
    onSaveBudget: (categoryName: String, limit: Double, periodType: String, customPeriodName: String, budgetId: Long) -> Unit,
    onDeleteBudget: (BudgetEntity) -> Unit,
    onSaveSavingsGoal: (SavingsGoalEntity) -> Unit,
    onDeleteSavingsGoal: (SavingsGoalEntity) -> Unit,
    onDepositToGoal: (SavingsGoalEntity, Double) -> Unit,
    onSaveAutoPayReminder: ((title: String, amount: Double, category: String, paymentMethod: String, frequency: String, dueDayOfMonth: Int, nextDueDateMillis: Long, isAutoDebit: Boolean, reminderDaysBefore: Int, notes: String, reminderId: Long) -> Unit)? = null,
    onDeleteAutoPayReminder: ((AutoPayReminderEntity) -> Unit)? = null,
    onTogglePauseAutoPayReminder: ((AutoPayReminderEntity) -> Unit)? = null,
    onMarkAutoPayPaid: ((AutoPayReminderEntity) -> Unit)? = null,
    recurringSuggestions: List<RecurringSuggestion> = emptyList(),
    onAddRecurringSuggestion: ((RecurringSuggestion) -> Unit)? = null,
    onDismissRecurringSuggestion: ((RecurringSuggestion) -> Unit)? = null,
    onOpenFamilyChat: (() -> Unit)? = null,
    bottomContentPadding: Dp = 144.dp
) {
    var showAddBudgetModal by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    var budgetToDelete by remember { mutableStateOf<BudgetEntity?>(null) }

    var showAddGoalModal by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var goalToDelete by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var selectedGoalForDeposit by remember { mutableStateOf<SavingsGoalEntity?>(null) }

    var showAddAutoPayModal by remember { mutableStateOf(false) }
    var editingAutoPay by remember { mutableStateOf<AutoPayReminderEntity?>(null) }
    var autoPayToDelete by remember { mutableStateOf<AutoPayReminderEntity?>(null) }

    var selectedPeriodFilter by remember { mutableStateOf("ALL") }
    var selectedSection by remember { mutableStateOf("ALL") }
    val isFamilyMode = state.activeMode == FinancialMode.FAMILY
    val canEditBudgets = !isFamilyMode || (state.activeFamilyRole?.canAdmin() == true)

    val filteredBudgets = remember(state.budgets, selectedPeriodFilter, isFamilyMode) {
        when (selectedPeriodFilter) {
            "MONTHLY" -> state.budgets.filter { it.periodType == "MONTHLY" }
            "WEEKLY" -> state.budgets.filter { it.periodType == "WEEKLY" }
            "YEARLY" -> state.budgets.filter { it.periodType == "YEARLY" }
            "CUSTOM" -> state.budgets.filter { it.periodType == "CUSTOM" || it.periodType == "YEARLY" }
            else -> state.budgets
        }
    }

    val familyFallbackOverall = remember(isFamilyMode, state.budgets, state.activeFamily) {
        if (isFamilyMode && state.budgets.none { it.categoryName.equals("Overall", ignoreCase = true) }) {
            (state.activeFamily?.monthlyBudgetLimit ?: 0.0).takeIf { it > 0.0 }
        } else null
    }

    // Use allTransactions so Activity filters never skew Budget burn rates, and avoid double-counting Overall + categories
    val overviewTotals = remember(
        filteredBudgets,
        state.allTransactions,
        isFamilyMode,
        familyFallbackOverall,
        selectedPeriodFilter
    ) {
        computeBudgetOverviewTotals(
            filteredBudgets = filteredBudgets,
            transactions = state.allTransactions,
            isFamilyMode = isFamilyMode,
            familyFallbackOverall = familyFallbackOverall,
            selectedPeriodFilter = selectedPeriodFilter
        )
    }
    val totalBudgeted = overviewTotals.totalBudgeted
    val totalSpentOnBudgets = overviewTotals.totalSpent
    val totalRemaining = remember(totalBudgeted, totalSpentOnBudgets) { totalBudgeted - totalSpentOnBudgets }
    val overallProgress = remember(totalBudgeted, totalSpentOnBudgets) {
        if (totalBudgeted > 0) (totalSpentOnBudgets / totalBudgeted).toFloat().coerceIn(0f, 1f) else 0f
    }
    val spentByBudgetId = remember(filteredBudgets, state.allTransactions) {
        val now = System.currentTimeMillis()
        filteredBudgets.associate { b -> b.id to calculateBudgetSpent(b, state.allTransactions, now) }
    }
    val memberSpendByBudgetId = remember(
        isFamilyMode,
        filteredBudgets,
        state.allTransactions,
        state.txAttributionByServerId,
        state.activeFamilyMembers
    ) {
        if (!isFamilyMode) emptyMap()
        else {
            val now = System.currentTimeMillis()
            filteredBudgets.associate { b ->
                b.id to calculateBudgetSpentByMember(
                    budget = b,
                    transactions = state.allTransactions,
                    attributionByServerId = state.txAttributionByServerId,
                    members = state.activeFamilyMembers,
                    nowMillis = now
                )
            }
        }
    }
    val overbudgetCount = remember(filteredBudgets, spentByBudgetId) {
        filteredBudgets.count { budget -> (spentByBudgetId[budget.id] ?: 0.0) > budget.monthlyLimit }
    }
    val overviewMemberSpend = remember(
        isFamilyMode,
        filteredBudgets,
        state.allTransactions,
        state.txAttributionByServerId,
        state.activeFamilyMembers
    ) {
        if (!isFamilyMode) emptyList()
        else {
            val sdfMonth = BUDGET_MONTH_FMT.get()!!
            val overallOrMonth = filteredBudgets.firstOrNull { it.categoryName.equals("Overall", ignoreCase = true) }
                ?: BudgetEntity(
                    categoryName = "Overall",
                    monthlyLimit = 0.0,
                    monthYear = sdfMonth.format(Date()),
                    periodType = "MONTHLY"
                )
            calculateBudgetSpentByMember(
                budget = overallOrMonth,
                transactions = state.allTransactions,
                attributionByServerId = state.txAttributionByServerId,
                members = state.activeFamilyMembers
            )
        }
    }

    val numberFormat = ZenithTheme.numberFormat
    val listState = rememberLazyListState()
    fun formatMoneyOrMask(amount: Double, decimals: Int = 2): String =
        if (state.isBalanceHidden) "${state.currencySymbol}••••"
        else "${state.currencySymbol}${com.zenith.app.data.util.AmountFormatter.formatNumber(amount, decimals, numberFormat)}"

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("budgets_lazy_column"),
        contentPadding = PaddingValues(top = 14.dp, bottom = bottomContentPadding)
    ) {
        // --- 0. UNIFIED PAGE HEADER ---
        item(key = "budgets_screen_header", contentType = "header") {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                Text(
                    text = "Budgets & Goals",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ZenithTheme.textPrimary
                )
                Text(
                    text = if (isFamilyMode && state.activeFamily != null) {
                        "${state.activeFamily.avatarEmoji} ${state.activeFamily.name} • Shared limits, goals & bills"
                    } else {
                        "Spending limits, savings targets & auto-pay"
                    },
                    fontSize = 12.sp,
                    color = if (isFamilyMode) ZenithTheme.accentCyan else ZenithTheme.textSecondary
                )
            }
        }

        if (!isFamilyMode) {
            item(key = "budgets_section_tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ZenithTheme.cardVariantSurface)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf(
                        "ALL" to "All",
                        "BUDGETS" to "Budgets",
                        "GOALS" to "Goals",
                        "AUTOPAY" to "Auto-Pay"
                    ).forEach { (key, label) ->
                        val isSelected = selectedSection == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isSelected) ZenithTheme.solidIndigo else Color.Transparent)
                                .clickable { selectedSection = key },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) ZenithTheme.onAccentFill else ZenithTheme.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // --- 1. BUDGET HEALTH OVERVIEW CLEAN CARD ---
        item {
            CleanCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                backgroundColor = ZenithTheme.cardGlassBackground
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = if (isFamilyMode) "Shared Family Budget" else "Budget Overview",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = if (isFamilyMode && state.activeFamily != null) {
                                val modeHint = if (canEditBudgets) "Admin controls active" else "Member view • Shared limits"
                                "${state.activeFamily.avatarEmoji} ${state.activeFamily.name} • $modeHint"
                            } else {
                                "Tracking ${state.budgets.size} active spending limits"
                            },
                            fontSize = 12.sp,
                            color = if (isFamilyMode) ZenithTheme.accentCyan else ZenithTheme.textSecondary
                        )
                    }

                    AnimatedVisibility(visible = overbudgetCount > 0) {
                        Surface(
                            color = ZenithTheme.accentRed.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ZenithTheme.accentRed.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = ZenithTheme.accentRed,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "$overbudgetCount Over",
                                    color = ZenithTheme.accentRed,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (totalBudgeted <= 0.0 && isFamilyMode) "Spent This Month" else "Total Spent",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary
                        )
                        Text(
                            text = formatMoneyOrMask(totalSpentOnBudgets),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (totalSpentOnBudgets > totalBudgeted && totalBudgeted > 0) ZenithTheme.accentRed else ZenithTheme.textPrimary
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Total Budgeted",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary
                        )
                        Text(
                            text = if (totalBudgeted > 0.0) formatMoneyOrMask(totalBudgeted) else "Not Set",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (totalBudgeted > 0.0) ZenithTheme.textPrimary else ZenithTheme.textMuted
                        )
                    }
                }

                if (totalBudgeted > 0.0) {
                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { overallProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape),
                        color = when {
                            overallProgress >= 1.0f -> ZenithTheme.accentRed
                            overallProgress >= 0.8f -> ZenithTheme.accentAmber
                            else -> ZenithTheme.accentGreen
                        },
                        trackColor = ZenithTheme.cardVariantSurface,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (totalRemaining >= 0) {
                                "Remaining: ${formatMoneyOrMask(totalRemaining)}"
                            } else {
                                "Over budget by ${formatMoneyOrMask(-totalRemaining)}"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (totalRemaining < 0) ZenithTheme.accentRed else ZenithTheme.accentGreen
                        )

                        Text(
                            text = "${(overallProgress * 100).toInt()}% Used",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                    }

                    // Safe-to-Spend Daily Allowance & Pace Indicator
                    val safeSummary = remember(totalBudgeted, totalSpentOnBudgets) {
                        com.zenith.app.data.util.FinanceInsights.computeSafeToSpend(totalBudgeted, totalSpentOnBudgets)
                    }
                    val (paceLabel, paceColor) = when (safeSummary.paceStatus) {
                        "OVER" -> "Over Cap" to ZenithTheme.accentRed
                        "FAST" -> "Spending Fast" to ZenithTheme.accentAmber
                        else -> "On Track" to ZenithTheme.accentGreen
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = paceColor.copy(alpha = 0.12f),
                        border = BorderStroke(0.75.dp, paceColor.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth().testTag("safe_to_spend_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (safeSummary.paceStatus == "OVER") "Daily allowance exhausted" else "Safe to spend today",
                                    fontSize = 10.5.sp,
                                    color = ZenithTheme.textSecondary
                                )
                                Text(
                                    text = if (safeSummary.paceStatus == "OVER") {
                                        "${safeSummary.daysRemaining}d left in month"
                                    } else {
                                        "${formatMoneyOrMask(safeSummary.dailyAllowance, 0)}/day • ${safeSummary.daysRemaining}d left"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ZenithTheme.textPrimary
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = paceColor.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = paceLabel,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = paceColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (isFamilyMode && !canEditBudgets) {
                            "No monthly cap set yet — showing live shared spend for this month."
                        } else {
                            "Create a category or overall cap below to track % used."
                        },
                        fontSize = 11.sp,
                        color = ZenithTheme.textSecondary
                    )
                }

                if (isFamilyMode && overviewMemberSpend.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Monthly Spend by Member",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("family_budget_member_breakdown"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(overviewMemberSpend, key = { "overview_member_${it.userId}" }) { contrib ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZenithTheme.cardVariantSurface,
                                border = BorderStroke(1.dp, ZenithTheme.borderColor)
                            ) {
                                Text(
                                    text = "${contrib.emoji} ${contrib.displayName}: ${formatMoneyOrMask(contrib.amount, decimals = 0)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZenithTheme.textPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 2. CATEGORY BUDGETS HEADER ---
        if (isFamilyMode || selectedSection == "ALL" || selectedSection == "BUDGETS") {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = if (isFamilyMode) "Shared Category Budgets" else "Category Budgets",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary
                    )
                    Text(
                        text = if (canEditBudgets) {
                            if (isFamilyMode) "Set shared limits for monthly, weekly or yearly periods"
                            else "Set spending limits for monthly, weekly or custom periods"
                        } else {
                            "Only Family Admins/Owner can create or edit shared budgets"
                        },
                        fontSize = 12.sp,
                        color = ZenithTheme.textSecondary
                    )
                }

                if (canEditBudgets) {
                    Button(
                        onClick = {
                            editingBudget = null
                            showAddBudgetModal = true
                        },
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("add_budget_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Budget", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Horizontally Scrollable Period Filter Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val lastFilterKey = if (isFamilyMode) "YEARLY" else "CUSTOM"
                val lastFilterLabel = if (isFamilyMode) "Yearly" else "Custom"
                listOf(
                    "ALL" to "All (${state.budgets.size})",
                    "MONTHLY" to "Monthly",
                    "WEEKLY" to "Weekly",
                    lastFilterKey to lastFilterLabel
                ).forEach { (key, label) ->
                    item(key = "period_$key") {
                        val isSelected = selectedPeriodFilter == key
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = if (isSelected) ZenithTheme.accentIndigo.copy(alpha = 0.18f) else ZenithTheme.cardSurface,
                            border = BorderStroke(
                                0.75.dp,
                                if (isSelected) ZenithTheme.accentIndigo.copy(alpha = 0.45f) else ZenithTheme.borderColor
                            ),
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .clickable { selectedPeriodFilter = key }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) ZenithTheme.accentIndigo else ZenithTheme.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        // --- 3. BUDGET ITEMS LIST ---
        if (filteredBudgets.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    backgroundColor = ZenithTheme.glassCardBg
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.zenith.app.ui.components.live.ZuppiMascot(
                            sessionState = com.zenith.app.data.ai.live.LiveSessionState.Listening,
                            userAudioLevel = 0f,
                            modelAudioLevel = 0f,
                            size = 54.dp,
                            showRing = false,
                            isCompact = true
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFamilyMode) "No shared budgets yet" else "No budgets yet",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = ZenithTheme.textPrimary
                            )
                            Text(
                                text = when {
                                    isFamilyMode && !canEditBudgets ->
                                        "Your Family Admin hasn't added limits yet."
                                    isFamilyMode ->
                                        "Create an Overall or category limit for your family."
                                    else ->
                                        "Set a spending cap to track % used automatically."
                                },
                                fontSize = 11.5.sp,
                                color = ZenithTheme.textSecondary
                            )
                        }
                    }
                    if (isFamilyMode && !canEditBudgets && onOpenFamilyChat != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onOpenFamilyChat,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("family_budget_chat_cta")
                        ) {
                            Icon(
                                Icons.Rounded.ChatBubbleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ask in Family Chat", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            items(
                items = filteredBudgets,
                key = { "budget_${it.id}" },
                contentType = { "budget_item" }
            ) { budget ->
                val categorySpent = spentByBudgetId[budget.id] ?: 0.0
                val memberSpendForBudget = memberSpendByBudgetId[budget.id] ?: emptyList()

                val remaining = budget.monthlyLimit - categorySpent
                val progress = if (budget.monthlyLimit > 0) (categorySpent / budget.monthlyLimit).toFloat().coerceIn(0f, 1f) else 0f
                val isOver = categorySpent > budget.monthlyLimit
                val isNearLimit = progress >= (state.budgetAlertThresholdPct / 100f) && !isOver

                val periodLabel = when (budget.periodType) {
                    "WEEKLY" -> "Weekly"
                    "YEARLY" -> "Yearly"
                    "CUSTOM" -> if (budget.customPeriodName.isNotBlank()) budget.customPeriodName else "Custom"
                    else -> "Monthly"
                }

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    backgroundColor = if (isOver) ZenithTheme.accentRed.copy(alpha = 0.06f) else ZenithTheme.glassCardBg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = budget.categoryName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    color = ZenithTheme.cardVariantSurface,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = periodLabel,
                                        fontSize = 10.sp,
                                        color = ZenithTheme.textSecondary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                val badgeColor = when {
                                    isOver -> ZenithTheme.accentRed
                                    isNearLimit -> ZenithTheme.accentAmber
                                    else -> ZenithTheme.accentGreen
                                }
                                Surface(
                                    color = badgeColor.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isOver -> "Over Budget"
                                            isNearLimit -> "Near Limit"
                                            else -> "Healthy"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            if (isOver) {
                                Text(
                                    text = "Over limit by ${formatMoneyOrMask(categorySpent - budget.monthlyLimit)}!",
                                    fontSize = 12.sp,
                                    color = ZenithTheme.accentRed,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = "${formatMoneyOrMask(remaining)} left of ${formatMoneyOrMask(budget.monthlyLimit)} limit",
                                    fontSize = 12.sp,
                                    color = ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (canEditBudgets) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        editingBudget = budget
                                        showAddBudgetModal = true
                                    },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit",
                                        tint = ZenithTheme.accentGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { budgetToDelete = budget },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete",
                                        tint = ZenithTheme.accentRed.copy(alpha = 0.8f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val clampedProgress = progress.coerceIn(0f, 1f)
                    val progressColor = when {
                        isOver -> ZenithTheme.accentRed
                        progress >= 0.75f -> ZenithTheme.accentAmber
                        else -> ZenithTheme.accentGreen
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Spent: ${formatMoneyOrMask(categorySpent)}",
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary,
                            maxLines = 1
                        )
                        Text(
                            text = "${(progress * 100).toInt()}% Used",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = progressColor,
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.cardVariantSurface)
                    ) {
                        if (clampedProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(clampedProgress)
                                    .clip(CircleShape)
                                    .background(progressColor)
                            )
                        }
                    }

                    if (isFamilyMode && memberSpendForBudget.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(memberSpendForBudget, key = { "b_${budget.id}_m_${it.userId}" }) { contrib ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ZenithTheme.cardVariantSurface
                                ) {
                                    Text(
                                        text = "${contrib.emoji} ${contrib.displayName}: ${formatMoneyOrMask(contrib.amount, decimals = 0)}",
                                        fontSize = 10.sp,
                                        color = ZenithTheme.textSecondary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "budgets_goals_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(20.dp))
        }
        }

        if (isFamilyMode) {
            item(key = "family_budgets_scope_note", contentType = "info_card") {
                Spacer(modifier = Modifier.height(14.dp))
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("family_budgets_scope_note"),
                    backgroundColor = ZenithTheme.glassCardBg
                ) {
                    Text(
                        text = "Personal Savings Goals & Auto-Pay reminders remain isolated inside Personal Mode.",
                        fontSize = 12.sp,
                        color = ZenithTheme.textSecondary
                    )
                }
            }
        }

        // --- 4. SAVINGS GOALS SECTION (Personal Mode Only) ---
        if (!isFamilyMode) {
        if (selectedSection == "ALL" || selectedSection == "GOALS") {
        item(key = "savings_goals_header", contentType = "section_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Savings Goals",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            editingGoal = null
                            showAddGoalModal = true
                        },
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("add_goal_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Goal", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Track your savings progress towards big purchases",
                    fontSize = 12.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        if (state.savingsGoals.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    backgroundColor = ZenithTheme.glassCardBg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(ZenithTheme.accentGreen.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Savings,
                                contentDescription = null,
                                tint = ZenithTheme.accentGreen,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No savings goals added yet. Tap '+ New Goal' to set target milestones.",
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            items(
                items = state.savingsGoals,
                key = { "goal_${it.id}" },
                contentType = { "goal_item" }
            ) { goal ->
                val progress = if (goal.targetAmount > 0) (goal.currentAmount / goal.targetAmount).toFloat().coerceIn(0f, 1f) else 0f
                val percentInt = (progress * 100).toInt()

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    backgroundColor = ZenithTheme.glassCardBg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ZenithTheme.accentGreen.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Savings,
                                    contentDescription = null,
                                    tint = ZenithTheme.accentGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = goal.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$percentInt% Achieved",
                                    fontSize = 12.sp,
                                    color = ZenithTheme.accentGreen,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { selectedGoalForDeposit = goal },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(36.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("+ Deposit", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }

                            IconButton(
                                onClick = {
                                    editingGoal = goal
                                    showAddGoalModal = true
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = ZenithTheme.accentGreen, modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = { goalToDelete = goal },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ZenithTheme.accentRed.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Saved: ${formatMoneyOrMask(goal.currentAmount)}",
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary
                        )
                        Text(
                            text = "Target: ${formatMoneyOrMask(goal.targetAmount)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenithTheme.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val clampedGoalProgress = progress.coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.cardVariantSurface)
                    ) {
                        if (clampedGoalProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(clampedGoalProgress)
                                    .clip(CircleShape)
                                    .background(if (progress >= 1f) ZenithTheme.accentAmber else ZenithTheme.accentGreen)
                            )
                        }
                    }
                }
            }
        }
        }

        // --- 5. AUTO-PAY & RECURRING BILLS SECTION ---
        if (selectedSection == "ALL" || selectedSection == "AUTOPAY") {
        item {
            if (selectedSection == "ALL") {
                Spacer(modifier = Modifier.height(22.dp))
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto-Pay & Bills",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ZenithTheme.accentPurple.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ZenithTheme.accentPurple.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "${state.autoPayReminders.count { !it.isPaused }} Active",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentPurple,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            editingAutoPay = null
                            showAddAutoPayModal = true
                        },
                        modifier = Modifier
                            .height(40.dp)
                            .testTag("add_autopay_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Reminder", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Track subscriptions, utilities & avoid late fees",
                    fontSize = 12.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        if (recurringSuggestions.isNotEmpty()) {
            items(recurringSuggestions, key = { "rec_suggest_${it.title.lowercase()}_${it.frequency}" }) { suggestion ->
                CleanCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag("card_recurring_suggestion"),
                    backgroundColor = ZenithTheme.accentAmber.copy(alpha = 0.09f),
                    borderColor = ZenithTheme.accentAmber.copy(alpha = 0.30f),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = suggestion.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = ZenithTheme.accentAmber.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = suggestion.frequency,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.accentAmber,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Detected ${suggestion.occurrenceCount}× around ${formatMoneyOrMask(suggestion.amount)} • Track as bill?",
                                fontSize = 11.5.sp,
                                color = ZenithTheme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { onAddRecurringSuggestion?.invoke(suggestion) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Track",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.accentGreen
                                )
                            }
                            IconButton(
                                onClick = { onDismissRecurringSuggestion?.invoke(suggestion) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss suggestion",
                                    tint = ZenithTheme.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.autoPayReminders.isNotEmpty()) {
            item(key = "autopay_burn_rate") {
                val burn = remember(state.autoPayReminders) {
                    com.zenith.app.data.util.FinanceInsights.computeSubscriptionBurnRate(state.autoPayReminders)
                }
                com.zenith.app.ui.components.SubscriptionsHubCard(
                    summary = burn,
                    currencySymbol = state.currencySymbol,
                    isMasked = state.isBalanceHidden
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (state.autoPayReminders.isEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    backgroundColor = ZenithTheme.glassCardBg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(ZenithTheme.accentPurple.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = ZenithTheme.accentPurple,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No recurring bills yet. Tap '+ New Reminder' for Wi-Fi, rent, or subscriptions.",
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            items(
                items = state.autoPayReminders,
                key = { "autopay_${it.id}" },
                contentType = { "autopay_item" }
            ) { reminder ->
                val diffDays = remember(reminder.nextDueDateMillis) {
                    val now = System.currentTimeMillis()
                    ((reminder.nextDueDateMillis - now) / (1000 * 60 * 60 * 24)).toInt()
                }
                val dueDateFormatted = remember(reminder.nextDueDateMillis) {
                    BUDGET_DUE_DATE_FMT.get()!!.format(Date(reminder.nextDueDateMillis))
                }

                CleanCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    backgroundColor = ZenithTheme.cardGlassBackground
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (reminder.isAutoDebit) ZenithTheme.accentPurple.copy(alpha = 0.16f) else ZenithTheme.accentGreen.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (reminder.isAutoDebit) Icons.Rounded.FlashOn else Icons.Rounded.Receipt,
                                    contentDescription = null,
                                    tint = if (reminder.isAutoDebit) ZenithTheme.accentPurple else ZenithTheme.accentGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = reminder.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.textPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (reminder.isAutoDebit) ZenithTheme.accentPurple.copy(alpha = 0.16f) else ZenithTheme.accentCyan.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (reminder.isAutoDebit) "Auto-Debit" else "Manual Pay",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (reminder.isAutoDebit) ZenithTheme.accentPurple else ZenithTheme.accentCyan,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(
                                    text = "${reminder.frequency.lowercase().replaceFirstChar { it.uppercase() }} • Due $dueDateFormatted",
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatMoneyOrMask(reminder.amount),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary
                            )

                            val badgeColor = when {
                                reminder.isPaused -> ZenithTheme.textMuted
                                diffDays <= 0 -> ZenithTheme.accentRed
                                diffDays <= reminder.reminderDaysBefore -> ZenithTheme.accentAmber
                                else -> ZenithTheme.accentGreen
                            }
                            val badgeText = when {
                                reminder.isPaused -> "Paused"
                                diffDays < 0 -> "Overdue"
                                diffDays == 0 -> "Due Today"
                                else -> "In $diffDays days"
                            }

                            Text(
                                text = badgeText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = {
                                    editingAutoPay = reminder
                                    showAddAutoPayModal = true
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = ZenithTheme.textSecondary, modifier = Modifier.size(18.dp))
                            }

                            IconButton(
                                onClick = { onTogglePauseAutoPayReminder?.invoke(reminder) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (reminder.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (reminder.isPaused) "Resume" else "Pause",
                                    tint = ZenithTheme.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = { autoPayToDelete = reminder },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = ZenithTheme.accentRed.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
                            }
                        }

                        Button(
                            onClick = { onMarkAutoPayPaid?.invoke(reminder) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.accentGreen.copy(alpha = 0.18f),
                                contentColor = ZenithTheme.accentGreen
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mark Paid", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        }
        }

        item(key = "budgets_bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // --- MODALS & DIALOGS ---

    if (showAddBudgetModal) {
        AddOrEditBudgetModal(
            categories = state.categories,
            existingBudget = editingBudget,
            currencySymbol = state.currencySymbol,
            isFamilyMode = isFamilyMode,
            onDismiss = {
                showAddBudgetModal = false
                editingBudget = null
            },
            onSave = { category, limit, periodType, customName ->
                onSaveBudget(
                    category,
                    limit,
                    periodType,
                    customName,
                    editingBudget?.id ?: 0L
                )
                showAddBudgetModal = false
                editingBudget = null
            }
        )
    }

    budgetToDelete?.let { budget ->
        AlertDialog(
            onDismissRequest = { budgetToDelete = null },
            title = { Text("Delete Budget", color = ZenithTheme.textPrimary) },
            text = { Text("Are you sure you want to delete the budget for '${budget.categoryName}'?", color = ZenithTheme.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBudget(budget)
                        budgetToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidRed)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { budgetToDelete = null }) {
                    Text("Cancel", color = ZenithTheme.textSecondary)
                }
            },
            containerColor = ZenithTheme.cardSurface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showAddGoalModal) {
        AddOrEditGoalModal(
            currencySymbol = state.currencySymbol,
            existingGoal = editingGoal,
            onDismiss = {
                showAddGoalModal = false
                editingGoal = null
            },
            onSave = { title, target, current ->
                val goal = editingGoal?.copy(
                    title = title,
                    targetAmount = target,
                    currentAmount = current
                ) ?: SavingsGoalEntity(
                    title = title,
                    targetAmount = target,
                    currentAmount = current
                )
                onSaveSavingsGoal(goal)
                showAddGoalModal = false
                editingGoal = null
            }
        )
    }

    goalToDelete?.let { goal ->
        AlertDialog(
            onDismissRequest = { goalToDelete = null },
            title = { Text("Delete Goal", color = ZenithTheme.textPrimary) },
            text = { Text("Are you sure you want to delete the goal '${goal.title}'?", color = ZenithTheme.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSavingsGoal(goal)
                        goalToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidRed)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { goalToDelete = null }) {
                    Text("Cancel", color = ZenithTheme.textSecondary)
                }
            },
            containerColor = ZenithTheme.cardSurface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    selectedGoalForDeposit?.let { goal ->
        DepositGoalModal(
            goal = goal,
            currencySymbol = state.currencySymbol,
            onDismiss = { selectedGoalForDeposit = null },
            onDeposit = { amount ->
                onDepositToGoal(goal, amount)
                selectedGoalForDeposit = null
            }
        )
    }

    if (showAddAutoPayModal) {
        AddAutoPayReminderDialog(
            currencySymbol = state.currencySymbol,
            initialReminder = editingAutoPay,
            defaultPaymentMethod = state.defaultPaymentMethod,
            onDismiss = {
                showAddAutoPayModal = false
                editingAutoPay = null
            },
            onSave = { title, amount, category, paymentMethod, frequency, dueDayOfMonth, nextDueDateMillis, isAutoDebit, reminderDaysBefore, notes, reminderId ->
                onSaveAutoPayReminder?.invoke(
                    title, amount, category, paymentMethod, frequency, dueDayOfMonth, nextDueDateMillis, isAutoDebit, reminderDaysBefore, notes, reminderId
                )
                showAddAutoPayModal = false
                editingAutoPay = null
            }
        )
    }

    autoPayToDelete?.let { reminder ->
        AlertDialog(
            onDismissRequest = { autoPayToDelete = null },
            title = { Text("Delete Reminder?", fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary) },
            text = { Text("Are you sure you want to delete the reminder for '${reminder.title}'?", color = ZenithTheme.textSecondary, fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAutoPayReminder?.invoke(reminder)
                        autoPayToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidRed)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { autoPayToDelete = null }) {
                    Text("Cancel")
                }
            },
            containerColor = ZenithTheme.cardSurface,
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AddOrEditBudgetModal(
    categories: List<CategoryEntity>,
    existingBudget: BudgetEntity?,
    currencySymbol: String,
    isFamilyMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (categoryName: String, limit: Double, periodType: String, customPeriodName: String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val limitBringIntoView = remember { BringIntoViewRequester() }
    val customPeriodFocus = remember { FocusRequester() }
    val customPeriodBringIntoView = remember { BringIntoViewRequester() }
    val selectableCategories = remember(categories) {
        val overallEntry = CategoryEntity(name = "Overall", iconName = "AccountBalanceWallet", colorHex = "#06B6D4", type = TransactionType.EXPENSE)
        val expenseCats = categories.filter { it.type == TransactionType.EXPENSE || !it.name.equals("Income", ignoreCase = true) }
        (listOf(overallEntry) + expenseCats.filterNot { it.name.equals("Overall", ignoreCase = true) }).ifEmpty { listOf(overallEntry) }
    }
    var selectedCat by remember {
        mutableStateOf(existingBudget?.categoryName ?: selectableCategories.firstOrNull()?.name ?: "Food & Dining")
    }
    var limitText by remember {
        mutableStateOf(existingBudget?.monthlyLimit?.let { if (it > 0) it.toString() else "" } ?: "")
    }
    var selectedPeriodType by remember {
        mutableStateOf(
            existingBudget?.periodType?.let {
                if (isFamilyMode && it == "CUSTOM") "MONTHLY" else it
            } ?: "MONTHLY"
        )
    }
    var customPeriodTitle by remember {
        mutableStateOf(existingBudget?.customPeriodName ?: "")
    }
    val periodOptions = remember(isFamilyMode) {
        if (isFamilyMode) listOf("MONTHLY" to "Monthly", "WEEKLY" to "Weekly", "YEARLY" to "Yearly")
        else listOf("MONTHLY" to "Monthly", "WEEKLY" to "Weekly", "CUSTOM" to "Custom")
    }

    val parsedLimit = limitText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val isLimitValid = parsedLimit > 0.0

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        header = {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (existingBudget == null) "Create Budget Limit" else "Edit Budget Limit",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
                Text(
                    text = if (isFamilyMode) "Track shared spending for any category" else "Track and limit spending for any category",
                    fontSize = 12.sp,
                    color = ZenithTheme.textSecondary
                )
            }
        },
        footer = {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (isLimitValid) {
                            onSave(selectedCat, parsedLimit, selectedPeriodType, if (isFamilyMode) "" else customPeriodTitle)
                        }
                    },
                    enabled = isLimitValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_budget_modal_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen)
                ) {
                    Text(if (existingBudget == null) "Save Budget" else "Update Budget", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it },
                label = { Text("Budget Limit ($currencySymbol)") },
                isError = limitText.isNotBlank() && !isLimitValid,
                supportingText = if (limitText.isNotBlank() && !isLimitValid) {
                    { Text("Enter a valid limit greater than 0", fontSize = 11.sp) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = if (!isFamilyMode && selectedPeriodType == "CUSTOM") ImeAction.Next else ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onNext = { customPeriodFocus.requestFocus() },
                    onDone = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus(limitBringIntoView)
                    .testTag("budget_limit_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text("Budgeting Period", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                periodOptions.forEach { (typeKey, label) ->
                    FilterChip(
                        colors = ZenithTheme.filterChipColors(),
                        border = ZenithTheme.filterChipBorder(selected = selectedPeriodType == typeKey),
                        selected = selectedPeriodType == typeKey,
                        onClick = { selectedPeriodType = typeKey },
                        label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    )
                }
            }

            if (!isFamilyMode && selectedPeriodType == "CUSTOM") {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = customPeriodTitle,
                    onValueChange = { customPeriodTitle = it },
                    label = { Text("Custom Period Title (e.g. Vacation, Q3)") },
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
                        .focusRequester(customPeriodFocus)
                        .bringIntoViewOnFocus(customPeriodBringIntoView)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text("Select Category", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary)
            Spacer(modifier = Modifier.height(6.dp))

            // Scrollable list of ALL categories (no .take(6) truncation)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                selectableCategories.forEach { cat ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedCat = cat.name }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedCat == cat.name,
                            onClick = { selectedCat = cat.name }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(cat.name, fontSize = 14.sp, color = ZenithTheme.textPrimary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AddOrEditGoalModal(
    currencySymbol: String,
    existingGoal: SavingsGoalEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, targetAmount: Double, currentAmount: Double) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val targetFocus = remember { FocusRequester() }
    val currentFocus = remember { FocusRequester() }
    val titleBringIntoView = remember { BringIntoViewRequester() }
    val targetBringIntoView = remember { BringIntoViewRequester() }
    val currentBringIntoView = remember { BringIntoViewRequester() }
    var title by remember { mutableStateOf(existingGoal?.title ?: "") }
    var targetText by remember { mutableStateOf(existingGoal?.targetAmount?.toString() ?: "") }
    var currentText by remember { mutableStateOf(existingGoal?.currentAmount?.toString() ?: "0") }

    val parsedTarget = targetText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val parsedCurrent = currentText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val isGoalValid = title.isNotBlank() && parsedTarget > 0.0

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        header = {
            Text(
                if (existingGoal == null) "Create Savings Goal" else "Edit Savings Goal",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = ZenithTheme.textPrimary
            )
        },
        footer = {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (isGoalValid) onSave(title.trim(), parsedTarget, parsedCurrent)
                    },
                    enabled = isGoalValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_goal_modal_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen)
                ) {
                    Text(if (existingGoal == null) "Create Goal" else "Update Goal", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Goal Title (e.g. Emergency Fund, Trip)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { targetFocus.requestFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus(titleBringIntoView)
                    .testTag("goal_title_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = targetText,
                onValueChange = { targetText = it },
                label = { Text("Target Amount ($currencySymbol)") },
                isError = targetText.isNotBlank() && parsedTarget <= 0.0,
                supportingText = if (targetText.isNotBlank() && parsedTarget <= 0.0) {
                    { Text("Enter a target amount greater than 0", fontSize = 11.sp) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { currentFocus.requestFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(targetFocus)
                    .bringIntoViewOnFocus(targetBringIntoView)
                    .testTag("goal_target_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = currentText,
                onValueChange = { currentText = it },
                label = { Text("Current Saved ($currencySymbol)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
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
                    .focusRequester(currentFocus)
                    .bringIntoViewOnFocus(currentBringIntoView)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DepositGoalModal(
    goal: SavingsGoalEntity,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onDeposit: (Double) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val depositBringIntoView = remember { BringIntoViewRequester() }
    var depositText by remember { mutableStateOf("") }

    val parsedDeposit = depositText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val isDepositValid = parsedDeposit > 0.0

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        header = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text("Deposit to ${goal.title}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                Text(
                    "Current Saved: $currencySymbol${String.format(Locale.US, "%,.2f", goal.currentAmount)} / $currencySymbol${String.format(Locale.US, "%,.2f", goal.targetAmount)}",
                    fontSize = 12.sp,
                    color = ZenithTheme.textSecondary
                )
            }
        },
        footer = {
            Box(
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (isDepositValid) onDeposit(parsedDeposit)
                    },
                    enabled = isDepositValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_deposit_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen)
                ) {
                    Text("Add Funds", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = depositText,
                onValueChange = { depositText = it },
                label = { Text("Deposit Amount ($currencySymbol)") },
                isError = depositText.isNotBlank() && !isDepositValid,
                supportingText = if (depositText.isNotBlank() && !isDepositValid) {
                    { Text("Enter a deposit amount greater than 0", fontSize = 11.sp) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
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
                    .bringIntoViewOnFocus(depositBringIntoView)
                    .testTag("deposit_amount_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Fast deposit shortcut chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(500.0, 1000.0, 2500.0, 5000.0).forEach { quickAmt ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ZenithTheme.cardVariantSurface,
                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                val current = depositText.toDoubleOrNull() ?: 0.0
                                depositText = (current + quickAmt).toInt().toString()
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+$currencySymbol${quickAmt.toInt()}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentGreen
                            )
                        }
                    }
                }
            }
        }
    }
}
