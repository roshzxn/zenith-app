package com.zenith.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.FinanceInsights
import com.zenith.app.ui.theme.ZenithTheme

@Composable
fun BillSplitSheet(
    title: String,
    totalAmount: Double,
    currencySymbol: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val numStyle = ZenithTheme.numberFormat
    val accent = ZenithTheme.accentPreset.swatchColor
    var peopleCount by remember { mutableIntStateOf(2) }
    val shares = remember(totalAmount, peopleCount) {
        FinanceInsights.computeEqualSplit(totalAmount, peopleCount)
    }
    val eachBase = shares.firstOrNull() ?: 0.0
    val formattedTotal = AmountFormatter.formatNumber(totalAmount, 2, numStyle)
    val shareSummary = buildString {
        appendLine("Zuppi Bill Split")
        appendLine("$title • Total: $currencySymbol$formattedTotal")
        appendLine("Split equally across $peopleCount people:")
        shares.forEachIndexed { idx, amt ->
            appendLine("Person ${idx + 1}: $currencySymbol${AmountFormatter.formatNumber(amt, 2, numStyle)}")
        }
    }.trim()

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("bill_split_sheet"),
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
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.CallSplit, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Split Bill", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                        Text(title, fontSize = 11.5.sp, color = ZenithTheme.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                }
            }
        },
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Zuppi Bill Split", shareSummary))
                        Toast.makeText(context, "Split summary copied", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareSummary)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Share Split")) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZenithTheme.solidIndigo,
                        contentColor = ZenithTheme.onAccentFill
                    ),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ZenithTheme.cardVariantSurface,
            border = BorderStroke(1.dp, ZenithTheme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("TOTAL BILL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textSecondary, letterSpacing = 1.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text("$currencySymbol$formattedTotal", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = ZenithTheme.textPrimary)
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    IconButton(
                        onClick = { if (peopleCount > 2) peopleCount-- },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.cardSurface)
                            .testTag("bill_split_minus")
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease people", tint = ZenithTheme.textPrimary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$peopleCount", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = accent)
                        Text("people", fontSize = 11.sp, color = ZenithTheme.textSecondary)
                    }
                    IconButton(
                        onClick = { if (peopleCount < 12) peopleCount++ },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.cardSurface)
                            .testTag("bill_split_plus")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase people", tint = ZenithTheme.textPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, accent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "$currencySymbol${AmountFormatter.formatNumber(eachBase, 2, numStyle)} each",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
