package com.zenith.app.ui.components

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
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.SubscriptionBurnSummary
import com.zenith.app.ui.theme.ZenithTheme

@Composable
fun SubscriptionsHubCard(
    summary: SubscriptionBurnSummary,
    currencySymbol: String,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val numStyle = ZenithTheme.numberFormat
    val accent = ZenithTheme.accentPreset.swatchColor
    fun fmt(v: Double): String =
        if (isMasked) "$currencySymbol••••"
        else "$currencySymbol${AmountFormatter.formatNumber(v, 0, numStyle)}"

    CleanCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("subscriptions_burn_card"),
        backgroundColor = ZenithTheme.cardSurface,
        borderColor = accent.copy(alpha = 0.28f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("Recurring Burn Rate", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                    Text(
                        "${summary.activeCount} active ${if (summary.activeCount == 1) "subscription" else "subscriptions"}",
                        fontSize = 11.sp,
                        color = ZenithTheme.textSecondary
                    )
                }
            }
            if (summary.nextDueDays != null) {
                val badgeTxt = when {
                    summary.nextDueDays < 0 -> "Overdue"
                    summary.nextDueDays == 0 -> "Due today"
                    summary.nextDueDays == 1 -> "Due tomorrow"
                    else -> "Next in ${summary.nextDueDays}d"
                }
                val badgeColor = if (summary.nextDueDays <= 1) ZenithTheme.accentAmber else ZenithTheme.accentCyan
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor.copy(alpha = 0.15f),
                    border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        badgeTxt,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ZenithTheme.cardVariantSurface,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Monthly Avg", fontSize = 10.5.sp, color = ZenithTheme.textSecondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(fmt(summary.monthlyTotal), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ZenithTheme.textPrimary, maxLines = 1)
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ZenithTheme.cardVariantSurface,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Annualized", fontSize = 10.5.sp, color = ZenithTheme.textSecondary)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(fmt(summary.annualTotal), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
                }
            }
        }

        if (!summary.nextDueTitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Up next: ${summary.nextDueTitle}",
                fontSize = 11.5.sp,
                color = ZenithTheme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
