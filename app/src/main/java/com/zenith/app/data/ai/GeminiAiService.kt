package com.zenith.app.data.ai

import com.zenith.app.data.ai.live.TamilTransliterator
import com.zenith.app.data.models.FinanceScope
import com.zenith.app.data.models.TransactionType
import com.zenith.app.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ParsedVoiceExpense(
    val title: String,
    val amount: Double,
    val type: TransactionType = TransactionType.EXPENSE,
    val category: String = "Food & Dining",
    val paymentMethod: String = "UPI",
    val note: String = "",
    val scope: FinanceScope = FinanceScope.PERSONAL,
    val item: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
    val unitPrice: Double? = null,
    val requestId: String = java.util.UUID.randomUUID().toString()
)

data class ParsedReceiptItem(
    val name: String,
    val quantity: Double = 1.0,
    val unitPrice: Double = 0.0,
    val totalPrice: Double = 0.0
)

data class ParsedReceipt(
    val merchantName: String,
    val receiptNumber: String? = null,
    val totalAmount: Double,
    val subtotal: Double = 0.0,
    val discount: Double = 0.0,
    val tax: Double = 0.0,
    val category: String = "Shopping",
    val dateString: String = "Today",
    val timeString: String = "",
    val paymentMethod: String = "UPI",
    val itemsSummary: String = "",
    val items: List<ParsedReceiptItem> = emptyList(),
    val rawText: String = "",
    val extractionSource: String = "OCR"
)

data class AnalyzedUpiTransaction(
    val cleanTitle: String,
    val merchantName: String,
    val category: String,
    val reason: String = "",
    val usedAi: Boolean = false
)

// Maintained for backward compatibility
enum class VoiceAssistantIntent {
    LOG_TRANSACTION
}

data class VoiceAssistantResponse(
    val intent: VoiceAssistantIntent = VoiceAssistantIntent.LOG_TRANSACTION,
    val spokenText: String = "",
    val displayText: String = "",
    val parsedExpense: ParsedVoiceExpense? = null
)

object GeminiAiService {

    private fun resolveApiKey(): String = GeminiApiKeyStore.resolveActiveApiKey()

    /**
     * Parses a spoken or typed financial transaction command in English, Tanglish, or Tamil script.
     * Always outputs Title, Category, Payment Method, and Note strictly in clean English.
     */
    suspend fun parseVoiceCommand(prompt: String): ParsedVoiceExpense = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            return@withContext fallbackParseVoiceCommand(prompt)
        }
        try {
            val systemInstruction = """
                You are a domain-expert financial transaction parser for Zuppi CashFlow, an intelligent personal finance app.
                The user will provide a transaction command in English, Tamil script, or Romanized Tanglish (Tamil phrases written in English/Latin alphabet).
                
                PARSING RULES:
                1. Language: ALWAYS translate and output ALL JSON values (title, note, category, paymentMethod) strictly in clean, natural English. NEVER include any Tamil script characters (U+0B80-U+0BFF) in any output field.
                2. Transaction Type:
                   - "INCOME": salary, sambalam, freelance, varavu, stipend, bonus, cashback, dividend, received money, credited, refund, interest, allowance, profit, earned, or Tamil equivalents for salary/income/received/bonus/cashback/interest/profit.
                   - "EXPENSE": spent, paid, bought, purchase, ordered, bill, recharge, fee, rent, selavu, kuduthen, vanginen, kattinen, subscription, lent, gave, or Tamil equivalents for spent/paid/bought.
                3. Scope: Always output "PERSONAL".
                4. Title: Concise, clear standard English title (e.g., "Lunch", "Movie Tickets", "Monthly Salary", "House Rent", "Medicines", "Swiggy Order", "Rapido Ride", "Electricity Bill", "Groceries", "Tea & Snacks", "Petrol / Fuel", "Provisions & Groceries").
                5. Amount: Numeric value (e.g., 250.0). If no numeric amount is mentioned, output 0.0. Accurately convert numeric abbreviations, colloquial units, and spoken English/Tanglish/Tamil number words:
                   - "50k" -> 50000.0, "2.5k" -> 2500.0, "10k" -> 10000.0
                   - "1.5 lakh" / "1.5 lac" -> 150000.0, "1 crore" -> 10000000.0
                   - "500 rs" / "500 rupees" / "500 bucks" / "₹500" -> 500.0
                   - Spoken English: "hundred" -> 100.0, "two hundred" -> 200.0, "five hundred" -> 500.0, "one thousand" -> 1000.0, "two thousand" -> 2000.0, "ten thousand" -> 10000.0
                   - Romanized Tanglish numbers: "nooru" -> 100.0, "irunooru" -> 200.0, "munnooru" -> 300.0, "naanooru" -> 400.0, "ainooru" -> 500.0, "anju nooru" -> 500.0, "arunooru" -> 600.0, "elanooru" -> 700.0, "ennooru" -> 800.0, "thollaayiram" -> 900.0, "aayiram" -> 1000.0, "rendaayiram" / "rendu aayiram" -> 2000.0, "moonaayiram" -> 3000.0, "naalaayiram" -> 4000.0, "anjaayiram" / "anju aayiram" -> 5000.0, "pathaayiram" -> 10000.0, "iruvathaayiram" -> 20000.0, "ambathaayiram" -> 50000.0, "latcham" -> 100000.0.
                   - Also translate Tamil script number words accurately (hundreds, thousands, tens of thousands, lakhs, crores, and compound amounts).
                6. Category: Choose best from:
                   - "Food & Dining" (restaurants, delivery, cafes, tea, snacks, swiggy, zomato, chai, coffee, biryani, meals, breakfast, lunch, dinner)
                   - "Transportation" (fuel, petrol, diesel, cab, auto, bus, metro, train, flight, rapido, uber, ola, toll, parking, vehicle service)
                   - "Shopping" (groceries, clothing, electronics, ecommerce, blinkit, zepto, instamart, amazon, flipkart, dmart, provisions, maligai, vegetables, fruits)
                   - "Entertainment" (movies, cinema, streaming, ott, netflix, spotify, games, outings, hotstar, youtube)
                   - "Bills & Utilities" (electricity, water, gas, cylinder, wifi, internet, mobile recharge, dth, tneb, broadband)
                   - "Housing & Rent" (house rent, apartment maintenance, property tax, veetu vaadagai)
                   - "Healthcare" (medicines, pharmacy, doctor consultation, hospital, gym, wellness, marundhu, apollo)
                   - "Education" (school fees, college fees, books, courses, tuition, stationery)
                   - "Salary & Income" (salary, wages, freelance, bonus, consulting, stipend, allowance, sambalam)
                   - "Investments" (stocks, mutual funds, sip, crypto, gold, dividends, cashback, interest)
                   - "Other" (miscellaneous, gifts, donations, transfers)
                7. Payment Method: Choose best from ("UPI", "Cash", "Credit Card", "Debit Card", "Bank Transfer"). Default to "UPI".
                
                Return plain JSON only with keys: title, amount, type, category, paymentMethod, scope, note (ALL values strictly in English, zero Tamil script).
            """.trimIndent()
            val responseText = callGeminiApi(apiKey, systemInstruction, prompt)
            val jsonClean = responseText.replace("```json", "").replace("```", "").trim()
            val jsonObj = JSONObject(jsonClean)
            val fallback = fallbackParseVoiceCommand(prompt)
            val title = sanitizeToEnglishText(jsonObj.optString("title", "Voice Entry"), fallback.title)
            val amount = jsonObj.optDouble("amount", 0.0)
            val typeStr = jsonObj.optString("type", "EXPENSE")
            val type = if (typeStr.uppercase() == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE
            val category = sanitizeToEnglishText(
                jsonObj.optString("category", if (type == TransactionType.INCOME) "Salary & Income" else "Food & Dining"),
                fallback.category
            )
            val paymentMethod = sanitizeToEnglishText(jsonObj.optString("paymentMethod", "UPI"), fallback.paymentMethod)
            val scope = FinanceScope.PERSONAL
            val defaultNote = if (containsTamilScript(prompt)) "Voice entry (Tamil to English): $title" else prompt
            val note = sanitizeToEnglishText(jsonObj.optString("note", defaultNote), "Voice entry (Tamil to English): $title")

            if (amount > 0) {
                ParsedVoiceExpense(
                    title = title,
                    amount = amount,
                    type = type,
                    category = category,
                    paymentMethod = paymentMethod,
                    note = note,
                    scope = scope
                )
            } else {
                fallback
            }
        } catch (e: Exception) {
            fallbackParseVoiceCommand(prompt)
        }
    }

    private val TAMIL_SCRIPT_REGEX = Regex("""[\u0B80-\u0BFF]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val NUMBER_TOKEN_REGEX = Regex("""\b\d+(?:\.\d{1,2})?\b""")
    private val COMMA_IN_NUMBER_REGEX = Regex("""(?<=\d),(?=\d{2,3}\b)""")
    private val MULTIPLIER_REGEX = Regex("""(?:(?:[$₹€£]|rs\.?|rupees|rupee|rooba|roobai|rubai|rupay|inr|paid|spent|cost|of)\s*)?(\d+(?:\.\d+)?)\s*(k|thousand|lakh|lakhs|lac|lacs|crore|crores|cr)\b""", RegexOption.IGNORE_CASE)
    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?:[$₹€£]|rs\.?|rupees|rupee|inr)\s*(\d+(?:\.\d{1,2})?)|(\d+(?:\.\d{1,2})?)\s*(?:rs\.?|rupees|rupee|rooba|roobai|rubai|rupay|rupaa|inr|bucks)\b""",
        RegexOption.IGNORE_CASE
    )
    private val TAGGED_AMOUNT_REGEX = Regex(
        """(?:paid|spent|cost|amount|total|price|bill|gave|received|got|earned|credited)\s+(\d+(?:\.\d{1,2})?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val CLEAN_STOPWORDS_REGEX = Regex("""\b(spent|paid|bought|purchase|ordered|for|in|via|on|got|received|earned|credited|rs|rupees|rupee|rooba|roobai|rubai|rupay|rupaa|inr|bucks|upi|gpay|phonepe|paytm|cash|card|credit|debit|bank|transfer|online|selavu|varavu|panam|kaasu|rokkam|poten|potten|potachu|pannen|panninen|panniten|panren|adichen|aachu|aagiduchu|aayiduchu|kuduthen|kuduthan|kudutha|kuduthanga|vanginen|vaanginen|vangiten|kattinen|kattiten|eduthen|vanthuchu|vandhuchu|vanthathu|vandhadhu|kidaichathu|kedachathu|potanga|anupinanga|innaiku|inniki|netthu|naalaiku|today|yesterday|veetu|office|amma|appa|anna|akka|thambi|friend|frnd|bro|mama|ku|kku|ukku|ki|la|le|ah|nu|with|using|from|to|at|by|and|of|a|an|the|my|this|that)\b""")
    private val CLEAN_AMOUNT_REGEX = Regex("""\b\d+(?:\.\d+)?\s*(k|thousand|lakh|lakhs|lac|lacs|crore|crores|cr|bucks|rs|rupees|rupee|rooba|roobai|rubai|rupay|rupaa|inr)?\b""")
    private val CURRENCY_SYMBOL_REGEX = Regex("""[$₹€£]""")
    private val TANGLISH_SUFFIX_REGEX = Regex("""\b([a-z]{3,})(kku|ukku|ku|ki|la|le)\b""")
    private val COMPOUND_TANGLISH_AMOUNT_REGEX = Regex(
        """\b((?:rendu|moonu|naalu|anju|aaru|elu|ettu|oru)\s+)?(?:aayirathi|aayiram)\s+(ainooru|irunooru|munnooru|naanooru|arunooru|elanooru|ennooru|thollaayiram|nooru|ambadhu|iruvadhu|muppadhu|naappadhu|aruvadhu|eluvadhu|enbadhu|thonnooru)\b"""
    )
    private val COMPOUND_HUNDRED_TENS_REGEX = Regex(
        """\b(noothi|irunoothi|munnoothi|naanoothi|ainoothi|arunoothi|elunoothi|ennoothi|thollaayirathi)\s+(pathu|iruvadhu|muppadhu|naappadhu|ambadhu|aruvadhu|eluvadhu|enbadhu|thonnooru|pathinainju|anjhu|anju|pannerendu|iruvathi\s+anju|iruvathu\s+anju)\b"""
    )
    private val COMPOUND_EN_HUNDRED_REGEX = Regex(
        """\b(one|two|three|four|five|six|seven|eight|nine)?\s*hundred(?:\s+and)?\s+(ten|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)(?:\s+(five))?\b"""
    )

    fun containsTamilScript(text: String): Boolean = TAMIL_SCRIPT_REGEX.containsMatchIn(text)

    private fun normalizeTamilDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch.code in 0x0BE6..0x0BEF) {
                sb.append(('0'.code + (ch.code - 0x0BE6)).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Converts any Tamil Unicode numerals (\u0BE6..\u0BEF) to ASCII digits and strips
     * Tamil script characters (\u0B80..\u0BFF) so persisted titles and notes remain English-only.
     */
    internal fun sanitizeToEnglishText(raw: String, fallback: String = ""): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch.code) {
                in 0x0BE6..0x0BEF -> sb.append(('0'.code + (ch.code - 0x0BE6)).toChar())
                in 0x0B80..0x0BFF -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(WHITESPACE_REGEX, " ").trim().ifBlank { fallback }
    }

    suspend fun parseAudioCommand(audioBase64: String): ParsedVoiceExpense = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            return@withContext ParsedVoiceExpense(
                title = "Voice Entry",
                amount = 0.0,
                note = "Add your Gemini API key in Profile → Zuppi Live Voice & AI to enable audio transcription."
            )
        }
        val candidateModels = listOf("gemini-3.5-flash-lite", "gemini-flash-lite-latest")
        var lastCode = 0
        for (model in candidateModels) {
            var conn: HttpURLConnection? = null
            try {
                val systemInstruction = """
                    You are a financial transaction voice parser. The spoken audio may be in English, Tamil, or Tanglish.
                    Always transcribe/translate and output ALL fields strictly in clean English (zero Tamil script characters) into ONLY a JSON object:
                    - "title": concise English title (e.g. "Lunch", "Groceries", "Monthly Salary", "Petrol / Fuel")
                    - "amount": total amount as number (e.g. 250.0)
                    - "type": "EXPENSE" or "INCOME"
                    - "category": ("Food & Dining", "Transportation", "Shopping", "Entertainment", "Bills & Utilities", "Housing & Rent", "Healthcare", "Education", "Salary & Income", "Investments", "Other")
                    - "paymentMethod": ("UPI", "Cash", "Credit Card", "Debit Card", "Bank Transfer")
                    - "note": clean English summary of the spoken entry
                    Return plain JSON only without markdown formatting.
                """.trimIndent()

                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", apiKey)
                conn.doOutput = true
                conn.connectTimeout = 5000
                conn.readTimeout = 9000

                val requestPayload = JSONObject().apply {
                    put("systemInstruction", JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().apply { put("text", systemInstruction) }))
                    })
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.1)
                        put("maxOutputTokens", 256)
                        put("responseMimeType", "application/json")
                    })
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply {
                                put("inlineData", JSONObject().apply {
                                    put("mimeType", "audio/mp4")
                                    put("data", audioBase64)
                                })
                            })
                        })
                    }))
                }

                OutputStreamWriter(conn.outputStream).use { writer ->
                    writer.write(requestPayload.toString())
                    writer.flush()
                }

                lastCode = conn.responseCode
                if (lastCode == 200) {
                    val responseString = conn.inputStream.bufferedReader().use { it.readText() }
                    val respObj = JSONObject(responseString)
                    val candidates = respObj.optJSONArray("candidates")
                    val firstCandidate = candidates?.optJSONObject(0)
                    val content = firstCandidate?.optJSONObject("content")
                    val parts = content?.optJSONArray("parts")
                    var text = ""
                    if (parts != null) {
                        for (p in 0 until parts.length()) {
                            val partObj = parts.optJSONObject(p) ?: continue
                            val t = partObj.optString("text", "")
                            if (t.isNotBlank() && !partObj.optBoolean("thought", false)) {
                                text = t
                                break
                            }
                        }
                        if (text.isBlank() && parts.length() > 0) {
                            text = parts.optJSONObject(0)?.optString("text", "") ?: ""
                        }
                    }
                    val jsonClean = text.replace("```json", "").replace("```", "").trim()
                    val jsonObj = JSONObject(jsonClean)
                    val title = sanitizeToEnglishText(jsonObj.optString("title", "Voice Entry").ifBlank { "Voice Entry" }, "Voice Entry")
                    val amount = jsonObj.optDouble("amount", 0.0)
                    val typeStr = jsonObj.optString("type", "EXPENSE")
                    val type = if (typeStr.uppercase() == "INCOME") TransactionType.INCOME else TransactionType.EXPENSE
                    val defaultCat = if (type == TransactionType.INCOME) "Salary & Income" else "Food & Dining"
                    val category = sanitizeToEnglishText(jsonObj.optString("category", defaultCat), defaultCat)
                    val paymentMethod = sanitizeToEnglishText(jsonObj.optString("paymentMethod", "UPI"), "UPI")
                    val note = sanitizeToEnglishText(jsonObj.optString("note", ""), "Voice Entry: $title")

                    return@withContext ParsedVoiceExpense(
                        title = title,
                        amount = if (amount > 0 && amount.isFinite()) amount else 0.0,
                        type = type,
                        category = category,
                        paymentMethod = paymentMethod,
                        note = note
                    )
                } else if (lastCode == 404) {
                    continue
                } else if (lastCode == 400 || lastCode == 401 || lastCode == 403) {
                    android.util.Log.w("GeminiAiService", "Gemini audio auth/request error HTTP $lastCode on $model — failing fast")
                    break
                } else {
                    break
                }
            } catch (_: Exception) {
                // Retry next candidate model or fail gracefully below
            } finally {
                conn?.disconnect()
            }
        }
        return@withContext ParsedVoiceExpense(
            title = "Voice Entry",
            amount = 0.0,
            note = if (lastCode != 0 && lastCode != 200) {
                "Audio recognition failed (HTTP $lastCode). Enter amount manually or re-speak."
            } else {
                "Could not transcribe audio. Enter amount manually or re-speak."
            }
        )
    }

    private const val RECEIPT_EXTRACTION_SYSTEM_PROMPT = """
        You are a universal bill & receipt Vision/OCR extractor for a personal finance app.
        You read ALL types of bills:
        - Supermarket & grocery thermal receipts (English, Tamil, Hindi, regional or mixed languages)
        - Restaurant / cafe bills
        - GST / tax invoices
        - Electricity / water / gas / broadband / mobile utility bills
        - Medical / pharmacy / hospital bills
        - Fuel / petrol pump slips
        - Handwritten / crumpled / faded / folded bills
        - Bills with handwritten pen tick marks, checkmarks, circles, or slashes over quantities/prices (IGNORE pen marks!).

        Return ONLY a single valid JSON object (no markdown fences, no commentary):
        - "merchantName": concise store/vendor name translated or transliterated into clean ENGLISH letters (zero Tamil/regional script).
        - "receiptNumber": bill/invoice/receipt number string or null.
        - "dateString": bill date normalized to "dd-MM-yyyy" if visible, else "Today".
        - "timeString": time like "20:08" if visible, else "".
        - "category": best match from ("Food & Dining", "Shopping", "Transportation", "Bills & Utilities", "Healthcare", "Entertainment", "Housing & Rent", "Subscriptions", "Education", "Personal Care", "Other"). Use "Food & Dining" or "Shopping" for groceries.
        - "paymentMethod": ("UPI", "Cash", "Card", "Bank Transfer", "Other"). Default "Cash" for local cash-style retail slips if unspecified, else "UPI".
        - "subtotal": sum of line items' totalPrice as number.
        - "discount": explicit discount or savings total as number (0.0 if none printed; do NOT subtract MRP diff if item totalPrice already uses the billed rate).
        - "tax": tax / CGST+SGST / GST / VAT amount as number (0.0 if none).
        - "totalAmount": final printed grand total payable/paid as number (e.g. 1705.00).
        - "itemsSummary": concise 1-line English summary of top items.
        - "items": EVERY visible line item in order, as objects with:
            - "name": clean ENGLISH / Romanized item name including weight/size if printed (e.g. "Veera Sivaji Rice 10kg", "Meal Maker 200g", "Garlic 1/2kg"). NEVER output Tamil or non-Latin script characters.
            - "quantity": billed quantity as number (ignore pen ticks/slashes; e.g. 1.0, 2.0).
            - "unitPrice": BILLED unit rate (NOT MRP when both MRP and Rate columns exist) as number.
            - "totalPrice": billed line total amount column as number.
    """

    suspend fun parseReceiptImage(
        imageBase64: String,
        mimeType: String = "image/jpeg",
        ocrFallbackText: String = ""
    ): ParsedReceipt = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        if (apiKey.isBlank() || imageBase64.isBlank()) {
            return@withContext if (ocrFallbackText.isNotBlank()) {
                fallbackParseReceipt(ocrFallbackText).copy(extractionSource = "OFFLINE_OCR")
            } else {
                ParsedReceipt(
                    merchantName = "",
                    totalAmount = 0.0,
                    dateString = "Today",
                    itemsSummary = "Bill Photo",
                    rawText = ocrFallbackText,
                    extractionSource = "MANUAL_PHOTO"
                )
            }
        }
        try {
            val prompt = buildString {
                append("Extract EVERY field and ALL line items from this bill photo into the JSON schema. ")
                append("Translate or transliterate ALL regional/Tamil script into clean English letters only. ")
                append("Ensure this bill saves as ONE expense with full itemized details.")
                if (ocrFallbackText.isNotBlank()) {
                    append("\n\nOptional backup OCR text (may miss regional script):\n")
                    append(ocrFallbackText.take(2000))
                }
            }
            val responseText = callGeminiApi(
                apiKey = apiKey,
                systemInstruction = RECEIPT_EXTRACTION_SYSTEM_PROMPT.trimIndent(),
                promptText = prompt,
                maxTokens = 4096,
                inlineImageBase64 = imageBase64,
                inlineImageMimeType = mimeType,
                forceJsonMime = true,
                readTimeoutMs = 20000
            )
            val parsed = parseReceiptJson(
                responseText = responseText,
                rawText = ocrFallbackText,
                extractionSource = "VISION_AI"
            )
            if (parsed.totalAmount > 0.0 || parsed.items.isNotEmpty() || parsed.merchantName.isNotBlank()) {
                parsed
            } else if (ocrFallbackText.isNotBlank()) {
                fallbackParseReceipt(ocrFallbackText).copy(extractionSource = "OFFLINE_OCR")
            } else {
                ParsedReceipt(
                    merchantName = "",
                    totalAmount = 0.0,
                    dateString = "Today",
                    itemsSummary = "Bill Photo",
                    rawText = ocrFallbackText,
                    extractionSource = "MANUAL_PHOTO"
                )
            }
        } catch (e: Exception) {
            android.util.Log.w("GeminiAiService", "Vision receipt parse failed: ${e.javaClass.simpleName}")
            if (ocrFallbackText.isNotBlank()) {
                fallbackParseReceipt(ocrFallbackText).copy(extractionSource = "OFFLINE_OCR")
            } else {
                ParsedReceipt(
                    merchantName = "",
                    totalAmount = 0.0,
                    dateString = "Today",
                    itemsSummary = "Bill Photo",
                    rawText = "",
                    extractionSource = "MANUAL_PHOTO"
                )
            }
        }
    }

    suspend fun parseReceiptOcr(receiptText: String): ParsedReceipt = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            return@withContext fallbackParseReceipt(receiptText)
        }
        try {
            val responseText = callGeminiApi(
                apiKey = apiKey,
                systemInstruction = RECEIPT_EXTRACTION_SYSTEM_PROMPT.trimIndent(),
                promptText = receiptText,
                maxTokens = 2048,
                forceJsonMime = true,
                readTimeoutMs = 15000
            )
            parseReceiptJson(responseText, receiptText, extractionSource = "TEXT_AI")
        } catch (e: Exception) {
            fallbackParseReceipt(receiptText)
        }
    }

    internal fun parseReceiptJson(
        responseText: String,
        rawText: String,
        extractionSource: String = "TEXT_AI"
    ): ParsedReceipt {
        val jsonClean = responseText
            .replace("```json", "")
            .replace("```", "")
            .trim()
            .let { s ->
                val start = s.indexOf('{')
                val end = s.lastIndexOf('}')
                if (start >= 0 && end > start) s.substring(start, end + 1) else s
            }
        val jsonObj = JSONObject(jsonClean)

        fun cleanText(value: String): String =
            TamilTransliterator.sanitizeCaptionForUi(value.trim()).replace(Regex("""\s{2,}"""), " ").trim()

        val merchant = cleanText(jsonObj.optString("merchantName", "")).ifBlank { "Store Purchase" }
        val receiptNum = jsonObj.optString("receiptNumber", "")
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?.let(::cleanText)
            ?.ifBlank { null }
        val dateStr = cleanText(jsonObj.optString("dateString", "Today")).ifBlank { "Today" }
        val timeStr = cleanText(jsonObj.optString("timeString", ""))
        val category = cleanText(jsonObj.optString("category", "Shopping")).ifBlank { "Shopping" }
        val paymentMethod = cleanText(jsonObj.optString("paymentMethod", "UPI")).ifBlank { "UPI" }
        val subtotalRaw = jsonObj.optDouble("subtotal", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val discount = jsonObj.optDouble("discount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val tax = jsonObj.optDouble("tax", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val totalRaw = jsonObj.optDouble("totalAmount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0

        val itemsList = mutableListOf<ParsedReceiptItem>()
        val itemsArray = jsonObj.optJSONArray("items")
        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val itemObj = itemsArray.optJSONObject(i) ?: continue
                val name = cleanText(itemObj.optString("name", "")).ifBlank { "Item ${i + 1}" }
                val qty = itemObj.optDouble("quantity", 1.0).takeIf { !it.isNaN() && it > 0.0 } ?: 1.0
                val unitPriceRaw = itemObj.optDouble("unitPrice", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
                val lineTotalRaw = itemObj.optDouble("totalPrice", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
                val lineTotal = if (lineTotalRaw > 0.0) lineTotalRaw else qty * unitPriceRaw
                val unitPrice = if (unitPriceRaw > 0.0) unitPriceRaw else if (qty > 0.0) lineTotal / qty else lineTotal
                itemsList.add(ParsedReceiptItem(name, qty, unitPrice, lineTotal))
            }
        }

        val itemsSum = itemsList.sumOf { it.totalPrice }
        val total = if (totalRaw > 0.0) totalRaw else (itemsSum - discount + tax).coerceAtLeast(0.0)
        val subtotal = if (subtotalRaw > 0.0) subtotalRaw else if (itemsSum > 0.0) itemsSum else total
        val itemsSummary = cleanText(jsonObj.optString("itemsSummary", ""))
            .ifBlank { itemsList.take(4).joinToString(", ") { it.name } }

        return ParsedReceipt(
            merchantName = merchant,
            receiptNumber = receiptNum,
            totalAmount = total,
            subtotal = subtotal,
            discount = discount,
            tax = tax,
            category = category,
            dateString = dateStr,
            timeString = timeStr,
            paymentMethod = paymentMethod,
            itemsSummary = itemsSummary,
            items = itemsList,
            rawText = rawText,
            extractionSource = extractionSource
        )
    }

    internal fun fallbackParseReceipt(rawText: String): ParsedReceipt {
        fun cleanText(value: String): String =
            TamilTransliterator.sanitizeCaptionForUi(value.trim()).replace(Regex("""\s{2,}"""), " ").trim()

        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
        val merchantRaw = lines.firstOrNull { line ->
            val lower = line.lowercase(Locale.US)
            line.length > 2 &&
                !lower.startsWith("date") &&
                !lower.startsWith("time") &&
                !lower.startsWith("bill") &&
                !lower.startsWith("invoice") &&
                !lower.startsWith("mob") &&
                !lower.startsWith("ph") &&
                !lower.startsWith("gst") &&
                line.any { it.isLetter() }
        } ?: "Store Purchase"
        val merchant = cleanText(merchantRaw).ifBlank { "Store Purchase" }

        val receiptNoRegex = Regex("""(?:bill\s*no|invoice\s*no|inv\s*no|receipt\s*no|bill\s*#|inv\s*#)[\s.:]*([A-Za-z0-9/\-_]+)""", RegexOption.IGNORE_CASE)
        val receiptNumber = receiptNoRegex.find(rawText)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }

        val grandTotalRegex = Regex("""(?:grand\s*total|total\s*amount|bill\s*amount|amount\s*paid|net\s*payable|net\s*amount|total\s*paid|total)[\s:]*[$₹€£Rs.]*\s*(\d+(?:,\d{3})*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
        val grandMatch = grandTotalRegex.findAll(rawText).lastOrNull()
        val detectedTotal = grandMatch?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: run {
            val numbers = Regex("""\d+\.\d{2}""").findAll(rawText).mapNotNull { it.value.toDoubleOrNull() }.toList()
            numbers.maxOrNull() ?: 0.0
        }

        val subtotalRegex = Regex("""(?:subtotal|sub\s*total|sub-total)[\s:]*[$₹€£Rs.]*\s*(\d+(?:,\d{3})*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
        val subtotal = subtotalRegex.find(rawText)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: detectedTotal

        val taxRegex = Regex("""(?:tax|gst|cgst|sgst|vat)[\s:]*[$₹€£Rs.]*\s*(\d+(?:,\d{3})*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
        val tax = taxRegex.find(rawText)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0

        val discountRegex = Regex("""(?:discount|disc|saved|savings)[\s:]*[$₹€£Rs.]*\s*(\d+(?:,\d{3})*(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
        val discount = discountRegex.find(rawText)?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: 0.0

        val dateRegex = Regex("""\b(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}[/-]\d{1,2}[/-]\d{1,2})\b""")
        val detectedDate = dateRegex.find(rawText)?.value ?: "Today"

        val timeRegex = Regex("""\b(\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AaPp][Mm])?)\b""")
        val detectedTime = timeRegex.find(rawText)?.value ?: ""

        // Best-effort offline line-item parser for tabular bills
        val skipKeywords = listOf("total", "subtotal", "tax", "gst", "cgst", "sgst", "vat", "discount", "round", "balance", "change", "cash", "upi", "card", "bill no", "invoice", "mob", "phone", "date", "time", "mrp", "qty", "rate", "amount", "items")
        val itemRowRegex = Regex("""^(?:\d+\s*[.)]?\s+)?([A-Za-z][A-Za-z0-9\s\-./()&]{1,42}?)\s+(\d+(?:\.\d{1,2})?)\s+(\d+(?:\.\d{1,2})?)\s+(\d+(?:\.\d{1,2})?)$""")
        val simpleItemRegex = Regex("""^(?:\d+\s*[.)]?\s+)?([A-Za-z][A-Za-z0-9\s\-./()&]{2,36}?)\s{1,}\$?[₹€£]?\s*(\d+\.\d{2})$""")
        val parsedItems = mutableListOf<ParsedReceiptItem>()
        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            if (skipKeywords.any { lower.contains(it) }) continue
            val m4 = itemRowRegex.matchEntire(line)
            if (m4 != null) {
                val name = cleanText(m4.groupValues[1])
                val qty = m4.groupValues[2].toDoubleOrNull() ?: 1.0
                val rate = m4.groupValues[3].toDoubleOrNull() ?: 0.0
                val amt = m4.groupValues[4].toDoubleOrNull() ?: (qty * rate)
                if (name.length >= 2 && amt > 0.0 && qty in 0.01..999.0) {
                    parsedItems.add(ParsedReceiptItem(name, qty, rate, amt))
                    continue
                }
            }
            val m2 = simpleItemRegex.matchEntire(line)
            if (m2 != null) {
                val name = cleanText(m2.groupValues[1])
                val amt = m2.groupValues[2].toDoubleOrNull() ?: 0.0
                if (name.length >= 2 && amt > 0.0 && amt < (detectedTotal.takeIf { it > 0 } ?: Double.MAX_VALUE) * 1.01) {
                    parsedItems.add(ParsedReceiptItem(name, 1.0, amt, amt))
                }
            }
        }

        val category = when {
            rawText.contains("restaurant", ignoreCase = true) || rawText.contains("cafe", ignoreCase = true) ||
                rawText.contains("kitchen", ignoreCase = true) || rawText.contains("bistro", ignoreCase = true) ||
                rawText.contains("hotel", ignoreCase = true) || rawText.contains("bakery", ignoreCase = true) -> "Food & Dining"
            rawText.contains("electricity", ignoreCase = true) || rawText.contains("broadband", ignoreCase = true) ||
                rawText.contains("bescom", ignoreCase = true) || rawText.contains("tneb", ignoreCase = true) ||
                rawText.contains("water", ignoreCase = true) || rawText.contains("recharge", ignoreCase = true) -> "Bills & Utilities"
            rawText.contains("fuel", ignoreCase = true) || rawText.contains("petrol", ignoreCase = true) ||
                rawText.contains("diesel", ignoreCase = true) || rawText.contains("hpcl", ignoreCase = true) ||
                rawText.contains("bpcl", ignoreCase = true) || rawText.contains("indianoil", ignoreCase = true) -> "Transportation"
            rawText.contains("pharmacy", ignoreCase = true) || rawText.contains("medical", ignoreCase = true) ||
                rawText.contains("clinic", ignoreCase = true) || rawText.contains("hospital", ignoreCase = true) ||
                rawText.contains("apollo", ignoreCase = true) || rawText.contains("medplus", ignoreCase = true) -> "Healthcare"
            else -> "Shopping"
        }

        val paymentMethod = when {
            rawText.contains("upi", ignoreCase = true) || rawText.contains("gpay", ignoreCase = true) ||
                rawText.contains("phonepe", ignoreCase = true) || rawText.contains("paytm", ignoreCase = true) -> "UPI"
            rawText.contains("cash", ignoreCase = true) -> "Cash"
            rawText.contains("card", ignoreCase = true) || rawText.contains("visa", ignoreCase = true) ||
                rawText.contains("mastercard", ignoreCase = true) -> "Card"
            else -> "UPI"
        }

        return ParsedReceipt(
            merchantName = merchant,
            receiptNumber = receiptNumber,
            totalAmount = detectedTotal,
            subtotal = if (subtotal > 0) subtotal else parsedItems.sumOf { it.totalPrice }.takeIf { it > 0 } ?: detectedTotal,
            discount = discount,
            tax = tax,
            category = category,
            dateString = detectedDate,
            timeString = detectedTime,
            paymentMethod = paymentMethod,
            itemsSummary = parsedItems.take(4).joinToString(", ") { it.name }.ifBlank { "Scanned Purchase" },
            items = parsedItems,
            rawText = rawText,
            extractionSource = "OFFLINE_OCR"
        )
    }

    /**
     * Analyzes a returned Google Pay / UPI payment or typed expense title/description using
     * Gemini AI (with strict privacy redaction and fast local fallback) to normalize noisy
     * merchant strings and assign the best matching user category.
     */
    suspend fun analyzeUpiTransaction(
        title: String,
        rawDescription: String,
        vpa: String? = null,
        merchantCode: String? = null,
        availableCategories: List<String> = emptyList(),
        transactionType: TransactionType = TransactionType.EXPENSE
    ): AnalyzedUpiTransaction = withContext(Dispatchers.IO) {
        val cleanedLocalTitle = sanitizeMerchantDisplay(title)
        val fallbackCategory = localCategorizeHint("$cleanedLocalTitle $rawDescription ${vpa.orEmpty()}", transactionType, availableCategories)

        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            return@withContext AnalyzedUpiTransaction(
                cleanTitle = cleanedLocalTitle.ifBlank { title.ifBlank { "UPI Payment" } },
                merchantName = cleanedLocalTitle.ifBlank { title },
                category = fallbackCategory,
                reason = "Local pattern match",
                usedAi = false
            )
        }

        val sanitizedText = sanitizePaymentTextForAi("$title ${rawDescription.take(220)}")
        val sanitizedVpa = vpa?.substringBefore("@")?.take(32)?.let { "$it@${vpa.substringAfter("@", "")}" } ?: ""
        val allowedList = if (availableCategories.isNotEmpty()) {
            availableCategories.distinct()
        } else {
            listOf(
                "Food & Dining", "Transportation", "Shopping", "Bills & Utilities",
                "Entertainment", "Healthcare", "Housing & Rent", "Education",
                "Subscriptions", "Personal Care", "Travel", "Investments",
                "Salary & Income", "Freelance / Business", "Other"
            )
        }

        try {
            val systemInstruction = """
                You are a financial transaction classifier for Zuppi CashFlow.
                Given a payment title/merchant or typed expense description, return ONLY a plain JSON object:
                - "cleanTitle": short, readable merchant or expense title in English (e.g., "Swiggy", "Apollo Pharmacy", "Shell Fuel", "Coffee & Snacks"). Remove noisy prefixes like "UPI/12345/" or bank codes.
                - "merchantName": concise merchant/payee name.
                - "category": MUST be one of: ${allowedList.joinToString(", ") { "\"$it\"" }}
                - "reason": 2-4 word explanation (e.g., "Coffee shop merchant").
                Transaction type: ${transactionType.name}.
                Return plain JSON only without markdown.
            """.trimIndent()
            val prompt = buildString {
                append("Input: ").append(sanitizedText)
                if (sanitizedVpa.isNotBlank()) append("\nVPA handle: ").append(sanitizedVpa)
                if (!merchantCode.isNullOrBlank()) append("\nMCC: ").append(merchantCode)
            }
            val responseText = callGeminiApi(apiKey, systemInstruction, prompt, maxTokens = 128)
            val jsonClean = responseText.replace("```json", "").replace("```", "").trim()
            val obj = JSONObject(jsonClean)
            val aiTitle = obj.optString("cleanTitle", "").trim().ifBlank { cleanedLocalTitle }
            val aiMerchant = obj.optString("merchantName", "").trim().ifBlank { aiTitle }
            val rawCat = obj.optString("category", "").trim()
            val matchedCat = allowedList.firstOrNull { it.equals(rawCat, ignoreCase = true) } ?: fallbackCategory
            val reason = obj.optString("reason", "AI categorized").trim()
            AnalyzedUpiTransaction(
                cleanTitle = aiTitle.ifBlank { title },
                merchantName = aiMerchant.ifBlank { aiTitle },
                category = matchedCat,
                reason = reason,
                usedAi = true
            )
        } catch (_: Exception) {
            AnalyzedUpiTransaction(
                cleanTitle = cleanedLocalTitle.ifBlank { title.ifBlank { "UPI Payment" } },
                merchantName = cleanedLocalTitle.ifBlank { title },
                category = fallbackCategory,
                reason = "Local fallback",
                usedAi = false
            )
        }
    }

    internal fun sanitizePaymentTextForAi(text: String): String {
        return text
            .replace(Regex("""\b\d{8,}\b"""), "[REF]")
            .replace(Regex("""\b(?:avl\.?\s*bal|avbl\.?\s*bal|bal(?:ance)?)[:\s]*(?:₹|rs\.?|inr)?\s*[\d,.]+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\*{2,}\d{3,4}"""), "[ACCT]")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun sanitizeMerchantDisplay(raw: String): String {
        return raw
            .replace(Regex("""^(?:upi|imps|neft)[/:\-\s]+\d*[/:\-\s]*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:via|through|using)\s+(?:gpay|google pay|phonepe|paytm|upi).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '/', '-', ':')
    }

    private fun localCategorizeHint(
        combinedText: String,
        transactionType: TransactionType,
        availableCategories: List<String>
    ): String {
        val parsed = fallbackParseVoiceCommand(combinedText)
        val candidate = if (transactionType == TransactionType.INCOME) {
            if (parsed.type == TransactionType.INCOME) parsed.category else "Salary & Income"
        } else {
            val lower = combinedText.lowercase()
            var bestKey = ""
            var bestCat: String? = null
            for ((k, meta) in ENGLISH_ITEM_DICTIONARY) {
                val matched = if (k.length <= 5 && k.all { it.isLetterOrDigit() }) {
                    Regex("""\b${Regex.escape(k)}\b""").containsMatchIn(lower)
                } else {
                    lower.contains(k)
                }
                if (matched && k.length > bestKey.length) {
                    bestKey = k
                    bestCat = meta.category
                }
            }
            bestCat ?: "Other"
        }
        return availableCategories.firstOrNull { it.equals(candidate, ignoreCase = true) } ?: candidate
    }

    suspend fun getFinancialCoachAdvice(
        totalIncome: Double,
        totalExpense: Double,
        topExpenseCategory: String,
        currencySymbol: String = "₹"
    ): String = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        if (apiKey.isBlank()) {
            return@withContext "Aim to save at least 20% of your income each month. Keep non-essential expenses in $topExpenseCategory measured to build a strong savings cushion."
        }
        try {
            val systemInstruction = "You are an empathetic financial coach. Provide a concise, actionable 2-sentence piece of financial advice in English based on the user's spending."
            val prompt = "Monthly Income: $currencySymbol$totalIncome, Total Expenses: $currencySymbol$totalExpense, Top Expense Category: $topExpenseCategory. Give 2 crisp tips."
            val response = callGeminiApi(apiKey, systemInstruction, prompt)
            response.trim().ifBlank { "Track your recurring bills carefully and build an emergency fund of 3-6 months expenses." }
        } catch (e: Exception) {
            "Maintain a healthy balance by directing discretionary spending toward your savings goals."
        }
    }

    private fun callGeminiApi(
        apiKey: String,
        systemInstruction: String,
        promptText: String,
        maxTokens: Int = 128,
        inlineImageBase64: String? = null,
        inlineImageMimeType: String = "image/jpeg",
        forceJsonMime: Boolean = false,
        readTimeoutMs: Int = 9000
    ): String {
        // High-speed model order verified against active API endpoint (gemini-3.5-flash-lite delivers ~0.77s response time)
        val candidateModels = listOf("gemini-3.5-flash-lite", "gemini-flash-lite-latest")
        var lastError: Exception? = null

        for (model in candidateModels) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", apiKey)
                conn.doOutput = true
                conn.connectTimeout = 5000
                conn.readTimeout = readTimeoutMs

                val requestPayload = JSONObject().apply {
                    put("systemInstruction", JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().apply { put("text", systemInstruction) }))
                    })
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.1)
                        put("maxOutputTokens", maxTokens)
                        if (forceJsonMime) {
                            put("responseMimeType", "application/json")
                        }
                    })
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            if (!inlineImageBase64.isNullOrBlank()) {
                                put(JSONObject().apply {
                                    put("inlineData", JSONObject().apply {
                                        put("mimeType", inlineImageMimeType)
                                        put("data", inlineImageBase64)
                                    })
                                })
                            }
                            put(JSONObject().apply { put("text", promptText) })
                        })
                    }))
                }

                OutputStreamWriter(conn.outputStream).use { writer ->
                    writer.write(requestPayload.toString())
                    writer.flush()
                }

                if (conn.responseCode == 200) {
                    val responseString = conn.inputStream.bufferedReader().use { it.readText() }
                    val respObj = JSONObject(responseString)
                    val candidates = respObj.optJSONArray("candidates")
                    val firstCandidate = candidates?.optJSONObject(0)
                    val content = firstCandidate?.optJSONObject("content")
                    val parts = content?.optJSONArray("parts")
                    var textResult = ""
                    if (parts != null) {
                        for (p in 0 until parts.length()) {
                            val partObj = parts.optJSONObject(p) ?: continue
                            val t = partObj.optString("text", "")
                            if (t.isNotBlank() && !partObj.optBoolean("thought", false)) {
                                textResult = t
                                break
                            }
                        }
                        if (textResult.isBlank() && parts.length() > 0) {
                            textResult = parts.optJSONObject(0)?.optString("text", "") ?: ""
                        }
                    }
                    return textResult
                } else if (conn.responseCode == 404) {
                    continue
                } else if (conn.responseCode == 400 || conn.responseCode == 401 || conn.responseCode == 403) {
                    android.util.Log.w("GeminiAiService", "Gemini API auth/request error HTTP ${conn.responseCode} on $model — failing fast to offline parser")
                    throw RuntimeException("Gemini API error code: ${conn.responseCode}")
                } else {
                    lastError = RuntimeException("Gemini API error code: ${conn.responseCode}")
                }
            } catch (e: Exception) {
                lastError = e
            } finally {
                conn?.disconnect()
            }
        }
        throw lastError ?: RuntimeException("Gemini API request failed across all candidate models")
    }

    // --- Fast English Rule-Based Fallback Parser ---

    private data class ItemMeta(
        val standardName: String,
        val category: String,
        val defaultAmount: Double
    )

    private val ENGLISH_ITEM_DICTIONARY = mapOf(
        // Income & Investments
        "salary" to ItemMeta("Monthly Salary", "Salary & Income", 35000.0),
        "sambalam" to ItemMeta("Monthly Salary", "Salary & Income", 35000.0),
        "freelance" to ItemMeta("Freelance Payment", "Salary & Income", 10000.0),
        "bonus" to ItemMeta("Bonus", "Salary & Income", 5000.0),
        "stipend" to ItemMeta("Stipend", "Salary & Income", 8000.0),
        "allowance" to ItemMeta("Allowance", "Salary & Income", 3000.0),
        "cashback" to ItemMeta("Cashback", "Investments", 200.0),
        "dividend" to ItemMeta("Dividend", "Investments", 1000.0),
        "interest" to ItemMeta("Interest Income", "Investments", 500.0),
        "mutual fund" to ItemMeta("Mutual Fund SIP", "Investments", 2500.0),
        "stocks" to ItemMeta("Stock Investment", "Investments", 5000.0),

        // Food & Dining / Delivery
        "swiggy" to ItemMeta("Swiggy Order", "Food & Dining", 350.0),
        "zomato" to ItemMeta("Zomato Order", "Food & Dining", 380.0),
        "lunch" to ItemMeta("Lunch", "Food & Dining", 200.0),
        "dinner" to ItemMeta("Dinner", "Food & Dining", 350.0),
        "breakfast" to ItemMeta("Breakfast", "Food & Dining", 100.0),
        "saapadu" to ItemMeta("Food & Dining", "Food & Dining", 150.0),
        "kaalaila" to ItemMeta("Morning Breakfast", "Food & Dining", 80.0),
        "mathiyam" to ItemMeta("Afternoon Lunch", "Food & Dining", 150.0),
        "iravu" to ItemMeta("Night Dinner", "Food & Dining", 180.0),
        "hotel" to ItemMeta("Restaurant Dining", "Food & Dining", 450.0),
        "coffee" to ItemMeta("Coffee", "Food & Dining", 80.0),
        "tea" to ItemMeta("Tea", "Food & Dining", 20.0),
        "chai" to ItemMeta("Chai", "Food & Dining", 20.0),
        "pizza" to ItemMeta("Pizza", "Food & Dining", 400.0),
        "burger" to ItemMeta("Burger", "Food & Dining", 180.0),
        "biryani" to ItemMeta("Biryani", "Food & Dining", 250.0),
        "snacks" to ItemMeta("Snacks", "Food & Dining", 120.0),
        "bakery" to ItemMeta("Bakery Items", "Food & Dining", 150.0),

        // Shopping & Quick Commerce
        "groceries" to ItemMeta("Groceries", "Shopping", 600.0),
        "grocery" to ItemMeta("Groceries", "Shopping", 600.0),
        "blinkit" to ItemMeta("Blinkit Groceries", "Shopping", 450.0),
        "zepto" to ItemMeta("Zepto Groceries", "Shopping", 350.0),
        "instamart" to ItemMeta("Instamart Delivery", "Shopping", 400.0),
        "bigbasket" to ItemMeta("BigBasket Groceries", "Shopping", 1200.0),
        "dunzo" to ItemMeta("Dunzo Delivery", "Shopping", 250.0),
        "supermarket" to ItemMeta("Supermarket", "Shopping", 800.0),
        "dmart" to ItemMeta("D-Mart Shopping", "Shopping", 1500.0),
        "d-mart" to ItemMeta("D-Mart Shopping", "Shopping", 1500.0),
        "reliance fresh" to ItemMeta("Reliance Fresh", "Shopping", 900.0),
        "kadai" to ItemMeta("Store Purchase", "Shopping", 300.0),
        "maligai" to ItemMeta("Provisions / Maligai", "Shopping", 800.0),
        "provisions" to ItemMeta("Provisions & Groceries", "Shopping", 1500.0),
        "provision" to ItemMeta("Provisions & Groceries", "Shopping", 1000.0),
        "vegetables" to ItemMeta("Vegetables", "Shopping", 150.0),
        "fruits" to ItemMeta("Fruits", "Shopping", 200.0),
        "apple" to ItemMeta("Apples", "Shopping", 120.0),
        "onion" to ItemMeta("Onions", "Shopping", 60.0),
        "tomato" to ItemMeta("Tomatoes", "Shopping", 40.0),
        "milk" to ItemMeta("Milk", "Food & Dining", 35.0),
        "bread" to ItemMeta("Bread & Dairy", "Food & Dining", 45.0),
        "eggs" to ItemMeta("Eggs", "Food & Dining", 70.0),
        "chicken" to ItemMeta("Chicken", "Food & Dining", 220.0),
        "mutton" to ItemMeta("Mutton", "Food & Dining", 800.0),
        "fish" to ItemMeta("Fish", "Food & Dining", 350.0),
        "amazon" to ItemMeta("Amazon Shopping", "Shopping", 1200.0),
        "flipkart" to ItemMeta("Flipkart Shopping", "Shopping", 1100.0),
        "myntra" to ItemMeta("Myntra Fashion", "Shopping", 1500.0),
        "meesho" to ItemMeta("Meesho Order", "Shopping", 500.0),
        "clothes" to ItemMeta("Clothing", "Shopping", 1800.0),
        "shoes" to ItemMeta("Footwear", "Shopping", 1400.0),

        // Transportation & Rides
        "rapido" to ItemMeta("Rapido Ride", "Transportation", 75.0),
        "uber" to ItemMeta("Uber Ride", "Transportation", 250.0),
        "ola" to ItemMeta("Ola Ride", "Transportation", 200.0),
        "cab" to ItemMeta("Cab Ride", "Transportation", 250.0),
        "auto" to ItemMeta("Auto Fare", "Transportation", 100.0),
        "bus" to ItemMeta("Bus Ticket", "Transportation", 50.0),
        "train" to ItemMeta("Train Ticket", "Transportation", 300.0),
        "irctc" to ItemMeta("IRCTC Train Booking", "Transportation", 650.0),
        "flight" to ItemMeta("Flight Ticket", "Transportation", 4500.0),
        "metro" to ItemMeta("Metro Fare", "Transportation", 40.0),
        "petrol" to ItemMeta("Petrol / Fuel", "Transportation", 500.0),
        "fuel" to ItemMeta("Fuel", "Transportation", 500.0),
        "diesel" to ItemMeta("Diesel", "Transportation", 1000.0),
        "vandi" to ItemMeta("Vehicle Maintenance / Fuel", "Transportation", 400.0),
        "parking" to ItemMeta("Parking Fee", "Transportation", 50.0),
        "toll" to ItemMeta("Highway Toll", "Transportation", 120.0),

        // Entertainment
        "movie ticket" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "movie tickets" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "cinema ticket" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "movie" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "cinema" to ItemMeta("Cinema", "Entertainment", 350.0),
        "bookmyshow" to ItemMeta("BookMyShow Movie Tickets", "Entertainment", 450.0),
        "netflix" to ItemMeta("Netflix Subscription", "Entertainment", 649.0),
        "spotify" to ItemMeta("Spotify Subscription", "Entertainment", 119.0),
        "prime" to ItemMeta("Amazon Prime", "Entertainment", 299.0),
        "hotstar" to ItemMeta("Disney Hotstar", "Entertainment", 299.0),
        "youtube" to ItemMeta("YouTube Premium", "Entertainment", 149.0),

        // Utilities & Bills
        "electricity" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "power bill" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "current bill" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "tneb" to ItemMeta("TNEB Power Bill", "Bills & Utilities", 1400.0),
        "bescom" to ItemMeta("BESCOM Electricity", "Bills & Utilities", 1300.0),
        "water" to ItemMeta("Water Bill", "Bills & Utilities", 300.0),
        "gas" to ItemMeta("Gas Cylinder", "Bills & Utilities", 950.0),
        "cylinder" to ItemMeta("LPG Gas Cylinder", "Bills & Utilities", 950.0),
        "indane" to ItemMeta("Indane Gas", "Bills & Utilities", 950.0),
        "wifi" to ItemMeta("Wi-Fi / Internet Bill", "Bills & Utilities", 800.0),
        "internet" to ItemMeta("Internet Bill", "Bills & Utilities", 800.0),
        "airtel" to ItemMeta("Airtel Bill / Recharge", "Bills & Utilities", 499.0),
        "jio" to ItemMeta("Jio Bill / Recharge", "Bills & Utilities", 399.0),
        "vi" to ItemMeta("Vodafone Idea Recharge", "Bills & Utilities", 349.0),
        "recharge" to ItemMeta("Mobile Recharge", "Bills & Utilities", 299.0),
        "mobile" to ItemMeta("Mobile Bill", "Bills & Utilities", 399.0),

        // Housing & Rent
        "rent" to ItemMeta("House Rent", "Housing & Rent", 12000.0),
        "veedu" to ItemMeta("House Rent", "Housing & Rent", 12000.0),
        "vaadagai" to ItemMeta("House Rent", "Housing & Rent", 12000.0),
        "maintenance" to ItemMeta("Maintenance Fee", "Housing & Rent", 2000.0),

        // Healthcare
        "medicine" to ItemMeta("Medicines", "Healthcare", 350.0),
        "marundhu" to ItemMeta("Medicines / Pharmacy", "Healthcare", 350.0),
        "pharmacy" to ItemMeta("Pharmacy", "Healthcare", 400.0),
        "apollo" to ItemMeta("Apollo Pharmacy", "Healthcare", 450.0),
        "medplus" to ItemMeta("Medplus Pharmacy", "Healthcare", 400.0),
        "hospital" to ItemMeta("Medical / Doctor Fee", "Healthcare", 800.0),
        "doctor" to ItemMeta("Doctor Consultation", "Healthcare", 500.0),
        "gym" to ItemMeta("Gym Membership", "Healthcare", 1500.0),
        "cult" to ItemMeta("Cult.fit Fitness", "Healthcare", 2000.0),

        // Education
        "books" to ItemMeta("Books", "Education", 450.0),
        "course" to ItemMeta("Course / Tuition", "Education", 2500.0),
        "tuition" to ItemMeta("Tuition Fee", "Education", 1500.0),
        "school" to ItemMeta("School Fees", "Education", 8000.0),
        "college" to ItemMeta("College Fees", "Education", 25000.0),

        // Everyday & Tanglish Extensions
        "chaya" to ItemMeta("Tea & Snacks", "Food & Dining", 30.0),
        "kaapi" to ItemMeta("Coffee", "Food & Dining", 40.0),
        "kapi" to ItemMeta("Coffee", "Food & Dining", 40.0),
        "filter coffee" to ItemMeta("Coffee", "Food & Dining", 45.0),
        "vadai" to ItemMeta("Tea & Snacks", "Food & Dining", 40.0),
        "vada" to ItemMeta("Tea & Snacks", "Food & Dining", 40.0),
        "bonda" to ItemMeta("Tea & Snacks", "Food & Dining", 40.0),
        "bhaji" to ItemMeta("Tea & Snacks", "Food & Dining", 40.0),
        "puff" to ItemMeta("Bakery Snacks", "Food & Dining", 40.0),
        "puffs" to ItemMeta("Bakery Snacks", "Food & Dining", 40.0),
        "samosa" to ItemMeta("Tea & Snacks", "Food & Dining", 40.0),
        "dosa" to ItemMeta("Breakfast / Dosa", "Food & Dining", 90.0),
        "dosai" to ItemMeta("Breakfast / Dosa", "Food & Dining", 90.0),
        "idli" to ItemMeta("Breakfast / Idli", "Food & Dining", 60.0),
        "idly" to ItemMeta("Breakfast / Idli", "Food & Dining", 60.0),
        "tiffin" to ItemMeta("Breakfast / Tiffin", "Food & Dining", 80.0),
        "tiffen" to ItemMeta("Breakfast / Tiffin", "Food & Dining", 80.0),
        "pongal" to ItemMeta("Breakfast / Pongal", "Food & Dining", 80.0),
        "poori" to ItemMeta("Breakfast / Poori", "Food & Dining", 80.0),
        "puri" to ItemMeta("Breakfast / Poori", "Food & Dining", 80.0),
        "chapathi" to ItemMeta("Dinner / Chapathi", "Food & Dining", 100.0),
        "chappathi" to ItemMeta("Dinner / Chapathi", "Food & Dining", 100.0),
        "meals" to ItemMeta("Lunch Meals", "Food & Dining", 140.0),
        "sapadu" to ItemMeta("Food & Dining", "Food & Dining", 150.0),
        "saapten" to ItemMeta("Food & Dining", "Food & Dining", 150.0),
        "sapten" to ItemMeta("Food & Dining", "Food & Dining", 150.0),
        "parotta" to ItemMeta("Dinner / Parotta", "Food & Dining", 120.0),
        "porotta" to ItemMeta("Dinner / Parotta", "Food & Dining", 120.0),
        "parota" to ItemMeta("Dinner / Parotta", "Food & Dining", 120.0),
        "kothu" to ItemMeta("Dinner / Kothu Parotta", "Food & Dining", 160.0),
        "biriyani" to ItemMeta("Biryani", "Food & Dining", 250.0),
        "briyani" to ItemMeta("Biryani", "Food & Dining", 250.0),
        "brinyani" to ItemMeta("Biryani", "Food & Dining", 250.0),
        "shawarma" to ItemMeta("Shawarma", "Food & Dining", 150.0),
        "fried rice" to ItemMeta("Fried Rice", "Food & Dining", 180.0),
        "noodles" to ItemMeta("Noodles", "Food & Dining", 160.0),
        "pani puri" to ItemMeta("Snacks / Pani Puri", "Food & Dining", 60.0),
        "panipuri" to ItemMeta("Snacks / Pani Puri", "Food & Dining", 60.0),
        "ice cream" to ItemMeta("Ice Cream", "Food & Dining", 100.0),
        "cake" to ItemMeta("Bakery / Cake", "Food & Dining", 350.0),
        "paal" to ItemMeta("Milk", "Food & Dining", 35.0),
        "muttai" to ItemMeta("Eggs", "Food & Dining", 70.0),
        "kozhi" to ItemMeta("Chicken", "Food & Dining", 220.0),
        "thayir" to ItemMeta("Curd / Dairy", "Food & Dining", 35.0),
        "curd" to ItemMeta("Curd / Dairy", "Food & Dining", 35.0),
        "arisi" to ItemMeta("Rice / Groceries", "Shopping", 600.0),
        "rice" to ItemMeta("Rice / Groceries", "Shopping", 600.0),
        "maligai saman" to ItemMeta("Provisions & Groceries", "Shopping", 1200.0),
        "saman" to ItemMeta("Provisions & Groceries", "Shopping", 800.0),
        "saaman" to ItemMeta("Provisions & Groceries", "Shopping", 800.0),
        "kaikari" to ItemMeta("Vegetables", "Shopping", 150.0),
        "kaaykari" to ItemMeta("Vegetables", "Shopping", 150.0),
        "thakkali" to ItemMeta("Tomatoes", "Shopping", 40.0),
        "vengayam" to ItemMeta("Onions", "Shopping", 60.0),
        "pazham" to ItemMeta("Fruits", "Shopping", 200.0),
        "dress" to ItemMeta("Clothing", "Shopping", 1200.0),
        "shirt" to ItemMeta("Clothing", "Shopping", 900.0),
        "pant" to ItemMeta("Clothing", "Shopping", 1200.0),
        "saree" to ItemMeta("Clothing", "Shopping", 2500.0),
        "chudi" to ItemMeta("Clothing", "Shopping", 1200.0),
        "slipper" to ItemMeta("Footwear", "Shopping", 500.0),
        "chappal" to ItemMeta("Footwear", "Shopping", 500.0),
        "padam" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "padam ticket" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "bus ticket" to ItemMeta("Bus Ticket", "Transportation", 50.0),
        "flight ticket" to ItemMeta("Flight Ticket", "Transportation", 4500.0),
        "ticket" to ItemMeta("Tickets", "Transportation", 250.0),
        "auto charge" to ItemMeta("Auto Fare", "Transportation", 100.0),
        "share auto" to ItemMeta("Share Auto Fare", "Transportation", 30.0),
        "bus charge" to ItemMeta("Bus Ticket", "Transportation", 50.0),
        "train ticket" to ItemMeta("Train Ticket", "Transportation", 300.0),
        "redbus" to ItemMeta("Bus Ticket", "Transportation", 650.0),
        "fastag" to ItemMeta("FASTag Toll", "Transportation", 500.0),
        "oil change" to ItemMeta("Vehicle Service", "Transportation", 650.0),
        "scooty" to ItemMeta("Scooter Fuel / Service", "Transportation", 350.0),
        "bike" to ItemMeta("Bike Fuel / Service", "Transportation", 400.0),
        "juice" to ItemMeta("Beverages / Juice", "Food & Dining", 60.0),
        "broadband" to ItemMeta("Broadband Bill", "Bills & Utilities", 799.0),
        "eb bill" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "eb" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "tangedco" to ItemMeta("TNEB Power Bill", "Bills & Utilities", 1400.0),
        "dth" to ItemMeta("DTH Recharge", "Bills & Utilities", 350.0),
        "tata play" to ItemMeta("Tata Play Recharge", "Bills & Utilities", 350.0),
        "sun direct" to ItemMeta("Sun Direct Recharge", "Bills & Utilities", 300.0),
        "water can" to ItemMeta("Drinking Water", "Bills & Utilities", 80.0),
        "can water" to ItemMeta("Drinking Water", "Bills & Utilities", 80.0),
        "vadagai" to ItemMeta("House Rent", "Housing & Rent", 12000.0),
        "room rent" to ItemMeta("Room Rent", "Housing & Rent", 7000.0),
        "pg rent" to ItemMeta("PG Rent", "Housing & Rent", 8000.0),
        "marunthu" to ItemMeta("Medicines / Pharmacy", "Healthcare", 350.0),
        "maathirai" to ItemMeta("Medicines / Pharmacy", "Healthcare", 250.0),
        "tablet" to ItemMeta("Medicines / Pharmacy", "Healthcare", 200.0),
        "tablets" to ItemMeta("Medicines / Pharmacy", "Healthcare", 200.0),
        "medical" to ItemMeta("Medical / Pharmacy", "Healthcare", 400.0),
        "medicals" to ItemMeta("Medical / Pharmacy", "Healthcare", 400.0),
        "clinic" to ItemMeta("Doctor Consultation", "Healthcare", 500.0),
        "blood test" to ItemMeta("Medical Lab Test", "Healthcare", 800.0),
        "checkup" to ItemMeta("Medical Checkup", "Healthcare", 1000.0),
        "dental" to ItemMeta("Dental Care", "Healthcare", 800.0),
        "dentist" to ItemMeta("Dental Care", "Healthcare", 800.0),
        "stationery" to ItemMeta("Stationery", "Education", 200.0),
        "haircut" to ItemMeta("Haircut & Grooming", "Healthcare", 200.0),
        "salon" to ItemMeta("Salon & Grooming", "Healthcare", 350.0),
        "service" to ItemMeta("Vehicle Service", "Transportation", 2500.0),
        "tyre" to ItemMeta("Vehicle Maintenance", "Transportation", 400.0),
        "puncture" to ItemMeta("Puncture Repair", "Transportation", 100.0),
        "pocket money" to ItemMeta("Allowance", "Salary & Income", 2000.0),
        "reimbursement" to ItemMeta("Reimbursement", "Salary & Income", 1500.0),
        "freelancing" to ItemMeta("Freelance Payment", "Salary & Income", 10000.0),
        "gift" to ItemMeta("Gift", "Other", 1000.0),
        "donation" to ItemMeta("Donation", "Other", 500.0),
        "courier" to ItemMeta("Courier Service", "Bills & Utilities", 150.0),
        "post" to ItemMeta("Postal Service", "Bills & Utilities", 100.0)
    )

    // Tamil script dictionaries (Unicode-escaped to keep source cleanly ASCII per language guideline)
    private val TAMIL_UNICODE_ITEM_DICTIONARY: List<Pair<String, ItemMeta>> = listOf(
        "\u0BAE\u0BBF\u0BAF\u0BC2\u0B9A\u0BCD\u0B9A\u0BC1\u0BB5\u0BB2\u0BCD \u0B83\u0BAA\u0BA3\u0BCD\u0B9F\u0BCD" to ItemMeta("Mutual Fund SIP", "Investments", 2500.0),
        "\u0B9A\u0BAE\u0BCD\u0BAA\u0BB3\u0BAE\u0BCD" to ItemMeta("Monthly Salary", "Salary & Income", 35000.0),
        "\u0B8A\u0BA4\u0BBF\u0BAF\u0BAE\u0BCD" to ItemMeta("Monthly Salary", "Salary & Income", 35000.0),
        "\u0BAA\u0BCB\u0BA9\u0BB8\u0BCD" to ItemMeta("Bonus", "Salary & Income", 5000.0),
        "\u0B95\u0BC7\u0BB7\u0BCD\u0BAA\u0BC7\u0B95\u0BCD" to ItemMeta("Cashback", "Investments", 200.0),
        "\u0B83\u0BAA\u0BCD\u0BB0\u0BC0\u0BB2\u0BBE\u0BA9\u0BCD\u0BB8\u0BCD" to ItemMeta("Freelance Payment", "Salary & Income", 10000.0),
        "\u0BB5\u0B9F\u0BCD\u0B9F\u0BBF" to ItemMeta("Interest Income", "Investments", 500.0),
        "\u0BAE\u0BA4\u0BBF\u0BAF \u0B89\u0BA3\u0BB5\u0BC1" to ItemMeta("Lunch", "Food & Dining", 200.0),
        "\u0B95\u0BBE\u0BB2\u0BC8 \u0B89\u0BA3\u0BB5\u0BC1" to ItemMeta("Breakfast", "Food & Dining", 100.0),
        "\u0B87\u0BB0\u0BB5\u0BC1 \u0B89\u0BA3\u0BB5\u0BC1" to ItemMeta("Dinner", "Food & Dining", 350.0),
        "\u0B9A\u0BBE\u0BAA\u0BCD\u0BAA\u0BBE\u0B9F\u0BC1" to ItemMeta("Food & Dining", "Food & Dining", 150.0),
        "\u0B89\u0BA3\u0BB5\u0BC1" to ItemMeta("Food & Dining", "Food & Dining", 150.0),
        "\u0B9F\u0BBF\u0BAA\u0BA9\u0BCD" to ItemMeta("Breakfast", "Food & Dining", 100.0),
        "\u0BB2\u0B9E\u0BCD\u0B9A\u0BCD" to ItemMeta("Lunch", "Food & Dining", 200.0),
        "\u0B9F\u0BBF\u0BA9\u0BCD\u0BA9\u0BB0\u0BCD" to ItemMeta("Dinner", "Food & Dining", 300.0),
        "\u0BAA\u0BBF\u0BB0\u0BBF\u0BAF\u0BBE\u0BA3\u0BBF" to ItemMeta("Biryani", "Food & Dining", 250.0),
        "\u0BA4\u0BCB\u0B9A\u0BC8" to ItemMeta("Breakfast / Dosa", "Food & Dining", 90.0),
        "\u0B87\u0B9F\u0BCD\u0BB2\u0BBF" to ItemMeta("Breakfast / Idli", "Food & Dining", 60.0),
        "\u0BAA\u0BB0\u0BCB\u0B9F\u0BCD\u0B9F\u0BBE" to ItemMeta("Dinner / Parotta", "Food & Dining", 120.0),
        "\u0B95\u0BBE\u0BAA\u0BBF" to ItemMeta("Coffee", "Food & Dining", 80.0),
        "\u0BA4\u0BC7\u0BA8\u0BC0\u0BB0\u0BCD" to ItemMeta("Tea & Snacks", "Food & Dining", 30.0),
        "\u0B9F\u0BC0" to ItemMeta("Tea & Snacks", "Food & Dining", 30.0),
        "\u0BB8\u0BCD\u0BA9\u0BBE\u0B95\u0BCD\u0BB8\u0BCD" to ItemMeta("Snacks", "Food & Dining", 100.0),
        "\u0BB5\u0B9F\u0BC8" to ItemMeta("Tea & Snacks", "Food & Dining", 40.0),
        "\u0BAA\u0BBE\u0BB2\u0BCD" to ItemMeta("Milk", "Food & Dining", 35.0),
        "\u0BAE\u0BC1\u0B9F\u0BCD\u0B9F\u0BC8" to ItemMeta("Eggs", "Food & Dining", 70.0),
        "\u0B9A\u0BBF\u0B95\u0BCD\u0B95\u0BA9\u0BCD" to ItemMeta("Chicken", "Food & Dining", 220.0),
        "\u0BAE\u0B9F\u0BCD\u0B9F\u0BA9\u0BCD" to ItemMeta("Mutton", "Food & Dining", 800.0),
        "\u0BAE\u0BC0\u0BA9\u0BCD" to ItemMeta("Fish", "Food & Dining", 350.0),
        "\u0BB9\u0BCB\u0B9F\u0BCD\u0B9F\u0BB2\u0BCD" to ItemMeta("Restaurant Dining", "Food & Dining", 450.0),
        "\u0BB8\u0BCD\u0BB5\u0BBF\u0B95\u0BBF" to ItemMeta("Swiggy Order", "Food & Dining", 350.0),
        "\u0B9C\u0BC2\u0BB8\u0BCD" to ItemMeta("Beverages / Juice", "Food & Dining", 60.0),
        "\u0BAE\u0BB3\u0BBF\u0B95\u0BC8 \u0B9A\u0BBE\u0BAE\u0BBE\u0BA9\u0BCD" to ItemMeta("Provisions & Groceries", "Shopping", 1200.0),
        "\u0BAE\u0BB3\u0BBF\u0B95\u0BC8" to ItemMeta("Provisions & Groceries", "Shopping", 800.0),
        "\u0B95\u0BBE\u0BAF\u0BCD\u0B95\u0BB1\u0BBF\u0B95\u0BB3\u0BCD" to ItemMeta("Vegetables", "Shopping", 150.0),
        "\u0B95\u0BBE\u0BAF\u0BCD\u0B95\u0BB1\u0BBF" to ItemMeta("Vegetables", "Shopping", 150.0),
        "\u0BAA\u0BB4\u0B99\u0BCD\u0B95\u0BB3\u0BCD" to ItemMeta("Fruits", "Shopping", 200.0),
        "\u0BAA\u0BB4\u0BAE\u0BCD" to ItemMeta("Fruits", "Shopping", 200.0),
        "\u0BA4\u0B95\u0BCD\u0B95\u0BBE\u0BB3\u0BBF" to ItemMeta("Tomatoes", "Shopping", 40.0),
        "\u0BB5\u0BC6\u0B99\u0BCD\u0B95\u0BBE\u0BAF\u0BAE\u0BCD" to ItemMeta("Onions", "Shopping", 60.0),
        "\u0BA4\u0BC1\u0BA3\u0BBF" to ItemMeta("Clothing", "Shopping", 1500.0),
        "\u0B9A\u0BC6\u0BB0\u0BC1\u0BAA\u0BCD\u0BAA\u0BC1" to ItemMeta("Footwear", "Shopping", 800.0),
        "\u0B95\u0B9F\u0BC8" to ItemMeta("Store Purchase", "Shopping", 300.0),
        "\u0BAA\u0BC6\u0B9F\u0BCD\u0BB0\u0BCB\u0BB2\u0BCD" to ItemMeta("Petrol / Fuel", "Transportation", 500.0),
        "\u0B9F\u0BC0\u0B9A\u0BB2\u0BCD" to ItemMeta("Diesel", "Transportation", 1000.0),
        "\u0BB5\u0BA3\u0BCD\u0B9F\u0BBF" to ItemMeta("Vehicle Maintenance / Fuel", "Transportation", 400.0),
        "\u0BAA\u0BC8\u0B95\u0BCD" to ItemMeta("Bike Fuel / Service", "Transportation", 400.0),
        "\u0B86\u0B9F\u0BCD\u0B9F\u0BCB" to ItemMeta("Auto Fare", "Transportation", 100.0),
        "\u0BAA\u0BC7\u0BB0\u0BC1\u0BA8\u0BCD\u0BA4\u0BC1" to ItemMeta("Bus Ticket", "Transportation", 50.0),
        "\u0BAA\u0BB8\u0BCD" to ItemMeta("Bus Ticket", "Transportation", 50.0),
        "\u0BB0\u0BAF\u0BBF\u0BB2\u0BCD" to ItemMeta("Train Ticket", "Transportation", 300.0),
        "\u0BAE\u0BC6\u0B9F\u0BCD\u0BB0\u0BCB" to ItemMeta("Metro Fare", "Transportation", 40.0),
        "\u0B9F\u0BBE\u0B95\u0BCD\u0BB8\u0BBF" to ItemMeta("Cab Ride", "Transportation", 250.0),
        "\u0B95\u0BC7\u0BAA\u0BCD" to ItemMeta("Cab Ride", "Transportation", 250.0),
        "\u0BAA\u0BBE\u0BB0\u0BCD\u0B95\u0BCD\u0B95\u0BBF\u0B99\u0BCD" to ItemMeta("Parking Fee", "Transportation", 50.0),
        "\u0BAA\u0B9E\u0BCD\u0B9A\u0BB0\u0BCD" to ItemMeta("Puncture Repair", "Transportation", 100.0),
        "\u0BA4\u0BBF\u0BB0\u0BC8\u0BAA\u0BCD\u0BAA\u0B9F\u0BAE\u0BCD" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "\u0B9A\u0BBF\u0BA9\u0BBF\u0BAE\u0BBE" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "\u0BAA\u0B9F\u0BAE\u0BCD" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "\u0BAE\u0BC2\u0BB5\u0BBF" to ItemMeta("Movie Tickets", "Entertainment", 350.0),
        "\u0BAE\u0BBF\u0BA9\u0BCD\u0B9A\u0BBE\u0BB0 \u0BAA\u0BBF\u0BB2\u0BCD" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "\u0BAE\u0BBF\u0BA9\u0BCD\u0B9A\u0BBE\u0BB0\u0BAE\u0BCD" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "\u0B95\u0BB0\u0BA3\u0BCD\u0B9F\u0BCD \u0BAA\u0BBF\u0BB2\u0BCD" to ItemMeta("Electricity Bill", "Bills & Utilities", 1200.0),
        "\u0B95\u0BC7\u0BB8\u0BCD" to ItemMeta("Gas Cylinder", "Bills & Utilities", 950.0),
        "\u0B9A\u0BBF\u0BB2\u0BBF\u0BA3\u0BCD\u0B9F\u0BB0\u0BCD" to ItemMeta("LPG Gas Cylinder", "Bills & Utilities", 950.0),
        "\u0BB5\u0BC8\u0B83\u0BAA\u0BC8" to ItemMeta("Wi-Fi / Internet Bill", "Bills & Utilities", 800.0),
        "\u0B87\u0BA9\u0BCD\u0B9F\u0BB0\u0BCD\u0BA9\u0BC6\u0B9F\u0BCD" to ItemMeta("Internet Bill", "Bills & Utilities", 800.0),
        "\u0BB0\u0BC0\u0B9A\u0BBE\u0BB0\u0BCD\u0B9C\u0BCD" to ItemMeta("Mobile Recharge", "Bills & Utilities", 299.0),
        "\u0BB5\u0BC0\u0B9F\u0BCD\u0B9F\u0BC1 \u0BB5\u0BBE\u0B9F\u0B95\u0BC8" to ItemMeta("House Rent", "Housing & Rent", 12000.0),
        "\u0BB5\u0BBE\u0B9F\u0B95\u0BC8" to ItemMeta("House Rent", "Housing & Rent", 12000.0),
        "\u0BAE\u0BB0\u0BC1\u0BA8\u0BCD\u0BA4\u0BC1" to ItemMeta("Medicines / Pharmacy", "Healthcare", 350.0),
        "\u0BAE\u0BBE\u0BA4\u0BCD\u0BA4\u0BBF\u0BB0\u0BC8" to ItemMeta("Medicines / Pharmacy", "Healthcare", 350.0),
        "\u0BAE\u0BC6\u0B9F\u0BBF\u0B95\u0BCD\u0B95\u0BB2\u0BCD" to ItemMeta("Pharmacy", "Healthcare", 400.0),
        "\u0BAE\u0BB0\u0BC1\u0BA4\u0BCD\u0BA4\u0BC1\u0BB5\u0BAE\u0BA9\u0BC8" to ItemMeta("Medical / Doctor Fee", "Healthcare", 800.0),
        "\u0B86\u0BB8\u0BCD\u0BAA\u0BA4\u0BCD\u0BA4\u0BBF\u0BB0\u0BBF" to ItemMeta("Medical / Doctor Fee", "Healthcare", 800.0),
        "\u0B9F\u0BBE\u0B95\u0BCD\u0B9F\u0BB0\u0BCD" to ItemMeta("Doctor Consultation", "Healthcare", 500.0),
        "\u0BAE\u0BB0\u0BC1\u0BA4\u0BCD\u0BA4\u0BC1\u0BB5\u0BB0\u0BCD" to ItemMeta("Doctor Consultation", "Healthcare", 500.0),
        "\u0B9C\u0BBF\u0BAE\u0BCD" to ItemMeta("Gym Membership", "Healthcare", 1500.0),
        "\u0BAA\u0BC1\u0BA4\u0BCD\u0BA4\u0B95\u0BAE\u0BCD" to ItemMeta("Books", "Education", 450.0),
        "\u0BAA\u0BB3\u0BCD\u0BB3\u0BBF" to ItemMeta("School Fees", "Education", 8000.0),
        "\u0B95\u0BB2\u0BCD\u0BB2\u0BC2\u0BB0\u0BBF" to ItemMeta("College Fees", "Education", 25000.0),
        "\u0B9F\u0BBF\u0BAF\u0BC2\u0BB7\u0BA9\u0BCD" to ItemMeta("Tuition Fee", "Education", 1500.0),
        "\u0BAA\u0BB0\u0BBF\u0B9A\u0BC1" to ItemMeta("Gift", "Other", 1000.0),
        "\u0BA8\u0BA9\u0BCD\u0B95\u0BCA\u0B9F\u0BC8" to ItemMeta("Donation", "Other", 500.0)
    )

    private val TAMIL_INCOME_MARKERS = listOf(
        "\u0B9A\u0BAE\u0BCD\u0BAA\u0BB3\u0BAE\u0BCD",
        "\u0B8A\u0BA4\u0BBF\u0BAF\u0BAE\u0BCD",
        "\u0BB5\u0BB0\u0BB5\u0BC1",
        "\u0BB5\u0BA8\u0BCD\u0BA4\u0BA4\u0BC1",
        "\u0BB5\u0BA8\u0BCD\u0BA4\u0BC1\u0B9A\u0BCD\u0B9A\u0BC1",
        "\u0B95\u0BBF\u0B9F\u0BC8\u0BA4\u0BCD\u0BA4\u0BA4\u0BC1",
        "\u0BAA\u0BCB\u0BA9\u0BB8\u0BCD",
        "\u0B95\u0BC7\u0BB7\u0BCD\u0BAA\u0BC7\u0B95\u0BCD",
        "\u0B83\u0BAA\u0BCD\u0BB0\u0BC0\u0BB2\u0BBE\u0BA9\u0BCD\u0BB8\u0BCD",
        "\u0BB5\u0B9F\u0BCD\u0B9F\u0BBF",
        "\u0BB2\u0BBE\u0BAA\u0BAE\u0BCD"
    )

    private val TAMIL_UPI_MARKERS = listOf(
        "\u0BAF\u0BC1\u0BAA\u0BBF\u0B90",
        "\u0B95\u0BC2\u0B95\u0BC1\u0BB3\u0BCD \u0BAA\u0BC7",
        "\u0B9C\u0BBF\u0BAA\u0BC7",
        "\u0BAA\u0BCB\u0BA9\u0BCD\u0BAA\u0BC7",
        "\u0BAA\u0BCB\u0BA9\u0BCD \u0BAA\u0BC7",
        "\u0BAA\u0BC7\u0B9F\u0BBF\u0B8E\u0BAE\u0BCD"
    )

    private val TAMIL_CASH_MARKERS = listOf(
        "\u0BB0\u0BCA\u0B95\u0BCD\u0B95\u0BAE\u0BCD",
        "\u0B95\u0BC7\u0BB7\u0BCD",
        "\u0B95\u0BC8 \u0B95\u0BBE\u0B9A\u0BC1",
        "\u0B95\u0BC8\u0BAF\u0BBF\u0BB2\u0BCD"
    )

    private val TAMIL_BANK_MARKERS = listOf(
        "\u0BB5\u0B99\u0BCD\u0B95\u0BBF",
        "\u0BAA\u0BC7\u0B99\u0BCD\u0B95\u0BCD",
        "\u0B9F\u0BBF\u0BB0\u0BBE\u0BA9\u0BCD\u0BB8\u0BCD\u0BAA\u0BB0\u0BCD"
    )

    private val TAMIL_CREDIT_CARD_MARKERS = listOf(
        "\u0B95\u0BBF\u0BB0\u0BC6\u0B9F\u0BBF\u0B9F\u0BCD \u0B95\u0BBE\u0BB0\u0BCD\u0B9F\u0BC1",
        "\u0B95\u0BBF\u0BB0\u0BC6\u0B9F\u0BBF\u0B9F\u0BCD"
    )

    private val TAMIL_DEBIT_CARD_MARKERS = listOf(
        "\u0B9F\u0BC6\u0BAA\u0BBF\u0B9F\u0BCD \u0B95\u0BBE\u0BB0\u0BCD\u0B9F\u0BC1",
        "\u0B95\u0BBE\u0BB0\u0BCD\u0B9F\u0BC1"
    )

    private val TAMIL_NUMBER_WORDS: List<Pair<String, Double>> = listOf(
        "\u0B90\u0BAE\u0BCD\u0BAA\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 50000.0,
        "\u0BA8\u0BBE\u0BB1\u0BCD\u0BAA\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 40000.0,
        "\u0BAE\u0BC1\u0BAA\u0BCD\u0BAA\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 30000.0,
        "\u0B87\u0BB0\u0BC1\u0BAA\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 20000.0,
        "\u0BAA\u0BA4\u0BBF\u0BA9\u0BC8\u0BA8\u0BCD\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 15000.0,
        "\u0BAA\u0BA4\u0BCD\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 10000.0,
        "\u0B92\u0BA9\u0BCD\u0BAA\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 9000.0,
        "\u0B8E\u0B9F\u0BCD\u0B9F\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 8000.0,
        "\u0B8F\u0BB4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 7000.0,
        "\u0B86\u0BB1\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 6000.0,
        "\u0B90\u0BAF\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 5000.0,
        "\u0B90\u0BA8\u0BCD\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 5000.0,
        "\u0B85\u0B9E\u0BCD\u0B9A\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 5000.0,
        "\u0B85\u0B9E\u0BCD\u0B9A\u0BC1 \u0B86\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 5000.0,
        "\u0BA8\u0BBE\u0BB2\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 4000.0,
        "\u0BAE\u0BC2\u0BA9\u0BCD\u0BB1\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 3000.0,
        "\u0BAE\u0BC2\u0BB5\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 3000.0,
        "\u0BB0\u0BC6\u0BA3\u0BCD\u0B9F\u0BB0\u0BC8 \u0B86\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 2500.0,
        "\u0B87\u0BB0\u0BA3\u0BCD\u0B9F\u0BB0\u0BC8 \u0B86\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 2500.0,
        "\u0B87\u0BB0\u0BA3\u0BCD\u0B9F\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 2000.0,
        "\u0BB0\u0BC6\u0BA3\u0BCD\u0B9F\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 2000.0,
        "\u0BB0\u0BC6\u0BA3\u0BCD\u0B9F\u0BC1 \u0B86\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 2000.0,
        "\u0B87\u0BB0\u0BA3\u0BCD\u0B9F\u0BC1 \u0B86\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 2000.0,
        "\u0B92\u0BA9\u0BCD\u0BB1\u0BB0\u0BC8 \u0B86\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 1500.0,
        "\u0B86\u0BAF\u0BBF\u0BB0\u0BA4\u0BCD\u0BA4\u0BC1 \u0B90\u0BA8\u0BC2\u0BB1\u0BC1" to 1500.0,
        "\u0B86\u0BAF\u0BBF\u0BB0\u0BA4\u0BCD\u0BA4\u0BC1 \u0B90\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BC1" to 1500.0,
        "\u0B93\u0BB0\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 1000.0,
        "\u0B86\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 1000.0,
        "\u0BA4\u0BCA\u0BB3\u0BCD\u0BB3\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD" to 900.0,
        "\u0B8E\u0BA3\u0BCD\u0BA3\u0BC2\u0BB1\u0BC1" to 800.0,
        "\u0B8E\u0BB4\u0BC1\u0BA8\u0BC2\u0BB1\u0BC1" to 700.0,
        "\u0B85\u0BB1\u0BC1\u0BA8\u0BC2\u0BB1\u0BC1" to 600.0,
        "\u0B90\u0BA8\u0BC2\u0BB1\u0BC1" to 500.0,
        "\u0B90\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BC1" to 500.0,
        "\u0B85\u0B9E\u0BCD\u0B9A\u0BC1 \u0BA8\u0BC2\u0BB1\u0BC1" to 500.0,
        "\u0BA8\u0BBE\u0BA9\u0BC2\u0BB1\u0BC1" to 400.0,
        "\u0BAE\u0BC1\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BC1" to 300.0,
        "\u0BAE\u0BC1\u0BA9\u0BCD\u0BA9\u0BC2\u0BB1\u0BC1" to 300.0,
        "\u0B87\u0BB0\u0BC1\u0BA8\u0BC2\u0BB1\u0BC1" to 200.0,
        "\u0B92\u0BB0\u0BC1 \u0BA8\u0BC2\u0BB1\u0BC1" to 100.0,
        "\u0BA8\u0BC2\u0BB1\u0BC1" to 100.0,
        "\u0B85\u0BB0\u0BC8 \u0BB2\u0B9F\u0BCD\u0B9A\u0BAE\u0BCD" to 50000.0,
        "\u0B92\u0BB0\u0BC1 \u0BB2\u0B9F\u0BCD\u0B9A\u0BAE\u0BCD" to 100000.0,
        "\u0BB2\u0B9F\u0BCD\u0B9A\u0BAE\u0BCD" to 100000.0,
        "\u0B92\u0BB0\u0BC1 \u0B95\u0BCB\u0B9F\u0BBF" to 10000000.0,
        "\u0B95\u0BCB\u0B9F\u0BBF" to 10000000.0,
        "\u0BA4\u0BCA\u0BA3\u0BCD\u0BA3\u0BC2\u0BB1\u0BC1" to 90.0,
        "\u0B8E\u0BA3\u0BCD\u0BAA\u0BA4\u0BC1" to 80.0,
        "\u0B8E\u0BB4\u0BC1\u0BAA\u0BA4\u0BC1" to 70.0,
        "\u0B85\u0BB1\u0BC1\u0BAA\u0BA4\u0BC1" to 60.0,
        "\u0B90\u0BAE\u0BCD\u0BAA\u0BA4\u0BC1" to 50.0,
        "\u0BA8\u0BBE\u0BB1\u0BCD\u0BAA\u0BA4\u0BC1" to 40.0,
        "\u0BAE\u0BC1\u0BAA\u0BCD\u0BAA\u0BA4\u0BC1" to 30.0,
        "\u0B87\u0BB0\u0BC1\u0BAA\u0BA4\u0BC1" to 20.0,
        "\u0BAA\u0BA4\u0BBF\u0BA9\u0BC8\u0BA8\u0BCD\u0BA4\u0BC1" to 15.0,
        "\u0BAA\u0BA4\u0BCD\u0BA4\u0BC1" to 10.0
    )

    private val TAMIL_UNIT_VALUES: Map<String, Double> = mapOf(
        "\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 100.0,
        "\u0B87\u0BB0\u0BC1\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 200.0,
        "\u0BAE\u0BC1\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 300.0,
        "\u0BA8\u0BBE\u0BA9\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 400.0,
        "\u0B90\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 500.0,
        "\u0B90\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 500.0,
        "\u0B85\u0BB1\u0BC1\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 600.0,
        "\u0B8E\u0BB4\u0BC1\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 700.0,
        "\u0B8E\u0BA3\u0BCD\u0BA3\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1" to 800.0,
        "\u0BA4\u0BCA\u0BB3\u0BCD\u0BB3\u0BBE\u0BAF\u0BBF\u0BB0\u0BA4\u0BCD\u0BA4\u0BC1" to 900.0,
        "\u0B90\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BC1" to 500.0,
        "\u0B90\u0BA8\u0BC2\u0BB1\u0BC1" to 500.0,
        "\u0BA8\u0BBE\u0BA9\u0BC2\u0BB1\u0BC1" to 400.0,
        "\u0BAE\u0BC1\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BC1" to 300.0,
        "\u0B87\u0BB0\u0BC1\u0BA8\u0BC2\u0BB1\u0BC1" to 200.0,
        "\u0BA8\u0BC2\u0BB1\u0BC1" to 100.0,
        "\u0BA4\u0BCA\u0BA3\u0BCD\u0BA3\u0BC2\u0BB1\u0BC1" to 90.0,
        "\u0B8E\u0BA3\u0BCD\u0BAA\u0BA4\u0BC1" to 80.0,
        "\u0B8E\u0BB4\u0BC1\u0BAA\u0BA4\u0BC1" to 70.0,
        "\u0B85\u0BB1\u0BC1\u0BAA\u0BA4\u0BC1" to 60.0,
        "\u0B90\u0BAE\u0BCD\u0BAA\u0BA4\u0BC1" to 50.0,
        "\u0BA8\u0BBE\u0BB1\u0BCD\u0BAA\u0BA4\u0BC1" to 40.0,
        "\u0BAE\u0BC1\u0BAA\u0BCD\u0BAA\u0BA4\u0BC1" to 30.0,
        "\u0B87\u0BB0\u0BC1\u0BAA\u0BA4\u0BC1" to 20.0,
        "\u0BAA\u0BA4\u0BBF\u0BA9\u0BC8\u0BA8\u0BCD\u0BA4\u0BC1" to 15.0,
        "\u0BAA\u0BA4\u0BCD\u0BA4\u0BC1" to 10.0,
        "\u0B85\u0B9E\u0BCD\u0B9A\u0BC1" to 5.0
    )

    private fun parseTamilCompoundAmount(text: String): Double? {
        // Handle "<thousands> <hundreds/tens>" and "<hundreds-i> <tens>" in Tamil script
        val tokens = text.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        for (i in tokens.indices) {
            val tok = tokens[i]
            val next = tokens.getOrNull(i + 1)
            // Compound "ஆயிரத்து <tail>" (1000 + tail)
            if (tok == "\u0B86\u0BAF\u0BBF\u0BB0\u0BA4\u0BCD\u0BA4\u0BC1" && next != null) {
                val tail = TAMIL_UNIT_VALUES[next] ?: 0.0
                if (tail > 0.0) return 1000.0 + tail
            }
            // Compound "ரெண்டாயிரத்து / இரண்டாயிரத்து <tail>" (2000 + tail)
            if ((tok == "\u0BB0\u0BC6\u0BA3\u0BCD\u0B9F\u0BBE\u0BAF\u0BBF\u0BB0\u0BA4\u0BCD\u0BA4\u0BC1" ||
                    tok == "\u0B87\u0BB0\u0BA3\u0BCD\u0B9F\u0BBE\u0BAF\u0BBF\u0BB0\u0BA4\u0BCD\u0BA4\u0BC1") && next != null
            ) {
                val tail = TAMIL_UNIT_VALUES[next] ?: 0.0
                if (tail > 0.0) return 2000.0 + tail
            }
            // Compound "<hundreds-prefix> <tens>" (e.g., "இருநூற்று ஐம்பது" = 250)
            val base = TAMIL_UNIT_VALUES[tok]
            if (base != null && base in 100.0..900.0 && next != null) {
                val tail = TAMIL_UNIT_VALUES[next]
                if (tail != null && tail in 1.0..99.0) {
                    return base + tail
                }
            }
        }
        return null
    }

    private val NUMBER_WORDS: List<Pair<String, Double>> = listOf(
        "ambathaayiram" to 50000.0,
        "ambadhu aayiram" to 50000.0,
        "naappathaayiram" to 40000.0,
        "muppathaayiram" to 30000.0,
        "iruvathaayiram" to 20000.0,
        "iruvadhu aayiram" to 20000.0,
        "pathinanjaayiram" to 15000.0,
        "pathaayiram" to 10000.0,
        "pathu aayiram" to 10000.0,
        "anjaayiram" to 5000.0,
        "anju aayiram" to 5000.0,
        "naalaayiram" to 4000.0,
        "naalu aayiram" to 4000.0,
        "moonaayiram" to 3000.0,
        "moonu aayiram" to 3000.0,
        "rendara aayiram" to 2500.0,
        "rendaayiram" to 2000.0,
        "rendu aayiram" to 2000.0,
        "onnara aayiram" to 1500.0,
        "aayirathi ainooru" to 1500.0,
        "oru aayiram" to 1000.0,
        "aayiram" to 1000.0,
        "thollaayiram" to 900.0,
        "onbadhu nooru" to 900.0,
        "ennooru" to 800.0,
        "ettu nooru" to 800.0,
        "elanooru" to 700.0,
        "elu nooru" to 700.0,
        "arunooru" to 600.0,
        "aaru nooru" to 600.0,
        "ainooru" to 500.0,
        "anju nooru" to 500.0,
        "naanooru" to 400.0,
        "naalu nooru" to 400.0,
        "munnooru" to 300.0,
        "moonu nooru" to 300.0,
        "irunooru" to 200.0,
        "rendu nooru" to 200.0,
        "oru nooru" to 100.0,
        "nooru" to 100.0,
        "ara latcham" to 50000.0,
        "arai latcham" to 50000.0,
        "oru latcham" to 100000.0,
        "latcham" to 100000.0,
        "oru kodi" to 10000000.0,
        "kodi" to 10000000.0,
        "fifty thousand" to 50000.0,
        "forty thousand" to 40000.0,
        "thirty thousand" to 30000.0,
        "twenty five thousand" to 25000.0,
        "twenty thousand" to 20000.0,
        "fifteen thousand" to 15000.0,
        "twelve thousand" to 12000.0,
        "ten thousand" to 10000.0,
        "five thousand" to 5000.0,
        "four thousand" to 4000.0,
        "three thousand" to 3000.0,
        "two thousand five hundred" to 2500.0,
        "twenty five hundred" to 2500.0,
        "two thousand" to 2000.0,
        "fifteen hundred" to 1500.0,
        "one thousand five hundred" to 1500.0,
        "one thousand" to 1000.0,
        "nine hundred" to 900.0,
        "eight hundred" to 800.0,
        "seven hundred" to 700.0,
        "six hundred" to 600.0,
        "five hundred" to 500.0,
        "four hundred" to 400.0,
        "three hundred" to 300.0,
        "two hundred" to 200.0,
        "one hundred" to 100.0
    )

    private val TANGLISH_UNIT_VALUES = mapOf(
        "oru" to 1.0, "one" to 1.0,
        "rendu" to 2.0, "two" to 2.0,
        "moonu" to 3.0, "three" to 3.0,
        "naalu" to 4.0, "four" to 4.0,
        "anju" to 5.0, "anjhu" to 5.0, "five" to 5.0,
        "aaru" to 6.0, "six" to 6.0,
        "elu" to 7.0, "seven" to 7.0,
        "ettu" to 8.0, "eight" to 8.0,
        "nine" to 9.0,
        "noothi" to 100.0, "irunoothi" to 200.0, "munnoothi" to 300.0, "naanoothi" to 400.0,
        "ainoothi" to 500.0, "arunoothi" to 600.0, "elunoothi" to 700.0, "ennoothi" to 800.0,
        "thollaayirathi" to 900.0,
        "nooru" to 100.0, "irunooru" to 200.0, "munnooru" to 300.0, "naanooru" to 400.0,
        "ainooru" to 500.0, "arunooru" to 600.0, "elanooru" to 700.0, "ennooru" to 800.0,
        "thollaayiram" to 900.0,
        "pathu" to 10.0, "ten" to 10.0,
        "pannerendu" to 12.0, "pathinainju" to 15.0,
        "iruvadhu" to 20.0, "twenty" to 20.0,
        "muppadhu" to 30.0, "thirty" to 30.0,
        "naappadhu" to 40.0, "forty" to 40.0,
        "ambadhu" to 50.0, "fifty" to 50.0,
        "aruvadhu" to 60.0, "sixty" to 60.0,
        "eluvadhu" to 70.0, "seventy" to 70.0,
        "enbadhu" to 80.0, "eighty" to 80.0,
        "thonnooru" to 90.0, "ninety" to 90.0
    )

    private fun parseCompoundSpokenAmount(lower: String): Double? {
        COMPOUND_TANGLISH_AMOUNT_REGEX.find(lower)?.let { m ->
            val multToken = m.groupValues[1].trim()
            val mult = if (multToken.isBlank()) 1.0 else (TANGLISH_UNIT_VALUES[multToken] ?: 1.0)
            val tail = TANGLISH_UNIT_VALUES[m.groupValues[2].trim()] ?: 0.0
            return mult * 1000.0 + tail
        }
        COMPOUND_HUNDRED_TENS_REGEX.find(lower)?.let { m ->
            val hundred = TANGLISH_UNIT_VALUES[m.groupValues[1].trim()] ?: 0.0
            val tailKey = m.groupValues[2].trim().replace(WHITESPACE_REGEX, " ")
            val tail = if (tailKey == "iruvathi anju" || tailKey == "iruvathu anju") 25.0 else (TANGLISH_UNIT_VALUES[tailKey] ?: 0.0)
            if (hundred > 0.0 && tail > 0.0) return hundred + tail
        }
        COMPOUND_EN_HUNDRED_REGEX.find(lower)?.let { m ->
            val multToken = m.groupValues[1].trim()
            val mult = if (multToken.isBlank()) 1.0 else (TANGLISH_UNIT_VALUES[multToken] ?: 1.0)
            val tens = TANGLISH_UNIT_VALUES[m.groupValues[2].trim()] ?: 0.0
            val ones = if (m.groupValues[3].isBlank()) 0.0 else (TANGLISH_UNIT_VALUES[m.groupValues[3].trim()] ?: 0.0)
            return mult * 100.0 + tens + ones
        }
        return null
    }

    private fun normalizeTanglishText(lower: String): String {
        return TANGLISH_SUFFIX_REGEX.replace(lower) { m ->
            val stem = m.groupValues[1]
            val keepAsIs = setOf("vanilla", "umbrella", "gorilla", "manila", "dollar", "tequila", "villa")
            val matchStems = setOf(
                "movie", "lunch", "dinner", "petrol", "diesel", "coffee", "tea", "chai",
                "gpay", "phonepe", "paytm", "upi", "cash", "bank", "card",
                "kadai", "hotel", "vandi", "rent", "bill", "auto", "bus", "train",
                "metro", "swiggy", "zomato", "zepto", "blinkit", "amazon", "flipkart",
                "uber", "ola", "rapido", "food", "tiffin", "milk", "water", "wifi",
                "recharge", "doctor", "hospital", "medical", "office", "veedu", "school",
                "college", "salon", "bike", "car", "scooty", "biryani", "biriyani",
                "briyani", "dosa", "dosai", "idli", "idly", "parotta", "porotta",
                "padam", "marundhu", "marunthu", "sambalam", "salary", "shop", "mall"
            )
            if (!keepAsIs.contains(m.value) && stem in matchStems) {
                "$stem ${m.groupValues[2]}"
            } else {
                m.value
            }
        }
    }

    fun fallbackParseVoiceCommand(prompt: String): ParsedVoiceExpense {
        val hasTamilScript = containsTamilScript(prompt)
        val normalizedDigits = if (hasTamilScript) normalizeTamilDigits(prompt) else prompt
        // Strip Indian/international thousand separators inside numbers (e.g., "1,50,000" -> "150000", "15,000" -> "15000")
        val normalized = normalizedDigits.replace(COMMA_IN_NUMBER_REGEX, "")
        val rawLower = normalized.lowercase().trim()
        val lower = if (hasTamilScript) rawLower else normalizeTanglishText(rawLower)
        val scope = FinanceScope.PERSONAL

        // 2. Explicit Income vs Expense Detection (English, Tanglish & Tamil script)
        val isCreditCard = lower.contains("credit card") || lower.contains("credit-card") ||
            (hasTamilScript && TAMIL_CREDIT_CARD_MARKERS.any { lower.contains(it) })
        val isIncome = !isCreditCard && (
            lower.contains("salary") || lower.contains("sambalam") ||
            lower.contains("varavu") || lower.contains("received") ||
            lower.contains("earned") || lower.contains("income") ||
            lower.contains("got paid") || lower.contains("credited") ||
            lower.contains("credit aachu") || lower.contains("credit aagiduchu") ||
            lower.contains("bonus") || lower.contains("cashback") ||
            lower.contains("cash back") || lower.contains("freelanc") ||
            lower.contains("refund") || lower.contains("reimbursement") ||
            lower.contains("dividend") || lower.contains("allowance") ||
            lower.contains("pocket money") || lower.contains("stipend") ||
            lower.contains("panam vanthuchu") || lower.contains("kaasu vanthuchu") ||
            lower.contains("vanthuchu") || lower.contains("vandhuchu") ||
            lower.contains("vandhadhu") || lower.contains("kidaichathu") ||
            lower.contains("kedachathu") || lower.contains("potanga") ||
            lower.contains("anupinanga") || lower.contains("kuduthanga") ||
            lower.contains("profit") || lower.contains("vanthathu") ||
            (hasTamilScript && TAMIL_INCOME_MARKERS.any { lower.contains(it) })
        )

        val type = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE

        // 3. Payment Method Extraction (English, Tanglish & Tamil script)
        val paymentMethod = when {
            lower.contains("upi") || lower.contains("gpay") || lower.contains("g pay") ||
            lower.contains("g-pay") || lower.contains("gee pay") || lower.contains("google pay") ||
            lower.contains("phonepe") || lower.contains("phone pe") || lower.contains("phone pay") ||
            lower.contains("paytm") || lower.contains("pay tm") || lower.contains("scan") ||
            lower.contains("scanner") || lower.contains("qr") || lower.contains("bhim") ||
            lower.contains("online payment") ||
            (hasTamilScript && TAMIL_UPI_MARKERS.any { lower.contains(it) }) -> "UPI"
            lower.contains("cash") || lower.contains("rokkam") || lower.contains("kai kaasu") ||
            (hasTamilScript && TAMIL_CASH_MARKERS.any { lower.contains(it) }) -> "Cash"
            lower.contains("credit card") || lower.contains("credit") || Regex("""\bcc\b""").containsMatchIn(lower) ||
            (hasTamilScript && TAMIL_CREDIT_CARD_MARKERS.any { lower.contains(it) }) -> "Credit Card"
            lower.contains("debit card") || lower.contains("debit") || lower.contains("card") ||
            (hasTamilScript && TAMIL_DEBIT_CARD_MARKERS.any { lower.contains(it) }) -> "Debit Card"
            lower.contains("bank") || lower.contains("transfer") || lower.contains("netbanking") ||
            lower.contains("net banking") || lower.contains("neft") || lower.contains("imps") ||
            (hasTamilScript && TAMIL_BANK_MARKERS.any { lower.contains(it) }) -> "Bank Transfer"
            else -> "UPI"
        }

        // 4. Amount Extraction (Tamil script, compound Tanglish/English, word numbers, 'k'/'lakh'/'crore', currency-tagged, verb-tagged, fallback max number)
        var detectedAmount: Double? = null

        if (hasTamilScript) {
            detectedAmount = parseTamilCompoundAmount(lower)
            if (detectedAmount == null || detectedAmount <= 0.0) {
                for ((word, wordVal) in TAMIL_NUMBER_WORDS) {
                    if (lower.contains(word)) {
                        detectedAmount = wordVal
                        break
                    }
                }
            }
        }

        if (detectedAmount == null || detectedAmount <= 0.0) {
            detectedAmount = parseCompoundSpokenAmount(lower)
        }

        if (detectedAmount == null || detectedAmount <= 0.0) {
            for ((word, wordVal) in NUMBER_WORDS) {
                val pattern = Regex("""\b${Regex.escape(word)}\b""")
                if (pattern.containsMatchIn(lower)) {
                    detectedAmount = wordVal
                    break
                }
            }
        }

        if (detectedAmount == null || detectedAmount <= 0.0) {
            val multMatch = MULTIPLIER_REGEX.find(lower)
            if (multMatch != null) {
                val base = multMatch.groupValues[1].toDoubleOrNull() ?: 0.0
                val unit = multMatch.groupValues[2].lowercase()
                val mult = when {
                    unit == "k" || unit == "thousand" -> 1000.0
                    unit.startsWith("la") -> 100000.0
                    unit.startsWith("cr") -> 10000000.0
                    else -> 1.0
                }
                if (base > 0) {
                    detectedAmount = base * mult
                }
            }
        }

        if (detectedAmount == null || detectedAmount <= 0.0) {
            val currencyMatch = CURRENCY_AMOUNT_REGEX.find(lower)
            if (currencyMatch != null) {
                detectedAmount = currencyMatch.groupValues[1].toDoubleOrNull()
                    ?: currencyMatch.groupValues[2].toDoubleOrNull()
            }
            if (detectedAmount == null || detectedAmount <= 0.0) {
                val allNumbers = NUMBER_TOKEN_REGEX.findAll(lower)
                    .mapNotNull { it.value.toDoubleOrNull() }
                    .filter { it > 0.0 && it <= 10_000_000.0 }
                    .toList()
                val taggedMatch = TAGGED_AMOUNT_REGEX.find(lower)?.groupValues?.get(1)?.toDoubleOrNull()
                detectedAmount = when {
                    taggedMatch != null && (allNumbers.isEmpty() || taggedMatch >= (allNumbers.maxOrNull() ?: 0.0) * 0.5) -> taggedMatch
                    else -> allNumbers.maxOrNull()
                }
            }
        }

        // 5. Item and Category Matching (English, Tanglish & Tamil script)
        var matchedMeta: ItemMeta? = null
        var bestKeyword = ""
        if (hasTamilScript) {
            for ((key, meta) in TAMIL_UNICODE_ITEM_DICTIONARY) {
                if (lower.contains(key) && key.length > bestKeyword.length) {
                    bestKeyword = key
                    matchedMeta = meta
                }
            }
        }
        if (matchedMeta == null) {
            for ((key, meta) in ENGLISH_ITEM_DICTIONARY) {
                val matches = if (key.length <= 5 && key.all { it.isLetterOrDigit() }) {
                    val pattern = if (key.length >= 3) """\b${Regex.escape(key)}s?\b""" else """\b${Regex.escape(key)}\b"""
                    Regex(pattern).containsMatchIn(lower)
                } else {
                    lower.contains(key)
                }
                if (matches && key.length > bestKeyword.length) {
                    bestKeyword = key
                    matchedMeta = meta
                }
            }
        }

        val finalAmount = detectedAmount ?: 0.0
        val englishLower = if (hasTamilScript) sanitizeToEnglishText(lower) else lower
        val finalTitle = sanitizeToEnglishText(
            matchedMeta?.standardName ?: run {
                val clean = englishLower.replace(CLEAN_STOPWORDS_REGEX, " ")
                    .replace(CLEAN_AMOUNT_REGEX, " ")
                    .replace(CURRENCY_SYMBOL_REGEX, " ")
                    .trim()
                    .replace(WHITESPACE_REGEX, " ")
                if (clean.isNotBlank()) clean.split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                else (if (isIncome) "Income" else "Expense")
            },
            if (isIncome) "Income" else "Expense"
        )
        val finalCategory = if (isIncome) {
            matchedMeta?.category ?: "Salary & Income"
        } else {
            matchedMeta?.category ?: "Food & Dining"
        }
        val finalNote = if (hasTamilScript) {
            "Voice entry (Tamil to English): $finalTitle"
        } else {
            sanitizeToEnglishText(prompt, finalTitle)
        }

        return ParsedVoiceExpense(
            title = finalTitle,
            amount = finalAmount,
            type = type,
            category = finalCategory,
            paymentMethod = paymentMethod,
            note = finalNote,
            scope = scope
        )
    }
}
