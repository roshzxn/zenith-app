package com.zenith.app.ui.components

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.zenith.app.ui.theme.ZenithMotion
import com.zenith.app.ui.theme.ZenithTheme
import com.zenith.app.ui.theme.iosPressScale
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
        icon = Icons.Rounded.AccountBalanceWallet,
        launcherProviderClass = "com.zenith.app.widget.ZenithBalanceWidgetProvider"
    ),
    MONTHLY_INCOME_EXPENSE(
        title = "Monthly Income & Expense",
        subtitle = "This month's inflows, outflows, and net savings progress",
        defaultEnabled = true,
        icon = Icons.Rounded.SwapVert,
        launcherProviderClass = "com.zenith.app.widget.ZenithMonthlyCashflowWidgetProvider"
    ),
    WEEKLY_SPENDING_OVERVIEW(
        title = "Weekly Spending Overview",
        subtitle = "Rolling 7-day daily spending bars and peak day tracker",
        defaultEnabled = true,
        icon = Icons.Rounded.BarChart,
        launcherProviderClass = "com.zenith.app.widget.ZenithWeeklySpendWidgetProvider"
    ),
    BUDGET_PROGRESS(
        title = "Budget Progress",
        subtitle = "Live spending vs limit across your top budgets",
        defaultEnabled = true,
        icon = Icons.Rounded.TrackChanges,
        launcherProviderClass = "com.zenith.app.widget.ZenithBudgetWidgetProvider"
    ),
    RECENT_TRANSACTIONS(
        title = "Recent Transactions",
        subtitle = "Your latest entries with instant detail access",
        defaultEnabled = true,
        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
        launcherProviderClass = "com.zenith.app.widget.ZenithRecentTxWidgetProvider"
    )
}

@Immutable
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

private val WIDGET_MONTH_FMT = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM", Locale.US) }
private val WIDGET_MONTH_TITLE_FMT = ThreadLocal.withInitial { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
private val WIDGET_DAY_KEY_FMT = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
private val WIDGET_DAY_LABEL_FMT = ThreadLocal.withInitial { SimpleDateFormat("EEE", Locale.getDefault()) }
private val WIDGET_YEAR_FMT = ThreadLocal.withInitial { SimpleDateFormat("yyyy", Locale.US) }

fun computeMonthlyCashflowSummary(
    transactions: List<TransactionEntity>,
    nowMillis: Long = System.currentTimeMillis()
): MonthlyCashflowSummary {
    val monthKeyFmt = WIDGET_MONTH_FMT.get()!!
    val monthTitleFmt = WIDGET_MONTH_TITLE_FMT.get()!!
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
    val dayKeyFmt = WIDGET_DAY_KEY_FMT.get()!!
    val dayLabelFmt = WIDGET_DAY_LABEL_FMT.get()!!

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
    val monthKeyFmt = WIDGET_MONTH_FMT.get()!!
    val yearKeyFmt = WIDGET_YEAR_FMT.get()!!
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
    val interactionSource = remember { MutableInteractionSource() }
    val totalVolume = (summary.income + summary.expense).coerceAtLeast(1.0)
    val rawIncomeFraction = if (summary.income + summary.expense <= 0.0) 0.5f else (summary.income / totalVolume).toFloat().coerceIn(0f, 1f)
    val animatedIncomeFraction by animateFloatAsState(
        targetValue = rawIncomeFraction,
        animationSpec = if (motionSpec.isReduced) spring(stiffness = Spring.StiffnessHigh) else ZenithMotion.iosSmoothSpring,
        label = "monthlyIncomeRatio"
    )

    CleanCard(
        modifier = Modifier
            .fillMaxWidth()
            .iosPressScale(interactionSource, pressedScale = 0.985f)
            .clickable(interactionSource = interactionSource, indication = null) { onOpenAnalytics() }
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
                    text = "${summary.monthLabel} • ${summary.transactionCount} ${if (summary.transactionCount == 1) "entry" else "entries"}",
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
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(14.dp))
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
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = ZenithTheme.accentRed, modifier = Modifier.size(14.dp))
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
                .height(8.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(
                    if (summary.income == 0.0 && summary.expense == 0.0) {
                        ZenithTheme.cardVariantSurface
                    } else {
                        ZenithTheme.accentRed.copy(alpha = 0.30f)
                    }
                )
        ) {
            if (summary.income > 0.0) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedIncomeFraction)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(ZenithTheme.solidGreen, ZenithTheme.accentGreen)
                            )
                        )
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
                val rawFraction = if (day.amount <= 0.0) 0.06f else (day.amount / maxDay).toFloat().coerceIn(0.16f, 1f)
                val heightFraction by animateFloatAsState(
                    targetValue = rawFraction,
                    animationSpec = if (ZenithTheme.motionSpec.isReduced) {
                        spring(stiffness = Spring.StiffnessHigh)
                    } else {
                        ZenithMotion.iosBouncySpring
                    },
                    label = "weeklyBar_$index"
                )
                val barShape = if (day.amount <= 0.0) {
                    RoundedCornerShape(4.dp)
                } else {
                    RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
                }
                val barBrush = when {
                    isSelected -> Brush.verticalGradient(listOf(ZenithTheme.accentCyan, ZenithTheme.accentIndigo))
                    day.isToday -> Brush.verticalGradient(listOf(ZenithTheme.accentIndigo, ZenithTheme.solidIndigo))
                    day.amount <= 0.0 -> Brush.verticalGradient(listOf(ZenithTheme.borderColor.copy(alpha = 0.65f), ZenithTheme.borderColor.copy(alpha = 0.45f)))
                    else -> Brush.verticalGradient(listOf(ZenithTheme.accentIndigo.copy(alpha = 0.65f), ZenithTheme.accentIndigo.copy(alpha = 0.30f)))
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
                                .fillMaxWidth(if (isSelected) 0.62f else 0.54f)
                                .fillMaxHeight(heightFraction)
                                .clip(barShape)
                                .background(barBrush)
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
    warningThresholdPct: Int = 80,
    onOpenBudgets: () -> Unit = {}
) {
    val numStyle = ZenithTheme.numberFormat
    val motionSpec = ZenithTheme.motionSpec
    val interactionSource = remember { MutableInteractionSource() }

    val overallItem = remember(items) {
        items.firstOrNull {
            it.categoryName.equals("Overall", ignoreCase = true) ||
                it.categoryName.equals("All Categories", ignoreCase = true)
        }
    }
    val totalLimit = overallItem?.limit ?: items.sumOf { it.limit }
    val totalSpent = overallItem?.spent ?: items.sumOf { it.spent }
    val totalRemaining = totalLimit - totalSpent
    val totalRatio = if (totalLimit > 0.0) (totalSpent / totalLimit).toFloat().coerceAtLeast(0f) else 0f
    val totalPct = (totalRatio * 100f).toInt().coerceAtLeast(0)

    val warningRatio = warningThresholdPct / 100f
    val (statusLabel, heroColor, heroEndColor) = when {
        totalRatio >= 1f -> Triple("Over Limit", ZenithTheme.accentRed, Color(0xFFFB7185))
        totalRatio >= warningRatio -> Triple("Near Limit", ZenithTheme.accentAmber, Color(0xFFFBBF24))
        else -> Triple("On Track", ZenithTheme.accentGreen, ZenithTheme.accentCyan)
    }

    var ringPlayed by remember { mutableStateOf(false) }
    LaunchedEffect(totalRatio) { ringPlayed = true }
    val animatedSweepRatio by animateFloatAsState(
        targetValue = if (ringPlayed) totalRatio.coerceIn(0f, 1f) else 0f,
        animationSpec = if (motionSpec.isReduced) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            ZenithMotion.iosRingSpring
        },
        label = "totalBudgetRingSweep"
    )

    val daysLeftInMonth = remember {
        val cal = Calendar.getInstance()
        (cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
    }
    val safeDailyPace = if (totalRemaining > 0.0) totalRemaining / daysLeftInMonth else 0.0

    val heroBgBrush = if (ZenithTheme.isDark) {
        Brush.linearGradient(
            listOf(
                Color(0xFF141A14),
                Color(0xFF0D120D),
                heroColor.copy(alpha = 0.14f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                ZenithTheme.cardSurface,
                heroColor.copy(alpha = 0.08f)
            )
        )
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, heroColor.copy(alpha = if (items.isEmpty()) 0.22f else 0.34f)),
        modifier = Modifier
            .fillMaxWidth()
            .iosPressScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(24.dp))
            .background(heroBgBrush)
            .clickable(interactionSource = interactionSource, indication = null) { onOpenBudgets() }
            .testTag("widget_budget_progress")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header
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
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(heroColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.TrackChanges,
                            contentDescription = null,
                            tint = heroColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Total Budget",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = if (items.isEmpty()) "Set spending caps to stay ahead" else "${items.size} active budget${if (items.size == 1) "" else "s"}",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }
                }

                if (items.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = heroColor.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, heroColor.copy(alpha = 0.36f))
                    ) {
                        Text(
                            text = statusLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = heroColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    TextButton(
                        onClick = onOpenBudgets,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Create →", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentGreen)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (items.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ZenithTheme.cardVariantSurface.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "No active budgets yet. Tap Create to unlock your live radial budget tracker & daily safe spend pace.",
                        fontSize = 12.sp,
                        color = ZenithTheme.textSecondary,
                        lineHeight = 17.sp
                    )
                }
            } else {
                // Hero Radial Ring + Total Stats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(96.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val trackColor = ZenithTheme.borderColor.copy(alpha = 0.55f)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 10.dp.toPx()
                            val inset = strokeWidth / 2f + 2.dp.toPx()
                            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                            val topLeft = Offset(inset, inset)

                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )

                            if (animatedSweepRatio > 0.001f) {
                                drawArc(
                                    color = heroColor.copy(alpha = 0.22f),
                                    startAngle = -90f,
                                    sweepAngle = animatedSweepRatio * 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth * 1.55f, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    brush = Brush.sweepGradient(
                                        0f to heroColor,
                                        0.5f to heroEndColor,
                                        1f to heroColor
                                    ),
                                    startAngle = -90f,
                                    sweepAngle = (animatedSweepRatio * 360f).coerceAtLeast(4f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${totalPct.coerceAtMost(999)}%",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ZenithTheme.textPrimary,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Text(
                                text = "used",
                                fontSize = 9.5.sp,
                                color = ZenithTheme.textSecondary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SPENT OF LIMIT",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textSecondary,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isBalanceHidden) {
                                "$currencySymbol••••"
                            } else {
                                "$currencySymbol${AmountFormatter.formatNumber(totalSpent, 0, numStyle)}"
                            },
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ZenithTheme.textPrimary,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isBalanceHidden) {
                                "of $currencySymbol•••• limit"
                            } else {
                                "of $currencySymbol${AmountFormatter.formatNumber(totalLimit, 0, numStyle)} total limit"
                            },
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZenithTheme.cardVariantSurface.copy(alpha = 0.8f),
                                border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = if (totalRemaining >= 0) "Remaining" else "Over by",
                                        fontSize = 9.sp,
                                        color = ZenithTheme.textSecondary
                                    )
                                    Text(
                                        text = if (isBalanceHidden) {
                                            "$currencySymbol•••"
                                        } else {
                                            "$currencySymbol${AmountFormatter.formatNumber(kotlin.math.abs(totalRemaining), 0, numStyle)}"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (totalRemaining >= 0) ZenithTheme.accentGreen else ZenithTheme.accentRed,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZenithTheme.cardVariantSurface.copy(alpha = 0.8f),
                                border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = "Safe / day",
                                        fontSize = 9.sp,
                                        color = ZenithTheme.textSecondary
                                    )
                                    Text(
                                        text = if (isBalanceHidden) {
                                            "$currencySymbol•••"
                                        } else {
                                            "$currencySymbol${AmountFormatter.formatNumber(safeDailyPace, 0, numStyle)}"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.accentCyan,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.55f))
                Spacer(modifier = Modifier.height(12.dp))

                // Top Category Bars with iOS spring fill
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items.take(3).forEachIndexed { idx, item ->
                        val statusColor = when {
                            item.ratio >= 1f -> ZenithTheme.accentRed
                            item.ratio >= warningRatio -> ZenithTheme.accentAmber
                            else -> ZenithTheme.accentGreen
                        }
                        val barEndColor = when {
                            item.ratio >= 1f -> Color(0xFFFB7185)
                            item.ratio >= warningRatio -> Color(0xFFFBBF24)
                            else -> ZenithTheme.accentCyan
                        }
                        val animatedBarRatio by animateFloatAsState(
                            targetValue = if (ringPlayed) item.ratio.coerceIn(0f, 1f) else 0f,
                            animationSpec = if (motionSpec.isReduced) {
                                spring(stiffness = Spring.StiffnessHigh)
                            } else {
                                ZenithMotion.iosSmoothSpring
                            },
                            label = "budgetBar_$idx"
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.categoryName} • ${item.periodLabel}",
                                    fontSize = 11.5.sp,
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
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ZenithTheme.borderColor.copy(alpha = 0.55f))
                            ) {
                                if (animatedBarRatio > 0.005f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(animatedBarRatio)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Brush.horizontalGradient(listOf(statusColor, barEndColor)))
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Manage all budgets",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = heroColor
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = heroColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

fun requestPinVoiceLauncherWidget(context: Context) {
    val providerClass = "com.zenith.app.widget.ZenithVoiceWidgetProvider"
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Toast.makeText(
            context,
            "Long-press your Android home screen → Widgets → Zuppi Live Voice.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) {
        Toast.makeText(
            context,
            "Your launcher requires adding widgets manually: long-press home screen → Widgets → Zuppi Live Voice.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val requested = runCatching {
        manager.requestPinAppWidget(ComponentName(context, providerClass), null, null)
    }.getOrDefault(false)
    if (!requested) {
        Toast.makeText(
            context,
            "Open your home screen widget picker to add Zuppi Live Voice.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

fun requestPinZenithLauncherWidget(context: Context, widgetType: HomeWidgetType) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Toast.makeText(
            context,
            "Long-press your Android home screen → Widgets → Zuppi to place ${widgetType.title}.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) {
        Toast.makeText(
            context,
            "Your launcher requires adding widgets manually: long-press home screen → Widgets → Zuppi.",
            Toast.LENGTH_LONG
        ).show()
        return
    }
    val provider = ComponentName(context, widgetType.launcherProviderClass)
    val requested = runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
    if (!requested) {
        Toast.makeText(
            context,
            "Open your home screen widget picker to add Zuppi ${widgetType.title}.",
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
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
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
                                    Icons.Rounded.KeyboardArrowUp,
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
                                    Icons.Rounded.KeyboardArrowDown,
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
                OutlinedButton(
                    onClick = { requestPinVoiceLauncherWidget(context) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("pin_launcher_widget_VOICE")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Live Voice Pill", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }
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
