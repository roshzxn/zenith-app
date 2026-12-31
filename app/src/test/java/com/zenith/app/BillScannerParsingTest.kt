package com.zenith.app

import com.zenith.app.data.ai.GeminiAiService
import com.zenith.app.data.ai.live.TamilTransliterator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BillScannerParsingTest {

    @Test
    fun parseReceiptJson_handles21ItemBillAsSingleEntryAndStripsTamilScript() {
        val rawJson = """
            {
              "merchantName": "Jeni Stores (\u0B9C\u0BC6\u0BA9\u0BBF)",
              "receiptNumber": "JS/24-25/031237",
              "dateString": "23-12-2026",
              "timeString": "20:08:59",
              "category": "Shopping",
              "paymentMethod": "Cash",
              "subtotal": 1705.0,
              "discount": 0.0,
              "tax": 0.0,
              "totalAmount": 1705.0,
              "itemsSummary": "Veera Sivaji Rice 10kg, Meal Maker 200g, Garlic 1/2kg",
              "items": [
                {"name": "Veera Sivaji Rice 10kg", "quantity": 1, "unitPrice": 900, "totalPrice": 900},
                {"name": "Meal Maker 200g", "quantity": 1, "unitPrice": 30, "totalPrice": 30},
                {"name": "Fried Gram 250g", "quantity": 1, "unitPrice": 35, "totalPrice": 35},
                {"name": "Roasted Peanut 250g", "quantity": 1, "unitPrice": 50, "totalPrice": 50},
                {"name": "Aachi Royal Semiya Payasam", "quantity": 1, "unitPrice": 10, "totalPrice": 10},
                {"name": "Kuthuvilakku Semiya", "quantity": 2, "unitPrice": 18, "totalPrice": 36},
                {"name": "Long Red Chilli 100g", "quantity": 1, "unitPrice": 36, "totalPrice": 36},
                {"name": "Aachi Garam Masala", "quantity": 1, "unitPrice": 10, "totalPrice": 10},
                {"name": "Aachi Sambar Powder", "quantity": 1, "unitPrice": 9, "totalPrice": 9},
                {"name": "Aachi Biryani Masala", "quantity": 2, "unitPrice": 10, "totalPrice": 20},
                {"name": "Fenugreek 50g", "quantity": 1, "unitPrice": 9, "totalPrice": 9},
                {"name": "Cumin 50g", "quantity": 1, "unitPrice": 24, "totalPrice": 24},
                {"name": "Pepper 50g", "quantity": 1, "unitPrice": 48, "totalPrice": 48},
                {"name": "Fennel 50g", "quantity": 1, "unitPrice": 16, "totalPrice": 16},
                {"name": "Everest Pepper Rs.10", "quantity": 1, "unitPrice": 10, "totalPrice": 10},
                {"name": "GRB Ghee 50ml Jar", "quantity": 1, "unitPrice": 54, "totalPrice": 54},
                {"name": "Urad Dal 1/2kg", "quantity": 1, "unitPrice": 70, "totalPrice": 70},
                {"name": "Moong Dal 1/2kg", "quantity": 1, "unitPrice": 64, "totalPrice": 64},
                {"name": "Toor Dal 1/2kg", "quantity": 1, "unitPrice": 80, "totalPrice": 80},
                {"name": "Chana Dal 1/2kg", "quantity": 1, "unitPrice": 54, "totalPrice": 54},
                {"name": "Garlic 1/2kg", "quantity": 1, "unitPrice": 140, "totalPrice": 140}
              ]
            }
        """.trimIndent()

        val parsed = GeminiAiService.parseReceiptJson(rawJson, rawText = "", extractionSource = "VISION_AI")
        assertEquals("JS/24-25/031237", parsed.receiptNumber)
        assertEquals("23-12-2026", parsed.dateString)
        assertEquals(21, parsed.items.size)
        assertEquals(1705.0, parsed.totalAmount, 0.01)
        assertEquals(1705.0, parsed.items.sumOf { it.totalPrice }, 0.01)
        assertEquals("VISION_AI", parsed.extractionSource)
        assertFalse(TamilTransliterator.containsTamilScript(parsed.merchantName))
        assertTrue(parsed.items.none { TamilTransliterator.containsTamilScript(it.name) })
    }

    @Test
    fun fallbackParseReceipt_extractsBillNumberDateItemsAndTotal() {
        val sample = """
            FRESH MART SUPERMARKET
            Bill No: FM-2026-441
            Bill Date: 23-12-2026 20:08
            Milk 1L      2   30.00   60.00
            Bread Pack   1   45.00   45.00
            GST: 5.00
            Grand Total: 110.00
        """.trimIndent()

        val parsed = GeminiAiService.fallbackParseReceipt(sample)
        assertEquals("FRESH MART SUPERMARKET", parsed.merchantName)
        assertEquals("FM-2026-441", parsed.receiptNumber)
        assertEquals("23-12-2026", parsed.dateString)
        assertEquals("20:08", parsed.timeString)
        assertEquals(5.0, parsed.tax, 0.01)
        assertEquals(110.0, parsed.totalAmount, 0.01)
        assertEquals(2, parsed.items.size)
    }
}
