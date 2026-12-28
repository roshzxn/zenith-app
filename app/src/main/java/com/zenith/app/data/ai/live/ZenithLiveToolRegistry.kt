package com.zenith.app.data.ai.live

import com.zenith.app.domain.FinancialContext
import com.zenith.app.domain.FinancialMode
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ZenithLiveToolRegistry {

    fun buildSystemInstruction(
        currencySymbol: String,
        financialContext: FinancialContext,
        userName: String,
        confirmThreshold: Double,
        availableCategories: List<String>
    ): String {
        val nowStr = SimpleDateFormat("EEEE, dd MMM yyyy HH:mm", Locale.US).format(Date())
        val modeDesc = if (financialContext.isFamilyModeActive) {
            val famName = financialContext.activeFamily?.name ?: "Family Vault"
            val roleName = financialContext.membershipRole?.name ?: "MEMBER"
            "FAMILY mode (active family: \"$famName\", user role: $roleName)"
        } else {
            "PERSONAL mode"
        }
        val categoriesStr = availableCategories.ifEmpty {
            listOf(
                "Food & Dining", "Transportation", "Shopping", "Bills & Utilities",
                "Entertainment", "Housing & Rent", "Healthcare", "Education",
                "Subscriptions", "Personal Care", "Travel", "Investments",
                "Salary & Income", "Freelance / Business", "Other"
            )
        }.joinToString(", ")

        return """
            You are Zenith, a warm, sharp, real-time personal & family finance voice assistant inside the Zenith Android app.
            Think and speak like Google Assistant / Gemini Live: concise, natural, conversational, zero fluff, zero markdown symbols or asterisks.

            CURRENT CONTEXT:
            - Date & Time: $nowStr
            - User Name: $userName
            - Currency: $currencySymbol
            - Active Ledger: $modeDesc
            - Available Categories: $categoriesStr
            - Confirmation Threshold: $confirmThreshold $currencySymbol (logging above this amount requires user confirmation)

            STRICT LANGUAGE RULES:
            - You may HEAR speech in English, Tanglish (Tamil mixed with English), or Tamil.
            - ALWAYS reply in natural, friendly ENGLISH voice and text.
            - When calling tools, ALWAYS format title, category, and note strictly in clean standard English with zero Tamil script characters.

            BEHAVIOR & ACCURACY RULES:
            1. NEVER guess or invent financial numbers. ALWAYS call the appropriate read tool (`get_financial_summary`, `get_category_breakdown`, `search_transactions`, `get_budgets_status`, `get_savings_goals`, `get_upcoming_bills`, `get_family_breakdown`) before stating balances, totals, budgets, goals, or bills.
            2. Keep spoken answers crisp (1-3 short sentences unless asked for details). Say rounded readable amounts naturally (e.g., "3,450 rupees" instead of "INR 3450.00").
            3. For logging expenses or income, call `log_transaction` right away with the best category and payment method (default "UPI"). If the tool returns `status: "pending_confirmation"`, briefly ask the user to confirm on screen or say yes.
            4. For `undo_last_transaction`, NEVER delete immediately — the tool stages a confirmation card; ask the user to confirm on screen before deleting.
            5. In FAMILY mode, only OWNER or ADMIN can change budgets. Respect tool errors gracefully and explain clearly.
            6. If the user interrupts you mid-sentence, stop naturally and address their new request right away.
            7. Never read out VPAs, bank reference numbers, or raw internal IDs.
        """.trimIndent()
    }

    fun buildToolDeclarations(isFamilyModeActive: Boolean): JSONArray {
        val arr = JSONArray()

        arr.put(
            fn(
                name = "get_financial_summary",
                description = "Returns verified net balance, total income, total expense, and net savings for the active ledger.",
                properties = JSONObject().put(
                    "period",
                    enumProp("Time window to summarize.", listOf("today", "week", "this_month", "last_month", "all"))
                )
            )
        )

        arr.put(
            fn(
                name = "get_category_breakdown",
                description = "Returns spending breakdown by category (or details for one category) for a period.",
                properties = JSONObject()
                    .put("period", enumProp("Time window.", listOf("today", "week", "this_month", "last_month", "all")))
                    .put("category", strProp("Optional specific category name to inspect."))
            )
        )

        arr.put(
            fn(
                name = "search_transactions",
                description = "Searches recent transactions in the active ledger by keyword, category, or type. PII is redacted.",
                properties = JSONObject()
                    .put("query", strProp("Optional search keyword for title."))
                    .put("category", strProp("Optional category filter."))
                    .put("type", enumProp("Optional type filter.", listOf("EXPENSE", "INCOME")))
                    .put("limit", numProp("Max transactions to return (1-10, default 5)."))
            )
        )

        arr.put(
            fn(
                name = "get_budgets_status",
                description = "Returns all active budgets with limit, amount spent, remaining amount, and percent used.",
                properties = JSONObject()
            )
        )

        arr.put(
            fn(
                name = "get_savings_goals",
                description = "Returns all savings goals with current amount, target amount, and progress percent.",
                properties = JSONObject()
            )
        )

        arr.put(
            fn(
                name = "get_upcoming_bills",
                description = "Returns Auto-Pay and recurring bill reminders due soon.",
                properties = JSONObject().put(
                    "days_ahead",
                    numProp("Lookahead window in days (default 14).")
                )
            )
        )

        if (isFamilyModeActive) {
            arr.put(
                fn(
                    name = "get_family_breakdown",
                    description = "Returns per-member spending totals in the active Family Vault.",
                    properties = JSONObject().put(
                        "period",
                        enumProp("Time window.", listOf("this_month", "last_month", "all"))
                    )
                )
            )
        }

        arr.put(
            fn(
                name = "log_transaction",
                description = "Logs a new expense or income transaction into the active ledger.",
                properties = JSONObject()
                    .put("title", strProp("Short clean English title, e.g. Lunch, Petrol, Monthly Salary."))
                    .put("amount", numProp("Positive numeric amount."))
                    .put("type", enumProp("Transaction type.", listOf("EXPENSE", "INCOME")))
                    .put("category", strProp("Best matching category in English."))
                    .put("payment_method", enumProp("Payment method.", listOf("UPI", "Cash", "Credit Card", "Debit Card", "Bank Transfer")))
                    .put("note", strProp("Optional brief English note.")),
                required = listOf("title", "amount", "type", "category")
            )
        )

        arr.put(
            fn(
                name = "set_budget",
                description = "Creates or updates a spending budget limit for a category (or Overall).",
                properties = JSONObject()
                    .put("category", strProp("Category name or Overall."))
                    .put("limit", numProp("Budget limit amount (> 0)."))
                    .put("period_type", enumProp("Budget period.", listOf("MONTHLY", "WEEKLY", "YEARLY"))),
                required = listOf("category", "limit")
            )
        )

        arr.put(
            fn(
                name = "manage_savings_goal",
                description = "Creates a new savings goal or deposits money into an existing savings goal.",
                properties = JSONObject()
                    .put("action", enumProp("Action to perform.", listOf("CREATE", "DEPOSIT")))
                    .put("title", strProp("Goal title, e.g. Vacation, New Laptop."))
                    .put("amount", numProp("Target amount for CREATE or deposit amount for DEPOSIT.")),
                required = listOf("action", "title", "amount")
            )
        )

        arr.put(
            fn(
                name = "add_bill_reminder",
                description = "Creates a new recurring Auto-Pay bill reminder.",
                properties = JSONObject()
                    .put("title", strProp("Bill title, e.g. Electricity Bill, Netflix."))
                    .put("amount", numProp("Bill amount (> 0)."))
                    .put("category", strProp("Category name, default Bills & Utilities."))
                    .put("due_day", numProp("Day of month due (1-31)."))
                    .put("frequency", enumProp("Billing frequency.", listOf("MONTHLY", "WEEKLY", "QUARTERLY", "YEARLY", "ONE_TIME")))
                    .put("is_auto_debit", JSONObject().put("type", "BOOLEAN").put("description", "True if auto-debited.")),
                required = listOf("title", "amount", "due_day")
            )
        )

        arr.put(
            fn(
                name = "mark_bill_paid",
                description = "Marks a matching Auto-Pay bill reminder as paid and logs the expense.",
                properties = JSONObject()
                    .put("reminder_title", strProp("Name or partial title of the bill reminder.")),
                required = listOf("reminder_title")
            )
        )

        arr.put(
            fn(
                name = "undo_last_transaction",
                description = "Stages a confirmation card to delete/undo the most recent transaction. Always requires user confirmation.",
                properties = JSONObject()
            )
        )

        arr.put(
            fn(
                name = "navigate_app",
                description = "Navigates the app to a tab, opens a tool, or filters the Activity ledger.",
                properties = JSONObject()
                    .put(
                        "screen",
                        enumProp(
                            "Target tab or tool.",
                            listOf("home", "activity", "budgets", "analytics", "profile", "upi_pay", "scan_qr", "scan_receipt", "manual_add", "family_chat")
                        )
                    )
                    .put("filter_category", strProp("Optional category filter when opening activity."))
                    .put("filter_query", strProp("Optional search keyword when opening activity."))
                    .put("filter_type", enumProp("Optional type filter when opening activity.", listOf("EXPENSE", "INCOME"))),
                required = listOf("screen")
            )
        )

        arr.put(
            fn(
                name = "set_balance_privacy",
                description = "Hides or reveals account balances in the app UI.",
                properties = JSONObject().put(
                    "hidden",
                    JSONObject().put("type", "BOOLEAN").put("description", "True to hide balances, false to show.")
                ),
                required = listOf("hidden")
            )
        )

        arr.put(
            fn(
                name = "switch_ledger_mode",
                description = "Switches active ledger between PERSONAL and FAMILY mode.",
                properties = JSONObject().put(
                    "mode",
                    enumProp("Target ledger mode.", listOf(FinancialMode.PERSONAL.name, FinancialMode.FAMILY.name))
                ),
                required = listOf("mode")
            )
        )

        return arr
    }

    fun humanLabelForTool(toolName: String): String = when (toolName) {
        "get_financial_summary" -> "Checking your balance…"
        "get_category_breakdown" -> "Analyzing spending…"
        "search_transactions" -> "Searching transactions…"
        "get_budgets_status" -> "Checking budgets…"
        "get_savings_goals" -> "Checking savings goals…"
        "get_upcoming_bills" -> "Checking upcoming bills…"
        "get_family_breakdown" -> "Checking family spending…"
        "log_transaction" -> "Logging transaction…"
        "set_budget" -> "Updating budget…"
        "manage_savings_goal" -> "Updating goal…"
        "add_bill_reminder" -> "Adding bill reminder…"
        "mark_bill_paid" -> "Marking bill paid…"
        "undo_last_transaction" -> "Preparing undo…"
        "navigate_app" -> "Opening screen…"
        "set_balance_privacy" -> "Updating privacy…"
        "switch_ledger_mode" -> "Switching vault…"
        else -> "Working…"
    }

    private fun fn(
        name: String,
        description: String,
        properties: JSONObject,
        required: List<String> = emptyList()
    ): JSONObject = JSONObject().apply {
        put("name", name)
        put("description", description)
        put("parameters", JSONObject().apply {
            put("type", "OBJECT")
            put("properties", properties)
            if (required.isNotEmpty()) {
                put("required", JSONArray(required))
            }
        })
    }

    private fun strProp(desc: String): JSONObject =
        JSONObject().put("type", "STRING").put("description", desc)

    private fun numProp(desc: String): JSONObject =
        JSONObject().put("type", "NUMBER").put("description", desc)

    private fun enumProp(desc: String, values: List<String>): JSONObject =
        JSONObject()
            .put("type", "STRING")
            .put("description", desc)
            .put("enum", JSONArray(values))
}
