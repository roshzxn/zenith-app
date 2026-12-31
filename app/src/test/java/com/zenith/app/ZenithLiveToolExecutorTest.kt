package com.zenith.app

import com.zenith.app.data.ai.live.ClearConversationOutcome
import com.zenith.app.data.ai.live.LiveActionCard
import com.zenith.app.data.ai.live.LiveToolCall
import com.zenith.app.data.ai.live.PendingConfirmKind
import com.zenith.app.data.ai.live.PendingConfirmOutcome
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
        var lastConfirmCardId: String? = null
        var lastCancelCardId: String? = null
        var lastClearScope: String? = null
        var lastFilterArgs: String? = null
        var lastAnalyticsRange: String? = null
        var lastOpenedFeature: String? = null
        var lastUpiAction: String? = null
        var lastRecurringAction: Pair<String, String?>? = null
        var lastFamilyMessage: String? = null
        var throwOnSync = false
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
            "sync_now" -> if (throwOnSync) error("boom sync") else "Sync started"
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

        override fun onConfirmPendingAction(cardId: String?): PendingConfirmOutcome? {
            lastConfirmCardId = cardId ?: "latest"
            return PendingConfirmOutcome(cardId = cardId ?: "card-1", title = "Confirm Income", resolution = "Saved")
        }

        override fun onCancelPendingAction(cardId: String?): PendingConfirmOutcome? {
            lastCancelCardId = cardId ?: "latest"
            return PendingConfirmOutcome(cardId = cardId ?: "card-1", title = "Confirm Income", resolution = "Cancelled")
        }

        override fun onClearConversation(scope: String): ClearConversationOutcome {
            lastClearScope = scope
            return ClearConversationOutcome(clearedCards = 3, clearedMessages = 6)
        }

        override fun getPendingUpiSummary(): List<String> = listOf("Swiggy • ₹320")
        override fun managePendingUpi(action: String): String {
            lastUpiAction = action
            return "Handled $action"
        }
        override fun getRecurringSuggestionsSummary(): List<String> = listOf("Spotify • ₹119")
        override fun manageRecurringSuggestion(action: String, title: String?): String {
            lastRecurringAction = action to title
            return "Recurring $action"
        }
        override fun applyActivityFilters(query: String?, type: TransactionType?, category: String?, clear: Boolean) {
            lastFilterArgs = "$query|${type?.name}|$category|$clear"
        }
        override fun setAnalyticsRange(range: String) {
            lastAnalyticsRange = range
        }
        override fun openAppFeature(feature: String): String {
            lastOpenedFeature = feature
            return "Opened $feature"
        }
        override fun sendFamilyMessage(text: String) {
            lastFamilyMessage = text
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
        assertTrue(prompt.contains("confirm_pending_action"))
        assertTrue(prompt.contains("clear_conversation"))
        assertTrue(prompt.contains("STRICTLY in clean standard English"))
        assertTrue(prompt.none { it.code in 0x0B80..0x0BFF })
    }

    @Test
    fun confirmPendingAction_confirm_callsHostAndReturnsSaved() {
        val host = FakeToolHost()
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(LiveToolCall("1", "confirm_pending_action", JSONObject().put("action", "CONFIRM")))
        assertEquals("latest", host.lastConfirmCardId)
        assertEquals("saved", res.toolResponse.response.getString("status"))
        assertEquals("Saved", res.toolResponse.response.getString("resolution"))
    }

    @Test
    fun confirmPendingAction_cancel_callsHostAndReturnsCancelled() {
        val host = FakeToolHost()
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(
            LiveToolCall("1", "confirm_pending_action", JSONObject().put("action", "CANCEL").put("card_id", "c-9"))
        )
        assertEquals("c-9", host.lastCancelCardId)
        assertEquals("cancelled", res.toolResponse.response.getString("status"))
        assertEquals("Cancelled", res.toolResponse.response.getString("resolution"))
    }

    @Test
    fun clearConversation_all_clearsCardsAndTranscript() {
        val host = FakeToolHost()
        val executor = ZenithLiveToolExecutor(host)
        val res = executor.execute(LiveToolCall("1", "clear_conversation", JSONObject()))
        assertEquals("ALL", host.lastClearScope)
        assertEquals("cleared", res.toolResponse.response.getString("status"))
        assertEquals(3, res.toolResponse.response.getInt("cleared_cards"))
        assertEquals(6, res.toolResponse.response.getInt("cleared_messages"))
    }

    @Test
    fun getSmartBriefing_computesRealTotalsAlertsAndTip() {
        val host = FakeToolHost().apply {
            txList.add(TransactionEntity(id = 1, title = "Salary", amount = 20000.0, type = TransactionType.INCOME, category = "Salary & Income"))
            txList.add(TransactionEntity(id = 2, title = "Food", amount = 4500.0, type = TransactionType.EXPENSE, category = "Food & Dining"))
            budgetList.add(BudgetEntity(id = 1, categoryName = "Food & Dining", monthlyLimit = 5000.0))
        }
        val res = ZenithLiveToolExecutor(host).execute(LiveToolCall("1", "get_smart_briefing", JSONObject()))
        assertEquals(20000.0, res.toolResponse.response.getDouble("income"), 0.01)
        assertEquals(4500.0, res.toolResponse.response.getDouble("expense"), 0.01)
        assertEquals(1, res.toolResponse.response.getJSONArray("budgets_near_limit").length())
        assertTrue(res.emittedCard is LiveActionCard.MetricSummary)
        assertEquals("Daily Briefing", (res.emittedCard as LiveActionCard.MetricSummary).heading)
    }

    @Test
    fun filterAnalyticsOpenFeature_upiRecurringDuplicateAndFamilyMsg_workProperly() {
        val familyCtx = FinancialContext(
            mode = FinancialMode.FAMILY,
            isFamilyEnabled = true,
            activeFamilyId = "fam-1",
            activeFamily = FamilyInfo(id = "fam-1", name = "Home"),
            membershipRole = FamilyRole.ADMIN,
            familyMembershipStatus = FamilyMembershipStatus.ACTIVE
        )
        val host = FakeToolHost(financialContext = familyCtx, confirmThreshold = 2000.0).apply {
            txList.add(TransactionEntity(id = 1, title = "Coffee", amount = 120.0, type = TransactionType.EXPENSE, category = "Food & Dining"))
        }
        val exec = ZenithLiveToolExecutor(host)

        val filterRes = exec.execute(LiveToolCall("1", "filter_transactions", JSONObject().put("category", "Food & Dining").put("type", "EXPENSE")))
        assertEquals("filtered", filterRes.toolResponse.response.getString("status"))
        assertEquals("null|EXPENSE|Food & Dining|false", host.lastFilterArgs)

        val rangeRes = exec.execute(LiveToolCall("2", "set_analytics_range", JSONObject().put("range", "7_DAYS")))
        assertEquals("7_DAYS", host.lastAnalyticsRange)
        assertEquals("updated", rangeRes.toolResponse.response.getString("status"))

        val featRes = exec.execute(LiveToolCall("3", "open_app_feature", JSONObject().put("feature", "quick_voice")))
        assertEquals("quick_voice", host.lastOpenedFeature)
        assertEquals("opened", featRes.toolResponse.response.getString("status"))

        val upiList = exec.execute(LiveToolCall("4", "manage_pending_upi", JSONObject().put("action", "LIST")))
        assertEquals(1, upiList.toolResponse.response.getInt("count"))
        exec.execute(LiveToolCall("5", "manage_pending_upi", JSONObject().put("action", "LOG_LATEST")))
        assertEquals("LOG_LATEST", host.lastUpiAction)

        exec.execute(LiveToolCall("6", "manage_recurring_suggestions", JSONObject().put("action", "ACCEPT").put("title", "Spotify")))
        assertEquals("ACCEPT" to "Spotify", host.lastRecurringAction)

        val dupRes = exec.execute(LiveToolCall("7", "duplicate_transaction", JSONObject().put("match_query", "Coffee")))
        assertEquals("saved", dupRes.toolResponse.response.getString("status"))
        assertEquals(2, host.txList.size)

        val famMsg = exec.execute(LiveToolCall("8", "send_family_message", JSONObject().put("text", "Paid rent")))
        assertEquals("pending_confirmation", famMsg.toolResponse.response.getString("status"))
        assertEquals(PendingConfirmKind.SEND_FAMILY_MESSAGE, (famMsg.emittedCard as LiveActionCard.PendingConfirmation).kind)

        // Period label humanization check
        val catBreakdown = exec.execute(
            LiveToolCall("9", "get_category_breakdown", JSONObject().put("category", "Food & Dining").put("period", "this_month"))
        )
        val summaryCard = catBreakdown.emittedCard as LiveActionCard.MetricSummary
        assertEquals("Spent (This Month)", summaryCard.metrics.first().first)
    }

    @Test
    fun execute_containsUnexpectedHostException() {
        val host = FakeToolHost().apply { throwOnSync = true }
        val res = ZenithLiveToolExecutor(host).execute(
            LiveToolCall("e1", "run_app_action", JSONObject().put("action", "sync_now"))
        )
        assertTrue(res.toolResponse.response.getString("error").contains("boom sync"))
    }

    @Test
    fun dateFilteredTools_findOldRecordsBeyondRecentTenLimit() {
        val dec23 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 23, 20, 15, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dec15 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 15, 11, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nov12 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 12, 9, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dec28 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 28, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val host = FakeToolHost().apply {
            // 12 newer records pushing Dec 23 past the old limit=10 window
            for (i in 1..12) {
                txList.add(
                    TransactionEntity(
                        id = i.toLong(),
                        title = "Recent $i",
                        amount = 100.0,
                        type = TransactionType.EXPENSE,
                        category = "Food & Dining",
                        dateMillis = dec28 + i * 60_000L
                    )
                )
            }
            txList.add(TransactionEntity(id = 200, title = "Jeni Stores", amount = 1705.0, type = TransactionType.EXPENSE, category = "Shopping", note = "Bill #JS/24-25/031237", dateMillis = dec23))
            txList.add(TransactionEntity(id = 201, title = "Bonus Refund", amount = 300.0, type = TransactionType.INCOME, category = "Other", dateMillis = dec23 + 30_000L))
            txList.add(TransactionEntity(id = 202, title = "Fuel", amount = 500.0, type = TransactionType.EXPENSE, category = "Transportation", dateMillis = dec15))
            txList.add(TransactionEntity(id = 203, title = "Nov Rent", amount = 9000.0, type = TransactionType.EXPENSE, category = "Housing & Rent", dateMillis = nov12))
        }
        val exec = ZenithLiveToolExecutor(host)

        val exactSearch = exec.execute(LiveToolCall("d1", "search_transactions", JSONObject().put("date", "2026-12-23")))
        val sJson = exactSearch.toolResponse.response
        assertEquals(2, sJson.getInt("total_count"))
        assertEquals(1705.0, sJson.getDouble("expense_total"), 0.01)
        assertEquals(300.0, sJson.getDouble("income_total"), 0.01)
        val sCard = exactSearch.emittedCard as LiveActionCard.TransactionList
        assertEquals("Records • 23 Dec 2026", sCard.heading)
        assertTrue(sCard.items.any { it.title == "Jeni Stores" })

        val exactSummary = exec.execute(LiveToolCall("d2", "get_financial_summary", JSONObject().put("date", "23-12-2026")))
        assertEquals(1705.0, exactSummary.toolResponse.response.getDouble("expense"), 0.01)
        assertEquals(300.0, exactSummary.toolResponse.response.getDouble("income"), 0.01)
        assertEquals("23 Dec 2026", (exactSummary.emittedCard as LiveActionCard.MetricSummary).heading)

        val rangeSearch = exec.execute(
            LiveToolCall("d3", "search_transactions", JSONObject().put("start_date", "2026-12-10").put("end_date", "2026-12-24"))
        )
        assertEquals(3, rangeSearch.toolResponse.response.getInt("total_count"))

        val monthCat = exec.execute(LiveToolCall("d4", "get_category_breakdown", JSONObject().put("date", "2026-11")))
        assertEquals(9000.0, monthCat.toolResponse.response.getDouble("total_expense"), 0.01)
        assertEquals("Nov 2026", (monthCat.emittedCard as LiveActionCard.CategoryChart).periodLabel)
    }
}
