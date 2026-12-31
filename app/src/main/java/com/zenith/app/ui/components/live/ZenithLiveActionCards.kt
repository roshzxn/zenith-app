package com.zenith.app.ui.components.live

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.zenith.app.data.ai.live.BillPreviewItem
import com.zenith.app.data.ai.live.ChartBarItem
import com.zenith.app.data.ai.live.LiveActionCard
import com.zenith.app.data.ai.live.TransactionPreviewItem
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.ui.theme.LocalNumberFormatStyle
import com.zenith.app.ui.theme.ZenithTheme
import java.util.Locale

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

private val ChartPalette = listOf(
    Color(0xFF06B6D4), // Cyan
    Color(0xFF6366F1), // Indigo
    Color(0xFF10B981), // Emerald
    Color(0xFFF59E0B), // Amber
    Color(0xFFEC4899), // Pink
    Color(0xFF8B5CF6)  // Violet
)

@Composable
fun ZenithLiveActionCardItem(
    card: LiveActionCard,
    onConfirmPending: (String) -> Unit,
    onUndoLogged: (String) -> Unit,
    onDismiss: (String) -> Unit,
    onUndoSetting: (String) -> Unit = {},
    onOpenTransaction: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isPendingConfirm = card is LiveActionCard.PendingConfirmation && !card.isResolved
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val thresholdPx = with(density) { 96.dp.toPx() }
    val offsetX = remember(card.cardId) { Animatable(0f) }
    var armed by remember(card.cardId) { mutableStateOf(false) }
    val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
    val swipeBg = when {
        offsetX.value > 6f && isPendingConfirm -> ZenithTheme.accentPreset.solidFill.copy(alpha = 0.22f + 0.5f * progress)
        offsetX.value < -6f -> ZenithTheme.accentRed.copy(alpha = 0.16f + 0.45f * progress)
        offsetX.value > 6f -> ZenithTheme.textSecondary.copy(alpha = 0.18f + 0.3f * progress)
        else -> Color.Transparent
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(swipeBg)
    ) {
        if (offsetX.value > 10f) {
            Text(
                text = if (isPendingConfirm) "Confirm" else "Dismiss",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (isPendingConfirm) ZenithTheme.onAccentFill else ZenithTheme.textPrimary,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
                    .alpha(progress)
            )
        } else if (offsetX.value < -10f) {
            Text(
                text = if (isPendingConfirm) "Cancel" else "Dismiss",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .alpha(progress)
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(card.cardId, isPendingConfirm, reducedMotion) {
                    detectHorizontalDragGestures(
                        onDragStart = { armed = false },
                        onDragEnd = {
                            val current = offsetX.value
                            if (current >= thresholdPx) {
                                if (isPendingConfirm) onConfirmPending(card.cardId) else onDismiss(card.cardId)
                            } else if (current <= -thresholdPx) {
                                onDismiss(card.cardId)
                            }
                            armed = false
                            scope.launch {
                                offsetX.animateTo(
                                    0f,
                                    if (reducedMotion) tween(1) else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)
                                )
                            }
                        },
                        onDragCancel = {
                            armed = false
                            scope.launch {
                                offsetX.animateTo(
                                    0f,
                                    if (reducedMotion) tween(1) else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (offsetX.value + dragAmount).coerceIn(-thresholdPx * 1.35f, thresholdPx * 1.35f)
                            if (abs(next) >= thresholdPx && !armed) {
                                armed = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (abs(next) < thresholdPx * 0.85f && armed) {
                                armed = false
                            }
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                offsetX.snapTo(next)
                            }
                        }
                    )
                },
            shape = RoundedCornerShape(20.dp),
            color = ZenithTheme.cardSurface.copy(alpha = if (ZenithTheme.isDark) 0.88f else 0.96f),
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (ZenithTheme.isDark) 0.22f else 0.85f),
                        ZenithTheme.borderColor.copy(alpha = 0.7f)
                    )
                )
            )
        ) {
            when (card) {
            is LiveActionCard.LoggedTransaction -> LoggedTxContent(card, onUndoLogged, onDismiss)
            is LiveActionCard.TransactionList -> TransactionListContent(card, onOpenTransaction, onDismiss)
            is LiveActionCard.PendingConfirmation -> PendingConfirmContent(card, onConfirmPending, onDismiss)
            is LiveActionCard.MetricSummary -> MetricSummaryContent(card, onDismiss)
            is LiveActionCard.CategoryChart -> CategoryChartContent(card, onDismiss)
            is LiveActionCard.FamilyChart -> FamilyChartContent(card, onDismiss)
            is LiveActionCard.BudgetStatus -> BudgetStatusContent(card, onDismiss)
            is LiveActionCard.BudgetsOverview -> BudgetsOverviewContent(card, onDismiss)
            is LiveActionCard.GoalStatus -> GoalStatusContent(card, onDismiss)
            is LiveActionCard.GoalsOverview -> GoalsOverviewContent(card, onDismiss)
            is LiveActionCard.BillsList -> BillsListContent(card, onDismiss)
            is LiveActionCard.SettingChanged -> SettingChangedContent(card, onUndoSetting, onDismiss)
            is LiveActionCard.QuickStatus -> QuickStatusContent(card, onDismiss)
            is LiveActionCard.NavigationNotice -> NavigationNoticeContent(card, onDismiss)
        }
        }
    }
}

@Composable
private fun LoggedTxContent(
    card: LiveActionCard.LoggedTransaction,
    onUndoLogged: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isIncome = card.typeName.equals("INCOME", ignoreCase = true)
    val accent = if (card.isUndone) ZenithTheme.textSecondary else if (isIncome) ZenithTheme.accentGreen else ZenithTheme.accentRed

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = card.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                StatusPill(
                    label = if (card.isUndone) "Undone" else "Saved",
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${card.category} • ${card.paymentMethod}",
                fontSize = 11.5.sp,
                color = ZenithTheme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${if (isIncome) "+" else "-"}${card.currencySymbol}${formatMoney(card.amount)}",
            style = TabularStyle,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        if (!card.isUndone) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUndoLogged(card.cardId)
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = ZenithTheme.textSecondary, modifier = Modifier.size(18.dp))
            }
        } else {
            IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun TransactionListContent(
    card: LiveActionCard.TransactionList,
    onOpenTransaction: (Long) -> Unit,
    onDismiss: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        CardHeaderRow(
            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
            iconTint = ZenithTheme.accentCyan,
            title = card.heading,
            trailingPill = pluralCount(card.items.size, "item"),
            onDismiss = { onDismiss(card.cardId) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (card.items.isEmpty()) {
            Text(
                text = "No matching transactions found.",
                fontSize = 12.sp,
                color = ZenithTheme.textSecondary,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            card.items.forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = ZenithTheme.borderColor.copy(alpha = 0.55f),
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
                TransactionMiniRow(
                    item = item,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenTransaction(item.txId)
                    }
                )
            }
        }
    }
}

@Composable
private fun TransactionMiniRow(
    item: TransactionPreviewItem,
    onClick: () -> Unit
) {
    val accent = if (item.isIncome) ZenithTheme.accentGreen else ZenithTheme.accentRed
    val dotColor = ChartPalette[kotlin.math.abs(item.category.hashCode()) % ChartPalette.size]
    val initial = item.category.firstOrNull()?.uppercaseChar()?.toString() ?: "T"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag("live_tx_row_${item.txId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(dotColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = dotColor
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = item.dateLabel,
                    fontSize = 10.5.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = ZenithTheme.cardVariantSurface
                ) {
                    Text(
                        text = item.paymentMethod,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZenithTheme.textSecondary,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${if (item.isIncome) "+" else "-"}${item.currencySymbol}${formatMoney(item.amount)}",
            style = TabularStyle,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun PendingConfirmContent(
    card: LiveActionCard.PendingConfirmation,
    onConfirmPending: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isCancelled = card.isResolved && card.resolutionLabel.equals("Cancelled", ignoreCase = true)
    val badgeColor = if (isCancelled) ZenithTheme.textSecondary else ZenithTheme.accentGreen
    val displayTitle = if (card.isResolved) {
        when (card.resolutionLabel.lowercase(Locale.US)) {
            "saved" -> "Saved to Ledger"
            "deleted" -> "Removed from Ledger"
            "marked paid" -> "Marked as Paid"
            "cancelled" -> "Cancelled"
            "updated" -> "Updated"
            else -> card.resolutionLabel.ifBlank { "Done" }
        }
    } else {
        card.title
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (card.isResolved && !isCancelled) ZenithTheme.accentGreen.copy(alpha = 0.08f) else Color.Transparent,
        border = if (card.isResolved && !isCancelled) BorderStroke(1.dp, ZenithTheme.accentGreen.copy(alpha = 0.36f)) else null
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (card.isResolved) {
                    Icon(
                        imageVector = if (isCancelled) Icons.Rounded.Cancel else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(card.subtitle, fontSize = 12.sp, color = ZenithTheme.textSecondary, style = TabularStyle)
                }
                if (card.isResolved) {
                    Box(modifier = Modifier.testTag("pending_confirm_status_${card.cardId}")) {
                        StatusPill(label = card.resolutionLabel.ifBlank { "Done" }, color = badgeColor)
                    }
                    IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            }
            if (!card.isResolved) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss(card.cardId)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Text("Cancel", fontSize = 12.sp, color = ZenithTheme.textSecondary, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirmPending(card.cardId)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (card.confirmLabel.contains("Delete", true)) ZenithTheme.accentRed else ZenithTheme.accentPreset.solidFill,
                            contentColor = if (card.confirmLabel.contains("Delete", true)) Color.White else ZenithTheme.onAccentFill
                        ),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Text(card.confirmLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Swipe right or say \"confirm\" • Swipe left to dismiss",
                    fontSize = 10.sp,
                    color = ZenithTheme.textSecondary.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun MetricSummaryContent(card: LiveActionCard.MetricSummary, onDismiss: (String) -> Unit) {
    Column(modifier = Modifier.padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                card.heading.uppercase(Locale.US),
                fontSize = 10.5.sp,
                letterSpacing = 0.8.sp,
                fontWeight = FontWeight.Bold,
                color = ZenithTheme.textSecondary
            )
            IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        val heroMetric = card.metrics.firstOrNull()
        val secondaryMetrics = if (card.metrics.size > 1) card.metrics.drop(1) else emptyList()
        if (heroMetric != null && secondaryMetrics.size >= 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.22f),
                                ZenithTheme.accentCyan.copy(alpha = 0.14f)
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = heroMetric.first,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textSecondary
                    )
                    Text(
                        text = heroMetric.second,
                        style = TabularStyle,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ZenithTheme.textPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                secondaryMetrics.forEachIndexed { idx, (label, value) ->
                    val tileColor = when {
                        label.contains("Income", true) -> ZenithTheme.accentGreen
                        label.contains("Spent", true) || label.contains("Expense", true) -> ZenithTheme.accentRed
                        idx == 0 -> ZenithTheme.accentCyan
                        else -> ZenithTheme.accentAmber
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(tileColor.copy(alpha = 0.11f))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Text(label, fontSize = 10.5.sp, color = tileColor, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(value, style = TabularStyle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary, maxLines = 1)
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                card.metrics.forEachIndexed { idx, (label, value) ->
                    val tileColor = if (idx == 0) ZenithTheme.accentCyan else ZenithTheme.accentPreset.swatchColor
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(tileColor.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Text(label, fontSize = 10.5.sp, color = ZenithTheme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(value, style = TabularStyle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChartContent(card: LiveActionCard.CategoryChart, onDismiss: (String) -> Unit) {
    Column(modifier = Modifier.padding(14.dp)) {
        CardHeaderRow(
            icon = Icons.Rounded.BarChart,
            iconTint = ZenithTheme.accentCyan,
            title = card.heading,
            trailingPill = card.periodLabel,
            onDismiss = { onDismiss(card.cardId) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        val total = card.totalAmount.coerceAtLeast(0.01)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Canvas(modifier = Modifier.size(56.dp)) {
                val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Butt)
                var startAngle = -90f
                drawArc(
                    color = Color.White.copy(alpha = 0.08f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke
                )
                card.items.forEachIndexed { idx, item ->
                    val sweep = ((item.amount / total) * 360.0).toFloat().coerceAtLeast(2f)
                    drawArc(
                        color = ChartPalette[(item.colorIndex + idx) % ChartPalette.size],
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = stroke
                    )
                    startAngle += sweep
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Total Spend", fontSize = 10.5.sp, color = ZenithTheme.textSecondary)
                Text(
                    "${card.currencySymbol}${formatMoney(card.totalAmount)}",
                    style = TabularStyle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ZenithTheme.textPrimary
                )
                card.items.firstOrNull()?.let { top ->
                    Text(
                        "Top: ${top.label} (${top.percent}%)",
                        fontSize = 10.5.sp,
                        color = ChartPalette[top.colorIndex % ChartPalette.size],
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val maxAmt = card.items.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            card.items.forEachIndexed { idx, item ->
                AnimatedChartBarRow(
                    item = item,
                    ratio = (item.amount / maxAmt).toFloat().coerceIn(0f, 1f),
                    currencySymbol = card.currencySymbol,
                    barColor = ChartPalette[(item.colorIndex + idx) % ChartPalette.size],
                    showInitialAvatar = false
                )
            }
        }
    }
}

@Composable
private fun FamilyChartContent(card: LiveActionCard.FamilyChart, onDismiss: (String) -> Unit) {
    Column(modifier = Modifier.padding(14.dp)) {
        CardHeaderRow(
            icon = Icons.Rounded.Group,
            iconTint = ZenithTheme.accentGreen,
            title = card.heading,
            trailingPill = "${card.currencySymbol}${formatMoney(card.totalAmount)}",
            onDismiss = { onDismiss(card.cardId) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        val maxAmt = card.items.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            card.items.forEachIndexed { idx, item ->
                AnimatedChartBarRow(
                    item = item,
                    ratio = (item.amount / maxAmt).toFloat().coerceIn(0f, 1f),
                    currencySymbol = card.currencySymbol,
                    barColor = ChartPalette[(item.colorIndex + idx) % ChartPalette.size],
                    showInitialAvatar = true
                )
            }
        }
    }
}

@Composable
private fun AnimatedChartBarRow(
    item: ChartBarItem,
    ratio: Float,
    currencySymbol: String,
    barColor: Color,
    showInitialAvatar: Boolean
) {
    val reduced = ZenithTheme.motionSpec.isReduced
    val animatedRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = if (reduced) tween(1) else spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "chart_bar_${item.label}"
    )
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showInitialAvatar) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(barColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.label.firstOrNull()?.uppercaseChar()?.toString() ?: "M",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = barColor
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = item.label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusPill(label = "${item.percent}%", color = barColor)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$currencySymbol${formatMoney(item.amount)}",
                style = TabularStyle,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = ZenithTheme.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(barColor.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedRatio.coerceAtLeast(0.03f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(barColor.copy(alpha = 0.8f), barColor)
                        )
                    )
            )
        }
    }
}

@Composable
private fun BudgetStatusContent(card: LiveActionCard.BudgetStatus, onDismiss: (String) -> Unit) {
    val rawPct = if (card.limit > 0) (card.spent / card.limit).toFloat() else 0f
    val pct = rawPct.coerceIn(0f, 1f)
    val barColor = when {
        rawPct >= 1f -> ZenithTheme.accentRed
        rawPct >= 0.8f -> ZenithTheme.accentAmber
        else -> ZenithTheme.accentGreen
    }
    val statusText = when {
        rawPct >= 1f -> "Over Limit"
        rawPct >= 0.8f -> "Near Limit"
        else -> "On Track"
    }
    Column(modifier = Modifier.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(barColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = barColor, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("${card.category} Budget", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary, modifier = Modifier.weight(1f))
            StatusPill(label = statusText, color = barColor)
            IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "${card.currencySymbol}${formatMoney(card.spent)} of ${card.currencySymbol}${formatMoney(card.limit)} used",
            style = TabularStyle,
            fontSize = 12.sp,
            color = ZenithTheme.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        AnimatedProgressBar(progress = pct, color = barColor)
    }
}

@Composable
private fun BudgetsOverviewContent(card: LiveActionCard.BudgetsOverview, onDismiss: (String) -> Unit) {
    val reduced = ZenithTheme.motionSpec.isReduced
    val rawRatio = if (card.totalLimit > 0) (card.totalSpent / card.totalLimit).toFloat() else 0f
    val clampedRatio = rawRatio.coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = clampedRatio * 360f,
        animationSpec = if (reduced) tween(1) else spring(dampingRatio = 0.78f, stiffness = 200f),
        label = "budgets_ring_sweep"
    )
    val ringColor = when {
        rawRatio >= 1f -> ZenithTheme.accentRed
        rawRatio >= 0.8f -> ZenithTheme.accentAmber
        else -> ZenithTheme.accentCyan
    }
    val ringAccentGreen = ZenithTheme.accentGreen
    val remaining = (card.totalLimit - card.totalSpent).coerceAtLeast(0.0)
    val cal = java.util.Calendar.getInstance()
    val daysLeft = (cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH) - cal.get(java.util.Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
    val safePerDay = remaining / daysLeft

    Column(modifier = Modifier.padding(14.dp)) {
        CardHeaderRow(
            icon = Icons.Rounded.AccountBalanceWallet,
            iconTint = ringColor,
            title = card.heading,
            trailingPill = "${(rawRatio * 100).toInt()}% used",
            onDismiss = { onDismiss(card.cardId) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(64.dp)) {
                    val strokeW = 7.dp.toPx()
                    val inset = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    drawArc(
                        color = ringColor.copy(alpha = 0.16f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(ringColor, ringAccentGreen, ringColor)
                        ),
                        startAngle = -90f,
                        sweepAngle = animatedSweep.coerceAtLeast(4f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "${(rawRatio * 100).toInt()}%",
                    style = TabularStyle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ZenithTheme.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${card.currencySymbol}${formatMoney(card.totalSpent)} / ${card.currencySymbol}${formatMoney(card.totalLimit)}",
                    style = TabularStyle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    MiniStatTile(
                        label = "Left",
                        value = "${card.currencySymbol}${formatMoney(remaining)}",
                        accent = ZenithTheme.accentGreen,
                        modifier = Modifier.weight(1f)
                    )
                    MiniStatTile(
                        label = "Safe/Day",
                        value = "${card.currencySymbol}${formatMoney(safePerDay)}",
                        accent = ZenithTheme.accentCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        if (card.items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                card.items.take(4).forEach { b ->
                    val bPct = if (b.limit > 0) (b.spent / b.limit).toFloat() else 0f
                    val bColor = when {
                        bPct >= 1f -> ZenithTheme.accentRed
                        bPct >= 0.8f -> ZenithTheme.accentAmber
                        else -> ZenithTheme.accentGreen
                    }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(b.category, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${b.currencySymbol}${formatMoney(b.spent)} / ${b.currencySymbol}${formatMoney(b.limit)}",
                                style = TabularStyle,
                                fontSize = 11.sp,
                                color = ZenithTheme.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        AnimatedProgressBar(progress = bPct.coerceIn(0f, 1f), color = bColor, heightDp = 5)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoalStatusContent(card: LiveActionCard.GoalStatus, onDismiss: (String) -> Unit) {
    val pct = if (card.target > 0) (card.current / card.target).toFloat().coerceIn(0f, 1f) else 0f
    Column(modifier = Modifier.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(ZenithTheme.accentCyan.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Savings, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(card.title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary, modifier = Modifier.weight(1f))
            StatusPill(label = "${(pct * 100).toInt()}%", color = ZenithTheme.accentCyan)
            IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "${card.currencySymbol}${formatMoney(card.current)} / ${card.currencySymbol}${formatMoney(card.target)}",
            style = TabularStyle,
            fontSize = 12.sp,
            color = ZenithTheme.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        AnimatedProgressBar(progress = pct, color = ZenithTheme.accentCyan)
    }
}

@Composable
private fun GoalsOverviewContent(card: LiveActionCard.GoalsOverview, onDismiss: (String) -> Unit) {
    Column(modifier = Modifier.padding(14.dp)) {
        CardHeaderRow(
            icon = Icons.Rounded.Savings,
            iconTint = ZenithTheme.accentCyan,
            title = card.heading,
            trailingPill = pluralCount(card.items.size, "goal"),
            onDismiss = { onDismiss(card.cardId) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            card.items.take(4).forEachIndexed { idx, g ->
                val pct = if (g.target > 0) (g.current / g.target).toFloat().coerceIn(0f, 1f) else 0f
                val color = ChartPalette[idx % ChartPalette.size]
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = g.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenithTheme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(label = "${(pct * 100).toInt()}%", color = color)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        "${g.currencySymbol}${formatMoney(g.current)} / ${g.currencySymbol}${formatMoney(g.target)}",
                        style = TabularStyle,
                        fontSize = 11.sp,
                        color = ZenithTheme.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    AnimatedProgressBar(progress = pct, color = color, heightDp = 6)
                }
            }
        }
    }
}

@Composable
private fun BillsListContent(card: LiveActionCard.BillsList, onDismiss: (String) -> Unit) {
    Column(modifier = Modifier.padding(14.dp)) {
        CardHeaderRow(
            icon = Icons.AutoMirrored.Rounded.ReceiptLong,
            iconTint = ZenithTheme.accentAmber,
            title = card.heading,
            trailingPill = "${if (card.structuredItems.isNotEmpty()) card.structuredItems.size else card.items.size} due",
            onDismiss = { onDismiss(card.cardId) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (card.structuredItems.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                card.structuredItems.forEach { bill ->
                    StructuredBillRow(bill)
                }
            }
        } else {
            card.items.forEach { item ->
                Text("• $item", style = TabularStyle, fontSize = 12.sp, color = ZenithTheme.textSecondary, modifier = Modifier.padding(vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun StructuredBillRow(bill: BillPreviewItem) {
    val urgencyColor = when (bill.urgency.uppercase(Locale.US)) {
        "OVERDUE" -> ZenithTheme.accentRed
        "TODAY" -> ZenithTheme.accentAmber
        else -> ZenithTheme.accentCyan
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(urgencyColor.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (bill.isAutoDebit) {
            Icon(
                imageVector = Icons.Rounded.Autorenew,
                contentDescription = "Auto-debit",
                tint = urgencyColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bill.title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = bill.dueLabel,
                fontSize = 10.5.sp,
                color = ZenithTheme.textSecondary
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = bill.amountLabel,
                style = TabularStyle,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = ZenithTheme.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            StatusPill(
                label = bill.urgency.uppercase(Locale.US),
                color = urgencyColor
            )
        }
    }
}

@Composable
private fun SettingChangedContent(
    card: LiveActionCard.SettingChanged,
    onUndoSetting: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val accent = if (card.isUndone) ZenithTheme.textSecondary else ZenithTheme.accentPreset.swatchColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = card.settingLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                StatusPill(
                    label = if (card.isUndone) "Undone" else "Updated",
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ZenithTheme.cardVariantSurface
                ) {
                    Text(
                        text = card.oldValue.ifBlank { "Default" },
                        fontSize = 10.5.sp,
                        color = ZenithTheme.textSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text("→", fontSize = 11.sp, color = ZenithTheme.textSecondary, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = card.newValue,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (!card.isUndone && card.undoPayloadJson != "{}" && card.undoPayloadJson.isNotBlank()) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onUndoSetting(card.cardId)
                },
                modifier = Modifier
                    .size(34.dp)
                    .testTag("live_setting_undo_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo Setting", tint = ZenithTheme.textPrimary, modifier = Modifier.size(18.dp))
            }
        } else {
            IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun QuickStatusContent(card: LiveActionCard.QuickStatus, onDismiss: (String) -> Unit) {
    val accent = when (card.accentKind.uppercase(Locale.US)) {
        "GREEN" -> ZenithTheme.accentGreen
        "INDIGO" -> ZenithTheme.accentIndigo
        "AMBER" -> ZenithTheme.accentAmber
        "RED" -> ZenithTheme.accentRed
        else -> ZenithTheme.accentCyan
    }
    val icon = when (card.iconKind.uppercase(Locale.US)) {
        "SYNC" -> Icons.Rounded.CloudDone
        "FILTER" -> Icons.Rounded.FilterList
        "WIDGET" -> Icons.Rounded.Widgets
        "AI" -> Icons.Rounded.AutoAwesome
        "BILL" -> Icons.AutoMirrored.Rounded.ReceiptLong
        "CLOSE" -> Icons.Rounded.PowerSettingsNew
        else -> Icons.Rounded.CheckCircle
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ZenithTheme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (card.subtitle.isNotBlank()) {
                Text(
                    text = card.subtitle,
                    fontSize = 11.5.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun NavigationNoticeContent(card: LiveActionCard.NavigationNotice, onDismiss: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(ZenithTheme.accentCyan.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.NorthEast, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(card.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary, modifier = Modifier.weight(1f))
        IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(24.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun CardHeaderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    trailingPill: String,
    onDismiss: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = ZenithTheme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingPill.isNotBlank()) {
            StatusPill(label = trailingPill, color = iconTint)
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
        }
    }
}

@Composable
private fun AnimatedProgressBar(progress: Float, color: Color, heightDp: Int = 6) {
    val reduced = ZenithTheme.motionSpec.isReduced
    val animPct by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reduced) tween(1) else spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "live_progress_bar"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .clip(RoundedCornerShape((heightDp / 2).dp))
            .background(color.copy(alpha = 0.18f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animPct)
                .fillMaxHeight()
                .clip(RoundedCornerShape((heightDp / 2).dp))
                .background(color)
        )
    }
}

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.10f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1)
        Text(value, style = TabularStyle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary, maxLines = 1)
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
            maxLines = 1
        )
    }
}

private fun pluralCount(count: Int, singular: String, plural: String = "${singular}s"): String =
    if (count == 1) "1 $singular" else "$count $plural"

@Composable
private fun formatMoney(value: Double): String {
    val style = LocalNumberFormatStyle.current
    val decimals = if (value % 1.0 == 0.0) 0 else 2
    return AmountFormatter.formatNumber(value, decimalPlaces = decimals, style = style)
}
