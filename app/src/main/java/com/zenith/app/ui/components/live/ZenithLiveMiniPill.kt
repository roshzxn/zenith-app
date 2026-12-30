package com.zenith.app.ui.components.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.ai.live.LiveDetectedLanguage
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.ai.live.LiveVoiceUiState
import com.zenith.app.ui.theme.ZenithTheme

/**
 * Dynamic-Island inspired floating Liquid Glass pill shown above the bottom navigation bar
 * while Live Voice stays active after navigating to another tab or tapping Minimize.
 */
@Composable
fun ZenithLiveMiniPill(
    visible: Boolean,
    state: LiveVoiceUiState,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val haptic = LocalHapticFeedback.current

    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) {
            fadeIn(tween(1))
        } else {
            slideInVertically(tween(260)) { it } + fadeIn(tween(200))
        },
        exit = if (reducedMotion) {
            fadeOut(tween(1))
        } else {
            slideOutVertically(tween(200)) { it } + fadeOut(tween(160))
        },
        modifier = modifier
    ) {
        val isDark = ZenithTheme.isDark
        val accent = when (state.sessionState) {
            is LiveSessionState.Speaking -> ZenithTheme.accentCyan
            is LiveSessionState.Listening -> ZenithTheme.accentGreen
            is LiveSessionState.ToolCalling,
            is LiveSessionState.Thinking -> ZenithTheme.accentPreset.swatchColor
            is LiveSessionState.Muted,
            is LiveSessionState.Connecting,
            is LiveSessionState.Reconnecting -> ZenithTheme.accentAmber
            is LiveSessionState.Error -> ZenithTheme.accentRed
            is LiveSessionState.Closing -> ZenithTheme.accentCyan
            is LiveSessionState.Idle -> ZenithTheme.textSecondary
        }

        val isWaveformLive = state.sessionState is LiveSessionState.Speaking ||
            (state.sessionState is LiveSessionState.Listening && !state.isMicMuted && !state.isMicSilenced)
        val liveAudioLevel = if (state.sessionState is LiveSessionState.Speaking) {
            state.modelAudioLevel
        } else {
            state.userAudioLevel
        }

        val primaryText = when (val s = state.sessionState) {
            is LiveSessionState.Closing -> s.farewellText
            is LiveSessionState.ToolCalling -> s.label
            is LiveSessionState.Speaking -> state.liveAssistantCaption.ifBlank {
                if (state.detectedLanguage == LiveDetectedLanguage.TAMIL) "Speaking Tamil…" else "Speaking…"
            }
            is LiveSessionState.Listening -> state.liveUserCaption.ifBlank {
                if (state.isMicSilenced) "Mic busy — tap to type" else "Listening…"
            }
            is LiveSessionState.Thinking -> "Thinking…"
            is LiveSessionState.Connecting -> state.connectingHint
            is LiveSessionState.Reconnecting -> "Reconnecting…"
            is LiveSessionState.Muted -> "Microphone muted"
            is LiveSessionState.Error -> "Tap to retry"
            is LiveSessionState.Idle -> "Zenith Live"
        }

        val pillFill = if (isDark) {
            Color(0xFF0A1120).copy(alpha = 0.94f)
        } else {
            ZenithTheme.cardSurface.copy(alpha = 0.96f)
        }

        Surface(
            shape = RoundedCornerShape(29.dp),
            color = pillFill,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = if (isDark) 0.72f else 0.55f),
                        Color.White.copy(alpha = if (isDark) 0.22f else 0.85f),
                        accent.copy(alpha = if (isDark) 0.30f else 0.25f)
                    )
                )
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(29.dp),
                    ambientColor = accent.copy(alpha = 0.32f),
                    spotColor = accent.copy(alpha = 0.28f)
                )
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExpand()
                }
                .testTag("live_mini_pill")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZenithLiveOrb(
                    sessionState = state.sessionState,
                    userAudioLevel = state.userAudioLevel,
                    modelAudioLevel = state.modelAudioLevel,
                    size = 34.dp,
                    showSpectrum = false
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Zenith Live",
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp,
                            color = accent,
                            maxLines = 1
                        )
                        if (isWaveformLive) {
                            ZenithMiniWaveform(
                                active = true,
                                level = liveAudioLevel,
                                color = accent,
                                barCount = 4,
                                width = 14.dp,
                                height = 10.dp
                            )
                        }
                        if (state.detectedLanguage != LiveDetectedLanguage.AUTO) {
                            val badge = if (state.detectedLanguage == LiveDetectedLanguage.TAMIL) "TA" else "EN"
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = accent.copy(alpha = 0.18f),
                                modifier = Modifier.testTag("live_mini_lang_badge")
                            ) {
                                Text(
                                    text = badge,
                                    fontSize = 8.5.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.5.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = primaryText,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isMicMuted) ZenithTheme.accentAmber.copy(alpha = 0.22f)
                            else ZenithTheme.cardVariantSurface.copy(alpha = 0.85f)
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleMute()
                        }
                        .testTag("live_mini_mute_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (state.isMicMuted) "Unmute Mic" else "Mute Mic",
                        tint = if (state.isMicMuted) ZenithTheme.accentAmber else ZenithTheme.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFFEF4444), Color(0xFFBE123C))
                            )
                        )
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onEnd()
                        }
                        .testTag("live_mini_end_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "End Live Voice",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
