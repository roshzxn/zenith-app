package com.zenith.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.ui.theme.ZenithTheme

private val TabularNumStyle = TextStyle(fontFeatureSettings = "tnum")

/**
 * Lightweight high-FPS Rolling Number Ticker for Jetpack Compose.
 *
 * Avoids BoxWithConstraints subcomposition and per-digit AnimatedContent state machines
 * during scroll/initial render, animating smoothly via a single shared GPU-layer Animatable
 * only when the formatted value actually changes.
 */
@Composable
fun RollingCounterText(
    amount: Double,
    modifier: Modifier = Modifier,
    currencySymbol: String = "₹",
    prefix: String = "",
    decimalPlaces: Int = 2,
    isMasked: Boolean = false,
    fontSize: TextUnit = 32.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    color: Color = ZenithTheme.textPrimary,
    letterSpacing: TextUnit = 0.sp
) {
    if (isMasked) {
        Text(
            text = "••••••",
            fontSize = fontSize,
            fontWeight = fontWeight,
            color = color,
            letterSpacing = letterSpacing,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
        return
    }

    val formatStyle = ZenithTheme.numberFormat
    val motionSpec = ZenithTheme.motionSpec
    val fullText = remember(amount, currencySymbol, prefix, decimalPlaces, formatStyle) {
        val isNegative = amount < 0
        val absAmount = kotlin.math.abs(amount)
        val formattedNumber = AmountFormatter.formatNumber(
            amount = absAmount,
            decimalPlaces = decimalPlaces,
            style = formatStyle
        )
        val signStr = if (isNegative) "-" else prefix
        "$signStr$currencySymbol$formattedNumber"
    }

    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val effectiveFontSize = remember(fullText.length, fontSize, fontScale) {
        if (fullText.length > 11) {
            val factor = (11f / fullText.length).coerceAtLeast(0.62f)
            (fontSize.value * factor / fontScale.coerceAtMost(1.25f)).coerceAtLeast(10f).sp
        } else {
            fontSize
        }
    }

    if (motionSpec.isReduced) {
        Text(
            text = fullText,
            fontSize = effectiveFontSize,
            fontWeight = fontWeight,
            color = color,
            letterSpacing = letterSpacing,
            style = TabularNumStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
        return
    }

    var previousAmount by remember { mutableDoubleStateOf(amount) }
    var previousText by remember { mutableStateOf(fullText) }
    val transitionProgress = remember { Animatable(1f) }
    val slideDirection = remember(amount, previousAmount) {
        if (amount >= previousAmount) 1f else -1f
    }

    LaunchedEffect(fullText) {
        if (fullText != previousText) {
            transitionProgress.snapTo(0f)
            transitionProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = motionSpec.durationMs(180),
                    easing = FastOutSlowInEasing
                )
            )
            previousText = fullText
            previousAmount = amount
        }
    }

    val isAnimating = transitionProgress.value < 0.999f
    if (!isAnimating) {
        Text(
            text = fullText,
            fontSize = effectiveFontSize,
            fontWeight = fontWeight,
            color = color,
            letterSpacing = letterSpacing,
            style = TabularNumStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
        return
    }

    val slideOffsetPx = with(LocalDensity.current) { 8.sp.toPx() }

    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            fullText.forEachIndexed { idx, char ->
                val charChanged = previousText.getOrNull(idx) != char
                Text(
                    text = char.toString(),
                    fontSize = effectiveFontSize,
                    fontWeight = fontWeight,
                    color = color,
                    letterSpacing = letterSpacing,
                    style = if (char.isDigit()) TabularNumStyle else LocalTextStyle.current,
                    maxLines = 1,
                    modifier = if (charChanged) {
                        Modifier.graphicsLayer {
                            val p = transitionProgress.value
                            alpha = p
                            translationY = (1f - p) * slideOffsetPx * slideDirection
                        }
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}
