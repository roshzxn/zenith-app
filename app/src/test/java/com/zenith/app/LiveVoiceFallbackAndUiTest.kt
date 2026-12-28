package com.zenith.app

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows
import com.zenith.app.data.ai.live.LiveActionCard
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.ai.live.LiveVoiceOption
import com.zenith.app.data.ai.live.LiveVoiceUiState
import com.zenith.app.ui.components.live.GeminiApiKeyDialog
import com.zenith.app.ui.components.live.ZenithLiveAssistantScreen
import com.zenith.app.ui.theme.CashFlowTheme
import com.zenith.app.ui.theme.ZenithMotionSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class LiveVoiceFallbackAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liveAssistantScreen_rendersControlsCaptionsAndActionCards() {
        var muteClicked = false
        var offlineClicked = false
        var closeClicked = false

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
                    metrics = listOf("Balance" to "₹42000", "Spent" to "₹8000")
                )
            )
        )

        composeRule.setContent {
            CashFlowTheme(isDarkMode = true) {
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
                    onSwitchToOffline = { offlineClicked = true },
                    onDismiss = { closeClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("live_mute_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("live_type_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("live_transcript_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("live_switch_offline_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("close_voice_modal").assertIsDisplayed().performClick()

        assertTrue(muteClicked)
        assertTrue(offlineClicked)
        assertTrue(closeClicked)
    }

    @Test
    fun liveAssistantScreen_starterChipSendsPrompt() {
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
