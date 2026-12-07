package com.zenith.app.ui.components

import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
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
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                @Suppress("DEPRECATION")
                win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            }
        }
    }
}

/**
 * Standardized edge-to-edge, IME-aware form container for Zenith dialogs & bottom sheets.
 *
 * Ensures consistent resizing across Android OEMs, keeps headers/Save CTAs pinned above the
 * software keyboard, scrolls form bodies cleanly, and dismisses the IME on background tap.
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = dismissOnClickOutside
        )
    ) {
        ConfigureDialogImeWindow()

        Box(modifier = Modifier.fillMaxSize()) {
            // Sibling dim scrim covers full edge-to-edge screen without merging dialog semantics
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .then(
                        if (dismissOnClickOutside) {
                            Modifier.pointerInput(onDismissRequest) {
                                detectTapGestures {
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    onDismissRequest()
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
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(
                        horizontal = if (anchorBottom) 10.dp else 14.dp,
                        vertical = if (anchorBottom) 8.dp else 16.dp
                    ),
                contentAlignment = if (anchorBottom) Alignment.BottomCenter else Alignment.Center
            ) {
                Surface(
                    shape = shape,
                    color = containerColor,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = 12.dp,
                    modifier = modifier
                        .widthIn(max = maxWidth)
                        .fillMaxWidth()
                        .heightIn(max = 760.dp)
                        .dismissKeyboardOnTap()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (header != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp),
                                content = header
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(scrollState)
                                .padding(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = if (header == null) 20.dp else 6.dp,
                                    bottom = if (footer == null) 20.dp else 14.dp
                                ),
                            content = content
                        )

                        if (footer != null) {
                            HorizontalDivider(color = ZenithTheme.borderColor.copy(alpha = 0.65f))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(containerColor)
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                content = footer
                            )
                        }
                    }
                }
            }
        }
    }
}
