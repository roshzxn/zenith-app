package com.zenith.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenith.app.data.upi.AppNotificationGroup
import com.zenith.app.data.upi.MessengerFilterMode
import com.zenith.app.data.upi.NotificationAppPolicyStore
import com.zenith.app.data.upi.ParserProfile
import com.zenith.app.data.upi.SelectableNotificationApp
import com.zenith.app.ui.theme.ZenithTheme

private enum class AppSelectorFilter(val label: String) {
    INSTALLED("Installed"),
    UPI_BANKS("UPI & Banks"),
    SMS_WHATSAPP("SMS & WhatsApp"),
    ENABLED("Enabled"),
    ALL("All")
}

/**
 * Interactive app picker letting users decide exactly which installed apps Zenith can read
 * notifications from, including granular WhatsApp chat-blocking controls and custom apps.
 */
@Composable
fun NotificationAppSelectorDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val policyVersion by NotificationAppPolicyStore.policyVersion.collectAsStateWithLifecycle()
    val diagnostics by NotificationAppPolicyStore.recentDiagnostics.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppSelectorFilter.INSTALLED) }
    var customPackageText by remember { mutableStateOf("") }
    var showAddCustom by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }

    val messengerMode = remember(policyVersion) {
        NotificationAppPolicyStore.getMessengerFilterMode(context)
    }

    val allApps = remember(policyVersion) {
        NotificationAppPolicyStore.getSelectableApps(context)
    }

    val filteredApps = remember(allApps, searchQuery, activeFilter) {
        val q = searchQuery.trim()
        allApps.filter { app ->
            val matchesFilter = when (activeFilter) {
                AppSelectorFilter.INSTALLED -> app.isInstalled || app.isEnabled
                AppSelectorFilter.UPI_BANKS ->
                    app.group == AppNotificationGroup.UPI_WALLET || app.group == AppNotificationGroup.BANK_CARD
                AppSelectorFilter.SMS_WHATSAPP ->
                    app.group == AppNotificationGroup.SMS || app.group == AppNotificationGroup.MESSAGING
                AppSelectorFilter.ENABLED -> app.isEnabled
                AppSelectorFilter.ALL -> true
            }
            val matchesQuery = q.isBlank() ||
                app.displayName.contains(q, ignoreCase = true) ||
                app.packageName.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val enabledInstalledCount = remember(allApps) {
        allApps.count { it.isEnabled && (it.isInstalled || it.isBuiltIn) }
    }

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("notification_app_selector_dialog"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ZenithTheme.accentCyan.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Apps,
                            contentDescription = null,
                            tint = ZenithTheme.accentCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Notification App Selection",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "$enabledInstalledCount apps enabled • WhatsApp: ${messengerMode.label}",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("close_app_selector")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                }
            }
        },
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        NotificationAppPolicyStore.applyPreset(context, "RESET_DEFAULTS")
                        Toast.makeText(context, "Reset to safe financial defaults", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ZenithTheme.borderColor),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text("Reset Defaults", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textSecondary)
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(46.dp)
                        .testTag("btn_done_app_selector")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Selection", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    ) {
        // Dedicated WhatsApp / Messaging Shield Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ZenithTheme.cardVariantSurface,
            border = BorderStroke(
                1.dp,
                if (messengerMode == MessengerFilterMode.OFF) ZenithTheme.borderColor else ZenithTheme.accentAmber.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("whatsapp_filter_policy_card")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = if (messengerMode == MessengerFilterMode.OFF) ZenithTheme.accentGreen else ZenithTheme.accentAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "WhatsApp & Chat Filter",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary
                            )
                            Text(
                                text = messengerMode.description,
                                fontSize = 10.5.sp,
                                color = ZenithTheme.textSecondary,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MessengerFilterMode.entries.forEach { mode ->
                        val selected = messengerMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                if (mode == MessengerFilterMode.OFF) ZenithTheme.solidGreen else ZenithTheme.solidIndigo
                            } else {
                                ZenithTheme.cardSurface
                            },
                            border = BorderStroke(1.dp, if (selected) Color.Transparent else ZenithTheme.borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    NotificationAppPolicyStore.setMessengerFilterMode(context, mode)
                                }
                                .testTag("whatsapp_mode_${mode.name.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (mode) {
                                        MessengerFilterMode.OFF -> "Off"
                                        MessengerFilterMode.STRICT_BANK_ALERTS_ONLY -> "Bank Alerts"
                                        MessengerFilterMode.ALL_FINANCIAL -> "All Pay"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        if (mode == MessengerFilterMode.OFF) Color.White else ZenithTheme.onAccentFill
                                    } else {
                                        ZenithTheme.textSecondary
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search installed apps
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search installed apps or package...", fontSize = 13.sp, color = ZenithTheme.textMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = ZenithTheme.textSecondary) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = ZenithTheme.textSecondary)
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ZenithTheme.accentCyan,
                unfocusedBorderColor = ZenithTheme.borderColor,
                focusedContainerColor = ZenithTheme.cardVariantSurface,
                unfocusedContainerColor = ZenithTheme.cardVariantSurface,
                focusedTextColor = ZenithTheme.textPrimary,
                unfocusedTextColor = ZenithTheme.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_notification_apps_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Category Filter Row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(AppSelectorFilter.entries) { filter ->
                val isSelected = activeFilter == filter
                FilterChip(
                    colors = ZenithTheme.filterChipColors(),
                    border = ZenithTheme.filterChipBorder(selected = isSelected),
                    selected = isSelected,
                    onClick = { activeFilter = filter },
                    label = { Text(filter.label, fontSize = 11.5.sp, maxLines = 1) },
                    modifier = Modifier.testTag("app_filter_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Utility Row: Custom package & Diagnostics
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = { showAddCustom = !showAddCustom },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(15.dp), tint = ZenithTheme.accentCyan)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Package", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.accentCyan)
            }
            TextButton(
                onClick = { showDiagnostics = !showDiagnostics },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(15.dp), tint = ZenithTheme.accentIndigo)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Filter Log (${diagnostics.size})", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.accentIndigo)
            }
        }

        if (showAddCustom) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customPackageText,
                    onValueChange = { customPackageText = it.trim() },
                    label = { Text("App Package Name", fontSize = 12.sp) },
                    placeholder = { Text("com.example.bankapp", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (customPackageText.contains(".")) {
                            NotificationAppPolicyStore.setPackageEnabled(
                                context = context,
                                packageName = customPackageText,
                                enabled = true,
                                customProfile = ParserProfile.BANK_OR_SMS
                            )
                            Toast.makeText(context, "Added $customPackageText", Toast.LENGTH_SHORT).show()
                            customPackageText = ""
                            showAddCustom = false
                        }
                    },
                    enabled = customPackageText.contains("."),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidIndigo)
                ) {
                    Text("Add", fontSize = 12.sp, color = ZenithTheme.onAccentFill, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showDiagnostics) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ZenithTheme.cardVariantSurface,
                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Recent Notification Filter Decisions (On-Device)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary
                    )
                    if (diagnostics.isEmpty()) {
                        Text(
                            text = "No notifications evaluated yet in this session.",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary
                        )
                    } else {
                        diagnostics.take(8).forEach { diag ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${diag.appName}: ${diag.decision}",
                                    fontSize = 10.5.sp,
                                    color = if (diag.accepted) ZenithTheme.accentGreen else ZenithTheme.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredApps.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ZenithTheme.cardVariantSurface,
                border = BorderStroke(1.dp, ZenithTheme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.SearchOff, contentDescription = null, tint = ZenithTheme.textMuted, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("No matching apps found", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary)
                    Text(
                        "Try switching to 'All' or add a custom package name above.",
                        fontSize = 11.sp,
                        color = ZenithTheme.textSecondary
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredApps.forEach { app ->
                    SelectableAppRow(
                        app = app,
                        onToggle = { enabled ->
                            NotificationAppPolicyStore.setPackageEnabled(
                                context = context,
                                packageName = app.packageName,
                                enabled = enabled
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectableAppRow(
    app: SelectableNotificationApp,
    onToggle: (Boolean) -> Unit
) {
    val iconBitmap = remember(app.packageName, app.icon) {
        app.icon?.let { drawableToBitmap(it) }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (app.isEnabled) ZenithTheme.accentGreen.copy(alpha = 0.08f) else ZenithTheme.cardVariantSurface,
        border = BorderStroke(
            1.dp,
            if (app.isEnabled) ZenithTheme.accentGreen.copy(alpha = 0.35f) else ZenithTheme.borderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onToggle(!app.isEnabled) }
            .testTag("app_policy_row_${app.packageName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap.asImageBitmap(),
                    contentDescription = app.displayName,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ZenithTheme.accentIndigo.copy(alpha = 0.14f))
                        .border(1.dp, ZenithTheme.borderColor, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (app.group) {
                            AppNotificationGroup.UPI_WALLET -> Icons.Default.Payment
                            AppNotificationGroup.BANK_CARD -> Icons.Default.AccountBalance
                            AppNotificationGroup.SMS -> Icons.Default.Sms
                            AppNotificationGroup.MESSAGING -> Icons.Default.Chat
                            AppNotificationGroup.OTHER -> Icons.Default.Apps
                        },
                        contentDescription = null,
                        tint = ZenithTheme.accentIndigo,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = app.displayName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (app.isInstalled) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ZenithTheme.accentCyan.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Installed",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentCyan,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${app.group.label} • ${app.packageName}",
                    fontSize = 10.5.sp,
                    color = ZenithTheme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = app.isEnabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("switch_app_${app.packageName}"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ZenithTheme.solidGreen,
                    uncheckedThumbColor = ZenithTheme.textSecondary,
                    uncheckedTrackColor = ZenithTheme.cardSurface
                )
            )
        }
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap? {
    return runCatching {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = drawable.intrinsicWidth.coerceAtLeast(72)
        val height = drawable.intrinsicHeight.coerceAtLeast(72)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bmp
    }.getOrNull()
}
