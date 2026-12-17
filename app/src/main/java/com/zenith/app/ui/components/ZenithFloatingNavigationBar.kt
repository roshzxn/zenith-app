package com.zenith.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.ui.theme.*

enum class ZenithNavTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Rounded.Home, Icons.Rounded.Home, "nav_home"),
    TRANSACTIONS("Activity", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Rounded.ReceiptLong, "nav_transactions"),
    BUDGETS("Budgets", Icons.Rounded.PieChart, Icons.Rounded.PieChart, "nav_budgets"),
    ANALYTICS("Analytics", Icons.Rounded.BarChart, Icons.Rounded.BarChart, "nav_analytics"),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Rounded.Person, "nav_profile")
}

private val NavCapsuleShape = RoundedCornerShape(30.dp)
private val NavLensShape = RoundedCornerShape(25.dp)

@Composable
fun ZenithFloatingNavigationBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onVoiceClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val isDark = ZenithTheme.isDark
    val isOled = ZenithTheme.isOled
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val density = LocalDensity.current
    val tabCount = ZenithNavTab.entries.size
    val clampedSelected = selectedTab.coerceIn(0, tabCount - 1)

    // Unified iPhone Liquid Glass bottom dock: sliding glass lens capsule + inline Voice/AI pill
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Main Liquid Glass Tab Capsule with 120 FPS graphicsLayer-translated lens
        Box(
            modifier = Modifier
                .weight(1f)
                .height(60.dp)
                .shadow(
                    elevation = if (isOled) 4.dp else if (isDark) 10.dp else 8.dp,
                    shape = NavCapsuleShape,
                    spotColor = if (isOled) ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.16f) else if (isDark) Color(0x88000000) else Color(0x200F172A),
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
                    val lightSafeAccent = ZenithTheme.accentPreset.solidFill
                    val selectedColor = if (isDark) Color(0xFFF8FAFC) else lightSafeAccent
                    val unselectedColor = ZenithTheme.textSecondary

                    ZenithNavTab.entries.forEachIndexed { index, tab ->
                        val isSelected = clampedSelected == index
                        val interactionSource = remember { MutableInteractionSource() }
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.08f else 1f,
                            animationSpec = if (reducedMotion) tween(1) else spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "tab_icon_scale_$index"
                        )
                        val activeContentColor by animateColorAsState(
                            targetValue = if (isSelected) selectedColor else unselectedColor,
                            animationSpec = tween(ZenithTheme.motionSpec.durationMs(150)),
                            label = "tab_content_color_$index"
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
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTabSelected(index)
                                }
                                .testTag(tab.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 1.dp, vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.title,
                                    tint = activeContentColor,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .scale(iconScale)
                                )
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

        // 2. Integrated Inline Liquid Glass Voice/AI Action Pill
        if (onVoiceClick != null) {
            val voiceInteraction = remember { MutableInteractionSource() }
            val voiceStart = if (isDark) ZenithTheme.accentPreset.swatchColor else ZenithTheme.accentPreset.solidFill
            val voiceEnd = if (isDark) ZenithTheme.accentCyan else Color(0xFF0E7490)
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .shadow(
                        elevation = if (isOled) 4.dp else 10.dp,
                        shape = CircleShape,
                        spotColor = voiceStart.copy(alpha = 0.45f),
                        ambientColor = Color.Black.copy(alpha = 0.25f)
                    )
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                voiceStart.copy(alpha = if (isDark) 0.92f else 0.96f),
                                voiceEnd.copy(alpha = if (isDark) 0.86f else 0.94f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.72f),
                                Color.White.copy(alpha = 0.22f)
                            )
                        ),
                        shape = CircleShape
                    )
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
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Voice Assistant",
                    tint = Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    }
}
