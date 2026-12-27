package com.zenith.app

import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.models.TransactionType
import org.junit.Assert.*
import org.junit.Test

class VoiceAiParsingTest {

    @Test
    fun testVoiceExpense_LunchUpi() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Spent 350 for lunch via UPI")
        assertEquals("Lunch", result.title)
        assertEquals(350.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Food & Dining", result.category)
        assertEquals("UPI", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_ElectricityBillCash() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Paid 1200 for electricity bill cash")
        assertEquals("Electricity Bill", result.title)
        assertEquals(1200.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Bills & Utilities", result.category)
        assertEquals("Cash", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_PetrolPhonePe() {
        val result = GeminiAiService.fallbackParseVoiceCommand("500 petrol via PhonePe")
        assertEquals("Petrol / Fuel", result.title)
        assertEquals(500.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Transportation", result.category)
        assertEquals("UPI", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_GroceriesCreditCard() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Groceries 1500 with credit card")
        assertEquals("Groceries", result.title)
        assertEquals(1500.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Shopping", result.category)
        assertEquals("Credit Card", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_MovieTickets() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Spent 700 on movie tickets")
        assertEquals("Movie Tickets", result.title)
        assertEquals(700.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Entertainment", result.category)
    }

    @Test
    fun testVoiceExpense_CoffeeCash() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Coffee 80 cash")
        assertEquals("Coffee", result.title)
        assertEquals(80.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Food & Dining", result.category)
        assertEquals("Cash", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_HouseRentBankTransfer() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Paid 12000 rent via bank transfer")
        assertEquals("House Rent", result.title)
        assertEquals(12000.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Housing & Rent", result.category)
        assertEquals("Bank Transfer", result.paymentMethod)
    }

    @Test
    fun testVoiceIncome_MonthlySalaryInBank() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Received 50000 salary from office in bank")
        assertEquals("Monthly Salary", result.title)
        assertEquals(50000.0, result.amount, 0.01)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Salary & Income", result.category)
        assertEquals("Bank Transfer", result.paymentMethod)
    }

    @Test
    fun testVoiceIncome_FreelancePayment() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Received 15000 freelance payment")
        assertEquals("Freelance Payment", result.title)
        assertEquals(15000.0, result.amount, 0.01)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Salary & Income", result.category)
    }

    @Test
    fun testVoiceIncome_CashbackGPay() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Got 200 cashback on Google Pay")
        assertEquals("Cashback", result.title)
        assertEquals(200.0, result.amount, 0.01)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Investments", result.category)
        assertEquals("UPI", result.paymentMethod)
    }

    @Test
    fun testVoiceIncome_BonusCredit() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Got 5000 bonus credit")
        assertEquals("Bonus", result.title)
        assertEquals(5000.0, result.amount, 0.01)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Salary & Income", result.category)
    }

    @Test
    fun testVoiceExpense_AmountMultiplier_K() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Received 50k salary in bank")
        assertEquals("Monthly Salary", result.title)
        assertEquals(50000.0, result.amount, 0.01)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Salary & Income", result.category)
    }

    @Test
    fun testVoiceExpense_AmountMultiplier_Lakh() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Paid 1.5 lakh for car loan bank")
        assertEquals(150000.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
    }

    @Test
    fun testVoiceExpense_PersonalScopeForFamilyKeywords() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Family groceries 2500 credit card")
        assertEquals(com.zenith.app.data.models.FinanceScope.PERSONAL, result.scope)
        assertEquals("Groceries", result.title)
        assertEquals(2500.0, result.amount, 0.01)
        assertEquals("Shopping", result.category)
        assertEquals("Credit Card", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_SharedTextDefaultsToPersonalScope() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Shared house rent 15000 bank transfer")
        assertEquals(com.zenith.app.data.models.FinanceScope.PERSONAL, result.scope)
        assertEquals("House Rent", result.title)
        assertEquals(15000.0, result.amount, 0.01)
        assertEquals("Housing & Rent", result.category)
    }

    @Test
    fun testVoiceExpense_DomainEntities_SwiggyAndRapido() {
        val swiggy = GeminiAiService.fallbackParseVoiceCommand("Swiggy dinner 450 UPI")
        assertEquals("Swiggy Order", swiggy.title)
        assertEquals(450.0, swiggy.amount, 0.01)
        assertEquals("Food & Dining", swiggy.category)

        val rapido = GeminiAiService.fallbackParseVoiceCommand("Rapido ride 65 cash")
        assertEquals("Rapido Ride", rapido.title)
        assertEquals(65.0, rapido.amount, 0.01)
        assertEquals("Transportation", rapido.category)
        assertEquals("Cash", rapido.paymentMethod)
    }

    @Test
    fun testVoiceExpense_TanglishRomanizedKeywords() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Saapadu 180 selavu UPI")
        assertEquals(180.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Food & Dining", result.category)
        assertEquals("UPI", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_TanglishMovie_InnaikuMovieSelavu() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Innaiku movie ki 250 selavu")
        assertEquals(250.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Entertainment", result.category)
        assertEquals("Movie Tickets", result.title)
    }

    @Test
    fun testVoiceExpense_TanglishVeetuVaadagai_PersonalScope() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Veetu vaadagai 15000 bank transfer")
        assertEquals(15000.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Housing & Rent", result.category)
        assertEquals(com.zenith.app.data.models.FinanceScope.PERSONAL, result.scope)
        assertEquals("Bank Transfer", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_TanglishAppavukkuMarundhu() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Appavukku marundhu vanginen 450 PhonePe")
        assertEquals(450.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Healthcare", result.category)
        assertEquals(com.zenith.app.data.models.FinanceScope.PERSONAL, result.scope)
        assertEquals("UPI", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_TanglishNumberWords_Ainooru() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Petrol ainooru selavu")
        assertEquals(500.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Transportation", result.category)
    }

    @Test
    fun testVoiceExpense_TanglishNumberWords_Rendaayiram() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Provisions rendaayiram Google Pay")
        assertEquals(2000.0, result.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertEquals("Shopping", result.category)
    }

    @Test
    fun testVoiceExpense_TanglishNumberWords_Pathaayiram() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Office sambalam pathaayiram vanthuchu")
        assertEquals(10000.0, result.amount, 0.01)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Salary & Income", result.category)
    }

    @Test
    fun testVoiceExpense_MissingAmountReturnsZeroAndUniqueRequestId() {
        val first = GeminiAiService.fallbackParseVoiceCommand("Lunch at cafe")
        val second = GeminiAiService.fallbackParseVoiceCommand("Lunch at cafe")
        assertEquals(0.0, first.amount, 0.001)
        assertEquals(com.zenith.app.data.models.FinanceScope.PERSONAL, first.scope)
        assertNotEquals(first.requestId, second.requestId)
    }

    @Test
    fun testVoiceExpense_SpokenEnglishNumberWords() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Two thousand for dinner with family")
        assertEquals(2000.0, result.amount, 0.01)
        assertEquals(com.zenith.app.data.models.FinanceScope.PERSONAL, result.scope)
        assertEquals("Dinner", result.title)
        assertEquals("Food & Dining", result.category)
    }

    @Test
    fun testVoiceExpense_SpokenEnglishTenThousand() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Paid ten thousand rent via bank transfer")
        assertEquals(10000.0, result.amount, 0.01)
        assertEquals("House Rent", result.title)
        assertEquals("Housing & Rent", result.category)
        assertEquals("Bank Transfer", result.paymentMethod)
    }

    @Test
    fun testVoiceExpense_RelativesDefaultToPersonalScope() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Medicines for mother 750")
        assertEquals(750.0, result.amount, 0.01)
        assertEquals(com.zenith.app.data.models.FinanceScope.PERSONAL, result.scope)
        assertEquals("Medicines", result.title)
        assertEquals("Healthcare", result.category)
    }

    @Test
    fun testVoiceExpense_TanglishAmbathaayiram() {
        val result = GeminiAiService.fallbackParseVoiceCommand("Office salary ambathaayiram vanthathu")
        assertEquals(50000.0, result.amount, 0.01)
        assertEquals(TransactionType.INCOME, result.type)
        assertEquals("Monthly Salary", result.title)
        assertEquals("Salary & Income", result.category)
    }

    @Test
    fun testVoiceExpense_SubMillisecondPreParseLatency() {
        val testPhrases = listOf(
            "Spent 350 for lunch via UPI",
            "Paid 1200 electricity bill cash",
            "Groceries 1500 with credit card",
            "Received 50000 salary in bank",
            "Two thousand for dinner with family"
        )
        // Warm up JIT
        for (p in testPhrases) {
            GeminiAiService.fallbackParseVoiceCommand(p)
        }
        val start = System.nanoTime()
        for (i in 0 until 100) {
            for (p in testPhrases) {
                val res = GeminiAiService.fallbackParseVoiceCommand(p)
                assertTrue(res.amount > 0)
                assertTrue(res.title.isNotBlank())
            }
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        val avgPerParseMs = elapsedMs / 500.0
        // Average execution time should be under 2 milliseconds for instantaneous UI rendering
        assertTrue("Pre-parse took $avgPerParseMs ms on avg, expected < 2.0ms", avgPerParseMs < 2.0)
    }

    @Test
    fun testVoiceExpense_TaggedAmountWinsOverQuantityAndStripsTamilScript() {
        val quantityFirst = GeminiAiService.fallbackParseVoiceCommand("Bought 2 pizzas for 500 rs")
        assertEquals(500.0, quantityFirst.amount, 0.01)
        assertEquals("Pizza", quantityFirst.title)
        assertEquals("Food & Dining", quantityFirst.category)

        // Ensure Tamil Unicode numerals (\u0BE8\u0BEB\u0BE6 = 250) normalize to ASCII digits and Tamil glyphs are stripped
        val sampleWithTamil = "Coffee \u0B95\u0BBE\u0BAA\u0BBF \u0BE8\u0BEB\u0BE6 rs GPay"
        val sanitized = GeminiAiService.sanitizeToEnglishText(sampleWithTamil, "Voice Entry")
        assertEquals("Coffee 250 rs GPay", sanitized)
        assertTrue(sanitized.none { it.code in 0x0B80..0x0BFF })

        val parsedSanitized = GeminiAiService.fallbackParseVoiceCommand(sampleWithTamil)
        assertEquals(250.0, parsedSanitized.amount, 0.01)
        assertEquals("Coffee", parsedSanitized.title)
        assertTrue(parsedSanitized.note.none { it.code in 0x0B80..0x0BFF })
    }

    @Test
    fun testVoiceExpense_TamilScriptTranslatesStrictlyToEnglish() {
        val tamilRange = 0x0B80..0x0BFF

        // "Lunch 250 rupees Google Pay" in Tamil script
        val lunch = GeminiAiService.fallbackParseVoiceCommand(
            "\u0BAE\u0BA4\u0BBF\u0BAF \u0B89\u0BA3\u0BB5\u0BC1 250 \u0BB0\u0BC2\u0BAA\u0BBE\u0BAF\u0BCD \u0B95\u0BC2\u0B95\u0BC1\u0BB3\u0BCD \u0BAA\u0BC7"
        )
        assertEquals(250.0, lunch.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, lunch.type)
        assertEquals("Food & Dining", lunch.category)
        assertEquals("Lunch", lunch.title)
        assertEquals("UPI", lunch.paymentMethod)
        assertTrue(lunch.title.none { it.code in tamilRange })
        assertTrue(lunch.category.none { it.code in tamilRange })
        assertTrue(lunch.paymentMethod.none { it.code in tamilRange })
        assertTrue(lunch.note.none { it.code in tamilRange })

        // "Petrol five hundred rupees cash" in Tamil script
        val petrol = GeminiAiService.fallbackParseVoiceCommand(
            "\u0BAA\u0BC6\u0B9F\u0BCD\u0BB0\u0BCB\u0BB2\u0BCD \u0B90\u0BA8\u0BCD\u0BA8\u0BC2\u0BB1\u0BC1 \u0BB0\u0BC2\u0BAA\u0BBE\u0BAF\u0BCD \u0BB0\u0BCA\u0B95\u0BCD\u0B95\u0BAE\u0BCD"
        )
        assertEquals(500.0, petrol.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, petrol.type)
        assertEquals("Transportation", petrol.category)
        assertEquals("Petrol / Fuel", petrol.title)
        assertEquals("Cash", petrol.paymentMethod)
        assertTrue(petrol.note.none { it.code in tamilRange })

        // "Salary fifty thousand bank" in Tamil script
        val salary = GeminiAiService.fallbackParseVoiceCommand(
            "\u0B9A\u0BAE\u0BCD\u0BAA\u0BB3\u0BAE\u0BCD \u0B90\u0BAE\u0BCD\u0BAA\u0BA4\u0BBE\u0BAF\u0BBF\u0BB0\u0BAE\u0BCD \u0BB5\u0B99\u0BCD\u0B95\u0BBF"
        )
        assertEquals(50000.0, salary.amount, 0.01)
        assertEquals(TransactionType.INCOME, salary.type)
        assertEquals("Salary & Income", salary.category)
        assertEquals("Monthly Salary", salary.title)
        assertEquals("Bank Transfer", salary.paymentMethod)
        assertTrue(salary.note.none { it.code in tamilRange })

        // "House rent 15000" in Tamil script
        val rent = GeminiAiService.fallbackParseVoiceCommand(
            "\u0BB5\u0BC0\u0B9F\u0BCD\u0B9F\u0BC1 \u0BB5\u0BBE\u0B9F\u0B95\u0BC8 15000"
        )
        assertEquals(15000.0, rent.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, rent.type)
        assertEquals("Housing & Rent", rent.category)
        assertEquals("House Rent", rent.title)
        assertTrue(rent.note.none { it.code in tamilRange })

        // "Medicine bought 450 PhonePe" in Tamil script
        val medicine = GeminiAiService.fallbackParseVoiceCommand(
            "\u0BAE\u0BB0\u0BC1\u0BA8\u0BCD\u0BA4\u0BC1 \u0BB5\u0BBE\u0B99\u0BCD\u0B95\u0BBF\u0BA9\u0BC7\u0BA9\u0BCD 450 PhonePe"
        )
        assertEquals(450.0, medicine.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, medicine.type)
        assertEquals("Healthcare", medicine.category)
        assertEquals("Medicines / Pharmacy", medicine.title)
        assertEquals("UPI", medicine.paymentMethod)
        assertTrue(medicine.note.none { it.code in tamilRange })
    }

    @Test
    fun testVoiceExpense_SpacedTanglishNumberWords() {
        val petrol = GeminiAiService.fallbackParseVoiceCommand("Petrol anju nooru cash")
        assertEquals(500.0, petrol.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, petrol.type)
        assertEquals("Transportation", petrol.category)
        assertEquals("Cash", petrol.paymentMethod)

        val groceries = GeminiAiService.fallbackParseVoiceCommand("Groceries rendu aayiram UPI")
        assertEquals(2000.0, groceries.amount, 0.01)
        assertEquals(TransactionType.EXPENSE, groceries.type)
        assertEquals("Shopping", groceries.category)
        assertEquals("UPI", groceries.paymentMethod)
    }

    @Test
    fun testVoiceExpense_TanglishSuffixJoinedAndSttVariants() {
        val movie = GeminiAiService.fallbackParseVoiceCommand("Movieki 250 gpayla poten")
        assertEquals(250.0, movie.amount, 0.01)
        assertEquals("Movie Tickets", movie.title)
        assertEquals("Entertainment", movie.category)
        assertEquals("UPI", movie.paymentMethod)

        val petrol = GeminiAiService.fallbackParseVoiceCommand("Petrolku 500 cashla potten")
        assertEquals(500.0, petrol.amount, 0.01)
        assertEquals("Petrol / Fuel", petrol.title)
        assertEquals("Transportation", petrol.category)
        assertEquals("Cash", petrol.paymentMethod)

        val biriyani = GeminiAiService.fallbackParseVoiceCommand("Innaiku 3 biriyani 750 rooba phonepe")
        assertEquals(750.0, biriyani.amount, 0.01)
        assertEquals("Biryani", biriyani.title)
        assertEquals("Food & Dining", biriyani.category)
        assertEquals("UPI", biriyani.paymentMethod)
    }

    @Test
    fun testVoiceExpense_QuantityVsActualAmountAndCompoundTanglishNumbers() {
        val coffees = GeminiAiService.fallbackParseVoiceCommand("Paid for 2 coffee 160")
        assertEquals(160.0, coffees.amount, 0.01)
        assertEquals("Coffee", coffees.title)

        val compound1 = GeminiAiService.fallbackParseVoiceCommand("Groceries aayirathi ainooru UPI")
        assertEquals(1500.0, compound1.amount, 0.01)
        assertEquals("Shopping", compound1.category)

        val compound2 = GeminiAiService.fallbackParseVoiceCommand("Auto irunoothi ambadhu cash")
        assertEquals(250.0, compound2.amount, 0.01)
        assertEquals("Transportation", compound2.category)
        assertEquals("Cash", compound2.paymentMethod)

        val half = GeminiAiService.fallbackParseVoiceCommand("Room rent onnara aayiram bankla")
        assertEquals(1500.0, half.amount, 0.01)
        assertEquals("Housing & Rent", half.category)
        assertEquals("Bank Transfer", half.paymentMethod)

        val halfLakh = GeminiAiService.fallbackParseVoiceCommand("Salary ara latcham vandhuchu")
        assertEquals(50000.0, halfLakh.amount, 0.01)
        assertEquals(TransactionType.INCOME, halfLakh.type)
        assertEquals("Salary & Income", halfLakh.category)
    }

    @Test
    fun testVoiceExpense_IndianCommaNumbersAndTamilCompoundNumbers() {
        val commaRent = GeminiAiService.fallbackParseVoiceCommand("House rent ₹15,000 bank transfer")
        assertEquals(15000.0, commaRent.amount, 0.01)
        assertEquals("Housing & Rent", commaRent.category)

        val commaSalary = GeminiAiService.fallbackParseVoiceCommand("Salary 1,50,000 bank")
        assertEquals(150000.0, commaSalary.amount, 0.01)
        assertEquals(TransactionType.INCOME, commaSalary.type)

        // "ஆயிரத்து ஐநூறு" (1500) + "மளிகை" (Groceries) in Tamil script
        val tamil1500 = GeminiAiService.fallbackParseVoiceCommand(
            "\u0BAE\u0BB3\u0BBF\u0B95\u0BC8 \u0B86\u0BAF\u0BBF\u0BB0\u0BA4\u0BCD\u0BA4\u0BC1 \u0B90\u0BA8\u0BC2\u0BB1\u0BC1"
        )
        assertEquals(1500.0, tamil1500.amount, 0.01)
        assertEquals("Shopping", tamil1500.category)
        assertTrue(tamil1500.title.none { it.code in 0x0B80..0x0BFF })
        assertTrue(tamil1500.note.none { it.code in 0x0B80..0x0BFF })

        // "இருநூற்று ஐம்பது" (250) + "ஆட்டோ" (Auto) in Tamil script
        val tamil250 = GeminiAiService.fallbackParseVoiceCommand(
            "\u0B86\u0B9F\u0BCD\u0B9F\u0BCB \u0B87\u0BB0\u0BC1\u0BA8\u0BC2\u0BB1\u0BCD\u0BB1\u0BC1 \u0B90\u0BAE\u0BCD\u0BAA\u0BA4\u0BC1"
        )
        assertEquals(250.0, tamil250.amount, 0.01)
        assertEquals("Transportation", tamil250.category)
        assertTrue(tamil250.title.none { it.code in 0x0B80..0x0BFF })
    }
}
