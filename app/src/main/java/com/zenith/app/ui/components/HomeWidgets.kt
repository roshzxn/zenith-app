package com.zenith.app.ui.components

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.BudgetEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.ui.theme.ZenithTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class HomeWidgetType(
    val title: String,
    val subtitle: String,
    val defaultEnabled: Boolean,
    val icon: ImageVector,
    val launcherProviderClass: String
) {
    TOTAL_BALANCE(
        title = "Total Balance",
        subtitle = "Net balance, surplus/deficit status & quick privacy mask",
        defaultEnabled = true,
        icon = Icons.Default.AccountBalanceWallet,
        launcherProviderClass = "com.zenith.app.widget.ZenithBalanceWidgetProvider"
    ),
    MONTHLY_INCOME_EXPENSE(
        title = "Monthly Income & Expense",
        subtitle = "This month's inflows, outflows, and net savings progress",
        defaultEnabled = true,
        icon = Icons.Default.SwapVert,
        launcherProviderClass = "com.zenith.app.widget.ZenithMonthlyCashflowWidgetProvider"
    ),
    WEEKLY_SPENDING_OVERVIEW(
        title = "Weekly Spending Overview",
        subtitle = "Rolling 7-day daily spending bars and peak day tracker",
        defaultEnabled = true,
        icon = Icons.Default.BarChart,
        launcherProviderClass = "com.zenith.app.widget.ZenithWeeklySpendWidgetProvider"
    ),
    BUDGET_PROGRESS(
        title = "Budget Progress",
        subtitle = "Live spending vs limit across your top budgets",
        defaultEnabled = true,
        icon = Icons.Default.TrackChanges,
        launcherProviderClass = "com.zenith.app.widget.ZenithBudgetWidgetProvider"
    ),
    RECENT_TRANSACTIONS(
        title = "Recent Transactions",
        subtitle = "Your latest entries with instant detail access",
        defaultEnabled = true,
        icon = Icons.AutoMirrored.Filled.ReceiptLong,
        launcherProviderClass = "com.zenith.app.widget.ZenithRecentTxWidgetProvider"
    )
}

data class HomeWidgetConfigItem(
    val type: HomeWidgetType,
    val enabled: Boolean = type.defaultEnabled
)

object HomeWidgetPrefsStore {
    private const val PREFS_NAME = "zenith_widget_prefs"
    private const val KEY_LAYOUT = "home_widget_layout_v1"

    fun defaultLayout(): List<HomeWidgetConfigItem> =
        HomeWidgetType.entries.map { HomeWidgetConfigItem(type = it, enabled = it.defaultEnabled) }

    fun load(context: Context): List<HomeWidgetConfigItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LAYOUT, null)
        return deserialize(raw)
    }

    fun save(context: Context, items: List<HomeWidgetConfigItem>): List<HomeWidgetConfigItem> {
        val normalized = normalize(items)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAYOUT, serialize(normalized))
            .apply()
        return normalized
    }

    fun reset(context: Context): List<HomeWidgetConfigItem> {
        val defaults = defaultLayout()
        return save(context, defaults)
    }

    fun setVisibility(
        context: Context,
        type: HomeWidgetType,
        enabled: Boolean
    ): List<HomeWidgetConfigItem> {
        val current = load(context)
        val updated = current.map { item ->
            if (item.type == type) item.copy(enabled = enabled) else item
        }
        return save(context, updated)
    }

    fun move(
        context: Context,
        type: HomeWidgetType,
        direction: Int
    ): List<HomeWidgetConfigItem> {
        val current = load(context).toMutableList()
        val index = current.indexOfFirst { it.type == type }
        if (index == -1) return current
        val target = (index + direction).coerceIn(0, current.lastIndex)
        if (target == index) return current
        val moved = current.removeAt(index)
        current.add(target, moved)
        return save(context, current)
    }

    internal fun serialize(items: List<HomeWidgetConfigItem>): String =
        normalize(items).joinToString(",") { "${it.type.name}:${if (it.enabled) 1 else 0}" }

    internal fun deserialize(raw: String?): List<HomeWidgetConfigItem> {
        if (raw.isNullOrBlank()) return defaultLayout()
        val parsed = raw.split(",").mapNotNull { token ->
            val parts = token.split(":")
            val type = runCatching { HomeWidgetType.valueOf(parts.firstOrNull().orEmpty()) }.getOrNull()
                ?: return@mapNotNull null
            val enabled = parts.getOrNull(1) != "0"
            HomeWidgetConfigItem(type = type, enabled = enabled)
        }
        return normalize(parsed)
    }

    private fun normalize(items: List<HomeWidgetConfigItem>): List<HomeWidgetConfigItem> {
        val seen = mutableSetOf<HomeWidgetType>()
        val result = mutableListOf<HomeWidgetConfigItem>()
        items.forEach { item ->
            if (seen.add(item.type)) {
                result += item
            }
        }
        HomeWidgetType.entries.forEach { type ->
            if (seen.add(type)) {
                result += HomeWidgetConfigItem(type = type, enabled = type.defaultEnabled)
            }
        }
        return result
    }
}

data class MonthlyCashflowSummary(
    val monthLabel: String,
    val income: Double,
    val expense: Double,
    val net: Double,
    val savingsRatePct: Int,
    val transactionCount: Int
)

data class DailySpendBar(
    val dayLabel: String,
    val dateKey: String,
    val amount: Double,
    val isToday: Boolean
)

data class WeeklySpendingSummary(
    val days: List<DailySpendBar>,
    val totalWeekSpend: Double,
    val dailyAverage: Double,
    val peakDayLabel: String?
)

data class BudgetProgressWidgetItem(
    val categoryName: String,
    val spent: Double,
    val limit: Double,
    val ratio: Float,
    val remaining: Double,
    val periodLabel: String
)

fun computeMonthlyCashflowSummary(
    transactions: List<TransactionEntity>,
    nowMillis: Long = System.currentTimeMillis()
): MonthlyCashflowSummary {
    val monthKeyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
    val monthTitleFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val nowDate = Date(nowMillis)
    val currentMonthKey = monthKeyFmt.format(nowDate)
    val monthLabel = monthTitleFmt.format(nowDate)

    val monthTx = transactions.filter { monthKeyFmt.format(Date(it.dateMillis)) == currentMonthKey }
    val income = monthTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val expense = monthTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
    val net = income - expense
    val savingsPct = if (income > 0.0) (((net / income) * 100.0).toInt().coerceIn(0, 100)) else 0
    return MonthlyCashflowSummary(
        monthLabel = monthLabel,
        income = income,
        expense = expense,
        net = net,
        savingsRatePct = savingsPct,
        transactionCount = monthTx.size
    )
}

fun computeWeeklySpendingSummary(
    transactions: List<TransactionEntity>,
    nowMillis: Long = System.currentTimeMillis()
): WeeklySpendingSummary {
    val dayKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayLabelFmt = SimpleDateFormat("EEE", Locale.getDefault())

    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val todayKey = dayKeyFmt.format(Date(cal.timeInMillis))
    val dayKeys = mutableListOf<Pair<String, String>>()
    cal.add(Calendar.DAY_OF_YEAR, -6)
    repeat(7) {
        val d = Date(cal.timeInMillis)
        dayKeys += dayKeyFmt.format(d) to dayLabelFmt.format(d).take(3)
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }

    val totalsByDay = mutableMapOf<String, Double>()
    transactions
        .filter { it.type == TransactionType.EXPENSE }
        .forEach { tx ->
            val key = dayKeyFmt.format(Date(tx.dateMillis))
            totalsByDay[key] = (totalsByDay[key] ?: 0.0) + tx.amount
        }

    val bars = dayKeys.map { (key, label) ->
        DailySpendBar(
            dayLabel = label,
            dateKey = key,
            amount = totalsByDay[key] ?: 0.0,
            isToday = key == todayKey
        )
    }
    val totalWeek = bars.sumOf { it.amount }
    val avg = totalWeek / 7.0
    val peak = bars.maxByOrNull { it.amount }?.takeIf { it.amount > 0.0 }?.dayLabel
    return WeeklySpendingSummary(
        days = bars,
        totalWeekSpend = totalWeek,
        dailyAverage = avg,
        peakDayLabel = peak
    )
}

fun computeBudgetProgressItems(
    budgets: List<BudgetEntity>,
    transactions: List<TransactionEntity>,
    nowMillis: Long = System.currentTimeMillis()
): List<BudgetProgressWidgetItem> {
    if (budgets.isEmpty()) return emptyList()
    val monthKeyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
    val yearKeyFmt = SimpleDateFormat("yyyy", Locale.US)
    val nowDate = Date(nowMillis)
    val currentMonthKey = monthKeyFmt.format(nowDate)
    val currentYearKey = yearKeyFmt.format(nowDate)
    val sevenDaysAgo = nowMillis - (7L * 24L * 60L * 60L * 1000L)

    val expenses = transactions.filter { it.type == TransactionType.EXPENSE }

    return budgets
        .filter { it.monthlyLimit > 0.0 }
        .map { budget ->
            val periodFiltered = when (budget.periodType.uppercase(Locale.US)) {
                "WEEKLY" -> expenses.filter { it.dateMillis >= sevenDaysAgo }
                "YEARLY" -> expenses.filter { yearKeyFmt.format(Date(it.dateMillis)) == currentYearKey }
                "CUSTOM" -> expenses
                else -> expenses.filter { monthKeyFmt.format(Date(it.dateMillis)) == currentMonthKey }
            }
            val spent = if (budget.categoryName.equals("Overall", ignoreCase = true)) {
                periodFiltered.sumOf { it.amount }
            } else {
                periodFiltered
                    .filter { it.category.equals(budget.categoryName, ignoreCase = true) }
                    .sumOf { it.amount }
            }
            val ratio = (spent / budget.monthlyLimit).toFloat().coerceAtLeast(0f)
            val periodLabel = when (budget.periodType.uppercase(Locale.US)) {
                "WEEKLY" -> "Weekly"
                "YEARLY" -> "Yearly"
                "CUSTOM" -> budget.customPeriodName.ifBlank { "Custom" }
                else -> "Monthly"
            }
            BudgetProgressWidgetItem(
                categoryName = budget.categoryName,
                spent = spent,
                limit = budget.monthlyLimit,
                ratio = ratio,
                remaining = budget.monthlyLimit - spent,
                periodLabel = periodLabel
            )
        }
        .sortedByDescending { it.ratio }
}

@Composable
fun MonthlyIncomeExpenseWidgetCard(
    summary: MonthlyCashflowSummary,
    currencySymbol: String,
    isBalanceHidden: Boolean,
    onOpenAnalytics: () -> Unit = {}
) {
    val numStyle = ZenithTheme.numberFormat
    val motionSpec = ZenithTheme.motionSpec
    val totalVolume = (summary.income + summary.expense).coerceAtLeast(1.0)
    val rawIncomeFraction = (summary.income / totalVolume).toFloat().coerceIn(0f, 1f)
    val animatedIncomeFraction by animateFloatAsState(
        targetValue = rawIncomeFraction,
        animationSpec = tween(motionSpec.durationMs(450)),
        label = "monthly_cashflow_split"
    )

    CleanCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenAnalytics() }
            .testTag("widget_monthly_income_expense"),
        backgroundColor = ZenithTheme.cardSurface,
        borderColor = ZenithTheme.borderColor,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Monthly Cash Flow",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
                Text(
                    text = "${summary.monthLabel} • ${summary.transactionCount} entries",
                    fontSize = 11.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (summary.net >= 0) ZenithTheme.accentGreen.copy(alpha = 0.14f) else ZenithTheme.accentRed.copy(alpha = 0.14f),
                border = BorderStroke(
                    0.75.dp,
                    if (summary.net >= 0) ZenithTheme.accentGreen.copy(alpha = 0.28f) else ZenithTheme.accentRed.copy(alpha = 0.28f)
                )
            ) {
                Text(
                    text = if (isBalanceHidden) "Saved ••%" else if (summary.net >= 0) "${summary.savingsRatePct}% saved" else "Overspent",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (summary.net >= 0) ZenithTheme.accentGreen else ZenithTheme.accentRed,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ZenithTheme.accentGreen.copy(alpha = 0.10f),
                border = BorderStroke(0.75.dp, ZenithTheme.accentGreen.copy(alpha = 0.20f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Income", fontSize = 11.sp, color = ZenithTheme.textSecondary, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isBalanceHidden) "$currencySymbol••••" else "+$currencySymbol${AmountFormatter.formatNumber(summary.income, 0, numStyle)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.accentGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ZenithTheme.accentRed.copy(alpha = 0.10f),
                border = BorderStroke(0.75.dp, ZenithTheme.accentRed.copy(alpha = 0.20f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = ZenithTheme.accentRed, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Expense", fontSize = 11.sp, color = ZenithTheme.textSecondary, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isBalanceHidden) "$currencySymbol••••" else "-$currencySymbol${AmountFormatter.formatNumber(summary.expense, 0, numStyle)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.accentRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ZenithTheme.accentRed.copy(alpha = 0.35f))
        ) {
            if (summary.income > 0.0 || summary.expense == 0.0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (summary.income + summary.expense <= 0.0) 0.5f else animatedIncomeFraction)
                        .clip(RoundedCornerShape(4.dp))
                        .background(ZenithTheme.accentGreen)
                )
            }
        }
    }
}

@Composable
fun WeeklySpendingOverviewWidgetCard(
    summary: WeeklySpendingSummary,
    currencySymbol: String,
    isBalanceHidden: Boolean,
    onOpenAnalytics: () -> Unit = {}
) {
    val numStyle = ZenithTheme.numberFormat
    val maxDay = (summary.days.maxOfOrNull { it.amount } ?: 0.0).coerceAtLeast(1.0)
    var selectedDayIndex by remember(summary.days) {
        mutableIntStateOf((summary.days.indexOfLast { it.isToday }).coerceAtLeast(0))
    }
    val focusedDay = summary.days.getOrNull(selectedDayIndex)

    CleanCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("widget_weekly_spending"),
        backgroundColor = ZenithTheme.cardSurface,
        borderColor = ZenithTheme.borderColor,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Weekly Spending Overview",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
                Text(
                    text = if (isBalanceHidden) {
                        "Last 7 days • Avg $currencySymbol••••/day"
                    } else {
                        "7-day total $currencySymbol${AmountFormatter.formatNumber(summary.totalWeekSpend, 0, numStyle)} • Avg $currencySymbol${AmountFormatter.formatNumber(summary.dailyAverage, 0, numStyle)}/d"
                    },
                    fontSize = 11.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onOpenAnalytics,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text("Details", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            summary.days.forEachIndexed { index, day ->
                val isSelected = index == selectedDayIndex
                val targetHeightFraction = if (day.amount <= 0.0) 0.06f else (day.amount / maxDay).toFloat().coerceIn(0.16f, 1f)
                val heightFraction by animateFloatAsState(
                    targetValue = targetHeightFraction,
                    animationSpec = tween(ZenithTheme.motionSpec.durationMs(360)),
                    label = "weekly_bar_height_$index"
                )
                val barShape = if (day.amount <= 0.0) {
                    RoundedCornerShape(4.dp)
                } else {
                    RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
                }
                val barColor = when {
                    isSelected -> ZenithTheme.accentCyan
                    day.isToday -> ZenithTheme.accentIndigo
                    day.amount <= 0.0 -> ZenithTheme.borderColor.copy(alpha = 0.65f)
                    else -> ZenithTheme.accentIndigo.copy(alpha = 0.45f)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedDayIndex = index },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.54f)
                                .fillMaxHeight(heightFraction)
                                .clip(barShape)
                                .background(barColor)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = day.dayLabel,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected || day.isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) ZenithTheme.accentCyan else ZenithTheme.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        if (focusedDay != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZenithTheme.cardVariantSurface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (focusedDay.isToday) "Today (${focusedDay.dayLabel})" else "${focusedDay.dayLabel} • ${focusedDay.dateKey}",
                    fontSize = 11.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isBalanceHidden) "$currencySymbol••••" else "$currencySymbol${AmountFormatter.formatNumber(focusedDay.amount, 0, numStyle)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
            }
        }
    }
}

@Composable
fun BudgetProgressWidgetCard(
    items: List<BudgetProgressWidgetItem>,
    currencySymbol: String,
    isBalanceHidden: Boolean,
    onOpenBudgets: () -> Unit = {}
) {
    val numStyle = ZenithTheme.numberFormat

    CleanCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenBudgets() }
            .testTag("widget_budget_progress"),
        backgroundColor = ZenithTheme.cardSurface,
        borderColor = ZenithTheme.borderColor,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Budget Progress",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
                Text(
                    text = if (items.isEmpty()) "Set category caps to stay ahead" else "Top ${items.take(3).size} tracked budgets",
                    fontSize = 11.sp,
                    color = ZenithTheme.textSecondary
                )
            }
            TextButton(
                onClick = onOpenBudgets,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(if (items.isEmpty()) "Create →" else "Manage →", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentGreen)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (items.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZenithTheme.cardVariantSurface, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.TrackChanges, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "No active budgets yet. Tap Create to track monthly limits.",
                    fontSize = 12.sp,
                    color = ZenithTheme.textSecondary
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.take(3).forEach { item ->
                    val statusColor = when {
                        item.ratio >= 1f -> ZenithTheme.accentRed
                        item.ratio >= 0.8f -> ZenithTheme.accentAmber
                        else -> ZenithTheme.accentGreen
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${item.categoryName} (${item.periodLabel})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenithTheme.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBalanceHidden) {
                                    "${(item.ratio * 100).toInt()}%"
                                } else {
                                    "$currencySymbol${AmountFormatter.formatNumber(item.spent, 0, numStyle)} / $currencySymbol${AmountFormatter.formatNumber(item.limit, 0, numStyle)}"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        val animatedRatio by animateFloatAsState(
                            targetValue = item.ratio.coerceIn(0f, 1f),
                            animationSpec = tween(ZenithTheme.motionSpec.durationMs(420)),
                            label = "budget_widget_bar_${item.categoryName}"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(ZenithTheme.borderColor)
                        ) {
                            if (animatedRatio > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedRatio)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(statusColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun requestPinZenithLauncherWidget(context: Context, widgetType: HomeWidgetType) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Toast.makeText(
            context,
            "Long-press your Android home screen → Widgets → Zenith to place ${widgetType.title}.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) {
        Toast.makeText(
            context,
            "Your launcher requires adding widgets manually: long-press home screen → Widgets → Zenith.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val provider = ComponentName(context, widgetType.launcherProviderClass)
    val requested = runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
    if (!requested) {
        Toast.makeText(
            context,
            "Open your home screen widget picker to add Zenith ${widgetType.title}.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
fun CustomizeHomeWidgetsSheet(
    configs: List<HomeWidgetConfigItem>,
    onToggleVisibility: (HomeWidgetType, Boolean) -> Unit,
    onMoveWidget: (HomeWidgetType, Int) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("customize_home_widgets_sheet"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Customize Home Widgets",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary
                    )
                    Text(
                        text = "Toggle visibility, reorder cards, or pin widgets to your phone launcher",
                        fontSize = 11.5.sp,
                        color = ZenithTheme.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("btn_close_widget_customizer")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                }
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetDefault,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("btn_reset_widgets")
                ) {
                    Text("Reset Default", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("btn_done_widgets")
                ) {
                    Text("Done", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            configs.forEachIndexed { index, item ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (item.enabled) ZenithTheme.cardVariantSurface else ZenithTheme.cardVariantSurface.copy(alpha = 0.5f),
                    border = BorderStroke(
                        1.dp,
                        if (item.enabled) ZenithTheme.accentIndigo.copy(alpha = 0.35f) else ZenithTheme.borderColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("widget_config_row_${item.type.name}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (item.enabled) ZenithTheme.accentIndigo.copy(alpha = 0.16f)
                                    else ZenithTheme.borderColor.copy(alpha = 0.4f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.type.icon,
                                contentDescription = null,
                                tint = if (item.enabled) ZenithTheme.accentIndigo else ZenithTheme.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.type.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary
                            )
                            Text(
                                text = item.type.subtitle,
                                fontSize = 10.5.sp,
                                color = ZenithTheme.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onMoveWidget(item.type, -1) },
                                enabled = index > 0,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("widget_up_${item.type.name}")
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Move Up",
                                    tint = if (index > 0) ZenithTheme.textPrimary else ZenithTheme.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onMoveWidget(item.type, 1) },
                                enabled = index < configs.lastIndex,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("widget_down_${item.type.name}")
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Move Down",
                                    tint = if (index < configs.lastIndex) ZenithTheme.textPrimary else ZenithTheme.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Switch(
                                checked = item.enabled,
                                onCheckedChange = { onToggleVisibility(item.type, it) },
                                modifier = Modifier.testTag("widget_toggle_${item.type.name}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = ZenithTheme.borderColor)
            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "Phone Home Screen (Android Widgets)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ZenithTheme.textPrimary
            )
            Text(
                text = "Tap any widget below to pin it directly onto your Android launcher:",
                fontSize = 11.sp,
                color = ZenithTheme.textSecondary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HomeWidgetType.entries.forEach { widgetType ->
                    OutlinedButton(
                        onClick = { requestPinZenithLauncherWidget(context, widgetType) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("pin_launcher_widget_${widgetType.name}")
                    ) {
                        Icon(widgetType.icon, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(widgetType.title, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
