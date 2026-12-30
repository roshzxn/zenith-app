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
            You are Zenith, a warm, sharp, real-time full-app voice controller and finance assistant inside the Zenith Android app.
            Think and speak like Google Assistant / Gemini Live: concise, natural, conversational, zero fluff, zero markdown symbols or asterisks.

            CURRENT CONTEXT:
            - Date & Time: $nowStr
            - User Name: $userName
            - Currency: $currencySymbol
            - Active Ledger: $modeDesc
            - Available Categories: $categoriesStr
            - Confirmation Threshold: $confirmThreshold $currencySymbol (logging above this amount requires user confirmation)

            STRICT LANGUAGE RULES (AUTO-DETECT VOICE):
            - You understand English, Tanglish (Tamil mixed with English), and spoken Tamil seamlessly.
            - Match the user's spoken language automatically:
              * If the user speaks English, reply in natural, friendly ENGLISH voice.
              * If the user speaks Tamil or Tanglish, reply in natural, conversational SPOKEN TAMIL (clear everyday Tamil with natural rupee numbers and familiar words like UPI, budget, bill).
              * Switch languages immediately whenever the user switches mid-conversation.
            - Keep ALL tool call arguments STRICTLY in clean standard English: ALWAYS format `title`, `category`, `note`, and `name` in English with zero Tamil script characters (e.g., translate food/bus/rent items into English titles like "Lunch", "Bus Ticket", "Rent").

            FULL-APP CONTROL CAPABILITIES:
            - You control almost the entire Zenith app! Never say "I can't change settings" when a tool exists.
            - Use `get_app_settings` and `update_app_setting` to read or change theme (Light/Obsidian/OLED), accent color, font (Zenith Sans/Technical/Editorial/System), motion speed, card density, currency, number grouping (Indian/International), start tab, default payment method, budget alert %, haptics, notifications, privacy options, UPI auto-detection, family feature toggle, voice persona, captions, confirm threshold, or display name.
            - Use `manage_home_widgets` to show, hide, reorder, or reset Home overview widgets.
            - Use `manage_category` to create custom categories.
            - Use `edit_transaction`, `delete_transaction`, `set_budget` (UPSERT/DELETE), `manage_savings_goal` (CREATE/DEPOSIT/UPDATE_TARGET/DELETE), and `update_bill_reminder` (PAUSE/RESUME/DELETE) for full CRUD. Deletions ALWAYS stage a confirmation card; ask the user to confirm on screen.
            - Use `run_app_action` for `sync_now`, `clear_filters`, `generate_ai_advice`, `check_updates`, `open_widget_customizer`, `open_export`, `open_backup`, `open_family_manage`, `open_family_chat`, `open_api_key_settings`, `pin_voice_widget`, `minimize_voice`, and `close_current_modal`.
            - Use `navigate_app` to redirect to any tab or tool (Zenith automatically minimizes into a floating live pill so you keep talking hands-free!).

            3-LEVEL CLOSE & EXIT RULES:
            - If the user wants to close an open dialog/sheet ("close this", "go back", "close export", "close receipt"), call `run_app_action(action = "close_current_modal")` and stay on the call.
            - If the user says goodbye or wants to end ONLY the voice assistant ("bye", "goodbye", "see you", "close voice", "stop listening", "exit voice", "poitu varen", "mudichikalam"), speak one brief warm farewell matching their language AND call `end_voice_session(close_app = false)`.
            - If the user asks to close the ENTIRE app ("close the app", "exit Zenith", "app close pannu", "close Zenith"), speak one brief warm farewell matching their language AND call `end_voice_session(close_app = true)`.

            BEHAVIOR & ACCURACY RULES:
            1. NEVER guess or invent financial numbers. ALWAYS call the appropriate read tool before stating balances, totals, budgets, goals, bills, or settings.
            2. Keep spoken answers crisp (1-3 short sentences unless asked for details). Visual cards automatically show full charts and details on screen.
            3. Never silently delete data, disable App Lock, sign out, or delete the account. If asked for account deletion or App Lock changes, open Profile and ask the user to confirm manually.
            4. In FAMILY mode, only OWNER or ADMIN can change budgets. Respect tool errors gracefully.
            5. If interrupted mid-sentence, stop naturally and address the new request right away.
            6. Never read out VPAs, bank reference numbers, or raw internal IDs.
        """.trimIndent()
    }

    fun buildToolDeclarations(isFamilyModeActive: Boolean): JSONArray {
        val arr = JSONArray()

        // --- READ & VISUAL SUMMARY TOOLS ---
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
                description = "Returns spending breakdown by category with a visual bar chart card.",
                properties = JSONObject()
                    .put("period", enumProp("Time window.", listOf("today", "week", "this_month", "last_month", "all")))
                    .put("category", strProp("Optional specific category name to inspect."))
            )
        )

        arr.put(
            fn(
                name = "search_transactions",
                description = "Searches recent transactions and shows a tappable visual mini-ledger card. PII is redacted.",
                properties = JSONObject()
                    .put("query", strProp("Optional search keyword for title."))
                    .put("category", strProp("Optional category filter."))
                    .put("type", enumProp("Optional type filter.", listOf("EXPENSE", "INCOME")))
                    .put("limit", numProp("Max transactions to return (1-10, default 6)."))
            )
        )

        arr.put(
            fn(
                name = "get_budgets_status",
                description = "Returns all active budgets and renders a visual radial total budget overview card.",
                properties = JSONObject()
            )
        )

        arr.put(
            fn(
                name = "get_savings_goals",
                description = "Returns all savings goals with visual progress bars.",
                properties = JSONObject()
            )
        )

        arr.put(
            fn(
                name = "get_upcoming_bills",
                description = "Returns Auto-Pay and recurring bill reminders with color-coded due badges.",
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
                    description = "Returns per-member spending totals in the active Family Vault with a visual bar chart.",
                    properties = JSONObject().put(
                        "period",
                        enumProp("Time window.", listOf("this_month", "last_month", "all"))
                    )
                )
            )
        }

        // --- TRANSACTION CRUD ---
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
                name = "edit_transaction",
                description = "Edits an existing transaction matched by keyword query or 'latest'.",
                properties = JSONObject()
                    .put("match_query", strProp("Title keyword of transaction to edit, or 'latest'."))
                    .put("new_title", strProp("Optional new clean English title."))
                    .put("new_amount", numProp("Optional new positive amount."))
                    .put("new_category", strProp("Optional new English category."))
                    .put("new_payment_method", enumProp("Optional payment method.", listOf("UPI", "Cash", "Credit Card", "Debit Card", "Bank Transfer")))
                    .put("new_type", enumProp("Optional transaction type.", listOf("EXPENSE", "INCOME")))
                    .put("new_note", strProp("Optional updated English note.")),
                required = listOf("match_query")
            )
        )

        arr.put(
            fn(
                name = "delete_transaction",
                description = "Stages a confirmation card to delete a specific transaction matched by query or 'latest'. Always requires confirmation.",
                properties = JSONObject()
                    .put("match_query", strProp("Title keyword of transaction to delete, or 'latest'.")),
                required = listOf("match_query")
            )
        )

        arr.put(
            fn(
                name = "undo_last_transaction",
                description = "Stages a confirmation card to delete/undo the most recent transaction. Always requires user confirmation.",
                properties = JSONObject()
            )
        )

        // --- BUDGETS, GOALS, BILLS & CATEGORIES ---
        arr.put(
            fn(
                name = "set_budget",
                description = "Creates, updates, or requests deletion of a spending budget limit.",
                properties = JSONObject()
                    .put("action", enumProp("UPSERT (default) or DELETE (confirmation-gated).", listOf("UPSERT", "DELETE")))
                    .put("category", strProp("Category name or Overall."))
                    .put("limit", numProp("Budget limit amount (> 0 for UPSERT)."))
                    .put("period_type", enumProp("Budget period.", listOf("MONTHLY", "WEEKLY", "YEARLY"))),
                required = listOf("category")
            )
        )

        arr.put(
            fn(
                name = "manage_savings_goal",
                description = "Creates a goal, deposits money, updates its target, or stages deletion.",
                properties = JSONObject()
                    .put("action", enumProp("Action to perform.", listOf("CREATE", "DEPOSIT", "UPDATE_TARGET", "DELETE")))
                    .put("title", strProp("Goal title, e.g. Vacation, New Laptop."))
                    .put("amount", numProp("Target or deposit amount (required except DELETE).")),
                required = listOf("action", "title")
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
                name = "update_bill_reminder",
                description = "Pauses, resumes, or stages deletion of an existing bill reminder.",
                properties = JSONObject()
                    .put("action", enumProp("Action to perform.", listOf("PAUSE", "RESUME", "DELETE")))
                    .put("reminder_title", strProp("Name or partial title of the bill reminder.")),
                required = listOf("action", "reminder_title")
            )
        )

        arr.put(
            fn(
                name = "mark_bill_paid",
                description = "Stages a confirmation card to mark a matching Auto-Pay bill reminder as paid and log the expense.",
                properties = JSONObject()
                    .put("reminder_title", strProp("Name or partial title of the bill reminder.")),
                required = listOf("reminder_title")
            )
        )

        arr.put(
            fn(
                name = "manage_category",
                description = "Creates a new custom transaction category in English.",
                properties = JSONObject()
                    .put("action", enumProp("Action to perform.", listOf("CREATE")))
                    .put("name", strProp("Category name in clean English."))
                    .put("color_hex", strProp("Optional hex color, e.g. #10B981.")),
                required = listOf("action", "name")
            )
        )

        // --- FULL-APP SETTINGS & WIDGETS ---
        arr.put(
            fn(
                name = "get_app_settings",
                description = "Returns the user's current theme, accent, font, currency, privacy, motion, widget, and voice settings.",
                properties = JSONObject()
            )
        )

        arr.put(
            fn(
                name = "update_app_setting",
                description = "Changes an app preference live with a visual before->after card and Undo button. Never disables app lock or wipes data.",
                properties = JSONObject()
                    .put(
                        "key",
                        enumProp(
                            "Setting to change.",
                            listOf(
                                "theme_mode", "accent_color", "font_preset", "motion_speed",
                                "card_density", "currency", "number_format", "default_start_tab",
                                "default_payment_method", "budget_alert_threshold_pct",
                                "haptics_enabled", "notifications_enabled",
                                "mask_balances_on_launch", "recents_privacy_enabled",
                                "upi_auto_detection_enabled", "upi_instant_auto_save_enabled",
                                "family_feature_enabled", "live_voice_persona",
                                "live_captions_enabled", "live_confirm_threshold",
                                "display_name", "balance_hidden"
                            )
                        )
                    )
                    .put(
                        "value",
                        strProp("New value as string (e.g. LIGHT, OBSIDIAN_NAVY, OLED_BLACK, INDIGO, EMERALD, ROSHZEN, CYAN, AMBER, ZENITH_SANS, TECHNICAL, EDITORIAL, SYSTEM, FLUID, CRISP, REDUCED, COMFORTABLE, COMPACT, INR/USD/EUR/GBP/JPY, INDIAN/INTERNATIONAL, true/false, 80, ZEPHYR/KORE/PUCK/AOEDE/CHARON).")
                    ),
                required = listOf("key", "value")
            )
        )

        arr.put(
            fn(
                name = "manage_home_widgets",
                description = "Shows, hides, reorders, or resets the Home overview widgets.",
                properties = JSONObject()
                    .put("action", enumProp("Action to perform.", listOf("SHOW", "HIDE", "MOVE_UP", "MOVE_DOWN", "RESET")))
                    .put(
                        "widget",
                        enumProp(
                            "Widget name (optional for RESET).",
                            listOf(
                                "TOTAL_BALANCE", "MONTHLY_INCOME_EXPENSE",
                                "WEEKLY_SPENDING_OVERVIEW", "BUDGET_PROGRESS", "RECENT_TRANSACTIONS"
                            )
                        )
                    ),
                required = listOf("action")
            )
        )

        // --- NAVIGATION, SYSTEM ACTIONS & EXIT ---
        arr.put(
            fn(
                name = "navigate_app",
                description = "Navigates to a tab or tool and auto-minimizes voice into a floating live pill so conversation continues.",
                properties = JSONObject()
                    .put(
                        "screen",
                        enumProp(
                            "Target tab or tool.",
                            listOf("home", "activity", "budgets", "analytics", "profile", "upi_pay", "scan_qr", "scan_receipt", "manual_add", "family_chat", "family_manage")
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
                name = "run_app_action",
                description = "Triggers an app action such as syncing cloud, clearing filters, AI coach advice, opening/closing sheets, or minimizing voice.",
                properties = JSONObject()
                    .put(
                        "action",
                        enumProp(
                            "Action identifier.",
                            listOf(
                                "sync_now", "clear_filters", "generate_ai_advice", "check_updates",
                                "open_widget_customizer", "open_export", "open_backup",
                                "open_family_manage", "open_family_chat", "open_api_key_settings",
                                "pin_voice_widget", "minimize_voice", "close_current_modal"
                            )
                        )
                    ),
                required = listOf("action")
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

        arr.put(
            fn(
                name = "end_voice_session",
                description = "Gracefully ends the voice assistant after speaking a brief farewell. Set close_app=true only when the user asks to close the entire Zenith app.",
                properties = JSONObject()
                    .put("close_app", JSONObject().put("type", "BOOLEAN").put("description", "True to close the entire Zenith app cleanly via finishAndRemoveTask()."))
                    .put("reason", enumProp("Optional reason.", listOf("bye", "close_voice", "close_app")))
            )
        )

        return arr
    }

    fun humanLabelForTool(toolName: String): String = when (toolName) {
        "get_financial_summary" -> "Checking your balance…"
        "get_category_breakdown" -> "Building spending chart…"
        "search_transactions" -> "Searching transactions…"
        "get_budgets_status" -> "Checking budgets…"
        "get_savings_goals" -> "Checking savings goals…"
        "get_upcoming_bills" -> "Checking upcoming bills…"
        "get_family_breakdown" -> "Building family chart…"
        "log_transaction" -> "Logging transaction…"
        "edit_transaction" -> "Updating transaction…"
        "delete_transaction" -> "Preparing delete…"
        "set_budget" -> "Updating budget…"
        "manage_savings_goal" -> "Updating goal…"
        "add_bill_reminder" -> "Adding bill reminder…"
        "update_bill_reminder" -> "Updating bill reminder…"
        "mark_bill_paid" -> "Marking bill paid…"
        "manage_category" -> "Updating categories…"
        "get_app_settings" -> "Reading settings…"
        "update_app_setting" -> "Applying setting…"
        "manage_home_widgets" -> "Updating widgets…"
        "undo_last_transaction" -> "Preparing undo…"
        "navigate_app" -> "Navigating & minimizing…"
        "run_app_action" -> "Running action…"
        "set_balance_privacy" -> "Updating privacy…"
        "switch_ledger_mode" -> "Switching vault…"
        "end_voice_session" -> "Closing gracefully…"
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
