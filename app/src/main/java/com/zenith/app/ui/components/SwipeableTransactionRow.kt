package com.zenith.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tactile horizontal swipe wrapper for transaction rows:
 * - Swipe RIGHT -> reveals accent "Details" pill and opens details/edit (row springs back).
 * - Swipe LEFT (when canDelete=true) -> reveals crimson "Delete" pill and opens a warning confirmation dialog.
 */
@Composable
fun SwipeableTransactionRow(
    txId: Long,
    canDelete: Boolean,
    onOpenDetails: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    transactionTitle: String = "",
    formattedAmount: String = "",
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val thresholdPx = with(density) { 88.dp.toPx() }
    val maxOffsetPx = with(density) { 126.dp.toPx() }
    val offsetX = remember(txId) { Animatable(0f) }
    var armedHaptic by remember(txId) { mutableStateOf(false) }
    var showDeleteConfirm by remember(txId) { mutableStateOf(false) }

    val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
    val isRight = offsetX.value > 0f
    val bgColor = when {
        offsetX.value > 4f -> ZenithTheme.accentPreset.solidFill.copy(alpha = 0.22f + 0.65f * progress)
        offsetX.value < -4f && canDelete -> ZenithTheme.accentRed.copy(alpha = 0.22f + 0.68f * progress)
        else -> Color.Transparent
    }
    val fgColor = when {
        isRight && progress >= 0.6f -> ZenithTheme.onAccentFill
        isRight -> ZenithTheme.accentPreset.swatchColor
        else -> Color.White
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .testTag("swipe_tx_row_$txId")
    ) {
        if (offsetX.value > 6f) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp)
                    .alpha(progress),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Details", tint = fgColor, modifier = Modifier.size(18.dp))
                Text("Details", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fgColor)
            }
        } else if (offsetX.value < -6f && canDelete) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 18.dp)
                    .alpha(progress),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Delete", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(txId, canDelete, reducedMotion) {
                    detectHorizontalDragGestures(
                        onDragStart = { armedHaptic = false },
                        onDragEnd = {
                            val current = offsetX.value
                            if (current >= thresholdPx) {
                                onOpenDetails()
                            } else if (current <= -thresholdPx && canDelete) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showDeleteConfirm = true
                            }
                            armedHaptic = false
                            scope.launch {
                                offsetX.animateTo(
                                    0f,
                                    if (reducedMotion) tween(1) else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)
                                )
                            }
                        },
                        onDragCancel = {
                            armedHaptic = false
                            scope.launch {
                                offsetX.animateTo(
                                    0f,
                                    if (reducedMotion) tween(1) else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val minAllowed = if (canDelete) -maxOffsetPx else 0f
                            val next = (offsetX.value + dragAmount).coerceIn(minAllowed, maxOffsetPx)
                            if (abs(next) >= thresholdPx && !armedHaptic) {
                                armedHaptic = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (abs(next) < thresholdPx * 0.85f && armedHaptic) {
                                armedHaptic = false
                            }
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                offsetX.snapTo(next)
                            }
                        }
                    )
                }
        ) {
            content()
        }
    }

    if (showDeleteConfirm) {
        val targetLabel = when {
            transactionTitle.isNotBlank() && formattedAmount.isNotBlank() -> "\"$transactionTitle\" ($formattedAmount)"
            transactionTitle.isNotBlank() -> "\"$transactionTitle\""
            else -> "this transaction"
        }
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = ZenithTheme.cardSurface,
            modifier = Modifier.testTag("swipe_delete_confirm_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = ZenithTheme.accentRed,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Delete transaction?",
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary
                )
            },
            text = {
                Text(
                    text = "Remove $targetLabel from your ledger? You can still undo immediately after deleting.",
                    fontSize = 13.5.sp,
                    color = ZenithTheme.textSecondary,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZenithTheme.solidRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("btn_confirm_swipe_delete")
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.testTag("btn_cancel_swipe_delete")
                ) {
                    Text("Cancel", color = ZenithTheme.textSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}
