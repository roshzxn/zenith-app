package com.zenith.app.ui.components.live

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import com.zenith.app.data.ai.live.LiveDetectedLanguage
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.ai.live.LiveVoiceOption
import com.zenith.app.data.ai.live.LiveVoiceUiState
import com.zenith.app.ui.theme.ZenithTheme
import com.zenith.app.ui.theme.iosPressScale

private data class GuidePromptItem(
    val prompt: String,
    val hint: String,
    val icon: ImageVector,
    val accent: Color
)

private enum class VoiceGuideCategory(val label: String, val items: List<GuidePromptItem>) {
    MONEY(
        "Money",
        listOf(
            GuidePromptItem("Monthly summary", "Balance & flow", Icons.Rounded.PieChart, Color(0xFF06B6D4)),
            GuidePromptItem("Food spend", "Category chart", Icons.Rounded.Fastfood, Color(0xFFF59E0B)),
            GuidePromptItem("Upcoming bills", "Due & auto-debit", Icons.AutoMirrored.Rounded.ReceiptLong, Color(0xFF6366F1)),
            GuidePromptItem("Log ₹250 lunch", "Instant save + Undo", Icons.Rounded.AddCircleOutline, Color(0xFF10B981))
        )
    ),
    SETTINGS(
        "Settings",
        listOf(
            GuidePromptItem("Turn on OLED dark mode", "Pure black theme", Icons.Rounded.DarkMode, Color(0xFF818CF8)),
            GuidePromptItem("Switch accent to ocean", "Color preset", Icons.Rounded.Palette, Color(0xFF06B6D4)),
            GuidePromptItem("Hide my balance", "Privacy mask", Icons.Rounded.VisibilityOff, Color(0xFFF59E0B)),
            GuidePromptItem("Sync to cloud", "Supabase sync", Icons.Rounded.CloudSync, Color(0xFF10B981))
        )
    ),
    TAMIL(
        "Tamil",
        listOf(
            GuidePromptItem("Indha maasam evlo selavu?", "Monthly spend", Icons.Rounded.Translate, Color(0xFF10B981)),
            GuidePromptItem("Tea 30 rubai add pannu", "Quick log", Icons.Rounded.AddCircleOutline, Color(0xFF06B6D4)),
            GuidePromptItem("En budget kaattu", "Budget ring", Icons.Rounded.AccountBalanceWallet, Color(0xFF6366F1)),
            GuidePromptItem("Bye", "Exit voice cleanly", Icons.Rounded.PowerSettingsNew, Color(0xFFEF4444))
        )
    ),
    NAVIGATE(
        "Navigate",
        listOf(
            GuidePromptItem("Open budgets", "Budgets & goals", Icons.Rounded.AccountBalanceWallet, Color(0xFF6366F1)),
            GuidePromptItem("Show my goals", "Savings progress", Icons.Rounded.Savings, Color(0xFF10B981)),
            GuidePromptItem("Open family mode", "Shared ledger", Icons.Rounded.Group, Color(0xFF06B6D4)),
            GuidePromptItem("Show widgets", "Customize home", Icons.Rounded.Widgets, Color(0xFFF59E0B))
        )
    )
}

/**
 * Flagship full-screen AI voice assistant inspired by Gemini Live & Apple Intelligence:
 * - Atmospheric reactive aurora backdrop
 * - Multi-layer Plasma Glass orb with 48-bar circular audio spectrum
 * - Minimal 2-zone frosted header + dynamic EN / Tamil glow pill
 * - Streaming speaker-attributed captions (YOU / ZENITH)
 * - 2x2 icon-led Command Deck when idle
 * - Frosted bottom Card Tray sheet
 * - Unified Liquid Glass Command Dock with live Mic equalizer
 */
@Composable
fun ZenithLiveAssistantScreen(
    state: LiveVoiceUiState,
    isFamilyMode: Boolean,
    showCaptions: Boolean,
    onToggleCaptions: () -> Unit,
    onSelectVoice: (LiveVoiceOption) -> Unit,
    onStartSession: () -> Unit,
    onRetrySession: () -> Unit = onStartSession,
    onToggleMute: () -> Unit,
    onSendText: (String) -> Unit,
    onConfirmCard: (String) -> Unit,
    onUndoLoggedCard: (String) -> Unit,
    onDismissCard: (String) -> Unit,
    onUndoSettingCard: (String) -> Unit = {},
    onOpenTransaction: (Long) -> Unit = {},
    onMinimize: () -> Unit = {},
    onOpenApiKeySettings: (() -> Unit)? = null,
    onSwitchToOffline: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val coroutineScope = rememberCoroutineScope()
    val reducedMotion = ZenithTheme.motionSpec.isReduced
    val isDark = ZenithTheme.isDark
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx().coerceAtLeast(800f) }
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx().coerceAtLeast(360f) }
    val minimizeThresholdPx = with(density) { 140.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    var exitingToMinimize by remember { mutableStateOf(false) }
    var thresholdHapticFired by remember { mutableStateOf(false) }
    val stageScrollState = rememberScrollState()

    fun triggerAnimatedExit(isMinimize: Boolean, action: () -> Unit) {
        if (isExiting) return
        if (reducedMotion) {
            action()
            return
        }
        isExiting = true
        exitingToMinimize = isMinimize
        coroutineScope.launch {
            try {
                dragOffsetY.animateTo(
                    targetValue = screenHeightPx * 0.92f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutLinearInEasing)
                )
                action()
            } finally {
                isExiting = false
            }
        }
    }

    fun updateDragOffset(mappedOffset: Float) {
        if (isExiting) return
        if (mappedOffset >= minimizeThresholdPx && !thresholdHapticFired) {
            thresholdHapticFired = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else if (mappedOffset < minimizeThresholdPx * 0.85f && thresholdHapticFired) {
            thresholdHapticFired = false
        }
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            dragOffsetY.snapTo(mappedOffset)
        }
    }

    fun settleAfterDrag(velocityY: Float) {
        if (isExiting) return
        val current = dragOffsetY.value
        val shouldMinimize = current >= minimizeThresholdPx ||
            (current > minimizeThresholdPx * 0.45f && velocityY > 1050f)
        if (shouldMinimize) {
            triggerAnimatedExit(isMinimize = true, action = onMinimize)
        } else {
            thresholdHapticFired = false
            coroutineScope.launch {
                dragOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.82f, stiffness = 380f)
                )
            }
        }
    }

    val stageNestedScroll = remember(stageScrollState, minimizeThresholdPx, reducedMotion) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!isExiting && source == NestedScrollSource.UserInput && dragOffsetY.value > 0f && available.y < 0f) {
                    val consumed = (-available.y).coerceAtMost(dragOffsetY.value)
                    updateDragOffset((dragOffsetY.value - consumed).coerceAtLeast(0f))
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!isExiting && source == NestedScrollSource.UserInput && available.y > 0f && stageScrollState.value == 0) {
                    val next = (dragOffsetY.value + available.y).coerceAtMost(screenHeightPx)
                    updateDragOffset(next)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!isExiting && dragOffsetY.value > 0f) {
                    settleAfterDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }
    var showTypeBar by remember { mutableStateOf(false) }
    var typedQuery by remember { mutableStateOf("") }
    var showTranscriptDrawer by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }
    var selectedGuideTab by remember { mutableStateOf(VoiceGuideCategory.MONEY) }
    var trayExpanded by remember { mutableStateOf(false) }
    val guidePagerState = rememberPagerState(initialPage = 0, pageCount = { VoiceGuideCategory.entries.size })
    LaunchedEffect(guidePagerState.currentPage) {
        selectedGuideTab = VoiceGuideCategory.entries[guidePagerState.currentPage]
    }
    val typeFocusRequester = remember { FocusRequester() }

    LaunchedEffect(showTypeBar) {
        if (showTypeBar) {
            runCatching { typeFocusRequester.requestFocus() }
        }
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) onRetrySession()
    }

    LaunchedEffect(Unit) {
        val hasExistingConversation = state.isActive ||
            state.sessionState !is LiveSessionState.Idle ||
            state.transcriptHistory.isNotEmpty() ||
            state.activeActionCards.isNotEmpty()
        if (hasExistingConversation) return@LaunchedEffect
        if (hasMicPermission) {
            onStartSession()
        } else {
            runCatching { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        }
    }

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val isLiveConnected = state.sessionState is LiveSessionState.Listening ||
        state.sessionState is LiveSessionState.Speaking ||
        state.sessionState is LiveSessionState.Thinking ||
        state.sessionState is LiveSessionState.ToolCalling

    val activeAudioLevel = when (state.sessionState) {
        is LiveSessionState.Speaking -> state.modelAudioLevel
        is LiveSessionState.Listening -> state.userAudioLevel
        else -> 0f
    }

    val liveDotAlpha = if (isLiveConnected && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "live_dot")
        transition.animateFloat(
            initialValue = 0.42f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "live_dot_alpha"
        ).value
    } else if (isLiveConnected) 1f else 0.38f

    BackHandler(onBack = { triggerAnimatedExit(isMinimize = false, action = onDismiss) })

    val swallowTouch = remember { MutableInteractionSource() }
    val glassFill = if (isDark) Color(0xFF101510).copy(alpha = 0.76f) else ZenithTheme.cardSurface.copy(alpha = 0.88f)
    val glassBorder = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.22f else 0.90f),
            ZenithTheme.borderColor.copy(alpha = 0.55f)
        )
    )

    val currentDragY = dragOffsetY.value
    val dragProgress = (currentDragY / (minimizeThresholdPx * 1.4f)).coerceIn(0f, 1f)
    val isMinimizeArmed = currentDragY >= minimizeThresholdPx && !isExiting
    val cornerRadiusDp = (38f * dragProgress).coerceAtLeast(0f).dp
    val sheetScale = 1f - (0.095f * dragProgress)
    val visualTranslateY = if (currentDragY < 0f) currentDragY else currentDragY * 0.85f
    val visualTranslateX = if (exitingToMinimize && !reducedMotion) screenWidthPx * 0.12f * dragProgress else 0f
    val sheetAlpha = if (isExiting && currentDragY > minimizeThresholdPx) {
        (1f - ((currentDragY - minimizeThresholdPx) / (screenHeightPx * 0.9f)).coerceIn(0f, 0.55f))
    } else 1f
    val scrimAlpha = (0.58f * (1f - dragProgress)).coerceIn(0f, 0.58f)
    val grabberWidth by animateDpAsState(
        targetValue = if (isMinimizeArmed) 48.dp else 38.dp,
        animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "ios_grabber_width"
    )
    var cumulativePointerDragY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
            .clickable(interactionSource = swallowTouch, indication = null, onClick = {})
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = visualTranslateX
                    translationY = visualTranslateY
                    scaleX = sheetScale
                    scaleY = sheetScale
                    transformOrigin = TransformOrigin(0.5f, 0.25f)
                    shape = RoundedCornerShape(cornerRadiusDp)
                    clip = cornerRadiusDp > 0.dp
                    alpha = sheetAlpha
                }
                .testTag("live_swipe_container")
        ) {
        // Layer 0: Full-bleed edge-to-edge atmospheric reactive aurora
        ZenithLiveAuroraBackdrop(
            sessionState = state.sessionState,
            audioLevel = activeAudioLevel
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // --- LAYER 1: iOS GRABBER + MINIMAL 2-ZONE GLASS HEADER (SWIPE-TO-MINIMIZE ZONE) ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(isExiting, minimizeThresholdPx) {
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                                cumulativePointerDragY = dragOffsetY.value
                            },
                            onDragEnd = {
                                val vy = velocityTracker.calculateVelocity().y
                                settleAfterDrag(vy)
                                cumulativePointerDragY = 0f
                            },
                            onDragCancel = {
                                settleAfterDrag(0f)
                                cumulativePointerDragY = 0f
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                cumulativePointerDragY += dragAmount
                                velocityTracker.addPosition(change.uptimeMillis, Offset(0f, cumulativePointerDragY))
                                val mapped = if (cumulativePointerDragY < 0f) {
                                    cumulativePointerDragY * 0.16f
                                } else {
                                    cumulativePointerDragY.coerceAtMost(screenHeightPx)
                                }
                                updateDragOffset(mapped)
                            }
                        )
                    }
                    .testTag("live_swipe_handle"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = grabberWidth, height = 4.5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                when {
                                    isMinimizeArmed -> Color(0xFFB6FF3B)
                                    isDark -> Color.White.copy(alpha = 0.34f)
                                    else -> Color.Black.copy(alpha = 0.22f)
                                }
                            )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                Box {
                    val scopeAccent = if (isFamilyMode) ZenithTheme.accentGreen else ZenithTheme.accentPreset.swatchColor
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = glassFill,
                        border = BorderStroke(
                            1.dp,
                            Brush.linearGradient(
                                listOf(scopeAccent.copy(alpha = 0.55f), Color.White.copy(alpha = if (isDark) 0.16f else 0.7f))
                            )
                        ),
                        modifier = Modifier.clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showVoicePicker = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(liveDotAlpha)
                                    .clip(CircleShape)
                                    .background(if (isLiveConnected) ZenithTheme.accentGreen else ZenithTheme.accentAmber)
                            )
                            Text(
                                text = if (isFamilyMode) "Family" else "Personal",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = scopeAccent,
                                maxLines = 1
                            )
                            Text("•", fontSize = 11.sp, color = ZenithTheme.textSecondary)
                            Text(
                                text = "${state.activeVoice.displayLabel} ▾",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenithTheme.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showVoicePicker,
                        onDismissRequest = { showVoicePicker = false }
                    ) {
                        LiveVoiceOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = option.displayLabel,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (option == state.activeVoice) ZenithTheme.accentCyan else ZenithTheme.textPrimary
                                        )
                                        Text(option.description, fontSize = 11.sp, color = ZenithTheme.textSecondary)
                                    }
                                },
                                onClick = {
                                    showVoicePicker = false
                                    onSelectVoice(option)
                                }
                            )
                        }
                        if (state.authModeLabel.isNotBlank() || onOpenApiKeySettings != null) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            if (state.authModeLabel.isNotBlank()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = state.authModeLabel,
                                            fontSize = 11.sp,
                                            color = ZenithTheme.textSecondary
                                        )
                                    },
                                    enabled = false,
                                    onClick = {}
                                )
                            }
                            if (onOpenApiKeySettings != null) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Key, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(16.dp))
                                    },
                                    text = { Text("Manage API Key", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) },
                                    onClick = {
                                        showVoicePicker = false
                                        onOpenApiKeySettings()
                                    }
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HeaderGlassIconButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize Voice Assistant",
                        tint = ZenithTheme.textPrimary,
                        fill = glassFill,
                        border = glassBorder,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            triggerAnimatedExit(isMinimize = true, action = onMinimize)
                        },
                        testTag = "live_minimize_btn"
                    )
                    HeaderGlassIconButton(
                        icon = if (showCaptions) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                        contentDescription = "Toggle Captions",
                        tint = if (showCaptions) ZenithTheme.accentCyan else ZenithTheme.textSecondary,
                        fill = glassFill,
                        border = glassBorder,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleCaptions()
                        },
                        testTag = "live_captions_btn"
                    )
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = glassFill,
                        border = BorderStroke(1.dp, glassBorder),
                        modifier = Modifier
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwitchToOffline()
                            }
                            .testTag("live_switch_offline_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Rounded.OfflineBolt, contentDescription = null, tint = ZenithTheme.accentAmber, modifier = Modifier.size(14.dp))
                            Text("Quick", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary)
                        }
                    }
                }
            }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Centered glowing Language Status micro-pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                Text(
                    text = "Auto • EN / Tanglish / Tamil",
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = ZenithTheme.textSecondary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (state.detectedLanguage != LiveDetectedLanguage.AUTO) {
                    val isTamil = state.detectedLanguage == LiveDetectedLanguage.TAMIL
                    val langColor = if (isTamil) ZenithTheme.accentGreen else ZenithTheme.accentCyan
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = langColor.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, langColor.copy(alpha = 0.48f)),
                        modifier = Modifier.testTag("live_detected_lang_badge")
                    ) {
                        Text(
                            text = state.detectedLanguage.badgeLabel,
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = langColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // --- LAYER 2: LIVING AI STAGE ---
            val compactOrb = state.activeActionCards.isNotEmpty() || showTypeBar
            val mascotSize by animateDpAsState(
                targetValue = if (compactOrb) 92.dp else 218.dp,
                animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.78f, stiffness = 260f),
                label = "zuppi_mascot_size"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(stageNestedScroll)
                    .verticalScroll(stageScrollState)
                    .padding(bottom = if (showTypeBar || state.activeActionCards.isNotEmpty()) 12.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (!hasMicPermission) {
                    Icon(
                        imageVector = Icons.Rounded.MicOff,
                        contentDescription = null,
                        tint = ZenithTheme.accentCyan,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Microphone access is needed for live voice conversations.",
                        fontSize = 14.sp,
                        color = ZenithTheme.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.accentPreset.solidFill)
                    ) {
                        Text("Grant Microphone Permission", color = ZenithTheme.onAccentFill, fontWeight = FontWeight.Bold)
                    }
                } else {
                    ZuppiMascot(
                        sessionState = state.sessionState,
                        userAudioLevel = state.userAudioLevel,
                        modelAudioLevel = state.modelAudioLevel,
                        size = mascotSize,
                        showRing = true,
                        isCompact = compactOrb
                    )

                    Spacer(modifier = Modifier.height(if (compactOrb) 8.dp else 14.dp))

                    val isClosing = state.sessionState is LiveSessionState.Closing
                    val isToolCalling = state.sessionState is LiveSessionState.ToolCalling
                    val isWaveformState = state.sessionState is LiveSessionState.Speaking ||
                        (state.sessionState is LiveSessionState.Listening && !state.isMicMuted && !state.isMicSilenced)

                    val statusAccent = when (state.sessionState) {
                        is LiveSessionState.Speaking -> ZenithTheme.accentCyan
                        is LiveSessionState.Listening -> ZenithTheme.accentGreen
                        is LiveSessionState.ToolCalling, is LiveSessionState.Thinking -> ZenithTheme.accentPreset.swatchColor
                        is LiveSessionState.Closing -> ZenithTheme.accentCyan
                        is LiveSessionState.Error -> ZenithTheme.accentRed
                        else -> ZenithTheme.textSecondary
                    }
                    val statusText = when (val s = state.sessionState) {
                        is LiveSessionState.Connecting -> state.connectingHint
                        is LiveSessionState.Listening -> if (state.isMicSilenced) {
                            "Mic in use by another app — type below"
                        } else {
                            "Listening… speak naturally"
                        }
                        is LiveSessionState.Thinking -> "Thinking…"
                        is LiveSessionState.ToolCalling -> s.label
                        is LiveSessionState.Speaking -> {
                            if (state.detectedLanguage == LiveDetectedLanguage.TAMIL) {
                                "Speaking Tamil • interrupt anytime"
                            } else {
                                "Speaking • interrupt anytime"
                            }
                        }
                        is LiveSessionState.Muted -> "Microphone muted"
                        is LiveSessionState.Reconnecting -> "Reconnecting…"
                        is LiveSessionState.Closing -> s.farewellText
                        is LiveSessionState.Error -> sanitizeErrorMessage(s.message)
                        is LiveSessionState.Idle -> "Ready"
                    }
                    AnimatedContent(
                        targetState = statusText,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "live_status_label"
                    ) { label ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = when {
                                isClosing -> ZenithTheme.accentCyan.copy(alpha = 0.18f)
                                isToolCalling -> ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.18f)
                                else -> glassFill
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    state.sessionState is LiveSessionState.Error -> ZenithTheme.accentRed.copy(alpha = 0.55f)
                                    isClosing -> ZenithTheme.accentCyan.copy(alpha = 0.58f)
                                    isToolCalling -> ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.58f)
                                    else -> statusAccent.copy(alpha = 0.34f)
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isWaveformState) {
                                    ZenithMiniWaveform(
                                        active = true,
                                        level = activeAudioLevel,
                                        color = statusAccent,
                                        barCount = 4,
                                        width = 16.dp,
                                        height = 12.dp
                                    )
                                } else if (isToolCalling) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .alpha(liveDotAlpha)
                                            .clip(CircleShape)
                                            .background(ZenithTheme.accentCyan)
                                    )
                                }
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = when {
                                        state.sessionState is LiveSessionState.Error -> ZenithTheme.accentRed
                                        isClosing -> ZenithTheme.accentCyan
                                        else -> ZenithTheme.textPrimary
                                    },
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (state.sessionState is LiveSessionState.Error) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRetrySession()
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.accentPreset.solidFill)
                            ) {
                                Text("Retry", color = ZenithTheme.onAccentFill, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            if (onOpenApiKeySettings != null) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenApiKeySettings()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, ZenithTheme.borderColor)
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, tint = ZenithTheme.accentCyan, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("API Key", color = ZenithTheme.textPrimary, fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSwitchToOffline()
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ZenithTheme.borderColor)
                            ) {
                                Text("Offline", color = ZenithTheme.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }

                    if (showCaptions) {
                        Spacer(modifier = Modifier.height(if (compactOrb) 10.dp else 18.dp))
                        val hasLiveText = state.liveAssistantCaption.isNotBlank() || state.liveUserCaption.isNotBlank()
                        if (hasLiveText) {
                            val showingAssistant = state.liveAssistantCaption.isNotBlank()
                            val isDimmedPriorReply = showingAssistant && state.sessionState is LiveSessionState.Listening
                            val speakerColor = if (showingAssistant) Color(0xFFB6FF3B) else ZenithTheme.accentCyan
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                                    .animateContentSize(
                                        animationSpec = if (reducedMotion) tween(1) else spring(stiffness = 380f, dampingRatio = 0.85f)
                                    )
                                    .alpha(if (isDimmedPriorReply) 0.65f else 1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.testTag("live_caption_speaker_label")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(speakerColor)
                                    )
                                    Text(
                                        text = if (showingAssistant) "ZUPPI" else "YOU",
                                        fontSize = 9.5.sp,
                                        lineHeight = 11.sp,
                                        letterSpacing = 1.2.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = speakerColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (showingAssistant) state.liveAssistantCaption else "\"${state.liveUserCaption}\"",
                                    fontSize = when {
                                        isDimmedPriorReply -> 12.5.sp
                                        compactOrb -> 12.5.sp
                                        else -> 15.sp
                                    },
                                    fontWeight = if (showingAssistant && !isDimmedPriorReply) FontWeight.Medium else FontWeight.Normal,
                                    color = ZenithTheme.textPrimary,
                                    textAlign = TextAlign.Center,
                                    lineHeight = if (compactOrb || isDimmedPriorReply) 17.sp else 22.sp,
                                    maxLines = if (compactOrb) 2 else 5,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = if (compactOrb) 2.dp else 0.dp)
                                )
                            }
                        } else if (
                            state.transcriptHistory.isEmpty() &&
                            state.activeActionCards.isEmpty() &&
                            state.sessionState !is LiveSessionState.Error &&
                            state.sessionState !is LiveSessionState.Closing
                        ) {
                            // Sleek Segmented Glass Guide Bar + 2x2 Icon-Led Command Deck
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = glassFill,
                                border = BorderStroke(1.dp, glassBorder),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    VoiceGuideCategory.entries.forEach { cat ->
                                        val selected = cat == selectedGuideTab
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) ZenithTheme.accentCyan.copy(alpha = 0.22f) else Color.Transparent,
                                            border = if (selected) BorderStroke(1.dp, ZenithTheme.accentCyan.copy(alpha = 0.55f)) else null,
                                            modifier = Modifier
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedGuideTab = cat
                                                    coroutineScope.launch {
                                                        if (reducedMotion) {
                                                            guidePagerState.scrollToPage(cat.ordinal)
                                                        } else {
                                                            guidePagerState.animateScrollToPage(cat.ordinal)
                                                        }
                                                    }
                                                }
                                                .testTag("guide_tab_${cat.name.lowercase()}")
                                        ) {
                                            Text(
                                                text = cat.label,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) ZenithTheme.accentCyan else ZenithTheme.textSecondary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            HorizontalPager(
                                state = guidePagerState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("guide_deck_pager")
                            ) { page ->
                                val tab = VoiceGuideCategory.entries[page]
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    tab.items.chunked(2).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pair.forEach { item ->
                                                CommandDeckCard(
                                                    item = item,
                                                    glassFill = glassFill,
                                                    onClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onSendText(item.prompt)
                                                    },
                                                    modifier = Modifier.weight(1f)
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

            // --- EXPANDABLE TRANSCRIPT DRAWER ---
            AnimatedVisibility(visible = showTranscriptDrawer && state.transcriptHistory.isNotEmpty()) {
                val listState = rememberLazyListState()
                LaunchedEffect(state.transcriptHistory.size) {
                    if (state.transcriptHistory.isNotEmpty()) {
                        listState.animateScrollToItem(state.transcriptHistory.lastIndex)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = glassFill,
                    border = BorderStroke(1.dp, glassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 190.dp)
                        .padding(bottom = 10.dp)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.transcriptHistory, key = { it.id }) { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (entry.isUser) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (entry.isUser) {
                                        ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.24f)
                                    } else {
                                        ZenithTheme.cardVariantSurface.copy(alpha = 0.92f)
                                    }
                                ) {
                                    Text(
                                        text = entry.text,
                                        fontSize = 12.5.sp,
                                        color = ZenithTheme.textPrimary,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // --- LAYER 3: FROSTED BOTTOM CARD TRAY SHEET ---
            AnimatedVisibility(
                visible = state.activeActionCards.isNotEmpty(),
                enter = if (reducedMotion) fadeIn(tween(1)) else fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 2 },
                exit = if (reducedMotion) fadeOut(tween(1)) else fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 2 }
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
                    color = if (isDark) Color(0xFF0B100B).copy(alpha = 0.84f) else ZenithTheme.cardSurface.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, glassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    trayExpanded = !trayExpanded
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("live_tray_handle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(width = if (trayExpanded) 48.dp else 36.dp, height = 4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (trayExpanded) Color(0xFFB6FF3B)
                                        else Color.White.copy(alpha = if (isDark) 0.24f else 0.65f)
                                    )
                            )
                            if (state.activeActionCards.size >= 2) {
                                Text(
                                    text = "${state.activeActionCards.size} cards",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZenithTheme.textSecondary,
                                    modifier = Modifier.align(Alignment.CenterStart)
                                )
                                Text(
                                    text = "Clear all",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.accentPreset.swatchColor,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSendText("clear chat")
                                        }
                                        .testTag("live_tray_clear_btn")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val trayMaxH by animateDpAsState(
                            targetValue = if (trayExpanded) 440.dp else 270.dp,
                            animationSpec = if (reducedMotion) tween(1) else spring(dampingRatio = 0.85f, stiffness = 360f),
                            label = "tray_max_height"
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = trayMaxH)
                                .clip(RoundedCornerShape(16.dp))
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.activeActionCards.take(4).forEach { card ->
                                ZenithLiveActionCardItem(
                                    card = card,
                                    onConfirmPending = onConfirmCard,
                                    onUndoLogged = onUndoLoggedCard,
                                    onDismiss = onDismissCard,
                                    onUndoSetting = onUndoSettingCard,
                                    onOpenTransaction = onOpenTransaction
                                )
                            }
                        }
                    }
                }
            }

            // --- MUSE AI CONTEXTUAL FOLLOW-UP CHIPS ---
            AnimatedVisibility(
                visible = state.suggestedFollowUps.isNotEmpty() && !showTypeBar && state.sessionState !is LiveSessionState.Closing
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    state.suggestedFollowUps.forEach { chipText ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = glassFill,
                            border = BorderStroke(1.dp, ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.36f)),
                            modifier = Modifier
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSendText(chipText)
                                }
                                .testTag("followup_chip_${chipText.lowercase().replace(' ', '_')}")
                        ) {
                            Text(
                                text = chipText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenithTheme.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // --- OPTIONAL INLINE TEXT BAR ---
            AnimatedVisibility(visible = showTypeBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = typedQuery,
                        onValueChange = { typedQuery = it },
                        placeholder = { Text("Ask Zuppi anything…", fontSize = 13.sp, color = ZenithTheme.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (typedQuery.isNotBlank()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSendText(typedQuery)
                                    typedQuery = ""
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ZenithTheme.accentCyan,
                            unfocusedBorderColor = ZenithTheme.borderColor,
                            focusedContainerColor = if (isDark) Color(0xFF0E140E) else ZenithTheme.cardSurface,
                            unfocusedContainerColor = if (isDark) Color(0xFF0B100B).copy(alpha = 0.94f) else ZenithTheme.cardSurface.copy(alpha = 0.94f),
                            focusedTextColor = ZenithTheme.textPrimary,
                            unfocusedTextColor = ZenithTheme.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(typeFocusRequester)
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(ZenithTheme.accentCyan, ZenithTheme.accentPreset.solidFill)
                                )
                            )
                            .clickable {
                                if (typedQuery.isNotBlank()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSendText(typedQuery)
                                    typedQuery = ""
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = ZenithTheme.onAccentFill, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // --- LAYER 4: UNIFIED LIQUID GLASS COMMAND DOCK ---
            Surface(
                shape = RoundedCornerShape(34.dp),
                color = if (isDark) Color(0xFF0E140E).copy(alpha = 0.90f) else ZenithTheme.cardSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, glassBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .shadow(
                        elevation = 20.dp,
                        shape = RoundedCornerShape(34.dp),
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.16f),
                        spotColor = ZenithTheme.accentPreset.swatchColor.copy(alpha = if (isDark) 0.24f else 0.10f)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val micActiveListening = !state.isMicMuted && !state.isMicSilenced && state.sessionState is LiveSessionState.Listening
                    DockControlButton(
                        icon = if (state.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (state.isMicMuted) "Unmute Mic" else "Mute Mic",
                        isActive = state.isMicMuted || micActiveListening,
                        activeColor = if (state.isMicMuted) ZenithTheme.accentAmber else ZenithTheme.accentGreen,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleMute()
                        },
                        testTag = "live_mute_btn"
                    )

                    DockControlButton(
                        icon = Icons.Rounded.Keyboard,
                        contentDescription = "Type message",
                        isActive = showTypeBar,
                        activeColor = ZenithTheme.accentCyan,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showTypeBar = !showTypeBar
                        },
                        testTag = "live_type_btn"
                    )

                    DockControlButton(
                        icon = Icons.Rounded.Forum,
                        contentDescription = "Transcript",
                        isActive = showTranscriptDrawer,
                        activeColor = ZenithTheme.accentPreset.swatchColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showTranscriptDrawer = !showTranscriptDrawer
                        },
                        testTag = "live_transcript_btn"
                    )

                    val endInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(width = 86.dp, height = 52.dp)
                            .iosPressScale(endInteraction, pressedScale = 0.92f)
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFFEF4444), Color(0xFFBE123C))
                                )
                            )
                            .clickable(interactionSource = endInteraction, indication = null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                triggerAnimatedExit(isMinimize = false, action = onDismiss)
                            }
                            .testTag("close_voice_modal"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "End Live Voice", tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }

        // Overlay release pill when dragged past minimize threshold (zero layout jump)
        AnimatedVisibility(
            visible = isMinimizeArmed,
            enter = if (reducedMotion) fadeIn(tween(1)) else fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.90f),
            exit = if (reducedMotion) fadeOut(tween(1)) else fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 22.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFB6FF3B),
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Color(0xFF0A0A0A),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Release to float Zuppi",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0A0A0A)
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun CommandDeckCard(
    item: GuidePromptItem,
    glassFill: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val chipTag = "starter_chip_${
        item.prompt.lowercase()
            .replace(' ', '_')
            .replace("₹", "")
            .replace("?", "")
    }"
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = glassFill,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(
                    item.accent.copy(alpha = 0.42f),
                    ZenithTheme.borderColor.copy(alpha = 0.50f)
                )
            )
        ),
        modifier = modifier
            .iosPressScale(interaction, pressedScale = 0.96f)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .testTag(chipTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(item.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = item.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.prompt,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZenithTheme.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = item.hint,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HeaderGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    fill: Color,
    border: Brush,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = CircleShape,
        color = fill,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun DockControlButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val interaction = remember { MutableInteractionSource() }
    val bgColor = if (isActive) activeColor.copy(alpha = 0.22f) else Color.White.copy(alpha = if (ZenithTheme.isDark) 0.06f else 0.45f)
    val iconTint = if (isActive) activeColor else ZenithTheme.textPrimary
    Surface(
        modifier = Modifier
            .size(52.dp)
            .iosPressScale(interaction, pressedScale = 0.92f)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = bgColor,
        border = if (isActive) BorderStroke(1.dp, activeColor.copy(alpha = 0.58f)) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(22.dp))
        }
    }
}

private fun sanitizeErrorMessage(raw: String): String {
    val clean = raw.trim()
    return when {
        clean.contains("401", true) || clean.contains("403", true) || clean.contains("1008", true) || clean.contains("api key", true) ->
            "Invalid or restricted Gemini API key. Check it in Settings."
        clean.contains("429", true) || clean.contains("quota", true) ->
            "Gemini quota reached. Try again shortly or switch to Offline."
        clean.contains("1007", true) || clean.contains("rejected setup", true) ->
            "Live voice setup was rejected. Tap Retry or check for updates."
        clean.contains("Unable to resolve host", true) || clean.contains("UnknownHost", true) ->
            "No internet connection. Switch to Offline Quick Voice."
        clean.length > 90 -> "Connection interrupted. Tap Retry or use Offline mode."
        else -> clean.ifBlank { "Live voice connection lost." }
    }
}
