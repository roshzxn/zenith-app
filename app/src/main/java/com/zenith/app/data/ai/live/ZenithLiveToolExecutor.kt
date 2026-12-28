package com.zenith.app.data.ai.live

import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.NumberFormatStyle
import com.zenith.app.data.models.AutoPayReminderEntity
import com.zenith.app.data.models.BudgetEntity
import com.zenith.app.data.models.SavingsGoalEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.repository.FamilyTxAttribution
import com.zenith.app.domain.FinancialContext
import com.zenith.app.domain.FinancialMode
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure abstraction over Zenith's data & UI actions so ZenithLiveToolExecutor is 100% JVM unit-testable.
 */
interface ZenithLiveToolHost {
    val currencySymbol: String
    val financialContext: FinancialContext
    val allTransactions: List<TransactionEntity>
    val budgets: List<BudgetEntity>
    val savingsGoals: List<SavingsGoalEntity>
    val autoPayReminders: List<AutoPayReminderEntity>
    val txAttributionByServerId: Map<String, FamilyTxAttribution>
    val confirmThreshold: Double

    fun addTransaction(
        title: String,
        amount: Double,
        type: TransactionType,
        category: String,
        paymentMethod: String,
        note: String
    )

    fun saveBudget(categoryName: String, limit: Double, periodType: String)
    fun createSavingsGoal(title: String, targetAmount: Double)
    fun depositSavingsGoal(goal: SavingsGoalEntity, amount: Double)
    fun addBillReminder(
        title: String,
        amount: Double,
        category: String,
        dueDayOfMonth: Int,
        frequency: String,
        isAutoDebit: Boolean
    )
    fun markBillPaid(reminder: AutoPayReminderEntity)
    fun deleteTransaction(tx: TransactionEntity)
    fun undoDeleteTransaction(tx: TransactionEntity)
    fun navigate(
        screen: String,
        filterCategory: String? = null,
        filterQuery: String? = null,
        filterType: TransactionType? = null
    )
    fun setBalanceHidden(hidden: Boolean)
    fun switchMode(mode: FinancialMode): Boolean
}

data class ToolExecutionResult(
    val toolResponse: LiveToolResponse,
    val emittedCard: LiveActionCard? = null
)

class ZenithLiveToolExecutor(private val host: ZenithLiveToolHost) {

    fun execute(call: LiveToolCall): ToolExecutionResult {
        val (payload, card) = when (call.name) {
            "get_financial_summary" -> handleGetFinancialSummary(call.args)
            "get_category_breakdown" -> handleGetCategoryBreakdown(call.args)
            "search_transactions" -> handleSearchTransactions(call.args)
            "get_budgets_status" -> handleGetBudgetsStatus()
            "get_savings_goals" -> handleGetSavingsGoals()
            "get_upcoming_bills" -> handleGetUpcomingBills(call.args)
            "get_family_breakdown" -> handleGetFamilyBreakdown(call.args)
            "log_transaction" -> handleLogTransaction(call.args)
            "set_budget" -> handleSetBudget(call.args)
            "manage_savings_goal" -> handleManageSavingsGoal(call.args)
            "add_bill_reminder" -> handleAddBillReminder(call.args)
            "mark_bill_paid" -> handleMarkBillPaid(call.args)
            "undo_last_transaction" -> handleUndoLastTransaction()
            "navigate_app" -> handleNavigateApp(call.args)
            "set_balance_privacy" -> handleSetBalancePrivacy(call.args)
            "switch_ledger_mode" -> handleSwitchLedgerMode(call.args)
            else -> JSONObject().put("error", "Unknown tool: ${call.name}") to null
        }

        return ToolExecutionResult(
            toolResponse = LiveToolResponse(
                id = call.id,
                name = call.name,
                response = payload
            ),
            emittedCard = card
        )
    }

    private fun handleGetFinancialSummary(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val period = args.optString("period", "this_month").lowercase()
        val activeTxs = activeNonDeletedTransactions()
        val filtered = filterByPeriod(activeTxs, period)

        val totalIncome = filtered.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = filtered.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val netAll = activeTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount } -
            activeTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val sym = host.currencySymbol

        val json = JSONObject()
            .put("mode", host.financialContext.mode.name)
            .put("currency", sym)
            .put("period", period)
            .put("income", round2(totalIncome))
            .put("expense", round2(totalExpense))
            .put("net_for_period", round2(totalIncome - totalExpense))
            .put("overall_balance", round2(netAll))
            .put("transaction_count", filtered.size)

        val label = when (period) {
            "today" -> "Today's Summary"
            "week" -> "This Week"
            "last_month" -> "Last Month"
            "all" -> "All-Time Summary"
            else -> "This Month"
        }
        val card = LiveActionCard.MetricSummary(
            heading = label,
            metrics = listOf(
                "Balance" to "$sym${formatCompact(netAll)}",
                "Income" to "$sym${formatCompact(totalIncome)}",
                "Spent" to "$sym${formatCompact(totalExpense)}"
            )
        )
        return json to card
    }

    private fun handleGetCategoryBreakdown(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val period = args.optString("period", "this_month").lowercase()
        val targetCat = args.optString("category", "").trim()
        val expenses = filterByPeriod(activeNonDeletedTransactions(), period)
            .filter { it.type == TransactionType.EXPENSE }
        val grouped = expenses.groupBy { safeEnglish(it.category, "Other") }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }

        val sym = host.currencySymbol
        val json = JSONObject().put("period", period).put("currency", sym)

        if (targetCat.isNotBlank()) {
            val match = grouped.firstOrNull { it.first.equals(targetCat, ignoreCase = true) }
                ?: grouped.firstOrNull { it.first.contains(targetCat, ignoreCase = true) }
            val spent = match?.second ?: 0.0
            val catName = match?.first ?: safeEnglish(targetCat, "Other")
            val matchingBudget = host.budgets.firstOrNull {
                !it.isDeleted && it.categoryName.equals(catName, ignoreCase = true)
            }
            json.put("category", catName).put("spent", round2(spent))
            if (matchingBudget != null) {
                json.put("budget_limit", round2(matchingBudget.monthlyLimit))
                    .put("budget_remaining", round2((matchingBudget.monthlyLimit - spent).coerceAtLeast(0.0)))
                return json to LiveActionCard.BudgetStatus(
                    category = catName,
                    spent = spent,
                    limit = matchingBudget.monthlyLimit,
                    currencySymbol = sym
                )
            }
            return json to LiveActionCard.MetricSummary(
                heading = catName,
                metrics = listOf("Spent ($period)" to "$sym${formatCompact(spent)}")
            )
        }

        val categoriesArr = JSONArray()
        grouped.take(8).forEach { (cat, amt) ->
            categoriesArr.put(JSONObject().put("category", cat).put("amount", round2(amt)))
        }
        json.put("total_expense", round2(expenses.sumOf { it.amount }))
            .put("categories", categoriesArr)

        val metrics = grouped.take(3).map { (cat, amt) -> cat to "$sym${formatCompact(amt)}" }
        val card = if (metrics.isNotEmpty()) {
            LiveActionCard.MetricSummary(heading = "Top Categories", metrics = metrics)
        } else {
            null
        }
        return json to card
    }

    private fun handleSearchTransactions(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val query = args.optString("query", "").trim()
        val category = args.optString("category", "").trim()
        val typeStr = args.optString("type", "").trim().uppercase()
        val limit = args.optInt("limit", 5).coerceIn(1, 10)

        val matches = activeNonDeletedTransactions()
            .sortedByDescending { it.dateMillis }
            .filter { tx ->
                val okQuery = query.isBlank() || safeEnglish(tx.title).contains(query, ignoreCase = true)
                val okCat = category.isBlank() || safeEnglish(tx.category).contains(category, ignoreCase = true)
                val okType = typeStr.isBlank() || tx.type.name == typeStr
                okQuery && okCat && okType
            }
            .take(limit)

        val fmt = SimpleDateFormat("dd MMM", Locale.US)
        val arr = JSONArray()
        // Explicitly redact PII: omit upiId, upiTransactionId, receiptImageUri, and raw note
        matches.forEach { tx ->
            arr.put(
                JSONObject()
                    .put("title", safeEnglish(tx.title, "Entry"))
                    .put("amount", round2(tx.amount))
                    .put("type", tx.type.name)
                    .put("category", safeEnglish(tx.category, "Other"))
                    .put("payment_method", safeEnglish(tx.paymentMethod, "UPI"))
                    .put("date", fmt.format(Date(tx.dateMillis)))
            )
        }

        val json = JSONObject()
            .put("currency", host.currencySymbol)
            .put("count", matches.size)
            .put("transactions", arr)
        return json to null
    }

    private fun handleGetBudgetsStatus(): Pair<JSONObject, LiveActionCard?> {
        val activeBudgets = host.budgets.filter { !it.isDeleted }
        val monthExpenses = filterByPeriod(activeNonDeletedTransactions(), "this_month")
            .filter { it.type == TransactionType.EXPENSE }
        val sym = host.currencySymbol
        val arr = JSONArray()
        var firstCard: LiveActionCard.BudgetStatus? = null

        activeBudgets.forEach { b ->
            val spent = if (b.categoryName.equals("Overall", ignoreCase = true)) {
                monthExpenses.sumOf { it.amount }
            } else {
                monthExpenses.filter { it.category.equals(b.categoryName, ignoreCase = true) }.sumOf { it.amount }
            }
            val pct = if (b.monthlyLimit > 0) ((spent / b.monthlyLimit) * 100).roundToInt() else 0
            val cat = safeEnglish(b.categoryName, "Overall")
            arr.put(
                JSONObject()
                    .put("category", cat)
                    .put("limit", round2(b.monthlyLimit))
                    .put("spent", round2(spent))
                    .put("remaining", round2((b.monthlyLimit - spent).coerceAtLeast(0.0)))
                    .put("percent_used", pct)
            )
            if (firstCard == null) {
                firstCard = LiveActionCard.BudgetStatus(
                    category = cat,
                    spent = spent,
                    limit = b.monthlyLimit,
                    currencySymbol = sym
                )
            }
        }

        val json = JSONObject()
            .put("currency", sym)
            .put("count", activeBudgets.size)
            .put("budgets", arr)
        return json to firstCard
    }

    private fun handleGetSavingsGoals(): Pair<JSONObject, LiveActionCard?> {
        val goals = host.savingsGoals.filter { !it.isDeleted }
        val sym = host.currencySymbol
        val arr = JSONArray()
        var firstCard: LiveActionCard.GoalStatus? = null

        goals.forEach { g ->
            val pct = if (g.targetAmount > 0) ((g.currentAmount / g.targetAmount) * 100).roundToInt() else 0
            val cleanTitle = safeEnglish(g.title, "Savings Goal")
            arr.put(
                JSONObject()
                    .put("title", cleanTitle)
                    .put("current", round2(g.currentAmount))
                    .put("target", round2(g.targetAmount))
                    .put("percent_complete", pct)
            )
            if (firstCard == null) {
                firstCard = LiveActionCard.GoalStatus(
                    title = cleanTitle,
                    current = g.currentAmount,
                    target = g.targetAmount,
                    currencySymbol = sym
                )
            }
        }

        val json = JSONObject()
            .put("currency", sym)
            .put("count", goals.size)
            .put("goals", arr)
        return json to firstCard
    }

    private fun handleGetUpcomingBills(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val daysAhead = args.optInt("days_ahead", 14).coerceIn(1, 90)
        val now = System.currentTimeMillis()
        val cutoff = now + (daysAhead.toLong() * 24L * 3600L * 1000L)
        val fmt = SimpleDateFormat("dd MMM", Locale.US)
        val sym = host.currencySymbol

        val upcoming = host.autoPayReminders
            .filter { !it.isDeleted && !it.isPaused && it.nextDueDateMillis <= cutoff }
            .sortedBy { it.nextDueDateMillis }

        val arr = JSONArray()
        val cardItems = mutableListOf<String>()
        upcoming.forEach { r ->
            val cleanTitle = safeEnglish(r.title, "Bill")
            val dueStr = fmt.format(Date(r.nextDueDateMillis))
            arr.put(
                JSONObject()
                    .put("title", cleanTitle)
                    .put("amount", round2(r.amount))
                    .put("due_date", dueStr)
                    .put("frequency", r.frequency)
                    .put("is_auto_debit", r.isAutoDebit)
            )
            if (cardItems.size < 4) {
                cardItems.add("$cleanTitle - $sym${formatCompact(r.amount)} (due $dueStr)")
            }
        }

        val json = JSONObject()
            .put("currency", sym)
            .put("days_ahead", daysAhead)
            .put("count", upcoming.size)
            .put("bills", arr)
        val card = if (cardItems.isNotEmpty()) {
            LiveActionCard.BillsList(heading = "Upcoming Bills", items = cardItems)
        } else null
        return json to card
    }

    private fun handleGetFamilyBreakdown(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        if (!host.financialContext.isFamilyModeActive) {
            return JSONObject().put("error", "Family mode is not active.") to null
        }
        val period = args.optString("period", "this_month").lowercase()
        val expenses = filterByPeriod(activeNonDeletedTransactions(), period)
            .filter { it.type == TransactionType.EXPENSE }

        val byMember = mutableMapOf<String, Double>()
        expenses.forEach { tx ->
            val attr = tx.serverId?.let { host.txAttributionByServerId[it] }
            val memberName = safeEnglish(attr?.paidByName ?: attr?.createdByName ?: "Member", "Member")
            byMember[memberName] = (byMember[memberName] ?: 0.0) + tx.amount
        }

        val sorted = byMember.toList().sortedByDescending { it.second }
        val sym = host.currencySymbol
        val arr = JSONArray()
        sorted.forEach { (name, amt) ->
            arr.put(JSONObject().put("member", name).put("spent", round2(amt)))
        }
        val json = JSONObject()
            .put("family_name", safeEnglish(host.financialContext.activeFamily?.name ?: "Family", "Family"))
            .put("period", period)
            .put("currency", sym)
            .put("members", arr)

        val card = if (sorted.isNotEmpty()) {
            LiveActionCard.MetricSummary(
                heading = "Family Spending",
                metrics = sorted.take(3).map { (name, amt) -> name to "$sym${formatCompact(amt)}" }
            )
        } else null
        return json to card
    }

    private fun handleLogTransaction(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val rawTitle = args.optString("title", "Voice Entry")
        val title = safeEnglish(rawTitle, "Voice Entry")
        val amount = args.optDouble("amount", 0.0)
        if (!amount.isFinite() || amount <= 0.0) {
            return JSONObject().put("error", "Amount must be greater than zero.") to null
        }
        val typeStr = args.optString("type", "EXPENSE").uppercase()
        val type = if (typeStr == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE
        val defaultCat = if (type == TransactionType.INCOME) "Salary & Income" else "Food & Dining"
        val category = safeEnglish(args.optString("category", defaultCat), defaultCat)
        val paymentMethod = safeEnglish(args.optString("payment_method", "UPI"), "UPI")
        val note = safeEnglish(args.optString("note", "Logged via Zenith Live"), "Logged via Zenith Live")
        val sym = host.currencySymbol

        val needsConfirm = host.confirmThreshold >= 0.0 && amount > host.confirmThreshold
        if (needsConfirm) {
            val payload = JSONObject()
                .put("title", title)
                .put("amount", round2(amount))
                .put("type", type.name)
                .put("category", category)
                .put("payment_method", paymentMethod)
                .put("note", note)
                .toString()
            val card = LiveActionCard.PendingConfirmation(
                kind = PendingConfirmKind.LOG_TRANSACTION,
                title = "Confirm ${type.name.lowercase().replaceFirstChar { it.uppercase() }}",
                subtitle = "$title • $sym${formatCompact(amount)} • $category ($paymentMethod)",
                confirmLabel = "Save",
                payloadJson = payload
            )
            return JSONObject()
                .put("status", "pending_confirmation")
                .put("title", title)
                .put("amount", round2(amount))
                .put("reason", "Amount exceeds confirmation threshold of $sym${formatCompact(host.confirmThreshold)}. Ask user to confirm on screen.") to card
        }

        host.addTransaction(title, amount, type, category, paymentMethod, note)
        val card = LiveActionCard.LoggedTransaction(
            title = title,
            amount = amount,
            typeName = type.name,
            category = category,
            paymentMethod = paymentMethod,
            currencySymbol = sym
        )
        return JSONObject()
            .put("status", "saved")
            .put("title", title)
            .put("amount", round2(amount))
            .put("type", type.name)
            .put("category", category)
            .put("payment_method", paymentMethod) to card
    }

    private fun handleSetBudget(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val ctx = host.financialContext
        if (ctx.isFamilyModeActive && ctx.membershipRole?.canAdmin() != true) {
            return JSONObject().put("error", "Only family owners or admins can update family budgets.") to null
        }
        val category = safeEnglish(args.optString("category", "Overall"), "Overall")
        val limit = args.optDouble("limit", 0.0)
        if (!limit.isFinite() || limit <= 0.0) {
            return JSONObject().put("error", "Budget limit must be greater than zero.") to null
        }
        val periodType = args.optString("period_type", "MONTHLY").uppercase()
        host.saveBudget(category, limit, periodType)

        val monthSpent = filterByPeriod(activeNonDeletedTransactions(), "this_month")
            .filter { it.type == TransactionType.EXPENSE }
            .let { list ->
                if (category.equals("Overall", ignoreCase = true)) list.sumOf { it.amount }
                else list.filter { it.category.equals(category, ignoreCase = true) }.sumOf { it.amount }
            }

        val card = LiveActionCard.BudgetStatus(
            category = category,
            spent = monthSpent,
            limit = limit,
            currencySymbol = host.currencySymbol
        )
        return JSONObject()
            .put("status", "updated")
            .put("category", category)
            .put("limit", round2(limit))
            .put("period_type", periodType) to card
    }

    private fun handleManageSavingsGoal(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val action = args.optString("action", "CREATE").uppercase()
        val title = safeEnglish(args.optString("title", "Savings Goal"), "Savings Goal")
        val amount = args.optDouble("amount", 0.0)
        if (!amount.isFinite() || amount <= 0.0) {
            return JSONObject().put("error", "Amount must be greater than zero.") to null
        }
        val sym = host.currencySymbol

        if (action == "DEPOSIT") {
            val match = host.savingsGoals.firstOrNull { !it.isDeleted && it.title.equals(title, ignoreCase = true) }
                ?: host.savingsGoals.firstOrNull { !it.isDeleted && it.title.contains(title, ignoreCase = true) }
                ?: return JSONObject().put("error", "No matching savings goal found for \"$title\".") to null
            host.depositSavingsGoal(match, amount)
            val newCurrent = match.currentAmount + amount
            return JSONObject()
                .put("status", "deposited")
                .put("title", safeEnglish(match.title, title))
                .put("deposited", round2(amount))
                .put("new_current", round2(newCurrent))
                .put("target", round2(match.targetAmount)) to LiveActionCard.GoalStatus(
                title = safeEnglish(match.title, title),
                current = newCurrent,
                target = match.targetAmount,
                currencySymbol = sym
            )
        }

        host.createSavingsGoal(title, amount)
        return JSONObject()
            .put("status", "created")
            .put("title", title)
            .put("target", round2(amount)) to LiveActionCard.GoalStatus(
            title = title,
            current = 0.0,
            target = amount,
            currencySymbol = sym
        )
    }

    private fun handleAddBillReminder(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val title = safeEnglish(args.optString("title", "Bill Reminder"), "Bill Reminder")
        val amount = args.optDouble("amount", 0.0)
        if (!amount.isFinite() || amount <= 0.0) {
            return JSONObject().put("error", "Bill amount must be greater than zero.") to null
        }
        val category = safeEnglish(args.optString("category", "Bills & Utilities"), "Bills & Utilities")
        val dueDay = args.optInt("due_day", 1).coerceIn(1, 31)
        val frequency = args.optString("frequency", "MONTHLY").uppercase()
        val isAutoDebit = args.optBoolean("is_auto_debit", true)

        host.addBillReminder(title, amount, category, dueDay, frequency, isAutoDebit)
        val card = LiveActionCard.BillsList(
            heading = "Reminder Added",
            items = listOf("$title - ${host.currencySymbol}${formatCompact(amount)} on day $dueDay ($frequency)")
        )
        return JSONObject()
            .put("status", "created")
            .put("title", title)
            .put("amount", round2(amount))
            .put("due_day", dueDay)
            .put("frequency", frequency) to card
    }

    private fun handleMarkBillPaid(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val titleQuery = args.optString("reminder_title", "").trim()
        val match = host.autoPayReminders.firstOrNull { !it.isDeleted && it.title.equals(titleQuery, ignoreCase = true) }
            ?: host.autoPayReminders.firstOrNull { !it.isDeleted && it.title.contains(titleQuery, ignoreCase = true) }
            ?: return JSONObject().put("error", "No bill reminder found matching \"$titleQuery\".") to null

        val cleanTitle = safeEnglish(match.title, "Bill")
        val payload = JSONObject().put("reminder_id", match.id).put("title", cleanTitle).toString()
        val card = LiveActionCard.PendingConfirmation(
            kind = PendingConfirmKind.MARK_BILL_PAID,
            title = "Mark Bill Paid?",
            subtitle = "$cleanTitle • ${host.currencySymbol}${formatCompact(match.amount)}",
            confirmLabel = "Mark Paid",
            payloadJson = payload
        )
        return JSONObject()
            .put("status", "pending_confirmation")
            .put("title", cleanTitle)
            .put("amount", round2(match.amount))
            .put("reason", "Ask the user to confirm marking this bill as paid on screen.") to card
    }

    private fun handleUndoLastTransaction(): Pair<JSONObject, LiveActionCard?> {
        val latest = activeNonDeletedTransactions().maxByOrNull { it.dateMillis }
            ?: return JSONObject().put("error", "There are no recent transactions to undo.") to null

        val cleanTitle = safeEnglish(latest.title, "Transaction")
        val payload = JSONObject().put("tx_id", latest.id).put("title", cleanTitle).toString()
        val card = LiveActionCard.PendingConfirmation(
            kind = PendingConfirmKind.UNDO_TRANSACTION,
            title = "Undo Last Transaction?",
            subtitle = "$cleanTitle • ${host.currencySymbol}${formatCompact(latest.amount)} (${safeEnglish(latest.category, "Other")})",
            confirmLabel = "Delete",
            payloadJson = payload
        )
        return JSONObject()
            .put("status", "pending_confirmation")
            .put("title", cleanTitle)
            .put("amount", round2(latest.amount))
            .put("reason", "Always require user confirmation on screen before deleting a transaction.") to card
    }

    private fun handleNavigateApp(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val screen = args.optString("screen", "home").lowercase()
        val filterCategory = args.optString("filter_category", "").trim().takeIf { it.isNotBlank() }
        val filterQuery = args.optString("filter_query", "").trim().takeIf { it.isNotBlank() }
        val filterType = args.optString("filter_type", "").trim().uppercase().let {
            when (it) {
                "EXPENSE" -> TransactionType.EXPENSE
                "INCOME" -> TransactionType.INCOME
                else -> null
            }
        }
        host.navigate(screen, filterCategory, filterQuery, filterType)
        val label = "Opened ${screen.replace('_', ' ').replaceFirstChar { it.uppercase() }}"
        return JSONObject().put("status", "navigated").put("screen", screen) to LiveActionCard.NavigationNotice(label = label)
    }

    private fun handleSetBalancePrivacy(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val hidden = args.optBoolean("hidden", true)
        host.setBalanceHidden(hidden)
        val label = if (hidden) "Balances hidden" else "Balances visible"
        return JSONObject().put("status", "updated").put("hidden", hidden) to LiveActionCard.NavigationNotice(label = label)
    }

    private fun handleSwitchLedgerMode(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val modeStr = args.optString("mode", "PERSONAL").uppercase()
        val target = if (modeStr == "FAMILY") FinancialMode.FAMILY else FinancialMode.PERSONAL
        val ok = host.switchMode(target)
        return if (ok) {
            JSONObject().put("status", "switched").put("mode", target.name) to
                LiveActionCard.NavigationNotice(label = "Switched to ${target.name.lowercase().replaceFirstChar { it.uppercase() }} mode")
        } else {
            JSONObject().put("error", "Family Vault is not enabled or no active family is linked.") to null
        }
    }

    private fun activeNonDeletedTransactions(): List<TransactionEntity> =
        host.allTransactions.filter { !it.isDeleted }

    private fun filterByPeriod(txs: List<TransactionEntity>, period: String): List<TransactionEntity> {
        if (period == "all") return txs
        val cal = Calendar.getInstance()
        return when (period) {
            "today" -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                txs.filter { it.dateMillis >= start }
            }
            "week" -> {
                cal.add(Calendar.DAY_OF_YEAR, -6)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                txs.filter { it.dateMillis >= start }
            }
            "last_month" -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val end = cal.timeInMillis
                cal.add(Calendar.MONTH, -1)
                val start = cal.timeInMillis
                txs.filter { it.dateMillis in start until end }
            }
            else -> { // this_month
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                txs.filter { it.dateMillis >= start }
            }
        }
    }

    private fun safeEnglish(raw: String, fallback: String = ""): String =
        GeminiAiService.sanitizeToEnglishText(raw, fallback)

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0

    private fun formatCompact(v: Double): String {
        val decimals = if (v % 1.0 == 0.0) 0 else 2
        val style = if (host.currencySymbol == "₹") NumberFormatStyle.INDIAN else NumberFormatStyle.INTERNATIONAL
        return AmountFormatter.formatNumber(v, decimalPlaces = decimals, style = style)
    }
}
