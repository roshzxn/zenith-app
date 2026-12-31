package com.zenith.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.network.AuthResult
import com.zenith.app.data.network.GoogleCredentialResult
import com.zenith.app.data.network.GoogleSignInHelper
import com.zenith.app.ui.components.CleanCard
import com.zenith.app.ui.components.GoogleSignInButton
import com.zenith.app.ui.components.ZenithFormDialogScaffold
import com.zenith.app.ui.components.ZenithLogo
import com.zenith.app.ui.components.bringIntoViewOnFocus
import com.zenith.app.ui.components.dismissKeyboardOnTap
import com.zenith.app.ui.theme.*
import com.zenith.app.ui.viewmodel.CashFlowViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AuthScreen(
    viewModel: CashFlowViewModel,
    initialIsSignUp: Boolean = false,
    onAuthSuccess: () -> Unit,
    onBackToSplash: () -> Unit,
    onContinueAsGuest: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    var isSignUp by remember { mutableStateOf(initialIsSignUp) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var isGoogleLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showForgotPasswordSheet by remember { mutableStateOf(false) }
    var forgotPasswordEmail by remember { mutableStateOf("") }
    var forgotPasswordSent by remember { mutableStateOf(false) }
    var isResettingPassword by remember { mutableStateOf(false) }

    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val confirmPasswordFocus = remember { FocusRequester() }

    val nameBring = remember { BringIntoViewRequester() }
    val emailBring = remember { BringIntoViewRequester() }
    val passwordBring = remember { BringIntoViewRequester() }
    val confirmBring = remember { BringIntoViewRequester() }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val headerSpacing by animateDpAsState(
        targetValue = if (imeVisible) 8.dp else 18.dp,
        animationSpec = tween(ZenithTheme.motionSpec.durationMs(180)),
        label = "auth_header_spacing"
    )
        val logoSize by animateDpAsState(
        targetValue = if (imeVisible) 44.dp else 64.dp,
        animationSpec = tween(ZenithTheme.motionSpec.durationMs(180)),
        label = "auth_logo_size"
    )

    fun executeSignIn() {
        errorMessage = null
        infoMessage = null
        if (email.isBlank()) {
            errorMessage = "Please enter your email address."
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            errorMessage = "Please enter a valid email format."
            return
        }
        if (password.isBlank()) {
            errorMessage = "Please enter your password."
            return
        }

        isLoading = true
        viewModel.signIn(email.trim(), password) { result: AuthResult ->
            isLoading = false
            if (result.success) {
                if (result.isOffline) {
                    Toast.makeText(context, "Signed in using local vault session (Offline Mode).", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Welcome back to Zuppi!", Toast.LENGTH_SHORT).show()
                }
                onAuthSuccess()
            } else {
                errorMessage = result.message ?: "Authentication failed. Please check your credentials or try offline mode."
            }
        }
    }

    fun executeSignUp() {
        errorMessage = null
        infoMessage = null
        if (fullName.isBlank()) {
            errorMessage = "Please enter your full name."
            return
        }
        if (email.isBlank()) {
            errorMessage = "Please enter your email address."
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            errorMessage = "Please enter a valid email format."
            return
        }
        if (password.length < 6) {
            errorMessage = "Password must be at least 6 characters long."
            return
        }
        if (password != confirmPassword) {
            errorMessage = "Passwords do not match."
            return
        }

        isLoading = true
        viewModel.signUp(email.trim(), password, fullName.trim()) { result: AuthResult ->
            isLoading = false
            if (result.success) {
                if (result.requiresEmailConfirmation) {
                    infoMessage = result.message ?: "Registration successful! Please check your email to verify your account, then sign in."
                    isSignUp = false
                    password = ""
                    confirmPassword = ""
                } else {
                    Toast.makeText(context, "Account created successfully! Welcome to Zuppi.", Toast.LENGTH_LONG).show()
                    onAuthSuccess()
                }
            } else {
                errorMessage = result.message ?: "Unable to create account. Please check your details."
            }
        }
    }

    val motionMs = ZenithTheme.motionSpec.durationMs(220)
    val signInTabBg by animateColorAsState(
        targetValue = if (!isSignUp) ZenithTheme.solidIndigo else Color.Transparent,
        animationSpec = tween(motionMs),
        label = "auth_tab_signin"
    )
    val signUpTabBg by animateColorAsState(
        targetValue = if (isSignUp) ZenithTheme.solidGreen else Color.Transparent,
        animationSpec = tween(motionMs),
        label = "auth_tab_signup"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = ZenithTheme.backgroundBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .dismissKeyboardOnTap()
            .testTag("zenith_auth_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            // Top Bar with Back & Security Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        onBackToSplash()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ZenithTheme.cardSurface)
                        .border(1.dp, ZenithTheme.borderColor, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = ZenithTheme.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ZenithTheme.accentGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ZenithTheme.accentGreen.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = ZenithTheme.accentGreen,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "ENCRYPTED VAULT",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.accentGreen,
                            letterSpacing = 0.9.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(headerSpacing))

            // Zenith Logo Header
            Box(contentAlignment = Alignment.Center) {
                ZenithLogo(size = logoSize)
            }

            Spacer(modifier = Modifier.height(if (imeVisible) 8.dp else 14.dp))

            AnimatedContent(
                targetState = isSignUp,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 8 })
                        .togetherWith(fadeOut(tween(140)))
                },
                label = "auth_headline_transition"
            ) { signUpMode ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (signUpMode) "Create Your Zuppi Vault" else "Welcome Back to Zuppi",
                        fontSize = if (imeVisible) 20.sp else 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ZenithTheme.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    if (!imeVisible) {
                        Text(
                            text = if (signUpMode) {
                                "Sync across devices, unlock AI insights & shared family ledgers"
                            } else {
                                "Sign in to sync your personal & family wealth ledger"
                            },
                            fontSize = 12.5.sp,
                            color = ZenithTheme.textSecondary,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (imeVisible) 12.dp else 20.dp))

            // Segmented Switcher (Sign In / Create Account)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ZenithTheme.cardVariantSurface,
                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(signInTabBg)
                            .clickable {
                                isSignUp = false
                                errorMessage = null
                                infoMessage = null
                            }
                            .testTag("tab_sign_in"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Sign In",
                            fontSize = 13.5.sp,
                            fontWeight = if (!isSignUp) FontWeight.Bold else FontWeight.Medium,
                            color = if (!isSignUp) ZenithTheme.onAccentFill else ZenithTheme.textSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(signUpTabBg)
                            .clickable {
                                isSignUp = true
                                errorMessage = null
                                infoMessage = null
                            }
                            .testTag("tab_create_account"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Create Account",
                            fontSize = 13.5.sp,
                            fontWeight = if (isSignUp) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSignUp) Color.White else ZenithTheme.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Info / Success Banner
            AnimatedVisibility(visible = infoMessage != null) {
                infoMessage?.let { info ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ZenithTheme.accentGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ZenithTheme.accentGreen.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ZenithTheme.accentGreen, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = info, fontSize = 12.sp, color = ZenithTheme.textPrimary, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Error Banner + Quick Offline Vault Fallback
            AnimatedVisibility(visible = errorMessage != null) {
                errorMessage?.let { error ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ZenithTheme.accentRed.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ZenithTheme.accentRed.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ZenithTheme.accentRed, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = error, fontSize = 12.sp, color = ZenithTheme.textPrimary, modifier = Modifier.weight(1f))
                            }

                            val isNetworkOrCloudError = error.contains("network", ignoreCase = true) ||
                                error.contains("connect", ignoreCase = true) ||
                                error.contains("reach", ignoreCase = true) ||
                                error.contains("offline", ignoreCase = true) ||
                                error.contains("internet", ignoreCase = true)

                            if (isNetworkOrCloudError) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onContinueAsGuest,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .testTag("auth_btn_offline_fallback"),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen)
                                ) {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Continue in Offline Vault (No Cloud Required)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Main Auth Form Card
            CleanCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                backgroundColor = ZenithTheme.cardGlassBackground,
                borderColor = ZenithTheme.borderColor,
                contentPadding = PaddingValues(18.dp)
            ) {
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (isSignUp) ZenithTheme.accentGreen else ZenithTheme.accentIndigo,
                    unfocusedBorderColor = ZenithTheme.borderColor,
                    focusedContainerColor = ZenithTheme.cardVariantSurface,
                    unfocusedContainerColor = ZenithTheme.cardVariantSurface,
                    focusedTextColor = ZenithTheme.textPrimary,
                    unfocusedTextColor = ZenithTheme.textPrimary
                )

                AnimatedVisibility(visible = isSignUp) {
                    Column {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = {
                                fullName = it
                                errorMessage = null
                            },
                            label = { Text("Full Name") },
                            placeholder = { Text("e.g. Arun Roshan", color = ZenithTheme.textMuted) },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = ZenithTheme.textSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(onNext = { emailFocus.requestFocus() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewOnFocus(nameBring)
                                .testTag("auth_input_name")
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Email Field
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        errorMessage = null
                    },
                    label = { Text("Email Address") },
                    placeholder = { Text("name@example.com", color = ZenithTheme.textMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null, tint = ZenithTheme.textSecondary) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(emailFocus)
                        .bringIntoViewOnFocus(emailBring)
                        .testTag("auth_input_email")
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Password Field
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = { Text("Password") },
                    placeholder = { Text("••••••••", color = ZenithTheme.textMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = ZenithTheme.textSecondary) },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = ZenithTheme.textSecondary
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { confirmPasswordFocus.requestFocus() },
                        onDone = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            executeSignIn()
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(passwordFocus)
                        .bringIntoViewOnFocus(passwordBring)
                        .testTag("auth_input_password")
                )

                AnimatedVisibility(visible = isSignUp) {
                    Column {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                errorMessage = null
                            },
                            label = { Text("Confirm Password") },
                            placeholder = { Text("••••••••", color = ZenithTheme.textMuted) },
                            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = ZenithTheme.textSecondary) },
                            trailingIcon = {
                                IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                                    Icon(
                                        imageVector = if (confirmPasswordVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = if (confirmPasswordVisible) "Hide password" else "Show password",
                                        tint = ZenithTheme.textSecondary
                                    )
                                }
                            },
                            visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    executeSignUp()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(confirmPasswordFocus)
                                .bringIntoViewOnFocus(confirmBring)
                                .testTag("auth_input_confirm_password")
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val hasLength = password.length >= 6
                            val matches = confirmPassword.isNotEmpty() && password == confirmPassword
                            PasswordRulePill(
                                text = "6+ chars",
                                satisfied = hasLength,
                                modifier = Modifier.weight(1f)
                            )
                            PasswordRulePill(
                                text = "Passwords match",
                                satisfied = matches,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (!isSignUp) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                                forgotPasswordEmail = email
                                forgotPasswordSent = false
                                showForgotPasswordSheet = true
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = "Forgot Password?",
                                fontSize = 12.sp,
                                color = ZenithTheme.accentAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(14.dp))
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (isSignUp) executeSignUp() else executeSignIn()
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("auth_btn_submit"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSignUp) ZenithTheme.solidGreen else ZenithTheme.solidIndigo
                    )
                ) {
                    val submitFg = if (isSignUp) Color.White else ZenithTheme.onAccentFill
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = submitFg,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isSignUp) "Creating account..." else "Restoring vault...",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = submitFg
                        )
                    } else {
                        Text(
                            text = if (isSignUp) "Create Account" else "Sign In",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = submitFg
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = ZenithTheme.borderColor)
                    Text(
                        text = "or",
                        fontSize = 12.sp,
                        color = ZenithTheme.textMuted,
                        fontWeight = FontWeight.Medium
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = ZenithTheme.borderColor)
                }

                Spacer(modifier = Modifier.height(12.dp))

                GoogleSignInButton(
                    isLoading = isGoogleLoading,
                    enabled = !isLoading && !isGoogleLoading,
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        errorMessage = null
                        infoMessage = null
                        isGoogleLoading = true
                        coroutineScope.launch {
                            when (val result = GoogleSignInHelper.requestGoogleIdToken(context)) {
                                is GoogleCredentialResult.Success -> {
                                    viewModel.signInWithGoogleIdToken(
                                        idToken = result.idToken,
                                        rawNonce = result.rawNonce,
                                        fallbackEmail = result.email,
                                        fallbackName = result.displayName,
                                        fallbackAvatarUrl = result.avatarUrl
                                    ) { res ->
                                        isGoogleLoading = false
                                        res.onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            onAuthSuccess()
                                        }.onFailure { err ->
                                            errorMessage = err.message ?: "Google Sign-In failed."
                                        }
                                    }
                                }
                                is GoogleCredentialResult.FallbackToOAuth -> {
                                    viewModel.signInWithGoogleOAuth { res ->
                                        isGoogleLoading = false
                                        res.onSuccess { msg ->
                                            infoMessage = msg
                                        }.onFailure { err ->
                                            errorMessage = err.message ?: "Google Sign-In failed (${result.reason})."
                                        }
                                    }
                                }
                                is GoogleCredentialResult.Cancelled -> {
                                    isGoogleLoading = false
                                }
                                is GoogleCredentialResult.Error -> {
                                    isGoogleLoading = false
                                    errorMessage = result.message
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("auth_btn_google")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Offline Vault / Guest Alternative
            OutlinedButton(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    onContinueAsGuest()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("auth_btn_guest_mode"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ZenithTheme.textSecondary)
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = ZenithTheme.accentAmber)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Open Offline Vault (Guest Mode)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZenithTheme.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    // Redesigned Forgot Password Bottom-Anchored Sheet
    if (showForgotPasswordSheet) {
        val resetBring = remember { BringIntoViewRequester() }
        ZenithFormDialogScaffold(
            onDismissRequest = { showForgotPasswordSheet = false },
            anchorBottom = true,
            header = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ZenithTheme.accentAmber.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LockReset, contentDescription = null, tint = ZenithTheme.accentAmber, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                text = if (forgotPasswordSent) "Reset Link Sent" else "Reset Password",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary
                            )
                            Text(
                                text = "Recover access to your encrypted vault",
                                fontSize = 11.sp,
                                color = ZenithTheme.textSecondary
                            )
                        }
                    }
                    IconButton(onClick = { showForgotPasswordSheet = false }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                    }
                }
            },
            footer = {
                if (forgotPasswordSent) {
                    Button(
                        onClick = { showForgotPasswordSheet = false },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showForgotPasswordSheet = false },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Cancel", color = ZenithTheme.textSecondary)
                        }
                        Button(
                            enabled = !isResettingPassword,
                            onClick = {
                                val cleanEmail = forgotPasswordEmail.trim()
                                if (cleanEmail.isNotBlank() && android.util.Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
                                    isResettingPassword = true
                                    viewModel.resetPassword(cleanEmail) { result ->
                                        isResettingPassword = false
                                        if (result.success) {
                                            forgotPasswordSent = true
                                        } else {
                                            Toast.makeText(
                                                context,
                                                result.message ?: "Could not send reset instructions. Please check connection.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                } else {
                                    Toast.makeText(context, "Please enter a valid email address.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                            modifier = Modifier.weight(1.4f).height(48.dp)
                        ) {
                            if (isResettingPassword) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Text("Send Reset Link", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        ) {
            if (forgotPasswordSent) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ZenithTheme.accentGreen.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ZenithTheme.accentGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "A password recovery email has been sent to $forgotPasswordEmail.",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenithTheme.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Follow the link in your inbox to set a new password, then sign in.",
                            fontSize = 12.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }
                }
            } else {
                Text(
                    text = "Enter your registered email address and we'll send instructions to reset your password.",
                    fontSize = 12.5.sp,
                    color = ZenithTheme.textSecondary,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = forgotPasswordEmail,
                    onValueChange = { forgotPasswordEmail = it },
                    label = { Text("Email Address") },
                    placeholder = { Text("name@example.com") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null, tint = ZenithTheme.textSecondary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus(resetBring)
                )
            }
        }
    }
}

@Composable
private fun PasswordRulePill(
    text: String,
    satisfied: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = if (satisfied) ZenithTheme.accentGreen else ZenithTheme.textMuted
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (satisfied) ZenithTheme.accentGreen.copy(alpha = 0.12f) else ZenithTheme.cardVariantSurface,
        border = BorderStroke(1.dp, if (satisfied) ZenithTheme.accentGreen.copy(alpha = 0.35f) else ZenithTheme.borderColor),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (satisfied) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                fontSize = 11.sp,
                fontWeight = if (satisfied) FontWeight.Bold else FontWeight.Normal,
                color = if (satisfied) ZenithTheme.accentGreen else ZenithTheme.textSecondary,
                maxLines = 1
            )
        }
    }
}
