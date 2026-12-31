package com.zenith.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.upi.CategoryPredictionSource
import com.zenith.app.data.upi.UpiTransactionIntelligence
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.delay

/**
 * Shared personal category fields with real-time auto-categorization used across UPI entry points.
 */
@Composable
fun UpiTransactionFields(
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
    purpose: String,
    availableCategories: List<String> = emptyList(),
    hasManuallySelected: Boolean = false,
    onManualCategorySelected: ((String) -> Unit)? = null
) {
    val categoryList = remember(availableCategories) {
        if (availableCategories.isNotEmpty()) {
            availableCategories
        } else {
            listOf(
                "Food & Dining",
                "Shopping",
                "Transportation",
                "Bills & Utilities",
                "Entertainment",
                "Healthcare",
                "Housing & Rent",
                "Education",
                "Subscriptions",
                "Personal Care",
                "Travel",
                "Investments",
                "Other"
            )
        }
    }

    var livePrediction by remember(purpose) {
        mutableStateOf(
            UpiTransactionIntelligence.predictCategoryForTypedExpense(
                title = purpose,
                type = TransactionType.EXPENSE,
                availableCategories = categoryList
            )
        )
    }

    LaunchedEffect(purpose, categoryList) {
        val local = UpiTransactionIntelligence.predictCategoryForTypedExpense(
            title = purpose,
            type = TransactionType.EXPENSE,
            availableCategories = categoryList
        )
        livePrediction = local
        if (!hasManuallySelected && local.source != CategoryPredictionSource.DEFAULT) {
            onCategorySelected(local.category)
        }
        if (purpose.trim().length >= 3 && local.source == CategoryPredictionSource.DEFAULT) {
            delay(500L)
            val refined = UpiTransactionIntelligence.refineTypedCategoryWithAi(
                title = purpose,
                type = TransactionType.EXPENSE,
                availableCategories = categoryList
            )
            livePrediction = refined
            if (!hasManuallySelected && refined.source != CategoryPredictionSource.DEFAULT) {
                onCategorySelected(refined.category)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp, start = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Category",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ZenithTheme.textSecondary
        )
        AnimatedVisibility(
            visible = purpose.trim().length >= 2 &&
                livePrediction.source != CategoryPredictionSource.DEFAULT &&
                livePrediction.category == selectedCategory
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ZenithTheme.accentCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = ZenithTheme.accentCyan,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = if (livePrediction.source == CategoryPredictionSource.AI_MODEL) "AI Detected" else "Auto-detected",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.accentCyan
                    )
                }
            }
        }
    }

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(end = 16.dp)
    ) {
        items(categoryList) { cat ->
            FilterChip(
                colors = ZenithTheme.filterChipColors(),
                border = ZenithTheme.filterChipBorder(selected = selectedCategory == cat),
                selected = selectedCategory == cat,
                onClick = {
                    if (onManualCategorySelected != null) {
                        onManualCategorySelected(cat)
                    } else {
                        onCategorySelected(cat)
                    }
                },
                label = { Text(cat, fontSize = 11.sp, maxLines = 1) }
            )
        }
    }

    if (livePrediction.source != CategoryPredictionSource.DEFAULT && livePrediction.category != selectedCategory) {
        TextButton(
            onClick = { onCategorySelected(livePrediction.category) },
            contentPadding = PaddingValues(horizontal = 0.dp)
        ) {
            Text(
                text = "Suggested: ${livePrediction.category}  ·  Apply",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = ZenithTheme.accentCyan
            )
        }
    }
}

