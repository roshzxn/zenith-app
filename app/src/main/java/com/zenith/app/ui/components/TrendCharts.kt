package com.zenith.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.DailyFlowPoint
import com.zenith.app.ui.theme.ZenithTheme
import kotlin.math.roundToInt

/**
 * Subtle ambient cubic-Bezier sparkline drawn behind Home's hero balance card.
 */
@Composable
fun BalanceSparklineOverlay(
    points: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    val minV = points.minOrNull() ?: 0f
    val maxV = points.maxOrNull() ?: 1f
    val range = (maxV - minV).takeIf { it > 0.001f } ?: 1f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padTop = h * 0.16f
        val padBot = h * 0.10f
        val usableH = (h - padTop - padBot).coerceAtLeast(1f)
        val stepX = w / (points.size - 1).coerceAtLeast(1)

        val coords = points.mapIndexed { i, v ->
            val norm = ((v - minV) / range).coerceIn(0f, 1f)
            Offset(i * stepX, padTop + usableH * (1f - norm))
        }

        val strokePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val curr = coords[i]
                val midX = (prev.x + curr.x) / 2f
                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            }
        }
        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.14f), Color.Transparent)
            )
        )
        drawPath(
            path = strokePath,
            color = lineColor.copy(alpha = 0.36f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Interactive dual-series Income vs Expense area curve with touch-scrubbing crosshair readout.
 */
@Composable
fun CashFlowAreaTrendChart(
    points: List<DailyFlowPoint>,
    currencySymbol: String,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    val numStyle = ZenithTheme.numberFormat
    val green = ZenithTheme.accentGreen
    val red = ZenithTheme.accentRed
    val gridColor = ZenithTheme.borderColor.copy(alpha = 0.65f)
    val accent = ZenithTheme.accentPreset.swatchColor
    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex) }
    val selected = points.getOrNull(selectedIdx)

    Column(modifier = modifier.fillMaxWidth().testTag("cashflow_area_trend_chart")) {
        if (selected != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selected.label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val incTxt = if (isMasked) "+$currencySymbol•••" else "+$currencySymbol${AmountFormatter.formatNumber(selected.income, 0, numStyle)}"
                    val expTxt = if (isMasked) "-$currencySymbol•••" else "-$currencySymbol${AmountFormatter.formatNumber(selected.expense, 0, numStyle)}"
                    Text(incTxt, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = green)
                    Text(expTxt, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = red)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        val maxVal = maxOf(
            points.maxOfOrNull { it.income } ?: 0.0,
            points.maxOfOrNull { it.expense } ?: 0.0,
            1.0
        ).toFloat()

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val padTop = 10.dp.toPx()
            val padBot = 10.dp.toPx()
            val usableH = (h - padTop - padBot).coerceAtLeast(1f)
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            // Dashed gridlines
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            listOf(0f, 0.5f, 1f).forEach { r ->
                val y = padTop + usableH * r
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f, pathEffect = dash)
            }

            fun drawSeries(values: List<Double>, color: Color) {
                val coords = values.mapIndexed { i, v ->
                    val norm = (v.toFloat() / maxVal).coerceIn(0f, 1f)
                    Offset(i * stepX, padTop + usableH * (1f - norm))
                }
                val line = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        val p = coords[i - 1]
                        val c = coords[i]
                        val mx = (p.x + c.x) / 2f
                        cubicTo(mx, p.y, mx, c.y, c.x, c.y)
                    }
                }
                val fill = Path().apply {
                    addPath(line)
                    lineTo(w, padTop + usableH)
                    lineTo(0f, padTop + usableH)
                    close()
                }
                drawPath(
                    fill,
                    Brush.verticalGradient(listOf(color.copy(alpha = 0.24f), Color.Transparent))
                )
                drawPath(line, color, style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round))
                val pt = coords[selectedIdx.coerceIn(0, coords.lastIndex)]
                drawCircle(color.copy(alpha = 0.28f), radius = 8.dp.toPx(), center = pt)
                drawCircle(color, radius = 4.dp.toPx(), center = pt)
            }

            val cx = selectedIdx * stepX
            drawLine(accent.copy(alpha = 0.45f), Offset(cx, padTop), Offset(cx, padTop + usableH), strokeWidth = 1.2.dp.toPx())
            drawSeries(points.map { it.income }, green)
            drawSeries(points.map { it.expense }, red)
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(points.first().label, fontSize = 10.sp, color = ZenithTheme.textSecondary)
            Text("Scrub to inspect day", fontSize = 10.sp, color = ZenithTheme.textMuted)
            Text(points.last().label, fontSize = 10.sp, color = ZenithTheme.textSecondary)
        }
    }
}

/**
 * Interactive 28-day spending intensity heatmap (tap any tile to view that day's spend).
 */
@Composable
fun DailySpendingHeatmap(
    points: List<DailyFlowPoint>,
    currencySymbol: String,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val recent28 = remember(points) { points.takeLast(28) }
    if (recent28.isEmpty()) return
    val numStyle = ZenithTheme.numberFormat
    val maxExp = (recent28.maxOfOrNull { it.expense } ?: 0.0).coerceAtLeast(1.0)
    var selectedIdx by remember(recent28) { mutableIntStateOf(recent28.lastIndex) }
    val selected = recent28.getOrNull(selectedIdx)
    val accent = ZenithTheme.accentPreset.swatchColor
    val baseBg = ZenithTheme.cardVariantSurface

    Column(modifier = modifier.fillMaxWidth().testTag("daily_spending_heatmap")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Daily Spend Heatmap", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
            if (selected != null) {
                val spendTxt = if (isMasked) "$currencySymbol•••" else "$currencySymbol${AmountFormatter.formatNumber(selected.expense, 0, numStyle)}"
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${selected.label} • $spendTxt",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            recent28.chunked(7).forEachIndexed { rowIdx, week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    week.forEachIndexed { colIdx, pt ->
                        val flatIdx = rowIdx * 7 + colIdx
                        val intensity = if (pt.expense <= 0.0) 0f else (pt.expense / maxExp).toFloat().coerceIn(0.18f, 1f)
                        val tileColor = when {
                            pt.expense <= 0.0 -> baseBg
                            intensity > 0.72f -> ZenithTheme.accentRed.copy(alpha = 0.78f)
                            else -> accent.copy(alpha = 0.18f + 0.68f * intensity)
                        }
                        val isSel = flatIdx == selectedIdx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.35f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(tileColor)
                                .then(
                                    if (isSel) Modifier.border(1.5.dp, ZenithTheme.textPrimary, RoundedCornerShape(7.dp))
                                    else Modifier
                                )
                                .clickable { selectedIdx = flatIdx }
                        )
                    }
                    repeat((7 - week.size).coerceAtLeast(0)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Low", fontSize = 9.5.sp, color = ZenithTheme.textMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(baseBg, accent.copy(alpha = 0.28f), accent.copy(alpha = 0.62f), ZenithTheme.accentRed.copy(alpha = 0.78f)).forEach { c ->
                    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c))
                }
            }
            Text("Peak", fontSize = 9.5.sp, color = ZenithTheme.textMuted)
        }
    }
}

/**
 * Interactive thick rounded-cap category donut ring with center total readout.
 */
@Composable
fun InteractiveCategoryDonut(
    entries: List<Pair<String, Double>>,
    colors: List<Color>,
    currencySymbol: String,
    isMasked: Boolean,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val total = entries.sumOf { it.second }.coerceAtLeast(0.01)
    val numStyle = ZenithTheme.numberFormat
    val trackBg = ZenithTheme.borderColor.copy(alpha = 0.45f)
    val focusedPair = entries.firstOrNull { it.first == selectedCategory }

    Box(
        modifier = modifier
            .size(182.dp)
            .testTag("analytics_category_donut"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseStroke = 20.dp.toPx()
            val inset = 16.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(
                color = trackBg,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = baseStroke)
            )
            var startAngle = -90f
            val gap = if (entries.size > 1) 4f else 0f
            entries.forEachIndexed { idx, (cat, amt) ->
                val rawSweep = ((amt / total) * 360.0).toFloat()
                val sweep = (rawSweep - gap).coerceAtLeast(2f)
                val isSelected = selectedCategory == null || selectedCategory == cat
                val segColor = colors[idx % colors.size].copy(alpha = if (isSelected) 1f else 0.25f)
                drawArc(
                    color = segColor,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = if (selectedCategory == cat) baseStroke + 4.dp.toPx() else baseStroke, cap = StrokeCap.Round)
                )
                startAngle += rawSweep
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clickable { if (selectedCategory != null) onSelectCategory(null) }
                .padding(horizontal = 24.dp)
        ) {
            Text(
                text = focusedPair?.first ?: "Total Spend",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val displayVal = focusedPair?.second ?: total
            val txt = if (isMasked) "$currencySymbol••••" else "$currencySymbol${AmountFormatter.formatNumber(displayVal, 0, numStyle)}"
            Text(
                text = txt,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ZenithTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (focusedPair != null) {
                Text("Tap to reset", fontSize = 9.sp, color = ZenithTheme.accentPreset.swatchColor)
            }
        }
    }
}
