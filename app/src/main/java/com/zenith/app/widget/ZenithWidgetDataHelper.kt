package com.zenith.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.zenith.app.MainActivity
import com.zenith.app.R
import com.zenith.app.data.database.CashFlowDatabase
import com.zenith.app.data.models.FinanceScope
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.NumberFormatStyle
import com.zenith.app.ui.components.BudgetProgressWidgetItem
import com.zenith.app.ui.components.WeeklySpendingSummary
import com.zenith.app.ui.components.computeBudgetProgressItems
import com.zenith.app.ui.components.computeMonthlyCashflowSummary
import com.zenith.app.ui.components.computeWeeklySpendingSummary
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

data class ZenithWidgetSnapshot(
    val currencySymbol: String,
    val numberFormatStyle: NumberFormatStyle,
    val hideBalance: Boolean,
    val netBalance: Double,
    val totalIncome: Double,
    val totalExpense: Double,
    val monthIncome: Double,
    val monthExpense: Double,
    val monthLabel: String,
    val savingsRatePct: Int,
    val weeklySummary: WeeklySpendingSummary,
    val recentTransactions: List<TransactionEntity>,
    val budgetItems: List<BudgetProgressWidgetItem>,
    val totalBudgetSpent: Double,
    val totalBudgetLimit: Double,
    val totalBudgetRatio: Float,
    val nextBillText: String
)

object ZenithWidgetDataHelper {
    private const val WIDGET_CONFIG_PREFS = "zenith_launcher_widget_config"

    suspend fun loadSnapshot(context: Context): ZenithWidgetSnapshot {
        val prefs = context.getSharedPreferences("zenith_prefs", Context.MODE_PRIVATE)
        val currency = prefs.getString("currency_symbol", "₹") ?: "₹"
        val formatStyle = NumberFormatStyle.fromName(
            prefs.getString("number_format_style", NumberFormatStyle.INTERNATIONAL.name)
        )
        val hideBalance = prefs.getBoolean("is_balance_hidden", false)

        val db = CashFlowDatabase.getDatabase(context)
        val txs = db.transactionDao().getTransactionsByScope(FinanceScope.PERSONAL).first()
            .filter { !it.isDeleted }
            .sortedByDescending { it.dateMillis }
        val budgets = db.budgetDao().getBudgetsByScope(FinanceScope.PERSONAL).first()
        val reminders = db.autoPayReminderDao().getRemindersByScope(FinanceScope.PERSONAL).first()

        val totalIncome = txs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val netBalance = totalIncome - totalExpense

        val monthly = computeMonthlyCashflowSummary(txs)
        val weekly = computeWeeklySpendingSummary(txs)
        val budgetItems = computeBudgetProgressItems(budgets, txs)
        val overallBudget = budgetItems.firstOrNull {
            it.categoryName.equals("Overall", ignoreCase = true) ||
                it.categoryName.equals("All Categories", ignoreCase = true)
        }
        val totalBudgetLimit = overallBudget?.limit ?: budgetItems.sumOf { it.limit }
        val totalBudgetSpent = overallBudget?.spent ?: budgetItems.sumOf { it.spent }
        val totalBudgetRatio = if (totalBudgetLimit > 0.0) (totalBudgetSpent / totalBudgetLimit).toFloat().coerceAtLeast(0f) else 0f

        val nextBill = reminders.filter { !it.isDeleted && !it.isPaused }
            .minByOrNull { it.nextDueDateMillis }
        val billText = if (nextBill != null) {
            val dateStr = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(nextBill.nextDueDateMillis))
            val billAmt = if (hideBalance) "$currency•••" else "$currency${AmountFormatter.formatNumber(nextBill.amount, 0, formatStyle)}"
            "Next: ${nextBill.title} • $billAmt ($dateStr)"
        } else {
            context.getString(R.string.widget_no_due_bills)
        }

        return ZenithWidgetSnapshot(
            currencySymbol = currency,
            numberFormatStyle = formatStyle,
            hideBalance = hideBalance,
            netBalance = netBalance,
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            monthIncome = monthly.income,
            monthExpense = monthly.expense,
            monthLabel = monthly.monthLabel,
            savingsRatePct = monthly.savingsRatePct,
            weeklySummary = weekly,
            recentTransactions = txs.take(4),
            budgetItems = budgetItems,
            totalBudgetSpent = totalBudgetSpent,
            totalBudgetLimit = totalBudgetLimit,
            totalBudgetRatio = totalBudgetRatio,
            nextBillText = billText
        )
    }

    fun formatMoney(
        amount: Double,
        currencySymbol: String,
        masked: Boolean,
        prefix: String = "",
        formatStyle: NumberFormatStyle = NumberFormatStyle.INTERNATIONAL
    ): String {
        if (masked) return "$prefix$currencySymbol••••"
        return "$prefix$currencySymbol${AmountFormatter.formatNumber(amount, 0, formatStyle)}"
    }

    fun buildLaunchPendingIntent(
        context: Context,
        requestCode: Int,
        quickAction: String? = null
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!quickAction.isNullOrBlank()) {
                putExtra("extra_quick_action", quickAction)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun renderBudgetRingBitmap(
        ratio: Float,
        sizePx: Int = 200
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val clamped = ratio.coerceIn(0f, 1f)
        val pct = (ratio * 100f).toInt().coerceAtLeast(0)
        val stroke = sizePx * 0.115f
        val pad = stroke / 2f + 10f
        val arcRect = RectF(pad, pad, sizePx - pad, sizePx - pad)

        val (startColor, endColor, glowColor) = when {
            ratio >= 1f -> Triple(0xFFE11D48.toInt(), 0xFFFB7185.toInt(), 0x33F43F5E)
            ratio >= 0.8f -> Triple(0xFFD97706.toInt(), 0xFFFBBF24.toInt(), 0x33F59E0B)
            else -> Triple(0xFF10B981.toInt(), 0xFF22D3EE.toInt(), 0x3322D3EE)
        }

        // Track ring
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = 0x26FFFFFF
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

        // Subtle outer halo
        if (clamped > 0f) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke * 1.45f
                color = glowColor
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(arcRect, -90f, clamped * 360f, false, glowPaint)

            val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                shader = LinearGradient(
                    0f,
                    0f,
                    sizePx.toFloat(),
                    sizePx.toFloat(),
                    startColor,
                    endColor,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawArc(arcRect, -90f, (clamped * 360f).coerceAtLeast(6f), false, progressPaint)
        }

        // Center percentage label
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF8FAFC.toInt()
            textSize = sizePx * 0.24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val label = if (pct > 999) "999%" else "$pct%"
        val textY = sizePx / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, sizePx / 2f, textY, textPaint)

        return bitmap
    }

    fun renderBudgetBarBitmap(
        ratio: Float,
        widthPx: Int = 520,
        heightPx: Int = 18
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = heightPx / 2f
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x24FFFFFF
        }
        canvas.drawRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), radius, radius, trackPaint)

        val clamped = ratio.coerceIn(0f, 1f)
        if (clamped > 0f) {
            val fillWidth = (widthPx * clamped).coerceAtLeast(heightPx.toFloat())
            val (startColor, endColor) = when {
                ratio >= 1f -> 0xFFE11D48.toInt() to 0xFFFB7185.toInt()
                ratio >= 0.8f -> 0xFFD97706.toInt() to 0xFFFBBF24.toInt()
                else -> 0xFF10B981.toInt() to 0xFF22D3EE.toInt()
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, fillWidth, 0f, startColor, endColor, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(RectF(0f, 0f, fillWidth, heightPx.toFloat()), radius, radius, fillPaint)
        }
        return bitmap
    }

    fun renderWeeklyChartBitmap(
        summary: WeeklySpendingSummary,
        widthPx: Int = 560,
        heightPx: Int = 180
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val days = summary.days
        if (days.isEmpty()) return bitmap

        val maxSpend = max(1.0, days.maxOf { it.amount })
        val count = days.size
        val slotWidth = widthPx.toFloat() / count.toFloat()
        val barWidth = (slotWidth * 0.44f).coerceIn(18f, 44f)
        val bottomLabelSpace = 34f
        val topPadding = 16f
        val maxBarHeight = (heightPx - bottomLabelSpace - topPadding).coerceAtLeast(24f)

        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6366F1.toInt()
        }
        val todayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF06B6D4.toInt()
        }
        val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF283246.toInt()
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        val todayTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF22D3EE.toInt()
            textSize = 22f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        val baselineY = heightPx - bottomLabelSpace
        days.forEachIndexed { idx, day ->
            val centerX = (idx + 0.5f) * slotWidth
            val barLeft = centerX - barWidth / 2f
            val barRight = centerX + barWidth / 2f
            val ratio = if (day.amount <= 0.0) 0.08f else (day.amount / maxSpend).toFloat().coerceIn(0.14f, 1f)
            val barHeight = ratio * maxBarHeight
            val barTop = baselineY - barHeight

            val paint = when {
                day.isToday -> todayPaint
                day.amount <= 0.0 -> emptyPaint
                else -> activePaint
            }
            val rect = RectF(barLeft, barTop, barRight, baselineY)
            canvas.drawRoundRect(rect, 10f, 10f, paint)

            canvas.drawText(
                day.dayLabel.take(3),
                centerX,
                heightPx - 8f,
                if (day.isToday) todayTextPaint else textPaint
            )
        }
        return bitmap
    }

    fun saveWidgetConfig(
        context: Context,
        appWidgetId: Int,
        customTitle: String,
        forceHideAmounts: Boolean
    ) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        context.getSharedPreferences(WIDGET_CONFIG_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("title_$appWidgetId", customTitle.trim())
            .putBoolean("mask_$appWidgetId", forceHideAmounts)
            .apply()
    }

    fun getCustomTitle(context: Context, appWidgetId: Int, fallback: String): String {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return fallback
        val value = context.getSharedPreferences(WIDGET_CONFIG_PREFS, Context.MODE_PRIVATE)
            .getString("title_$appWidgetId", null)
            ?.trim()
        return if (!value.isNullOrBlank()) value else fallback
    }

    fun isWidgetMasked(context: Context, appWidgetId: Int, globalMask: Boolean): Boolean {
        if (globalMask) return true
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return false
        return context.getSharedPreferences(WIDGET_CONFIG_PREFS, Context.MODE_PRIVATE)
            .getBoolean("mask_$appWidgetId", false)
    }

    fun clearWidgetConfig(context: Context, appWidgetIds: IntArray) {
        val editor = context.getSharedPreferences(WIDGET_CONFIG_PREFS, Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach { id ->
            editor.remove("title_$id")
            editor.remove("mask_$id")
        }
        editor.apply()
    }
}

object ZenithWidgetUpdater {
    private val providerClasses: List<Class<*>> = listOf(
        ZenithSummaryWidgetProvider::class.java,
        ZenithBalanceWidgetProvider::class.java,
        ZenithMonthlyCashflowWidgetProvider::class.java,
        ZenithWeeklySpendWidgetProvider::class.java,
        ZenithRecentTxWidgetProvider::class.java,
        ZenithBudgetWidgetProvider::class.java,
        ZenithVoiceWidgetProvider::class.java
    )

    fun requestAllUpdates(context: Context) {
        try {
            val manager = AppWidgetManager.getInstance(context)
            providerClasses.forEach { providerClass ->
                val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, providerClass).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        } catch (_: Exception) {
        }
    }
}
