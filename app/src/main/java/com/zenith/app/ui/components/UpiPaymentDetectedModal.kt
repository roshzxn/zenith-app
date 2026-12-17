package com.zenith.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.CategoryPredictionSource
import com.zenith.app.data.upi.ExtractedUpiPayment
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.ui.theme.LightIncomeGreen
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UpiPaymentDetectedModal(
    payment: ExtractedUpiPayment,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirmSave: (
        title: String,
        amount: Double,
        category: String,
        upiId: String?,
        upiTransactionId: String?
    ) -> Unit,
    availableCategories: List<String> = emptyList()
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var titleText by remember(payment) { mutableStateOf(payment.payeeName) }
    var amountText by remember(payment) {
        mutableStateOf(
            if (payment.amount > 0) {
                if (payment.amount % 1.0 == 0.0) payment.amount.toInt().toString()
                else String.format(Locale.US, "%.2f", payment.amount)
            } else ""
        )
    }
    var selectedCategory by remember(payment) { mutableStateOf(payment.detectedCategory) }
    var hasEditedTitle by remember(payment) { mutableStateOf(false) }
    var hasManuallySelectedCategory by remember(payment) { mutableStateOf(false) }
    var isAnalyzing by remember(payment) { mutableStateOf(false) }
    var aiSourceBadge by remember(payment) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(payment) { mutableStateOf(false) }

    val categories = remember(availableCategories, payment.isDebit) {
        val base = listOf(
            "Food & Dining",
            "Transportation",
            "Shopping",
            "Bills & Utilities",
            "Entertainment",
            "Healthcare",
            "Housing & Rent",
            "Education",
            "Subscriptions",
            "Personal Care",
            "Travel",
            "Investments",
            "Salary & Income",
            "Freelance / Business",
            "Other"
        )
        (base + availableCategories).distinct()
    }

    // Run intelligence on initial payment if category was generic or title noisy
    LaunchedEffect(payment) {
        val needsAnalysis = payment.detectedCategory == "Other" ||
            payment.payeeName == "Merchant" ||
            payment.payeeName.equals("UPI Payment", ignoreCase = true)
        if (needsAnalysis) {
            isAnalyzing = true
            val analyzed = UpiTransactionIntelligence.analyzeUpiPayment(
                rawTitle = payment.payeeName,
                rawText = payment.rawText,
                vpa = payment.upiId,
                availableCategories = categories,
                isDebit = payment.isDebit,
                allowAi = true
            )
            if (!hasEditedTitle && analyzed.cleanTitle.isNotBlank()) {
                titleText = analyzed.cleanTitle
            }
            if (!hasManuallySelectedCategory && analyzed.suggestedCategory.isNotBlank()) {
                selectedCategory = analyzed.suggestedCategory
            }
            if (analyzed.source != CategoryPredictionSource.DEFAULT) {
                aiSourceBadge = when (analyzed.source) {
                    CategoryPredictionSource.AI_MODEL -> "AI Suggested"
                    CategoryPredictionSource.LEARNED_RULE -> "Learned"
                    else -> "Auto-detected"
                }
            }
            isAnalyzing = false
        }
    }

    // Real-time category detection as user edits merchant/title
    LaunchedEffect(titleText, hasEditedTitle) {
        if (!hasEditedTitle || titleText.trim().length < 2) return@LaunchedEffect
        val txnType = if (payment.isDebit) TransactionType.EXPENSE else TransactionType.INCOME
        val local = UpiTransactionIntelligence.predictCategoryForTypedExpense(
            title = titleText,
            type = txnType,
            availableCategories = categories
        )
        if (!hasManuallySelectedCategory && local.source != CategoryPredictionSource.DEFAULT) {
            selectedCategory = local.category
            aiSourceBadge = if (local.source == CategoryPredictionSource.LEARNED_RULE) "Learned" else "Auto-detected"
        }
        if (local.source == CategoryPredictionSource.DEFAULT && titleText.trim().length >= 3) {
            delay(500L)
            val refined = UpiTransactionIntelligence.refineTypedCategoryWithAi(
                title = titleText,
                type = txnType,
                availableCategories = categories
            )
            if (!hasManuallySelectedCategory && refined.source != CategoryPredictionSource.DEFAULT) {
                selectedCategory = refined.category
                aiSourceBadge = "AI Suggested"
            }
        }
    }

    val titleRequester = remember { BringIntoViewRequester() }
    val amountRequester = remember { BringIntoViewRequester() }
    val parsedAmount = amountText.replace(',', '.').toDoubleOrNull() ?: payment.amount

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        borderColor = ZenithTheme.accentGreen.copy(alpha = 0.5f),
        modifier = Modifier.testTag("upi_payment_detected_modal"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.accentGreen.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payment,
                            contentDescription = null,
                            tint = ZenithTheme.accentGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (payment.isDebit) "UPI Payment Detected" else "UPI Credit Detected",
                            color = ZenithTheme.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "via ${payment.sourceApp}",
                            color = ZenithTheme.accentGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = ZenithTheme.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ZenithTheme.borderColor),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Ignore", color = ZenithTheme.textSecondary)
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (!isSubmitting && parsedAmount > 0) {
                            isSubmitting = true
                            onConfirmSave(
                                titleText.trim().ifBlank { payment.payeeName },
                                parsedAmount,
                                selectedCategory,
                                payment.upiId,
                                payment.upiTransactionId
                            )
                        }
                    },
                    enabled = !isSubmitting && parsedAmount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LightIncomeGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .testTag("btn_confirm_detected_upi")
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (payment.isDebit) "Record Expense" else "Record Income",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) {
        // Amount Display Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = ZenithTheme.cardVariantSurface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (payment.isDebit) "Amount Paid" else "Amount Received",
                    color = ZenithTheme.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$currencySymbol${String.format(Locale.US, "%.2f", parsedAmount)}",
                    color = ZenithTheme.textPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                if (!payment.upiId.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = payment.upiId,
                        color = ZenithTheme.accentCyan,
                        fontSize = 11.sp
                    )
                }
                if (!payment.upiTransactionId.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "UTR: ${payment.upiTransactionId}",
                        color = ZenithTheme.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Merchant / Payee Field
        OutlinedTextField(
            value = titleText,
            onValueChange = {
                titleText = it
                hasEditedTitle = true
            },
            label = {
                Text(
                    text = if (payment.isDebit) "Merchant / Title" else "Sender / Title",
                    color = ZenithTheme.textSecondary,
                    fontSize = 13.sp
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = ZenithTheme.textPrimary,
                unfocusedTextColor = ZenithTheme.textPrimary,
                focusedBorderColor = ZenithTheme.accentGreen,
                unfocusedBorderColor = ZenithTheme.borderColor,
                focusedContainerColor = ZenithTheme.cardVariantSurface,
                unfocusedContainerColor = ZenithTheme.cardVariantSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus(titleRequester),
            shape = RoundedCornerShape(14.dp)
        )

        if (payment.amount <= 0.0) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    val clean = input.replace(',', '.').filter { it.isDigit() || it == '.' }
                    if (clean.count { it == '.' } <= 1) amountText = clean
                },
                label = { Text("Amount ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewOnFocus(amountRequester)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Category Chips + AI Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Category",
                color = ZenithTheme.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            AnimatedVisibility(visible = isAnalyzing || aiSourceBadge != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ZenithTheme.accentCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isAnalyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(10.dp),
                                strokeWidth = 1.5.dp,
                                color = ZenithTheme.accentCyan
                            )
                            Text("Analyzing...", fontSize = 10.sp, color = ZenithTheme.accentCyan)
                        } else if (aiSourceBadge != null) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(11.dp))
                            Text(aiSourceBadge!!, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentCyan)
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(categories) { category ->
                val isSelected = selectedCategory == category
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isSelected) LightIncomeGreen else ZenithTheme.cardVariantSurface)
                        .clickable {
                            hasManuallySelectedCategory = true
                            selectedCategory = category
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = category,
                        color = if (isSelected) Color.White else ZenithTheme.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
