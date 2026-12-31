package com.zenith.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.ui.theme.InterFontFamily
import com.zenith.app.ui.theme.ZenithTheme
import kotlin.math.abs

private val TabularNumStyle = TextStyle(
    fontFamily = InterFontFamily,
    fontStyle = FontStyle.Normal,
    fontFeatureSettings = "tnum"
)

/**
 * Lightweight single-node numeric ticker for Jetpack Compose.
 *
 * Uses tabular figures ("tnum"), avoids BoxWithConstraints subcomposition and per-digit
 * AnimatedContent allocations, and runs a single GPU-layer slide/fade only when the value changes.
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
        val absAmount = abs(amount)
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
    val transitionProgress = remember { Animatable(1f) }
    val slideDirection = remember(amount, previousAmount) {
        if (amount >= previousAmount) 1f else -1f
    }

    LaunchedEffect(fullText) {
        if (amount != previousAmount) {
            transitionProgress.snapTo(0f)
            transitionProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = motionSpec.durationMs(160),
                    easing = FastOutSlowInEasing
                )
            )
            previousAmount = amount
        }
    }

    val slideOffsetPx = with(LocalDensity.current) { 6.sp.toPx() }

    Text(
        text = fullText,
        fontSize = effectiveFontSize,
        fontWeight = fontWeight,
        color = color,
        letterSpacing = letterSpacing,
        style = TabularNumStyle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.graphicsLayer {
            val p = transitionProgress.value
            if (p < 0.999f) {
                alpha = 0.35f + (0.65f * p)
                translationY = (1f - p) * slideOffsetPx * slideDirection
            }
        }
    )
}
