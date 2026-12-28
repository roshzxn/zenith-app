package com.zenith.app.data.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.zenith.app.BuildConfig
import com.zenith.app.R
import com.zenith.app.data.upi.UpiNotificationListenerService

/**
 * Pure JVM policy deciding when to surface update popups, Home banners, badges,
 * and OS notifications without nagging users.
 */
object UpdateNotificationPolicy {
    const val SNOOZE_DURATION_MS = 24L * 60L * 60L * 1000L
    const val LOGIN_CHECK_MIN_INTERVAL_MS = 15L * 60L * 1000L
    const val COLD_START_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

    fun isStableNewerRelease(release: AppReleaseEntry?, installedVersion: String): Boolean {
        if (release == null || release.isPrerelease || release.tagName.isBlank()) return false
        return AppUpdateService.isNewerVersion(release.tagName, installedVersion)
    }

    fun isSkipped(tagName: String, skippedTag: String?): Boolean {
        if (skippedTag.isNullOrBlank()) return false
        return AppUpdateService.areSameVersion(tagName, skippedTag)
    }

    fun isSnoozed(
        tagName: String,
        snoozedTag: String?,
        snoozedUntilMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (snoozedTag.isNullOrBlank()) return false
        if (!AppUpdateService.areSameVersion(tagName, snoozedTag)) return false
        return nowMillis < snoozedUntilMillis
    }

    fun shouldRunLoginCheck(lastCheckedMillis: Long, nowMillis: Long): Boolean {
        return lastCheckedMillis <= 0L || (nowMillis - lastCheckedMillis) >= LOGIN_CHECK_MIN_INTERVAL_MS
    }

    fun shouldShowBadge(
        latestTag: String,
        installedVersion: String,
        skippedTag: String?,
        isPrerelease: Boolean = false
    ): Boolean {
        if (isPrerelease || latestTag.isBlank()) return false
        if (!AppUpdateService.isNewerVersion(latestTag, installedVersion)) return false
        return !isSkipped(latestTag, skippedTag)
    }

    fun shouldShowHomeBanner(
        latestTag: String,
        installedVersion: String,
        skippedTag: String?,
        snoozedTag: String?,
        snoozedUntilMillis: Long,
        nowMillis: Long,
        isPrerelease: Boolean = false
    ): Boolean {
        if (!shouldShowBadge(latestTag, installedVersion, skippedTag, isPrerelease)) return false
        return !isSnoozed(latestTag, snoozedTag, snoozedUntilMillis, nowMillis)
    }

    fun shouldShowHomePopup(
        latestTag: String,
        installedVersion: String,
        skippedTag: String?,
        snoozedTag: String?,
        snoozedUntilMillis: Long,
        shownInSessionTag: String?,
        nowMillis: Long,
        isPrerelease: Boolean = false
    ): Boolean {
        if (!shouldShowHomeBanner(latestTag, installedVersion, skippedTag, snoozedTag, snoozedUntilMillis, nowMillis, isPrerelease)) {
            return false
        }
        if (!shownInSessionTag.isNullOrBlank() && AppUpdateService.areSameVersion(latestTag, shownInSessionTag)) {
            return false
        }
        return true
    }

    fun shouldPostSystemNotification(
        latestTag: String,
        installedVersion: String,
        skippedTag: String?,
        lastNotifiedTag: String?,
        isPrerelease: Boolean = false
    ): Boolean {
        if (!shouldShowBadge(latestTag, installedVersion, skippedTag, isPrerelease)) return false
        if (!lastNotifiedTag.isNullOrBlank() && AppUpdateService.areSameVersion(latestTag, lastNotifiedTag)) {
            return false
        }
        return true
    }
}

/**
 * Manages the dedicated "App Updates" Android notification channel and background
 * release check triggered by the existing periodic alarm.
 */
object UpdateNotificationManager {
    const val CHANNEL_ID = "zenith_app_updates"
    const val NOTIFICATION_ID = 3_000_001
    private const val PREFS_NAME = "zenith_prefs"
    private const val TAG = "UpdateNotifManager"

    const val KEY_LAST_CHECK = "last_update_check_millis"
    const val KEY_SKIPPED_TAG = "skipped_update_tag"
    const val KEY_SNOOZED_TAG = "snoozed_update_tag"
    const val KEY_SNOOZED_UNTIL = "snoozed_update_until_millis"
    const val KEY_LAST_NOTIFIED_TAG = "last_notified_update_tag"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications when a new version of Zenith is ready to install"
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun cleanupStalePrefsIfUpdated(context: Context, installedVersion: String = BuildConfig.VERSION_NAME) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        var changed = false

        listOf(KEY_SKIPPED_TAG, KEY_SNOOZED_TAG, KEY_LAST_NOTIFIED_TAG).forEach { key ->
            val stored = prefs.getString(key, null)
            if (!stored.isNullOrBlank() && !AppUpdateService.isNewerVersion(stored, installedVersion)) {
                editor.remove(key)
                if (key == KEY_SNOOZED_TAG) editor.remove(KEY_SNOOZED_UNTIL)
                changed = true
            }
        }
        if (changed) {
            editor.apply()
            cancelUpdateNotification(context)
        }
    }

    fun postUpdateNotificationIfNeeded(
        context: Context,
        release: AppReleaseEntry,
        installedVersion: String = BuildConfig.VERSION_NAME
    ): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("is_notifications_enabled", true)) return false
        if (!UpiNotificationListenerService.hasPostNotificationPermission(context)) return false

        val skippedTag = prefs.getString(KEY_SKIPPED_TAG, null)
        val lastNotifiedTag = prefs.getString(KEY_LAST_NOTIFIED_TAG, null)
        if (!UpdateNotificationPolicy.shouldPostSystemNotification(
                latestTag = release.tagName,
                installedVersion = installedVersion,
                skippedTag = skippedTag,
                lastNotifiedTag = lastNotifiedTag,
                isPrerelease = release.isPrerelease
            )
        ) {
            return false
        }

        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        val openIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("extra_quick_action", "update")
        }
        val contentIntent = openIntent?.let {
            PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val summaryLine = release.title.ifBlank { "Tap to view highlights and install." }
        val expandedText = if (release.summaryBullets.isNotEmpty()) {
            buildString {
                append(summaryLine)
                release.summaryBullets.take(2).forEach { bullet ->
                    append("\n• ").append(bullet)
                }
            }
        } else {
            summaryLine
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_zenith)
            .setContentTitle("Zenith ${release.tagName} is available")
            .setContentText(summaryLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
            builder.addAction(android.R.drawable.stat_sys_download_done, "Update", contentIntent)
        }

        return try {
            nm.notify(NOTIFICATION_ID, builder.build())
            prefs.edit().putString(KEY_LAST_NOTIFIED_TAG, release.tagName).apply()
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission denied: ${e.message}")
            false
        } catch (e: Exception) {
            Log.w(TAG, "Unable to post update notification: ${e.message}")
            false
        }
    }

    fun cancelUpdateNotification(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }

    suspend fun checkAndNotifyInBackground(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("is_notifications_enabled", true)) return
        if (!UpiNotificationListenerService.hasPostNotificationPermission(context)) return

        val now = System.currentTimeMillis()
        val lastCheck = prefs.getLong(KEY_LAST_CHECK, 0L)
        if (now - lastCheck < UpdateNotificationPolicy.COLD_START_CHECK_INTERVAL_MS) return

        AppUpdateService.fetchReleases().onSuccess { (latest, _) ->
            prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
            if (latest != null && UpdateNotificationPolicy.isStableNewerRelease(latest, BuildConfig.VERSION_NAME)) {
                postUpdateNotificationIfNeeded(context, latest, BuildConfig.VERSION_NAME)
            }
        }
    }
}
