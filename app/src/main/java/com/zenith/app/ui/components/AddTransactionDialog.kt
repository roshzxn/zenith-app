package com.zenith.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.CategoryEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.CategoryPredictionSource
import com.zenith.app.data.upi.MerchantCategoryRules
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.domain.FamilyAvatarCatalog
import com.zenith.app.domain.FamilyMemberInfo
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AddTransactionDialog(
    categories: List<CategoryEntity>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onAdd: (
        title: String,
        amount: Double,
        type: TransactionType,
        category: String,
        dateMillis: Long,
        note: String,
        paymentMethod: String
    ) -> Unit,
    familyMembers: List<FamilyMemberInfo> = emptyList(),
    currentUserId: String = "local_user_1",
    isFamilyMode: Boolean = false,
    onAddWithPaidBy: ((
        title: String,
        amount: Double,
        type: TransactionType,
        category: String,
        dateMillis: Long,
        note: String,
        paymentMethod: String,
        paidByUserId: String?
    ) -> Unit)? = null,
    onAddWithLabel: ((
        title: String,
        amount: Double,
        type: TransactionType,
        category: String,
        dateMillis: Long,
        note: String,
        paymentMethod: String,
        paidByUserId: String?,
        customLabel: String
    ) -> Unit)? = null,
    onAddCustomCategory: ((name: String, colorHex: String) -> Unit)? = null,
    defaultPaymentMethod: String = "UPI"
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var customLabelText by remember { mutableStateOf("") }
    var newCustomCategoryText by remember { mutableStateOf("") }
    var categorySearchQuery by remember { mutableStateOf("") }

    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var selectedCategory by remember { mutableStateOf("Food & Dining") }
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var hasManuallySelectedCategory by remember { mutableStateOf(false) }
    var autoDetectedSource by remember { mutableStateOf<CategoryPredictionSource?>(null) }
    var alternateSuggestion by remember { mutableStateOf<String?>(null) }
    var isAiRefiningCategory by remember { mutableStateOf(false) }

    var selectedPaymentMethod by remember(defaultPaymentMethod) {
        mutableStateOf(defaultPaymentMethod.ifBlank { "UPI" })
    }
    var selectedPaidByUserId by remember(currentUserId) {
        mutableStateOf(
            familyMembers.firstOrNull { it.userId == currentUserId }?.userId
                ?: familyMembers.firstOrNull()?.userId
                ?: currentUserId
        )
    }
    LaunchedEffect(familyMembers, currentUserId) {
        if (familyMembers.isNotEmpty() && familyMembers.none { it.userId == selectedPaidByUserId }) {
            selectedPaidByUserId = familyMembers.firstOrNull { it.userId == currentUserId }?.userId
                ?: familyMembers.first().userId
        }
    }
    var showCategoryPickerSheet by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val selectedDateFormatted = remember(selectedDateMillis) {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(selectedDateMillis))
    }
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val titleFocus = remember { FocusRequester() }
    val labelFocus = remember { FocusRequester() }
    val noteFocus = remember { FocusRequester() }

    val amountBring = remember { BringIntoViewRequester() }
    val titleBring = remember { BringIntoViewRequester() }
    val labelBring = remember { BringIntoViewRequester() }
    val noteBring = remember { BringIntoViewRequester() }

    val fullCategoryList = remember(categories) {
        val defaults = listOf(
            "Food & Dining" to Icons.Default.Restaurant,
            "Transportation" to Icons.Default.DirectionsCar,
            "Shopping" to Icons.Default.ShoppingBag,
            "Bills & Utilities" to Icons.Default.Receipt,
            "Entertainment" to Icons.Default.Movie,
            "Healthcare" to Icons.Default.MedicalServices,
            "Housing & Rent" to Icons.Default.Home,
            "Education" to Icons.Default.School,
            "Subscriptions" to Icons.Default.Subscriptions,
            "Personal Care" to Icons.Default.Spa,
            "Travel" to Icons.Default.Flight,
            "Investments" to Icons.Default.TrendingUp,
            "Salary & Income" to Icons.Default.Payments,
            "Freelance / Business" to Icons.Default.Work,
            "Other" to Icons.Default.Category
        )
        val extraCats = categories
            .filter { c -> defaults.none { it.first.equals(c.name, ignoreCase = true) } }
            .map { it.name to Icons.Default.Category }
        defaults + extraCats
    }
    val categoryNames = remember(fullCategoryList) { fullCategoryList.map { it.first } }

    // Real-time automatic category detection as user types expense/income title & note
    LaunchedEffect(title, note, selectedType, categoryNames) {
        val cleanTitle = title.trim()
        if (cleanTitle.length < 2) {
            autoDetectedSource = null
            alternateSuggestion = null
            isAiRefiningCategory = false
            return@LaunchedEffect
        }

        val local = UpiTransactionIntelligence.predictCategoryForTypedExpense(
            title = cleanTitle,
            note = note,
            type = selectedType,
            availableCategories = categoryNames
        )
        if (local.source != CategoryPredictionSource.DEFAULT) {
            if (!hasManuallySelectedCategory) {
                selectedCategory = local.category
                autoDetectedSource = local.source
                alternateSuggestion = null
            } else if (!local.category.equals(selectedCategory, ignoreCase = true)) {
                alternateSuggestion = local.category
            } else {
                alternateSuggestion = null
            }
            isAiRefiningCategory = false
            return@LaunchedEffect
        }

        if (cleanTitle.length >= 3) {
            delay(520L)
            isAiRefiningCategory = true
            val aiPred = UpiTransactionIntelligence.refineTypedCategoryWithAi(
                title = cleanTitle,
                note = note,
                type = selectedType,
                availableCategories = categoryNames
            )
            isAiRefiningCategory = false
            if (aiPred.source != CategoryPredictionSource.DEFAULT) {
                if (!hasManuallySelectedCategory) {
                    selectedCategory = aiPred.category
                    autoDetectedSource = aiPred.source
                    alternateSuggestion = null
                } else if (!aiPred.category.equals(selectedCategory, ignoreCase = true)) {
                    alternateSuggestion = aiPred.category
                }
            }
        }
    }

    val motionMs = ZenithTheme.motionSpec.durationMs(200)
    val isExpense = selectedType == TransactionType.EXPENSE
    val expenseBg by animateColorAsState(
        targetValue = if (isExpense) ZenithTheme.solidRed else Color.Transparent,
        animationSpec = tween(motionMs),
        label = "tx_expense_bg"
    )
    val incomeBg by animateColorAsState(
        targetValue = if (!isExpense) ZenithTheme.solidGreen else Color.Transparent,
        animationSpec = tween(motionMs),
        label = "tx_income_bg"
    )
    val activeAccentColor by animateColorAsState(
        targetValue = if (isExpense) ZenithTheme.accentRed else ZenithTheme.accentGreen,
        animationSpec = tween(motionMs),
        label = "tx_active_accent"
    )

    val parsedAmount = amountText.replace(',', '.').toDoubleOrNull() ?: 0.0
    val isValid = parsedAmount > 0.0 && title.isNotBlank() && !isSubmitting

    val quickCategoryChips = remember(selectedType, fullCategoryList, selectedCategory) {
        val prioritized = if (selectedType == TransactionType.INCOME) {
            listOf("Salary & Income", "Freelance / Business", "Investments", "Other")
        } else {
            listOf(
                "Food & Dining",
                "Shopping",
                "Transportation",
                "Bills & Utilities",
                "Entertainment",
                "Healthcare",
                "Subscriptions",
                "Other"
            )
        }
        val combined = (listOf(selectedCategory) + prioritized).distinct()
        combined.mapNotNull { name -> fullCategoryList.firstOrNull { it.first == name } }
    }

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        borderColor = activeAccentColor.copy(alpha = 0.35f),
        modifier = Modifier.testTag("add_transaction_dialog"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(activeAccentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isExpense) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = activeAccentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Add Transaction",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = if (isFamilyMode) "$selectedDateFormatted • Family Ledger" else selectedDateFormatted,
                            fontSize = 11.5.sp,
                            color = if (isFamilyMode) ZenithTheme.accentCyan else ZenithTheme.textSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ZenithTheme.cardVariantSurface)
                        .testTag("close_add_dialog")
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
        footer = {
            val saveColor = if (isExpense) ZenithTheme.solidRed else ZenithTheme.solidGreen
            val formattedBtnAmt = if (parsedAmount > 0) {
                if (parsedAmount % 1.0 == 0.0) " • $currencySymbol${parsedAmount.toInt()}"
                else " • $currencySymbol${String.format(Locale.US, "%.2f", parsedAmount)}"
            } else {
                ""
            }
            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    if (isValid && !isSubmitting) {
                        isSubmitting = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val cleanTitle = title.trim()
                        val cleanLabel = customLabelText.trim()
                        MerchantCategoryRules.learn(cleanTitle, null, selectedCategory)
                        when {
                            onAddWithLabel != null -> {
                                onAddWithLabel.invoke(
                                    cleanTitle,
                                    parsedAmount,
                                    selectedType,
                                    selectedCategory,
                                    selectedDateMillis,
                                    note.trim(),
                                    selectedPaymentMethod,
                                    if (isFamilyMode) selectedPaidByUserId else null,
                                    cleanLabel
                                )
                            }
                            onAddWithPaidBy != null -> {
                                onAddWithPaidBy.invoke(
                                    cleanTitle,
                                    parsedAmount,
                                    selectedType,
                                    selectedCategory,
                                    selectedDateMillis,
                                    note.trim(),
                                    selectedPaymentMethod,
                                    if (isFamilyMode) selectedPaidByUserId else null
                                )
                            }
                            else -> {
                                onAdd(
                                    cleanTitle,
                                    parsedAmount,
                                    selectedType,
                                    selectedCategory,
                                    selectedDateMillis,
                                    note.trim(),
                                    selectedPaymentMethod
                                )
                            }
                        }
                    }
                },
                enabled = isValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_transaction_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = saveColor,
                    disabledContainerColor = saveColor.copy(alpha = 0.38f),
                    contentColor = Color.White,
                    disabledContentColor = Color.White.copy(alpha = 0.7f)
                )
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = (if (isExpense) "Save Expense" else "Save Income") + formattedBtnAmt,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    ) {
        // 1. Expense / Income Animated Segmented Switch
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ZenithTheme.cardVariantSurface,
            border = BorderStroke(1.dp, ZenithTheme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(expenseBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedType = TransactionType.EXPENSE
                            if (!hasManuallySelectedCategory && selectedCategory == "Salary & Income") {
                                selectedCategory = "Food & Dining"
                            }
                        }
                        .testTag("type_expense_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = if (isExpense) Color.White else ZenithTheme.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Expense",
                            fontWeight = FontWeight.Bold,
                            color = if (isExpense) Color.White else ZenithTheme.textSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }

                val isIncome = !isExpense
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(incomeBg)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedType = TransactionType.INCOME
                            if (!hasManuallySelectedCategory && selectedCategory == "Food & Dining") {
                                selectedCategory = "Salary & Income"
                            }
                        }
                        .testTag("type_income_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = if (isIncome) Color.White else ZenithTheme.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Income",
                            fontWeight = FontWeight.Bold,
                            color = if (isIncome) Color.White else ZenithTheme.textSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. Hero Amount Input (Numeric Decimal Keyboard)
        OutlinedTextField(
            value = amountText,
            onValueChange = { input ->
                val normalized = input.replace(',', '.')
                val clean = normalized.filter { it.isDigit() || it == '.' }
                if (clean.count { it == '.' } <= 1) {
                    amountText = clean
                }
            },
            label = { Text("Amount ($currencySymbol)") },
            placeholder = {
                Text(
                    "0.00",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textMuted
                )
            },
            prefix = {
                Text(
                    text = "$currencySymbol ",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = activeAccentColor
                )
            },
            textStyle = TextStyle(
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ZenithTheme.textPrimary
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { titleFocus.requestFocus() }
            ),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = activeAccentColor,
                unfocusedBorderColor = ZenithTheme.borderColor,
                focusedContainerColor = ZenithTheme.cardVariantSurface,
                unfocusedContainerColor = ZenithTheme.cardVariantSurface,
                focusedTextColor = ZenithTheme.textPrimary,
                unfocusedTextColor = ZenithTheme.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus(amountBring)
                .testTag("add_transaction_amount_field"),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 3. Title / Description Input (Auto-detects category on typing)
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title / Description") },
            placeholder = { Text("e.g. Swiggy Lunch, Uber, Salary", color = ZenithTheme.textMuted) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.EditNote,
                    contentDescription = null,
                    tint = ZenithTheme.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (title.isNotEmpty()) {
                    IconButton(onClick = { title = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear title", tint = ZenithTheme.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { labelFocus.requestFocus() }
            ),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ZenithTheme.accentGreen,
                unfocusedBorderColor = ZenithTheme.borderColor,
                focusedContainerColor = ZenithTheme.cardVariantSurface,
                unfocusedContainerColor = ZenithTheme.cardVariantSurface,
                focusedTextColor = ZenithTheme.textPrimary,
                unfocusedTextColor = ZenithTheme.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(titleFocus)
                .bringIntoViewOnFocus(titleBring)
                .testTag("add_transaction_title_field"),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 4. Category Section with Auto-Detected Status & Quick Navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Category",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textSecondary
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedVisibility(visible = isAiRefiningCategory || (autoDetectedSource != null && !hasManuallySelectedCategory)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ZenithTheme.accentCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("badge_auto_detected_category")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isAiRefiningCategory) {
                                CircularProgressIndicator(modifier = Modifier.size(10.dp), strokeWidth = 1.5.dp, color = ZenithTheme.accentCyan)
                                Text("Detecting...", fontSize = 10.sp, color = ZenithTheme.accentCyan)
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(11.dp))
                                Text(
                                    text = when (autoDetectedSource) {
                                        CategoryPredictionSource.AI_MODEL -> "AI Detected"
                                        CategoryPredictionSource.LEARNED_RULE -> "Learned"
                                        else -> "Auto-detected"
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.accentCyan
                                )
                            }
                        }
                    }
                }

                if (alternateSuggestion != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ZenithTheme.accentIndigo.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ZenithTheme.accentIndigo.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedCategory = alternateSuggestion!!
                                hasManuallySelectedCategory = false
                                alternateSuggestion = null
                            }
                    ) {
                        Text(
                            text = "Switch to $alternateSuggestion",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.accentIndigo,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Main Category Card Selector
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ZenithTheme.cardVariantSurface,
            border = BorderStroke(1.dp, ZenithTheme.borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { showCategoryPickerSheet = true }
                .testTag("category_picker_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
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
                            .background(ZenithTheme.accentGreen.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val catIcon = fullCategoryList.firstOrNull { it.first == selectedCategory }?.second ?: Icons.Default.Category
                        Icon(catIcon, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(16.dp))
                    }

                    Text(
                        text = selectedCategory,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("All", fontSize = 12.sp, color = ZenithTheme.accentGreen, fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Quick-tap horizontal category icon strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_category_strip")
        ) {
            items(quickCategoryChips, key = { it.first }) { (catName, catIcon) ->
                val isSelected = selectedCategory == catName
                val chipBg by animateColorAsState(
                    targetValue = if (isSelected) ZenithTheme.accentGreen.copy(alpha = 0.18f) else ZenithTheme.cardVariantSurface,
                    label = "qcat_bg_$catName"
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = chipBg,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) ZenithTheme.accentGreen else ZenithTheme.borderColor
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            hasManuallySelectedCategory = true
                            selectedCategory = catName
                            alternateSuggestion = null
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = catIcon,
                            contentDescription = null,
                            tint = if (isSelected) ZenithTheme.accentGreen else ZenithTheme.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = catName,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) ZenithTheme.textPrimary else ZenithTheme.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 4b. Date & Time Selector
        ZenithDateTimePickerRow(
            dateMillis = selectedDateMillis,
            onDateMillisChange = { selectedDateMillis = it }
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 5. Payment Method Dropdown
        PaymentMethodDropdown(
            selectedMethod = selectedPaymentMethod,
            onMethodSelected = { selectedPaymentMethod = it },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 6. Family Paid By (if Family Mode)
        if (isFamilyMode && familyMembers.isNotEmpty()) {
            Text(
                text = if (selectedType == TransactionType.EXPENSE) "Paid by" else "Received by",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp, start = 2.dp)
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paid_by_row")
            ) {
                items(familyMembers, key = { it.userId }) { member ->
                    val chipLabel = if (member.memberLabel.isNotBlank()) {
                        "${member.avatarEmoji} ${member.displayName} (${member.memberLabel})"
                    } else {
                        "${member.avatarEmoji} ${member.displayName}"
                    }
                    FilterChip(
                        colors = ZenithTheme.filterChipColors(),
                        border = ZenithTheme.filterChipBorder(selected = selectedPaidByUserId == member.userId),
                        selected = selectedPaidByUserId == member.userId,
                        onClick = { selectedPaidByUserId = member.userId },
                        modifier = Modifier.testTag("paid_by_chip_${member.userId}"),
                        label = {
                            Text(
                                chipLabel,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // 7. Label Row (Fixed clipping with compact scrollable pill strip + scroll cue)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp, start = 2.dp, end = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Label (Optional)",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZenithTheme.textSecondary
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Swipe", fontSize = 10.sp, color = ZenithTheme.textMuted)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = ZenithTheme.textMuted, modifier = Modifier.size(11.dp))
            }
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 2.dp, end = 28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("label_suggestions_row")
            ) {
                items(FamilyAvatarCatalog.EXPENSE_LABEL_SUGGESTIONS) { preset ->
                    val isSelected = customLabelText.equals(preset, ignoreCase = true)
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) ZenithTheme.accentIndigo.copy(alpha = 0.22f) else ZenithTheme.cardVariantSurface,
                        label = "label_chip_bg_$preset"
                    )
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = chipBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) ZenithTheme.accentIndigo else ZenithTheme.borderColor
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                customLabelText = if (isSelected) "" else preset
                            }
                    ) {
                        Text(
                            text = preset,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) ZenithTheme.textPrimary else ZenithTheme.textSecondary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Soft right-edge scroll fade indicator
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(22.dp)
                    .height(34.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, ZenithTheme.cardSurface)
                        )
                    )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = customLabelText,
            onValueChange = { customLabelText = it },
            label = { Text("Custom Label / Tag") },
            placeholder = { Text("e.g. Urgent, Shared, Reimbursable", color = ZenithTheme.textMuted) },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { noteFocus.requestFocus() }
            ),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ZenithTheme.accentIndigo,
                unfocusedBorderColor = ZenithTheme.borderColor,
                focusedContainerColor = ZenithTheme.cardVariantSurface,
                unfocusedContainerColor = ZenithTheme.cardVariantSurface,
                focusedTextColor = ZenithTheme.textPrimary,
                unfocusedTextColor = ZenithTheme.textPrimary
            ),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(labelFocus)
                .bringIntoViewOnFocus(labelBring)
                .testTag("input_tx_custom_label")
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 8. Note Field (Expandable multi-line friendly)
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Note (Optional)") },
            placeholder = { Text("Additional details or receipt note...", color = ZenithTheme.textMuted) },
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
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ZenithTheme.accentGreen,
                unfocusedBorderColor = ZenithTheme.borderColor,
                focusedContainerColor = ZenithTheme.cardVariantSurface,
                unfocusedContainerColor = ZenithTheme.cardVariantSurface,
                focusedTextColor = ZenithTheme.textPrimary,
                unfocusedTextColor = ZenithTheme.textPrimary
            ),
            minLines = 1,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(noteFocus)
                .bringIntoViewOnFocus(noteBring)
        )
    }

    if (showCategoryPickerSheet) {
        val filteredCategories = remember(fullCategoryList, categorySearchQuery) {
            val q = categorySearchQuery.trim()
            if (q.isBlank()) fullCategoryList
            else fullCategoryList.filter { it.first.contains(q, ignoreCase = true) }
        }
        ModalBottomSheet(
            onDismissRequest = {
                categorySearchQuery = ""
                showCategoryPickerSheet = false
            },
            containerColor = ZenithTheme.cardSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Select Category",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = categorySearchQuery,
                    onValueChange = { categorySearchQuery = it },
                    placeholder = { Text("Search categories...", fontSize = 13.sp, color = ZenithTheme.textMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = ZenithTheme.textSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (onAddCustomCategory != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newCustomCategoryText,
                            onValueChange = { newCustomCategoryText = it },
                            label = { Text("New Custom Category") },
                            placeholder = { Text("e.g. Pets, Gifts") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val cleanCat = newCustomCategoryText.trim()
                                if (cleanCat.isNotBlank()) {
                                    onAddCustomCategory.invoke(cleanCat, "#10B981")
                                    hasManuallySelectedCategory = true
                                    selectedCategory = cleanCat
                                    alternateSuggestion = null
                                    newCustomCategoryText = ""
                                    categorySearchQuery = ""
                                    showCategoryPickerSheet = false
                                }
                            },
                            enabled = newCustomCategoryText.trim().isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen)
                        ) {
                            Text("Add", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 320.dp)
                ) {
                    items(filteredCategories) { (catName, icon) ->
                        val isSelected = selectedCategory == catName
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) ZenithTheme.accentGreen.copy(alpha = 0.18f) else ZenithTheme.cardVariantSurface,
                            border = BorderStroke(1.dp, if (isSelected) ZenithTheme.accentGreen else ZenithTheme.borderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    hasManuallySelectedCategory = true
                                    selectedCategory = catName
                                    alternateSuggestion = null
                                    categorySearchQuery = ""
                                    showCategoryPickerSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, contentDescription = null, tint = if (isSelected) ZenithTheme.accentGreen else ZenithTheme.textSecondary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = catName,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) ZenithTheme.accentGreen else ZenithTheme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ZenithDateTimePickerRow(
    dateMillis: Long,
    onDateMillisChange: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateLabel = remember(dateMillis) {
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(dateMillis))
    }
    val timeLabel = remember(dateMillis) {
        SimpleDateFormat("hh:mm a", Locale.US).format(Date(dateMillis))
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Date & Time",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ZenithTheme.textSecondary,
            modifier = Modifier.padding(bottom = 6.dp, start = 2.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ZenithTheme.cardVariantSurface,
                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                modifier = Modifier
                    .weight(1.35f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showDatePicker = true }
                    .testTag("btn_pick_tx_date")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = ZenithTheme.accentIndigo,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = dateLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ZenithTheme.cardVariantSurface,
                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showTimePicker = true }
                    .testTag("btn_pick_tx_time")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = ZenithTheme.accentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = timeLabel,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val currentCal = remember(dateMillis) { Calendar.getInstance().apply { timeInMillis = dateMillis } }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtc = datePickerState.selectedDateMillis
                        if (pickedUtc != null) {
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val merged = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, currentCal.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, currentCal.get(Calendar.MINUTE))
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            onDateMillisChange(merged.timeInMillis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Set Date", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val currentCal = remember(dateMillis) { Calendar.getInstance().apply { timeInMillis = dateMillis } }
        val timePickerState = rememberTimePickerState(
            initialHour = currentCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = currentCal.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time", fontWeight = FontWeight.Bold) },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val merged = Calendar.getInstance().apply {
                            timeInMillis = dateMillis
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        onDateMillisChange(merged.timeInMillis)
                        showTimePicker = false
                    }
                ) {
                    Text("Set Time", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
