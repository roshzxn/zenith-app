package com.zenith.app

import com.zenith.app.data.ai.live.LiveActionCard
import com.zenith.app.data.ai.live.LiveToolCall
import com.zenith.app.data.ai.live.PendingConfirmKind
import com.zenith.app.data.ai.live.SettingChangeOutcome
import com.zenith.app.data.ai.live.ZenithLiveToolExecutor
import com.zenith.app.data.ai.live.ZenithLiveToolHost
import com.zenith.app.data.ai.live.ZenithLiveToolRegistry
import com.zenith.app.data.models.AutoPayReminderEntity
import com.zenith.app.data.models.BudgetEntity
import com.zenith.app.data.models.SavingsGoalEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.repository.FamilyTxAttribution
import com.zenith.app.domain.FamilyInfo
import com.zenith.app.domain.FamilyMembershipStatus
import com.zenith.app.domain.FamilyRole
import com.zenith.app.domain.FinancialContext
import com.zenith.app.domain.FinancialMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ZenithLiveToolExecutorTest {

    private class FakeToolHost(
        override var financialContext: FinancialContext = FinancialContext(mode = FinancialMode.PERSONAL),
        override var confirmThreshold: Double = 2000.0
    ) : ZenithLiveToolHost {
        override val currencySymbol: String = "₹"
        val txList = mutableListOf<TransactionEntity>()
        val budgetList = mutableListOf<BudgetEntity>()
        val goalList = mutableListOf<SavingsGoalEntity>()
        val billList = mutableListOf<AutoPayReminderEntity>()
        override val allTransactions: List<TransactionEntity> get() = txList
        override val budgets: List<BudgetEntity> get() = budgetList
        override val savingsGoals: List<SavingsGoalEntity> get() = goalList
        override val autoPayReminders: List<AutoPayReminderEntity> get() = billList
        override val txAttributionByServerId: Map<String, FamilyTxAttribution> = emptyMap()

        var lastNavScreen: String? = null
        var lastHidden: Boolean? = null
        var deletedCount = 0
        var navigateRedirectCount = 0
        var lastEndSessionCloseApp: Boolean? = null
        var lastEndSessionReason: String? = null
        var lastCreatedCategory: Pair<String, String>? = null
        var lastWidgetAction: Pair<String, String?>? = null
        var lastPausedBill: Pair<Long, Boolean>? = null
        val settingsMap = mutableMapOf(
            "theme_mode" to "OBSIDIAN",
            "accent_color" to "INDIGO",
            "currency" to "INR"
        )

        override fun addTransaction(
            title: String,
            amount: Double,
            type: TransactionType,
            category: String,
            paymentMethod: String,
            note: String
        ) {
            txList.add(
                TransactionEntity(
                    id = (txList.size + 1).toLong(),
                    title = title,
                    amount = amount,
                    type = type,
                    category = category,
                    paymentMethod = paymentMethod,
                    note = note
                )
            )
        }

        override fun updateTransaction(updated: TransactionEntity) {
            val idx = txList.indexOfFirst { it.id == updated.id }
            if (idx >= 0) txList[idx] = updated
        }

        override fun saveBudget(categoryName: String, limit: Double, periodType: String) {
            budgetList.add(BudgetEntity(id = 1L, categoryName = categoryName, monthlyLimit = limit, periodType = periodType))
        }

        override fun createSavingsGoal(title: String, targetAmount: Double) {
            goalList.add(SavingsGoalEntity(id = 1L, title = title, targetAmount = targetAmount))
        }

        override fun depositSavingsGoal(goal: SavingsGoalEntity, amount: Double) {
            val idx = goalList.indexOfFirst { it.id == goal.id }
            if (idx >= 0) goalList[idx] = goal.copy(currentAmount = goal.currentAmount + amount)
        }

        override fun addBillReminder(
            title: String,
            amount: Double,
            category: String,
            dueDayOfMonth: Int,
            frequency: String,
            isAutoDebit: Boolean
        ) {
            billList.add(
                AutoPayReminderEntity(
                    id = 1L,
                    title = title,
                    amount = amount,
                    category = category,
                    dueDayOfMonth = dueDayOfMonth,
                    frequency = frequency,
                    nextDueDateMillis = System.currentTimeMillis() + 86_400_000L,
                    isAutoDebit = isAutoDebit
                )
            )
        }

        override fun togglePauseBill(reminder: AutoPayReminderEntity, paused: Boolean) {
            lastPausedBill = reminder.id to paused
        }

        override fun markBillPaid(reminder: AutoPayReminderEntity) {}
        override fun deleteTransaction(tx: TransactionEntity) {
            deletedCount++
        }
        override fun undoDeleteTransaction(tx: TransactionEntity) {}
        override fun createCategory(name: String, colorHex: String) {
            lastCreatedCategory = name to colorHex
        }

        override fun getSettingsSnapshot(): Map<String, String> = settingsMap.toMap()

        override fun applySetting(key: String, rawValue: String): SettingChangeOutcome? {
            if (!settingsMap.containsKey(key)) return null
            val old = settingsMap[key] ?: ""
            settingsMap[key] = rawValue.uppercase()
            return SettingChangeOutcome(
                label = key.replace('_', ' ').replaceFirstChar { it.uppercase() },
                oldDisplayValue = old,
                newDisplayValue = rawValue.uppercase(),
                rawOldValue = old
            )
        }

        override fun manageHomeWidget(action: String, widgetName: String?): String {
            lastWidgetAction = action to widgetName
            return "$action ${widgetName.orEmpty()}".trim()
        }

        override fun runAppAction(action: String): String? = when (action) {
            "close_current_modal" -> "Closed dialog"
            "open_export" -> "Opened Export"
            "sync_now" -> "Sync started"
            else -> null
        }

        override fun navigate(screen: String, filterCategory: String?, filterQuery: String?, filterType: TransactionType?) {
            lastNavScreen = screen
        }

        override fun onNavigateRedirect() {
            navigateRedirectCount++
        }

        override fun onRequestEndSession(closeApp: Boolean, reason: String) {
            lastEndSessionCloseApp = closeApp
            lastEndSessionReason = reason
        }

        override fun setBalanceHidden(hidden: Boolean) {
            lastHidden = hidden
        }
        override fun switchMode(mode: FinancialMode): Boolean = false
    }

    @Test
    fun getFinancialSummary_andCategoryBreakdown_computeExactTotals() {
        val host = FakeToolHost().apply {
            txList.add(TransactionEntity(id = 1, title = "Salary", amount = 50000.0, type = TransactionType.INCOME, category = "Salary & Income"))
            txList.add(TransactionEntity(id = 2, title = "Swiggy", amount = 450.0, type = TransactionType.EXPENSE, category = "Food & Dining"))
            txList.add(TransactionEntity(id = 3, title = "Lunch", amount = 250.0, type = TransactionType.EXPENSE, category = "Food & Dining"))
            budgetList.add(BudgetEntity(id = 1, categoryName = "Food & Dining", monthlyLimit = 5000.0))
        }
        val executor = ZenithLiveToolExecutor(host)

        val summaryRes = executor.execute(LiveToolCall("1", "get_financial_summary", JSONObject().put("period", "this_month")))
        val summary = summaryRes.toolResponse.response
        assertEquals(50000.0, summary.getDouble("income"), 0.01)
        assertEquals(700.0, summary.getDouble("expense"), 0.01)
        assertEquals(49300.0, summary.getDouble("overall_balance"), 0.01)

        val catRes = executor.execute(
            LiveToolCall("2", "get_category_breakdown", JSONObject().put("period", "this_month").put("category", "Food & Dining"))
        )
        assertEquals(700.0, catRes.toolResponse.response.getDouble("spent"), 0.01)
        assertEquals(4300.0, catRes.toolResponse.response.getDouble("budget_remaining"), 0.01)
        assertTrue(catRes.emittedCard is LiveActionCard.BudgetStatus)
    }

    @Test
    fun getCategoryBreakdown_withoutFilter_emitsCategoryChartWithPercentages() {
        val host = FakeToolHost().apply {
            txList.add(TransactionEntity(id = 1, title = "Lunch", amount = 750.0, type = TransactionType.EXPENSE, category = "Food & Dining"))
            txList.add(TransactionEntity(id = 2, title = "Cab", amount = 250.0, type = TransactionType.EXPENSE, category = "Transportation"))
        }
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(LiveToolCall("1", "get_category_breakdown", JSONObject().put("period", "this_month")))
        val card = res.emittedCard as LiveActionCard.CategoryChart
        assertEquals(1000.0, card.totalAmount, 0.01)
        assertEquals(2, card.items.size)
        assertEquals("Food & Dining", card.items[0].label)
        assertEquals(75, card.items[0].percent)
        assertEquals(25, card.items[1].percent)
    }

    @Test
    fun searchTransactions_redactsPii_stripsTamil_andEmitsTransactionListCard() {
        val host = FakeToolHost().apply {
            txList.add(
                TransactionEntity(
                    id = 42,
                    title = "Coffee \u0B95\u0BBE\u0BAA\u0BBF",
                    amount = 80.0,
                    type = TransactionType.EXPENSE,
                    category = "Food & Dining",
                    upiId = "secret@okaxis",
                    upiTransactionId = "UTR1234567890",
                    note = "Private bank ref 9999"
                )
            )
        }
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(LiveToolCall("1", "search_transactions", JSONObject().put("limit", 5)))
        val raw = res.toolResponse.response.toString()
        assertFalse(raw.contains("secret@okaxis"))
        assertFalse(raw.contains("UTR1234567890"))
        assertFalse(raw.contains("Private bank ref"))
        assertTrue(raw.none { it.code in 0x0B80..0x0BFF })

        val card = res.emittedCard as LiveActionCard.TransactionList
        assertEquals(1, card.items.size)
        assertEquals(42L, card.items.first().txId)
    }

    @Test
    fun getBudgetsStatus_emitsBudgetsOverview() {
        val host = FakeToolHost().apply {
            txList.add(TransactionEntity(id = 1, title = "Dinner", amount = 500.0, type = TransactionType.EXPENSE, category = "Food & Dining"))
            budgetList.add(BudgetEntity(id = 1, categoryName = "Food & Dining", monthlyLimit = 2000.0))
        }
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(LiveToolCall("1", "get_budgets_status", JSONObject()))
        assertTrue(res.emittedCard is LiveActionCard.BudgetsOverview)
        val card = res.emittedCard as LiveActionCard.BudgetsOverview
        assertEquals(500.0, card.totalSpent, 0.01)
        assertEquals(2000.0, card.totalLimit, 0.01)
    }

    @Test
    fun logTransaction_respectsConfirmThreshold() {
        val host = FakeToolHost(confirmThreshold = 2000.0)
        val executor = ZenithLiveToolExecutor(host)

        val small = executor.execute(
            LiveToolCall(
                "1",
                "log_transaction",
                JSONObject()
                    .put("title", "Lunch")
                    .put("amount", 250.0)
                    .put("type", "EXPENSE")
                    .put("category", "Food & Dining")
            )
        )
        assertEquals("saved", small.toolResponse.response.getString("status"))
        assertEquals(1, host.txList.size)
        assertTrue(small.emittedCard is LiveActionCard.LoggedTransaction)

        val large = executor.execute(
            LiveToolCall(
                "2",
                "log_transaction",
                JSONObject()
                    .put("title", "Laptop")
                    .put("amount", 45000.0)
                    .put("type", "EXPENSE")
                    .put("category", "Shopping")
            )
        )
        assertEquals("pending_confirmation", large.toolResponse.response.getString("status"))
        assertEquals(1, host.txList.size)
        assertTrue((large.emittedCard as LiveActionCard.PendingConfirmation).kind == PendingConfirmKind.LOG_TRANSACTION)
    }

    @Test
    fun editAndDeleteTransaction_workSafelyWithUndoAndConfirmation() {
        val host = FakeToolHost().apply {
            txList.add(TransactionEntity(id = 7, title = "Movie", amount = 300.0, type = TransactionType.EXPENSE, category = "Entertainment"))
        }
        val executor = ZenithLiveToolExecutor(host)

        val editRes = executor.execute(
            LiveToolCall(
                "1",
                "edit_transaction",
                JSONObject().put("match_query", "Movie").put("new_amount", 450.0).put("new_title", "IMAX Movie")
            )
        )
        assertEquals("updated", editRes.toolResponse.response.getString("status"))
        assertEquals("IMAX Movie", host.txList.first().title)
        assertEquals(450.0, host.txList.first().amount, 0.01)
        val changeCard = editRes.emittedCard as LiveActionCard.SettingChanged
        assertTrue(changeCard.undoPayloadJson.contains("Movie"))

        val delRes = executor.execute(
            LiveToolCall("2", "delete_transaction", JSONObject().put("match_query", "IMAX"))
        )
        assertEquals("pending_confirmation", delRes.toolResponse.response.getString("status"))
        assertEquals(0, host.deletedCount)
        assertEquals(PendingConfirmKind.DELETE_TRANSACTION, (delRes.emittedCard as LiveActionCard.PendingConfirmation).kind)
    }

    @Test
    fun appSettings_readsUpdates_andBlocksSensitiveKeys() {
        val host = FakeToolHost()
        val executor = ZenithLiveToolExecutor(host)

        val getRes = executor.execute(LiveToolCall("1", "get_app_settings", JSONObject()))
        assertEquals("OBSIDIAN", getRes.toolResponse.response.getString("theme_mode"))

        val updRes = executor.execute(
            LiveToolCall("2", "update_app_setting", JSONObject().put("key", "theme_mode").put("value", "OLED"))
        )
        assertEquals("updated", updRes.toolResponse.response.getString("status"))
        val card = updRes.emittedCard as LiveActionCard.SettingChanged
        assertEquals("OBSIDIAN", card.oldValue)
        assertEquals("OLED", card.newValue)

        for (blocked in listOf("app_lock_enabled", "delete_account", "clear_local_data", "sign_out", "wipe_data")) {
            val res = executor.execute(
                LiveToolCall("b_$blocked", "update_app_setting", JSONObject().put("key", blocked).put("value", "false"))
            )
            assertTrue("Expected error for blocked key $blocked", res.toolResponse.response.has("error"))
        }
    }

    @Test
    fun manageWidgetsCategoriesBills_andRunAppActions_routeProperly() {
        val host = FakeToolHost().apply {
            billList.add(
                AutoPayReminderEntity(
                    id = 9,
                    title = "Netflix",
                    amount = 649.0,
                    category = "Subscriptions",
                    dueDayOfMonth = 15,
                    frequency = "MONTHLY",
                    nextDueDateMillis = System.currentTimeMillis() + 86_400_000L,
                    isAutoDebit = true
                )
            )
        }
        val executor = ZenithLiveToolExecutor(host)

        val widgetRes = executor.execute(
            LiveToolCall("1", "manage_home_widgets", JSONObject().put("action", "HIDE").put("widget", "CHARTS"))
        )
        assertEquals("updated", widgetRes.toolResponse.response.getString("status"))
        assertEquals("HIDE" to "CHARTS", host.lastWidgetAction)

        val catRes = executor.execute(
            LiveToolCall("2", "manage_category", JSONObject().put("name", "Pets"))
        )
        assertEquals("created", catRes.toolResponse.response.getString("status"))
        assertEquals("Pets", host.lastCreatedCategory?.first)

        val pauseRes = executor.execute(
            LiveToolCall("3", "update_bill_reminder", JSONObject().put("action", "PAUSE").put("reminder_title", "Netflix"))
        )
        assertEquals("paused", pauseRes.toolResponse.response.getString("status"))
        assertEquals(9L to true, host.lastPausedBill)

        val delBillRes = executor.execute(
            LiveToolCall("4", "update_bill_reminder", JSONObject().put("action", "DELETE").put("reminder_title", "Netflix"))
        )
        assertEquals(PendingConfirmKind.DELETE_BILL, (delBillRes.emittedCard as LiveActionCard.PendingConfirmation).kind)

        // close_current_modal does NOT trigger auto-minimize redirect
        executor.execute(LiveToolCall("5", "run_app_action", JSONObject().put("action", "close_current_modal")))
        assertEquals(0, host.navigateRedirectCount)

        // open_export DOES trigger auto-minimize redirect
        executor.execute(LiveToolCall("6", "run_app_action", JSONObject().put("action", "open_export")))
        assertEquals(1, host.navigateRedirectCount)

        // navigate_app triggers auto-minimize redirect
        executor.execute(LiveToolCall("7", "navigate_app", JSONObject().put("screen", "budgets")))
        assertEquals("budgets", host.lastNavScreen)
        assertEquals(2, host.navigateRedirectCount)
    }

    @Test
    fun endVoiceSession_supportsVoiceOnlyAndFullAppClose_withoutRedundantCard() {
        val host = FakeToolHost()
        val executor = ZenithLiveToolExecutor(host)

        val voiceOnly = executor.execute(LiveToolCall("1", "end_voice_session", JSONObject().put("close_app", false).put("reason", "bye")))
        assertEquals("closing", voiceOnly.toolResponse.response.getString("status"))
        assertEquals(null, voiceOnly.emittedCard)
        assertEquals(false, host.lastEndSessionCloseApp)

        val fullApp = executor.execute(LiveToolCall("2", "end_voice_session", JSONObject().put("close_app", true).put("reason", "close_app")))
        assertEquals(true, fullApp.toolResponse.response.getBoolean("close_app"))
        assertEquals(null, fullApp.emittedCard)
        assertEquals(true, host.lastEndSessionCloseApp)
    }

    @Test
    fun undoLastTransaction_alwaysRequiresConfirmation() {
        val host = FakeToolHost().apply {
            txList.add(TransactionEntity(id = 7, title = "Movie", amount = 300.0, type = TransactionType.EXPENSE, category = "Entertainment"))
        }
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(LiveToolCall("1", "undo_last_transaction", JSONObject()))
        assertEquals("pending_confirmation", res.toolResponse.response.getString("status"))
        assertEquals(0, host.deletedCount)
        assertTrue((res.emittedCard as LiveActionCard.PendingConfirmation).kind == PendingConfirmKind.UNDO_TRANSACTION)
    }

    @Test
    fun setBudget_blocksNonAdminInFamilyMode() {
        val familyCtx = FinancialContext(
            mode = FinancialMode.FAMILY,
            isFamilyEnabled = true,
            activeFamilyId = "fam-1",
            activeFamily = FamilyInfo(id = "fam-1", name = "Home"),
            membershipRole = FamilyRole.MEMBER,
            familyMembershipStatus = FamilyMembershipStatus.ACTIVE
        )
        val host = FakeToolHost(financialContext = familyCtx)
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(
            LiveToolCall("1", "set_budget", JSONObject().put("category", "Food & Dining").put("limit", 8000.0))
        )
        assertTrue(res.toolResponse.response.has("error"))
        assertTrue(host.budgetList.isEmpty())
    }

    @Test
    fun systemInstruction_enforcesAutoDetectTamil_exitRules_andZeroTamilChars() {
        val prompt = ZenithLiveToolRegistry.buildSystemInstruction(
            currencySymbol = "₹",
            financialContext = FinancialContext(mode = FinancialMode.PERSONAL),
            userName = "Arun",
            confirmThreshold = 2000.0,
            availableCategories = listOf("Food & Dining", "Bills & Utilities")
        )
        assertTrue(prompt.contains("AUTO-DETECT VOICE"))
        assertTrue(prompt.contains("SPOKEN TAMIL"))
        assertTrue(prompt.contains("end_voice_session(close_app = false)"))
        assertTrue(prompt.contains("end_voice_session(close_app = true)"))
        assertTrue(prompt.contains("close_current_modal"))
        assertTrue(prompt.contains("STRICTLY in clean standard English"))
        assertTrue(prompt.none { it.code in 0x0B80..0x0BFF })
    }
}
