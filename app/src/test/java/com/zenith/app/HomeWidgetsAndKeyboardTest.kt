package com.zenith.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.zenith.app.data.models.BudgetEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.ui.components.HomeWidgetPrefsStore
import com.zenith.app.ui.components.HomeWidgetType
import com.zenith.app.ui.components.ZenithFloatingNavigationBar
import com.zenith.app.ui.components.computeBudgetProgressItems
import com.zenith.app.ui.components.computeMonthlyCashflowSummary
import com.zenith.app.ui.components.computeWeeklySpendingSummary
import com.zenith.app.ui.screens.AuthScreen
import com.zenith.app.ui.screens.HomeScreen
import com.zenith.app.ui.theme.CashFlowTheme
import com.zenith.app.ui.viewmodel.CashFlowUiState
import com.zenith.app.ui.viewmodel.CashFlowViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeWidgetsAndKeyboardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext<Application>()
        HomeWidgetPrefsStore.reset(context)
    }

    @Test
    fun widget_prefs_store_supports_visibility_reordering_and_reset() {
        val initial = HomeWidgetPrefsStore.load(context)
        assertEquals(HomeWidgetType.entries.size, initial.size)
        assertTrue(initial.all { it.enabled })

        val hidden = HomeWidgetPrefsStore.setVisibility(context, HomeWidgetType.BUDGET_PROGRESS, false)
        assertFalse(hidden.first { it.type == HomeWidgetType.BUDGET_PROGRESS }.enabled)

        val moved = HomeWidgetPrefsStore.move(context, HomeWidgetType.WEEKLY_SPENDING_OVERVIEW, -1)
        assertEquals(HomeWidgetType.WEEKLY_SPENDING_OVERVIEW, moved[1].type)

        val reset = HomeWidgetPrefsStore.reset(context)
        assertEquals(HomeWidgetType.TOTAL_BALANCE, reset[0].type)
        assertTrue(reset.all { it.enabled })
    }

    @Test
    fun widget_summary_computations_aggregate_monthly_weekly_and_budgets() {
        val now = System.currentTimeMillis()
        val txs = listOf(
            TransactionEntity(id = 1, title = "Salary", amount = 50000.0, type = TransactionType.INCOME, category = "Salary & Income", paymentMethod = "Bank Transfer", dateMillis = now),
            TransactionEntity(id = 2, title = "Groceries", amount = 2500.0, type = TransactionType.EXPENSE, category = "Shopping", paymentMethod = "UPI", dateMillis = now),
            TransactionEntity(id = 3, title = "Metro", amount = 300.0, type = TransactionType.EXPENSE, category = "Transportation", paymentMethod = "UPI", dateMillis = now)
        )
        val budgets = listOf(
            BudgetEntity(id = 1, categoryName = "Shopping", monthlyLimit = 5000.0, periodType = "MONTHLY")
        )

        val monthly = computeMonthlyCashflowSummary(txs, now)
        assertEquals(50000.0, monthly.income, 0.01)
        assertEquals(2800.0, monthly.expense, 0.01)

        val weekly = computeWeeklySpendingSummary(txs, now)
        assertEquals(7, weekly.days.size)
        assertEquals(2800.0, weekly.totalWeekSpend, 0.01)

        val budgetItems = computeBudgetProgressItems(budgets, txs, now)
        assertEquals(1, budgetItems.size)
        assertEquals(0.5f, budgetItems.first().ratio, 0.01f)
    }

    @Test
    fun home_screen_renders_and_customizes_all_five_widgets() {
        val now = System.currentTimeMillis()
        var configs by mutableStateOf(HomeWidgetPrefsStore.defaultLayout())

        composeTestRule.setContent {
            CashFlowTheme(isDarkMode = true) {
                HomeScreen(
                    state = CashFlowUiState(
                        allTransactions = listOf(
                            TransactionEntity(id = 10, title = "Coffee", amount = 180.0, type = TransactionType.EXPENSE, category = "Food & Dining", paymentMethod = "UPI", dateMillis = now)
                        ),
                        budgets = listOf(
                            BudgetEntity(id = 1, categoryName = "Food & Dining", monthlyLimit = 3000.0, periodType = "MONTHLY")
                        ),
                        currencySymbol = "₹"
                    ),
                    totalIncome = 20000.0,
                    totalExpense = 180.0,
                    netBalance = 19820.0,
                    onOpenAddTransaction = {},
                    onOpenVoiceAssistant = {},
                    onOpenReceiptScanner = {},
                    onDeleteTransaction = {},
                    onNavigateToActivity = {},
                    onNavigateToProfile = {},
                    homeWidgetConfigs = configs,
                    onToggleHomeWidgetVisibility = { type, enabled ->
                        configs = configs.map { if (it.type == type) it.copy(enabled = enabled) else it }
                    },
                    onMoveHomeWidget = { type, dir ->
                        val list = configs.toMutableList()
                        val idx = list.indexOfFirst { it.type == type }
                        if (idx != -1) {
                            val target = (idx + dir).coerceIn(0, list.lastIndex)
                            if (target != idx) {
                                val moved = list.removeAt(idx)
                                list.add(target, moved)
                                configs = list
                            }
                        }
                    },
                    onResetHomeWidgets = { configs = HomeWidgetPrefsStore.defaultLayout() }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("net_balance_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_scan_upi_qr").assertIsDisplayed()
        val heroTop = composeTestRule.onNodeWithTag("net_balance_card").fetchSemanticsNode().boundsInRoot.top
        val quickTop = composeTestRule.onNodeWithTag("btn_scan_upi_qr").fetchSemanticsNode().boundsInRoot.top
        assertTrue(heroTop < quickTop)
        composeTestRule.onNodeWithTag("btn_customize_widgets").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("customize_home_widgets_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("widget_toggle_WEEKLY_SPENDING_OVERVIEW").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertFalse(configs.first { it.type == HomeWidgetType.WEEKLY_SPENDING_OVERVIEW }.enabled)
        composeTestRule.onNodeWithTag("btn_reset_widgets").performClick()
        composeTestRule.waitForIdle()
        assertTrue(configs.all { it.enabled })
    }

    @Test
    fun auth_screen_switches_modes_and_handles_inputs_cleanly() {
        var guestClicked = false
        val vm = CashFlowViewModel(ApplicationProvider.getApplicationContext())
        composeTestRule.setContent {
            CashFlowTheme(isDarkMode = true) {
                AuthScreen(
                    viewModel = vm,
                    onAuthSuccess = {},
                    onBackToSplash = {},
                    onContinueAsGuest = { guestClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("zenith_auth_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_create_account").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("auth_input_name").performScrollTo().performTextInput("Arun")
        composeTestRule.onNodeWithTag("auth_input_email").performScrollTo().performTextInput("arun@zenith.test")
        composeTestRule.onNodeWithTag("auth_input_password").performScrollTo().performTextInput("Zenith@123")
        composeTestRule.onNodeWithTag("auth_input_confirm_password").performScrollTo().performTextInput("Zenith@123")
        composeTestRule.onNodeWithTag("auth_btn_submit").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("auth_btn_guest_mode").performScrollTo().performClick()
        assertTrue(guestClicked)
    }

    @Test
    fun floating_nav_displays_five_labels_and_detached_voice_button() {
        var selectedTab by mutableStateOf(0)
        var voiceClicks = 0

        composeTestRule.setContent {
            CashFlowTheme(isDarkMode = true) {
                ZenithFloatingNavigationBar(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    onVoiceClick = { voiceClicks++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        listOf(
            "nav_home" to "Home",
            "nav_transactions" to "Activity",
            "nav_budgets" to "Budgets",
            "nav_analytics" to "Analytics",
            "nav_profile" to "Profile"
        ).forEach { (tag, label) ->
            composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
            composeTestRule.onNodeWithText(label).assertIsDisplayed()
        }

        // Verify inline Liquid Glass Voice pill sits on the same bottom dock row beside Profile and invokes callback
        composeTestRule.onNodeWithTag("nav_voice_button").assertIsDisplayed()
        val voiceBounds = composeTestRule.onNodeWithTag("nav_voice_button").fetchSemanticsNode().boundsInRoot
        val navBounds = composeTestRule.onNodeWithTag("nav_profile").fetchSemanticsNode().boundsInRoot
        assertTrue(voiceBounds.left >= navBounds.right - 4f)
        assertTrue(kotlin.math.abs(voiceBounds.center.y - navBounds.center.y) <= 24f)

        composeTestRule.onNodeWithTag("nav_voice_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, voiceClicks)

        composeTestRule.onNodeWithTag("nav_analytics").performClick()
        composeTestRule.waitForIdle()
        assertEquals(3, selectedTab)
    }
}
