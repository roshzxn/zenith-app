package com.zenith.app

import com.zenith.app.data.update.AppUpdateService
import com.zenith.app.data.update.BundledUpgradeLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateServiceTest {

    @Test
    fun `isNewerVersion and areSameVersion handle semver tags and prefixes cleanly`() {
        assertTrue(AppUpdateService.isNewerVersion("v2.4.0", "2.3.0"))
        assertTrue(AppUpdateService.isNewerVersion("v2.3.1", "2.3.0"))
        assertTrue(AppUpdateService.isNewerVersion("3.0", "2.9.9"))
        assertFalse(AppUpdateService.isNewerVersion("v2.3.0", "2.3.0"))
        assertFalse(AppUpdateService.isNewerVersion("v2.2.0", "2.3.0"))
        assertFalse(AppUpdateService.isNewerVersion("v2.4.0-beta", "2.4.0"))
        assertTrue(AppUpdateService.isNewerVersion("v2.4.0", "2.4.0-beta"))
        assertTrue(AppUpdateService.areSameVersion("v2.0", "2.0.0"))
        assertTrue(AppUpdateService.areSameVersion("v2.4.0", "2.4.0"))
        assertFalse(AppUpdateService.areSameVersion("v2.4.0", "2.3.0"))
    }

    @Test
    fun `parseGitHubReleasesJson extracts apk asset digest and changelog bullets`() {
        val sampleJson = """
            [
              {
                "tag_name": "v2.4.0",
                "name": "Zenith 2.4.0 Tamil Voice & Fixes",
                "body": "### What's New\n- **Tamil Voice** recognition\n- Fixed goals sync",
                "published_at": "2026-12-20T10:15:00Z",
                "prerelease": false,
                "draft": false,
                "html_url": "https://github.com/roshzxn/zenith-app/releases/tag/v2.4.0",
                "assets": [
                  {
                    "name": "zenith-v2.4.0-release.apk",
                    "browser_download_url": "https://github.com/roshzxn/zenith-app/releases/download/v2.4.0/zenith-v2.4.0-release.apk",
                    "size": 25165824,
                    "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                  }
                ]
              },
              {
                "tag_name": "v2.4.1-draft",
                "name": "Draft",
                "draft": true,
                "assets": []
              }
            ]
        """.trimIndent()

        val releases = AppUpdateService.parseGitHubReleasesJson(sampleJson)
        assertEquals(1, releases.size)
        val release = releases.first()
        assertEquals("v2.4.0", release.tagName)
        assertEquals("2026-12-20", release.publishedDate)
        assertNotNull(release.apkDownloadUrl)
        assertEquals(25165824L, release.apkSizeBytes)
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            release.apkSha256
        )
        assertEquals(
            listOf("Tamil Voice recognition", "Fixed goals sync"),
            release.summaryBullets
        )

        val merged = AppUpdateService.mergeWithBundledChangelog(releases)
        assertTrue(merged.any { it.tagName == "v2.4.0" })
        assertTrue(merged.any { it.tagName == "v2.3.0" })
        assertTrue(merged.any { it.tagName == "v2.2.0" })
        assertEquals("v2.5.0", BundledUpgradeLog.entries.first().tagName)
    }
}
