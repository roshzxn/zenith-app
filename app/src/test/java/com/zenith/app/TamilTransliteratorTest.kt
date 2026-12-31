package com.zenith.app

import com.zenith.app.data.ai.live.TamilTransliterator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM tests for TamilTransliterator.
 * Strictly uses \u0BXX / \u09XX Unicode escapes so zero raw non-Latin glyphs appear in source files.
 */
class TamilTransliteratorTest {

    private fun assertNoTamil(output: String) {
        assertTrue(
            "Expected zero Tamil Unicode chars in: $output",
            output.none { it.code in 0x0B80..0x0BFF }
        )
    }

    @Test
    fun independentVowels_mapCleanly() {
        val cases = listOf(
            "\u0B85" to "a",
            "\u0B86" to "aa",
            "\u0B87" to "i",
            "\u0B88" to "ee",
            "\u0B89" to "u",
            "\u0B8A" to "oo",
            "\u0B8E" to "e",
            "\u0B8F" to "e",
            "\u0B90" to "ai",
            "\u0B92" to "o",
            "\u0B93" to "oo",
            "\u0B94" to "au"
        )
        for ((input, expected) in cases) {
            val actual = TamilTransliterator.transliterateToTanglish(input)
            assertEquals("Mismatch for codepoint ${input.first().code.toString(16)}", expected, actual)
            assertNoTamil(actual)
        }
    }

    @Test
    fun consonantsVowelSignsAndPulli_transliterateCommonWords() {
        val vanakkam = "\u0BB5\u0BA3\u0B95\u0BCD\u0B95\u0BAE\u0BCD"
        assertEquals("vanakkam", TamilTransliterator.transliterateToTanglish(vanakkam))

        val selavu = "\u0B9A\u0BC6\u0BB2\u0BB5\u0BC1"
        assertEquals("selavu", TamilTransliterator.transliterateToTanglish(selavu))

        val kaapi = "\u0B95\u0BBE\u0BAA\u0BBF"
        assertEquals("kaapi", TamilTransliterator.transliterateToTanglish(kaapi))

        val paarkalam = "\u0BAA\u0BBE\u0BB0\u0BCD\u0B95\u0BCD\u0B95\u0BB2\u0BBE\u0BAE\u0BCD"
        assertEquals("paarkkalaam", TamilTransliterator.transliterateToTanglish(paarkalam))

        assertEquals("ah", TamilTransliterator.transliterateToTanglish("\u0B85\u0B83"))
    }

    @Test
    fun realWorldTanglishSmoothing_producesNaturalPhrases() {
        val sollunga = "\u0B9A\u0BCA\u0BB2\u0BCD\u0BB2\u0BC1\u0B99\u0BCD\u0B95"
        assertEquals("sollunga", TamilTransliterator.transliterateToTanglish(sollunga))

        val ungalukku = "\u0B89\u0B99\u0BCD\u0B95\u0BB3\u0BC1\u0B95\u0BCD\u0B95\u0BC1"
        assertEquals("ungalukku", TamilTransliterator.transliterateToTanglish(ungalukku))

        val eppadi = "\u0B8E\u0BAA\u0BCD\u0BAA\u0B9F\u0BBF"
        assertEquals("eppadi", TamilTransliterator.transliterateToTanglish(eppadi))

        val saringa = "\u0B9A\u0BB0\u0BBF\u0B99\u0BCD\u0B95"
        assertEquals("saringa", TamilTransliterator.transliterateToTanglish(saringa))

        val pesalaam = "\u0BAA\u0BC7\u0B9A\u0BB2\u0BBE\u0BAE\u0BCD"
        assertEquals("pesalaam", TamilTransliterator.transliterateToTanglish(pesalaam))

        val kekkuthunga = "\u0B95\u0BC7\u0B95\u0BCD\u0B95\u0BC1\u0BA4\u0BC1\u0B99\u0BCD\u0B95"
        assertEquals("kekkuthunga", TamilTransliterator.transliterateToTanglish(kekkuthunga))

        val paaththuPoonga = "\u0BAA\u0BBE\u0BA4\u0BCD\u0BA4\u0BC1 \u0BAA\u0BCB\u0B99\u0BCD\u0B95"
        assertEquals("paaththu poonga", TamilTransliterator.transliterateToTanglish(paaththuPoonga))

        val mannichchidunga = "\u0BAE\u0BA9\u0BCD\u0BA9\u0BBF\u0B9A\u0BCD\u0B9A\u0BBF\u0B9F\u0BC1\u0B99\u0BCD\u0B95"
        assertEquals("mannichchidunga", TamilTransliterator.transliterateToTanglish(mannichchidunga))
    }

    @Test
    fun granthaLigaturesAndDigits_transliterateProperly() {
        val kshaa = "\u0B95\u0BCD\u0BB7\u0BBE"
        assertEquals("kshaa", TamilTransliterator.transliterateToTanglish(kshaa))

        val ksh = "\u0B95\u0BCD\u0BB7\u0BCD"
        assertEquals("ksh", TamilTransliterator.transliterateToTanglish(ksh))

        val grantha = "\u0B9C\u0B9C\u0BCD \u0BB6 \u0BB7 \u0BB8 \u0BB9"
        val out = TamilTransliterator.transliterateToTanglish(grantha)
        assertEquals("jaj sha sha sa ha", out)
        assertNoTamil(out)

        val tamilDigits = "\u0BE6\u0BE7\u0BE8\u0BE9\u0BEA\u0BEB\u0BEC\u0BED\u0BEE\u0BEF"
        assertEquals("0123456789", TamilTransliterator.transliterateToTanglish(tamilDigits))
    }

    @Test
    fun mixedTamilEnglishAndCurrency_preservesEnglishAndRupee() {
        val mixed = "Budget ₹5000 \u0B95\u0BCD\u0B95\u0BC1 ₹250 UPI \u0B9A\u0BC6\u0BB2\u0BB5\u0BC1."
        val out = TamilTransliterator.transliterateToTanglish(mixed)
        assertTrue(out.contains("Budget ₹5000"))
        assertTrue(out.contains("₹250 UPI"))
        assertTrue(out.endsWith("."))
        assertFalse(out.contains(" ."))
        assertNoTamil(out)
    }

    @Test
    fun sanitizeCaptionForUi_stripsDevanagariAndUnsupportedScripts() {
        val pureNoise = "\u0939\u0947 \u0915\u0947\u0915\u0921\u093C\u093E"
        assertEquals("", TamilTransliterator.sanitizeCaptionForUi(pureNoise))

        val mixedNoise = "\u0939\u0947 Google, \u0915\u0947\u0915\u0921\u093C\u093E"
        val cleaned = TamilTransliterator.sanitizeCaptionForUi(mixedNoise)
        assertEquals("Google,", cleaned)
        assertTrue(cleaned.none { it.code in 0x0900..0x097F })

        val tamilAndCurrency = "UPI ₹250 \u0B9A\u0BC6\u0BB2\u0BB5\u0BC1!"
        val tamilClean = TamilTransliterator.sanitizeCaptionForUi(tamilAndCurrency)
        assertEquals("UPI ₹250 selavu!", tamilClean)
        assertNoTamil(tamilClean)
    }

    @Test
    fun sanitizeCaptionForUi_smoothsFinanceAndAppLoanwords() {
        assertEquals("home page-ku selkiren", TamilTransliterator.sanitizeCaptionForUi("hoom pejirku selkiren"))
        assertEquals("confirm sollavum", TamilTransliterator.sanitizeCaptionForUi("kanhpaarm sollavum"))
        assertEquals("ellaam clear aagiduchchu", TamilTransliterator.sanitizeCaptionForUi("ellaam kliyar aagiduchchu"))
        assertEquals("save button-ai thattavum", TamilTransliterator.sanitizeCaptionForUi("sev pattanaith thattavum"))
    }

    @Test
    fun appendChunk_joinsSplitCombiningMarkWithoutExtraSpace() {
        val sb = StringBuilder()
        TamilTransliterator.appendChunk(sb, "\u0B95")
        TamilTransliterator.appendChunk(sb, "\u0BBE")
        TamilTransliterator.appendChunk(sb, "\u0BAA\u0BBF")
        TamilTransliterator.appendChunk(sb, "done")
        TamilTransliterator.appendChunk(sb, "!")
        val out = TamilTransliterator.transliterateToTanglish(sb.toString())
        assertEquals("kaapi done!", out)
        assertNoTamil(out)
    }

    @Test
    fun containsTamilScript_andIsCombiningMark_detectAccurately() {
        assertTrue(TamilTransliterator.containsTamilScript("hello \u0B85"))
        assertFalse(TamilTransliterator.containsTamilScript("hello ₹250 world"))
        assertTrue(TamilTransliterator.isCombiningMark('\u0BCD'))
        assertTrue(TamilTransliterator.isCombiningMark('\u0BBE'))
        assertFalse(TamilTransliterator.isCombiningMark('\u0B95'))
        assertFalse(TamilTransliterator.isCombiningMark('a'))
    }
}
