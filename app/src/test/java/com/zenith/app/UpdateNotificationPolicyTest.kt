package com.zenith.app

import com.zenith.app.data.update.UpdateNotificationPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNotificationPolicyTest {

    private val now = 1_766_860_000_000L

    @Test
    fun `same or older version suppresses popup, banner, badge, and OS notification`() {
        assertFalse(UpdateNotificationPolicy.shouldShowHomePopup("v2.6.0", "2.6.0", null, null, 0L, null, now))
        assertFalse(UpdateNotificationPolicy.shouldShowHomePopup("v2.5.0", "2.6.0", null, null, 0L, null, now))
        assertFalse(UpdateNotificationPolicy.shouldShowHomeBanner("v2.6.0", "2.6.0", null, null, 0L, now))
        assertFalse(UpdateNotificationPolicy.shouldShowBadge("v2.6.0", "2.6.0", null))
        assertFalse(UpdateNotificationPolicy.shouldPostSystemNotification("v2.6.0", "2.6.0", null, null))
    }

    @Test
    fun `newer stable release triggers popup, banner, badge, and notification once`() {
        assertTrue(UpdateNotificationPolicy.shouldShowHomePopup("v2.7.0", "2.6.0", null, null, 0L, null, now))
        assertTrue(UpdateNotificationPolicy.shouldShowHomeBanner("v2.7.0", "2.6.0", null, null, 0L, now))
        assertTrue(UpdateNotificationPolicy.shouldShowBadge("v2.7.0", "2.6.0", null))
        assertTrue(UpdateNotificationPolicy.shouldPostSystemNotification("v2.7.0", "2.6.0", null, null))
    }

    @Test
    fun `later snooze hides popup and banner for 24h while keeping badge visible`() {
        val snoozeUntil = now + UpdateNotificationPolicy.SNOOZE_DURATION_MS
        assertFalse(UpdateNotificationPolicy.shouldShowHomePopup("v2.7.0", "2.6.0", null, "v2.7.0", snoozeUntil, null, now + 1000L))
        assertFalse(UpdateNotificationPolicy.shouldShowHomeBanner("v2.7.0", "2.6.0", null, "v2.7.0", snoozeUntil, now + 1000L))
        assertTrue(UpdateNotificationPolicy.shouldShowBadge("v2.7.0", "2.6.0", null))

        // After 24 hours expire, popup & banner reappear
        val afterExpiry = snoozeUntil + 1000L
        assertTrue(UpdateNotificationPolicy.shouldShowHomePopup("v2.7.0", "2.6.0", null, "v2.7.0", snoozeUntil, null, afterExpiry))
        assertTrue(UpdateNotificationPolicy.shouldShowHomeBanner("v2.7.0", "2.6.0", null, "v2.7.0", snoozeUntil, afterExpiry))
    }

    @Test
    fun `skip suppresses exact version across all surfaces but resumes on newer release`() {
        assertFalse(UpdateNotificationPolicy.shouldShowHomePopup("v2.7.0", "2.6.0", "v2.7.0", null, 0L, null, now))
        assertFalse(UpdateNotificationPolicy.shouldShowHomeBanner("v2.7.0", "2.6.0", "v2.7.0", null, 0L, now))
        assertFalse(UpdateNotificationPolicy.shouldShowBadge("v2.7.0", "2.6.0", "v2.7.0"))
        assertFalse(UpdateNotificationPolicy.shouldPostSystemNotification("v2.7.0", "2.6.0", "v2.7.0", null))

        // Newer release supersedes skip automatically
        assertTrue(UpdateNotificationPolicy.shouldShowHomePopup("v2.8.0", "2.6.0", "v2.7.0", null, 0L, null, now))
        assertTrue(UpdateNotificationPolicy.shouldShowHomeBanner("v2.8.0", "2.6.0", "v2.7.0", null, 0L, now))
        assertTrue(UpdateNotificationPolicy.shouldShowBadge("v2.8.0", "2.6.0", "v2.7.0"))
        assertTrue(UpdateNotificationPolicy.shouldPostSystemNotification("v2.8.0", "2.6.0", "v2.7.0", "v2.7.0"))
    }

    @Test
    fun `session dismissal and duplicate notification guards prevent nagging`() {
        assertFalse(UpdateNotificationPolicy.shouldShowHomePopup("v2.7.0", "2.6.0", null, null, 0L, "v2.7.0", now))
        assertFalse(UpdateNotificationPolicy.shouldPostSystemNotification("v2.7.0", "2.6.0", null, "v2.7.0"))
    }

    @Test
    fun `prerelease tags do not trigger stable update alerts`() {
        assertFalse(UpdateNotificationPolicy.shouldShowHomePopup("v2.7.0-beta.1", "2.6.0", null, null, 0L, null, now, isPrerelease = true))
        assertFalse(UpdateNotificationPolicy.shouldShowHomeBanner("v2.7.0-beta.1", "2.6.0", null, null, 0L, now, isPrerelease = true))
        assertFalse(UpdateNotificationPolicy.shouldShowBadge("v2.7.0-beta.1", "2.6.0", null, isPrerelease = true))
        assertFalse(UpdateNotificationPolicy.shouldPostSystemNotification("v2.7.0-beta.1", "2.6.0", null, null, isPrerelease = true))
    }

    @Test
    fun `login check debounce enforces 15 minute minimum interval`() {
        assertTrue(UpdateNotificationPolicy.shouldRunLoginCheck(0L, now))
        assertFalse(UpdateNotificationPolicy.shouldRunLoginCheck(now - 5 * 60 * 1000L, now))
        assertTrue(UpdateNotificationPolicy.shouldRunLoginCheck(now - UpdateNotificationPolicy.LOGIN_CHECK_MIN_INTERVAL_MS, now))
    }
}
