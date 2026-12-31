package com.zenith.app.ui.components.live

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.zenith.app.data.ai.GeminiApiKeyStore
import com.zenith.app.data.ai.GeminiKeyValidationResult
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.launch

private const val GOOGLE_AI_STUDIO_KEY_URL = "https://aistudio.google.com/apikey"

/**
 * Polished Bring-Your-Own-Key (BYOK) dialog allowing users to add, verify, or remove
 * their own free Google AI Studio Gemini API key, encrypted locally via Android Keystore.
 */
@Composable
fun GeminiApiKeyDialog(
    maskedSavedKey: String?,
    launchedFromVoiceButton: Boolean = false,
    onKeySaved: (String) -> Boolean,
    onKeyRemoved: () -> Unit,
    onContinueOffline: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var keyInput by remember { mutableStateOf("") }
    var isKeyVisible by remember { mutableStateOf(false) }
    var isValidating by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isStatusError by remember { mutableStateOf(false) }

    fun testAndSave() {
        val clean = keyInput.trim()
        if (clean.isBlank()) {
            statusMessage = "Paste your Gemini API key first."
            isStatusError = true
            return
        }
        isValidating = true
        statusMessage = null
        isStatusError = false
        scope.launch {
            when (val res = GeminiApiKeyStore.validateApiKey(clean)) {
                is GeminiKeyValidationResult.Valid -> {
                    val saved = onKeySaved(clean)
                    isValidating = false
                    if (saved) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        statusMessage = "Verified and saved securely on this device."
                        isStatusError = false
                        onDismiss()
                    } else {
                        statusMessage = "Could not encrypt key on this device. Please retry."
                        isStatusError = true
                    }
                }
                is GeminiKeyValidationResult.InvalidKey -> {
                    isValidating = false
                    statusMessage = res.message
                    isStatusError = true
                }
                is GeminiKeyValidationResult.QuotaOrRestricted -> {
                    isValidating = false
                    statusMessage = res.message
                    isStatusError = true
                }
                is GeminiKeyValidationResult.NetworkError -> {
                    isValidating = false
                    statusMessage = res.message
                    isStatusError = true
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isValidating) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(26.dp),
            color = ZenithTheme.cardSurface,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (ZenithTheme.isDark) 0.22f else 0.7f),
                        ZenithTheme.borderColor
                    )
                )
            )
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(ZenithTheme.accentPreset.swatchColor, ZenithTheme.accentCyan)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (maskedSavedKey != null) "Manage Gemini API Key" else "Add Gemini API Key",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "Unlocks Live Voice, OCR & AI Coach",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }
                    IconButton(onClick = onDismiss, enabled = !isValidating, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Privacy reassurance pill
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ZenithTheme.accentGreen.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, ZenithTheme.accentGreen.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Encrypted on this device with Android Keystore. Never synced or sent to Zuppi servers.",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textPrimary,
                            lineHeight = 15.sp
                        )
                    }
                }

                if (maskedSavedKey != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZenithTheme.cardVariantSurface,
                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Active key: $maskedSavedKey",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenithTheme.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onKeyRemoved()
                                    statusMessage = "API key removed."
                                    isStatusError = false
                                },
                                modifier = Modifier.testTag("btn_remove_gemini_key")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = ZenithTheme.accentRed, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Remove", fontSize = 11.5.sp, color = ZenithTheme.accentRed, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Key input field with Paste + Show/Hide
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = {
                        keyInput = it
                        statusMessage = null
                    },
                    label = { Text("Paste Google AI Studio key", fontSize = 12.sp) },
                    placeholder = { Text("AIza...", fontSize = 13.sp, color = ZenithTheme.textSecondary) },
                    singleLine = true,
                    visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { testAndSave() }),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                    if (pasted.isNotBlank()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        keyInput = pasted
                                        statusMessage = null
                                    }
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", tint = ZenithTheme.accentCyan, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { isKeyVisible = !isKeyVisible },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isKeyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (isKeyVisible) "Hide key" else "Show key",
                                    tint = ZenithTheme.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZenithTheme.accentCyan,
                        unfocusedBorderColor = ZenithTheme.borderColor,
                        focusedTextColor = ZenithTheme.textPrimary,
                        unfocusedTextColor = ZenithTheme.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_gemini_api_key")
                )

                if (statusMessage != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = statusMessage!!,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isStatusError) ZenithTheme.accentRed else ZenithTheme.accentGreen
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 1-tap Get Free Key link
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_AI_STUDIO_KEY_URL)))
                        }
                    },
                    modifier = Modifier.testTag("btn_get_free_gemini_key")
                ) {
                    Text(
                        text = "Get a free key from Google AI Studio",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.accentCyan
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = ZenithTheme.accentCyan,
                        modifier = Modifier.size(14.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Actions
                Button(
                    onClick = { testAndSave() },
                    enabled = !isValidating && keyInput.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZenithTheme.accentPreset.solidFill,
                        contentColor = ZenithTheme.onAccentFill
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_save_gemini_key")
                ) {
                    if (isValidating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Verifying…", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    } else {
                        Text("Test & Save Key", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }

                if (launchedFromVoiceButton && onContinueOffline != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onContinueOffline()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ZenithTheme.borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("btn_continue_offline_voice")
                    ) {
                        Text(
                            text = "Continue with Offline Voice",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenithTheme.textSecondary
                        )
                    }
                }
            }
        }
    }
}
