package com.zenith.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.models.ScannedItemEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.ui.theme.ZenithTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ItemPriceInsight(
    val matchCount: Int,
    val latestAmount: Double,
    val minAmount: Double,
    val lastDateMillis: Long
)

private fun computePriceInsight(
    item: ScannedItemEntity,
    transactions: List<TransactionEntity>
): ItemPriceInsight? {
    val cleanName = item.productName.trim().lowercase()
    val cleanBarcode = item.barcodeValue.trim().lowercase()
    val matches = transactions.filter { tx ->
        tx.type == TransactionType.EXPENSE && !tx.isDeleted && (
            (cleanName.length >= 2 && (
                tx.title.lowercase().contains(cleanName) ||
                    tx.note.lowercase().contains(cleanName)
                )) ||
                (cleanBarcode.length >= 4 && tx.note.lowercase().contains(cleanBarcode))
            )
    }.sortedByDescending { it.dateMillis }

    if (matches.isEmpty()) return null
    val latest = matches.first()
    val minAmt = matches.minOf { it.amount }
    return ItemPriceInsight(
        matchCount = matches.size,
        latestAmount = latest.amount,
        minAmount = minAmt,
        lastDateMillis = latest.dateMillis
    )
}

@Composable
fun ScannedItemsTrackerSheet(
    scannedItems: List<ScannedItemEntity>,
    allTransactions: List<TransactionEntity>,
    currencySymbol: String,
    preselectedBarcode: String? = null,
    onAddScannedItem: (barcodeValue: String, productName: String) -> Unit,
    onDeleteScannedItem: (ScannedItemEntity) -> Unit,
    onLogQuickExpense: (title: String, amount: Double, barcode: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var barcodeInput by remember(preselectedBarcode) {
        mutableStateOf(preselectedBarcode?.trim().orEmpty())
    }
    var productNameInput by remember { mutableStateOf("") }
    var quickAmountInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    val filteredItems = remember(scannedItems, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) scannedItems
        else scannedItems.filter {
            it.productName.lowercase().contains(q) || it.barcodeValue.lowercase().contains(q)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("dd MMM", Locale.US) }

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("scanned_barcode_sheet"),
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
                    LiquidGlassIconBadge(
                        icon = Icons.Rounded.QrCode2,
                        tint = ZenithTheme.accentPreset.swatchColor,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Column {
                        Text(
                            text = "Barcode & Price Tracker",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "${scannedItems.size} tracked item(s) • Price history lookup",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_barcode_sheet")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                }
            }
        },
        footer = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.cardVariantSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("Done", fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary)
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ZenithTheme.cardVariantSurface,
            border = BorderStroke(1.dp, ZenithTheme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (!preselectedBarcode.isNullOrBlank()) "Scanned Barcode Ready" else "Add Item to Track",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.accentIndigo
                )
                OutlinedTextField(
                    value = barcodeInput,
                    onValueChange = { barcodeInput = it },
                    label = { Text("Barcode / SKU (Optional)") },
                    placeholder = { Text("e.g. 8901058000123") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.QrCodeScanner, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_barcode_value")
                )
                OutlinedTextField(
                    value = productNameInput,
                    onValueChange = { productNameInput = it },
                    label = { Text("Product / Item Name") },
                    placeholder = { Text("e.g. Filter Coffee 200g") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    leadingIcon = { Icon(Icons.Rounded.Inventory2, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_product_name")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quickAmountInput,
                        onValueChange = { input ->
                            val clean = input.replace(',', '.').filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1) quickAmountInput = clean
                        },
                        label = { Text("Price ($currencySymbol Optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val cleanName = productNameInput.trim()
                            if (cleanName.isBlank()) {
                                Toast.makeText(context, "Enter a product name to track.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val code = barcodeInput.trim().ifBlank { "SKU-${System.currentTimeMillis().toString().takeLast(6)}" }
                            onAddScannedItem(code, cleanName)
                            val amt = quickAmountInput.toDoubleOrNull() ?: 0.0
                            if (amt > 0.0) {
                                onLogQuickExpense(cleanName, amt, code)
                                Toast.makeText(context, "Saved $cleanName & logged $currencySymbol$amt", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Saved $cleanName to tracker", Toast.LENGTH_SHORT).show()
                            }
                            barcodeInput = ""
                            productNameInput = ""
                            quickAmountInput = ""
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidIndigo),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("btn_save_scanned_item")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = ZenithTheme.onAccentFill, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", fontWeight = FontWeight.Bold, color = ZenithTheme.onAccentFill)
                    }
                }
            }
        }

        if (scannedItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter tracked items or barcodes...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filteredItems.forEach { item ->
                    key(item.id) {
                    val insight = remember(item, allTransactions) {
                        computePriceInsight(item, allTransactions)
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ZenithTheme.cardVariantSurface.copy(alpha = 0.72f),
                        border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.productName,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Code: ${item.barcodeValue} • Added ${dateFormatter.format(Date(item.addedDateMillis))}",
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (insight != null) {
                                    Text(
                                        text = "Last: ${AmountFormatter.formatCurrency(insight.latestAmount, currencySymbol)} • Best: ${AmountFormatter.formatCurrency(insight.minAmount, currencySymbol)} (${insight.matchCount}x)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZenithTheme.accentGreen,
                                        modifier = Modifier.padding(top = 3.dp)
                                    )
                                }
                            }
                            if (insight != null) {
                                IconButton(
                                    onClick = {
                                        onLogQuickExpense(item.productName, insight.latestAmount, item.barcodeValue)
                                        Toast.makeText(
                                            context,
                                            "Logged ${item.productName} (${AmountFormatter.formatCurrency(insight.latestAmount, currencySymbol)})",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AddShoppingCart,
                                        contentDescription = "Log repeat expense",
                                        tint = ZenithTheme.accentIndigo
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteScannedItem(item) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete tracked item",
                                    tint = ZenithTheme.accentRed
                                )
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}
