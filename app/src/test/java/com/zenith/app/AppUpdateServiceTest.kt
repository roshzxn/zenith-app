package com.zenith.app

import com.zenith.app.data.update.AppUpdateService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateServiceTest {

    @Test
    fun `isNewerVersion handles semver tags and prefixes cleanly`() {
        assertTrue(AppUpdateService.isNewerVersion("v2.4.0", "2.3.0"))
        assertTrue(AppUpdateService.isNewerVersion("v2.3.1", "2.3.0"))
        assertTrue(AppUpdateService.isNewerVersion("3.0", "2.9.9"))
        assertFalse(AppUpdateService.isNewerVersion("v2.3.0", "2.3.0"))
        assertFalse(AppUpdateService.isNewerVersion("v2.2.0", "2.3.0"))
        assertFalse(AppUpdateService.isNewerVersion("v2.4.0-beta", "2.4.0"))
        assertTrue(AppUpdateService.isNewerVersion("v2.4.0", "2.4.0-beta"))
    }

    @Test
    fun `parseGitHubReleasesJson extracts apk asset and changelog bullets`() {
        val sampleJson = """
            [
              {
                "tag_name": "v2.3.0",
                "name": "Zenith 2.3.0 Liquid Glass",
                "body": "### What's New\n- **120 FPS** scrolling polish\n- Unified Liquid Glass nav bar\n* In-app APK updater",
                "published_at": "2026-12-20T10:15:00Z",
                "prerelease": false,
                "draft": false,
                "html_url": "https://github.com/roshzxn/zenith-app/releases/tag/v2.3.0",
                "assets": [
                  {
                    "name": "zenith-v2.3.0-release.apk",
                    "browser_download_url": "https://github.com/roshzxn/zenith-app/releases/download/v2.3.0/zenith-v2.3.0-release.apk",
                    "size": 25165824
                  }
                ]
              },
              {
                "tag_name": "v2.3.1-draft",
                "name": "Draft",
                "draft": true,
                "assets": []
              }
            ]
        """.trimIndent()

        val releases = AppUpdateService.parseGitHubReleasesJson(sampleJson)
        assertEquals(1, releases.size)
        val release = releases.first()
        assertEquals("v2.3.0", release.tagName)
        assertEquals("2026-12-20", release.publishedDate)
        assertNotNull(release.apkDownloadUrl)
        assertEquals(25165824L, release.apkSizeBytes)
        assertEquals(
            listOf("120 FPS scrolling polish", "Unified Liquid Glass nav bar", "In-app APK updater"),
            release.summaryBullets
        )

        val merged = AppUpdateService.mergeWithBundledChangelog(releases)
        assertTrue(merged.any { it.tagName == "v2.3.0" })
        assertTrue(merged.any { it.tagName == "v2.2.0" })
    }
}
