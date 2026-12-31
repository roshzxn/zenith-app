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
import com.zenith.app.data.update.AppUpdateUiState
import com.zenith.app.ui.theme.ZenithTheme
import java.util.Locale

/**
 * Focused, consumer-grade Update Available popup shown cleanly upon entering
 * the Home screen when a newer stable Zenith release is ready.
 */
@Composable
fun UpdateAvailablePopup(
    state: AppUpdateUiState,
    release: AppReleaseEntry,
    onUpdateNow: () -> Unit,
    onInstallDownloaded: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onLater: (String) -> Unit,
    onSkipVersion: (String) -> Unit,
    onOpenFullChangelog: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val installedTag = if (state.currentVersion.startsWith("v", ignoreCase = true)) {
        state.currentVersion
    } else {
        "v${state.currentVersion}"
    }
    val highlights = if (release.summaryBullets.isNotEmpty()) {
        release.summaryBullets.take(4)
    } else {
        listOf("Performance improvements, reliability updates, and visual polish.")
    }

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("home_update_popup"),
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
                    ZenithLogo(size = 42.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Available",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ZenithTheme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ZenithTheme.accentGreen.copy(alpha = 0.14f),
                            border = BorderStroke(0.75.dp, ZenithTheme.accentGreen.copy(alpha = 0.32f))
                        ) {
                            Text(
                                text = "$installedTag → ${release.tagName}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.accentGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("update_popup_btn_close")
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = ZenithTheme.textSecondary
                    )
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                text = if (state.totalBytes > 0L) {
                                    "Downloading ${(state.downloadProgress * 100).toInt()}%..."
                                } else {
                                    "Downloading update..."
                                },
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    state.needsInstallPermission -> {
                        Button(
                            onClick = onGrantInstallPermission,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidAmber,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Allow App Installs", fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    state.downloadedApkPath != null -> {
                        Button(
                            onClick = onInstallDownloaded,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("update_popup_btn_install")
                        ) {
                            Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Install Update Now", fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    release.apkDownloadUrl != null -> {
                        Button(
                            onClick = onUpdateNow,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("update_popup_btn_now")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            val sizeSuffix = if (release.apkSizeBytes > 0L) {
                                " (${formatUpdateSizeMb(release.apkSizeBytes)})"
                            } else {
                                ""
                            }
                            Text(
                                text = "Update Now$sizeSuffix",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    else -> {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidIndigo,
                                contentColor = ZenithTheme.onAccentFill
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("update_popup_btn_open")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("View Release", fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (!state.isDownloading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onLater(release.tagName) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.85.dp, ZenithTheme.borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("update_popup_btn_later")
                        ) {
                            Text("Later", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textPrimary)
                        }
                        OutlinedButton(
                            onClick = { onSkipVersion(release.tagName) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.85.dp, ZenithTheme.borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .testTag("update_popup_btn_skip")
                        ) {
                            Text(
                                text = "Skip ${release.tagName}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = ZenithTheme.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(
                        onClick = onOpenFullChangelog,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("update_popup_btn_changelog")
                    ) {
                        Text(
                            text = "View full changelog",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZenithTheme.accentIndigo
                        )
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ZenithTheme.cardVariantSurface.copy(alpha = 0.78f),
                border = BorderStroke(0.75.dp, ZenithTheme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = release.title.ifBlank { "Zuppi ${release.tagName}" },
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZenithTheme.textPrimary
                    )
                    Text(
                        text = "Official Release • Published ${release.publishedDate}",
                        fontSize = 11.5.sp,
                        color = ZenithTheme.textSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )

                    if (state.isDownloading) {
                        Spacer(modifier = Modifier.height(12.dp))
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
                        val progressTxt = if (state.totalBytes > 0L) {
                            "${formatUpdateSizeMb(state.downloadedBytes)} / ${formatUpdateSizeMb(state.totalBytes)}"
                        } else {
                            formatUpdateSizeMb(state.downloadedBytes)
                        }
                        Text(
                            text = "Downloading update: $progressTxt",
                            fontSize = 11.5.sp,
                            color = ZenithTheme.textSecondary
                        )
                    } else if (!state.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = state.errorMessage,
                            fontSize = 12.sp,
                            color = ZenithTheme.accentRed,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            highlights.forEach { bullet ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp, end = 9.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(ZenithTheme.accentGreen)
                                    )
                                    Text(
                                        text = bullet,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        color = ZenithTheme.textPrimary.copy(alpha = 0.90f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = ZenithTheme.accentCyan,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Your local data and account stay intact when updating.",
                    fontSize = 11.5.sp,
                    color = ZenithTheme.textSecondary
                )
            }
        }
    }
}

private fun formatUpdateSizeMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
