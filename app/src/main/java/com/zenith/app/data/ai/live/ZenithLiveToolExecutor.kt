package com.zenith.app.data.ai.live

import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.models.AutoPayReminderEntity
import com.zenith.app.data.models.BudgetEntity
import com.zenith.app.data.models.SavingsGoalEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.repository.FamilyTxAttribution
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.NumberFormatStyle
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
 * Pure abstraction over Zenith's data, settings & UI actions so ZenithLiveToolExecutor is 100% JVM unit-testable.
 * Default implementations keep existing unit-test fakes concise and backward-compatible.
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

    // --- Full-App Control Extensions (with safe defaults) ---
    fun updateTransaction(updated: TransactionEntity) {}
    fun deleteBudget(budget: BudgetEntity) {}
    fun updateSavingsGoalTarget(goal: SavingsGoalEntity, newTarget: Double) {}
    fun deleteSavingsGoal(goal: SavingsGoalEntity) {}
    fun togglePauseBill(reminder: AutoPayReminderEntity, paused: Boolean) {}
    fun deleteBill(reminder: AutoPayReminderEntity) {}
    fun createCategory(name: String, colorHex: String) {}
    fun getSettingsSnapshot(): Map<String, String> = emptyMap()
    /**
     * Applies a setting change and returns Triple(humanLabel, oldDisplayValue, newDisplayValue)
     * plus raw old value in a Pair? or null if unsupported/rejected.
     */
    fun applySetting(key: String, rawValue: String): SettingChangeOutcome? = null
    fun manageHomeWidget(action: String, widgetName: String?): String? = null
    fun runAppAction(action: String): String? = null
    fun onNavigateRedirect() {}
    fun onRequestEndSession(closeApp: Boolean, reason: String) {}
    fun onConfirmPendingAction(cardId: String?): PendingConfirmOutcome? = null
    fun onCancelPendingAction(cardId: String?): PendingConfirmOutcome? = null
    fun onClearConversation(scope: String): ClearConversationOutcome? = null
    fun getPendingUpiSummary(): List<String> = emptyList()
    fun managePendingUpi(action: String): String? = null
    fun getRecurringSuggestionsSummary(): List<String> = emptyList()
    fun manageRecurringSuggestion(action: String, title: String?): String? = null
    fun applyActivityFilters(query: String?, type: TransactionType?, category: String?, clear: Boolean) {}
    fun setAnalyticsRange(range: String) {}
    fun openAppFeature(feature: String): String? = null
    fun sendFamilyMessage(text: String) {}
    val budgetAlertThresholdPct: Int get() = 80
}

data class PendingConfirmOutcome(
    val cardId: String,
    val title: String,
    val resolution: String
)

data class ClearConversationOutcome(
    val clearedCards: Int,
    val clearedMessages: Int
)

data class SettingChangeOutcome(
    val label: String,
    val oldDisplayValue: String,
    val newDisplayValue: String,
    val rawOldValue: String
)

data class ToolExecutionResult(
    val toolResponse: LiveToolResponse,
    val emittedCard: LiveActionCard? = null
)

class ZenithLiveToolExecutor(private val host: ZenithLiveToolHost) {

    fun execute(call: LiveToolCall): ToolExecutionResult {
        val (payload, card) = try {
            when (call.name) {
                "get_financial_summary" -> handleGetFinancialSummary(call.args)
                "get_category_breakdown" -> handleGetCategoryBreakdown(call.args)
                "search_transactions" -> handleSearchTransactions(call.args)
                "get_budgets_status" -> handleGetBudgetsStatus()
                "get_savings_goals" -> handleGetSavingsGoals()
                "get_upcoming_bills" -> handleGetUpcomingBills(call.args)
                "get_family_breakdown" -> handleGetFamilyBreakdown(call.args)
                "get_smart_briefing" -> handleGetSmartBriefing()
                "filter_transactions" -> handleFilterTransactions(call.args)
                "set_analytics_range" -> handleSetAnalyticsRange(call.args)
                "open_app_feature" -> handleOpenAppFeature(call.args)
                "manage_pending_upi" -> handleManagePendingUpi(call.args)
                "manage_recurring_suggestions" -> handleManageRecurringSuggestions(call.args)
                "duplicate_transaction" -> handleDuplicateTransaction(call.args)
                "send_family_message" -> handleSendFamilyMessage(call.args)
                "log_transaction" -> handleLogTransaction(call.args)
                "edit_transaction" -> handleEditTransaction(call.args)
                "delete_transaction" -> handleDeleteTransaction(call.args)
                "set_budget" -> handleSetBudget(call.args)
                "manage_savings_goal" -> handleManageSavingsGoal(call.args)
                "add_bill_reminder" -> handleAddBillReminder(call.args)
                "update_bill_reminder" -> handleUpdateBillReminder(call.args)
                "mark_bill_paid" -> handleMarkBillPaid(call.args)
                "manage_category" -> handleManageCategory(call.args)
                "get_app_settings" -> handleGetAppSettings()
                "update_app_setting" -> handleUpdateAppSetting(call.args)
                "manage_home_widgets" -> handleManageHomeWidgets(call.args)
                "undo_last_transaction" -> handleUndoLastTransaction()
                "navigate_app" -> handleNavigateApp(call.args)
                "run_app_action" -> handleRunAppAction(call.args)
                "set_balance_privacy" -> handleSetBalancePrivacy(call.args)
                "switch_ledger_mode" -> handleSwitchLedgerMode(call.args)
                "confirm_pending_action" -> handleConfirmPendingAction(call.args)
                "clear_conversation" -> handleClearConversation(call.args)
                "end_voice_session" -> handleEndVoiceSession(call.args)
                else -> JSONObject().put("error", "Unknown tool: ${call.name}") to null
            }
        } catch (e: Exception) {
            JSONObject().put("error", e.message ?: "Unexpected error executing ${call.name}.") to null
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

    private fun handleConfirmPendingAction(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val action = args.optString("action", "CONFIRM").uppercase(Locale.US)
        val cardId = args.optString("card_id", "").takeIf { it.isNotBlank() }
        val outcome = if (action == "CANCEL") {
            host.onCancelPendingAction(cardId)
        } else {
            host.onConfirmPendingAction(cardId)
        } ?: return JSONObject().put("error", "No pending confirmation card on screen.") to null

        return JSONObject()
            .put("status", if (action == "CANCEL") "cancelled" else outcome.resolution.lowercase(Locale.US))
            .put("card_id", outcome.cardId)
            .put("title", outcome.title)
            .put("resolution", outcome.resolution) to null
    }

    private fun handleClearConversation(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val rawScope = args.optString("scope", "ALL").uppercase(Locale.US)
        val scope = when (rawScope) {
            "CARDS_ONLY", "CHAT_ONLY", "ALL" -> rawScope
            else -> "ALL"
        }
        val outcome = host.onClearConversation(scope)
            ?: ClearConversationOutcome(clearedCards = 0, clearedMessages = 0)
        return JSONObject()
            .put("status", "cleared")
            .put("scope", scope)
            .put("cleared_cards", outcome.clearedCards)
            .put("cleared_messages", outcome.clearedMessages) to null
    }

    private fun handleGetSmartBriefing(): Pair<JSONObject, LiveActionCard?> {
        val sym = host.currencySymbol
        val monthTxs = filterByPeriod(activeNonDeletedTransactions(), "this_month")
        val inc = monthTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val exp = monthTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val net = inc - exp
        val savingsPct = if (inc > 0.0) (((inc - exp) / inc) * 100.0).roundToInt().coerceIn(-999, 100) else 0
        val topCatPair = monthTxs
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.category }
            .maxByOrNull { it.value.sumOf { t -> t.amount } }
            ?.let { it.key to it.value.sumOf { t -> t.amount } }

        val threshold = host.budgetAlertThresholdPct
        val nearLimitBudgets = host.budgets.filter { !it.isDeleted }.mapNotNull { b ->
            val spent = monthTxs.filter { it.type == TransactionType.EXPENSE && it.category.equals(b.categoryName, true) }
                .sumOf { it.amount }
            val pct = if (b.monthlyLimit > 0.0) ((spent / b.monthlyLimit) * 100.0).roundToInt() else 0
            if (pct >= threshold) "${b.categoryName} ($pct%)" else null
        }

        val now = System.currentTimeMillis()
        val threeDays = now + 3L * 86_400_000L
        val dueSoon = host.autoPayReminders.filter { !it.isDeleted && !it.isPaused && it.nextDueDateMillis in now..threeDays }
        val pendingUpi = host.getPendingUpiSummary()

        val tip = when {
            nearLimitBudgets.isNotEmpty() -> "Slow down on ${nearLimitBudgets.first()} to stay under cap."
            dueSoon.isNotEmpty() -> "${dueSoon.first().title} ($sym${formatCompact(dueSoon.first().amount)}) is due within 3 days."
            pendingUpi.isNotEmpty() -> "You have ${pendingUpi.size} pending UPI ${if (pendingUpi.size == 1) "alert" else "alerts"} to review."
            inc > 0.0 && savingsPct >= 25 -> "Great pace — you're saving $savingsPct% of income this month."
            topCatPair != null -> "${topCatPair.first} is your top spend at $sym${formatCompact(topCatPair.second)} this month."
            else -> "Log today's expenses to unlock personalized savings coaching."
        }

        val metrics = buildList {
            add("Net This Month" to "${if (net >= 0) "+" else "-"}$sym${formatCompact(kotlin.math.abs(net))}")
            add("Income" to "+$sym${formatCompact(inc)}")
            add("Spent" to "-$sym${formatCompact(exp)}")
            if (inc > 0.0) add("Saved" to "$savingsPct%")
            topCatPair?.let { add("Top Spend" to "${it.first} ($sym${formatCompact(it.second)})") }
            if (nearLimitBudgets.isNotEmpty()) add("Budget Alert" to nearLimitBudgets.joinToString(", "))
            if (dueSoon.isNotEmpty()) add("Due in 3d" to "${dueSoon.size} ${if (dueSoon.size == 1) "bill" else "bills"}")
        }
        val json = JSONObject()
            .put("currency", sym)
            .put("income", round2(inc))
            .put("expense", round2(exp))
            .put("net", round2(net))
            .put("savings_rate_pct", savingsPct)
            .put("top_category", topCatPair?.first ?: "None")
            .put("budgets_near_limit", JSONArray(nearLimitBudgets))
            .put("bills_due_3d", dueSoon.size)
            .put("pending_upi_count", pendingUpi.size)
            .put("coaching_tip", tip)
        return json to LiveActionCard.MetricSummary(heading = "Daily Briefing", metrics = metrics.take(6))
    }

    private fun handleFilterTransactions(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val clear = args.optBoolean("clear", false)
        val query = args.optString("query", "").takeIf { it.isNotBlank() }
        val category = args.optString("category", "").takeIf { it.isNotBlank() }
        val type = when (args.optString("type", "").uppercase(Locale.US)) {
            "EXPENSE" -> TransactionType.EXPENSE
            "INCOME" -> TransactionType.INCOME
            else -> null
        }
        host.applyActivityFilters(query = query, type = type, category = category, clear = clear)
        host.navigate("activity", filterCategory = category, filterQuery = query, filterType = type)
        host.onNavigateRedirect()
        val label = buildList {
            if (clear) add("Reset filters")
            type?.let { add(it.name.lowercase(Locale.US).replaceFirstChar { c -> c.uppercase() }) }
            category?.let { add(it) }
            query?.let { add("\"$it\"") }
        }.joinToString(" • ").ifBlank { "Showing all entries" }
        return JSONObject().put("status", "filtered").put("summary", label) to
            LiveActionCard.QuickStatus(title = "Activity Filtered", subtitle = label, iconKind = "FILTER", accentKind = "CYAN")
    }

    private fun handleSetAnalyticsRange(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val raw = args.optString("range", "THIS_MONTH").uppercase(Locale.US)
        val valid = when (raw) {
            "7_DAYS", "30_DAYS", "THIS_MONTH", "THIS_YEAR", "ALL_TIME" -> raw
            else -> "THIS_MONTH"
        }
        host.setAnalyticsRange(valid)
        host.navigate("analytics")
        host.onNavigateRedirect()
        val human = humanizePeriodLabel(valid.lowercase(Locale.US))
        return JSONObject().put("status", "updated").put("range", valid) to
            LiveActionCard.QuickStatus(title = "Analytics Updated", subtitle = "Viewing $human", iconKind = "NAV", accentKind = "CYAN")
    }

    private fun handleOpenAppFeature(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val feature = args.optString("feature", "").lowercase(Locale.US)
        val res = host.openAppFeature(feature)
            ?: return JSONObject().put("error", "Unsupported feature: $feature") to null
        host.onNavigateRedirect()
        return JSONObject().put("status", "opened").put("feature", feature).put("summary", res) to
            LiveActionCard.QuickStatus(title = res, subtitle = "Ready on screen", iconKind = "NAV", accentKind = "GREEN")
    }

    private fun handleManagePendingUpi(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val action = args.optString("action", "LIST").uppercase(Locale.US)
        if (action == "LIST") {
            val items = host.getPendingUpiSummary()
            return JSONObject().put("count", items.size).put("items", JSONArray(items)) to
                LiveActionCard.QuickStatus(
                    title = if (items.isEmpty()) "No Pending UPI Alerts" else "${items.size} Pending UPI ${if (items.size == 1) "Alert" else "Alerts"}",
                    subtitle = items.firstOrNull() ?: "All caught up",
                    iconKind = "INFO",
                    accentKind = if (items.isEmpty()) "GREEN" else "AMBER"
                )
        }
        val msg = host.managePendingUpi(action)
            ?: return JSONObject().put("error", "No pending UPI alert available for $action.") to null
        return JSONObject().put("status", "done").put("summary", msg) to
            LiveActionCard.QuickStatus(title = msg, subtitle = "UPI Alerts", iconKind = "INFO", accentKind = "GREEN")
    }

    private fun handleManageRecurringSuggestions(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val action = args.optString("action", "LIST").uppercase(Locale.US)
        val title = args.optString("title", "").takeIf { it.isNotBlank() }
        if (action == "LIST") {
            val items = host.getRecurringSuggestionsSummary()
            return JSONObject().put("count", items.size).put("items", JSONArray(items)) to
                LiveActionCard.QuickStatus(
                    title = if (items.isEmpty()) "No Bill Suggestions" else "${items.size} Recurring ${if (items.size == 1) "Suggestion" else "Suggestions"}",
                    subtitle = items.firstOrNull() ?: "Nothing new detected",
                    iconKind = "INFO",
                    accentKind = "CYAN"
                )
        }
        val msg = host.manageRecurringSuggestion(action, title)
            ?: return JSONObject().put("error", "No matching recurring bill suggestion found.") to null
        return JSONObject().put("status", "done").put("summary", msg) to
            LiveActionCard.QuickStatus(title = msg, subtitle = "Recurring Bills", iconKind = "INFO", accentKind = "GREEN")
    }

    private fun handleDuplicateTransaction(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val query = args.optString("match_query", "").trim()
        val match = activeNonDeletedTransactions()
            .sortedByDescending { it.dateMillis }
            .firstOrNull {
                query.isBlank() || it.title.contains(query, true) || it.category.contains(query, true)
            } ?: return JSONObject().put("error", "No matching transaction found for \"$query\".") to null

        val cleanTitle = safeEnglish(match.title, "Entry")
        val cleanCat = safeEnglish(match.category, "Other")
        val cleanMethod = safeEnglish(match.paymentMethod, "UPI")
        val sym = host.currencySymbol
        val needsConfirm = host.confirmThreshold >= 0.0 && match.amount > host.confirmThreshold
        if (needsConfirm) {
            val payload = JSONObject()
                .put("title", cleanTitle)
                .put("amount", round2(match.amount))
                .put("type", match.type.name)
                .put("category", cleanCat)
                .put("payment_method", cleanMethod)
                .put("note", "Repeated via Zuppi Live")
                .toString()
            return JSONObject()
                .put("status", "pending_confirmation")
                .put("title", cleanTitle)
                .put("amount", round2(match.amount))
                .put("reason", "Ask user to tap Save or say 'confirm'. Do NOT call duplicate_transaction again.") to
                LiveActionCard.PendingConfirmation(
                    kind = PendingConfirmKind.LOG_TRANSACTION,
                    title = "Confirm Duplicate",
                    subtitle = "$cleanTitle • $sym${formatCompact(match.amount)} • $cleanCat ($cleanMethod)",
                    confirmLabel = "Save",
                    payloadJson = payload
                )
        }
        host.addTransaction(cleanTitle, match.amount, match.type, cleanCat, cleanMethod, "Repeated via Zuppi Live")
        return JSONObject().put("status", "saved").put("title", cleanTitle).put("amount", round2(match.amount)) to
            LiveActionCard.LoggedTransaction(
                title = cleanTitle,
                amount = match.amount,
                typeName = match.type.name,
                category = cleanCat,
                paymentMethod = cleanMethod,
                currencySymbol = sym
            )
    }

    private fun handleSendFamilyMessage(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        if (!host.financialContext.isFamilyModeActive) {
            return JSONObject().put("error", "Switch to Family mode first to send a Family Chat message.") to null
        }
        val text = args.optString("text", "").trim()
        if (text.isBlank()) return JSONObject().put("error", "Message text cannot be empty.") to null
        val payload = JSONObject().put("text", text).toString()
        return JSONObject()
            .put("status", "pending_confirmation")
            .put("text", text)
            .put("reason", "Ask user to tap Send or say 'confirm' to post in Family Chat.") to
            LiveActionCard.PendingConfirmation(
                kind = PendingConfirmKind.SEND_FAMILY_MESSAGE,
                title = "Send Family Message?",
                subtitle = "\"$text\"",
                confirmLabel = "Send",
                payloadJson = payload
            )
    }

    private fun humanizePeriodLabel(raw: String): String = when (raw.lowercase(Locale.US)) {
        "today" -> "Today"
        "week", "7_days", "last_7_days" -> "Last 7 Days"
        "30_days", "last_30_days" -> "Last 30 Days"
        "last_month" -> "Last Month"
        "this_year", "year" -> "This Year"
        "all", "all_time" -> "All Time"
        else -> "This Month"
    }

    private data class ResolvedDateRange(
        val startMillis: Long,
        val endMillis: Long,
        val displayLabel: String,
        val periodTag: String
    )

    private fun handleGetFinancialSummary(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val period = args.optString("period", "this_month").lowercase()
        val activeTxs = activeNonDeletedTransactions()
        val explicitRange = resolveDateRange(args)
        val filtered = if (explicitRange != null) {
            activeTxs.filter { it.dateMillis in explicitRange.startMillis..explicitRange.endMillis }
        } else {
            filterByPeriod(activeTxs, period)
        }

        val totalIncome = filtered.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = filtered.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val netAll = activeTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount } -
            activeTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val sym = host.currencySymbol

        val json = JSONObject()
            .put("mode", host.financialContext.mode.name)
            .put("currency", sym)
            .put("period", explicitRange?.periodTag ?: period)
            .put("income", round2(totalIncome))
            .put("expense", round2(totalExpense))
            .put("net_for_period", round2(totalIncome - totalExpense))
            .put("overall_balance", round2(netAll))
            .put("transaction_count", filtered.size)

        val label = explicitRange?.displayLabel ?: when (period) {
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
                "Income" to "+$sym${formatCompact(totalIncome)}",
                "Spent" to "-$sym${formatCompact(totalExpense)}"
            )
        )
        return json to card
    }

    private fun handleGetCategoryBreakdown(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val period = args.optString("period", "this_month").lowercase()
        val targetCat = args.optString("category", "").trim()
        val explicitRange = resolveDateRange(args)
        val expenses = if (explicitRange != null) {
            activeNonDeletedTransactions().filter { it.dateMillis in explicitRange.startMillis..explicitRange.endMillis }
        } else {
            filterByPeriod(activeNonDeletedTransactions(), period)
        }.filter { it.type == TransactionType.EXPENSE }
        val totalSpent = expenses.sumOf { it.amount }
        val grouped = expenses.groupBy { safeEnglish(it.category, "Other") }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }

        val sym = host.currencySymbol
        val json = JSONObject().put("period", explicitRange?.periodTag ?: period).put("currency", sym)

        if (targetCat.isNotBlank()) {
            val match = grouped.firstOrNull { it.first.equals(targetCat, ignoreCase = true) }
                ?: grouped.firstOrNull { it.first.contains(targetCat, ignoreCase = true) }
            val spent = match?.second ?: 0.0
            val catName = match?.first ?: safeEnglish(targetCat, "Other")
            val matchingBudget = if (explicitRange == null) {
                host.budgets.firstOrNull {
                    !it.isDeleted && it.categoryName.equals(catName, ignoreCase = true)
                }
            } else null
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
            val periodLabel = explicitRange?.displayLabel ?: humanizePeriodLabel(period)
            return json to LiveActionCard.MetricSummary(
                heading = catName,
                metrics = listOf("Spent ($periodLabel)" to "$sym${formatCompact(spent)}")
            )
        }

        val categoriesArr = JSONArray()
        val chartItems = mutableListOf<ChartBarItem>()
        grouped.take(8).forEachIndexed { idx, (cat, amt) ->
            val pct = if (totalSpent > 0.0) ((amt / totalSpent) * 100.0).roundToInt() else 0
            categoriesArr.put(JSONObject().put("category", cat).put("amount", round2(amt)).put("percent", pct))
            if (idx < 5) {
                chartItems.add(ChartBarItem(label = cat, amount = amt, percent = pct, colorIndex = idx))
            }
        }
        json.put("total_expense", round2(totalSpent))
            .put("categories", categoriesArr)

        val periodLabel = explicitRange?.displayLabel ?: when (period) {
            "today" -> "Today"
            "week" -> "This Week"
            "last_month" -> "Last Month"
            "all" -> "All Time"
            else -> "This Month"
        }
        val card = if (chartItems.isNotEmpty()) {
            LiveActionCard.CategoryChart(
                heading = "Spending Breakdown",
                periodLabel = periodLabel,
                items = chartItems,
                totalAmount = totalSpent,
                currencySymbol = sym
            )
        } else {
            null
        }
        return json to card
    }

    private fun handleSearchTransactions(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val query = args.optString("query", "").trim()
        val category = args.optString("category", "").trim()
        val typeStr = args.optString("type", "").trim().uppercase()
        val limit = args.optInt("limit", 8).coerceIn(1, 20)
        val explicitRange = resolveDateRange(args)

        val allMatches = activeNonDeletedTransactions()
            .sortedByDescending { it.dateMillis }
            .filter { tx ->
                val okDate = explicitRange == null || tx.dateMillis in explicitRange.startMillis..explicitRange.endMillis
                val okQuery = query.isBlank() ||
                    safeEnglish(tx.title).contains(query, ignoreCase = true) ||
                    safeEnglish(tx.category).contains(query, ignoreCase = true) ||
                    safeEnglish(tx.note).contains(query, ignoreCase = true)
                val okCat = category.isBlank() || safeEnglish(tx.category).contains(category, ignoreCase = true)
                val okType = typeStr.isBlank() || tx.type.name == typeStr
                okDate && okQuery && okCat && okType
            }

        val matches = allMatches.take(limit)
        val incomeTotal = allMatches.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val expenseTotal = allMatches.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }

        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val fmtThisYear = SimpleDateFormat("dd MMM", Locale.US)
        val fmtOtherYear = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val calTmp = Calendar.getInstance()
        val arr = JSONArray()
        val previewItems = mutableListOf<TransactionPreviewItem>()
        // Explicitly redact PII: omit upiId, upiTransactionId, receiptImageUri, and raw note
        matches.forEach { tx ->
            val cleanTitle = safeEnglish(UpiTransactionIntelligence.cleanMerchantDisplayName(tx.title, tx.upiId), "Entry")
            val cleanCategory = safeEnglish(tx.category, "Other")
            val cleanMethod = safeEnglish(tx.paymentMethod, "UPI")
            calTmp.timeInMillis = tx.dateMillis
            val dateLabel = if (calTmp.get(Calendar.YEAR) == currentYear) {
                fmtThisYear.format(Date(tx.dateMillis))
            } else {
                fmtOtherYear.format(Date(tx.dateMillis))
            }
            arr.put(
                JSONObject()
                    .put("title", cleanTitle)
                    .put("amount", round2(tx.amount))
                    .put("type", tx.type.name)
                    .put("category", cleanCategory)
                    .put("payment_method", cleanMethod)
                    .put("date", dateLabel)
            )
            previewItems.add(
                TransactionPreviewItem(
                    txId = tx.id,
                    title = cleanTitle,
                    category = cleanCategory,
                    paymentMethod = cleanMethod,
                    dateLabel = dateLabel,
                    amount = tx.amount,
                    isIncome = tx.type == TransactionType.INCOME,
                    currencySymbol = host.currencySymbol
                )
            )
        }

        val json = JSONObject()
            .put("currency", host.currencySymbol)
            .put("count", matches.size)
            .put("total_count", allMatches.size)
            .put("income_total", round2(incomeTotal))
            .put("expense_total", round2(expenseTotal))
            .put("net_total", round2(incomeTotal - expenseTotal))
            .apply {
                explicitRange?.let { put("date_range", it.displayLabel) }
            }
            .put("transactions", arr)

        val heading = when {
            explicitRange != null && query.isNotBlank() -> "${safeEnglish(query, query)} • ${explicitRange.displayLabel}"
            explicitRange != null -> "Records • ${explicitRange.displayLabel}"
            query.isNotBlank() -> "Results for \"${safeEnglish(query, query)}\""
            category.isNotBlank() -> safeEnglish(category, "Transactions")
            else -> "Recent Transactions"
        }
        val card = if (previewItems.isNotEmpty()) {
            LiveActionCard.TransactionList(heading = heading, items = previewItems)
        } else {
            LiveActionCard.QuickStatus(
                title = if (explicitRange != null) "No records on ${explicitRange.displayLabel}" else "No matching entries",
                subtitle = "Try another date, keyword, or category",
                iconKind = "FILTER",
                accentKind = "INDIGO"
            )
        }
        return json to card
    }

    private fun handleGetBudgetsStatus(): Pair<JSONObject, LiveActionCard?> {
        val activeBudgets = host.budgets.filter { !it.isDeleted }
        val monthExpenses = filterByPeriod(activeNonDeletedTransactions(), "this_month")
            .filter { it.type == TransactionType.EXPENSE }
        val sym = host.currencySymbol
        val arr = JSONArray()
        val items = mutableListOf<LiveActionCard.BudgetStatus>()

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
            items.add(
                LiveActionCard.BudgetStatus(
                    category = cat,
                    spent = spent,
                    limit = b.monthlyLimit,
                    currencySymbol = sym
                )
            )
        }

        val overall = items.firstOrNull { it.category.equals("Overall", ignoreCase = true) }
        val totalLimit = overall?.limit ?: items.sumOf { it.limit }
        val totalSpent = overall?.spent ?: items.sumOf { it.spent }

        val json = JSONObject()
            .put("currency", sym)
            .put("count", activeBudgets.size)
            .put("total_limit", round2(totalLimit))
            .put("total_spent", round2(totalSpent))
            .put("budgets", arr)

        val card = if (items.isNotEmpty()) {
            LiveActionCard.BudgetsOverview(
                heading = "Budgets Overview",
                totalSpent = totalSpent,
                totalLimit = totalLimit,
                currencySymbol = sym,
                items = items.take(4)
            )
        } else {
            LiveActionCard.QuickStatus(
                title = "No active budgets",
                subtitle = "Say \"Set food budget to 5000\" to create one",
                iconKind = "DONE",
                accentKind = "INDIGO"
            )
        }
        return json to card
    }

    private fun handleGetSavingsGoals(): Pair<JSONObject, LiveActionCard?> {
        val goals = host.savingsGoals.filter { !it.isDeleted }
        val sym = host.currencySymbol
        val arr = JSONArray()
        val items = mutableListOf<LiveActionCard.GoalStatus>()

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
            items.add(
                LiveActionCard.GoalStatus(
                    title = cleanTitle,
                    current = g.currentAmount,
                    target = g.targetAmount,
                    currencySymbol = sym
                )
            )
        }

        val json = JSONObject()
            .put("currency", sym)
            .put("count", goals.size)
            .put("goals", arr)
        val card = if (items.isNotEmpty()) {
            LiveActionCard.GoalsOverview(heading = "Savings Goals", items = items.take(4))
        } else null
        return json to card
    }

    private fun handleGetUpcomingBills(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val daysAhead = args.optInt("days_ahead", 14).coerceIn(1, 90)
        val now = System.currentTimeMillis()
        val startOfToday = startOfDayMillis(now)
        val cutoff = now + (daysAhead.toLong() * 24L * 3600L * 1000L)
        val fmt = SimpleDateFormat("dd MMM", Locale.US)
        val sym = host.currencySymbol

        val upcoming = host.autoPayReminders
            .filter { !it.isDeleted && !it.isPaused && it.nextDueDateMillis <= cutoff }
            .sortedBy { it.nextDueDateMillis }

        val arr = JSONArray()
        val cardItems = mutableListOf<String>()
        val structured = mutableListOf<BillPreviewItem>()
        upcoming.forEach { r ->
            val cleanTitle = safeEnglish(r.title, "Bill")
            val dueStr = fmt.format(Date(r.nextDueDateMillis))
            val daysDiff = ((startOfDayMillis(r.nextDueDateMillis) - startOfToday) / (24L * 3600L * 1000L)).toInt()
            val (urgency, dueBadge) = when {
                daysDiff < 0 -> "OVERDUE" to "Overdue"
                daysDiff == 0 -> "TODAY" to "Today"
                daysDiff == 1 -> "TODAY" to "Tomorrow"
                else -> "UPCOMING" to "Due $dueStr"
            }
            arr.put(
                JSONObject()
                    .put("title", cleanTitle)
                    .put("amount", round2(r.amount))
                    .put("due_date", dueStr)
                    .put("frequency", r.frequency)
                    .put("is_auto_debit", r.isAutoDebit)
            )
            if (cardItems.size < 4) {
                val amtStr = "$sym${formatCompact(r.amount)}"
                cardItems.add("$cleanTitle - $amtStr (due $dueStr)")
                structured.add(
                    BillPreviewItem(
                        title = cleanTitle,
                        amountLabel = amtStr,
                        dueLabel = dueBadge,
                        urgency = urgency,
                        isAutoDebit = r.isAutoDebit
                    )
                )
            }
        }

        val json = JSONObject()
            .put("currency", sym)
            .put("days_ahead", daysAhead)
            .put("count", upcoming.size)
            .put("bills", arr)
        val card = if (structured.isNotEmpty()) {
            LiveActionCard.BillsList(heading = "Upcoming Bills", items = cardItems, structuredItems = structured)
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
        val total = expenses.sumOf { it.amount }

        val byMember = mutableMapOf<String, Double>()
        expenses.forEach { tx ->
            val attr = tx.serverId?.let { host.txAttributionByServerId[it] }
            val memberName = safeEnglish(attr?.paidByName ?: attr?.createdByName ?: "Member", "Member")
            byMember[memberName] = (byMember[memberName] ?: 0.0) + tx.amount
        }

        val sorted = byMember.toList().sortedByDescending { it.second }
        val sym = host.currencySymbol
        val arr = JSONArray()
        val chartItems = mutableListOf<ChartBarItem>()
        sorted.forEachIndexed { idx, (name, amt) ->
            val pct = if (total > 0.0) ((amt / total) * 100.0).roundToInt() else 0
            arr.put(JSONObject().put("member", name).put("spent", round2(amt)).put("percent", pct))
            if (idx < 5) {
                chartItems.add(ChartBarItem(label = name, amount = amt, percent = pct, colorIndex = idx))
            }
        }
        val json = JSONObject()
            .put("family_name", safeEnglish(host.financialContext.activeFamily?.name ?: "Family", "Family"))
            .put("period", period)
            .put("currency", sym)
            .put("total_spent", round2(total))
            .put("members", arr)

        val card = if (chartItems.isNotEmpty()) {
            LiveActionCard.FamilyChart(
                heading = "Family Spending",
                items = chartItems,
                totalAmount = total,
                currencySymbol = sym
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
        val note = safeEnglish(args.optString("note", "Logged via Zuppi Live"), "Logged via Zuppi Live")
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
                .put("reason", "Amount exceeds confirmation threshold of $sym${formatCompact(host.confirmThreshold)}. Ask user to tap Save or say 'confirm'. If they confirm, call confirm_pending_action(action='CONFIRM') — do NOT call log_transaction again.") to card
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

    private fun handleEditTransaction(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val matchQuery = args.optString("match_query", "latest").trim()
        val target = findTransactionByQuery(matchQuery)
            ?: return JSONObject().put("error", "No transaction found matching \"$matchQuery\".") to null

        val newTitle = args.optString("new_title", "").trim().takeIf { it.isNotBlank() }?.let { safeEnglish(it, target.title) } ?: target.title
        val rawAmt = if (args.has("new_amount")) args.optDouble("new_amount", -1.0) else target.amount
        if (!rawAmt.isFinite() || rawAmt <= 0.0) {
            return JSONObject().put("error", "New amount must be greater than zero.") to null
        }
        val newCategory = args.optString("new_category", "").trim().takeIf { it.isNotBlank() }?.let { safeEnglish(it, target.category) } ?: target.category
        val newMethod = args.optString("new_payment_method", "").trim().takeIf { it.isNotBlank() }?.let { safeEnglish(it, target.paymentMethod) } ?: target.paymentMethod
        val newType = args.optString("new_type", "").trim().uppercase().let {
            when (it) {
                "INCOME" -> TransactionType.INCOME
                "EXPENSE" -> TransactionType.EXPENSE
                else -> target.type
            }
        }
        val newNote = if (args.has("new_note")) safeEnglish(args.optString("new_note", ""), "") else target.note

        val updated = target.copy(
            title = newTitle,
            amount = rawAmt,
            category = newCategory,
            paymentMethod = newMethod,
            type = newType,
            note = newNote,
            updatedAt = System.currentTimeMillis()
        )
        host.updateTransaction(updated)

        val sym = host.currencySymbol
        val undoPayload = JSONObject()
            .put("tx_id", target.id)
            .put("title", target.title)
            .put("amount", target.amount)
            .put("category", target.category)
            .put("payment_method", target.paymentMethod)
            .put("type", target.type.name)
            .put("note", target.note)
            .toString()

        val card = LiveActionCard.SettingChanged(
            settingKey = "tx_edit_${target.id}",
            settingLabel = "Updated Transaction",
            oldValue = "${safeEnglish(target.title, "Entry")} $sym${formatCompact(target.amount)}",
            newValue = "$newTitle $sym${formatCompact(rawAmt)}",
            undoPayloadJson = undoPayload
        )
        return JSONObject()
            .put("status", "updated")
            .put("title", newTitle)
            .put("amount", round2(rawAmt))
            .put("category", newCategory) to card
    }

    private fun handleDeleteTransaction(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val matchQuery = args.optString("match_query", "latest").trim()
        val target = findTransactionByQuery(matchQuery)
            ?: return JSONObject().put("error", "No transaction found matching \"$matchQuery\".") to null
        val cleanTitle = safeEnglish(target.title, "Transaction")
        val payload = JSONObject().put("tx_id", target.id).put("title", cleanTitle).toString()
        val card = LiveActionCard.PendingConfirmation(
            kind = PendingConfirmKind.DELETE_TRANSACTION,
            title = "Delete Transaction?",
            subtitle = "$cleanTitle • ${host.currencySymbol}${formatCompact(target.amount)} (${safeEnglish(target.category, "Other")})",
            confirmLabel = "Delete",
            payloadJson = payload
        )
        return JSONObject()
            .put("status", "pending_confirmation")
            .put("title", cleanTitle)
            .put("amount", round2(target.amount))
            .put("reason", "Ask the user to confirm deletion on screen.") to card
    }

    private fun handleSetBudget(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val ctx = host.financialContext
        if (ctx.isFamilyModeActive && ctx.membershipRole?.canAdmin() != true) {
            return JSONObject().put("error", "Only family owners or admins can update family budgets.") to null
        }
        val action = args.optString("action", "UPSERT").uppercase()
        val category = safeEnglish(args.optString("category", "Overall"), "Overall")

        if (action == "DELETE") {
            val match = host.budgets.firstOrNull { !it.isDeleted && it.categoryName.equals(category, ignoreCase = true) }
                ?: host.budgets.firstOrNull { !it.isDeleted && it.categoryName.contains(category, ignoreCase = true) }
                ?: return JSONObject().put("error", "No budget found for \"$category\".") to null
            val payload = JSONObject().put("budget_id", match.id).put("category", safeEnglish(match.categoryName, category)).toString()
            return JSONObject().put("status", "pending_confirmation").put("category", match.categoryName) to
                LiveActionCard.PendingConfirmation(
                    kind = PendingConfirmKind.DELETE_BUDGET,
                    title = "Delete Budget?",
                    subtitle = "${safeEnglish(match.categoryName, category)} • ${host.currencySymbol}${formatCompact(match.monthlyLimit)}",
                    confirmLabel = "Delete",
                    payloadJson = payload
                )
        }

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
        val sym = host.currencySymbol

        if (action == "DELETE") {
            val match = host.savingsGoals.firstOrNull { !it.isDeleted && it.title.equals(title, ignoreCase = true) }
                ?: host.savingsGoals.firstOrNull { !it.isDeleted && it.title.contains(title, ignoreCase = true) }
                ?: return JSONObject().put("error", "No matching savings goal found for \"$title\".") to null
            val payload = JSONObject().put("goal_id", match.id).put("title", safeEnglish(match.title, title)).toString()
            return JSONObject().put("status", "pending_confirmation").put("title", match.title) to
                LiveActionCard.PendingConfirmation(
                    kind = PendingConfirmKind.DELETE_GOAL,
                    title = "Delete Savings Goal?",
                    subtitle = "${safeEnglish(match.title, title)} • $sym${formatCompact(match.currentAmount)} / $sym${formatCompact(match.targetAmount)}",
                    confirmLabel = "Delete",
                    payloadJson = payload
                )
        }

        val amount = args.optDouble("amount", 0.0)
        if (!amount.isFinite() || amount <= 0.0) {
            return JSONObject().put("error", "Amount must be greater than zero.") to null
        }

        if (action == "UPDATE_TARGET") {
            val match = host.savingsGoals.firstOrNull { !it.isDeleted && it.title.equals(title, ignoreCase = true) }
                ?: host.savingsGoals.firstOrNull { !it.isDeleted && it.title.contains(title, ignoreCase = true) }
                ?: return JSONObject().put("error", "No matching savings goal found for \"$title\".") to null
            host.updateSavingsGoalTarget(match, amount)
            return JSONObject()
                .put("status", "updated")
                .put("title", safeEnglish(match.title, title))
                .put("new_target", round2(amount)) to LiveActionCard.GoalStatus(
                title = safeEnglish(match.title, title),
                current = match.currentAmount,
                target = amount,
                currencySymbol = sym
            )
        }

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
        val amtStr = "${host.currencySymbol}${formatCompact(amount)}"
        val card = LiveActionCard.BillsList(
            heading = "Reminder Added",
            items = listOf("$title - $amtStr on day $dueDay ($frequency)"),
            structuredItems = listOf(
                BillPreviewItem(
                    title = title,
                    amountLabel = amtStr,
                    dueLabel = "Day $dueDay",
                    urgency = "UPCOMING",
                    isAutoDebit = isAutoDebit
                )
            )
        )
        return JSONObject()
            .put("status", "created")
            .put("title", title)
            .put("amount", round2(amount))
            .put("due_day", dueDay)
            .put("frequency", frequency) to card
    }

    private fun handleUpdateBillReminder(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val action = args.optString("action", "PAUSE").uppercase()
        val titleQuery = args.optString("reminder_title", "").trim()
        val match = host.autoPayReminders.firstOrNull { !it.isDeleted && it.title.equals(titleQuery, ignoreCase = true) }
            ?: host.autoPayReminders.firstOrNull { !it.isDeleted && it.title.contains(titleQuery, ignoreCase = true) }
            ?: return JSONObject().put("error", "No bill reminder found matching \"$titleQuery\".") to null
        val cleanTitle = safeEnglish(match.title, "Bill")

        return when (action) {
            "PAUSE" -> {
                host.togglePauseBill(match, true)
                JSONObject().put("status", "paused").put("title", cleanTitle) to
                    LiveActionCard.QuickStatus(title = "Bill Paused", subtitle = cleanTitle, iconKind = "BILL", accentKind = "AMBER")
            }
            "RESUME" -> {
                host.togglePauseBill(match, false)
                JSONObject().put("status", "resumed").put("title", cleanTitle) to
                    LiveActionCard.QuickStatus(title = "Bill Resumed", subtitle = cleanTitle, iconKind = "BILL", accentKind = "GREEN")
            }
            "DELETE" -> {
                val payload = JSONObject().put("reminder_id", match.id).put("title", cleanTitle).toString()
                JSONObject().put("status", "pending_confirmation").put("title", cleanTitle) to
                    LiveActionCard.PendingConfirmation(
                        kind = PendingConfirmKind.DELETE_BILL,
                        title = "Delete Bill Reminder?",
                        subtitle = "$cleanTitle • ${host.currencySymbol}${formatCompact(match.amount)}",
                        confirmLabel = "Delete",
                        payloadJson = payload
                    )
            }
            else -> JSONObject().put("error", "Unsupported bill action: $action") to null
        }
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

    private fun handleManageCategory(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val name = safeEnglish(args.optString("name", "").trim(), "")
        if (name.isBlank()) {
            return JSONObject().put("error", "Category name cannot be blank.") to null
        }
        val colorHex = args.optString("color_hex", "#10B981").trim().ifBlank { "#10B981" }
        host.createCategory(name, colorHex)
        return JSONObject().put("status", "created").put("name", name) to
            LiveActionCard.QuickStatus(title = "Category Added", subtitle = name, iconKind = "DONE", accentKind = "GREEN")
    }

    private fun handleGetAppSettings(): Pair<JSONObject, LiveActionCard?> {
        val snapshot = host.getSettingsSnapshot()
        val json = JSONObject()
        snapshot.forEach { (k, v) -> json.put(k, v) }
        val card = LiveActionCard.QuickStatus(
            title = "App Settings",
            subtitle = snapshot.entries.take(4).joinToString(" • ") { "${it.key}: ${it.value}" }.ifBlank { "Settings ready" },
            iconKind = "DONE",
            accentKind = "INDIGO"
        )
        return json to card
    }

    private fun handleUpdateAppSetting(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val key = args.optString("key", "").trim().lowercase()
        val value = args.optString("value", "").trim()
        if (key.isBlank() || value.isBlank()) {
            return JSONObject().put("error", "Setting key and value are required.") to null
        }
        if (key in BLOCKED_SENSITIVE_SETTINGS) {
            return JSONObject().put("error", "For security, \"$key\" must be changed manually in Profile settings.") to
                LiveActionCard.QuickStatus(title = "Manual Action Required", subtitle = "Change $key inside Profile", iconKind = "CLOSE", accentKind = "AMBER")
        }
        val outcome = host.applySetting(key, value)
            ?: return JSONObject().put("error", "Unsupported setting \"$key\" or invalid value \"$value\".") to null

        val undoPayload = JSONObject()
            .put("key", key)
            .put("raw_old_value", outcome.rawOldValue)
            .toString()
        val card = LiveActionCard.SettingChanged(
            settingKey = key,
            settingLabel = outcome.label,
            oldValue = outcome.oldDisplayValue,
            newValue = outcome.newDisplayValue,
            undoPayloadJson = undoPayload
        )
        return JSONObject()
            .put("status", "updated")
            .put("key", key)
            .put("old_value", outcome.oldDisplayValue)
            .put("new_value", outcome.newDisplayValue) to card
    }

    private fun handleManageHomeWidgets(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val action = args.optString("action", "").trim().uppercase()
        val widgetName = args.optString("widget", "").trim().uppercase().takeIf { it.isNotBlank() }
        val summary = host.manageHomeWidget(action, widgetName)
            ?: return JSONObject().put("error", "Unable to update widget ($action ${widgetName.orEmpty()}).") to null
        return JSONObject().put("status", "updated").put("summary", summary) to
            LiveActionCard.QuickStatus(title = "Home Widgets Updated", subtitle = summary, iconKind = "WIDGET", accentKind = "CYAN")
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
        host.onNavigateRedirect()
        val label = "Opened ${screen.replace('_', ' ').replaceFirstChar { it.uppercase() }}"
        return JSONObject().put("status", "navigated").put("screen", screen).put("minimized_voice", true) to
            LiveActionCard.NavigationNotice(label = label, targetScreen = screen)
    }

    private fun handleRunAppAction(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val action = args.optString("action", "").trim().lowercase()
        if (action.isBlank()) {
            return JSONObject().put("error", "Action is required.") to null
        }
        val resultMsg = host.runAppAction(action)
            ?: return JSONObject().put("error", "Unknown or unavailable action: $action") to null

        if (action in AUTO_MINIMIZE_ACTIONS) {
            host.onNavigateRedirect()
        }
        val (iconKind, accentKind) = when (action) {
            "sync_now" -> "SYNC" to "GREEN"
            "clear_filters" -> "FILTER" to "CYAN"
            "generate_ai_advice" -> "AI" to "INDIGO"
            "close_current_modal" -> "CLOSE" to "CYAN"
            "open_widget_customizer", "pin_voice_widget" -> "WIDGET" to "CYAN"
            else -> "DONE" to "CYAN"
        }
        return JSONObject().put("status", "ok").put("action", action).put("message", resultMsg) to
            LiveActionCard.QuickStatus(title = resultMsg, subtitle = action.replace('_', ' ').replaceFirstChar { it.uppercase() }, iconKind = iconKind, accentKind = accentKind)
    }

    private fun handleSetBalancePrivacy(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val hidden = args.optBoolean("hidden", true)
        host.setBalanceHidden(hidden)
        val label = if (hidden) "Balances hidden" else "Balances visible"
        return JSONObject().put("status", "updated").put("hidden", hidden) to
            LiveActionCard.QuickStatus(title = label, subtitle = "Privacy updated", iconKind = "DONE", accentKind = "CYAN")
    }

    private fun handleSwitchLedgerMode(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val modeStr = args.optString("mode", "PERSONAL").uppercase()
        val target = if (modeStr == "FAMILY") FinancialMode.FAMILY else FinancialMode.PERSONAL
        val ok = host.switchMode(target)
        return if (ok) {
            JSONObject().put("status", "switched").put("mode", target.name) to
                LiveActionCard.NavigationNotice(
                    label = "Switched to ${target.name.lowercase().replaceFirstChar { it.uppercase() }} mode",
                    targetScreen = "home"
                )
        } else {
            JSONObject().put("error", "Family Vault is not enabled or no active family is linked.") to null
        }
    }

    private fun handleEndVoiceSession(args: JSONObject): Pair<JSONObject, LiveActionCard?> {
        val closeApp = args.optBoolean("close_app", false)
        val reason = args.optString("reason", if (closeApp) "close_app" else "bye")
        host.onRequestEndSession(closeApp = closeApp, reason = reason)
        // Dedicated Closing farewell pill and orb state handle exit visually without a redundant card.
        return JSONObject()
            .put("status", "closing")
            .put("close_app", closeApp)
            .put("note", "Speak one brief warm farewell now.") to null
    }

    private fun findTransactionByQuery(query: String): TransactionEntity? {
        val active = activeNonDeletedTransactions().sortedByDescending { it.dateMillis }
        if (active.isEmpty()) return null
        if (query.isBlank() || query.equals("latest", ignoreCase = true) || query.equals("last", ignoreCase = true)) {
            return active.first()
        }
        return active.firstOrNull { safeEnglish(it.title).equals(query, ignoreCase = true) }
            ?: active.firstOrNull { safeEnglish(it.title).contains(query, ignoreCase = true) }
            ?: active.firstOrNull { safeEnglish(it.category).contains(query, ignoreCase = true) }
    }

    private fun activeNonDeletedTransactions(): List<TransactionEntity> =
        host.allTransactions.filter { !it.isDeleted }

    private fun startOfDayMillis(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun endOfDayMillis(millis: Long): Long {
        return Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    private fun resolveDateRange(args: JSONObject): ResolvedDateRange? {
        val singleDate = args.optString("date", "").trim()
        val startDate = args.optString("start_date", "").trim()
        val endDate = args.optString("end_date", "").trim()
        if (singleDate.isBlank() && startDate.isBlank() && endDate.isBlank()) return null

        val dispFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val dispShort = SimpleDateFormat("dd MMM", Locale.US)
        val monthDisp = SimpleDateFormat("MMM yyyy", Locale.US)

        if (singleDate.isNotBlank()) {
            val lower = singleDate.lowercase(Locale.US)
            val nowCal = Calendar.getInstance()
            when (lower) {
                "today" -> {
                    val ms = nowCal.timeInMillis
                    return ResolvedDateRange(startOfDayMillis(ms), endOfDayMillis(ms), "Today", "today")
                }
                "yesterday" -> {
                    nowCal.add(Calendar.DAY_OF_YEAR, -1)
                    val ms = nowCal.timeInMillis
                    return ResolvedDateRange(startOfDayMillis(ms), endOfDayMillis(ms), dispFmt.format(Date(ms)), "yesterday")
                }
                "day before yesterday" -> {
                    nowCal.add(Calendar.DAY_OF_YEAR, -2)
                    val ms = nowCal.timeInMillis
                    return ResolvedDateRange(startOfDayMillis(ms), endOfDayMillis(ms), dispFmt.format(Date(ms)), "custom_date")
                }
            }
            // Whole month yyyy-MM (e.g. 2026-11)
            if (Regex("""^\d{4}-\d{2}$""").matches(singleDate)) {
                val parsed = runCatching {
                    SimpleDateFormat("yyyy-MM", Locale.US).apply { isLenient = false }.parse(singleDate)
                }.getOrNull()
                if (parsed != null) {
                    val c = Calendar.getInstance().apply { time = parsed }
                    c.set(Calendar.DAY_OF_MONTH, 1)
                    val start = startOfDayMillis(c.timeInMillis)
                    c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
                    val end = endOfDayMillis(c.timeInMillis)
                    return ResolvedDateRange(start, end, monthDisp.format(parsed), singleDate)
                }
            }
            val parsedDay = parseFlexibleDayMillis(singleDate) ?: return null
            return ResolvedDateRange(startOfDayMillis(parsedDay), endOfDayMillis(parsedDay), dispFmt.format(Date(parsedDay)), singleDate)
        }

        val startMs = parseFlexibleDayMillis(startDate)?.let(::startOfDayMillis)
        val endMs = parseFlexibleDayMillis(endDate)?.let(::endOfDayMillis)
        val (s, e) = when {
            startMs != null && endMs != null -> if (startMs <= endMs) startMs to endMs else startOfDayMillis(endMs) to endOfDayMillis(startMs)
            startMs != null -> startMs to endOfDayMillis(System.currentTimeMillis())
            endMs != null -> 0L to endMs
            else -> return null
        }
        val label = if (startMs != null && endMs != null) {
            "${dispShort.format(Date(s))} – ${dispFmt.format(Date(e))}"
        } else if (startMs != null) {
            "Since ${dispFmt.format(Date(s))}"
        } else {
            "Until ${dispFmt.format(Date(e))}"
        }
        return ResolvedDateRange(s, e, label, "date_range")
    }

    private fun parseFlexibleDayMillis(raw: String): Long? {
        val clean = raw.trim().replace(Regex("""(\d+)(st|nd|rd|th)\b""", RegexOption.IGNORE_CASE), "$1")
        if (clean.isBlank()) return null
        val lower = clean.lowercase(Locale.US)
        if (lower == "today") return System.currentTimeMillis()
        if (lower == "yesterday") return Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis

        val withYearPatterns = listOf(
            "yyyy-MM-dd",
            "dd-MM-yyyy",
            "dd/MM/yyyy",
            "dd MMM yyyy",
            "dd MMMM yyyy",
            "MMM dd, yyyy",
            "MMMM dd, yyyy",
            "MMM dd yyyy",
            "d MMM yyyy",
            "d MMMM yyyy"
        )
        for (pattern in withYearPatterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(clean)
            }.getOrNull()
            if (parsed != null) return parsed.time
        }

        val noYearPatterns = listOf("d MMM", "dd MMM", "d MMMM", "dd MMMM", "MMM d", "MMMM d")
        val now = Calendar.getInstance()
        for (pattern in noYearPatterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(clean)
            }.getOrNull()
            if (parsed != null) {
                val c = Calendar.getInstance().apply {
                    time = parsed
                    set(Calendar.YEAR, now.get(Calendar.YEAR))
                }
                if (c.timeInMillis > now.timeInMillis + 7L * 86_400_000L) {
                    c.add(Calendar.YEAR, -1)
                }
                return c.timeInMillis
            }
        }
        return null
    }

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

    companion object {
        private val BLOCKED_SENSITIVE_SETTINGS = setOf(
            "app_lock_enabled", "delete_account", "clear_local_data", "sign_out", "wipe_data"
        )
        private val AUTO_MINIMIZE_ACTIONS = setOf(
            "generate_ai_advice", "check_updates", "open_widget_customizer",
            "open_export", "open_backup", "open_family_manage",
            "open_family_chat", "open_api_key_settings", "minimize_voice"
        )
    }
}
