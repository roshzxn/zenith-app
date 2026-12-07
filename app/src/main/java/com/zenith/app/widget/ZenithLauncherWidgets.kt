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
        val views = RemoteViews(context.packageName, R.layout.widget_zenith_balance)

        views.setTextViewText(R.id.tv_wb_title, title)
        views.setTextViewText(
            R.id.tv_wb_balance,
            ZenithWidgetDataHelper.formatMoney(snapshot.netBalance, snapshot.currencySymbol, masked)
        )
        views.setTextViewText(
            R.id.tv_wb_status,
            if (snapshot.netBalance >= 0) "Surplus" else "Deficit"
        )
        views.setTextViewText(
            R.id.tv_wb_income,
            ZenithWidgetDataHelper.formatMoney(snapshot.totalIncome, snapshot.currencySymbol, masked, "+")
        )
        views.setTextViewText(
            R.id.tv_wb_expense,
            ZenithWidgetDataHelper.formatMoney(snapshot.totalExpense, snapshot.currencySymbol, masked, "-")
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
            ZenithWidgetDataHelper.formatMoney(snapshot.monthIncome, snapshot.currencySymbol, masked, "+")
        )
        views.setTextViewText(
            R.id.tv_wm_expense,
            ZenithWidgetDataHelper.formatMoney(snapshot.monthExpense, snapshot.currencySymbol, masked, "-")
        )
        val netLabel = if (masked) {
            "Net: ${snapshot.currencySymbol}••••"
        } else {
            val prefix = if (monthNet >= 0) "+" else "-"
            "Net: $prefix${snapshot.currencySymbol}${String.format(Locale.US, "%,.0f", kotlin.math.abs(monthNet))} • ${snapshot.savingsRatePct}% saved"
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
            ZenithWidgetDataHelper.formatMoney(weekly.totalWeekSpend, snapshot.currencySymbol, masked)
        )
        val subtitle = if (masked) {
            "7-day overview"
        } else {
            val avg = ZenithWidgetDataHelper.formatMoney(weekly.dailyAverage, snapshot.currencySymbol, false)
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
                    ZenithWidgetDataHelper.formatMoney(tx.amount, snapshot.currencySymbol, masked, prefix)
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

/** Budget Progress launcher widget */
class ZenithBudgetWidgetProvider : BaseZenithWidgetProvider() {
    override fun updateWidgetViews(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        snapshot: ZenithWidgetSnapshot
    ) {
        val masked = ZenithWidgetDataHelper.isWidgetMasked(context, appWidgetId, snapshot.hideBalance)
        val title = ZenithWidgetDataHelper.getCustomTitle(context, appWidgetId, "Budget Progress")
        val views = RemoteViews(context.packageName, R.layout.widget_zenith_budget)
        views.setTextViewText(R.id.tv_wbg_title, title)

        val rowIds = listOf(R.id.row_wbg_1, R.id.row_wbg_2, R.id.row_wbg_3)
        val labelIds = listOf(R.id.tv_wbg_name_1, R.id.tv_wbg_name_2, R.id.tv_wbg_name_3)
        val amtIds = listOf(R.id.tv_wbg_amt_1, R.id.tv_wbg_amt_2, R.id.tv_wbg_amt_3)
        val barIds = listOf(R.id.pb_wbg_1, R.id.pb_wbg_2, R.id.pb_wbg_3)

        val budgets = snapshot.budgetItems
        if (budgets.isEmpty()) {
            views.setViewVisibility(R.id.tv_wbg_empty, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.tv_wbg_empty, View.GONE)
        }

        rowIds.forEachIndexed { idx, rowId ->
            val item = budgets.getOrNull(idx)
            if (item == null) {
                views.setViewVisibility(rowId, View.GONE)
            } else {
                views.setViewVisibility(rowId, View.VISIBLE)
                val pct = (item.ratio * 100f).toInt().coerceIn(0, 100)
                views.setTextViewText(labelIds[idx], "${item.categoryName} ($pct%)")
                val amtLabel = if (masked) {
                    "$pct% used"
                } else {
                    "${ZenithWidgetDataHelper.formatMoney(item.spent, snapshot.currencySymbol, false)} / ${ZenithWidgetDataHelper.formatMoney(item.limit, snapshot.currencySymbol, false)}"
                }
                views.setTextViewText(amtIds[idx], amtLabel)
                views.setProgressBar(barIds[idx], 100, pct, false)
            }
        }

        views.setOnClickPendingIntent(
            R.id.widget_budget_root,
            ZenithWidgetDataHelper.buildLaunchPendingIntent(context, 600 + appWidgetId, null)
        )

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}
