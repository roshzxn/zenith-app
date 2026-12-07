package com.zenith.app

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.CategoryPredictionSource
import com.zenith.app.data.upi.MerchantCategoryRules
import com.zenith.app.data.upi.NotificationAppPolicyStore
import com.zenith.app.data.upi.UpiNotificationParseOutcome
import com.zenith.app.data.upi.UpiNotificationParser
import com.zenith.app.data.upi.UpiPaymentStatus
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.ui.components.AddTransactionDialog
import com.zenith.app.ui.theme.CashFlowTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoCategoryAndUpiIntelligenceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext<Application>()
        MerchantCategoryRules.init(context)
        NotificationAppPolicyStore.init(context)
    }

    @Test
    fun real_time_typing_predicts_category_and_respects_learned_rules() {
        val food = UpiTransactionIntelligence.predictCategoryForTypedExpense("Masala Dosa & Filter Coffee")
        assertEquals("Food & Dining", food.category)

        val transport = UpiTransactionIntelligence.predictCategoryForTypedExpense("Uber cab to airport")
        assertEquals("Transportation", transport.category)

        val bills = UpiTransactionIntelligence.predictCategoryForTypedExpense("BESCOM EB bill")
        assertEquals("Bills & Utilities", bills.category)

        val income = UpiTransactionIntelligence.predictCategoryForTypedExpense(
            title = "Monthly Salary Credit",
            type = TransactionType.INCOME
        )
        assertEquals("Salary & Income", income.category)

        // Learned merchant override wins for future transactions
        MerchantCategoryRules.learn("Zenith Roastery Club", null, "Entertainment")
        val learned = UpiTransactionIntelligence.predictCategoryForTypedExpense("Zenith Roastery Club")
        assertEquals("Entertainment", learned.category)
        assertEquals(CategoryPredictionSource.LEARNED_RULE, learned.source)
    }

    @Test
    fun gpay_failed_and_cancelled_notifications_are_never_logged_as_paid() {
        val failedOutcome = UpiNotificationParser.parseWithOutcome(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Google Pay",
            text = "Payment failed of ₹799 to JioMart due to bank server timeout"
        )
        assertTrue(failedOutcome is UpiNotificationParseOutcome.AttemptFailedOrCancelled)
        assertEquals(
            UpiPaymentStatus.FAILED,
            (failedOutcome as UpiNotificationParseOutcome.AttemptFailedOrCancelled).status
        )

        val cancelledOutcome = UpiNotificationParser.parseWithOutcome(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Google Pay",
            text = "Transaction cancelled by user for ₹420"
        )
        assertTrue(cancelledOutcome is UpiNotificationParseOutcome.AttemptFailedOrCancelled)
        assertEquals(
            UpiPaymentStatus.CANCELLED,
            (cancelledOutcome as UpiNotificationParseOutcome.AttemptFailedOrCancelled).status
        )
    }

    @Test
    fun add_transaction_dialog_auto_detects_category_while_typing_and_preserves_sticky_save_cta() {
        var savedTitle: String? = null
        var savedCategory: String? = null
        var savedLabel: String? = null

        composeTestRule.setContent {
            CashFlowTheme(isDarkMode = true) {
                AddTransactionDialog(
                    categories = emptyList(),
                    currencySymbol = "₹",
                    onDismiss = {},
                    onAdd = { _, _, _, _, _, _, _ -> },
                    onAddWithLabel = { title, _, _, cat, _, _, _, _, customLabel ->
                        savedTitle = title
                        savedCategory = cat
                        savedLabel = customLabel
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Sticky Save CTA must already be visible without scrolling
        composeTestRule.onNodeWithTag("save_transaction_button").assertIsDisplayed()

        // Type an expense title and confirm category auto-detection updates cleanly
        composeTestRule.onNodeWithTag("add_transaction_amount_field").performScrollTo().performTextInput("240")
        composeTestRule.onNodeWithTag("add_transaction_title_field").performScrollTo().performTextInput("Uber Airport Ride")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("badge_auto_detected_category").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Auto-detected").performScrollTo().assertIsDisplayed()

        // Scroll horizontal label LazyRow to 🧾 Reimbursable chip and select it (must not clip or disappear)
        composeTestRule
            .onNodeWithTag("label_suggestions_row")
            .performScrollTo()
            .performScrollToNode(hasText("🧾 Reimbursable"))
        composeTestRule.onNodeWithText("🧾 Reimbursable").performClick()

        // Override category manually via quick strip and verify typing no longer overwrites user choice
        composeTestRule
            .onNodeWithTag("quick_category_strip")
            .performScrollTo()
            .performScrollToNode(hasText("Shopping"))
        composeTestRule.onNodeWithText("Shopping").performClick()
        composeTestRule.onNodeWithTag("add_transaction_title_field").performScrollTo().performTextReplacement("Zomato Pizza Order")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("save_transaction_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Zomato Pizza Order", savedTitle)
        assertEquals("Shopping", savedCategory)
        assertEquals("🧾 Reimbursable", savedLabel)
    }
}
