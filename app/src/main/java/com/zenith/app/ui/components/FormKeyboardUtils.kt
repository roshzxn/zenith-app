package com.zenith.app.ui.components

import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.zenith.app.R
import com.zenith.app.ui.theme.ZenithTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dismisses focus and hides the software keyboard when tapping empty non-interactive areas.
 */
fun Modifier.dismissKeyboardOnTap(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    pointerInput(focusManager, keyboardController) {
        detectTapGestures(
            onTap = {
                focusManager.clearFocus()
                keyboardController?.hide()
            }
        )
    }
}

/**
 * Scrolls the parent container so a focused field remains comfortably visible above the IME.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bringIntoViewOnFocus(
    requester: BringIntoViewRequester
): Modifier = composed {
    val coroutineScope = rememberCoroutineScope()
    this
        .bringIntoViewRequester(requester)
        .onFocusEvent { focusState ->
            if (focusState.isFocused) {
                coroutineScope.launch {
                    delay(120L)
                    runCatching { requester.bringIntoView() }
                }
            }
        }
}

@Composable
fun ConfigureDialogImeWindow() {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.let { win ->
            runCatching {
                // Standard Compose Dialog uses a floating window (windowIsFloating = true);
                // keeping decorFitsSystemWindows = true with ADJUST_RESIZE allows the system
                // to physically resize the dialog above the nav bar and IME on Android 16.
                WindowCompat.setDecorFitsSystemWindows(win, true)
                win.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                @Suppress("DEPRECATION")
                val desiredSoftInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
                if (win.attributes.softInputMode != desiredSoftInputMode) {
                    win.setSoftInputMode(desiredSoftInputMode)
                }
            }
        }
    }
}

/**
 * Standardized edge-to-edge, IME-aware form container for Zenith dialogs & bottom sheets.
 *
 * Uses a non-floating [ComponentDialog] window (`android:windowIsFloating = false`) so Android 15/16
 * dispatches real `statusBars`, `navigationBars`, and `ime` WindowInsets directly to the dialog,
 * keeping headers and sticky Save CTAs visible above the soft keyboard at all times.
 */
@Composable
fun ZenithFormDialogScaffold(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    anchorBottom: Boolean = false,
    dismissOnClickOutside: Boolean = true,
    maxWidth: Dp = 520.dp,
    shape: Shape = if (anchorBottom) {
        RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
    } else {
        RoundedCornerShape(24.dp)
    },
    borderColor: Color = ZenithTheme.borderColor,
    containerColor: Color = ZenithTheme.cardSurface,
    scrollState: ScrollState = rememberScrollState(),
    header: (@Composable ColumnScope.() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val view = LocalView.current
    val parentComposition = rememberCompositionContext()
    val layoutDirection = LocalLayoutDirection.current

    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentModifier by rememberUpdatedState(modifier)
    val currentAnchorBottom by rememberUpdatedState(anchorBottom)
    val currentDismissOnClickOutside by rememberUpdatedState(dismissOnClickOutside)
    val currentMaxWidth by rememberUpdatedState(maxWidth)
    val currentShape by rememberUpdatedState(shape)
    val currentBorderColor by rememberUpdatedState(borderColor)
    val currentContainerColor by rememberUpdatedState(containerColor)
    val currentScrollState by rememberUpdatedState(scrollState)
    val currentHeader by rememberUpdatedState(header)
    val currentFooter by rememberUpdatedState(footer)
    val currentContent by rememberUpdatedState(content)

    val dialogHolder = remember(view) {
        val dialog = ComponentDialog(view.context, R.style.ZenithEdgeToEdgeDialogTheme).apply {
            setCanceledOnTouchOutside(false)
            onBackPressedDispatcher.addCallback(this) {
                currentOnDismiss()
            }
            window?.let { win ->
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                @Suppress("DEPRECATION")
                win.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED
                )
                win.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                win.clearFlags(
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_DIM_BEHIND
                )
                win.decorView.let { decor ->
                    decor.setViewTreeLifecycleOwner(view.findViewTreeLifecycleOwner())
                    decor.setViewTreeViewModelStoreOwner(view.findViewTreeViewModelStoreOwner())
                    decor.setViewTreeSavedStateRegistryOwner(view.findViewTreeSavedStateRegistryOwner())
                }
            }
        }

        val composeView = ComposeView(view.context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setParentCompositionContext(parentComposition)
            setContent {
                val focusManager = LocalFocusManager.current
                val keyboardController = LocalSoftwareKeyboardController.current
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Edge-to-edge dim scrim
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.48f))
                                .then(
                                    if (currentDismissOnClickOutside) {
                                        Modifier.pointerInput(Unit) {
                                            detectTapGestures {
                                                focusManager.clearFocus()
                                                keyboardController?.hide()
                                                currentOnDismiss()
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars.union(WindowInsets.ime)
                                        .only(WindowInsetsSides.Bottom)
                                )
                                .windowInsetsPadding(
                                    WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)
                                )
                                .padding(
                                    horizontal = if (currentAnchorBottom) 10.dp else 14.dp,
                                    vertical = if (currentAnchorBottom) 8.dp else 16.dp
                                ),
                            contentAlignment = if (currentAnchorBottom) Alignment.BottomCenter else Alignment.Center
                        ) {
                            Surface(
                                shape = currentShape,
                                color = currentContainerColor,
                                border = BorderStroke(1.dp, currentBorderColor),
                                shadowElevation = 12.dp,
                                modifier = currentModifier
                                    .widthIn(max = currentMaxWidth)
                                    .fillMaxWidth()
                                    .heightIn(max = 760.dp)
                                    .dismissKeyboardOnTap()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    currentHeader?.let { hdr ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
                                            content = hdr
                                        )
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f, fill = false)
                                            .verticalScroll(currentScrollState)
                                            .padding(
                                                start = 20.dp,
                                                end = 20.dp,
                                                top = if (currentHeader == null) 20.dp else 6.dp,
                                                bottom = if (currentFooter == null) 20.dp else 14.dp
                                            ),
                                        content = currentContent
                                    )

                                    currentFooter?.let { ftr ->
                                        HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.65f))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(currentContainerColor)
                                                .verticalScroll(rememberScrollState())
                                                .padding(horizontal = 20.dp, vertical = 14.dp),
                                            content = ftr
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        dialog.setContentView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        dialog to composeView
    }

    DisposableEffect(dialogHolder) {
        val (dialog, _) = dialogHolder
        dialog.show()
        onDispose {
            dialog.dismiss()
            dialogHolder.second.disposeComposition()
        }
    }
}
