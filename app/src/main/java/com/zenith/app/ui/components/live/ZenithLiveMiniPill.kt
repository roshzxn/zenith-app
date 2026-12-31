package com.zenith.app.ui.components.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.ai.live.LiveDetectedLanguage
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.ai.live.LiveVoiceUiState
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Floating draggable, edge-snapping Zuppi mascot overlay replacing the static mini pill.
 * - Starts on the right edge above the bottom navigation bar.
 * - Drag anywhere inside safe app bounds; snaps smoothly to the nearest left/right edge on release.
 * - Shows a subtle Gemini-style subtitle bubble beside Zuppi (auto-flips side based on snapped edge).
 * - Tap Zuppi or subtitle to expand full-screen Live Voice.
 * - Keeps compact circular Mute & End buttons tucked neatly beneath Zuppi.
 * - Preserves all existing testTags: live_mini_pill, live_mini_lang_badge, live_mini_mute_btn, live_mini_end_btn.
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
    val density = LocalDensity.current

    if (!visible) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val edgePadPx = with(density) { 10.dp.toPx() }
        val topPadPx = with(density) { 12.dp.toPx() }
        val bottomNavClearPx = with(density) { 90.dp.toPx() }
        val scope = rememberCoroutineScope()

        var lastMeasured by remember { mutableStateOf(IntSize(0, 0)) }
        var isSnappedRight by remember { mutableStateOf(true) }
        var hasCustomY by remember { mutableStateOf(false) }
        var savedYPx by remember { mutableFloatStateOf(0f) }
        var isDragging by remember { mutableStateOf(false) }
        var dragX by remember { mutableFloatStateOf(0f) }
        var dragY by remember { mutableFloatStateOf(0f) }
        val snapAnimX = remember { Animatable(1f) } // 0f = left edge, 1f = right edge

        val dragScale by animateFloatAsState(
            targetValue = if (isDragging) 1.06f else 1f,
            animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.65f, stiffness = 420f),
            label = "zuppi_drag_scale"
        )

        val isDark = ZenithTheme.isDark
        val accent = when (state.sessionState) {
            is LiveSessionState.Listening -> Color(0xFFB6FF3B)
            is LiveSessionState.Speaking -> ZenithTheme.accentCyan
            is LiveSessionState.ToolCalling,
            is LiveSessionState.Thinking -> ZenithTheme.accentCyan
            is LiveSessionState.Muted -> ZenithTheme.textSecondary
            is LiveSessionState.Connecting,
            is LiveSessionState.Reconnecting -> ZenithTheme.accentAmber
            is LiveSessionState.Error -> ZenithTheme.accentRed
            is LiveSessionState.Closing -> Color(0xFF5BE26B)
            is LiveSessionState.Idle -> Color(0xFF5BE26B)
        }

        val isWaveformLive = state.sessionState is LiveSessionState.Speaking ||
            (state.sessionState is LiveSessionState.Listening && !state.isMicMuted && !state.isMicSilenced)
        val liveAudioLevel = if (state.sessionState is LiveSessionState.Speaking) {
            state.modelAudioLevel
        } else {
            state.userAudioLevel
        }

        val subtitleText = when (val s = state.sessionState) {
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
            is LiveSessionState.Muted -> "Muted"
            is LiveSessionState.Error -> "Tap to retry"
            is LiveSessionState.Idle -> "Tap to talk"
        }

        val isSoftListening = state.sessionState is LiveSessionState.Listening &&
            state.liveUserCaption.isBlank() &&
            !state.isMicSilenced

        val bubbleFill = if (isDark) {
            Color(0xFF0E140E).copy(alpha = if (isSoftListening) 0.88f else 0.95f)
        } else {
            ZenithTheme.cardSurface.copy(alpha = if (isSoftListening) 0.92f else 0.98f)
        }

        val avatarColumn: @Composable () -> Unit = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onExpand()
                        }
                        .testTag("live_mini_pill"),
                    contentAlignment = Alignment.Center
                ) {
                    // Opaque carbon backing disc prevents bright switches/cards behind Zuppi from bleeding through its halo.
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.45f))
                            .clip(CircleShape)
                            .background(
                                if (isDark) Color(0xFF0A0D0A).copy(alpha = 0.92f)
                                else Color(0xFFF3F8F1).copy(alpha = 0.94f)
                            )
                    )
                    ZuppiMascot(
                        sessionState = state.sessionState,
                        userAudioLevel = state.userAudioLevel,
                        modelAudioLevel = state.modelAudioLevel,
                        size = 64.dp,
                        showRing = true,
                        isCompact = true
                    )
                }

                // Tiny Mute & End pills tucked right beneath Zuppi
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                if (state.isMicMuted) ZenithTheme.accentAmber
                                else if (isDark) Color(0xFF141B14).copy(alpha = 0.95f)
                                else ZenithTheme.cardSurface.copy(alpha = 0.96f)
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
                            tint = if (state.isMicMuted) Color(0xFF0A0A0A) else ZenithTheme.textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .shadow(6.dp, CircleShape)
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
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        val subtitleBubble: @Composable () -> Unit = {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isSnappedRight) 16.dp else 6.dp,
                    bottomEnd = if (isSnappedRight) 6.dp else 16.dp
                ),
                color = bubbleFill,
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isDark) 0.65f else 0.50f),
                            Color.White.copy(alpha = if (isDark) 0.18f else 0.80f)
                        )
                    )
                ),
                modifier = Modifier
                    .widthIn(min = 96.dp, max = 192.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(16.dp),
                        ambientColor = accent.copy(alpha = 0.24f),
                        spotColor = accent.copy(alpha = 0.18f)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExpand()
                    }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Zuppi",
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp,
                            color = accent,
                            maxLines = 1
                        )
                        if (isWaveformLive) {
                            ZenithMiniWaveform(
                                active = true,
                                level = liveAudioLevel,
                                color = accent,
                                barCount = 4,
                                width = 13.dp,
                                height = 9.dp
                            )
                        }
                        if (state.detectedLanguage != LiveDetectedLanguage.AUTO) {
                            val badge = if (state.detectedLanguage == LiveDetectedLanguage.TAMIL) "TA" else "EN"
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = accent.copy(alpha = 0.20f),
                                modifier = Modifier.testTag("live_mini_lang_badge")
                            ) {
                                Text(
                                    text = badge,
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitleText,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZenithTheme.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = true,
            enter = if (reducedMotion) fadeIn(tween(1)) else scaleIn(tween(220), initialScale = 0.85f) + fadeIn(tween(180)),
            exit = if (reducedMotion) fadeOut(tween(1)) else scaleOut(tween(180), targetScale = 0.85f) + fadeOut(tween(150)),
            modifier = Modifier.layout { measurable, constraints ->
                // Measure synchronously so frame 0 places Zuppi inside exact screen bounds with zero clipping.
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val w = placeable.width.toFloat()
                val h = placeable.height.toFloat()
                lastMeasured = IntSize(placeable.width, placeable.height)
                val minX = edgePadPx
                val maxX = (constraints.maxWidth - w - edgePadPx).coerceAtLeast(minX)
                val minY = topPadPx
                val maxY = (constraints.maxHeight - h - bottomNavClearPx).coerceAtLeast(minY)
                val baseX = minX + (maxX - minX) * snapAnimX.value
                val baseY = (if (hasCustomY) savedYPx else maxY).coerceIn(minY, maxY)
                val x = (if (isDragging) baseX + dragX else baseX).coerceIn(minX, maxX)
                val y = (if (isDragging) baseY + dragY else baseY).coerceIn(minY, maxY)
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeRelative(x.roundToInt(), y.roundToInt())
                }
            }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .scale(dragScale)
                    .pointerInput(maxWidthPx, maxHeightPx) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                dragX = 0f
                                dragY = 0f
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragX += dragAmount.x
                                dragY += dragAmount.y
                            },
                            onDragEnd = {
                                val w = lastMeasured.width.toFloat()
                                val h = lastMeasured.height.toFloat()
                                val minX = edgePadPx
                                val maxX = (maxWidthPx - w - edgePadPx).coerceAtLeast(minX)
                                val minY = topPadPx
                                val maxY = (maxHeightPx - h - bottomNavClearPx).coerceAtLeast(minY)
                                val baseX = minX + (maxX - minX) * snapAnimX.value
                                val baseY = (if (hasCustomY) savedYPx else maxY).coerceIn(minY, maxY)
                                val endX = (baseX + dragX).coerceIn(minX, maxX)
                                val endY = (baseY + dragY).coerceIn(minY, maxY)
                                val snapRight = (endX + w / 2f) >= (maxWidthPx / 2f)
                                val fraction = if (maxX > minX) ((endX - minX) / (maxX - minX)).coerceIn(0f, 1f) else 1f
                                isSnappedRight = snapRight
                                savedYPx = endY
                                hasCustomY = true
                                isDragging = false
                                dragX = 0f
                                dragY = 0f
                                scope.launch {
                                    snapAnimX.snapTo(fraction)
                                    val target = if (snapRight) 1f else 0f
                                    if (reducedMotion) snapAnimX.snapTo(target)
                                    else snapAnimX.animateTo(target, spring(dampingRatio = 0.78f, stiffness = 360f))
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragCancel = {
                                isDragging = false
                                dragX = 0f
                                dragY = 0f
                            }
                        )
                    }
                    .testTag("zuppi_floating_container")
            ) {
                if (isSnappedRight) {
                    subtitleBubble()
                    avatarColumn()
                } else {
                    avatarColumn()
                    subtitleBubble()
                }
            }
        }
    }
}
