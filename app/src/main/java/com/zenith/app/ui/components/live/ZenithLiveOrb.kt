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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.ui.theme.ZenithTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flagship iridescent Liquid Glass orb inspired by Gemini Live.
 * Renders organic dual-harmonic wave rims modulated smoothly by userAudioLevel / modelAudioLevel,
 * translucent caustic highlights, and smooth color state transitions.
 */
@Composable
fun ZenithLiveOrb(
    sessionState: LiveSessionState,
    userAudioLevel: Float,
    modelAudioLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 228.dp
) {
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val primary = ZenithTheme.accentPreset.swatchColor
    val cyan = ZenithTheme.accentCyan
    val emerald = ZenithTheme.accentGreen
    val amber = ZenithTheme.accentAmber
    val mutedColor = ZenithTheme.textSecondary
    val isDark = ZenithTheme.isDark

    val targetLevel = when (sessionState) {
        is LiveSessionState.Speaking -> modelAudioLevel
        is LiveSessionState.Listening -> userAudioLevel
        is LiveSessionState.Thinking,
        is LiveSessionState.ToolCalling,
        is LiveSessionState.Connecting,
        is LiveSessionState.Reconnecting -> 0.42f
        else -> 0f
    }.coerceIn(0f, 1f)

    val smoothLevel by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.62f, stiffness = 220f),
        label = "orb_level"
    )

    val targetCoreStart = when (sessionState) {
        is LiveSessionState.Speaking -> cyan
        is LiveSessionState.ToolCalling, is LiveSessionState.Thinking -> primary
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> amber
        is LiveSessionState.Muted -> mutedColor.copy(alpha = 0.55f)
        is LiveSessionState.Error -> ZenithTheme.accentRed.copy(alpha = 0.78f)
        else -> primary
    }
    val targetCoreEnd = when (sessionState) {
        is LiveSessionState.Speaking -> emerald
        is LiveSessionState.Listening -> cyan
        is LiveSessionState.Muted -> mutedColor.copy(alpha = 0.35f)
        is LiveSessionState.Error -> ZenithTheme.accentRed.copy(alpha = 0.4f)
        else -> cyan
    }

    val coreStart by animateColorAsState(targetCoreStart, tween(if (reducedMotion) 1 else 360), label = "orb_c1")
    val coreEnd by animateColorAsState(targetCoreEnd, tween(if (reducedMotion) 1 else 360), label = "orb_c2")

    val effPhase: Float
    val effSpin: Float
    val effBreathe: Float
    if (reducedMotion) {
        effPhase = 0f
        effSpin = 0f
        effBreathe = 1f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "orb_ambient")
        effPhase = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_phase"
        ).value
        effSpin = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_spin"
        ).value
        effBreathe = infiniteTransition.animateFloat(
            initialValue = 0.95f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_breathe"
        ).value
    }

    val wavePath = remember { Path() }

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val half = this.size.minDimension / 2f
        val baseRadius = half * 0.50f
        val orbRadius = baseRadius * effBreathe * (1f + smoothLevel * 0.16f)

        // Outer ambient atmospheric bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    coreStart.copy(alpha = (if (isDark) 0.34f else 0.24f) + smoothLevel * 0.16f),
                    coreEnd.copy(alpha = if (isDark) 0.14f else 0.10f),
                    Color.Transparent
                ),
                center = center,
                radius = half * (0.94f + smoothLevel * 0.06f)
            ),
            radius = half,
            center = center
        )

        // Organic dual-harmonic liquid wave ribbons while listening / speaking
        val showWaves = !reducedMotion && (
            sessionState is LiveSessionState.Listening ||
                sessionState is LiveSessionState.Speaking
            )
        if (showWaves) {
            val segments = 72
            for (layer in 0..1) {
                wavePath.reset()
                val layerRadius = orbRadius + (10.dp.toPx() + layer * 10.dp.toPx()) + smoothLevel * (10.dp.toPx() + layer * 6.dp.toPx())
                val amp = (2.5.dp.toPx() + smoothLevel * (8.dp.toPx() + layer * 3.dp.toPx()))
                val dir = if (layer == 0) 1f else -1f
                for (i in 0..segments) {
                    val theta = (i.toFloat() / segments) * (2f * PI).toFloat()
                    val harmonic = sin(theta * 3f + effPhase * dir) * 0.6f + cos(theta * 5f - effPhase * 1.4f * dir) * 0.4f
                    val r = (layerRadius + harmonic * amp).coerceAtMost(half * 0.96f)
                    val x = center.x + cos(theta) * r
                    val y = center.y + sin(theta) * r
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                wavePath.close()
                drawPath(
                    path = wavePath,
                    color = (if (layer == 0) coreStart else coreEnd).copy(
                        alpha = (if (layer == 0) 0.42f else 0.25f) * (0.45f + smoothLevel * 0.7f)
                    ),
                    style = Stroke(width = (if (layer == 0) 2.2f else 1.5f).dp.toPx())
                )
            }
        }

        // Orbiting shimmer arc while connecting / thinking / calling tools
        if (sessionState is LiveSessionState.Connecting ||
            sessionState is LiveSessionState.Thinking ||
            sessionState is LiveSessionState.ToolCalling ||
            sessionState is LiveSessionState.Reconnecting
        ) {
            val ringR = orbRadius + 13.dp.toPx()
            rotate(degrees = effSpin, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Color.Transparent, cyan, primary, emerald, Color.Transparent),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringR, center.y - ringR),
                    size = Size(ringR * 2f, ringR * 2f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Primary translucent iridescent glass sphere
        val rad = Math.toRadians(effSpin.toDouble())
        val causticCenter = Offset(
            x = center.x + (cos(rad) * orbRadius * 0.26f).toFloat(),
            y = center.y + (sin(rad) * orbRadius * 0.20f).toFloat()
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.90f),
                    coreStart.copy(alpha = 0.94f),
                    coreEnd.copy(alpha = 0.92f)
                ),
                center = causticCenter,
                radius = orbRadius * 1.25f
            ),
            radius = orbRadius,
            center = center
        )

        // Secondary counter-rotating soft inner glow for depth
        val innerCenter = Offset(
            x = center.x - (cos(rad) * orbRadius * 0.22f).toFloat(),
            y = center.y - (sin(rad) * orbRadius * 0.18f).toFloat()
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(coreEnd.copy(alpha = 0.45f), Color.Transparent),
                center = innerCenter,
                radius = orbRadius * 0.85f
            ),
            radius = orbRadius,
            center = center
        )

        // Top-left Liquid Glass specular crescent highlight
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                center = Offset(center.x - orbRadius * 0.30f, center.y - orbRadius * 0.34f),
                radius = orbRadius * 0.58f
            ),
            radius = orbRadius,
            center = center
        )

        // Crisp specular rim
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f),
                    Color.White.copy(alpha = 0.10f),
                    coreEnd.copy(alpha = 0.50f)
                )
            ),
            radius = orbRadius,
            center = center,
            style = Stroke(width = 1.4.dp.toPx())
        )
    }
}
