package com.zenith.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.ui.components.live.ZuppiMascot
import com.zenith.app.ui.theme.*

enum class ZenithNavTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Rounded.SpaceDashboard, Icons.Outlined.SpaceDashboard, "nav_home"),
    TRANSACTIONS("Activity", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_transactions"),
    BUDGETS("Budgets", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_budgets"),
    ANALYTICS("Analytics", Icons.Rounded.Insights, Icons.Outlined.Insights, "nav_analytics"),
    PROFILE("Profile", Icons.Rounded.AccountCircle, Icons.Outlined.AccountCircle, "nav_profile")
}

private val NavCapsuleShape = RoundedCornerShape(29.dp)
private val NavLensShape = RoundedCornerShape(24.dp)
private val VoiceRimBrush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.72f),
        Color.White.copy(alpha = 0.22f)
    )
)

@Composable
fun ZenithFloatingNavigationBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onVoiceClick: (() -> Unit)? = null,
    showProfileBadge: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val isDark = ZenithTheme.isDark
    val isOled = ZenithTheme.isOled
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val density = LocalDensity.current
    val tabCount = ZenithNavTab.entries.size
    val clampedSelected = selectedTab.coerceIn(0, tabCount - 1)
    val accentSwatch = ZenithTheme.accentPreset.swatchColor
    val accentSolid = ZenithTheme.accentPreset.solidFill
    val accentGlow = ZenithTheme.accentCyan

    // Single shared spring position drives sliding lens, icon scale, and color tint at 120fps.
    val animatedTabPosition by animateFloatAsState(
        targetValue = clampedSelected.toFloat(),
        animationSpec = if (reducedMotion) {
            tween(1)
        } else {
            spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "liquid_glass_lens_x"
    )

    // Inline floating Liquid Glass bottom dock with a soft bottom gradient scrim so scrolled cards never peek through.
    val scrimColor = ZenithTheme.scrimFloor
    val dockScrimBrush = remember(scrimColor) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.22f to scrimColor.copy(alpha = 0.86f),
            1f to scrimColor.copy(alpha = 0.99f)
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(dockScrimBrush)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
        // 1. Sliding Liquid Glass Lens Capsule
        Box(
            modifier = Modifier
                .weight(1f)
                .height(58.dp)
                .shadow(
                    elevation = if (isOled) 4.dp else if (isDark) 10.dp else 8.dp,
                    shape = NavCapsuleShape,
                    spotColor = if (isOled) accentSwatch.copy(alpha = 0.16f) else if (isDark) Color(0x88000000) else Color(0x200F172A),
                    ambientColor = if (isDark) Color(0x40000000) else Color(0x100F172A)
                )
                .clip(NavCapsuleShape)
                .background(brush = ZenithTheme.navBarBrush)
                .border(
                    BorderStroke(width = 1.dp, brush = ZenithTheme.navBarBorderBrush),
                    shape = NavCapsuleShape
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 5.dp)
            ) {
                val slotWidth = maxWidth / tabCount
                val slotWidthPx = with(density) { slotWidth.toPx() }

                // Single sliding Liquid Glass lens indicator (translated on GPU layer)
                Box(
                    modifier = Modifier
                        .width(slotWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = animatedTabPosition * slotWidthPx
                        }
                        .clip(NavLensShape)
                        .background(brush = ZenithTheme.navLensBrush)
                        .border(
                            width = 0.9.dp,
                            brush = ZenithTheme.navLensBorderBrush,
                            shape = NavLensShape
                        )
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val selectedColor = if (isDark) Color(0xFFF8FAFC) else accentSolid
                    val unselectedColor = ZenithTheme.textSecondary

                    ZenithNavTab.entries.forEachIndexed { index, tab ->
                        val isSelected = clampedSelected == index
                        val interactionSource = remember(index) { MutableInteractionSource() }
                        val targetScale = if (isSelected && !reducedMotion) 1.08f else 1f
                        val iconScale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = if (reducedMotion) tween(1) else spring(
                                dampingRatio = 0.78f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "nav_icon_scale_$index"
                        )
                        val activeContentColor by animateColorAsState(
                            targetValue = if (isSelected) selectedColor else unselectedColor,
                            animationSpec = tween(if (reducedMotion) 1 else 160),
                            label = "nav_content_color_$index"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(NavLensShape)
                                .semantics { selected = isSelected }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = true, radius = 32.dp)
                                ) {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTabSelected(index)
                                    }
                                }
                                .testTag(tab.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 1.dp, vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(contentAlignment = Alignment.TopEnd) {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.title,
                                        tint = activeContentColor,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            }
                                    )
                                    if (tab == ZenithNavTab.PROFILE && showProfileBadge) {
                                        Box(
                                            modifier = Modifier
                                                .offset(x = 2.dp, y = (-1).dp)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(ZenithTheme.accentGreen)
                                                .border(1.dp, ZenithTheme.cardSurface, CircleShape)
                                                .testTag("nav_profile_update_badge")
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tab.title,
                                    fontSize = 9.5.sp,
                                    letterSpacing = (-0.25).sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = activeContentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Detached Inline Floating Animated Zuppi Voice/AI Action Button
        if (onVoiceClick != null) {
            val voiceInteraction = remember { MutableInteractionSource() }
            val voiceStart = if (isDark) accentSwatch else accentSolid
            val voiceEnd = if (isDark && ZenithTheme.accentPreset == ZenithAccentPreset.ZUPPI_LIME) {
                ZuppiGlowGreen
            } else if (isDark) {
                accentGlow
            } else {
                Color(0xFF3F6212)
            }
            val fabWellColor = if (isDark) Color(0xFF0D120D) else Color(0xFF121A12)
            val fabRimBrush = remember(voiceStart, voiceEnd) {
                Brush.linearGradient(colors = listOf(voiceStart, voiceEnd))
            }
            val floatOffsetDp = if (!reducedMotion) {
                val floatTransition = rememberInfiniteTransition(label = "nav_zuppi_float")
                floatTransition.animateFloat(
                    initialValue = -2.2f,
                    targetValue = 2.2f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "nav_zuppi_float_y"
                ).value
            } else {
                0f
            }

            Box(
                modifier = Modifier
                    .size(58.dp)
                    .shadow(
                        elevation = if (isOled) 6.dp else 12.dp,
                        shape = CircleShape,
                        spotColor = voiceStart.copy(alpha = 0.50f),
                        ambientColor = Color.Black.copy(alpha = 0.30f)
                    )
                    .clip(CircleShape)
                    .background(fabWellColor)
                    .border(width = 2.dp, brush = fabRimBrush, shape = CircleShape)
                    .semantics { contentDescription = "Voice Assistant" }
                    .clickable(
                        interactionSource = voiceInteraction,
                        indication = ripple(bounded = true, radius = 29.dp)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onVoiceClick()
                    }
                    .testTag("nav_voice_button"),
                contentAlignment = Alignment.Center
            ) {
                ZuppiMascot(
                    sessionState = LiveSessionState.Idle,
                    userAudioLevel = 0f,
                    modelAudioLevel = 0f,
                    size = 46.dp,
                    showRing = false,
                    isCompact = true,
                    modifier = Modifier.offset(y = floatOffsetDp.dp)
                )
            }
        }
        }
    }
}
