package com.zenith.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zenith.app.data.database.CashFlowDatabase
import com.zenith.app.data.models.CategoryEntity
import com.zenith.app.data.models.FinanceScope
import com.zenith.app.data.models.ReceiptEntity
import com.zenith.app.data.models.ReceiptItemEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.repository.FamilyTxAttribution
import com.zenith.app.data.upi.CategoryPredictionSource
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.CategoryIconHelper
import com.zenith.app.data.util.NumberFormatStyle
import com.zenith.app.domain.FamilyMemberInfo
import com.zenith.app.ui.theme.ZenithTheme
import com.zenith.app.ui.theme.iosPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailModal(
    transaction: TransactionEntity,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onDelete: (TransactionEntity) -> Unit,
    onUpdate: ((TransactionEntity) -> Unit)? = null,
    familyAttribution: FamilyTxAttribution? = null,
    canModify: Boolean = true,
    familyMembers: List<FamilyMemberInfo> = emptyList(),
    onUpdateWithPaidBy: ((TransactionEntity, String?) -> Unit)? = null,
    availableCategories: List<CategoryEntity> = emptyList()
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val numStyle = ZenithTheme.numberFormat
    val motionSpec = ZenithTheme.motionSpec
    val database = remember { CashFlowDatabase.getDatabase(context) }
    val receiptState by database.receiptDao().getReceiptForTransaction(transaction.id).collectAsState(initial = null)
    val receiptItemsState by database.receiptDao().getItemsForTransaction(transaction.id).collectAsState(initial = emptyList())

    var isEditing by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showFullReceiptModal by remember { mutableStateOf(false) }
    var showImageViewerModal by remember { mutableStateOf(false) }
    var showBillSplitSheet by remember { mutableStateOf(false) }
    val cleanDisplayTitle = remember(transaction.title, transaction.upiId) {
        UpiTransactionIntelligence.cleanMerchantDisplayName(transaction.title, transaction.upiId)
    }

    // Edit draft fields
    var editTitle by remember(transaction) { mutableStateOf(transaction.title) }
    var editAmountText by remember(transaction) { mutableStateOf(formatEditableAmount(transaction.amount)) }
    var editCategory by remember(transaction) { mutableStateOf(transaction.category) }
    var editPaymentMethod by remember(transaction) { mutableStateOf(transaction.paymentMethod) }
    var editDateMillis by remember(transaction) { mutableLongStateOf(transaction.dateMillis) }
    var editType by remember(transaction) { mutableStateOf(transaction.type) }
    var editNote by remember(transaction) { mutableStateOf(transaction.note) }
    var editCustomLabel by remember(transaction) { mutableStateOf(transaction.customLabel) }
    var editPaidByUserId by remember(transaction, familyAttribution) { mutableStateOf(familyAttribution?.paidByUserId) }
    var hasManuallySelectedCategory by remember(transaction) { mutableStateOf(false) }
    var editErrorMessage by remember(transaction) { mutableStateOf<String?>(null) }

    fun resetEditDraft() {
        editTitle = transaction.title
        editAmountText = formatEditableAmount(transaction.amount)
        editCategory = transaction.category
        editPaymentMethod = transaction.paymentMethod
        editDateMillis = transaction.dateMillis
        editType = transaction.type
        editNote = transaction.note
        editCustomLabel = transaction.customLabel
        editPaidByUserId = familyAttribution?.paidByUserId
        hasManuallySelectedCategory = false
        editErrorMessage = null
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val editAmountFocus = remember { FocusRequester() }
    val editLabelFocus = remember { FocusRequester() }
    val editNoteFocus = remember { FocusRequester() }
    val editTitleBringIntoView = remember { BringIntoViewRequester() }
    val editAmountBringIntoView = remember { BringIntoViewRequester() }
    val editLabelBringIntoView = remember { BringIntoViewRequester() }
    val editNoteBringIntoView = remember { BringIntoViewRequester() }

    val categoryList = remember(availableCategories, transaction.category) {
        (availableCategories.map { it.name } + listOf(
            "Food & Dining",
            "Transportation",
            "Shopping",
            "Entertainment",
            "Bills & Utilities",
            "Subscriptions",
            "Housing & Rent",
            "Healthcare",
            "Education",
            "Investments",
            "Salary & Income",
            "Other",
            transaction.category
        )).filter { it.isNotBlank() }.distinct()
    }

    // Bug fix #10: cleanly trigger auto-prediction when title, note, or type changes
    LaunchedEffect(isEditing, editTitle, editNote, editType, hasManuallySelectedCategory) {
        if (!isEditing || hasManuallySelectedCategory) return@LaunchedEffect
        val unchanged = editTitle.trim().equals(transaction.title.trim(), ignoreCase = true) &&
            editType == transaction.type &&
            editNote.trim() == transaction.note.trim()
        if (unchanged) return@LaunchedEffect
        val prediction = UpiTransactionIntelligence.predictCategoryForTypedExpense(
            title = editTitle,
            note = editNote,
            type = editType,
            availableCategories = categoryList
        )
        if (prediction.source != CategoryPredictionSource.DEFAULT &&
            categoryList.contains(prediction.category)
        ) {
            editCategory = prediction.category
        }
    }

    val isExpense = transaction.type == TransactionType.EXPENSE
    val icon = categoryVectorFor(transaction.categoryIconName, transaction.category)
    val fullDateFormatted = remember(transaction.dateMillis) {
        SimpleDateFormat("EEE, dd MMM yyyy • hh:mm a", Locale.getDefault()).format(Date(transaction.dateMillis))
    }

    val imageUriToDisplay = receiptState?.imageUri ?: transaction.receiptImageUri
    val hasReceipt = receiptState != null || receiptItemsState.isNotEmpty() || !imageUriToDisplay.isNullOrBlank()
    val formattedHeroAmount = remember(transaction.amount, numStyle) {
        AmountFormatter.formatNumber(transaction.amount, 2, numStyle)
    }

    fun buildShareSummary(): String {
        return buildString {
            appendLine("Zuppi Transaction Receipt")
            appendLine("Title: ${transaction.title}")
            appendLine("Amount: ${if (isExpense) "-" else "+"}$currencySymbol$formattedHeroAmount")
            appendLine("Type: ${if (isExpense) "Expense" else "Income"}")
            appendLine("Category: ${transaction.category}")
            appendLine("Payment: ${transaction.paymentMethod}")
            appendLine("Date: $fullDateFormatted")
            if (!transaction.upiId.isNullOrBlank()) appendLine("UPI ID: ${transaction.upiId}")
            if (!transaction.upiTransactionId.isNullOrBlank()) appendLine("Ref / UTR: ${transaction.upiTransactionId}")
            if (transaction.note.isNotBlank()) appendLine("Note: ${transaction.note}")
        }.trim()
    }

    ZenithFormDialogScaffold(
        onDismissRequest = {
            focusManager.clearFocus()
            keyboardController?.hide()
            onDismiss()
        },
        anchorBottom = isEditing,
        modifier = Modifier.testTag("transaction_detail_modal"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val isFamilyEntry = transaction.financeScope == FinanceScope.FAMILY
                    val badgeColor = if (isFamilyEntry) ZenithTheme.accentCyan else ZenithTheme.accentGreen
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (isFamilyEntry) "FAMILY LEDGER" else "PERSONAL LEDGER",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (hasReceipt) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ZenithTheme.accentPurple.copy(alpha = 0.16f),
                            border = BorderStroke(0.75.dp, ZenithTheme.accentPurple.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Receipt Attached",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentPurple,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(ZenithTheme.cardVariantSurface)
                        .testTag("close_detail_modal")
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close",
                        tint = ZenithTheme.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        footer = if (isEditing) {
            {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!editErrorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ZenithTheme.accentRed.copy(alpha = 0.14f),
                            border = BorderStroke(0.75.dp, ZenithTheme.accentRed.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = ZenithTheme.accentRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = editErrorMessage.orEmpty(),
                                    fontSize = 11.5.sp,
                                    color = ZenithTheme.accentRed,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                resetEditDraft()
                                isEditing = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Cancel", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }

                        val saveFillColor = if (editType == TransactionType.EXPENSE) ZenithTheme.solidRed else ZenithTheme.solidGreen
                        Button(
                            onClick = {
                                val trimmedTitle = editTitle.trim()
                                val parsedAmt = editAmountText.replace(',', '.').toDoubleOrNull()
                                when {
                                    trimmedTitle.isBlank() -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        editErrorMessage = "Please enter a transaction title."
                                    }
                                    parsedAmt == null || parsedAmt <= 0.0 -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        editErrorMessage = "Please enter a valid amount greater than 0."
                                    }
                                    else -> {
                                        editErrorMessage = null
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val updated = transaction.copy(
                                            title = trimmedTitle,
                                            amount = parsedAmt,
                                            type = editType,
                                            category = editCategory,
                                            categoryIconName = CategoryIconHelper.iconNameForCategory(editCategory),
                                            paymentMethod = editPaymentMethod,
                                            dateMillis = editDateMillis,
                                            note = editNote.trim(),
                                            customLabel = editCustomLabel.trim(),
                                            updatedAt = System.currentTimeMillis()
                                        )
                                        if (onUpdateWithPaidBy != null) {
                                            onUpdateWithPaidBy.invoke(updated, editPaidByUserId)
                                        } else {
                                            onUpdate?.invoke(updated)
                                        }
                                        Toast.makeText(context, "Transaction updated", Toast.LENGTH_SHORT).show()
                                        isEditing = false
                                        onDismiss()
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp)
                                .testTag("btn_save_tx_edit"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = saveFillColor)
                        ) {
                            Text("Save Changes", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = Color.White)
                        }
                    }
                }
            }
        } else {
            null
        }
    ) {
        AnimatedContent(
            targetState = isEditing,
            transitionSpec = {
                if (motionSpec.isReduced) {
                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                } else {
                    (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.96f)) togetherWith
                        fadeOut(tween(140)) using
                        SizeTransform(clip = false)
                }
            },
            label = "txDetailEditSwitch"
        ) { editing ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                if (!editing) {
                    val typeColor = if (isExpense) ZenithTheme.accentRed else ZenithTheme.accentGreen

                    // Hero Digital Receipt Header Card
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, typeColor.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            typeColor.copy(alpha = if (ZenithTheme.isDark) 0.16f else 0.10f),
                                            ZenithTheme.cardVariantSurface.copy(alpha = 0.65f)
                                        )
                                    )
                                )
                                .padding(horizontal = 18.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                typeColor.copy(alpha = 0.28f),
                                                typeColor.copy(alpha = 0.08f)
                                            )
                                        )
                                    )
                                    .border(1.5.dp, typeColor.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = transaction.category,
                                    tint = typeColor,
                                    modifier = Modifier.size(30.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = cleanDisplayTitle,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "${if (isExpense) "-" else "+"}$currencySymbol$formattedHeroAmount",
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = typeColor,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = fullDateFormatted,
                                fontSize = 11.5.sp,
                                color = ZenithTheme.textSecondary,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DetailStatusPill(
                                    text = if (isExpense) "Expense" else "Income",
                                    color = typeColor,
                                    icon = if (isExpense) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward
                                )
                                DetailStatusPill(
                                    text = transaction.paymentMethod,
                                    color = ZenithTheme.accentIndigo,
                                    icon = Icons.Default.Payment
                                )
                                val synced = transaction.syncStatus == "SYNCED"
                                DetailStatusPill(
                                    text = when {
                                        synced -> "Synced"
                                        transaction.financeScope == FinanceScope.FAMILY -> "Pending"
                                        else -> "On-Device"
                                    },
                                    color = if (synced) ZenithTheme.accentCyan else ZenithTheme.textSecondary,
                                    icon = if (synced) Icons.Default.CloudDone else Icons.Default.Schedule
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 4-Button Tactile Quick Action Bar (Edit / Share / Copy / Delete)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canModify && (onUpdate != null || onUpdateWithPaidBy != null)) {
                            ReceiptQuickActionButton(
                                icon = Icons.Outlined.Edit,
                                label = "Edit",
                                tint = ZenithTheme.accentIndigo,
                                containerColor = ZenithTheme.cardVariantSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_edit_tx"),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    resetEditDraft()
                                    isEditing = true
                                }
                            )
                        }

                        ReceiptQuickActionButton(
                            icon = Icons.Outlined.Share,
                            label = "Share",
                            tint = ZenithTheme.accentCyan,
                            containerColor = ZenithTheme.cardVariantSurface,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_share_tx"),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Zuppi Receipt: ${transaction.title}")
                                    putExtra(Intent.EXTRA_TEXT, buildShareSummary())
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Transaction"))
                                }.onFailure {
                                    copyToClipboard(context, "Zuppi Transaction", buildShareSummary(), "Details copied to clipboard")
                                }
                            }
                        )

                        ReceiptQuickActionButton(
                            icon = Icons.Outlined.ContentCopy,
                            label = "Copy",
                            tint = ZenithTheme.textPrimary,
                            containerColor = ZenithTheme.cardVariantSurface,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_copy_tx"),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copyToClipboard(context, "Zuppi Transaction", buildShareSummary(), "Transaction details copied")
                            }
                        )

                        if (isExpense) {
                            ReceiptQuickActionButton(
                                icon = Icons.Rounded.CallSplit,
                                label = "Split",
                                tint = ZenithTheme.accentPreset.swatchColor,
                                containerColor = ZenithTheme.cardVariantSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_split_tx"),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showBillSplitSheet = true
                                }
                            )
                        }

                        if (canModify) {
                            ReceiptQuickActionButton(
                                icon = Icons.Outlined.Delete,
                                label = "Delete",
                                tint = ZenithTheme.accentRed,
                                containerColor = ZenithTheme.accentRed.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_delete_modal_tx"),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }

                    if (!canModify && transaction.financeScope == FinanceScope.FAMILY) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ZenithTheme.cardVariantSurface,
                            border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "View-only: Added by ${familyAttribution?.createdByName ?: "a family member"}. Only the creator or a Family Admin can edit or delete.",
                                fontSize = 11.sp,
                                color = ZenithTheme.textSecondary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Grouped Digital Receipt Breakdown Card
                    Text(
                        text = "TRANSACTION DETAILS",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textSecondary,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ZenithTheme.cardVariantSurface.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                            if (cleanDisplayTitle != transaction.title.trim()) {
                                DetailItemRow(label = "Original Ref", value = transaction.title, icon = Icons.Default.Receipt)
                                HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                            }
                            DetailItemRow(label = "Category", value = transaction.category, icon = Icons.Default.Category)
                            if (transaction.customLabel.isNotBlank()) {
                                HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                                DetailItemRow(label = "Label", value = transaction.customLabel, icon = Icons.AutoMirrored.Filled.Label)
                            }
                            HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                            DetailItemRow(label = "Payment", value = transaction.paymentMethod, icon = Icons.Default.Payment)

                            if (!transaction.upiId.isNullOrBlank()) {
                                HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                                DetailItemRow(
                                    label = "UPI ID",
                                    value = transaction.upiId,
                                    icon = Icons.Default.AccountBalanceWallet,
                                    onCopy = {
                                        copyToClipboard(context, "UPI ID", transaction.upiId, "UPI ID copied")
                                    }
                                )
                            }
                            if (!transaction.upiTransactionId.isNullOrBlank()) {
                                HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                                DetailItemRow(
                                    label = "UTR / Ref",
                                    value = transaction.upiTransactionId,
                                    icon = Icons.Default.Tag,
                                    useTabular = true,
                                    onCopy = {
                                        copyToClipboard(context, "UTR Reference", transaction.upiTransactionId, "UTR reference copied")
                                    }
                                )
                            }

                            if (familyAttribution != null) {
                                val enteredDisp = if (familyAttribution.createdByLabel.isNotBlank()) {
                                    "${familyAttribution.createdByName} (${familyAttribution.createdByLabel})"
                                } else familyAttribution.createdByName
                                val paidDisp = if (familyAttribution.paidByLabel.isNotBlank()) {
                                    "${familyAttribution.paidByName} (${familyAttribution.paidByLabel})"
                                } else familyAttribution.paidByName
                                HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                                DetailItemRow(label = "Entered by", value = enteredDisp, icon = Icons.Default.Person)
                                HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                                DetailItemRow(label = "Paid by", value = paidDisp, icon = Icons.Default.AccountCircle)
                            }

                            HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.6f))
                            val synced = transaction.syncStatus == "SYNCED"
                            DetailItemRow(
                                label = "Sync Status",
                                value = when {
                                    synced -> "Cloud Synced"
                                    transaction.financeScope == FinanceScope.FAMILY -> "Pending Cloud Sync (Offline)"
                                    else -> "On-Device Storage"
                                },
                                icon = if (synced) Icons.Default.CloudDone else Icons.Default.Schedule
                            )
                        }
                    }

                    if (hasReceipt) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ZenithTheme.glassCardBg,
                            border = BorderStroke(1.dp, ZenithTheme.accentPurple.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ReceiptLong,
                                            contentDescription = null,
                                            tint = ZenithTheme.accentPurple,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "ATTACHED RECEIPT",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZenithTheme.accentPurple,
                                            letterSpacing = 0.9.sp
                                        )
                                    }

                                    if (!receiptState?.receiptNumber.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = ZenithTheme.cardVariantSurface
                                        ) {
                                            Text(
                                                text = "#${receiptState?.receiptNumber}",
                                                fontSize = 10.sp,
                                                color = ZenithTheme.textSecondary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }

                                val currentReceipt = receiptState
                                if (currentReceipt != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = currentReceipt.merchantName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.textPrimary
                                    )
                                    if (currentReceipt.receiptDate.isNotBlank()) {
                                        Text(
                                            text = "${currentReceipt.receiptDate} ${currentReceipt.receiptTime ?: ""}".trim(),
                                            fontSize = 11.sp,
                                            color = ZenithTheme.textSecondary
                                        )
                                    }
                                }

                                if (receiptItemsState.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    DashedReceiptDivider(color = ZenithTheme.borderColor)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "ITEMIZED BILL (${receiptItemsState.size} ITEMS)",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZenithTheme.textSecondary,
                                            letterSpacing = 0.5.sp
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = ZenithTheme.accentPreset.solidFill.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "1 Ledger Entry",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ZenithTheme.accentPreset.swatchColor,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))

                                    receiptItemsState.forEachIndexed { idx, item ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 3.5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${idx + 1}.",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ZenithTheme.textMuted,
                                                modifier = Modifier.width(22.dp),
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.name,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = ZenithTheme.textPrimary
                                                )
                                                Text(
                                                    text = "${formatQty(item.quantity)} × $currencySymbol${AmountFormatter.formatNumber(item.unitPrice, 2, numStyle)}",
                                                    fontSize = 10.sp,
                                                    color = ZenithTheme.textSecondary,
                                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                            Text(
                                                text = "$currencySymbol${AmountFormatter.formatNumber(item.totalPrice, 2, numStyle)}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ZenithTheme.textPrimary,
                                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    DashedReceiptDivider(color = ZenithTheme.borderColor)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val rState = receiptState
                                    if (rState != null) {
                                        if (rState.subtotal > 0) {
                                            ReceiptSummaryRow("Subtotal", "$currencySymbol${AmountFormatter.formatNumber(rState.subtotal, 2, numStyle)}")
                                        }
                                        if (rState.tax > 0) {
                                            ReceiptSummaryRow("Tax / GST", "+$currencySymbol${AmountFormatter.formatNumber(rState.tax, 2, numStyle)}")
                                        }
                                        if (rState.discount > 0) {
                                            ReceiptSummaryRow("Discount", "-$currencySymbol${AmountFormatter.formatNumber(rState.discount, 2, numStyle)}", ZenithTheme.accentGreen)
                                        }
                                    }
                                    ReceiptSummaryRow(
                                        "Bill Total",
                                        "$currencySymbol${AmountFormatter.formatNumber(rState?.total ?: transaction.amount, 2, numStyle)}",
                                        ZenithTheme.accentGreen
                                    )
                                }

                                if (!imageUriToDisplay.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    var inlineThumb by remember(imageUriToDisplay) { mutableStateOf<Bitmap?>(null) }
                                    LaunchedEffect(imageUriToDisplay) {
                                        inlineThumb = withContext(Dispatchers.IO) {
                                            runCatching {
                                                val uri = Uri.parse(imageUriToDisplay)
                                                if (Build.VERSION.SDK_INT >= 28) {
                                                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                                                    ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                                                        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                                        val maxSide = maxOf(info.size.width, info.size.height)
                                                        if (maxSide > 720) dec.setTargetSampleSize(maxSide / 720)
                                                    }
                                                } else {
                                                    @Suppress("DEPRECATION")
                                                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                                                }
                                            }.getOrNull()
                                        }
                                    }
                                    inlineThumb?.let { thumbBm ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(112.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .border(1.dp, ZenithTheme.borderColor, RoundedCornerShape(12.dp))
                                                .clickable { showImageViewerModal = true }
                                        ) {
                                            Image(
                                                bitmap = thumbBm.asImageBitmap(),
                                                contentDescription = "Bill photo preview",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color.Black.copy(alpha = 0.65f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = "Tap to zoom bill",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showFullReceiptModal = true },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(14.dp), tint = ZenithTheme.accentPurple)
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Full Voucher", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentPurple, maxLines = 1, softWrap = false)
                                    }

                                    if (!imageUriToDisplay.isNullOrBlank()) {
                                        OutlinedButton(
                                            onClick = { showImageViewerModal = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(14.dp), tint = ZenithTheme.accentGreen)
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("View Photo", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentGreen, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (transaction.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "NOTE",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textSecondary,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ZenithTheme.cardVariantSurface.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, ZenithTheme.borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = transaction.note,
                                fontSize = 13.sp,
                                color = ZenithTheme.textPrimary,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                } else {
                    Text(
                        text = "EDIT TRANSACTION",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (editType == TransactionType.EXPENSE) ZenithTheme.accentRed else ZenithTheme.accentGreen,
                        letterSpacing = 0.8.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ZenithTheme.cardVariantSurface, RoundedCornerShape(12.dp))
                            .padding(3.dp)
                    ) {
                        val isExp = editType == TransactionType.EXPENSE
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isExp) ZenithTheme.solidRed else Color.Transparent)
                                .clickable {
                                    editType = TransactionType.EXPENSE
                                    editErrorMessage = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Expense", fontWeight = FontWeight.Bold, color = if (isExp) Color.White else ZenithTheme.textSecondary, fontSize = 13.sp)
                        }

                        val isInc = editType == TransactionType.INCOME
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isInc) ZenithTheme.solidGreen else Color.Transparent)
                                .clickable {
                                    editType = TransactionType.INCOME
                                    editErrorMessage = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Income", fontWeight = FontWeight.Bold, color = if (isInc) Color.White else ZenithTheme.textSecondary, fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = {
                            editTitle = it
                            if (editErrorMessage != null) editErrorMessage = null
                        },
                        isError = editErrorMessage?.contains("title", ignoreCase = true) == true,
                        label = { Text("Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(onNext = { editAmountFocus.requestFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewOnFocus(editTitleBringIntoView)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = editAmountText,
                        onValueChange = { input ->
                            val normalized = input.replace(',', '.')
                            val clean = normalized.filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1) {
                                editAmountText = clean
                                if (editErrorMessage != null) editErrorMessage = null
                            }
                        },
                        isError = editErrorMessage?.contains("amount", ignoreCase = true) == true,
                        label = { Text("Amount ($currencySymbol)") },
                        shape = RoundedCornerShape(14.dp),
                        textStyle = LocalTextStyle.current.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.SemiBold),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(onNext = { editLabelFocus.requestFocus() }),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(editAmountFocus)
                            .bringIntoViewOnFocus(editAmountBringIntoView)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Category", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(categoryList) { cat ->
                            FilterChip(
                                colors = ZenithTheme.filterChipColors(),
                                border = ZenithTheme.filterChipBorder(selected = editCategory == cat),
                                selected = editCategory == cat,
                                onClick = {
                                    hasManuallySelectedCategory = true
                                    editCategory = cat
                                },
                                label = { Text(text = cat, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    PaymentMethodDropdown(
                        selectedMethod = editPaymentMethod,
                        onMethodSelected = { editPaymentMethod = it },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    ZenithDateTimePickerRow(
                        dateMillis = editDateMillis,
                        onDateMillisChange = { editDateMillis = it }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (transaction.financeScope == FinanceScope.FAMILY && familyMembers.isNotEmpty()) {
                        Text("Paid By", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textSecondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(familyMembers, key = { it.userId }) { member ->
                                val chipName = if (member.memberLabel.isNotBlank()) {
                                    "${member.avatarEmoji} ${member.displayName} (${member.memberLabel})"
                                } else {
                                    "${member.avatarEmoji} ${member.displayName}"
                                }
                                FilterChip(
                                    colors = ZenithTheme.filterChipColors(),
                                    border = ZenithTheme.filterChipBorder(selected = editPaidByUserId == member.userId),
                                    selected = editPaidByUserId == member.userId,
                                    onClick = { editPaidByUserId = member.userId },
                                    label = {
                                        Text(chipName, fontSize = 11.sp, maxLines = 1, softWrap = false)
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = editCustomLabel,
                        onValueChange = { editCustomLabel = it },
                        label = { Text("Custom Label (Optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(onNext = { editNoteFocus.requestFocus() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(editLabelFocus)
                            .bringIntoViewOnFocus(editLabelBringIntoView)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text("Note (Optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(editNoteFocus)
                            .bringIntoViewOnFocus(editNoteBringIntoView)
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Transaction?", fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary) },
            text = {
                Text(
                    text = "Are you sure you want to delete \"${transaction.title}\"? This transaction and its attached receipt details will be removed.",
                    color = ZenithTheme.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDelete(transaction)
                        showDeleteConfirm = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidRed)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
            containerColor = ZenithTheme.cardSurface,
            shape = RoundedCornerShape(22.dp)
        )
    }

    if (showFullReceiptModal) {
        FullReceiptViewerDialog(
            transaction = transaction,
            receipt = receiptState,
            items = receiptItemsState,
            currencySymbol = currencySymbol,
            numberFormatStyle = numStyle,
            onDismiss = { showFullReceiptModal = false }
        )
    }

    if (showImageViewerModal && !imageUriToDisplay.isNullOrBlank()) {
        ReceiptImageViewerDialog(
            imageUriString = imageUriToDisplay,
            onDismiss = { showImageViewerModal = false }
        )
    }

    if (showBillSplitSheet) {
        BillSplitSheet(
            title = cleanDisplayTitle,
            totalAmount = transaction.amount,
            currencySymbol = currencySymbol,
            onDismiss = { showBillSplitSheet = false }
        )
    }
}

@Composable
private fun DetailStatusPill(
    text: String,
    color: Color,
    icon: ImageVector
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.75.dp, color.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = text,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ReceiptQuickActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(0.75.dp, if (tint == ZenithTheme.accentRed) tint.copy(alpha = 0.30f) else ZenithTheme.borderColor),
        modifier = modifier
            .iosPressScale(interactionSource)
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DashedReceiptDivider(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 2f,
            pathEffect = dash
        )
    }
}

@Composable
private fun ReceiptSummaryRow(label: String, amount: String, color: Color = ZenithTheme.textPrimary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 11.5.sp, color = ZenithTheme.textSecondary)
        Text(
            text = amount,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun DetailItemRow(
    label: String,
    value: String,
    icon: ImageVector,
    useTabular: Boolean = false,
    onCopy: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(end = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ZenithTheme.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                fontSize = 12.5.sp,
                color = ZenithTheme.textSecondary,
                maxLines = 1
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Text(
                text = value,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textPrimary,
                textAlign = TextAlign.End,
                softWrap = true,
                lineHeight = 17.sp,
                style = if (useTabular) LocalTextStyle.current.copy(fontFeatureSettings = "tnum") else LocalTextStyle.current
            )
            if (onCopy != null) {
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy $label",
                        tint = ZenithTheme.accentCyan,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FullReceiptViewerDialog(
    transaction: TransactionEntity,
    receipt: ReceiptEntity?,
    items: List<ReceiptItemEntity>,
    currencySymbol: String,
    numberFormatStyle: NumberFormatStyle = ZenithTheme.numberFormat,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ZenithTheme.cardSurface,
            border = BorderStroke(1.dp, ZenithTheme.accentPurple.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RECEIPT VOUCHER",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.accentPurple,
                        letterSpacing = 1.4.sp
                    )

                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ZenithTheme.cardVariantSurface,
                    border = BorderStroke(1.dp, ZenithTheme.borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = receipt?.merchantName ?: transaction.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ZenithTheme.textPrimary,
                            textAlign = TextAlign.Center
                        )

                        if (!receipt?.receiptNumber.isNullOrBlank()) {
                            Text(
                                text = "Invoice: ${receipt?.receiptNumber}",
                                fontSize = 11.sp,
                                color = ZenithTheme.textSecondary,
                                modifier = Modifier.padding(top = 2.dp),
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }

                        Text(
                            text = "Date: ${receipt?.receiptDate?.ifBlank { "N/A" } ?: "N/A"} ${receipt?.receiptTime ?: ""}".trim(),
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )

                        Text(
                            text = "Payment: ${receipt?.paymentMethod ?: transaction.paymentMethod}",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary,
                            modifier = Modifier.padding(top = 2.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        DashedReceiptDivider(color = ZenithTheme.textMuted.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("ITEM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textSecondary)
                            Text("QTY × PRICE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textSecondary)
                            Text("TOTAL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textSecondary)
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (items.isNotEmpty()) {
                            items.forEach { itm ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = itm.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ZenithTheme.textPrimary,
                                        modifier = Modifier.weight(1.2f)
                                    )
                                    Text(
                                        text = "${formatQty(itm.quantity)} × $currencySymbol${AmountFormatter.formatNumber(itm.unitPrice, 2, numberFormatStyle)}",
                                        fontSize = 11.sp,
                                        color = ZenithTheme.textSecondary,
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                    Text(
                                        text = "$currencySymbol${AmountFormatter.formatNumber(itm.totalPrice, 2, numberFormatStyle)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ZenithTheme.textPrimary,
                                        modifier = Modifier.weight(0.8f),
                                        textAlign = TextAlign.End,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        } else {
                            val formattedTxAmt = AmountFormatter.formatNumber(transaction.amount, 2, numberFormatStyle)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(transaction.title, fontSize = 12.sp, color = ZenithTheme.textPrimary, modifier = Modifier.weight(1.2f))
                                Text("1 × $currencySymbol$formattedTxAmt", fontSize = 11.sp, color = ZenithTheme.textSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                Text("$currencySymbol$formattedTxAmt", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        DashedReceiptDivider(color = ZenithTheme.textMuted.copy(alpha = 0.55f))
                        Spacer(modifier = Modifier.height(10.dp))

                        val subtotal = receipt?.subtotal ?: transaction.amount
                        val tax = receipt?.tax ?: 0.0
                        val discount = receipt?.discount ?: 0.0
                        val total = receipt?.total ?: transaction.amount

                        ReceiptSummaryRow("Subtotal", "$currencySymbol${AmountFormatter.formatNumber(subtotal, 2, numberFormatStyle)}")
                        if (tax > 0) {
                            ReceiptSummaryRow("Tax / GST", "+$currencySymbol${AmountFormatter.formatNumber(tax, 2, numberFormatStyle)}")
                        }
                        if (discount > 0) {
                            ReceiptSummaryRow("Discount", "-$currencySymbol${AmountFormatter.formatNumber(discount, 2, numberFormatStyle)}", ZenithTheme.accentGreen)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("GRAND TOTAL", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = ZenithTheme.textPrimary)
                            Text(
                                text = "$currencySymbol${AmountFormatter.formatNumber(total, 2, numberFormatStyle)}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ZenithTheme.accentGreen,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "ZUPPI SECURE LEDGER VERIFIED",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textMuted,
                            letterSpacing = 1.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidIndigo)
                ) {
                    Text("Close Voucher", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ZenithTheme.onAccentFill)
                }
            }
        }
    }
}

@Composable
fun ReceiptImageViewerDialog(
    imageUriString: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember(imageUriString) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(imageUriString) { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(imageUriString) {
        loadFailed = false
        bitmap = null
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(imageUriString)
                if (Build.VERSION.SDK_INT >= 28) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ -> decoder.isMutableRequired = true }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            }.getOrNull()
        }
        if (loaded != null) {
            bitmap = loaded
        } else {
            loadFailed = true
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Receipt Photo",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (bitmap != null && scale > 1.01f) {
                        OutlinedButton(
                            onClick = {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text("Reset Zoom", fontSize = 11.sp)
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.18f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 68.dp, bottom = 52.dp, start = 16.dp, end = 16.dp)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            if (scale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val b = bitmap
                when {
                    b != null -> Image(
                        bitmap = b.asImageBitmap(),
                        contentDescription = "Original Receipt Image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                    loadFailed -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrokenImage,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Receipt image unavailable",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "The original photo may have been moved or removed.",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> CircularProgressIndicator(color = Color.White)
                }
            }

            Text(
                text = if (loadFailed) "Tap close to return" else "Pinch to Zoom • Drag to Pan",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
            )
        }
    }
}

private fun formatEditableAmount(amount: Double): String {
    return if (amount % 1.0 == 0.0) {
        amount.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", amount)
    }
}

private fun formatQty(qty: Double): String {
    return if (qty % 1.0 == 0.0) qty.toInt().toString() else String.format(Locale.US, "%.1f", qty)
}

private fun copyToClipboard(context: Context, label: String, text: String, toastMessage: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}
