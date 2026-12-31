package com.zenith.app.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.util.AmountFormatter
import com.zenith.app.data.util.MonthlyWrappedStats
import com.zenith.app.ui.components.live.ZuppiMascot
import com.zenith.app.ui.theme.SoraFontFamily
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.launch

@Composable
fun MonthlyWrappedModal(
    stats: MonthlyWrappedStats,
    currencySymbol: String,
    isMasked: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val numStyle = ZenithTheme.numberFormat
    val accent = ZenithTheme.accentPreset.swatchColor
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })

    fun fmt(v: Double): String =
        if (isMasked) "$currencySymbol••••"
        else "$currencySymbol${AmountFormatter.formatNumber(v, 0, numStyle)}"

    val shareText = buildString {
        appendLine("My ${stats.monthLabel} in Zuppi")
        appendLine("Income: +${fmt(stats.totalIncome)}")
        appendLine("Spent: -${fmt(stats.totalExpense)}")
        appendLine("Savings Rate: ${stats.savingsRatePct}%")
        appendLine("Top Category: ${stats.topCategory}")
        appendLine("Bills Tracked: ${stats.billCount}")
    }.trim()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0A110A),
                            Color(0xFF060806),
                            Color(0xFF0D160D)
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("monthly_wrapped_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp)
            ) {
                // Story Progress Bars
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(4) { idx ->
                        val active = idx <= pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (active) accent else Color.White.copy(alpha = 0.2f))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Text(
                            text = "${stats.monthLabel} Wrapped",
                            fontFamily = SoraFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.White.copy(alpha = 0.12f), CircleShape)
                            .testTag("close_wrapped_modal")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { page ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (page) {
                            0 -> {
                                ZuppiMascot(
                                    sessionState = if (stats.netSavings >= 0) LiveSessionState.Speaking else LiveSessionState.Thinking,
                                    userAudioLevel = 0f,
                                    modelAudioLevel = 0.35f,
                                    size = 116.dp,
                                    showRing = true
                                )
                                Spacer(modifier = Modifier.height(22.dp))
                                Text(
                                    text = "Your Money Flow",
                                    fontFamily = SoraFontFamily,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "${if (stats.netSavings >= 0) "+" else "-"}${fmt(kotlin.math.abs(stats.netSavings))}",
                                    fontSize = 40.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (stats.netSavings >= 0) ZenithTheme.accentGreen else ZenithTheme.accentRed
                                )
                                Text(
                                    text = if (stats.netSavings >= 0) "Net saved (${stats.savingsRatePct}% rate)" else "Net outflow this month",
                                    fontSize = 14.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Spacer(modifier = Modifier.height(24.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    WrappedStatPill("Income", "+${fmt(stats.totalIncome)}", ZenithTheme.accentGreen, Modifier.weight(1f))
                                    WrappedStatPill("Spent", "-${fmt(stats.totalExpense)}", ZenithTheme.accentRed, Modifier.weight(1f))
                                }
                            }
                            1 -> {
                                Text("TOP CATEGORY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent, letterSpacing = 1.6.sp)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stats.topCategory,
                                    fontFamily = SoraFontFamily,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = fmt(stats.topCategoryAmount),
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent
                                )
                                Spacer(modifier = Modifier.height(22.dp))
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color.White.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("Favorite Merchant", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(stats.topMerchant, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
                                    }
                                }
                            }
                            2 -> {
                                Text("PEAK ACTIVITY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentCyan, letterSpacing = 1.6.sp)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stats.biggestDayLabel,
                                    fontFamily = SoraFontFamily,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Highest spending day • ${fmt(stats.biggestDayAmount)}",
                                    fontSize = 14.sp,
                                    color = Color.White.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(26.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    WrappedStatPill("Entries", "${stats.txCount}", accent, Modifier.weight(1f))
                                    WrappedStatPill("Active Days", "${stats.activeDays}", ZenithTheme.accentCyan, Modifier.weight(1f))
                                    WrappedStatPill("Bills", "${stats.billCount}", ZenithTheme.accentAmber, Modifier.weight(1f))
                                }
                            }
                            else -> {
                                ZuppiMascot(
                                    sessionState = LiveSessionState.Listening,
                                    userAudioLevel = 0.4f,
                                    modelAudioLevel = 0f,
                                    size = 104.dp,
                                    showRing = true
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Text(
                                    text = "Zuppi Takeaway",
                                    fontFamily = SoraFontFamily,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = when {
                                        stats.savingsRatePct >= 25 -> "Crushing it! You kept ${stats.savingsRatePct}% of your income this month. Consider shifting part of that surplus into a Savings Goal."
                                        stats.txCount == 0 -> "Start logging expenses or scanning bills to unlock next month's full story."
                                        else -> "Focusing on ${stats.topCategory} next month gives you the fastest path to boosting your savings cushion."
                                    },
                                    fontSize = 15.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    textAlign = TextAlign.Center,
                                    lineHeight = 22.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom CTA Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (pagerState.currentPage < 3) {
                        Button(
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidIndigo,
                                contentColor = ZenithTheme.onAccentFill
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("wrapped_next_btn")
                        ) {
                            Text("Next Slide →", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    } else {
                        Button(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                runCatching { context.startActivity(Intent.createChooser(sendIntent, "Share Monthly Recap")) }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidIndigo,
                                contentColor = ZenithTheme.onAccentFill
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share Recap", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable(onClick = onDismiss)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                                Text("Done", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedStatPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.34f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(3.dp))
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        }
    }
}
