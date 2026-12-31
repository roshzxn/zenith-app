package com.zenith.app.data.upi

import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.models.TransactionType
import kotlinx.coroutines.withTimeoutOrNull

enum class CategoryPredictionSource {
    LEARNED_RULE,
    MCC_CODE,
    KEYWORD_RULE,
    AI_MODEL,
    DEFAULT
}

data class TypedCategoryPrediction(
    val category: String,
    val source: CategoryPredictionSource,
    val normalizedTitle: String? = null,
    val reason: String = ""
)

data class AnalyzedUpiResult(
    val cleanTitle: String,
    val merchantName: String,
    val suggestedCategory: String,
    val source: CategoryPredictionSource,
    val reason: String
)

/**
 * Unified intelligence layer for:
 * 1) Real-time category detection as users type expense/income titles.
 * 2) Post-payment analysis when returning from Google Pay or other UPI apps.
 */
object UpiTransactionIntelligence {

    private val MCC_CATEGORY_MAP: Map<String, String> = mapOf(
        // Food & Dining
        "5812" to "Food & Dining",
        "5813" to "Food & Dining",
        "5814" to "Food & Dining",
        "5462" to "Food & Dining",
        "5441" to "Food & Dining",
        // Groceries & Shopping
        "5411" to "Shopping",
        "5499" to "Shopping",
        "5311" to "Shopping",
        "5331" to "Shopping",
        "5651" to "Shopping",
        "5691" to "Shopping",
        "5732" to "Shopping",
        "5942" to "Shopping",
        "5999" to "Shopping",
        // Transportation & Fuel
        "5541" to "Transportation",
        "5542" to "Transportation",
        "4111" to "Transportation",
        "4112" to "Transportation",
        "4121" to "Transportation",
        "4131" to "Transportation",
        "4784" to "Transportation",
        "7523" to "Transportation",
        // Travel
        "4511" to "Travel",
        "7011" to "Travel",
        "4722" to "Travel",
        // Bills & Utilities
        "4814" to "Bills & Utilities",
        "4816" to "Bills & Utilities",
        "4899" to "Bills & Utilities",
        "4900" to "Bills & Utilities",
        // Healthcare
        "5912" to "Healthcare",
        "8011" to "Healthcare",
        "8021" to "Healthcare",
        "8062" to "Healthcare",
        "8071" to "Healthcare",
        // Entertainment
        "7832" to "Entertainment",
        "7922" to "Entertainment",
        "7996" to "Entertainment",
        "7999" to "Entertainment",
        // Education
        "8211" to "Education",
        "8220" to "Education",
        "8249" to "Education",
        "8299" to "Education",
        // Personal Care
        "7230" to "Personal Care",
        "7298" to "Personal Care",
        // Investments
        "6211" to "Investments"
    )

    private val EXTRA_EXPENSE_KEYWORDS: List<Pair<String, String>> = listOf(
        // Food & Dining
        "breakfast" to "Food & Dining", "lunch" to "Food & Dining", "dinner" to "Food & Dining",
        "brunch" to "Food & Dining", "snack" to "Food & Dining", "snacks" to "Food & Dining",
        "dosa" to "Food & Dining", "idli" to "Food & Dining", "meals" to "Food & Dining",
        "parotta" to "Food & Dining", "juice" to "Food & Dining", "ice cream" to "Food & Dining",
        "kfc" to "Food & Dining", "subway" to "Food & Dining", "burger king" to "Food & Dining",
        "a2b" to "Food & Dining", "saravana" to "Food & Dining", "haldiram" to "Food & Dining",
        "mess" to "Food & Dining", "tiffin" to "Food & Dining", "canteen" to "Food & Dining",
        // Transportation
        "cab" to "Transportation", "taxi" to "Transportation", "bus" to "Transportation",
        "train" to "Transportation", "metro" to "Transportation", "petrol" to "Transportation",
        "diesel" to "Transportation", "fuel" to "Transportation", "parking" to "Transportation",
        "toll" to "Transportation", "fastag" to "Transportation", "service" to "Transportation",
        "puncture" to "Transportation", "rickshaw" to "Transportation", "flight" to "Transportation",
        // Shopping
        "grocer" to "Shopping", "vegetable" to "Shopping", "fruit" to "Shopping",
        "dmart" to "Shopping", "d-mart" to "Shopping", "supermarket" to "Shopping",
        "reliance" to "Shopping", "clothes" to "Shopping", "shirt" to "Shopping",
        "shoes" to "Shopping", "electronics" to "Shopping", "stationery" to "Education",
        "provision" to "Shopping", "maligai" to "Shopping", "kadai" to "Shopping",
        // Bills & Utilities
        "electric" to "Bills & Utilities", "eb bill" to "Bills & Utilities",
        "tneb" to "Bills & Utilities", "bescom" to "Bills & Utilities",
        "water" to "Bills & Utilities", "gas" to "Bills & Utilities",
        "cylinder" to "Bills & Utilities", "wifi" to "Bills & Utilities",
        "broadband" to "Bills & Utilities", "internet" to "Bills & Utilities",
        "recharge" to "Bills & Utilities", "mobile bill" to "Bills & Utilities",
        "postpaid" to "Bills & Utilities", "dth" to "Bills & Utilities",
        // Housing & Rent
        "rent" to "Housing & Rent", "vaadagai" to "Housing & Rent", "maintenance" to "Housing & Rent",
        "deposit" to "Housing & Rent", "hostel" to "Housing & Rent",
        // Healthcare
        "medicine" to "Healthcare", "marundhu" to "Healthcare", "tablet" to "Healthcare",
        "doctor" to "Healthcare", "clinic" to "Healthcare", "hospital" to "Healthcare",
        "pharmacy" to "Healthcare", "medical" to "Healthcare", "dentist" to "Healthcare",
        "scan" to "Healthcare", "gym" to "Healthcare", "fitness" to "Healthcare",
        // Entertainment & Subscriptions
        "movie" to "Entertainment", "cinema" to "Entertainment", "ticket" to "Entertainment",
        "netflix" to "Subscriptions", "spotify" to "Subscriptions", "youtube" to "Subscriptions",
        "hotstar" to "Subscriptions", "prime" to "Subscriptions", "icloud" to "Subscriptions",
        "chatgpt" to "Subscriptions", "subscription" to "Subscriptions",
        // Education
        "book" to "Education", "tuition" to "Education", "school" to "Education",
        "college" to "Education", "course" to "Education", "udemy" to "Education",
        "coursera" to "Education", "exam" to "Education",
        // Personal Care
        "haircut" to "Personal Care", "salon" to "Personal Care", "grooming" to "Personal Care",
        "parlour" to "Personal Care", "spa" to "Personal Care", "cosmetic" to "Personal Care",
        // Travel
        "hotel" to "Travel", "resort" to "Travel", "trip" to "Travel",
        "airfare" to "Travel", "oyo" to "Travel", "airbnb" to "Travel",
        // Investments
        "sip" to "Investments", "mutual fund" to "Investments", "stock" to "Investments",
        "zerodha" to "Investments", "groww" to "Investments", "gold" to "Investments"
    )

    private val INCOME_KEYWORDS: List<Pair<String, String>> = listOf(
        "salary" to "Salary & Income",
        "sambalam" to "Salary & Income",
        "payroll" to "Salary & Income",
        "stipend" to "Salary & Income",
        "bonus" to "Salary & Income",
        "allowance" to "Salary & Income",
        "freelance" to "Freelance / Business",
        "consulting" to "Freelance / Business",
        "client" to "Freelance / Business",
        "invoice" to "Freelance / Business",
        "business" to "Freelance / Business",
        "dividend" to "Investments",
        "interest" to "Investments",
        "cashback" to "Investments",
        "profit" to "Investments",
        "refund" to "Other",
        "reimburse" to "Other"
    )

    fun mapMerchantCategoryCode(mcc: String?): String? {
        val code = mcc?.trim()?.takeIf { it.length == 4 } ?: return null
        return MCC_CATEGORY_MAP[code]
    }

    fun cleanMerchantDisplayName(raw: String, vpa: String? = null): String {
        val trimmed = raw.trim()
        val stripped = trimmed
            .replace(Regex("""^(?:upi|imps|neft|rtgs)[/:\-\s]+\d*[/:\-\s]*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:payment\s+received\s+from|received\s+from|paid\s+to|sent\s+to|credited\s+by|debited\s+by)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:in|to|from)\s+your\s+[a-z0-9\s]*(?:a/c|ac|acct|account|bank|kotak|hdfc|icici|sbi|axis|bob|pnb).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:a/c|ac|acct)\s*(?:no\.?)?\s*[x*]*\d{2,}.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:via|using|through)\s+(?:gpay|google pay|phonepe|paytm|bhim|upi).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:on|ref|utr|rrn)\s*[:#]?\s*[a-z0-9]{6,}.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '/', '-', ':', '.', ',')
        val formatted = if (stripped.length >= 2 && !stripped.equals("Merchant", ignoreCase = true) && !stripped.equals("UPI Payment", ignoreCase = true)) {
            val isAllCapsShout = stripped.length >= 4 && stripped == stripped.uppercase() && stripped.any { it.isLetter() }
            if (isAllCapsShout) {
                stripped.lowercase().split(" ").joinToString(" ") { w ->
                    w.replaceFirstChar { c -> c.uppercase() }
                }
            } else {
                stripped
            }
        } else null
        if (formatted != null) return formatted
        if (!vpa.isNullOrBlank()) {
            val handle = vpa.substringBefore("@").replace(".", " ").replace("_", " ").trim()
            if (handle.length >= 2) {
                return handle.split(" ").joinToString(" ") { w ->
                    w.replaceFirstChar { c -> c.uppercase() }
                }
            }
        }
        return trimmed.ifBlank { "UPI Payment" }
    }

    /**
     * Synchronous 0ms category detector for real-time typing inside AddTransactionDialog / UPI forms.
     */
    fun predictCategoryForTypedExpense(
        title: String,
        note: String = "",
        type: TransactionType = TransactionType.EXPENSE,
        availableCategories: List<String> = emptyList()
    ): TypedCategoryPrediction {
        val cleanTitle = title.trim()
        val combined = "$cleanTitle ${note.trim()}".trim()
        if (combined.length < 2) {
            val defaultCat = if (type == TransactionType.INCOME) "Salary & Income" else "Food & Dining"
            return TypedCategoryPrediction(
                category = matchAvailableCategory(defaultCat, availableCategories),
                source = CategoryPredictionSource.DEFAULT
            )
        }

        // 1. User's own learned rules always win
        MerchantCategoryRules.resolve(cleanTitle, null)?.let { learned ->
            return TypedCategoryPrediction(
                category = matchAvailableCategory(learned, availableCategories),
                source = CategoryPredictionSource.LEARNED_RULE,
                reason = "Learned from your history"
            )
        }

        val lower = combined.lowercase()

        // 2. Custom category name direct match (e.g. user added "Pets" and typed "Pets food")
        availableCategories.firstOrNull { custom ->
            custom.isNotBlank() &&
                !custom.equals("Other", ignoreCase = true) &&
                lower.contains(custom.lowercase())
        }?.let { directMatch ->
            return TypedCategoryPrediction(
                category = directMatch,
                source = CategoryPredictionSource.KEYWORD_RULE,
                reason = "Matches category name"
            )
        }

        // 3. Income-specific keywords when Income tab is active
        if (type == TransactionType.INCOME) {
            INCOME_KEYWORDS.firstOrNull { (kw, _) -> lower.contains(kw) }?.let { (_, cat) ->
                return TypedCategoryPrediction(
                    category = matchAvailableCategory(cat, availableCategories),
                    source = CategoryPredictionSource.KEYWORD_RULE,
                    reason = "Income keyword"
                )
            }
            return TypedCategoryPrediction(
                category = matchAvailableCategory("Salary & Income", availableCategories),
                source = CategoryPredictionSource.DEFAULT
            )
        }

        // 4. Deterministic UPI parser merchant dictionary
        val parserHit = UpiNotificationParser.predictCategory(cleanTitle, note, null)
        if (parserHit != "Other") {
            return TypedCategoryPrediction(
                category = matchAvailableCategory(parserHit, availableCategories),
                source = CategoryPredictionSource.KEYWORD_RULE,
                reason = "Merchant / keyword match"
            )
        }

        // 5. Extended everyday & Tanglish expense keywords
        EXTRA_EXPENSE_KEYWORDS.firstOrNull { (kw, _) ->
            if (kw.length <= 4 && kw.all { it.isLetterOrDigit() }) {
                Regex("""\b${Regex.escape(kw)}\b""").containsMatchIn(lower)
            } else {
                lower.contains(kw)
            }
        }?.let { (_, cat) ->
            return TypedCategoryPrediction(
                category = matchAvailableCategory(cat, availableCategories),
                source = CategoryPredictionSource.KEYWORD_RULE,
                reason = "Expense keyword match"
            )
        }

        return TypedCategoryPrediction(
            category = matchAvailableCategory("Other", availableCategories),
            source = CategoryPredictionSource.DEFAULT
        )
    }

    /**
     * Debounced AI refinement for typed descriptions that didn't match a specific local rule.
     */
    suspend fun refineTypedCategoryWithAi(
        title: String,
        note: String = "",
        type: TransactionType = TransactionType.EXPENSE,
        availableCategories: List<String> = emptyList()
    ): TypedCategoryPrediction {
        val local = predictCategoryForTypedExpense(title, note, type, availableCategories)
        if (local.source != CategoryPredictionSource.DEFAULT || title.trim().length < 3) {
            return local
        }
        val ai = withTimeoutOrNull(2500L) {
            GeminiAiService.analyzeUpiTransaction(
                title = title,
                rawDescription = note,
                vpa = null,
                merchantCode = null,
                availableCategories = availableCategories,
                transactionType = type
            )
        } ?: return local

        if (ai.usedAi && ai.category.isNotBlank() && !ai.category.equals("Other", ignoreCase = true)) {
            return TypedCategoryPrediction(
                category = matchAvailableCategory(ai.category, availableCategories),
                source = CategoryPredictionSource.AI_MODEL,
                normalizedTitle = ai.cleanTitle,
                reason = ai.reason.ifBlank { "AI analyzed" }
            )
        }
        return local
    }

    /**
     * Full analysis pipeline for returned Google Pay / UPI transactions and notifications.
     */
    suspend fun analyzeUpiPayment(
        rawTitle: String,
        rawText: String = "",
        vpa: String? = null,
        merchantCode: String? = null,
        availableCategories: List<String> = emptyList(),
        isDebit: Boolean = true,
        allowAi: Boolean = true
    ): AnalyzedUpiResult {
        val cleanTitle = cleanMerchantDisplayName(rawTitle, vpa)
        val txnType = if (isDebit) TransactionType.EXPENSE else TransactionType.INCOME

        // 1. Learned Merchant / VPA Rule
        MerchantCategoryRules.resolve(cleanTitle, vpa)?.let { learned ->
            return AnalyzedUpiResult(
                cleanTitle = cleanTitle,
                merchantName = cleanTitle,
                suggestedCategory = matchAvailableCategory(learned, availableCategories),
                source = CategoryPredictionSource.LEARNED_RULE,
                reason = "Learned from your past categorization"
            )
        }

        // 2. NPCI Merchant Category Code (from QR / UPI intent)
        mapMerchantCategoryCode(merchantCode)?.let { mccCat ->
            return AnalyzedUpiResult(
                cleanTitle = cleanTitle,
                merchantName = cleanTitle,
                suggestedCategory = matchAvailableCategory(mccCat, availableCategories),
                source = CategoryPredictionSource.MCC_CODE,
                reason = "Merchant category code ($merchantCode)"
            )
        }

        // 3. Deterministic Parser / Extended Keywords
        val localPred = predictCategoryForTypedExpense(cleanTitle, rawText, txnType, availableCategories)
        if (localPred.source != CategoryPredictionSource.DEFAULT) {
            return AnalyzedUpiResult(
                cleanTitle = cleanTitle,
                merchantName = cleanTitle,
                suggestedCategory = localPred.category,
                source = localPred.source,
                reason = localPred.reason
            )
        }

        // 4. Gemini AI Classification (sanitized merchant/description only)
        if (allowAi) {
            val aiResult = withTimeoutOrNull(2500L) {
                GeminiAiService.analyzeUpiTransaction(
                    title = cleanTitle,
                    rawDescription = rawText,
                    vpa = vpa,
                    merchantCode = merchantCode,
                    availableCategories = availableCategories,
                    transactionType = txnType
                )
            }
            if (aiResult != null && aiResult.usedAi) {
                return AnalyzedUpiResult(
                    cleanTitle = aiResult.cleanTitle.ifBlank { cleanTitle },
                    merchantName = aiResult.merchantName.ifBlank { cleanTitle },
                    suggestedCategory = matchAvailableCategory(aiResult.category, availableCategories),
                    source = CategoryPredictionSource.AI_MODEL,
                    reason = aiResult.reason.ifBlank { "AI analyzed" }
                )
            }
        }

        val fallback = if (isDebit) "Other" else "Salary & Income"
        return AnalyzedUpiResult(
            cleanTitle = cleanTitle,
            merchantName = cleanTitle,
            suggestedCategory = matchAvailableCategory(fallback, availableCategories),
            source = CategoryPredictionSource.DEFAULT,
            reason = "Default category"
        )
    }

    private fun matchAvailableCategory(candidate: String, availableCategories: List<String>): String {
        if (availableCategories.isEmpty()) return candidate
        return availableCategories.firstOrNull { it.equals(candidate, ignoreCase = true) } ?: candidate
    }
}
