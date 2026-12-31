package com.zenith.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.zenith.app.data.models.AutoPayReminderEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.data.util.FinanceInsights
import com.zenith.app.ui.components.BillSplitSheet
import com.zenith.app.ui.components.CashFlowAreaTrendChart
import com.zenith.app.ui.components.DailySpendingHeatmap
import com.zenith.app.ui.components.MonthlyWrappedModal
import com.zenith.app.ui.components.SubscriptionsHubCard
import com.zenith.app.ui.theme.CashFlowTheme
import com.zenith.app.ui.theme.ZenithMotionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class TrendMetricsAndSmsCleanTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cleanMerchantDisplayName_stripsBankSmsBoilerplate() {
        assertEquals(
            "M Anitha",
            UpiTransactionIntelligence.cleanMerchantDisplayName("M ANITHA in your Kotak811 ac XX4821 on 30-12")
        )
        assertEquals(
            "V. Charuveshni",
            UpiTransactionIntelligence.cleanMerchantDisplayName("Payment received from V. Charuveshni via GPay")
        )
        assertEquals(
            "Jeni Stores",
            UpiTransactionIntelligence.cleanMerchantDisplayName("Jeni Stores")
        )
        assertEquals(
            "Tea Shop",
            UpiTransactionIntelligence.cleanMerchantDisplayName("UPI/432112345678/Tea Shop via PhonePe")
        )
    }

    @Test
    fun financeInsights_computesSafeToSpendBurnRateWrappedAndExactSplit() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 21, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val safe = FinanceInsights.computeSafeToSpend(totalLimit = 10_000.0, totalSpent = 4_500.0, nowMillis = now)
        assertEquals(11, safe.daysRemaining)
        assertEquals(500.0, safe.dailyAllowance, 0.01)
        assertEquals("ON_TRACK", safe.paceStatus)

        val over = FinanceInsights.computeSafeToSpend(totalLimit = 5_000.0, totalSpent = 6_200.0, nowMillis = now)
        assertEquals("OVER", over.paceStatus)
        assertEquals(0.0, over.remainingBudget, 0.01)

        val burn = FinanceInsights.computeSubscriptionBurnRate(
            listOf(
                AutoPayReminderEntity(id = 1, title = "Netflix", amount = 500.0, category = "Subscriptions", dueDayOfMonth = 5, frequency = "MONTHLY", nextDueDateMillis = now + 2 * 86_400_000L),
                AutoPayReminderEntity(id = 2, title = "Prime", amount = 1200.0, category = "Subscriptions", dueDayOfMonth = 1, frequency = "YEARLY", nextDueDateMillis = now + 10 * 86_400_000L),
                AutoPayReminderEntity(id = 3, title = "Paused", amount = 999.0, category = "Subscriptions", dueDayOfMonth = 1, frequency = "MONTHLY", isPaused = true, nextDueDateMillis = now + 86_400_000L)
            ),
            nowMillis = now
        )
        assertEquals(2, burn.activeCount)
        assertEquals(600.0, burn.monthlyTotal, 0.01)
        assertEquals(7200.0, burn.annualTotal, 0.01)
        assertEquals("Netflix", burn.nextDueTitle)
        assertEquals(2, burn.nextDueDays)

        val split = FinanceInsights.computeEqualSplit(100.0, 3)
        assertEquals(3, split.size)
        assertEquals(100.0, split.sum(), 0.001)
        assertEquals(33.34, split[0], 0.001)
        assertEquals(33.33, split[1], 0.001)
        assertEquals(33.33, split[2], 0.001)

        val txs = listOf(
            TransactionEntity(id = 1, title = "Salary", amount = 20_000.0, type = TransactionType.INCOME, category = "Salary & Income", dateMillis = now - 86_400_000L),
            TransactionEntity(id = 2, title = "Jeni Stores", amount = 1_705.0, type = TransactionType.EXPENSE, category = "Shopping", note = "21 items • Bill #JS/1", dateMillis = now - 2 * 86_400_000L),
            TransactionEntity(id = 3, title = "M ANITHA in your Kotak811 ac XX12", amount = 250.0, type = TransactionType.EXPENSE, category = "Other", dateMillis = now - 86_400_000L)
        )
        val wrapped = FinanceInsights.computeMonthlyWrappedStats(txs, nowMillis = now)
        assertEquals("December 2026", wrapped.monthLabel)
        assertEquals(1, wrapped.billCount)
        assertEquals(3, wrapped.txCount)
        assertEquals("Jeni Stores", wrapped.topMerchant)
    }

    @Test
    fun newPremiumUiComponents_renderCleanlyAndSupportInteractions() {
        val now = System.currentTimeMillis()
        val points = FinanceInsights.computeDailyCashFlowSeries(
            listOf(
                TransactionEntity(id = 1, title = "Lunch", amount = 250.0, type = TransactionType.EXPENSE, category = "Food & Dining", dateMillis = now - 86_400_000L),
                TransactionEntity(id = 2, title = "Pay", amount = 1500.0, type = TransactionType.INCOME, category = "Salary & Income", dateMillis = now)
            ),
            days = 7,
            nowMillis = now
        )
        val wrapped = FinanceInsights.computeMonthlyWrappedStats(
            listOf(TransactionEntity(id = 1, title = "Lunch", amount = 250.0, type = TransactionType.EXPENSE, category = "Food & Dining", dateMillis = now)),
            nowMillis = now
        )
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                androidx.compose.foundation.layout.Column {
                    CashFlowAreaTrendChart(points = points, currencySymbol = "₹", isMasked = false)
                    DailySpendingHeatmap(points = points, currencySymbol = "₹", isMasked = false)
                    SubscriptionsHubCard(
                        summary = FinanceInsights.computeSubscriptionBurnRate(emptyList(), nowMillis = now),
                        currencySymbol = "₹",
                        isMasked = false
                    )
                    BillSplitSheet(title = "Jeni Stores", totalAmount = 1705.0, currencySymbol = "₹", onDismiss = {})
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("cashflow_area_trend_chart").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_spending_heatmap").assertIsDisplayed()
        composeRule.onNodeWithTag("subscriptions_burn_card").assertIsDisplayed()
        composeRule.onNodeWithTag("bill_split_plus").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("3").assertIsDisplayed()
        assertTrue(wrapped.txCount == 1)
    }
}
