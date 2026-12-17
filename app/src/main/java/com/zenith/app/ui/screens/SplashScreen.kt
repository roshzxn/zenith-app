package com.zenith.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.ui.components.GlassCard
import com.zenith.app.ui.components.LiquidGlassIconBadge
import com.zenith.app.ui.components.ZenithLogo
import com.zenith.app.ui.theme.*

data class SplashFeature(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val badge: String,
    val accentColor: Color
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SplashScreen(
    onNavigateToLogin: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val features = remember {
        listOf(
            SplashFeature(
                icon = Icons.Rounded.AccountBalanceWallet,
                title = "Next-Gen Wealth Ledger",
                description = "Track income, expenses, and savings in real time across multiple currencies with comprehensive analytics.",
                badge = "PERSONAL WEALTH",
                accentColor = Color(0xFF7C3AED)
            ),
            SplashFeature(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                title = "Smart Receipt AI & OCR",
                description = "Scan store, dining, or grocery bills with camera OCR to automatically extract full itemized lists, taxes, and discounts.",
                badge = "ITEMIZED RECOGNITION",
                accentColor = Color(0xFF06B6D4)
            ),
            SplashFeature(
                icon = Icons.Rounded.QrCodeScanner,
                title = "Auto-Track & Quick Budgets",
                description = "Auto-capture UPI & bank payment alerts on-device, stay on top of bills, and manage spending limits.",
                badge = "SMART AUTOMATION",
                accentColor = Color(0xFF10B981)
            ),
            SplashFeature(
                icon = Icons.Rounded.Mic,
                title = "Voice Expense Assistant",
                description = "Speak your expenses naturally in English or Tanglish. Zenith AI extracts the title, category, and amount.",
                badge = "SMART VOICE AI",
                accentColor = Color(0xFFF59E0B)
            ),
            SplashFeature(
                icon = Icons.Rounded.Group,
                title = "Shared Family Ledger & QR",
                description = "Switch between Personal and Family ledgers, share expenses in live chat, and invite members with instant QR codes.",
                badge = "FAMILY TRACKER",
                accentColor = Color(0xFFD946EF)
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { features.size })

    // Pulse animation for logo glow
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")
    val glowScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = ZenithTheme.backgroundBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("zenith_splash_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // --- TOP BRANDING HEADER ---
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 10.dp)
            ) {
                // Animated Glowing Logo (GPU graphicsLayer transform)
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            scaleX = glowScale
                            scaleY = glowScale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(94.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFF7C3AED).copy(alpha = 0.40f),
                                        Color(0xFFD946EF).copy(alpha = 0.18f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    ZenithLogo(size = 66.dp)
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "ZENITH",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    color = ZenithTheme.textPrimary,
                    letterSpacing = 5.sp
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF7C3AED).copy(alpha = 0.14f),
                    border = BorderStroke(0.75.dp, Color(0xFFA78BFA).copy(alpha = 0.35f)),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Text(
                        text = "Intelligent Personal & Family Wealth",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            // --- CENTER FEATURES CAROUSEL ---
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                ) { page ->
                    val feature = features[page]
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        backgroundColor = ZenithTheme.glassCardBg,
                        borderColor = feature.accentColor.copy(alpha = 0.35f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = feature.accentColor.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, feature.accentColor.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = feature.badge,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = feature.accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    letterSpacing = 1.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            LiquidGlassIconBadge(
                                icon = feature.icon,
                                tint = feature.accentColor,
                                size = 48.dp,
                                iconSize = 24.dp
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = feature.title,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = feature.description,
                                fontSize = 12.sp,
                                color = ZenithTheme.textSecondary,
                                textAlign = TextAlign.Center,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Page Indicator Dots
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(features.size) { index ->
                        val isSelected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(width = if (isSelected) 22.dp else 7.dp, height = 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) ZenithTheme.accentGreen else ZenithTheme.textMuted.copy(alpha = 0.4f)
                                )
                        )
                    }
                }
            }

            // --- BOTTOM ACTIONS ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Get Started (Sign Up)
                Button(
                    onClick = onNavigateToRegister,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("splash_btn_get_started"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZenithTheme.solidGreen
                    )
                ) {
                    Text(
                        text = "Get Started",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Sign In (Already have account)
                OutlinedButton(
                    onClick = onNavigateToLogin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("splash_btn_sign_in"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ZenithTheme.borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = ZenithTheme.textPrimary
                    )
                ) {
                    Text(
                        text = "I already have an account • Sign In",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Continue as Guest / Offline Vault
                TextButton(
                    onClick = onContinueAsGuest,
                    modifier = Modifier.testTag("splash_btn_guest")
                ) {
                    Text(
                        text = "Continue with Offline Vault (Guest) →",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZenithTheme.accentAmber
                    )
                }
            }
        }
    }
}
