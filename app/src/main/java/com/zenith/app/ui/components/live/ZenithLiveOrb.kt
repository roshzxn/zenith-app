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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.ui.theme.ZenithTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val SPECTRUM_BAR_COUNT = 48

/**
 * Flagship Plasma Glass orb inspired by Gemini Live & Apple Intelligence:
 * - Clipped spherical core housing 3 counter-orbiting luminous mesh blobs
 * - Fresnel iridescent meniscus rim and crisp specular crescent highlight
 * - Optional 48-bar circular audio-reactive spectrum ring around the sphere
 * - Tapered laser sweep arc during Connecting / Thinking / ToolCalling / Reconnecting
 */
@Composable
fun ZenithLiveOrb(
    sessionState: LiveSessionState,
    userAudioLevel: Float,
    modelAudioLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 216.dp,
    showSpectrum: Boolean = true
) {
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val primary = ZenithTheme.accentPreset.swatchColor
    val cyan = ZenithTheme.accentCyan
    val emerald = ZenithTheme.accentGreen
    val amber = ZenithTheme.accentAmber
    val mutedColor = ZenithTheme.textSecondary
    val red = ZenithTheme.accentRed
    val isDark = ZenithTheme.isDark

    val targetLevel = when (sessionState) {
        is LiveSessionState.Speaking -> modelAudioLevel
        is LiveSessionState.Listening -> userAudioLevel
        is LiveSessionState.Thinking,
        is LiveSessionState.ToolCalling,
        is LiveSessionState.Connecting,
        is LiveSessionState.Reconnecting -> 0.36f
        is LiveSessionState.Closing -> 0.14f
        else -> 0f
    }.coerceIn(0f, 1f)

    val smoothLevel by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.62f, stiffness = 240f),
        label = "orb_level"
    )

    val targetColorA = when (sessionState) {
        is LiveSessionState.Speaking -> cyan
        is LiveSessionState.Listening -> emerald
        is LiveSessionState.ToolCalling, is LiveSessionState.Thinking -> primary
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> amber
        is LiveSessionState.Closing -> cyan
        is LiveSessionState.Muted -> mutedColor.copy(alpha = 0.6f)
        is LiveSessionState.Error -> red.copy(alpha = 0.85f)
        is LiveSessionState.Idle -> primary
    }
    val targetColorB = when (sessionState) {
        is LiveSessionState.Speaking -> emerald
        is LiveSessionState.Listening -> cyan
        is LiveSessionState.ToolCalling, is LiveSessionState.Thinking -> cyan
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> primary
        is LiveSessionState.Closing -> emerald.copy(alpha = 0.8f)
        is LiveSessionState.Muted -> mutedColor.copy(alpha = 0.38f)
        is LiveSessionState.Error -> red.copy(alpha = 0.48f)
        is LiveSessionState.Idle -> cyan
    }
    val targetColorC = when (sessionState) {
        is LiveSessionState.Speaking -> primary
        is LiveSessionState.Listening -> Color(0xFF38BDF8)
        is LiveSessionState.Connecting, is LiveSessionState.Reconnecting -> emerald
        is LiveSessionState.Closing -> Color(0xFF67E8F9)
        is LiveSessionState.Muted -> mutedColor.copy(alpha = 0.25f)
        is LiveSessionState.Error -> Color(0xFFFB7185)
        else -> Color(0xFF818CF8)
    }

    val colorA by animateColorAsState(targetColorA, tween(if (reducedMotion) 1 else 400), label = "orb_cA")
    val colorB by animateColorAsState(targetColorB, tween(if (reducedMotion) 1 else 400), label = "orb_cB")
    val colorC by animateColorAsState(targetColorC, tween(if (reducedMotion) 1 else 400), label = "orb_cC")

    val effPhase: Float
    val effSpin: Float
    val effBreathe: Float
    if (reducedMotion) {
        effPhase = 0f
        effSpin = 0f
        effBreathe = 1f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "orb_plasma_ambient")
        effPhase = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_phase"
        ).value
        effSpin = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "orb_spin"
        ).value
        effBreathe = infiniteTransition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2300, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_breathe"
        ).value
    }

    val spherePath = remember { Path() }
    val activeAudioState = sessionState is LiveSessionState.Listening || sessionState is LiveSessionState.Speaking
    val busyState = sessionState is LiveSessionState.Connecting ||
        sessionState is LiveSessionState.Thinking ||
        sessionState is LiveSessionState.ToolCalling ||
        sessionState is LiveSessionState.Reconnecting

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val half = this.size.minDimension / 2f
        val baseFraction = if (showSpectrum) 0.49f else 0.72f
        val orbRadius = half * baseFraction * effBreathe * (1f + smoothLevel * 0.09f)

        // 1. Deep atmospheric halo behind sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    colorA.copy(alpha = (if (isDark) 0.34f else 0.24f) + smoothLevel * 0.16f),
                    colorB.copy(alpha = if (isDark) 0.14f else 0.10f),
                    Color.Transparent
                ),
                center = center,
                radius = half * 0.98f
            ),
            radius = half,
            center = center
        )

        // 2. 48-bar circular audio-reactive spectrum around the glass rim
        if (showSpectrum && this.size.minDimension >= 120f) {
            val innerRing = orbRadius + (half * 0.085f)
            val maxTickLen = half * (if (activeAudioState) 0.26f else 0.12f)
            val tickStroke = (half * 0.022f).coerceIn(2.2f, 4.6f)
            val twoPi = (2f * PI).toFloat()

            for (i in 0 until SPECTRUM_BAR_COUNT) {
                val theta = (i.toFloat() / SPECTRUM_BAR_COUNT) * twoPi
                val harmonic = if (!reducedMotion && activeAudioState) {
                    val h1 = abs(sin(theta * 3f + effPhase * 1.4f)) * 0.55f
                    val h2 = abs(cos(theta * 6f - effPhase * 2.1f)) * 0.30f
                    val h3 = abs(sin(theta * 9f + effPhase * 1.1f)) * 0.15f
                    (h1 + h2 + h3).coerceIn(0f, 1f)
                } else if (!reducedMotion && busyState) {
                    (0.28f + 0.45f * abs(sin(theta * 2f - effPhase * 1.8f)))
                } else {
                    0.18f
                }

                val ampScale = if (activeAudioState) (0.20f + smoothLevel * 0.85f) else 0.38f
                val len = (tickStroke * 0.8f) + maxTickLen * harmonic * ampScale
                val r1 = innerRing
                val r2 = (innerRing + len).coerceAtMost(half * 0.97f)
                val cosT = cos(theta)
                val sinT = sin(theta)
                val blend = 0.5f + 0.5f * sin(theta * 2f + effPhase)
                val tickColor = if (blend > 0.5f) colorA else colorB
                val tickAlpha = when {
                    activeAudioState -> (0.34f + harmonic * 0.52f).coerceAtMost(0.92f)
                    busyState -> (0.28f + harmonic * 0.36f).coerceAtMost(0.68f)
                    else -> 0.24f
                }

                drawLine(
                    color = tickColor.copy(alpha = tickAlpha),
                    start = Offset(center.x + cosT * r1, center.y + sinT * r1),
                    end = Offset(center.x + cosT * r2, center.y + sinT * r2),
                    strokeWidth = tickStroke,
                    cap = StrokeCap.Round
                )
            }
        }

        // 3. Orbiting precision laser arc while connecting / thinking / tool-calling
        if (busyState) {
            val ringR = orbRadius + (half * if (showSpectrum) 0.045f else 0.10f)
            rotate(degrees = effSpin, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(Color.Transparent, colorB, colorA, colorC, Color.Transparent),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(center.x - ringR, center.y - ringR),
                    size = Size(ringR * 2f, ringR * 2f),
                    style = Stroke(width = (half * 0.030f).coerceIn(2.2f, 4.5f), cap = StrokeCap.Round)
                )
            }
        }

        // 4. Clipped multi-layer plasma glass sphere
        spherePath.reset()
        spherePath.addOval(
            Rect(
                left = center.x - orbRadius,
                top = center.y - orbRadius,
                right = center.x + orbRadius,
                bottom = center.y + orbRadius
            )
        )

        clipPath(spherePath) {
            // Deep translucent base glass tone
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colorA.copy(alpha = 0.85f),
                        if (isDark) Color(0xFF0A162E) else Color(0xFF334155).copy(alpha = 0.65f)
                    ),
                    center = center,
                    radius = orbRadius * 1.15f
                ),
                topLeft = Offset(center.x - orbRadius, center.y - orbRadius),
                size = Size(orbRadius * 2f, orbRadius * 2f)
            )

            // Blob 1 (primary rotating plasma lobe)
            val rad1 = Math.toRadians(effSpin.toDouble())
            val c1 = Offset(
                center.x + (cos(rad1) * orbRadius * 0.42f).toFloat(),
                center.y + (sin(rad1) * orbRadius * 0.36f).toFloat()
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colorB.copy(alpha = 0.94f), colorB.copy(alpha = 0.25f), Color.Transparent),
                    center = c1,
                    radius = orbRadius * 0.92f
                ),
                radius = orbRadius,
                center = c1
            )

            // Blob 2 (counter-orbiting indigo/accent plasma lobe)
            val rad2 = Math.toRadians((-effSpin * 1.35 + 120.0))
            val c2 = Offset(
                center.x + (cos(rad2) * orbRadius * 0.38f).toFloat(),
                center.y + (sin(rad2) * orbRadius * 0.40f).toFloat()
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colorC.copy(alpha = 0.90f), colorC.copy(alpha = 0.20f), Color.Transparent),
                    center = c2,
                    radius = orbRadius * 0.86f
                ),
                radius = orbRadius,
                center = c2
            )

            // Blob 3 (luminous moving core highlight)
            val rad3 = Math.toRadians((effSpin * 0.85 + 240.0))
            val c3 = Offset(
                center.x + (cos(rad3) * orbRadius * 0.24f).toFloat(),
                center.y + (sin(rad3) * orbRadius * 0.24f).toFloat()
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.72f + smoothLevel * 0.14f),
                        colorA.copy(alpha = 0.35f),
                        Color.Transparent
                    ),
                    center = c3,
                    radius = orbRadius * 0.58f
                ),
                radius = orbRadius * 0.65f,
                center = c3
            )

            // Top-left Liquid Glass specular crescent reflection
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.48f), Color.Transparent),
                    center = Offset(center.x - orbRadius * 0.32f, center.y - orbRadius * 0.38f),
                    radius = orbRadius * 0.54f
                ),
                radius = orbRadius,
                center = center
            )

            // Subtle inner bottom Fresnel rim bounce
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colorB.copy(alpha = 0.38f), Color.Transparent),
                    center = Offset(center.x + orbRadius * 0.26f, center.y + orbRadius * 0.46f),
                    radius = orbRadius * 0.55f
                ),
                radius = orbRadius,
                center = center
            )
        }

        // 5. Crisp Fresnel iridescent rim outline
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.78f),
                    colorA.copy(alpha = 0.42f),
                    Color.White.copy(alpha = 0.12f),
                    colorB.copy(alpha = 0.68f)
                ),
                start = Offset(center.x - orbRadius, center.y - orbRadius),
                end = Offset(center.x + orbRadius, center.y + orbRadius)
            ),
            radius = orbRadius,
            center = center,
            style = Stroke(width = (half * 0.018f).coerceIn(1.2f, 2.4f))
        )
    }
}
