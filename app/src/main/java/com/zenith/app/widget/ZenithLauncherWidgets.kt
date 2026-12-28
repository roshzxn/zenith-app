package com.zenith.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.zenith.app.R
import com.zenith.app.data.models.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

abstract class BaseZenithWidgetProvider : AppWidgetProvider() {

    protected abstract fun updateWidgetViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: ZenithWidgetSnapshot
    )

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val snapshot = ZenithWidgetDataHelper.loadSnapshot(context)
                appWidgetIds.forEach { id ->
                    updateWidgetViews(context, appWidgetManager, id, snapshot)
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        ZenithWidgetDataHelper.clearWidgetConfig(context, appWidgetIds)
    }
}

/** Total Balance launcher widget */
class ZenithBalanceWidgetProvider : BaseZenithWidgetProvider() {
    override fun updateWidgetViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: ZenithWidgetSnapshot
    ) {
        val masked = ZenithWidgetDataHelper.isWidgetMasked(context, appWidgetId, snapshot.hideBalance)
        val title = ZenithWidgetDataHelper.getCustomTitle(context, appWidgetId, "Total Balance")
        val isSurplus = snapshot.netBalance >= 0
        val views = RemoteViews(context.packageName, R.layout.widget_zenith_balance)

        views.setTextViewText(R.id.tv_wb_title, title)
        views.setTextViewText(
            R.id.tv_wb_balance,
            ZenithWidgetDataHelper.formatMoney(snapshot.netBalance, snapshot.currencySymbol, masked, formatStyle = snapshot.numberFormatStyle)
        )
        views.setTextViewText(R.id.tv_wb_status, if (isSurplus) "Surplus" else "Deficit")
        views.setInt(
            R.id.tv_wb_status,
            "setBackgroundResource",
            if (isSurplus) R.drawable.widget_pill_green else R.drawable.widget_pill_red
        )
        views.setTextColor(R.id.tv_wb_status, if (isSurplus) 0xFF34D399.toInt() else 0xFFFB7185.toInt())
        views.setTextViewText(
            R.id.tv_wb_income,
            ZenithWidgetDataHelper.formatMoney(snapshot.totalIncome, snapshot.currencySymbol, masked, "+", snapshot.numberFormatStyle)
        )
        views.setTextViewText(
            R.id.tv_wb_expense,
            ZenithWidgetDataHelper.formatMoney(snapshot.totalExpense, snapshot.currencySymbol, masked, "-", snapshot.numberFormatStyle)
        )

        views.setOnClickPendingIntent(
            R.id.widget_balance_root,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 200 + appWidgetId, null)
        )
        views.setOnClickPendingIntent(
            R.id.btn_wb_add,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 220 + appWidgetId, "add")
        )

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}

/** Monthly Income & Expense launcher widget */
class ZenithMonthlyCashflowWidgetProvider : BaseZenithWidgetProvider() {
    override fun updateWidgetViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: ZenithWidgetSnapshot
    ) {
        val masked = ZenithWidgetDataHelper.isWidgetMasked(context, appWidgetId, snapshot.hideBalance)
        val title = ZenithWidgetDataHelper.getCustomTitle(context, appWidgetId, "Monthly Cash Flow")
        val monthNet = snapshot.monthIncome - snapshot.monthExpense
        val views = RemoteViews(context.packageName, R.layout.widget_zenith_monthly_cashflow)

        views.setTextViewText(R.id.tv_wm_title, title)
        views.setTextViewText(R.id.tv_wm_period, snapshot.monthLabel)
        views.setTextViewText(
            R.id.tv_wm_income,
            ZenithWidgetDataHelper.formatMoney(snapshot.monthIncome, snapshot.currencySymbol, masked, "+", snapshot.numberFormatStyle)
        )
        views.setTextViewText(
            R.id.tv_wm_expense,
            ZenithWidgetDataHelper.formatMoney(snapshot.monthExpense, snapshot.currencySymbol, masked, "-", snapshot.numberFormatStyle)
        )
        val netLabel = if (masked) {
            "Net: ${snapshot.currencySymbol}••••"
        } else {
            val prefix = if (monthNet >= 0) "+" else "-"
            val absNet = ZenithWidgetDataHelper.formatMoney(kotlin.math.abs(monthNet), snapshot.currencySymbol, false, prefix, snapshot.numberFormatStyle)
            "Net: $absNet • ${snapshot.savingsRatePct}% saved"
        }
        views.setTextViewText(R.id.tv_wm_net, netLabel)

        views.setOnClickPendingIntent(
            R.id.widget_monthly_root,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 300 + appWidgetId, null)
        )
        views.setOnClickPendingIntent(
            R.id.btn_wm_add,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 320 + appWidgetId, "add")
        )

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}

/** Weekly Spending Overview launcher widget */
class ZenithWeeklySpendWidgetProvider : BaseZenithWidgetProvider() {
    override fun updateWidgetViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: ZenithWidgetSnapshot
    ) {
        val masked = ZenithWidgetDataHelper.isWidgetMasked(context, appWidgetId, snapshot.hideBalance)
        val title = ZenithWidgetDataHelper.getCustomTitle(context, appWidgetId, "Weekly Spending")
        val weekly = snapshot.weeklySummary
        val views = RemoteViews(context.packageName, R.layout.widget_zenith_weekly_spend)

        views.setTextViewText(R.id.tv_ww_title, title)
        views.setTextViewText(
            R.id.tv_ww_total,
            ZenithWidgetDataHelper.formatMoney(weekly.totalWeekSpend, snapshot.currencySymbol, masked, formatStyle = snapshot.numberFormatStyle)
        )
        val subtitle = if (masked) {
            "7-day overview"
        } else {
            val avg = ZenithWidgetDataHelper.formatMoney(weekly.dailyAverage, snapshot.currencySymbol, false, formatStyle = snapshot.numberFormatStyle)
            val peak = weekly.peakDayLabel?.let { " • Peak: $it" }.orEmpty()
            "Avg $avg/day$peak"
        }
        views.setTextViewText(R.id.tv_ww_subtitle, subtitle)

        val chartBitmap = ZenithWidgetDataHelper.renderWeeklyChartBitmap(weekly)
        views.setImageViewBitmap(R.id.iv_ww_chart, chartBitmap)

        views.setOnClickPendingIntent(
            R.id.widget_weekly_root,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 400 + appWidgetId, null)
        )

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}

/** Recent Transactions launcher widget */
class ZenithRecentTxWidgetProvider : BaseZenithWidgetProvider() {
    override fun updateWidgetViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: ZenithWidgetSnapshot
    ) {
        val masked = ZenithWidgetDataHelper.isWidgetMasked(context, appWidgetId, snapshot.hideBalance)
        val title = ZenithWidgetDataHelper.getCustomTitle(context, appWidgetId, "Recent Transactions")
        val views = RemoteViews(context.packageName, R.layout.widget_zenith_recent_tx)
        views.setTextViewText(R.id.tv_wr_title, title)

        val rowTitleIds = listOf(R.id.tv_wr_item1_title, R.id.tv_wr_item2_title, R.id.tv_wr_item3_title, R.id.tv_wr_item4_title)
        val rowAmtIds = listOf(R.id.tv_wr_item1_amt, R.id.tv_wr_item2_amt, R.id.tv_wr_item3_amt, R.id.tv_wr_item4_amt)
        val rowContainerIds = listOf(R.id.row_wr_1, R.id.row_wr_2, R.id.row_wr_3, R.id.row_wr_4)

        val items = snapshot.recentTransactions
        val dateFmt = SimpleDateFormat("d MMM", Locale.getDefault())

        if (items.isEmpty()) {
            views.setViewVisibility(R.id.tv_wr_empty, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.tv_wr_empty, View.GONE)
        }

        rowContainerIds.forEachIndexed { idx, containerId ->
            val tx = items.getOrNull(idx)
            if (tx == null) {
                views.setViewVisibility(containerId, View.GONE)
            } else {
                views.setViewVisibility(containerId, View.VISIBLE)
                val prefix = if (tx.type == TransactionType.INCOME) "+" else "-"
                views.setTextViewText(rowTitleIds[idx], "${tx.title} • ${dateFmt.format(Date(tx.dateMillis))}")
                views.setTextViewText(
                    rowAmtIds[idx],
                    ZenithWidgetDataHelper.formatMoney(tx.amount, snapshot.currencySymbol, masked, prefix, snapshot.numberFormatStyle)
                )
                views.setTextColor(
                    rowAmtIds[idx],
                    if (tx.type == TransactionType.INCOME) 0xFF34D399.toInt() else 0xFFF8FAFC.toInt()
                )
            }
        }

        views.setOnClickPendingIntent(
            R.id.widget_recent_root,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 500 + appWidgetId, null)
        )
        views.setOnClickPendingIntent(
            R.id.btn_wr_add,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 520 + appWidgetId, "add")
        )

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}

/** Total Budget Hero & Category Progress launcher widget */
class ZenithBudgetWidgetProvider : BaseZenithWidgetProvider() {
    override fun updateWidgetViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: ZenithWidgetSnapshot
    ) {
        val masked = ZenithWidgetDataHelper.isWidgetMasked(context, appWidgetId, snapshot.hideBalance)
        val title = ZenithWidgetDataHelper.getCustomTitle(context, appWidgetId, "Total Budget")
        val views = RemoteViews(context.packageName, R.layout.widget_zenith_budget)
        views.setTextViewText(R.id.tv_wbg_title, title)

        val rowIds = listOf(R.id.row_wbg_1, R.id.row_wbg_2, R.id.row_wbg_3)
        val labelIds = listOf(R.id.tv_wbg_name_1, R.id.tv_wbg_name_2, R.id.tv_wbg_name_3)
        val amtIds = listOf(R.id.tv_wbg_amt_1, R.id.tv_wbg_amt_2, R.id.tv_wbg_amt_3)
        val barIds = listOf(R.id.iv_wbg_bar_1, R.id.iv_wbg_bar_2, R.id.iv_wbg_bar_3)

        val budgets = snapshot.budgetItems
        if (budgets.isEmpty()) {
            views.setViewVisibility(R.id.tv_wbg_empty, View.VISIBLE)
            views.setViewVisibility(R.id.layout_wbg_hero, View.GONE)
            views.setViewVisibility(R.id.div_wbg_hero, View.GONE)
            views.setTextViewText(R.id.tv_wbg_status_pill, "Not Set")
            views.setInt(R.id.tv_wbg_status_pill, "setBackgroundResource", R.drawable.widget_pill_indigo)
            views.setTextColor(R.id.tv_wbg_status_pill, 0xFF818CF8.toInt())
        } else {
            views.setViewVisibility(R.id.tv_wbg_empty, View.GONE)
            views.setViewVisibility(R.id.layout_wbg_hero, View.VISIBLE)
            views.setViewVisibility(R.id.div_wbg_hero, View.VISIBLE)

            val totalRatio = snapshot.totalBudgetRatio
            val (statusLabel, statusBg, statusColor) = when {
                totalRatio >= 1f -> Triple("Over Limit", R.drawable.widget_pill_red, 0xFFFB7185.toInt())
                totalRatio >= 0.8f -> Triple("Near Limit", R.drawable.widget_pill_amber, 0xFFFBBF24.toInt())
                else -> Triple("On Track", R.drawable.widget_pill_green, 0xFF34D399.toInt())
            }
            views.setTextViewText(R.id.tv_wbg_status_pill, statusLabel)
            views.setInt(R.id.tv_wbg_status_pill, "setBackgroundResource", statusBg)
            views.setTextColor(R.id.tv_wbg_status_pill, statusColor)

            views.setImageViewBitmap(
                R.id.iv_wbg_ring,
                ZenithWidgetDataHelper.renderBudgetRingBitmap(totalRatio)
            )
            views.setTextViewText(
                R.id.tv_wbg_total_spent,
                ZenithWidgetDataHelper.formatMoney(
                    snapshot.totalBudgetSpent,
                    snapshot.currencySymbol,
                    masked,
                    formatStyle = snapshot.numberFormatStyle
                )
            )
            val remaining = snapshot.totalBudgetLimit - snapshot.totalBudgetSpent
            val metaText = if (masked) {
                "${(totalRatio * 100f).toInt()}% of limit used"
            } else {
                val limitStr = ZenithWidgetDataHelper.formatMoney(snapshot.totalBudgetLimit, snapshot.currencySymbol, false, formatStyle = snapshot.numberFormatStyle)
                val deltaStr = ZenithWidgetDataHelper.formatMoney(kotlin.math.abs(remaining), snapshot.currencySymbol, false, formatStyle = snapshot.numberFormatStyle)
                if (remaining >= 0) "of $limitStr • $deltaStr left" else "of $limitStr • Over $deltaStr"
            }
            views.setTextViewText(R.id.tv_wbg_total_meta, metaText)
        }

        rowIds.forEachIndexed { idx, rowId ->
            val item = budgets.getOrNull(idx)
            if (item == null) {
                views.setViewVisibility(rowId, View.GONE)
            } else {
                views.setViewVisibility(rowId, View.VISIBLE)
                val pct = (item.ratio * 100f).toInt().coerceAtLeast(0)
                views.setTextViewText(labelIds[idx], "${item.categoryName} • $pct%")
                val amtLabel = if (masked) {
                    "$pct% used"
                } else {
                    "${ZenithWidgetDataHelper.formatMoney(item.spent, snapshot.currencySymbol, false, formatStyle = snapshot.numberFormatStyle)} / ${ZenithWidgetDataHelper.formatMoney(item.limit, snapshot.currencySymbol, false, formatStyle = snapshot.numberFormatStyle)}"
                }
                val amtColor = when {
                    item.ratio >= 1f -> 0xFFFB7185.toInt()
                    item.ratio >= 0.8f -> 0xFFFBBF24.toInt()
                    else -> 0xFF34D399.toInt()
                }
                views.setTextViewText(amtIds[idx], amtLabel)
                views.setTextColor(amtIds[idx], amtColor)
                views.setImageViewBitmap(barIds[idx], ZenithWidgetDataHelper.renderBudgetBarBitmap(item.ratio))
            }
        }

        views.setOnClickPendingIntent(
            R.id.widget_budget_root,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 600 + appWidgetId, null)
        )

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}

/** 4x1 Live Voice Assistant pill launcher widget */
class ZenithVoiceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_zenith_voice)
            val voiceIntent = ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 700 + appWidgetId, "voice")
            val addIntent = ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 720 + appWidgetId, "add")

            views.setOnClickPendingIntent(R.id.widget_voice_root, voiceIntent)
            views.setOnClickPendingIntent(R.id.btn_wv_mic, voiceIntent)
            views.setOnClickPendingIntent(R.id.btn_wv_add, addIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
