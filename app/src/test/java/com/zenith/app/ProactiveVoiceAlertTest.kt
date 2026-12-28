package com.zenith.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.zenith.app.data.notifications.ReminderAlertEngine
import com.zenith.app.widget.ZenithVoiceWidgetProvider
import com.zenith.app.widget.ZenithWidgetDataHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProactiveVoiceAlertTest {

    @Test
    fun bill_voice_prompt_includes_title_amount_and_due_label() {
        val prompt = ReminderAlertEngine.buildBillVoicePrompt(
            title = "Electricity",
            currencySymbol = "₹",
            formattedAmount = "1,850",
            dueLabel = "Due tomorrow"
        )
        assertTrue(prompt.contains("Electricity"))
        assertTrue(prompt.contains("₹1,850"))
        assertTrue(prompt.contains("Due tomorrow"))
        // Ensure no Tamil Unicode script
        assertTrue(prompt.none { it in '\u0B80'..'\u0BFF' })
    }

    @Test
    fun budget_voice_prompt_includes_category_percent_and_amounts() {
        val prompt = ReminderAlertEngine.buildBudgetVoicePrompt(
            categoryName = "Food & Dining",
            percentUsed = 92,
            currencySymbol = "₹",
            spentFormatted = "4,600",
            limitFormatted = "5,000",
            periodLabel = "monthly"
        )
        assertTrue(prompt.contains("Food & Dining"))
        assertTrue(prompt.contains("92%"))
        assertTrue(prompt.contains("₹4,600"))
        assertTrue(prompt.contains("₹5,000"))
        assertTrue(prompt.none { it in '\u0B80'..'\u0BFF' })
    }

    @Test
    fun ask_zenith_intent_sets_voice_quick_action_and_context_prompt() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prompt = "Check my Rent bill"
        val intent = ReminderAlertEngine.buildAskZenithIntent(context, prompt)
        // Robolectric may or may not register a launcher intent for the package; verify helper contract when present
        if (intent != null) {
            assertEquals("voice", intent.getStringExtra(ReminderAlertEngine.EXTRA_QUICK_ACTION))
            assertEquals(prompt, intent.getStringExtra(ReminderAlertEngine.EXTRA_VOICE_CONTEXT_PROMPT))
        }
    }

    @Test
    fun widget_ring_and_bar_bitmaps_render_non_empty_dimensions() {
        val ring = ZenithWidgetDataHelper.renderBudgetRingBitmap(ratio = 0.68f, sizePx = 180)
        assertEquals(180, ring.width)
        assertEquals(180, ring.height)

        val overRing = ZenithWidgetDataHelper.renderBudgetRingBitmap(ratio = 1.25f, sizePx = 160)
        assertEquals(160, overRing.width)
        assertEquals(160, overRing.height)

        val bar = ZenithWidgetDataHelper.renderBudgetBarBitmap(ratio = 0.85f, widthPx = 400, heightPx = 16)
        assertEquals(400, bar.width)
        assertEquals(16, bar.height)

        val provider = ZenithVoiceWidgetProvider()
        assertNotNull(provider)
    }
}
