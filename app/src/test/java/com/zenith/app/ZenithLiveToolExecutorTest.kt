package com.zenith.app

import com.zenith.app.data.ai.live.LiveActionCard
import com.zenith.app.data.ai.live.LiveToolCall
import com.zenith.app.data.ai.live.PendingConfirmKind
import com.zenith.app.data.ai.live.ZenithLiveToolExecutor
import com.zenith.app.data.ai.live.ZenithLiveToolHost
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

        override fun markBillPaid(reminder: AutoPayReminderEntity) {}
        override fun deleteTransaction(tx: TransactionEntity) {
            deletedCount++
        }
        override fun undoDeleteTransaction(tx: TransactionEntity) {}
        override fun navigate(screen: String, filterCategory: String?, filterQuery: String?, filterType: TransactionType?) {
            lastNavScreen = screen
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
    fun searchTransactions_redactsPiiAndStripsTamilScript() {
        val host = FakeToolHost().apply {
            txList.add(
                TransactionEntity(
                    id = 1,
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
    }

    @Test
    fun logTransaction_respectsConfirmThreshold() {
        val host = FakeToolHost(confirmThreshold = 2000.0)
        val executor = ZenithLiveToolExecutor(host)

        // Below threshold -> saved immediately with Undo card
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

        // Above threshold -> pending confirmation card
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
        assertEquals(1, host.txList.size) // not inserted yet
        assertTrue((large.emittedCard as LiveActionCard.PendingConfirmation).kind == PendingConfirmKind.LOG_TRANSACTION)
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
}
