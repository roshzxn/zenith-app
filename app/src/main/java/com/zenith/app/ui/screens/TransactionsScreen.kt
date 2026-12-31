package com.zenith.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.domain.FinancialMode
import com.zenith.app.ui.components.CleanCard
import com.zenith.app.ui.components.TransactionDetailModal
import com.zenith.app.ui.components.TransactionItemCard
import com.zenith.app.ui.theme.ZenithTheme
import com.zenith.app.ui.viewmodel.CashFlowUiState
import java.util.*

private val ACTIVITY_HEADER_FMT = ThreadLocal.withInitial {
    java.text.SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault())
}

@Immutable
private data class GroupedTransactionSection(
    val dateHeader: String,
    val dayExpense: Double,
    val transactions: List<TransactionEntity>
)

@Composable
fun TransactionsScreen(
    state: CashFlowUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterTypeChange: (TransactionType?) -> Unit,
    onFilterCategoryChange: (String?) -> Unit,
    onDeleteTransaction: (TransactionEntity) -> Unit,
    onOpenAddTransaction: () -> Unit,
    onOpenVoiceAssistant: (() -> Unit)? = null,
    onUpdateTransaction: ((TransactionEntity) -> Unit)? = null,
    canModifyTransaction: (TransactionEntity) -> Boolean = { true },
    onUpdateFamilyTransaction: ((TransactionEntity, String?) -> Unit)? = null,
    onSelectMemberFilter: ((String?) -> Unit)? = null,
    onSelectLabelFilter: ((String?) -> Unit)? = null,
    bottomContentPadding: Dp = 116.dp
) {
    var selectedTransactionForDetails by remember { mutableStateOf<TransactionEntity?>(null) }
    var transactionToDelete by remember { mutableStateOf<TransactionEntity?>(null) }
    var selectedDateRange by remember { mutableStateOf("ALL") }
    val listState = rememberLazyListState()
    val openTransactionDetails = remember { { tx: TransactionEntity -> selectedTransactionForDetails = tx } }

    val distinctCategories = remember(state.categories) {
        state.categories.distinctBy { it.name.trim() }
    }
    val distinctCustomLabels = remember(state.allTransactions) {
        state.allTransactions.mapNotNull { it.customLabel.trim().takeIf(String::isNotBlank) }.distinct()
    }

    val filteredTransactions = remember(state.transactions, selectedDateRange) {
        if (selectedDateRange == "ALL") {
            state.transactions
        } else {
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val (startMillis, endMillis) = when (selectedDateRange) {
                "TODAY" -> {
                    val start = cal.timeInMillis
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                    start to cal.timeInMillis
                }
                "THIS_WEEK" -> {
                    cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                    val start = cal.timeInMillis
                    cal.add(Calendar.WEEK_OF_YEAR, 1)
                    start to cal.timeInMillis
                }
                "THIS_MONTH" -> {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    val start = cal.timeInMillis
                    cal.add(Calendar.MONTH, 1)
                    start to cal.timeInMillis
                }
                else -> 0L to Long.MAX_VALUE
            }
            state.transactions.filter { tx -> tx.dateMillis in startMillis until endMillis }
        }
    }

    val filteredTotals = remember(filteredTransactions) {
        var inc = 0.0
        var exp = 0.0
        filteredTransactions.forEach { tx ->
            if (tx.type == TransactionType.INCOME) inc += tx.amount else exp += tx.amount
        }
        inc to exp
    }

    val groupedSections = remember(filteredTransactions) {
        if (filteredTransactions.isEmpty()) {
            emptyList()
        } else {
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val todayStart = cal.timeInMillis
            val tomorrowStart = todayStart + 86_400_000L
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val yesterdayStart = cal.timeInMillis
            val fmt = ACTIVITY_HEADER_FMT.get()!!

            val grouped = LinkedHashMap<String, MutableList<TransactionEntity>>()
            val dayExpenses = HashMap<String, Double>()
            filteredTransactions.forEach { tx ->
                val millis = tx.dateMillis
                val header = when {
                    millis >= todayStart && millis < tomorrowStart -> "Today"
                    millis >= yesterdayStart && millis < todayStart -> "Yesterday"
                    else -> fmt.format(Date(millis))
                }
                grouped.getOrPut(header) { ArrayList() }.add(tx)
                if (tx.type == TransactionType.EXPENSE) {
                    dayExpenses[header] = (dayExpenses[header] ?: 0.0) + tx.amount
                }
            }
            grouped.entries.map { (header, list) ->
                GroupedTransactionSection(
                    dateHeader = header,
                    dayExpense = dayExpenses[header] ?: 0.0,
                    transactions = list
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // --- 1. COMPACT TOP HEADER BAR (Always reachable without covering rows) ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Activity",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ZenithTheme.textPrimary
                )
                Text(
                    text = if (state.activeMode == FinancialMode.FAMILY && state.activeFamily != null) {
                        val n = filteredTransactions.size
                        "${state.activeFamily.avatarEmoji} ${state.activeFamily.name} • $n ${if (n == 1) "entry" else "entries"}"
                    } else {
                        val n = filteredTransactions.size
                        "$n ${if (n == 1) "record" else "records"} • Tap for details"
                    },
                    fontSize = 12.sp,
                    color = if (state.activeMode == FinancialMode.FAMILY) ZenithTheme.accentCyan else ZenithTheme.textSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onOpenVoiceAssistant != null) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = ZenithTheme.accentIndigo.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, ZenithTheme.accentIndigo.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable { onOpenVoiceAssistant.invoke() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Mic,
                                contentDescription = "Voice Entry",
                                tint = ZenithTheme.accentIndigo,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = ZenithTheme.solidGreen,
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .clickable { onOpenAddTransaction() }
                        .testTag("fab_add_transaction")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add Transaction",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Add",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // --- 2. UNIFIED SCROLLABLE FEED (Search, Filters, Categories scroll cleanly with transactions) ---
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(top = 6.dp, bottom = bottomContentPadding)
        ) {
            item(key = "activity_search", contentType = "search") {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text(
                            text = "Search title, category, method or note...",
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = ZenithTheme.textSecondary)
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = ZenithTheme.textSecondary)
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = ZenithTheme.borderColor,
                        focusedBorderColor = ZenithTheme.solidGreen,
                        unfocusedContainerColor = ZenithTheme.cardSurface,
                        focusedContainerColor = ZenithTheme.cardSurface,
                        focusedTextColor = ZenithTheme.textPrimary,
                        unfocusedTextColor = ZenithTheme.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_transactions_input"),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            item(key = "activity_type_chips", contentType = "filter_bar") {
                val hasActiveFilters = state.searchQuery.isNotBlank() ||
                    state.selectedFilterType != null ||
                    selectedDateRange != "ALL" ||
                    state.selectedFilterCategory != null ||
                    state.selectedFilterMemberId != null ||
                    state.selectedFilterLabel != null

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ZenithTheme.cardVariantSurface)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf(
                            Triple(null, "All", "filter_all_chip"),
                            Triple(TransactionType.EXPENSE, "Expenses", "filter_expense_chip"),
                            Triple(TransactionType.INCOME, "Income", "filter_income_chip")
                        ).forEach { (type, label, tag) ->
                            val isSelected = state.selectedFilterType == type
                            val activeBg = when (type) {
                                TransactionType.EXPENSE -> ZenithTheme.solidRed
                                TransactionType.INCOME -> ZenithTheme.solidGreen
                                null -> ZenithTheme.solidIndigo
                            }
                            val activeFg = when (type) {
                                null -> ZenithTheme.onAccentFill
                                else -> Color.White
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(if (isSelected) activeBg else Color.Transparent)
                                    .clickable { onFilterTypeChange(type) }
                                    .testTag(tag),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) activeFg else ZenithTheme.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (hasActiveFilters) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ZenithTheme.cardSurface,
                            border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSearchQueryChange("")
                                    onFilterTypeChange(null)
                                    selectedDateRange = "ALL"
                                    onFilterCategoryChange(null)
                                    onSelectMemberFilter?.invoke(null)
                                    onSelectLabelFilter?.invoke(null)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Clear,
                                    contentDescription = "Reset Filters",
                                    tint = ZenithTheme.accentAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Reset",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZenithTheme.textPrimary
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            item(key = "activity_date_chips", contentType = "filter_bar") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val dateRanges = listOf(
                        "ALL" to "All Time",
                        "THIS_MONTH" to "This Month",
                        "THIS_WEEK" to "This Week",
                        "TODAY" to "Today"
                    )
                    items(dateRanges, key = { it.first }) { (key, label) ->
                        val isSelected = selectedDateRange == key
                        ActivityCompactPill(
                            label = label,
                            selected = isSelected,
                            onClick = { selectedDateRange = key }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            item(key = "activity_category_chips", contentType = "filter_bar") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        ActivityCompactPill(
                            label = "All Categories",
                            selected = state.selectedFilterCategory == null,
                            onClick = { onFilterCategoryChange(null) }
                        )
                    }
                    items(distinctCategories, key = { "cat_${it.name}" }) { cat ->
                        val isSelected = state.selectedFilterCategory == cat.name
                        ActivityCompactPill(
                            label = cat.name,
                            selected = isSelected,
                            onClick = {
                                if (isSelected) onFilterCategoryChange(null)
                                else onFilterCategoryChange(cat.name)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (state.activeMode == FinancialMode.FAMILY && state.activeFamilyMembers.isNotEmpty() && onSelectMemberFilter != null) {
                item(key = "activity_family_member_chips", contentType = "filter_bar") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            ActivityCompactPill(
                                label = "All Members",
                                selected = state.selectedFilterMemberId == null,
                                onClick = { onSelectMemberFilter(null) }
                            )
                        }
                        items(state.activeFamilyMembers, key = { "mem_${it.userId}" }) { member ->
                            val selected = state.selectedFilterMemberId == member.userId
                            val labelTxt = if (member.memberLabel.isNotBlank()) {
                                "${member.avatarEmoji} ${member.displayName} (${member.memberLabel})"
                            } else {
                                "${member.avatarEmoji} ${member.displayName}"
                            }
                            ActivityCompactPill(
                                label = labelTxt,
                                selected = selected,
                                onClick = {
                                    onSelectMemberFilter(if (selected) null else member.userId)
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            if (distinctCustomLabels.isNotEmpty() && onSelectLabelFilter != null) {
                item(key = "activity_custom_label_chips", contentType = "filter_bar") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            ActivityCompactPill(
                                label = "All Labels",
                                selected = state.selectedFilterLabel == null,
                                onClick = { onSelectLabelFilter(null) }
                            )
                        }
                        items(distinctCustomLabels, key = { "lbl_$it" }) { lbl ->
                            val selected = state.selectedFilterLabel.equals(lbl, ignoreCase = true)
                            ActivityCompactPill(
                                label = "#$lbl",
                                selected = selected,
                                onClick = { onSelectLabelFilter(if (selected) null else lbl) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            if (filteredTransactions.isEmpty()) {
                item(key = "activity_empty", contentType = "empty_state") {
                    CleanCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        backgroundColor = ZenithTheme.cardGlassBackground
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            com.zenith.app.ui.components.live.ZuppiMascot(
                                sessionState = com.zenith.app.data.ai.live.LiveSessionState.Idle,
                                userAudioLevel = 0f,
                                modelAudioLevel = 0f,
                                size = 78.dp,
                                showRing = false
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No transactions found",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary
                            )
                            Text(
                                text = if (state.searchQuery.isNotBlank() || selectedDateRange != "ALL" || state.selectedFilterCategory != null) {
                                    "Try clearing filters to see more results."
                                } else {
                                    "Your financial activity will appear here."
                                },
                                fontSize = 12.sp,
                                color = ZenithTheme.textSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onOpenAddTransaction,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen)
                            ) {
                                Text("Add Transaction", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                            }
                        }
                    }
                }
            } else {
                item(key = "activity_filtered_summary", contentType = "filtered_summary") {
                    val (filteredIn, filteredOut) = filteredTotals
                    val numFmt = ZenithTheme.numberFormat
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ZenithTheme.cardSurface,
                        border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (state.isBalanceHidden) "In: ${state.currencySymbol}••••"
                                else "In: +${state.currencySymbol}${com.zenith.app.data.util.AmountFormatter.formatNumber(filteredIn, 0, numFmt)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentGreen
                            )
                            Text(
                                text = "${filteredTransactions.size} ${if (filteredTransactions.size == 1) "entry" else "entries"}",
                                fontSize = 11.sp,
                                color = ZenithTheme.textMuted
                            )
                            Text(
                                text = if (state.isBalanceHidden) "Out: ${state.currencySymbol}••••"
                                else "Out: -${state.currencySymbol}${com.zenith.app.data.util.AmountFormatter.formatNumber(filteredOut, 0, numFmt)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentRed
                            )
                        }
                    }
                }
                groupedSections.forEach { section ->
                    val dateHeader = section.dateHeader
                    val dayExpense = section.dayExpense
                    val txList = section.transactions
                    item(key = "header_$dateHeader", contentType = "date_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateHeader,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textSecondary,
                                letterSpacing = 0.5.sp
                            )
                            if (dayExpense > 0) {
                                Text(
                                    text = if (state.isBalanceHidden) {
                                        "Spent: -${state.currencySymbol}••••"
                                    } else {
                                        "Spent: -${state.currencySymbol}${com.zenith.app.data.util.AmountFormatter.formatNumber(dayExpense, 0, ZenithTheme.numberFormat)}"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZenithTheme.accentRed
                                )
                            }
                        }
                    }

                    items(
                        items = txList,
                        key = { "tx_${it.id}" },
                        contentType = { "tx_item" }
                    ) { tx ->
                        com.zenith.app.ui.components.SwipeableTransactionRow(
                            txId = tx.id,
                            canDelete = canModifyTransaction(tx),
                            transactionTitle = tx.title,
                            formattedAmount = "${state.currencySymbol}${AmountFormatter.formatNumber(tx.amount, 2, ZenithTheme.numberFormat)}",
                            onOpenDetails = { openTransactionDetails(tx) },
                            onDelete = { onDeleteTransaction(tx) }
                        ) {
                            TransactionItemCard(
                                transaction = tx,
                                currencySymbol = state.currencySymbol,
                                isMasked = state.isBalanceHidden,
                                familyAttribution = tx.serverId?.let { state.txAttributionByServerId[it] },
                                onClick = openTransactionDetails,
                                onLongClick = openTransactionDetails
                            )
                        }
                    }
                }
            }
            item(key = "activity_bottom_spacer", contentType = "spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    selectedTransactionForDetails?.let { tx ->
        val attr = tx.serverId?.let { state.txAttributionByServerId[it] }
        TransactionDetailModal(
            transaction = tx,
            currencySymbol = state.currencySymbol,
            onDismiss = { selectedTransactionForDetails = null },
            onDelete = {
                onDeleteTransaction(it)
                selectedTransactionForDetails = null
            },
            onUpdate = { updated ->
                onUpdateTransaction?.invoke(updated)
                selectedTransactionForDetails = null
            },
            familyAttribution = attr,
            canModify = canModifyTransaction(tx),
            familyMembers = if (state.activeMode == FinancialMode.FAMILY) state.activeFamilyMembers else emptyList(),
            availableCategories = state.categories,
            onUpdateWithPaidBy = { updated, paidById ->
                if (onUpdateFamilyTransaction != null) {
                    onUpdateFamilyTransaction.invoke(updated, paidById)
                } else {
                    onUpdateTransaction?.invoke(updated)
                }
                selectedTransactionForDetails = null
            }
        )
    }

    transactionToDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            title = { Text("Delete Transaction", color = ZenithTheme.textPrimary) },
            text = {
                Text(
                    "Are you sure you want to delete '${tx.title}' (${state.currencySymbol}${com.zenith.app.data.util.AmountFormatter.formatNumber(tx.amount, 2, ZenithTheme.numberFormat)})?",
                    color = ZenithTheme.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTransaction(tx)
                        transactionToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidRed)
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { transactionToDelete = null }) {
                    Text("Cancel", color = ZenithTheme.textSecondary)
                }
            },
            containerColor = ZenithTheme.cardSurface,
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@Composable
private fun ActivityCompactPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(11.dp),
        color = if (selected) ZenithTheme.accentIndigo.copy(alpha = 0.18f) else ZenithTheme.cardSurface,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (selected) ZenithTheme.accentIndigo.copy(alpha = 0.45f) else ZenithTheme.borderColor
        ),
        modifier = Modifier
            .height(35.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) ZenithTheme.accentIndigo else ZenithTheme.textSecondary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
