package com.zenith.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenith.app.ui.theme.CashFlowTheme
import com.zenith.app.ui.theme.ZenithTheme

/**
 * Allows users to customize a launcher widget's display title and privacy masking when added.
 */
class ZenithWidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)
        val defaultTitle = info?.loadLabel(packageManager)?.takeIf { it.isNotBlank() } ?: "Zenith Widget"
        val existingTitle = ZenithWidgetDataHelper.getCustomTitle(this, appWidgetId, defaultTitle)
        val existingMasked = getSharedPreferences("zenith_launcher_widget_config", MODE_PRIVATE)
            .getBoolean("mask_$appWidgetId", false)

        val isDark = getSharedPreferences("zenith_prefs", MODE_PRIVATE).getBoolean("is_dark_mode", true)

        setContent {
            CashFlowTheme(isDarkMode = isDark) {
                var customTitle by remember { mutableStateOf(existingTitle) }
                var hideAmounts by remember { mutableStateOf(existingMasked) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ZenithTheme.backgroundBrush)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = ZenithTheme.cardSurface,
                            border = BorderStroke(1.dp, ZenithTheme.borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(22.dp)) {
                                Text(
                                    text = "Configure Launcher Widget",
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textPrimary
                                )
                                Text(
                                    text = "Customize label and balance privacy on your home screen.",
                                    fontSize = 12.sp,
                                    color = ZenithTheme.textSecondary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                OutlinedTextField(
                                    value = customTitle,
                                    onValueChange = { customTitle = it },
                                    label = { Text("Widget Title") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Mask Amounts",
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ZenithTheme.textPrimary
                                        )
                                        Text(
                                            text = "Hide balances even when app privacy mode is off",
                                            fontSize = 11.sp,
                                            color = ZenithTheme.textSecondary
                                        )
                                    }
                                    Switch(
                                        checked = hideAmounts,
                                        onCheckedChange = { hideAmounts = it }
                                    )
                                }

                                Spacer(modifier = Modifier.height(20.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { finish() },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Cancel")
                                    }
                                    Button(
                                        onClick = {
                                            ZenithWidgetDataHelper.saveWidgetConfig(
                                                context = this@ZenithWidgetConfigActivity,
                                                appWidgetId = appWidgetId,
                                                customTitle = customTitle.ifBlank { defaultTitle },
                                                forceHideAmounts = hideAmounts
                                            )
                                            ZenithWidgetUpdater.requestAllUpdates(this@ZenithWidgetConfigActivity)
                                            val resultIntent = Intent().putExtra(
                                                AppWidgetManager.EXTRA_APPWIDGET_ID,
                                                appWidgetId
                                            )
                                            setResult(Activity.RESULT_OK, resultIntent)
                                            finish()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = ZenithTheme.solidGreen),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Save Widget", fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
