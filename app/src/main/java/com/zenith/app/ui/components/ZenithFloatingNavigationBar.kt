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
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.End
    ) {
        if (onVoiceClick != null) {
            val voiceInteraction = remember { MutableInteractionSource() }
            val voiceStart = if (isDark) ZenithTheme.accentPreset.swatchColor else ZenithTheme.accentPreset.solidFill
            val voiceEnd = if (isDark) ZenithTheme.accentCyan else Color(0xFF0E7490)
            Box(
                modifier = Modifier
                    .padding(end = 2.dp, bottom = 8.dp)
                    .size(48.dp)
                    .shadow(
                        elevation = if (isOled) 4.dp else 12.dp,
                        shape = CircleShape,
                        spotColor = voiceStart.copy(alpha = 0.50f),
                        ambientColor = Color.Black.copy(alpha = 0.30f)
                    )
                    .clip(CircleShape)
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                voiceStart.copy(alpha = if (isDark) 0.95f else 0.98f),
                                voiceEnd.copy(alpha = if (isDark) 0.88f else 0.96f)
                            )
                        )
                    )
                    .border(
                        width = 0.75.dp,
                        color = Color.White.copy(alpha = if (isDark) 0.28f else 0.45f),
                        shape = CircleShape
                    )
                    .clickable(
                        interactionSource = voiceInteraction,
                        indication = ripple(bounded = true, radius = 24.dp)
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
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // Translucent Floating Glass Capsule with all 5 tab labels cleanly contained inside
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .shadow(
                    elevation = if (isOled) 10.dp else if (isDark) 22.dp else 16.dp,
                    shape = RoundedCornerShape(30.dp),
                    spotColor = if (isOled) ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.20f) else if (isDark) Color(0xCC000000) else Color(0x2E0F172A),
                    ambientColor = if (isDark) Color(0x77000000) else Color(0x180F172A)
                )
                .clip(RoundedCornerShape(30.dp))
                .background(brush = ZenithTheme.navBarBrush)
                .border(
                    BorderStroke(
                        width = 1.dp,
                        brush = ZenithTheme.navBarBorderBrush
                    ),
                    shape = RoundedCornerShape(30.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 5.dp),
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

                    val lightSafeAccent = ZenithTheme.accentPreset.solidFill
                    val selectedTextColor = if (isDark) Color(0xFFF8FAFC) else lightSafeAccent
                    val unselectedTextColor = ZenithTheme.textSecondary

                    val activeContentColor by animateColorAsState(
                        targetValue = if (isSelected) selectedTextColor else unselectedTextColor,
                        animationSpec = tween(ZenithTheme.motionSpec.durationMs(180)),
                        label = "tab_content_color"
                    )
                    val activePillTop by animateColorAsState(
                        targetValue = if (isSelected) {
                            if (isDark) ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.28f)
                            else lightSafeAccent.copy(alpha = 0.13f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(ZenithTheme.motionSpec.durationMs(200)),
                        label = "tab_pill_top"
                    )
                    val activePillBottom by animateColorAsState(
                        targetValue = if (isSelected) {
                            if (isDark) ZenithTheme.accentIndigo.copy(alpha = 0.14f)
                            else lightSafeAccent.copy(alpha = 0.06f)
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(ZenithTheme.motionSpec.durationMs(200)),
                        label = "tab_pill_bottom"
                    )
                    val activeBorderColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            if (isDark) ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.40f)
                            else lightSafeAccent.copy(alpha = 0.26f)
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
                                    .size(if (isSelected) 20.dp else 19.dp)
                                    .scale(iconScale)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.title,
                                fontSize = 10.sp,
                                letterSpacing = (-0.2).sp,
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
}
