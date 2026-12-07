package com.zenith.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.ui.theme.ZenithTheme

private data class PaymentMethodMeta(
    val name: String,
    val subtitle: String,
    val icon: ImageVector
)

private val PAYMENT_METHOD_CATALOG = listOf(
    PaymentMethodMeta("UPI", "GPay, PhonePe, Paytm & instant bank", Icons.Default.QrCode2),
    PaymentMethodMeta("Cash", "Physical wallet & cash payments", Icons.Default.Payments),
    PaymentMethodMeta("Credit Card", "Card billing & credit cycles", Icons.Default.CreditCard),
    PaymentMethodMeta("Debit Card", "Direct bank card swipe / online", Icons.Default.AccountBalanceWallet),
    PaymentMethodMeta("Bank Transfer", "IMPS, NEFT, RTGS or netbanking", Icons.Default.AccountBalance),
    PaymentMethodMeta("Wallet", "Prepaid & digital wallets", Icons.Default.Wallet),
    PaymentMethodMeta("Other", "Alternative payment method", Icons.Default.MoreHoriz)
)

val ZENITH_PAYMENT_METHODS: List<Pair<String, ImageVector>> =
    PAYMENT_METHOD_CATALOG.map { it.name to it.icon }

@Composable
fun PaymentMethodDropdown(
    selectedMethod: String,
    onMethodSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Payment Method",
    testTag: String = "dropdown_payment_method"
) {
    var expanded by remember { mutableStateOf(false) }

    val selectedMeta = remember(selectedMethod) {
        PAYMENT_METHOD_CATALOG.find { it.name.equals(selectedMethod, ignoreCase = true) }
            ?: PaymentMethodMeta(selectedMethod.ifBlank { "UPI" }, "Selected method", Icons.Default.Payment)
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(ZenithTheme.motionSpec.durationMs(200)),
        label = "pm_chevron_rot"
    )
    val borderColor by animateColorAsState(
        targetValue = if (expanded) ZenithTheme.accentGreen else ZenithTheme.borderColor,
        animationSpec = tween(ZenithTheme.motionSpec.durationMs(180)),
        label = "pm_border"
    )

    Column(modifier = modifier) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp, start = 2.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ZenithTheme.cardVariantSurface,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = true }
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.accentGreen.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = selectedMeta.icon,
                            contentDescription = null,
                            tint = ZenithTheme.accentGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Column {
                        Text(
                            text = if (selectedMethod.isBlank()) "Select Payment Method" else selectedMethod,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedMethod.isBlank()) ZenithTheme.textMuted else ZenithTheme.textPrimary,
                            maxLines = 1
                        )
                        if (selectedMethod.isNotBlank()) {
                            Text(
                                text = selectedMeta.subtitle,
                                fontSize = 10.5.sp,
                                color = ZenithTheme.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Open payment methods",
                    tint = ZenithTheme.textSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation)
                )
            }
        }
    }

    if (expanded) {
        ZenithFormDialogScaffold(
            onDismissRequest = { expanded = false },
            anchorBottom = true,
            header = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Select Payment Method",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "Choose how this transaction was settled",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }

                    IconButton(
                        onClick = { expanded = false },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = ZenithTheme.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PAYMENT_METHOD_CATALOG.forEach { method ->
                    val isSelected = method.name.equals(selectedMethod, ignoreCase = true)
                    val rowBg by animateColorAsState(
                        targetValue = if (isSelected) ZenithTheme.accentGreen.copy(alpha = 0.14f) else ZenithTheme.cardVariantSurface,
                        label = "pm_row_bg_${method.name}"
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = rowBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) ZenithTheme.accentGreen.copy(alpha = 0.5f) else ZenithTheme.borderColor
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onMethodSelected(method.name)
                                expanded = false
                            }
                            .testTag("payment_option_${method.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) ZenithTheme.accentGreen.copy(alpha = 0.2f)
                                            else ZenithTheme.cardSurface
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = method.icon,
                                        contentDescription = null,
                                        tint = if (isSelected) ZenithTheme.accentGreen else ZenithTheme.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Column {
                                    Text(
                                        text = method.name,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = ZenithTheme.textPrimary
                                    )
                                    Text(
                                        text = method.subtitle,
                                        fontSize = 11.sp,
                                        color = ZenithTheme.textSecondary
                                    )
                                }
                            }

                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(ZenithTheme.solidGreen),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else {
                                RadioButton(
                                    selected = false,
                                    onClick = {
                                        onMethodSelected(method.name)
                                        expanded = false
                                    },
                                    colors = RadioButtonDefaults.colors(unselectedColor = ZenithTheme.textMuted),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
