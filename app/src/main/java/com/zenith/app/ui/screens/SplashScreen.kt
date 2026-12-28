package com.zenith.app.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.ui.components.GoogleSignInButton
import com.zenith.app.ui.components.ZenithLogo
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private const val ONBOARDING_PREFS_NAME = "zenith_app_prefs"
private const val KEY_HAS_SEEN_ONBOARDING = "has_seen_onboarding"

// Brand palette matched to the Zenith mark (Navy / Cream / Coral)
private val ZenithNavy = Color(0xFF0F172A)
private val ZenithCream = Color(0xFFFFF8E7)
private val ZenithCoral = Color(0xFFE5484D)
private val ZenithCoralDeep = Color(0xFFC9383D)

private enum class OnboardingSlideType {
    WEALTH,
    SCAN_UPI,
    VOICE_MULTILINGUAL,
    FAMILY
}

private data class OnboardingSlide(
    val type: OnboardingSlideType,
    val badge: String,
    val title: String,
    val description: String,
    val accentDark: Color,
    val accentLight: Color
) {
    fun accentFor(isDark: Boolean): Color = if (isDark) accentDark else accentLight
}

/**
 * Clean 2-step onboarding experience:
 *  - Step 1: 4-slide illustrated tour with Skip / Next / Get Started
 *  - Step 2: Dedicated Get Started screen with Email Sign-Up, Google Sign-In, Sign-In, and Guest Vault
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SplashScreen(
    onNavigateToLogin: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onGoogleSignIn: () -> Unit = {},
    isGoogleSignInLoading: Boolean = false,
    initialShowGetStarted: Boolean? = null
) {
    val context = LocalContext.current
    val isDark = ZenithTheme.isDark
    val reducedMotion = ZenithTheme.motionSpec.isReduced

    val persistedSeen = remember(context) {
        context.getSharedPreferences(ONBOARDING_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HAS_SEEN_ONBOARDING, false)
    }
    var showGetStarted by remember(initialShowGetStarted) {
        mutableStateOf(initialShowGetStarted ?: persistedSeen)
    }

    val markSeenAndOpenGetStarted: () -> Unit = {
        context.getSharedPreferences(ONBOARDING_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAS_SEEN_ONBOARDING, true)
            .apply()
        showGetStarted = true
    }

    val slides = remember {
        listOf(
            OnboardingSlide(
                type = OnboardingSlideType.WEALTH,
                badge = "WEALTH LEDGER",
                title = "Track Every Rupee Clearly",
                description = "Monitor income, spending, and net balance in real time with calm, instant clarity.",
                accentDark = Color(0xFFFF7B7F),
                accentLight = ZenithCoral
            ),
            OnboardingSlide(
                type = OnboardingSlideType.SCAN_UPI,
                badge = "SMART CAPTURE",
                title = "Scan Bills & UPI Automatically",
                description = "Parse receipts item-by-item and catch UPI payments on-device with zero manual typing.",
                accentDark = Color(0xFF38BDF8),
                accentLight = Color(0xFF0284C7)
            ),
            OnboardingSlide(
                type = OnboardingSlideType.VOICE_MULTILINGUAL,
                badge = "GEMINI LIVE VOICE",
                title = "Talk to Your Money Live",
                description = "Real-time bidirectional voice with instant balance checks, smart budgets, and hands-free logging in English or Tanglish.",
                accentDark = Color(0xFF22D3EE),
                accentLight = Color(0xFF0284C7)
            ),
            OnboardingSlide(
                type = OnboardingSlideType.FAMILY,
                badge = "FAMILY SPACE",
                title = "Manage Family Expenses Together",
                description = "Track shared budgets, see who paid, chat live, and invite household members with a QR code.",
                accentDark = Color(0xFF34D399),
                accentLight = Color(0xFF047857)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = ZenithTheme.backgroundBrush)
            .testTag("zenith_splash_screen")
    ) {
        // Subtle navy / coral / cream ambient accents matched to the brand logo
        OnboardingAmbientBackground(isDark = isDark)

        AnimatedContent(
            targetState = showGetStarted,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                } else {
                    val dir = if (targetState) 1 else -1
                    (slideInHorizontally(tween(260)) { dir * it / 4 } + fadeIn(tween(240)))
                        .togetherWith(slideOutHorizontally(tween(220)) { -dir * it / 5 } + fadeOut(tween(180)))
                }
            },
            label = "onboarding_step_transition",
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) { isGetStartedStep ->
            if (!isGetStartedStep) {
                OnboardingSliderStep(
                    slides = slides,
                    isDark = isDark,
                    reducedMotion = reducedMotion,
                    onFinishTour = markSeenAndOpenGetStarted
                )
            } else {
                OnboardingGetStartedStep(
                    isDark = isDark,
                    isGoogleSignInLoading = isGoogleSignInLoading,
                    onViewTour = { showGetStarted = false },
                    onGetStarted = onNavigateToRegister,
                    onGoogleSignIn = onGoogleSignIn,
                    onSignIn = onNavigateToLogin,
                    onContinueAsGuest = onContinueAsGuest
                )
            }
        }
    }
}

@Composable
private fun OnboardingAmbientBackground(isDark: Boolean) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .size(300.dp)
                .align(Alignment.TopStart)
                .graphicsLayer {
                    translationX = -90f
                    translationY = -100f
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            ZenithCoral.copy(alpha = if (isDark) 0.16f else 0.10f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.BottomEnd)
                .graphicsLayer {
                    translationX = 90f
                    translationY = 90f
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            (if (isDark) ZenithCream else ZenithNavy).copy(alpha = if (isDark) 0.08f else 0.07f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnboardingSliderStep(
    slides: List<OnboardingSlide>,
    isDark: Boolean,
    reducedMotion: Boolean,
    onFinishTour: () -> Unit
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slides.size })
    val coroutineScope = rememberCoroutineScope()
    val isLastSlide = pagerState.currentPage == slides.lastIndex
    val activeAccent by animateColorAsState(
        targetValue = slides[pagerState.currentPage].accentFor(isDark),
        animationSpec = tween(if (reducedMotion) 1 else 260),
        label = "slide_accent"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Bar: Brand mark + Skip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ZenithLogo(size = 34.dp)
                Text(
                    text = "ZENITH",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.2.sp,
                    color = ZenithTheme.textPrimary
                )
            }
            TextButton(
                onClick = onFinishTour,
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .testTag("splash_btn_skip")
            ) {
                Text(
                    text = "Skip",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZenithTheme.textSecondary
                )
            }
        }

        // Center Pager
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            val slide = slides[page]
            val slideAccent = slide.accentFor(isDark)
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                .absoluteValue
                .coerceIn(0f, 1f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp)
                    .graphicsLayer {
                        val scale = 1f - (pageOffset * 0.05f)
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - (pageOffset * 0.35f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Crisp illustrated hero card
                OnboardingIllustrationFrame(
                    slideType = slide.type,
                    accent = slideAccent,
                    isDark = isDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                )

                Spacer(modifier = Modifier.height(28.dp))

                Surface(
                    shape = CircleShape,
                    color = slideAccent.copy(alpha = if (isDark) 0.16f else 0.10f),
                    border = BorderStroke(0.75.dp, slideAccent.copy(alpha = if (isDark) 0.38f else 0.24f))
                ) {
                    Text(
                        text = slide.badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = slideAccent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = slide.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ZenithTheme.textPrimary,
                    textAlign = TextAlign.Center,
                    lineHeight = 30.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = slide.description,
                    fontSize = 14.sp,
                    color = ZenithTheme.textSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        // Bottom Dock: Page dots + Next / Get Started button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(slides.size) { index ->
                    val selected = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (selected) 26.dp else 7.dp,
                        animationSpec = if (reducedMotion) tween(1) else spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "dot_w_$index"
                    )
                    val color by animateColorAsState(
                        targetValue = if (selected) activeAccent else ZenithTheme.textMuted.copy(alpha = 0.34f),
                        animationSpec = tween(if (reducedMotion) 1 else 220),
                        label = "dot_c_$index"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(width = width, height = 7.dp)
                            .clip(CircleShape)
                            .background(color)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            val buttonShape = RoundedCornerShape(16.dp)
            Button(
                onClick = {
                    if (isLastSlide) {
                        onFinishTour()
                    } else {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(
                                page = pagerState.currentPage + 1,
                                animationSpec = tween(if (reducedMotion) 1 else 320, easing = FastOutSlowInEasing)
                            )
                        }
                    }
                },
                shape = buttonShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(0.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("splash_btn_next")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(listOf(ZenithCoral, ZenithCoralDeep)),
                            shape = buttonShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isLastSlide) "Get Started" else "Next",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingGetStartedStep(
    isDark: Boolean,
    isGoogleSignInLoading: Boolean,
    onViewTour: () -> Unit,
    onGetStarted: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onSignIn: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val scrollState = rememberScrollState()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val minHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .verticalScroll(scrollState)
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: View Tour replay button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onViewTour,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("splash_btn_view_tour")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = null,
                        tint = ZenithTheme.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "View Tour",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textSecondary
                    )
                }
            }

            // Center Hero Brand Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    (if (isDark) ZenithCream else ZenithNavy).copy(alpha = if (isDark) 0.14f else 0.08f),
                                    ZenithCoral.copy(alpha = if (isDark) 0.10f else 0.06f),
                                    Color.Transparent
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ZenithLogo(size = 84.dp)
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "Welcome to Zenith",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    color = ZenithTheme.textPrimary,
                    textAlign = TextAlign.Center,
                    letterSpacing = (-0.5).sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Track smarter. Spend with clarity.",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = ZenithTheme.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                Surface(
                    shape = CircleShape,
                    color = if (isDark) Color.White.copy(alpha = 0.06f) else ZenithNavy.copy(alpha = 0.05f),
                    border = BorderStroke(
                        width = 0.75.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.14f) else ZenithNavy.copy(alpha = 0.14f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ZenithCoral)
                        )
                        Text(
                            text = "LIVE AI VOICE  •  BYOK ENCRYPTED  •  HOME WIDGET",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            color = ZenithTheme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bottom Action Dock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val primaryShape = RoundedCornerShape(16.dp)
                Button(
                    onClick = onGetStarted,
                    shape = primaryShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    contentPadding = PaddingValues(0.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("splash_btn_get_started")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(listOf(ZenithCoral, ZenithCoralDeep)),
                                shape = primaryShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Get Started",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                GoogleSignInButton(
                    onClick = onGoogleSignIn,
                    isLoading = isGoogleSignInLoading,
                    modifier = Modifier.testTag("splash_btn_google")
                )

                OutlinedButton(
                    onClick = onSignIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("splash_btn_sign_in"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.18f) else ZenithNavy.copy(alpha = 0.18f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.85f),
                        contentColor = ZenithTheme.textPrimary
                    )
                ) {
                    Text(
                        text = "I already have an account  •  Sign In",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = onContinueAsGuest,
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .testTag("splash_btn_guest")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = ZenithTheme.accentAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Continue with Offline Vault (Guest)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.accentAmber
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingIllustrationFrame(
    slideType: OnboardingSlideType,
    accent: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val frameShape = RoundedCornerShape(28.dp)
    val bgBrush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF151E33), Color(0xFF0C1222)))
    } else {
        Brush.verticalGradient(listOf(Color.White, ZenithCream.copy(alpha = 0.65f)))
    }
    Box(
        modifier = modifier
            .clip(frameShape)
            .background(bgBrush)
            .border(
                width = 1.dp,
                color = accent.copy(alpha = if (isDark) 0.34f else 0.22f),
                shape = frameShape
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        when (slideType) {
            OnboardingSlideType.WEALTH -> WealthSlideVisual(accent = accent, isDark = isDark)
            OnboardingSlideType.SCAN_UPI -> ScanUpiSlideVisual(accent = accent, isDark = isDark)
            OnboardingSlideType.VOICE_MULTILINGUAL -> VoiceSlideVisual(accent = accent, isDark = isDark)
            OnboardingSlideType.FAMILY -> FamilySlideVisual(accent = accent, isDark = isDark)
        }
    }
}

@Composable
private fun WealthSlideVisual(accent: Color, isDark: Boolean) {
    val green = if (isDark) Color(0xFF34D399) else Color(0xFF047857)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Net Balance", fontSize = 11.sp, color = ZenithTheme.textMuted, fontWeight = FontWeight.Medium)
                Text("₹1,24,850", fontSize = 26.sp, fontWeight = FontWeight.Black, color = ZenithTheme.textPrimary)
            }
            Surface(shape = CircleShape, color = green.copy(alpha = 0.16f)) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = green, modifier = Modifier.size(14.dp))
                    Text("+18.4%", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = green)
                }
            }
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
            val points = listOf(0.84f, 0.70f, 0.74f, 0.48f, 0.54f, 0.30f, 0.34f, 0.14f)
            val stepX = size.width / (points.size - 1)
            val linePath = Path().apply {
                moveTo(0f, size.height * points.first())
                for (i in 1 until points.size) {
                    val prevX = stepX * (i - 1)
                    val prevY = size.height * points[i - 1]
                    val currX = stepX * i
                    val currY = size.height * points[i]
                    val ctrlX = (prevX + currX) / 2f
                    cubicTo(ctrlX, prevY, ctrlX, currY, currX, currY)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.32f), Color.Transparent))
            )
            drawPath(
                path = linePath,
                color = accent,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawCircle(color = accent, radius = 5.dp.toPx(), center = Offset(size.width, size.height * points.last()))
            drawCircle(color = Color.White, radius = 2.2.dp.toPx(), center = Offset(size.width, size.height * points.last()))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiniStatChip(label = "Income", value = "+₹68,500", color = green, isDark = isDark, modifier = Modifier.weight(1f))
            MiniStatChip(label = "Spent", value = "-₹24,180", color = accent, isDark = isDark, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniStatChip(
    label: String,
    value: String,
    color: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color.White.copy(alpha = 0.05f) else ZenithNavy.copy(alpha = 0.04f),
        border = BorderStroke(0.75.dp, color.copy(alpha = 0.24f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, fontSize = 10.sp, color = ZenithTheme.textMuted, fontWeight = FontWeight.Medium)
            Text(value, fontSize = 13.sp, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun ScanUpiSlideVisual(accent: Color, isDark: Boolean) {
    val rows = remember {
        listOf(
            Triple("Fresh Groceries", "₹420", Icons.Rounded.CheckCircle),
            Triple("Organic Milk", "₹85", Icons.Rounded.CheckCircle),
            Triple("GST (5%)", "₹25", Icons.Rounded.Receipt)
        )
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = if (isDark) Color.White.copy(alpha = 0.05f) else ZenithNavy.copy(alpha = 0.03f),
            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.28f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Text("Receipt AI • 3 items", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = accent)
                    }
                    Text("₹530", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = ZenithTheme.textPrimary)
                }
                rows.forEach { (title, amount, icon) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(icon, contentDescription = null, tint = accent.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
                            Text(title, fontSize = 12.sp, color = ZenithTheme.textPrimary)
                        }
                        Text(amount, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textSecondary)
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = accent.copy(alpha = if (isDark) 0.14f else 0.09f),
            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.30f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Column {
                        Text("UPI Alert Detected", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                        Text("Coffee House • Google Pay", fontSize = 10.5.sp, color = ZenithTheme.textSecondary)
                    }
                }
                Text("-₹240", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = ZenithCoral)
            }
        }
    }
}

@Composable
private fun VoiceSlideVisual(accent: Color, isDark: Boolean) {
    val barHeights = remember { listOf(0.28f, 0.56f, 0.90f, 0.44f, 0.78f, 1f, 0.62f, 0.86f, 0.42f, 0.70f, 0.34f) }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF22D3EE), Color(0xFF6366F1), Color(0xFFA855F7))
                        )
                    )
                    .border(1.25.dp, Color.White.copy(alpha = 0.48f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Canvas(modifier = Modifier.weight(1f).height(44.dp)) {
                val count = barHeights.size
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.46f).coerceAtLeast(3.dp.toPx())
                barHeights.forEachIndexed { idx, h ->
                    val barH = size.height * h
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val top = (size.height - barH) / 2f
                    drawRoundRect(
                        color = if (idx in 2..7) accent else accent.copy(alpha = 0.40f),
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = if (isDark) Color.White.copy(alpha = 0.05f) else ZenithNavy.copy(alpha = 0.04f),
            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.25f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "\"How much did I spend on food this week?\"",
                    fontSize = 12.sp,
                    color = ZenithTheme.textSecondary,
                    fontWeight = FontWeight.Medium
                )
                HorizontalDivider(color = ZenithTheme.borderColor)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Food & Dining • Live", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                        Text("Instant reply • Hands-free", fontSize = 11.sp, color = ZenithTheme.textMuted)
                    }
                    Surface(shape = CircleShape, color = accent.copy(alpha = 0.16f)) {
                        Text(
                            text = "₹1,420",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FamilySlideVisual(accent: Color, isDark: Boolean) {
    val members = remember {
        listOf(
            "A" to ZenithNavy,
            "R" to ZenithCoral,
            "M" to Color(0xFF0284C7)
        )
    }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = if (isDark) Color.White.copy(alpha = 0.05f) else ZenithNavy.copy(alpha = 0.04f),
            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.26f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(86.dp).height(38.dp)) {
                    members.forEachIndexed { index, (initial, color) ->
                        Box(
                            modifier = Modifier
                                .offset(x = (index * 24).dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(2.dp, if (isDark) Color(0xFF0C1222) else Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(initial, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
                Surface(shape = CircleShape, color = accent.copy(alpha = 0.16f)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                        Text("QR Invite", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent)
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = accent.copy(alpha = if (isDark) 0.14f else 0.09f),
            border = BorderStroke(0.75.dp, accent.copy(alpha = 0.28f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Household Pool • Live", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.20f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
                Text("3 members • 62% of monthly budget used", fontSize = 11.sp, color = ZenithTheme.textSecondary)
            }
        }
    }
}
