package com.zenith.app.ui.components.live

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.ui.theme.ZenithTheme
import kotlin.math.PI
import kotlin.math.sin

private val ZuppiLimeBright = Color(0xFFDDFF7A)
private val ZuppiLime = Color(0xFFB6FF3B)
private val ZuppiGlowGreen = Color(0xFF5BE26B)
private val ZuppiMossShadow = Color(0xFF1F6E1E)
private val ZuppiVisorDark = Color(0xFF070A08)
private val ZuppiVisorMid = Color(0xFF141A16)
private val ZuppiCyan = Color(0xFF22D3EE)
private val ZuppiAmber = Color(0xFFFBBF24)
private val ZuppiRed = Color(0xFFEF4444)
private val ZuppiSlate = Color(0xFF64748B)

/**
 * Custom volumetric Jetpack Compose mascot ("Zuppi") reacting to the exact same
 * [sessionState], [userAudioLevel], and [modelAudioLevel] inputs as ZenithLiveOrb.
 *
 * State expressions:
 * - Connecting / Reconnecting: Sleepy half-closed lids gently waking, rotating amber-lime arc
 * - Listening: Leaf perks up sharply, happy arcs, outer ring pulses with userAudioLevel
 * - Thinking / ToolCalling: Dot eyes glancing left-right, curious bob, sweep arc
 * - Speaking: Squash-and-stretch bounce & radiant glow synced to modelAudioLevel
 * - Muted: Dimmed (0.58 alpha), serene closed eyes, relaxed leaf
 * - Error: -11 deg head tilt, worried brows, crimson red ring
 * - Closing: Happy squinting eyes, right paw waves goodbye
 * - Idle: Calm breathing float, gentle leaf sway
 *
 * All infinite transitions are guarded behind !reducedMotion for Robolectric & accessibility safety.
 */
@Composable
fun ZuppiMascot(
    sessionState: LiveSessionState,
    userAudioLevel: Float,
    modelAudioLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 224.dp,
    showRing: Boolean = true,
    isCompact: Boolean = false
) {
    val reducedMotion = ZenithTheme.motionSpec.isReduced

    val targetLevel = when (sessionState) {
        is LiveSessionState.Speaking -> modelAudioLevel
        is LiveSessionState.Listening -> userAudioLevel
        is LiveSessionState.Thinking,
        is LiveSessionState.ToolCalling,
        is LiveSessionState.Connecting,
        is LiveSessionState.Reconnecting -> 0.25f
        else -> 0f
    }.coerceIn(0f, 1f)

    val smoothLevel by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.58f, stiffness = 260f),
        label = "zuppi_level"
    )

    val targetAlpha = if (sessionState is LiveSessionState.Muted) 0.58f else 1f
    val bodyAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(if (reducedMotion) 1 else 260),
        label = "zuppi_alpha"
    )

    val targetTiltDeg = when (sessionState) {
        is LiveSessionState.Error -> -11f
        is LiveSessionState.Thinking, is LiveSessionState.ToolCalling -> 3.5f
        else -> 0f
    }
    val headTilt by animateFloatAsState(
        targetValue = targetTiltDeg,
        animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.68f, stiffness = 220f),
        label = "zuppi_tilt"
    )

    val targetLeafBaseDeg = when (sessionState) {
        is LiveSessionState.Listening -> -18f // perks up alertly
        is LiveSessionState.Speaking -> -12f
        is LiveSessionState.Muted -> 16f // drooped while muted
        is LiveSessionState.Error -> 14f
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> 8f
        else -> -3f
    }
    val leafBaseAngle by animateFloatAsState(
        targetValue = targetLeafBaseDeg,
        animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.55f, stiffness = 240f),
        label = "zuppi_leaf_base"
    )

    val targetRingColor = when (sessionState) {
        is LiveSessionState.Listening -> ZuppiLime
        is LiveSessionState.Speaking -> ZuppiCyan
        is LiveSessionState.Thinking, is LiveSessionState.ToolCalling -> ZuppiCyan
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> ZuppiAmber
        is LiveSessionState.Error -> ZuppiRed
        is LiveSessionState.Muted -> ZuppiSlate
        is LiveSessionState.Closing -> ZuppiGlowGreen
        is LiveSessionState.Idle -> ZuppiGlowGreen.copy(alpha = 0.7f)
    }
    val ringColor by animateColorAsState(
        targetValue = targetRingColor,
        animationSpec = tween(if (reducedMotion) 1 else 360),
        label = "zuppi_ring_color"
    )

    val phase: Float
    val spin: Float
    val fastOsc: Float
    if (reducedMotion) {
        phase = 0f
        spin = 0f
        fastOsc = 0f
    } else {
        val infinite = rememberInfiniteTransition(label = "zuppi_anim")
        phase = infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "zuppi_phase"
        ).value
        spin = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "zuppi_spin"
        ).value
        fastOsc = infinite.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "zuppi_fast_osc"
        ).value
    }

    val hoodPath = remember { Path() }
    val leafPath = remember { Path() }
    val budPath = remember { Path() }
    val eyePath = remember { Path() }
    val zPath = remember { Path() }
    val sheenPath = remember { Path() }

    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f

        val isSpeaking = sessionState is LiveSessionState.Speaking
        val isListening = sessionState is LiveSessionState.Listening
        val isConnecting = sessionState is LiveSessionState.Connecting || sessionState is LiveSessionState.Reconnecting
        val isThinking = sessionState is LiveSessionState.Thinking || sessionState is LiveSessionState.ToolCalling
        val isError = sessionState is LiveSessionState.Error
        val isMuted = sessionState is LiveSessionState.Muted
        val isClosing = sessionState is LiveSessionState.Closing

        // Ambient & voice-reactive halo ring
        if (showRing) {
            val haloAlpha = when {
                isSpeaking -> (0.28f + smoothLevel * 0.24f).coerceAtMost(0.55f)
                isListening -> (0.20f + smoothLevel * 0.26f).coerceAtMost(0.50f)
                isError -> 0.30f
                isMuted -> 0.12f
                else -> 0.18f
            } * bodyAlpha

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ringColor.copy(alpha = haloAlpha),
                        (if (isSpeaking) ZuppiLime else ringColor).copy(alpha = haloAlpha * 0.35f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = s * 0.50f
                ),
                radius = s * 0.50f,
                center = Offset(cx, cy)
            )

            val ringRadius = s * (0.435f + (if (isListening || isSpeaking) smoothLevel * 0.042f else 0f))
            val ringStroke = (s * if (isCompact) 0.030f else 0.015f).coerceIn(2f, 5.5f)
            if (isConnecting || isThinking) {
                drawCircle(
                    color = ringColor.copy(alpha = 0.22f * bodyAlpha),
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = ringStroke * 0.8f)
                )
                rotate(degrees = spin, pivot = Offset(cx, cy)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(Color.Transparent, ringColor, ZuppiLime, Color.Transparent),
                            center = Offset(cx, cy)
                        ),
                        startAngle = 0f,
                        sweepAngle = 210f,
                        useCenter = false,
                        topLeft = Offset(cx - ringRadius, cy - ringRadius),
                        size = Size(ringRadius * 2f, ringRadius * 2f),
                        style = Stroke(width = ringStroke * 1.25f, cap = StrokeCap.Round)
                    )
                }
            } else {
                val activeRingAlpha = when {
                    isError -> 0.88f
                    isSpeaking -> (0.58f + smoothLevel * 0.38f).coerceAtMost(0.96f)
                    isListening -> (0.46f + smoothLevel * 0.44f).coerceAtMost(0.92f)
                    isMuted -> 0.32f
                    else -> 0.40f
                }
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            ringColor.copy(alpha = activeRingAlpha),
                            (if (isError) ZuppiRed else ZuppiLime).copy(alpha = activeRingAlpha * 0.72f),
                            ringColor.copy(alpha = activeRingAlpha)
                        ),
                        center = Offset(cx, cy)
                    ),
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = ringStroke)
                )
            }
        }

        // Character transform (bounce, squash-stretch, head tilt, gentle float)
        val floatY = when {
            reducedMotion -> 0f
            isSpeaking -> -s * (0.015f + smoothLevel * 0.048f) * (0.5f + 0.5f * sin(phase * 3f))
            isListening -> -s * 0.012f + sin(phase) * s * 0.012f
            isThinking -> sin(phase * 1.4f) * s * 0.018f
            isConnecting -> sin(phase * 0.9f) * s * 0.014f
            isClosing -> -s * 0.01f + sin(phase * 2.2f) * s * 0.016f
            isMuted -> s * 0.008f
            else -> sin(phase) * s * 0.016f
        }
        val squash = if (isSpeaking && !reducedMotion) smoothLevel * 0.06f * (0.5f + 0.5f * sin(phase * 3f)) else 0f
        val scaleX = 1f - squash * 0.55f
        val scaleY = 1f + squash
        val swayDeg = when {
            reducedMotion -> headTilt
            isClosing -> sin(phase * 2.2f) * 5f
            isThinking -> headTilt + sin(phase * 1.4f) * 3f
            else -> headTilt
        }

        withTransform({
            translate(left = 0f, top = floatY)
            rotate(degrees = swayDeg, pivot = Offset(cx, cy + s * 0.06f))
            scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset(cx, cy + s * 0.24f))
        }) {
            val charCy = cy + s * 0.045f

            // 1. Subtle soft feet when rendered at full/medium size
            if (!isCompact) {
                val footY = charCy + s * 0.255f
                drawOval(
                    color = ZuppiMossShadow.copy(alpha = 0.85f * bodyAlpha),
                    topLeft = Offset(cx - s * 0.165f, footY - s * 0.04f),
                    size = Size(s * 0.12f, s * 0.075f)
                )
                drawOval(
                    color = ZuppiMossShadow.copy(alpha = 0.85f * bodyAlpha),
                    topLeft = Offset(cx + s * 0.045f, footY - s * 0.04f),
                    size = Size(s * 0.12f, s * 0.075f)
                )
            }

            // 2. Animated sprout leaf pair at crown
            val crownPivot = Offset(cx, charCy - s * 0.22f)
            val leafOsc = when {
                reducedMotion -> 0f
                isSpeaking -> fastOsc * (6f + smoothLevel * 10f)
                isListening -> sin(phase * 2f) * 4f
                isThinking -> sin(phase * 1.8f) * 5f
                isClosing -> fastOsc * 7f
                else -> sin(phase * 1.1f) * 3f
            }
            rotate(degrees = leafBaseAngle + leafOsc, pivot = crownPivot) {
                // Stem
                drawLine(
                    color = ZuppiMossShadow.copy(alpha = bodyAlpha),
                    start = Offset(cx, crownPivot.y + s * 0.02f),
                    end = Offset(cx + s * 0.005f, crownPivot.y - s * 0.045f),
                    strokeWidth = (s * 0.022f).coerceAtLeast(2f),
                    cap = StrokeCap.Round
                )
                // Main plump right leaf
                leafPath.reset()
                val lRoot = Offset(cx + s * 0.004f, crownPivot.y - s * 0.032f)
                leafPath.moveTo(lRoot.x, lRoot.y)
                leafPath.cubicTo(
                    lRoot.x + s * 0.005f, lRoot.y - s * 0.115f,
                    lRoot.x + s * 0.125f, lRoot.y - s * 0.135f,
                    lRoot.x + s * 0.135f, lRoot.y - s * 0.105f
                )
                leafPath.cubicTo(
                    lRoot.x + s * 0.125f, lRoot.y - s * 0.015f,
                    lRoot.x + s * 0.045f, lRoot.y + s * 0.01f,
                    lRoot.x, lRoot.y
                )
                leafPath.close()
                drawPath(
                    path = leafPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            ZuppiLimeBright.copy(alpha = bodyAlpha),
                            ZuppiLime.copy(alpha = bodyAlpha),
                            ZuppiGlowGreen.copy(alpha = bodyAlpha)
                        ),
                        start = Offset(lRoot.x, lRoot.y - s * 0.12f),
                        end = Offset(lRoot.x + s * 0.11f, lRoot.y)
                    )
                )
                // Smaller left bud leaf
                budPath.reset()
                val bRoot = Offset(cx - s * 0.004f, crownPivot.y - s * 0.026f)
                budPath.moveTo(bRoot.x, bRoot.y)
                budPath.cubicTo(
                    bRoot.x - s * 0.025f, bRoot.y - s * 0.075f,
                    bRoot.x - s * 0.095f, bRoot.y - s * 0.068f,
                    bRoot.x - s * 0.092f, bRoot.y - s * 0.032f
                )
                budPath.cubicTo(
                    bRoot.x - s * 0.07f, bRoot.y + s * 0.002f,
                    bRoot.x - s * 0.02f, bRoot.y + s * 0.005f,
                    bRoot.x, bRoot.y
                )
                budPath.close()
                drawPath(
                    path = budPath,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            ZuppiLime.copy(alpha = bodyAlpha),
                            ZuppiGlowGreen.copy(alpha = bodyAlpha)
                        )
                    )
                )
            }

            // 3. Rounded volumetric hooded body
            val bodyW = s * 0.59f
            val bodyTop = charCy - s * 0.235f
            val bodyBot = charCy + s * 0.265f
            val bodyMidY = (bodyTop + bodyBot) / 2f
            hoodPath.reset()
            hoodPath.moveTo(cx, bodyTop)
            hoodPath.cubicTo(
                cx + bodyW * 0.44f, bodyTop,
                cx + bodyW * 0.54f, bodyMidY - s * 0.07f,
                cx + bodyW * 0.50f, bodyMidY + s * 0.06f
            )
            hoodPath.cubicTo(
                cx + bodyW * 0.48f, bodyBot - s * 0.02f,
                cx + bodyW * 0.26f, bodyBot,
                cx, bodyBot
            )
            hoodPath.cubicTo(
                cx - bodyW * 0.26f, bodyBot,
                cx - bodyW * 0.48f, bodyBot - s * 0.02f,
                cx - bodyW * 0.50f, bodyMidY + s * 0.06f
            )
            hoodPath.cubicTo(
                cx - bodyW * 0.54f, bodyMidY - s * 0.07f,
                cx - bodyW * 0.44f, bodyTop,
                cx, bodyTop
            )
            hoodPath.close()

            val speakingGlowBoost = if (isSpeaking) smoothLevel * 0.14f else 0f
            drawPath(
                path = hoodPath,
                brush = Brush.radialGradient(
                    colors = listOf(
                        ZuppiLimeBright.copy(alpha = (0.96f + speakingGlowBoost).coerceAtMost(1f) * bodyAlpha),
                        ZuppiLime.copy(alpha = bodyAlpha),
                        ZuppiGlowGreen.copy(alpha = bodyAlpha),
                        ZuppiMossShadow.copy(alpha = bodyAlpha)
                    ),
                    center = Offset(cx - s * 0.10f, bodyTop + s * 0.12f),
                    radius = s * 0.46f
                )
            )
            // Soft outer rim light
            drawPath(
                path = hoodPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f * bodyAlpha),
                        ZuppiLime.copy(alpha = 0.18f * bodyAlpha),
                        ZuppiMossShadow.copy(alpha = 0.42f * bodyAlpha)
                    ),
                    start = Offset(cx - bodyW * 0.5f, bodyTop),
                    end = Offset(cx + bodyW * 0.5f, bodyBot)
                ),
                style = Stroke(width = (s * 0.011f).coerceIn(1f, 2.5f))
            )

            // 4. Glossy deep-black OLED visor
            val visorW = s * 0.44f
            val visorH = s * 0.215f
            val visorTop = charCy - s * 0.125f
            val visorRect = CornerRadius(visorH * 0.49f, visorH * 0.49f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        ZuppiVisorMid.copy(alpha = bodyAlpha),
                        ZuppiVisorDark.copy(alpha = bodyAlpha)
                    ),
                    startY = visorTop,
                    endY = visorTop + visorH
                ),
                topLeft = Offset(cx - visorW / 2f, visorTop),
                size = Size(visorW, visorH),
                cornerRadius = visorRect
            )
            // Delicate top-left visor glass reflection
            sheenPath.reset()
            sheenPath.moveTo(cx - visorW * 0.34f, visorTop + visorH * 0.22f)
            sheenPath.quadraticTo(
                cx - visorW * 0.18f, visorTop + visorH * 0.09f,
                cx + visorW * 0.04f, visorTop + visorH * 0.13f
            )
            drawPath(
                path = sheenPath,
                color = Color.White.copy(alpha = 0.20f * bodyAlpha),
                style = Stroke(width = (s * 0.012f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
            )

            // 5. Eyes per LiveSessionState
            val eyeY = visorTop + visorH * 0.52f
            val eyeOffsetX = visorW * 0.22f
            val eyeStroke = (s * if (isCompact) 0.028f else 0.024f).coerceIn(2.2f, 6.2f)
            val eyeColor = when {
                isMuted -> Color(0xFFB6C2CF).copy(alpha = 0.72f * bodyAlpha)
                isError -> Color(0xFFFFD4D4).copy(alpha = bodyAlpha)
                else -> Color.White.copy(alpha = bodyAlpha)
            }

            when {
                isThinking -> {
                    // Curious glancing dot eyes
                    val glance = if (reducedMotion) 0f else sin(phase * 2.2f) * (s * 0.026f)
                    val dotR = (s * if (isCompact) 0.032f else 0.028f).coerceIn(2.5f, 7f)
                    drawCircle(color = ZuppiLime.copy(alpha = 0.28f), radius = dotR * 1.55f, center = Offset(cx - eyeOffsetX + glance, eyeY))
                    drawCircle(color = ZuppiLime.copy(alpha = 0.28f), radius = dotR * 1.55f, center = Offset(cx + eyeOffsetX + glance, eyeY))
                    drawCircle(color = eyeColor, radius = dotR, center = Offset(cx - eyeOffsetX + glance, eyeY))
                    drawCircle(color = eyeColor, radius = dotR, center = Offset(cx + eyeOffsetX + glance, eyeY))
                }
                isMuted -> {
                    // Serene closed eyes (gentle downward arcs)
                    drawClosedEye(eyePath, cx - eyeOffsetX, eyeY, s * 0.068f, eyeStroke, eyeColor, droop = s * 0.018f)
                    drawClosedEye(eyePath, cx + eyeOffsetX, eyeY, s * 0.068f, eyeStroke, eyeColor, droop = s * 0.018f)
                }
                isConnecting -> {
                    // Sleepy half-closed lids gently waking up
                    val wakeFactor = if (reducedMotion) 0.25f else (0.5f + 0.5f * sin(phase * 1.8f))
                    val arcLift = s * (-0.012f + wakeFactor * 0.042f)
                    drawArcEye(eyePath, cx - eyeOffsetX, eyeY + s * 0.012f, s * 0.068f, arcLift, eyeStroke, eyeColor)
                    drawArcEye(eyePath, cx + eyeOffsetX, eyeY + s * 0.012f, s * 0.068f, arcLift, eyeStroke, eyeColor)
                }
                isError -> {
                    // Worried tilted brows + small dots
                    val browY = eyeY - s * 0.022f
                    drawLine(
                        color = ZuppiRed.copy(alpha = 0.92f),
                        start = Offset(cx - eyeOffsetX - s * 0.042f, browY + s * 0.014f),
                        end = Offset(cx - eyeOffsetX + s * 0.036f, browY - s * 0.012f),
                        strokeWidth = eyeStroke * 0.85f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = ZuppiRed.copy(alpha = 0.92f),
                        start = Offset(cx + eyeOffsetX - s * 0.036f, browY - s * 0.012f),
                        end = Offset(cx + eyeOffsetX + s * 0.042f, browY + s * 0.014f),
                        strokeWidth = eyeStroke * 0.85f,
                        cap = StrokeCap.Round
                    )
                    val rDot = (s * 0.022f).coerceIn(2f, 5.5f)
                    drawCircle(color = eyeColor, radius = rDot, center = Offset(cx - eyeOffsetX, eyeY + s * 0.022f))
                    drawCircle(color = eyeColor, radius = rDot, center = Offset(cx + eyeOffsetX, eyeY + s * 0.022f))
                }
                else -> {
                    // Happy crescent eyes (Idle, Listening, Speaking, Closing)
                    val lift = when {
                        isSpeaking -> s * (0.048f + smoothLevel * 0.018f)
                        isClosing -> s * 0.052f
                        isListening -> s * 0.046f
                        else -> s * 0.040f
                    }
                    // Subtle soft visor glow behind eyes when speaking/listening
                    if (isSpeaking || isListening) {
                        val glowColor = if (isSpeaking) ZuppiCyan else ZuppiLime
                        drawCircle(
                            color = glowColor.copy(alpha = 0.22f + smoothLevel * 0.16f),
                            radius = s * 0.068f,
                            center = Offset(cx - eyeOffsetX, eyeY)
                        )
                        drawCircle(
                            color = glowColor.copy(alpha = 0.22f + smoothLevel * 0.16f),
                            radius = s * 0.068f,
                            center = Offset(cx + eyeOffsetX, eyeY)
                        )
                    }
                    drawArcEye(eyePath, cx - eyeOffsetX, eyeY + s * 0.014f, s * 0.072f, lift, eyeStroke, eyeColor)
                    drawArcEye(eyePath, cx + eyeOffsetX, eyeY + s * 0.014f, s * 0.072f, lift, eyeStroke, eyeColor)

                    // Tiny glowing talk shimmer pill inside bottom of visor while Speaking
                    if (isSpeaking) {
                        val mouthW = s * (0.065f + smoothLevel * 0.06f)
                        val mouthH = (s * (0.014f + smoothLevel * 0.026f)).coerceAtLeast(2f)
                        drawRoundRect(
                            color = ZuppiLime.copy(alpha = 0.85f),
                            topLeft = Offset(cx - mouthW / 2f, visorTop + visorH * 0.78f - mouthH / 2f),
                            size = Size(mouthW, mouthH),
                            cornerRadius = CornerRadius(mouthH / 2f, mouthH / 2f)
                        )
                    }
                }
            }

            // 6. High-contrast lime-rimmed "Z" coin held below visor
            val coinLift = if (isSpeaking && !reducedMotion) -smoothLevel * s * 0.018f else 0f
            val coinCenter = Offset(cx, charCy + s * 0.155f + coinLift)
            val coinR = s * 0.112f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1E261E).copy(alpha = bodyAlpha), ZuppiVisorDark.copy(alpha = bodyAlpha)),
                    center = Offset(coinCenter.x - coinR * 0.2f, coinCenter.y - coinR * 0.2f),
                    radius = coinR * 1.2f
                ),
                radius = coinR,
                center = coinCenter
            )
            // Crisp Electric-Lime rim so coin never disappears into dark visor
            drawCircle(
                color = (if (isError) ZuppiRed else ZuppiLime).copy(alpha = 0.90f * bodyAlpha),
                radius = coinR,
                center = coinCenter,
                style = Stroke(width = (s * 0.016f).coerceIn(1.5f, 3.8f))
            )
            // Bold geometric vector "Z"
            val zr = coinR * 0.44f
            zPath.reset()
            zPath.moveTo(coinCenter.x - zr, coinCenter.y - zr * 0.92f)
            zPath.lineTo(coinCenter.x + zr, coinCenter.y - zr * 0.92f)
            zPath.lineTo(coinCenter.x - zr, coinCenter.y + zr * 0.92f)
            zPath.lineTo(coinCenter.x + zr, coinCenter.y + zr * 0.92f)
            drawPath(
                path = zPath,
                color = (if (isError) ZuppiRed else ZuppiLime).copy(alpha = bodyAlpha),
                style = Stroke(
                    width = (s * 0.025f).coerceIn(2f, 5.5f),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // 7. Left & right nubby paws (right paw waves goodbye on Closing!)
            val pawR = s * 0.068f
            val leftPaw = Offset(coinCenter.x - coinR - pawR * 0.35f, coinCenter.y + s * 0.018f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(ZuppiLimeBright.copy(alpha = bodyAlpha), ZuppiGlowGreen.copy(alpha = bodyAlpha)),
                    center = Offset(leftPaw.x - pawR * 0.25f, leftPaw.y - pawR * 0.3f),
                    radius = pawR * 1.4f
                ),
                radius = pawR,
                center = leftPaw
            )

            if (isClosing) {
                // Joyful waving right paw lifted beside hood
                val shoulderPivot = Offset(cx + bodyW * 0.38f, charCy + s * 0.12f)
                val waveDeg = if (reducedMotion) -20f else -24f + fastOsc * 26f
                rotate(degrees = waveDeg, pivot = shoulderPivot) {
                    val wavingPaw = Offset(shoulderPivot.x + s * 0.085f, shoulderPivot.y - s * 0.10f)
                    drawLine(
                        color = ZuppiGlowGreen.copy(alpha = bodyAlpha),
                        start = shoulderPivot,
                        end = wavingPaw,
                        strokeWidth = pawR * 1.45f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(ZuppiLimeBright.copy(alpha = bodyAlpha), ZuppiLime.copy(alpha = bodyAlpha)),
                            center = Offset(wavingPaw.x - pawR * 0.25f, wavingPaw.y - pawR * 0.25f),
                            radius = pawR * 1.4f
                        ),
                        radius = pawR * 1.02f,
                        center = wavingPaw
                    )
                }
            } else {
                val rightPaw = Offset(coinCenter.x + coinR + pawR * 0.35f, coinCenter.y + s * 0.018f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ZuppiLimeBright.copy(alpha = bodyAlpha), ZuppiGlowGreen.copy(alpha = bodyAlpha)),
                        center = Offset(rightPaw.x - pawR * 0.25f, rightPaw.y - pawR * 0.3f),
                        radius = pawR * 1.4f
                    ),
                    radius = pawR,
                    center = rightPaw
                )
            }
        }
    }
}

private fun DrawScope.drawArcEye(
    path: Path,
    cx: Float,
    baseY: Float,
    width: Float,
    lift: Float,
    strokeWidth: Float,
    color: Color
) {
    path.reset()
    path.moveTo(cx - width / 2f, baseY)
    path.quadraticTo(cx, baseY - lift, cx + width / 2f, baseY)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawClosedEye(
    path: Path,
    cx: Float,
    baseY: Float,
    width: Float,
    strokeWidth: Float,
    color: Color,
    droop: Float
) {
    path.reset()
    path.moveTo(cx - width / 2f, baseY)
    path.quadraticTo(cx, baseY + droop, cx + width / 2f, baseY)
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}
