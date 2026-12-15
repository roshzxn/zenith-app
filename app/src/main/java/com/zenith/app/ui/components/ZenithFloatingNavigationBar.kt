package com.zenith.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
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
    HOME("Home", Icons.Default.Home, Icons.Outlined.Home, "nav_home"),
    TRANSACTIONS("Activity", Icons.AutoMirrored.Filled.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_transactions"),
    BUDGETS("Budgets", Icons.Default.PieChart, Icons.Outlined.PieChart, "nav_budgets"),
    ANALYTICS("Analytics", Icons.Default.BarChart, Icons.Outlined.BarChart, "nav_analytics"),
    PROFILE("Profile", Icons.Default.Person, Icons.Outlined.Person, "nav_profile")
}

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

    // Transparent edge-to-edge wrapper so scrolled content flows visibly behind & below the floating bar.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.End
    ) {
        if (onVoiceClick != null) {
            val voiceInteraction = remember { MutableInteractionSource() }
            val accentPrimary = ZenithTheme.accentPreset.swatchColor
            val accentGlow = ZenithTheme.accentCyan
            Box(
                modifier = Modifier
                    .padding(end = 2.dp, bottom = 10.dp)
                    .size(50.dp)
                    .shadow(
                        elevation = if (isOled) 4.dp else 14.dp,
                        shape = CircleShape,
                        spotColor = accentPrimary.copy(alpha = 0.55f),
                        ambientColor = Color.Black.copy(alpha = 0.35f)
                    )
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                accentPrimary.copy(alpha = if (isDark) 0.92f else 0.96f),
                                accentGlow.copy(alpha = if (isDark) 0.85f else 0.90f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = if (isDark) 0.32f else 0.45f),
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = voiceInteraction,
                        indication = ripple(bounded = true, radius = 26.dp)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onVoiceClick()
                    }
                    .testTag("nav_voice_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voice Assistant",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Translucent Floating Glass Capsule with all 5 tab labels cleanly contained inside
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .shadow(
                    elevation = if (isOled) 6.dp else if (isDark) 18.dp else 12.dp,
                    shape = RoundedCornerShape(31.dp),
                    spotColor = if (isDark) Color(0xAA000000) else Color(0x240F172A),
                    ambientColor = if (isDark) Color(0x55000000) else Color(0x140F172A)
                )
                .clip(RoundedCornerShape(31.dp))
                .background(brush = ZenithTheme.navBarBrush)
                .border(
                    BorderStroke(
                        width = 1.dp,
                        brush = ZenithTheme.navBarBorderBrush
                    ),
                    shape = RoundedCornerShape(31.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ZenithNavTab.entries.forEachIndexed { index, tab ->
                    val isSelected = selectedTab == index
                    val interactionSource = remember(index) { MutableInteractionSource() }
                    val reducedMotion = ZenithTheme.motionSpec.isReduced

                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected && !reducedMotion) 1.08f else 1.0f,
                        animationSpec = if (reducedMotion) {
                            tween(1)
                        } else {
                            spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        },
                        label = "tab_icon_scale"
                    )

                    val selectedTextColor = if (isDark) Color(0xFFF8FAFC) else ZenithTheme.accentIndigo
                    val unselectedTextColor = ZenithTheme.textSecondary

                    val activeContentColor by animateColorAsState(
                        targetValue = if (isSelected) selectedTextColor else unselectedTextColor,
                        animationSpec = tween(ZenithTheme.motionSpec.durationMs(180)),
                        label = "tab_content_color"
                    )
                    val indicatorWidth by animateDpAsState(
                        targetValue = if (isSelected) 16.dp else 0.dp,
                        animationSpec = if (reducedMotion) tween(1) else spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "tab_indicator_width"
                    )
                    val activePillTop by animateColorAsState(
                        targetValue = if (isSelected) {
                            ZenithTheme.accentPreset.swatchColor.copy(alpha = if (isDark) 0.26f else 0.14f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(ZenithTheme.motionSpec.durationMs(200)),
                        label = "tab_pill_top"
                    )
                    val activePillBottom by animateColorAsState(
                        targetValue = if (isSelected) {
                            ZenithTheme.accentIndigo.copy(alpha = if (isDark) 0.12f else 0.06f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(ZenithTheme.motionSpec.durationMs(200)),
                        label = "tab_pill_bottom"
                    )
                    val activeBorderColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            ZenithTheme.accentIndigo.copy(alpha = if (isDark) 0.36f else 0.26f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(ZenithTheme.motionSpec.durationMs(200)),
                        label = "tab_pill_border"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(25.dp))
                            .background(
                                brush = Brush.verticalGradient(listOf(activePillTop, activePillBottom))
                            )
                            .border(
                                width = 0.75.dp,
                                color = activeBorderColor,
                                shape = RoundedCornerShape(25.dp)
                            )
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
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.title,
                                tint = activeContentColor,
                                modifier = Modifier
                                    .size(19.dp)
                                    .scale(iconScale)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.title,
                                fontSize = 9.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = activeContentColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = fadeIn(tween(ZenithTheme.motionSpec.durationMs(150))),
                                exit = fadeOut(tween(ZenithTheme.motionSpec.durationMs(120)))
                            ) {
                                Column {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(width = indicatorWidth, height = 2.dp)
                                            .clip(RoundedCornerShape(1.dp))
                                            .background(
                                                brush = Brush.horizontalGradient(
                                                    listOf(
                                                        ZenithTheme.accentIndigo,
                                                        ZenithTheme.accentCyan
                                                    )
                                                )
                                            )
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
