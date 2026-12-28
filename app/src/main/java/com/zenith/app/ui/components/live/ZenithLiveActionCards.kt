package com.zenith.app.ui.components.live

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.ai.live.LiveActionCard
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.ui.theme.LocalNumberFormatStyle
import com.zenith.app.ui.theme.ZenithTheme
import java.util.Locale

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun ZenithLiveActionCardItem(
    card: LiveActionCard,
    onConfirmPending: (String) -> Unit,
    onUndoLogged: (String) -> Unit,
    onDismiss: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = ZenithTheme.cardSurface.copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (ZenithTheme.isDark) 0.18f else 0.7f),
                    ZenithTheme.borderColor
                )
            )
        )
    ) {
        when (card) {
            is LiveActionCard.LoggedTransaction -> LoggedTxContent(card, onUndoLogged, onDismiss)
            is LiveActionCard.PendingConfirmation -> PendingConfirmContent(card, onConfirmPending, onDismiss)
            is LiveActionCard.MetricSummary -> MetricSummaryContent(card, onDismiss)
            is LiveActionCard.BudgetStatus -> BudgetStatusContent(card, onDismiss)
            is LiveActionCard.GoalStatus -> GoalStatusContent(card, onDismiss)
            is LiveActionCard.BillsList -> BillsListContent(card, onDismiss)
            is LiveActionCard.NavigationNotice -> NavigationNoticeContent(card, onDismiss)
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
private fun PendingConfirmContent(
    card: LiveActionCard.PendingConfirmation,
    onConfirmPending: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier = Modifier.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(card.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                Spacer(modifier = Modifier.height(2.dp))
                Text(card.subtitle, fontSize = 12.sp, color = ZenithTheme.textSecondary, style = TabularStyle)
            }
            if (card.isResolved) {
                StatusPill(label = card.resolutionLabel.ifBlank { "Done" }, color = ZenithTheme.accentGreen)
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
                        containerColor = if (card.confirmLabel.equals("Delete", true)) ZenithTheme.accentRed else ZenithTheme.accentPreset.solidFill,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f).height(40.dp)
                ) {
                    Text(card.confirmLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            card.metrics.forEach { (label, value) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(ZenithTheme.cardVariantSurface)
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
        LinearProgressIndicator(
            progress = { pct },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = barColor,
            trackColor = barColor.copy(alpha = 0.18f)
        )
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
        LinearProgressIndicator(
            progress = { pct },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = ZenithTheme.accentCyan,
            trackColor = ZenithTheme.accentCyan.copy(alpha = 0.18f)
        )
    }
}

@Composable
private fun BillsListContent(card: LiveActionCard.BillsList, onDismiss: (String) -> Unit) {
    Column(modifier = Modifier.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(ZenithTheme.accentAmber.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = ZenithTheme.accentAmber, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(card.heading, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary, modifier = Modifier.weight(1f))
            IconButton(onClick = { onDismiss(card.cardId) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = ZenithTheme.textSecondary, modifier = Modifier.size(15.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        card.items.forEach { item ->
            Text("• $item", style = TabularStyle, fontSize = 12.sp, color = ZenithTheme.textSecondary, modifier = Modifier.padding(vertical = 2.dp))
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
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
        )
    }
}

@Composable
private fun formatMoney(value: Double): String {
    val style = LocalNumberFormatStyle.current
    val decimals = if (value % 1.0 == 0.0) 0 else 2
    return AmountFormatter.formatNumber(value, decimalPlaces = decimals, style = style)
}
