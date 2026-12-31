package com.zenith.app.data.util

import com.zenith.app.data.models.AutoPayReminderEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.UpiTransactionIntelligence
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class MonthOverMonthDelta(
    val thisMonthIncome: Double,
    val lastMonthIncome: Double,
    val thisMonthExpense: Double,
    val lastMonthExpense: Double,
    val incomeDeltaPct: Int?,
    val expenseDeltaPct: Int?,
    val savingsDelta: Double
)

data class DailyFlowPoint(
    val dayStartMillis: Long,
    val label: String,
    val income: Double,
    val expense: Double
)

data class MerchantLeaderboardItem(
    val displayName: String,
    val category: String,
    val visitCount: Int,
    val totalAmount: Double
)

data class SafeToSpendSummary(
    val totalLimit: Double,
    val totalSpent: Double,
    val remainingBudget: Double,
    val daysRemaining: Int,
    val dailyAllowance: Double,
    val monthElapsedPct: Int,
    val budgetUsedPct: Int,
    val paceStatus: String // "ON_TRACK", "FAST", "OVER"
)

data class SubscriptionBurnSummary(
    val monthlyTotal: Double,
    val annualTotal: Double,
    val activeCount: Int,
    val nextDueTitle: String?,
    val nextDueDays: Int?
)

data class MonthlyWrappedStats(
    val monthLabel: String,
    val totalIncome: Double,
    val totalExpense: Double,
    val netSavings: Double,
    val savingsRatePct: Int,
    val topCategory: String,
    val topCategoryAmount: Double,
    val topMerchant: String,
    val biggestDayLabel: String,
    val biggestDayAmount: Double,
    val billCount: Int,
    val txCount: Int,
    val activeDays: Int
)

object FinanceInsights {

    fun startOfDayMillis(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun computeMonthOverMonthDelta(
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): MonthOverMonthDelta {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val thisMonthStart = cal.timeInMillis
        cal.add(Calendar.MONTH, -1)
        val lastMonthStart = cal.timeInMillis

        val active = transactions.filter { !it.isDeleted }
        val thisM = active.filter { it.dateMillis >= thisMonthStart }
        val lastM = active.filter { it.dateMillis in lastMonthStart until thisMonthStart }

        val tInc = thisM.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val lInc = lastM.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val tExp = thisM.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val lExp = lastM.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }

        fun pct(curr: Double, prev: Double): Int? =
            if (prev > 0.0) (((curr - prev) / prev) * 100.0).roundToInt() else null

        return MonthOverMonthDelta(
            thisMonthIncome = tInc,
            lastMonthIncome = lInc,
            thisMonthExpense = tExp,
            lastMonthExpense = lExp,
            incomeDeltaPct = pct(tInc, lInc),
            expenseDeltaPct = pct(tExp, lExp),
            savingsDelta = (tInc - tExp) - (lInc - lExp)
        )
    }

    fun computeDailyBalanceSeries(
        transactions: List<TransactionEntity>,
        days: Int = 30,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Float> {
        val active = transactions.filter { !it.isDeleted }
        val todayStart = startOfDayMillis(nowMillis)
        val windowStart = todayStart - (days - 1).coerceAtLeast(1) * 86_400_000L
        var running = active.filter { it.dateMillis < windowStart }.sumOf {
            if (it.type == TransactionType.INCOME) it.amount else -it.amount
        }
        val dailyNet = DoubleArray(days.coerceAtLeast(2))
        for (tx in active) {
            if (tx.dateMillis < windowStart) continue
            val dayIdx = ((startOfDayMillis(tx.dateMillis) - windowStart) / 86_400_000L).toInt()
            if (dayIdx in dailyNet.indices) {
                dailyNet[dayIdx] += if (tx.type == TransactionType.INCOME) tx.amount else -tx.amount
            }
        }
        return dailyNet.map { delta ->
            running += delta
            running.toFloat()
        }
    }

    fun computeDailyCashFlowSeries(
        transactions: List<TransactionEntity>,
        days: Int = 14,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DailyFlowPoint> {
        val count = days.coerceIn(2, 90)
        val todayStart = startOfDayMillis(nowMillis)
        val windowStart = todayStart - (count - 1L) * 86_400_000L
        val fmt = SimpleDateFormat("dd MMM", Locale.US)
        val incArr = DoubleArray(count)
        val expArr = DoubleArray(count)

        for (tx in transactions) {
            if (tx.isDeleted || tx.dateMillis < windowStart) continue
            val idx = ((startOfDayMillis(tx.dateMillis) - windowStart) / 86_400_000L).toInt()
            if (idx in 0 until count) {
                if (tx.type == TransactionType.INCOME) incArr[idx] += tx.amount else expArr[idx] += tx.amount
            }
        }

        return (0 until count).map { i ->
            val ms = windowStart + i * 86_400_000L
            DailyFlowPoint(
                dayStartMillis = ms,
                label = fmt.format(Date(ms)),
                income = incArr[i],
                expense = expArr[i]
            )
        }
    }

    fun computeTopMerchants(
        transactions: List<TransactionEntity>,
        limit: Int = 5
    ): List<MerchantLeaderboardItem> {
        return transactions
            .filter { !it.isDeleted && it.type == TransactionType.EXPENSE }
            .groupBy {
                UpiTransactionIntelligence.cleanMerchantDisplayName(it.title, it.upiId)
            }
            .map { (name, list) ->
                MerchantLeaderboardItem(
                    displayName = name,
                    category = list.first().category,
                    visitCount = list.size,
                    totalAmount = list.sumOf { it.amount }
                )
            }
            .sortedByDescending { it.totalAmount }
            .take(limit)
    }

    fun computeSafeToSpend(
        totalLimit: Double,
        totalSpent: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): SafeToSpendSummary {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        val totalDaysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
        val daysRemaining = (totalDaysInMonth - dayOfMonth + 1).coerceAtLeast(1)
        val elapsedPct = ((dayOfMonth.toDouble() / totalDaysInMonth) * 100.0).roundToInt().coerceIn(1, 100)
        val usedPct = if (totalLimit > 0.0) ((totalSpent / totalLimit) * 100.0).roundToInt().coerceAtLeast(0) else 0
        val remaining = (totalLimit - totalSpent).coerceAtLeast(0.0)
        val dailyAllowance = remaining / daysRemaining
        val pace = when {
            totalLimit > 0.0 && totalSpent > totalLimit -> "OVER"
            usedPct > elapsedPct + 10 -> "FAST"
            else -> "ON_TRACK"
        }
        return SafeToSpendSummary(
            totalLimit = totalLimit,
            totalSpent = totalSpent,
            remainingBudget = remaining,
            daysRemaining = daysRemaining,
            dailyAllowance = dailyAllowance,
            monthElapsedPct = elapsedPct,
            budgetUsedPct = usedPct,
            paceStatus = pace
        )
    }

    fun computeSubscriptionBurnRate(
        reminders: List<AutoPayReminderEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): SubscriptionBurnSummary {
        val active = reminders.filter { !it.isDeleted && !it.isPaused }
        var monthlySum = 0.0
        for (r in active) {
            monthlySum += when (r.frequency.uppercase(Locale.US)) {
                "WEEKLY" -> r.amount * 4.33
                "QUARTERLY" -> r.amount / 3.0
                "YEARLY" -> r.amount / 12.0
                "ONE_TIME" -> 0.0
                else -> r.amount
            }
        }
        val todayStart = startOfDayMillis(nowMillis)
        val next = active.filter { it.nextDueDateMillis >= todayStart }.minByOrNull { it.nextDueDateMillis }
            ?: active.minByOrNull { it.nextDueDateMillis }
        val nextDays = next?.let {
            ((startOfDayMillis(it.nextDueDateMillis) - todayStart) / 86_400_000L).toInt()
        }
        return SubscriptionBurnSummary(
            monthlyTotal = monthlySum,
            annualTotal = monthlySum * 12.0,
            activeCount = active.size,
            nextDueTitle = next?.title,
            nextDueDays = nextDays
        )
    }

    fun computeMonthlyWrappedStats(
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): MonthlyWrappedStats {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthStart = cal.timeInMillis
        val monthLabel = SimpleDateFormat("MMMM yyyy", Locale.US).format(Date(monthStart))
        val dayFmt = SimpleDateFormat("dd MMM", Locale.US)

        val monthTxs = transactions.filter { !it.isDeleted && it.dateMillis >= monthStart }
        val inc = monthTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val exp = monthTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val net = inc - exp
        val rate = if (inc > 0.0) ((net / inc) * 100.0).roundToInt().coerceIn(-999, 100) else 0

        val expenses = monthTxs.filter { it.type == TransactionType.EXPENSE }
        val topCat = expenses.groupBy { it.category }
            .maxByOrNull { it.value.sumOf { t -> t.amount } }
        val topMerchant = expenses.groupBy {
            UpiTransactionIntelligence.cleanMerchantDisplayName(it.title, it.upiId)
        }.maxByOrNull { it.value.sumOf { t -> t.amount } }?.key ?: "None yet"

        val biggestDay = expenses.groupBy { startOfDayMillis(it.dateMillis) }
            .maxByOrNull { it.value.sumOf { t -> t.amount } }

        val billCount = monthTxs.count {
            !it.receiptImageUri.isNullOrBlank() || it.note.contains("item", ignoreCase = true) || it.note.contains("Bill #", ignoreCase = true)
        }
        val activeDays = monthTxs.map { startOfDayMillis(it.dateMillis) }.distinct().size

        return MonthlyWrappedStats(
            monthLabel = monthLabel,
            totalIncome = inc,
            totalExpense = exp,
            netSavings = net,
            savingsRatePct = rate,
            topCategory = topCat?.key ?: "None yet",
            topCategoryAmount = topCat?.value?.sumOf { it.amount } ?: 0.0,
            topMerchant = topMerchant,
            biggestDayLabel = biggestDay?.let { dayFmt.format(Date(it.key)) } ?: "—",
            biggestDayAmount = biggestDay?.value?.sumOf { it.amount } ?: 0.0,
            billCount = billCount,
            txCount = monthTxs.size,
            activeDays = activeDays
        )
    }

    /**
     * Exact cent-balanced equal split so rounded parts ALWAYS sum to [totalAmount].
     */
    fun computeEqualSplit(totalAmount: Double, peopleCount: Int): List<Double> {
        val count = peopleCount.coerceIn(1, 20)
        if (totalAmount <= 0.0) return List(count) { 0.0 }
        val totalCents = Math.round(totalAmount * 100.0)
        val baseCents = totalCents / count
        val remainder = (totalCents - baseCents * count).toInt()
        return (0 until count).map { idx ->
            val cents = baseCents + if (idx < remainder) 1 else 0
            cents / 100.0
        }
    }
}
