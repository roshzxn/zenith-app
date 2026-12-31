package com.zenith.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.FinanceScope
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.repository.FamilyTxAttribution
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.CategoryIconHelper
import com.zenith.app.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionItemCard(
    transaction: TransactionEntity,
    currencySymbol: String,
    modifier: Modifier = Modifier,
    isMasked: Boolean = false,
    familyAttribution: FamilyTxAttribution? = null,
    onClick: ((TransactionEntity) -> Unit)? = null,
    onLongClick: ((TransactionEntity) -> Unit)? = null
) {
    val isExpense = transaction.type == TransactionType.EXPENSE
    val icon = remember(transaction.categoryIconName, transaction.category) {
        categoryVectorFor(transaction.categoryIconName, transaction.category)
    }
    val formattedDate = remember(transaction.dateMillis) { formatTransactionDate(transaction.dateMillis) }
    val numFormat = ZenithTheme.numberFormat
    val formattedAmount = remember(transaction.amount, isMasked, numFormat, isExpense, currencySymbol) {
        if (isMasked) {
            "${if (isExpense) "-" else "+"}$currencySymbol••••"
        } else {
            val fmtAmt = AmountFormatter.formatNumber(transaction.amount, 2, numFormat)
            "${if (isExpense) "-" else "+"}$currencySymbol$fmtAmt"
        }
    }
    val cleanDisplayTitle = remember(transaction.title, transaction.upiId) {
        UpiTransactionIntelligence.cleanMerchantDisplayName(transaction.title, transaction.upiId)
    }
    val billItemCount = remember(transaction.note) {
        Regex("""^(\d+)\s+items?\b""", RegexOption.IGNORE_CASE)
            .find(transaction.note.trim())?.groupValues?.get(1)?.toIntOrNull()
    }
    val hasReceiptAttached = !transaction.receiptImageUri.isNullOrBlank() ||
        transaction.note.contains("Receipt", ignoreCase = true) ||
        billItemCount != null
    val receiptBadgeLabel = when {
        billItemCount != null && billItemCount > 0 -> "Bill • $billItemCount ${if (billItemCount == 1) "item" else "items"}"
        else -> "Receipt"
    }

    val typeColor = if (isExpense) ZenithTheme.accentRed else ZenithTheme.accentGreen
    val containerAlpha = if (ZenithTheme.isDark) 0.16f else 0.11f
    val isCompact = ZenithTheme.cardDensity == ZenithCardDensity.COMPACT
    val cardShape = if (isCompact) CompactCardShape else RegularCardShape

    Surface(
        shape = cardShape,
        color = ZenithTheme.cardGlassBackground,
        border = androidx.compose.foundation.BorderStroke(0.75.dp, ZenithTheme.borderColor),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (isCompact) 3.dp else 4.dp)
            .clip(cardShape)
            .combinedClickable(
                onClick = { onClick?.invoke(transaction) },
                onLongClick = { onLongClick?.invoke(transaction) }
            )
            .testTag("transaction_card_${transaction.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isCompact) 12.dp else 14.dp, vertical = if (isCompact) 9.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Liquid Glass Category Icon Badge
            LiquidGlassIconBadge(
                icon = icon,
                tint = typeColor,
                size = 44.dp,
                iconSize = 22.dp,
                contentDescription = transaction.category
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Details (Title, Category, Payment Method, Receipt attached tag)
            Column(modifier = Modifier.weight(1f, fill = true)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cleanDisplayTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (hasReceiptAttached) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = SmallTagShape,
                            color = ZenithTheme.accentPreset.solidFill.copy(alpha = containerAlpha),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.34f))
                        ) {
                            Text(
                                text = receiptBadgeLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentPreset.swatchColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Category Badge Pill
                    Surface(
                        shape = CategoryBadgeShape,
                        color = ZenithTheme.cardVariantSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = transaction.category,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenithTheme.textSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "• ${transaction.paymentMethod}",
                        fontSize = 11.sp,
                        color = ZenithTheme.textSecondary,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )

                    if (transaction.customLabel.isNotBlank()) {
                        Surface(
                            shape = SmallTagShape,
                            color = ZenithTheme.accentIndigo.copy(alpha = containerAlpha),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ZenithTheme.accentIndigo.copy(alpha = 0.3f)),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = transaction.customLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenithTheme.accentIndigo,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (familyAttribution != null) {
                    val paidSuffix = if (familyAttribution.paidByLabel.isNotBlank()) " (${familyAttribution.paidByLabel})" else ""
                    val creatorSuffix = if (familyAttribution.createdByLabel.isNotBlank()) " (${familyAttribution.createdByLabel})" else ""
                    val paidLabel = if (
                        familyAttribution.createdByName.isNotBlank() &&
                        familyAttribution.createdByName != familyAttribution.paidByName
                    ) {
                        "Paid by ${familyAttribution.paidByName}$paidSuffix • Added by ${familyAttribution.createdByName}$creatorSuffix"
                    } else {
                        "Paid by ${familyAttribution.paidByName}$paidSuffix"
                    }
                    Text(
                        text = paidLabel,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZenithTheme.accentCyan,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Amount, Sync Status, and Date
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.widthIn(min = 65.dp)
            ) {
                Text(
                    text = formattedAmount,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = typeColor,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (transaction.syncStatus != "SYNCED") {
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ZenithTheme.accentAmber)
                        )
                        if (transaction.financeScope == FinanceScope.FAMILY) {
                            Text(
                                text = "Pending • ",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenithTheme.accentAmber
                            )
                        }
                    }
                    Text(
                        text = formattedDate,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZenithTheme.textMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private val CompactCardShape = RoundedCornerShape(16.dp)
private val RegularCardShape = RoundedCornerShape(18.dp)
private val IconBadgeShape = RoundedCornerShape(14.dp)
private val CategoryBadgeShape = RoundedCornerShape(8.dp)
private val SmallTagShape = RoundedCornerShape(6.dp)

private val SHORT_DATE_FORMAT = ThreadLocal.withInitial {
    SimpleDateFormat("dd MMM", Locale.getDefault())
}
private val TX_CALENDAR = ThreadLocal.withInitial {
    Calendar.getInstance()
}

private fun formatTransactionDate(millis: Long): String {
    val cal = TX_CALENDAR.get()!!
    cal.timeInMillis = System.currentTimeMillis()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val todayStart = cal.timeInMillis
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayStart = cal.timeInMillis

    return when {
        millis >= todayStart && millis < todayStart + 86_400_000L -> "Today"
        millis >= yesterdayStart && millis < todayStart -> "Yesterday"
        else -> SHORT_DATE_FORMAT.get()?.format(Date(millis)) ?: ""
    }
}

internal fun categoryVectorFor(iconName: String, category: String = ""): ImageVector {
    val normalized = iconName.trim().lowercase().replace("_", "")
    val resolvedName = if (
        normalized.isBlank() ||
        normalized == "category" ||
        (normalized == "receipt" && !category.equals("Bills & Utilities", ignoreCase = true))
    ) {
        CategoryIconHelper.iconNameForCategory(category).lowercase().replace("_", "")
    } else {
        normalized
    }

    return when (resolvedName) {
        "restaurant", "food", "dining" -> Icons.Rounded.Restaurant
        "shoppingbag", "shoppingcart", "shopping", "groceries" -> Icons.Rounded.ShoppingBag
        "directionscar", "transport", "transportation", "petrol", "fuel" -> Icons.Rounded.DirectionsCar
        "flight", "travel" -> Icons.Rounded.Flight
        "home", "housing", "rent" -> Icons.Rounded.Home
        "bolt", "utilities", "bills", "receipt" -> Icons.Rounded.Bolt
        "movie", "entertainment" -> Icons.Rounded.Movie
        "medicalservices", "fitnesscenter", "health", "healthcare" -> Icons.Rounded.MedicalServices
        "school", "education" -> Icons.Rounded.School
        "work", "freelance" -> Icons.Rounded.Work
        "accountbalance", "salary", "income", "payments" -> Icons.Rounded.AccountBalance
        "trendingup", "investments", "investment" -> Icons.AutoMirrored.Rounded.TrendingUp
        else -> when (category.trim().lowercase()) {
            "food & dining" -> Icons.Rounded.Restaurant
            "shopping", "groceries" -> Icons.Rounded.ShoppingBag
            "transportation" -> Icons.Rounded.DirectionsCar
            "housing & rent" -> Icons.Rounded.Home
            "bills & utilities" -> Icons.Rounded.Bolt
            "entertainment" -> Icons.Rounded.Movie
            "healthcare", "health", "health & fitness" -> Icons.Rounded.MedicalServices
            "education" -> Icons.Rounded.School
            "freelance / business", "freelance" -> Icons.Rounded.Work
            "salary & income", "salary" -> Icons.Rounded.AccountBalance
            "investments", "investment" -> Icons.AutoMirrored.Rounded.TrendingUp
            else -> Icons.AutoMirrored.Rounded.ReceiptLong
        }
    }
}
