package com.zenith.app

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.zenith.app.data.upi.MessengerFilterMode
import com.zenith.app.data.upi.NotificationAppPolicyStore
import com.zenith.app.data.upi.NotificationMetadata
import com.zenith.app.data.upi.ParserProfile
import com.zenith.app.data.upi.UpiNotificationParseOutcome
import com.zenith.app.data.upi.UpiNotificationParser
import com.zenith.app.ui.components.NotificationAppSelectorDialog
import com.zenith.app.ui.theme.CashFlowTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WhatsAppAndCustomAppPolicyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext<Application>()
        NotificationAppPolicyStore.init(context)
        NotificationAppPolicyStore.applyPreset(context, "RESET_DEFAULTS")
    }

    @Test
    fun whatsapp_is_disabled_by_default_and_blocks_chat_messages() {
        assertEquals(MessengerFilterMode.OFF, NotificationAppPolicyStore.getMessengerFilterMode(context))
        assertFalse(NotificationAppPolicyStore.isPackageAllowed("com.whatsapp"))
        assertFalse(NotificationAppPolicyStore.isPackageAllowed("com.whatsapp.w4b"))

        val offOutcome = UpiNotificationParser.parseWithOutcome(
            packageName = "com.whatsapp",
            title = "Rahul",
            text = "Bro I sent ₹500 on GPay yesterday",
            messengerFilterMode = NotificationAppPolicyStore.getMessengerFilterMode(context)
        )
        assertTrue(offOutcome is UpiNotificationParseOutcome.Ignored)

        // Even when Strict Bank Alerts Only mode is enabled, casual / group chats must still be ignored
        NotificationAppPolicyStore.setMessengerFilterMode(context, MessengerFilterMode.STRICT_BANK_ALERTS_ONLY)
        assertTrue(NotificationAppPolicyStore.isPackageAllowed("com.whatsapp"))

        val groupChatOutcome = UpiNotificationParser.parseWithOutcome(
            packageName = "com.whatsapp",
            title = "College Buddies (4 messages): Alex",
            text = "Paid ₹1200 for Pizza party send ₹300 each",
            metadata = NotificationMetadata(
                isGroupConversation = true,
                hasMessagingStyleMessages = true,
                conversationTitle = "College Buddies"
            ),
            messengerFilterMode = NotificationAppPolicyStore.getMessengerFilterMode(context)
        )
        assertTrue(groupChatOutcome is UpiNotificationParseOutcome.Ignored)

        val casualChatOutcome = UpiNotificationParser.parseWithOutcome(
            packageName = "com.whatsapp",
            title = "Mom",
            text = "Did you pay ₹450 to electricity office today?",
            metadata = NotificationMetadata(
                isGroupConversation = false,
                hasMessagingStyleMessages = true
            ),
            messengerFilterMode = NotificationAppPolicyStore.getMessengerFilterMode(context)
        )
        assertTrue(casualChatOutcome is UpiNotificationParseOutcome.Ignored)
    }

    @Test
    fun whatsapp_pay_structured_alert_parses_only_when_explicitly_opted_in() {
        NotificationAppPolicyStore.setMessengerFilterMode(context, MessengerFilterMode.STRICT_BANK_ALERTS_ONLY)

        val validPayAlert = UpiNotificationParser.parseWithOutcome(
            packageName = "com.whatsapp",
            title = "WhatsApp Pay",
            text = "You paid ₹450 to Swiggy via UPI Ref No 412345678901",
            metadata = NotificationMetadata(
                isGroupConversation = false,
                hasMessagingStyleMessages = false
            ),
            messengerFilterMode = NotificationAppPolicyStore.getMessengerFilterMode(context),
            customProfile = ParserProfile.MESSENGER_STRICT
        )
        assertTrue(validPayAlert is UpiNotificationParseOutcome.Parsed)
        val parsed = (validPayAlert as UpiNotificationParseOutcome.Parsed).payment
        assertEquals(450.0, parsed.amount, 0.01)
        assertEquals("412345678901", parsed.upiTransactionId)
    }

    @Test
    fun custom_app_toggle_and_selector_dialog_ui_persist_policy() {
        val customPkg = "com.custom.bankapp"
        assertFalse(NotificationAppPolicyStore.isPackageAllowed(customPkg))

        NotificationAppPolicyStore.setPackageEnabled(context, customPkg, true, ParserProfile.BANK_OR_SMS)
        assertTrue(NotificationAppPolicyStore.isPackageAllowed(customPkg))
        assertEquals(ParserProfile.BANK_OR_SMS, NotificationAppPolicyStore.getParserProfile(customPkg))

        composeTestRule.setContent {
            CashFlowTheme(isDarkMode = true) {
                NotificationAppSelectorDialog(onDismiss = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("notification_app_selector_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("whatsapp_filter_policy_card").assertIsDisplayed()

        // Switch WhatsApp filter policy to Strict Bank Alerts Only
        composeTestRule
            .onNodeWithTag("whatsapp_mode_strict_bank_alerts_only")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(
            MessengerFilterMode.STRICT_BANK_ALERTS_ONLY,
            NotificationAppPolicyStore.getMessengerFilterMode(context)
        )

        // Filter apps list for Google Pay and verify row displays
        composeTestRule.onNodeWithTag("search_notification_apps_input").performScrollTo().performTextInput("Google Pay")
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("app_policy_row_com.google.android.apps.nbu.paisa.user")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
