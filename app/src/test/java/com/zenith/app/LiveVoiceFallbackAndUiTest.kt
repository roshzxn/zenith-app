package com.zenith.app

import android.Manifest
import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.zenith.app.data.ai.live.ChartBarItem
import com.zenith.app.data.ai.live.LiveActionCard
import com.zenith.app.data.ai.live.LiveDetectedLanguage
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.ai.live.LiveVoiceOption
import com.zenith.app.data.ai.live.LiveVoiceUiState
import com.zenith.app.data.ai.live.TransactionPreviewItem
import com.zenith.app.ui.components.live.GeminiApiKeyDialog
import com.zenith.app.ui.components.live.ZenithLiveActionCardItem
import com.zenith.app.ui.components.live.ZenithLiveAssistantScreen
import com.zenith.app.ui.components.live.ZenithLiveMiniPill
import com.zenith.app.ui.theme.CashFlowTheme
import com.zenith.app.ui.theme.ZenithMotionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class LiveVoiceFallbackAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liveAssistantScreen_rendersControlsCaptionsAndActionCards() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        var muteClicked = false
        var offlineClicked = false
        var closeClicked = false
        var minimizeClicked = false

        val state = LiveVoiceUiState(
            isActive = true,
            sessionState = LiveSessionState.Listening,
            userAudioLevel = 0.4f,
            liveUserCaption = "How much did I spend on food?",
            activeVoice = LiveVoiceOption.ZEPHYR,
            authModeLabel = "Your API Key (BYOK)",
            activeActionCards = listOf(
                LiveActionCard.MetricSummary(
                    heading = "This Month",
                    metrics = listOf("Balance" to "₹42000", "Income" to "+₹50000", "Spent" to "-₹8000")
                )
            )
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                ZenithLiveAssistantScreen(
                    state = state,
                    isFamilyMode = false,
                    showCaptions = true,
                    onToggleCaptions = {},
                    onSelectVoice = {},
                    onStartSession = {},
                    onToggleMute = { muteClicked = true },
                    onSendText = {},
                    onConfirmCard = {},
                    onUndoLoggedCard = {},
                    onDismissCard = {},
                    onMinimize = { minimizeClicked = true },
                    onSwitchToOffline = { offlineClicked = true },
                    onDismiss = { closeClicked = true }
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithTag("live_minimize_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("live_mute_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("live_type_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("live_transcript_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("live_switch_offline_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("close_voice_modal").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("YOU", useUnmergedTree = true).assertIsDisplayed()

        assertTrue(minimizeClicked)
        assertTrue(muteClicked)
        assertTrue(offlineClicked)
        assertTrue(closeClicked)
    }

    @Test
    fun liveAssistantScreen_starterChipAndGuideTabsWork() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        var sentPrompt: String? = null
        val state = LiveVoiceUiState(
            isActive = true,
            sessionState = LiveSessionState.Listening,
            activeVoice = LiveVoiceOption.ZEPHYR
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                ZenithLiveAssistantScreen(
                    state = state,
                    isFamilyMode = false,
                    showCaptions = true,
                    onToggleCaptions = {},
                    onSelectVoice = {},
                    onStartSession = {},
                    onToggleMute = {},
                    onSendText = { sentPrompt = it },
                    onConfirmCard = {},
                    onUndoLoggedCard = {},
                    onDismissCard = {},
                    onSwitchToOffline = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("starter_chip_monthly_summary").assertIsDisplayed().performClick()
        assertEquals("Monthly summary", sentPrompt)

        composeRule.onNodeWithTag("guide_tab_settings").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("Turn on OLED dark mode").assertIsDisplayed()

        composeRule.onNodeWithTag("guide_tab_tamil").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("Indha maasam evlo selavu?").assertIsDisplayed()

        composeRule.onNodeWithTag("guide_tab_navigate").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("Open budgets").assertIsDisplayed()
    }

    @Test
    fun liveAssistantScreen_showsTamilStatusAndClosingFarewell() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                ZenithLiveAssistantScreen(
                    state = LiveVoiceUiState(
                        isActive = true,
                        sessionState = LiveSessionState.Speaking,
                        detectedLanguage = LiveDetectedLanguage.TAMIL,
                        activeVoice = LiveVoiceOption.ZEPHYR
                    ),
                    isFamilyMode = false,
                    showCaptions = true,
                    onToggleCaptions = {},
                    onSelectVoice = {},
                    onStartSession = {},
                    onToggleMute = {},
                    onSendText = {},
                    onConfirmCard = {},
                    onUndoLoggedCard = {},
                    onDismissCard = {},
                    onSwitchToOffline = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("Speaking Tamil • interrupt anytime").assertIsDisplayed()
        composeRule.onNodeWithTag("live_detected_lang_badge", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun liveAssistantScreen_showsClosingBanner() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                ZenithLiveAssistantScreen(
                    state = LiveVoiceUiState(
                        isActive = true,
                        sessionState = LiveSessionState.Closing(farewellText = "Sari, paarkalam!", closeApp = false),
                        detectedLanguage = LiveDetectedLanguage.TAMIL,
                        activeVoice = LiveVoiceOption.ZEPHYR
                    ),
                    isFamilyMode = false,
                    showCaptions = true,
                    onToggleCaptions = {},
                    onSelectVoice = {},
                    onStartSession = {},
                    onToggleMute = {},
                    onSendText = {},
                    onConfirmCard = {},
                    onUndoLoggedCard = {},
                    onDismissCard = {},
                    onSwitchToOffline = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("Sari, paarkalam!").assertIsDisplayed()
    }

    @Test
    fun miniPill_rendersTamilBadgeAndHandlesControls() {
        var expanded = false
        var muted = false
        var ended = false

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                ZenithLiveMiniPill(
                    visible = true,
                    state = LiveVoiceUiState(
                        isActive = true,
                        sessionState = LiveSessionState.Speaking,
                        detectedLanguage = LiveDetectedLanguage.TAMIL
                    ),
                    onExpand = { expanded = true },
                    onToggleMute = { muted = true },
                    onEnd = { ended = true }
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(16L)
        composeRule.onNodeWithTag("live_mini_lang_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Speaking Tamil…").assertIsDisplayed()
        composeRule.onNodeWithTag("live_mini_mute_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("live_mini_end_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("live_mini_pill").assertIsDisplayed().performClick()

        assertTrue(muted)
        assertTrue(ended)
        assertTrue(expanded)
    }

    @Test
    fun richActionCards_renderAndTriggerUndoAndOpenTransaction() {
        var openedTxId: Long? = null
        var undoneSettingCardId: String? = null

        val txCard = LiveActionCard.TransactionList(
            heading = "Recent Transactions",
            items = listOf(
                TransactionPreviewItem(
                    txId = 99L,
                    title = "Swiggy Dinner",
                    category = "Food & Dining",
                    paymentMethod = "UPI",
                    dateLabel = "Today",
                    amount = 420.0,
                    isIncome = false,
                    currencySymbol = "₹"
                )
            )
        )
        val budgetsCard = LiveActionCard.BudgetsOverview(
            heading = "Budgets Overview",
            totalSpent = 4000.0,
            totalLimit = 10000.0,
            currencySymbol = "₹",
            items = listOf(LiveActionCard.BudgetStatus(category = "Food", spent = 2000.0, limit = 5000.0, currencySymbol = "₹"))
        )
        val chartCard = LiveActionCard.CategoryChart(
            heading = "Spending Breakdown",
            periodLabel = "This Month",
            items = listOf(ChartBarItem("Food & Dining", 2000.0, 67, 0)),
            totalAmount = 3000.0,
            currencySymbol = "₹"
        )
        val settingCard = LiveActionCard.SettingChanged(
            cardId = "sc-1",
            settingKey = "theme_mode",
            settingLabel = "Theme Mode",
            oldValue = "OBSIDIAN",
            newValue = "OLED",
            undoPayloadJson = """{"key":"theme_mode","raw_old_value":"OBSIDIAN"}"""
        )
        val statusCard = LiveActionCard.QuickStatus(
            title = "Cloud Sync Started",
            subtitle = "Sync now",
            iconKind = "SYNC",
            accentKind = "GREEN"
        )

        val goalsCard = LiveActionCard.GoalsOverview(
            heading = "Savings Goals",
            items = listOf(LiveActionCard.GoalStatus(title = "Bike", current = 0.0, target = 200000.0, currencySymbol = "₹"))
        )

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                Column {
                    ZenithLiveActionCardItem(txCard, {}, {}, {}, onOpenTransaction = { openedTxId = it })
                    ZenithLiveActionCardItem(goalsCard, {}, {}, {})
                    ZenithLiveActionCardItem(budgetsCard, {}, {}, {})
                    ZenithLiveActionCardItem(chartCard, {}, {}, {})
                    ZenithLiveActionCardItem(settingCard, {}, {}, {}, onUndoSetting = { undoneSettingCardId = it })
                    ZenithLiveActionCardItem(statusCard, {}, {}, {})
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithTag("live_tx_row_99").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("1 item", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 goal", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Budgets Overview").assertIsDisplayed()
        composeRule.onNodeWithText("Spending Breakdown").assertIsDisplayed()
        composeRule.onNodeWithTag("live_setting_undo_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Cloud Sync Started").assertIsDisplayed()

        assertEquals(99L, openedTxId)
        assertEquals("sc-1", undoneSettingCardId)
    }

    @Test
    fun geminiApiKeyDialog_allowsOfflineAndRemoveActions() {
        var removed = false
        var continuedOffline = false

        composeRule.setContent {
            CashFlowTheme(isDarkMode = true) {
                GeminiApiKeyDialog(
                    maskedSavedKey = "AIza••••7890",
                    launchedFromVoiceButton = true,
                    onKeySaved = { true },
                    onKeyRemoved = { removed = true },
                    onContinueOffline = { continuedOffline = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("input_gemini_api_key").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_get_free_gemini_key").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_remove_gemini_key").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_continue_offline_voice").performScrollTo().assertIsDisplayed().performClick()

        assertTrue(removed)
        assertTrue(continuedOffline)
    }

    @Test
    fun liveAssistantScreen_showsConnectingHintAndMicBusyState() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CashFlowTheme(isDarkMode = true, motionSpec = ZenithMotionSpec.REDUCED) {
                ZenithLiveAssistantScreen(
                    state = LiveVoiceUiState(
                        isActive = true,
                        sessionState = LiveSessionState.Listening,
                        isMicSilenced = true,
                        activeVoice = LiveVoiceOption.ZEPHYR
                    ),
                    isFamilyMode = false,
                    showCaptions = true,
                    onToggleCaptions = {},
                    onSelectVoice = {},
                    onStartSession = {},
                    onToggleMute = {},
                    onSendText = {},
                    onConfirmCard = {},
                    onUndoLoggedCard = {},
                    onDismissCard = {},
                    onSwitchToOffline = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("Mic in use by another app — type below").assertIsDisplayed()
        composeRule.onNodeWithTag("starter_chip_food_spend").assertIsDisplayed()
        composeRule.onNodeWithTag("starter_chip_upcoming_bills").assertIsDisplayed()
        composeRule.onNodeWithTag("starter_chip_log_250_lunch").assertIsDisplayed()
    }
}
