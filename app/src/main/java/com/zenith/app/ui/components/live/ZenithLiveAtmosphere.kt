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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.ui.theme.ZenithTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen atmospheric aurora backdrop reacting smoothly to session state and live audio energy.
 * Guards infinite transitions behind !reducedMotion for Robolectric and accessibility safety.
 */
@Composable
fun ZenithLiveAuroraBackdrop(
    sessionState: LiveSessionState,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val isDark = ZenithTheme.isDark
    val isOled = ZenithTheme.isOled
    val primary = ZenithTheme.accentPreset.swatchColor
    val cyan = ZenithTheme.accentCyan
    val emerald = ZenithTheme.accentGreen
    val amber = ZenithTheme.accentAmber
    val red = ZenithTheme.accentRed
    val slate = ZenithTheme.textSecondary

    val targetTopColor = when (sessionState) {
        is LiveSessionState.Speaking -> cyan
        is LiveSessionState.Listening -> Color(0xFFB6FF3B)
        is LiveSessionState.Thinking, is LiveSessionState.ToolCalling -> primary
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> amber
        is LiveSessionState.Closing -> Color(0xFF5BE26B)
        is LiveSessionState.Error -> red
        is LiveSessionState.Muted -> slate
        is LiveSessionState.Idle -> Color(0xFF5BE26B)
    }
    val targetBottomColor = when (sessionState) {
        is LiveSessionState.Speaking -> Color(0xFFB6FF3B)
        is LiveSessionState.Listening -> Color(0xFF5BE26B)
        is LiveSessionState.Thinking, is LiveSessionState.ToolCalling -> cyan
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> Color(0xFFB6FF3B)
        is LiveSessionState.Closing -> cyan
        is LiveSessionState.Error -> red
        is LiveSessionState.Muted -> slate
        is LiveSessionState.Idle -> cyan
    }

    val topGlow by animateColorAsState(targetTopColor, tween(if (reducedMotion) 1 else 520), label = "aurora_top")
    val bottomGlow by animateColorAsState(targetBottomColor, tween(if (reducedMotion) 1 else 520), label = "aurora_bottom")
    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.72f, stiffness = 200f),
        label = "aurora_level"
    )

    val driftPhase: Float
    if (reducedMotion) {
        driftPhase = 0f
    } else {
        val transition = rememberInfiniteTransition(label = "aurora_drift")
        driftPhase = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_phase"
        ).value
    }

    val baseTop = when {
        isOled -> Color.Black
        isDark -> Color(0xFF050805)
        else -> Color(0xFFF3F8F1)
    }
    val baseMid = when {
        isOled -> Color(0xFF030603)
        isDark -> Color(0xFF0A100A)
        else -> Color(0xFFE9F2E5)
    }
    val baseBottom = when {
        isOled -> Color.Black
        isDark -> Color(0xFF050805)
        else -> Color(0xFFF7FBF5)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(baseTop, baseMid, baseBottom)
            )
        )

        val ambientAlpha = if (isOled) 0.14f else if (isDark) 0.18f else 0.16f
        val energyBoost = smoothLevel * (if (isDark) 0.18f else 0.14f)

        // Slow drifting upper-center ambient aurora lobe
        val topCx = w * (0.50f + 0.14f * cos(driftPhase))
        val topCy = h * (0.28f + 0.04f * sin(driftPhase * 1.2f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    topGlow.copy(alpha = (ambientAlpha + energyBoost * 0.9f).coerceAtMost(0.42f)),
                    Color.Transparent
                ),
                center = Offset(topCx, topCy),
                radius = w * (0.78f + smoothLevel * 0.18f)
            ),
            radius = w * 1.0f,
            center = Offset(topCx, topCy)
        )

        // Edge-screen lower voice aura (Apple Intelligence / Gemini Live horizon halo)
        val botCx = w * (0.50f - 0.12f * sin(driftPhase * 0.9f))
        val botCy = h * 0.96f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    bottomGlow.copy(alpha = (ambientAlpha * 0.85f + energyBoost).coerceAtMost(0.38f)),
                    topGlow.copy(alpha = (ambientAlpha * 0.35f + energyBoost * 0.4f).coerceAtMost(0.18f)),
                    Color.Transparent
                ),
                center = Offset(botCx, botCy),
                radius = w * (0.72f + smoothLevel * 0.25f)
            ),
            radius = w * 1.0f,
            center = Offset(botCx, botCy)
        )

        // Subtle mid-stage vignette glow centered behind orb
        val orbCy = h * 0.38f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    topGlow.copy(alpha = (0.10f + energyBoost * 0.65f).coerceAtMost(0.28f)),
                    Color.Transparent
                ),
                center = Offset(w * 0.5f, orbCy),
                radius = w * 0.52f
            ),
            radius = w * 0.56f,
            center = Offset(w * 0.5f, orbCy)
        )
    }
}

/**
 * Compact pill-bar audio equalizer shared by the Status Pill, Mic button, and Dynamic-Island mini pill.
 */
@Composable
fun ZenithMiniWaveform(
    active: Boolean,
    level: Float,
    color: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 5,
    width: Dp = 20.dp,
    height: Dp = 14.dp
) {
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val animPhase: Float
    if (active && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "mini_waveform")
        animPhase = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "mini_wave_phase"
        ).value
    } else {
        animPhase = 0f
    }

    val safeLevel = level.coerceIn(0f, 1f)
    Canvas(modifier = modifier.width(width).height(height)) {
        val count = barCount.coerceAtLeast(3)
        val slotW = size.width / count
        val barW = (slotW * 0.52f).coerceAtLeast(2f)
        val corner = CornerRadius(barW / 2f, barW / 2f)
        val centerY = size.height / 2f

        for (i in 0 until count) {
            val env = 1f - kotlin.math.abs(i - (count - 1) / 2f) / (count / 2f + 0.5f)
            val dynamic = if (active && !reducedMotion) {
                val wave = 0.5f + 0.5f * sin(animPhase * 2f + i * 1.15f)
                (0.24f + wave * (0.38f + safeLevel * 0.42f)) * env.coerceAtLeast(0.55f)
            } else if (active) {
                0.55f * env.coerceAtLeast(0.55f)
            } else {
                0.22f
            }
            val barH = (size.height * dynamic.coerceIn(0.2f, 1f))
            val x = i * slotW + (slotW - barW) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = corner
            )
        }
    }
}
