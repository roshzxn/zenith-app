package com.zenith.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.data.update.AppReleaseEntry
import com.zenith.app.data.update.AppUpdateService
import com.zenith.app.data.update.AppUpdateUiState
import com.zenith.app.ui.theme.ZenithTheme
import java.util.Locale

@Composable
fun InAppUpdateAndChangelogModal(
    state: AppUpdateUiState,
    onCheckNow: () -> Unit,
    onDownloadAndInstall: () -> Unit,
    onInstallDownloaded: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onSkipVersion: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val latest = state.latestRelease

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("in_app_update_modal"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    LiquidGlassIconBadge(
                        icon = if (state.isUpdateAvailable) Icons.Rounded.SystemUpdate else Icons.Rounded.NewReleases,
                        tint = if (state.isUpdateAvailable) ZenithTheme.accentGreen else ZenithTheme.accentIndigo,
                        size = 40.dp,
                        iconSize = 20.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Updates & Upgrade Log",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Installed v${state.currentVersion} (Build ${state.currentBuildCode})",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("close_update_modal")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                }
            }
        },
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    state.isDownloading -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = if (state.totalBytes > 0L) {
                                    "Downloading ${(state.downloadProgress * 100).toInt()}%..."
                                } else {
                                    "Downloading update..."
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    state.needsInstallPermission -> {
                        Button(
                            onClick = onGrantInstallPermission,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidAmber,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Allow App Installs in Settings", fontWeight = FontWeight.Bold)
                        }
                    }

                    state.downloadedApkPath != null -> {
                        Button(
                            onClick = onInstallDownloaded,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_install_downloaded_apk")
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Install Update Now", fontWeight = FontWeight.Bold)
                        }
                    }

                    state.isUpdateAvailable && latest != null -> {
                        if (latest.apkDownloadUrl != null) {
                            Button(
                                onClick = onDownloadAndInstall,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ZenithTheme.solidGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("btn_download_update")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                val sizeLabel = if (latest.apkSizeBytes > 0) {
                                    " (${formatMegabytes(latest.apkSizeBytes)})"
                                } else ""
                                Text("Download & Install ${latest.tagName}$sizeLabel", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(latest.htmlUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ZenithTheme.solidIndigo,
                                    contentColor = ZenithTheme.onAccentFill
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open Release ${latest.tagName}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    else -> {
                        Button(
                            onClick = onCheckNow,
                            enabled = !state.isChecking,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidIndigo,
                                contentColor = ZenithTheme.onAccentFill
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("btn_check_updates_now")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.isChecking) "Checking for updates..." else "Check for Updates",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (state.isUpdateAvailable && latest != null && !state.isDownloading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSkipVersion(latest.tagName) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Skip ${latest.tagName}", fontSize = 12.sp, color = ZenithTheme.textSecondary)
                        }
                        OutlinedButton(
                            onClick = onCheckNow,
                            enabled = !state.isChecking,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Re-check", fontSize = 12.sp, color = ZenithTheme.textPrimary)
                        }
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Update Status Summary Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (state.isUpdateAvailable) {
                    ZenithTheme.accentGreen.copy(alpha = 0.11f)
                } else {
                    ZenithTheme.cardVariantSurface
                },
                border = BorderStroke(
                    width = 0.85.dp,
                    color = if (state.isUpdateAvailable) {
                        ZenithTheme.accentGreen.copy(alpha = 0.35f)
                    } else {
                        ZenithTheme.borderColor
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                state.isChecking -> "Checking for updates..."
                                state.isUpdateAvailable && latest != null -> "New Version Ready: ${latest.tagName}"
                                state.errorMessage != null -> "Unable to check right now"
                                else -> "You're on the latest version"
                            },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.isUpdateAvailable) ZenithTheme.accentGreen else ZenithTheme.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ZenithTheme.cardSurface
                        ) {
                            Text(
                                text = "Official Release",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZenithTheme.accentIndigo,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (state.isDownloading) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(ZenithTheme.borderColor)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(state.downloadProgress.coerceIn(0.02f, 1f))
                                    .clip(CircleShape)
                                    .background(ZenithTheme.accentGreen)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val progressTxt = if (state.totalBytes > 0) {
                            "${formatMegabytes(state.downloadedBytes)} / ${formatMegabytes(state.totalBytes)}"
                        } else {
                            formatMegabytes(state.downloadedBytes)
                        }
                        Text(
                            text = "Downloading APK: $progressTxt",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary
                        )
                    } else if (!state.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Unable to check for updates right now. Please try again later.",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary
                        )
                    } else if (state.isUpdateAvailable && latest != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${latest.title} • Published ${latest.publishedDate}",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary
                        )
                    } else {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Zuppi automatically checks for signed official updates.",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }
                }
            }

            // 2. Upgrade Log Timeline
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "UPGRADE LOG",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = ZenithTheme.textSecondary
                )
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateService.GITHUB_RELEASES_PAGE))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("All Releases", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.accentIndigo)
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(13.dp), tint = ZenithTheme.accentIndigo)
                }
            }

            state.upgradeLog.forEach { entry ->
                UpgradeLogVersionCard(
                    entry = entry,
                    isInstalled = AppUpdateService.areSameVersion(entry.tagName, state.currentVersion),
                    isNewer = AppUpdateService.isNewerVersion(entry.tagName, state.currentVersion)
                )
            }
        }
    }
}

@Composable
private fun UpgradeLogVersionCard(
    entry: AppReleaseEntry,
    isInstalled: Boolean,
    isNewer: Boolean
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ZenithTheme.cardVariantSurface.copy(alpha = 0.72f),
        border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = when {
                            isNewer -> ZenithTheme.accentGreen.copy(alpha = 0.16f)
                            isInstalled -> ZenithTheme.accentIndigo.copy(alpha = 0.16f)
                            else -> ZenithTheme.cardSurface
                        }
                    ) {
                        Text(
                            text = entry.tagName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isNewer -> ZenithTheme.accentGreen
                                isInstalled -> ZenithTheme.accentIndigo
                                else -> ZenithTheme.textSecondary
                            },
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = entry.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        isNewer -> "New"
                        isInstalled -> "Installed"
                        else -> entry.publishedDate
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isNewer) ZenithTheme.accentGreen else ZenithTheme.textMuted
                )
            }

            if (entry.summaryBullets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    entry.summaryBullets.forEach { bullet ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "•",
                                fontSize = 11.5.sp,
                                color = ZenithTheme.accentCyan,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Text(
                                text = bullet,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = ZenithTheme.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}


private fun formatMegabytes(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
