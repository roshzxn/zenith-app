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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zenith.app.data.ai.live.LiveSessionState
import com.zenith.app.data.ai.live.LiveVoiceOption
import com.zenith.app.data.ai.live.LiveVoiceUiState
import com.zenith.app.ui.theme.ZenithTheme

private val StarterPrompts = listOf(
    "Monthly summary",
    "Food spend",
    "Upcoming bills",
    "Log ₹250 lunch"
)

/**
 * Full-screen Gemini Live style real-time voice assistant overlay.
 * Features an organic dual-harmonic orb, live status dot, streaming captions,
 * tappable starter chips, inline action cards, haptics, and call-style controls.
 */
@Composable
fun ZenithLiveAssistantScreen(
    state: LiveVoiceUiState,
    isFamilyMode: Boolean,
    showCaptions: Boolean,
    onToggleCaptions: () -> Unit,
    onSelectVoice: (LiveVoiceOption) -> Unit,
    onStartSession: () -> Unit,
    onToggleMute: () -> Unit,
    onSendText: (String) -> Unit,
    onConfirmCard: (String) -> Unit,
    onUndoLoggedCard: (String) -> Unit,
    onDismissCard: (String) -> Unit,
    onOpenApiKeySettings: (() -> Unit)? = null,
    onSwitchToOffline: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showTypeBar by remember { mutableStateOf(false) }
    var typedQuery by remember { mutableStateOf("") }
    var showTranscriptDrawer by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }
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
        if (granted) onStartSession()
    }

    LaunchedEffect(Unit) {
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

    val liveDotAlpha = if (isLiveConnected && !ZenithTheme.motionSpec.isReduced) {
        val transition = rememberInfiniteTransition(label = "live_dot")
        transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "live_dot_alpha"
        ).value
    } else if (isLiveConnected) 1f else 0.35f

    // Full-screen in-Activity overlay (avoids Android 16 Dialog inset clipping behind gesture bar)
    BackHandler(onBack = onDismiss)

    val swallowTouch = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = swallowTouch, indication = null, onClick = {})
            .background(
                Brush.verticalGradient(
                    colors = if (ZenithTheme.isOled) {
                        listOf(Color.Black, Color(0xFF060A14), Color.Black)
                    } else if (ZenithTheme.isDark) {
                        listOf(Color(0xFF060B16), Color(0xFF0D172B), Color(0xFF060B16))
                    } else {
                        listOf(Color(0xFFF2F6FD), Color(0xFFE5EDF9), Color(0xFFF8FAFF))
                    }
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
                // --- TOP BAR ---
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val scopeAccent = if (isFamilyMode) ZenithTheme.accentGreen else ZenithTheme.accentPreset.swatchColor
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = scopeAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, scopeAccent.copy(alpha = 0.36f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .alpha(liveDotAlpha)
                                        .clip(CircleShape)
                                        .background(if (isLiveConnected) ZenithTheme.accentGreen else ZenithTheme.accentAmber)
                                )
                                Text(
                                    text = if (isFamilyMode) "Family Live" else "Personal Live",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = scopeAccent
                                )
                            }
                        }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = ZenithTheme.cardSurface.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                modifier = Modifier.clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showVoicePicker = true
                                }
                            ) {
                                Text(
                                    text = "${state.activeVoice.displayLabel} ▾",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZenithTheme.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.5.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showVoicePicker,
                                onDismissRequest = { showVoicePicker = false }
                            ) {
                                LiveVoiceOption.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(option.displayLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text(option.description, fontSize = 11.sp, color = ZenithTheme.textSecondary)
                                            }
                                        },
                                        onClick = {
                                            showVoicePicker = false
                                            onSelectVoice(option)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleCaptions()
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = if (showCaptions) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                                contentDescription = "Toggle Captions",
                                tint = if (showCaptions) ZenithTheme.accentCyan else ZenithTheme.textSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ZenithTheme.cardSurface.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, ZenithTheme.borderColor),
                            modifier = Modifier
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSwitchToOffline()
                                }
                                .testTag("live_switch_offline_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.OfflineBolt, contentDescription = null, tint = ZenithTheme.accentAmber, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Quick", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = buildString {
                        append("EN • Tanglish • Tamil → English")
                        if (state.authModeLabel.isNotBlank()) append("  |  ${state.authModeLabel}")
                    },
                    fontSize = 10.5.sp,
                    color = ZenithTheme.textSecondary
                )

                // --- CENTER STAGE (ORB + STATUS + CAPTIONS + STARTERS) ---
                val orbSize by animateDpAsState(
                    targetValue = if (showTypeBar) 128.dp else 200.dp,
                    animationSpec = tween(if (ZenithTheme.motionSpec.isReduced) 1 else 220),
                    label = "live_orb_size"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = if (showTypeBar) 12.dp else 0.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (!hasMicPermission) {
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
                            Text("Grant Microphone Permission", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    } else {
                    ZenithLiveOrb(
                        sessionState = state.sessionState,
                        userAudioLevel = state.userAudioLevel,
                        modelAudioLevel = state.modelAudioLevel,
                        size = orbSize
                    )

                        Spacer(modifier = Modifier.height(16.dp))

                        val statusText = when (val s = state.sessionState) {
                            is LiveSessionState.Connecting -> state.connectingHint
                            is LiveSessionState.Listening -> if (state.isMicSilenced) {
                                "Mic in use by another app — type below"
                            } else {
                                "Listening… speak naturally"
                            }
                            is LiveSessionState.Thinking -> "Thinking…"
                            is LiveSessionState.ToolCalling -> s.label
                            is LiveSessionState.Speaking -> "Speaking • interrupt anytime"
                            is LiveSessionState.Muted -> "Microphone muted"
                            is LiveSessionState.Reconnecting -> "Reconnecting…"
                            is LiveSessionState.Error -> sanitizeErrorMessage(s.message)
                            is LiveSessionState.Idle -> "Ready"
                        }
                        AnimatedContent(
                            targetState = statusText,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "live_status_label"
                        ) { label ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = ZenithTheme.cardSurface.copy(alpha = 0.80f),
                                border = BorderStroke(
                                    1.dp,
                                    if (state.sessionState is LiveSessionState.Error) ZenithTheme.accentRed.copy(alpha = 0.45f)
                                    else ZenithTheme.borderColor
                                )
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (state.sessionState is LiveSessionState.Error) ZenithTheme.accentRed else ZenithTheme.textPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        if (state.sessionState is LiveSessionState.Error) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onStartSession()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.accentPreset.solidFill)
                                ) {
                                    Text("Retry", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                            Spacer(modifier = Modifier.height(16.dp))
                            val hasLiveText = state.liveAssistantCaption.isNotBlank() || state.liveUserCaption.isNotBlank()
                            if (hasLiveText) {
                                Text(
                                    text = state.liveAssistantCaption.ifBlank { "\"${state.liveUserCaption}\"" },
                                    fontSize = if (showTypeBar) 13.5.sp else 15.sp,
                                    fontWeight = if (state.liveAssistantCaption.isNotBlank()) FontWeight.Medium else FontWeight.Normal,
                                    color = ZenithTheme.textPrimary,
                                    textAlign = TextAlign.Center,
                                    lineHeight = if (showTypeBar) 19.sp else 22.sp,
                                    maxLines = if (showTypeBar) 2 else 4,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                )
                            } else if (state.transcriptHistory.isEmpty() && state.sessionState !is LiveSessionState.Error) {
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StarterPrompts.forEach { prompt ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = ZenithTheme.cardSurface.copy(alpha = 0.80f),
                                            border = BorderStroke(1.dp, ZenithTheme.borderColor),
                                            modifier = Modifier
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onSendText(prompt)
                                                }
                                                .testTag("starter_chip_${prompt.lowercase().replace(' ', '_').replace("₹", "")}")
                                        ) {
                                            Text(
                                                text = prompt,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = ZenithTheme.textPrimary,
                                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                            )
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
                        shape = RoundedCornerShape(18.dp),
                        color = ZenithTheme.cardSurface.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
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
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (entry.isUser) ZenithTheme.accentPreset.swatchColor.copy(alpha = 0.2f) else ZenithTheme.cardVariantSurface
                                    ) {
                                        Text(
                                            text = entry.text,
                                            fontSize = 12.5.sp,
                                            color = ZenithTheme.textPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // --- DYNAMIC ACTION CARDS ---
                AnimatedVisibility(
                    visible = state.activeActionCards.isNotEmpty(),
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.activeActionCards.take(3).forEach { card ->
                            ZenithLiveActionCardItem(
                                card = card,
                                onConfirmPending = onConfirmCard,
                                onUndoLogged = onUndoLoggedCard,
                                onDismiss = onDismissCard
                            )
                        }
                    }
                }

                // --- OPTIONAL INLINE TEXT BAR ---
                AnimatedVisibility(visible = showTypeBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = typedQuery,
                            onValueChange = { typedQuery = it },
                            placeholder = { Text("Ask Zenith anything…", fontSize = 13.sp, color = ZenithTheme.textSecondary) },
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
                                focusedContainerColor = ZenithTheme.cardSurface.copy(alpha = 0.96f),
                                unfocusedContainerColor = ZenithTheme.cardSurface.copy(alpha = 0.94f),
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
                                .background(ZenithTheme.accentPreset.solidFill)
                                .clickable {
                                    if (typedQuery.isNotBlank()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSendText(typedQuery)
                                        typedQuery = ""
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // --- BOTTOM CALL-STYLE CONTROLS (Gemini Live Dock) ---
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiveControlCircle(
                        icon = if (state.isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (state.isMicMuted) "Unmute Mic" else "Mute Mic",
                        isActive = state.isMicMuted,
                        activeColor = ZenithTheme.accentAmber,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleMute()
                        },
                        testTag = "live_mute_btn"
                    )

                    LiveControlCircle(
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

                    LiveControlCircle(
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

                    Box(
                        modifier = Modifier
                            .size(width = 74.dp, height = 58.dp)
                            .clip(RoundedCornerShape(29.dp))
                            .background(ZenithTheme.accentRed)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDismiss()
                            }
                            .testTag("close_voice_modal"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "End Live Voice", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
}

private fun sanitizeErrorMessage(raw: String): String {
    val clean = raw.trim()
    return when {
        clean.contains("401", true) || clean.contains("403", true) || clean.contains("api key", true) ->
            "Invalid or restricted Gemini API key. Check it in Settings."
        clean.contains("429", true) || clean.contains("quota", true) ->
            "Gemini quota reached. Try again shortly or switch to Offline."
        clean.contains("Unable to resolve host", true) || clean.contains("UnknownHost", true) ->
            "No internet connection. Switch to Offline Quick Voice."
        clean.length > 90 -> "Connection interrupted. Tap Retry or use Offline mode."
        else -> clean.ifBlank { "Live voice connection lost." }
    }
}

@Composable
private fun LiveControlCircle(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val bgColor = if (isActive) activeColor.copy(alpha = 0.22f) else ZenithTheme.cardSurface.copy(alpha = 0.92f)
    val iconTint = if (isActive) activeColor else ZenithTheme.textPrimary
    val borderBrush = if (isActive) {
        Brush.linearGradient(listOf(activeColor.copy(alpha = 0.72f), activeColor.copy(alpha = 0.35f)))
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (ZenithTheme.isDark) 0.18f else 0.72f),
                ZenithTheme.borderColor
            )
        )
    }
    Surface(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(width = if (isActive) 1.3.dp else 1.dp, brush = borderBrush)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(23.dp))
        }
    }
}
