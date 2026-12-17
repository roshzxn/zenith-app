package com.zenith.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.zenith.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@Immutable
data class AppReleaseEntry(
    val tagName: String,
    val title: String,
    val publishedDate: String,
    val summaryBullets: List<String>,
    val rawBody: String,
    val apkDownloadUrl: String? = null,
    val apkSizeBytes: Long = 0L,
    val htmlUrl: String = "",
    val isPrerelease: Boolean = false,
    val isBundledFallback: Boolean = false
)

@Immutable
data class AppUpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val currentBuildCode: Int = BuildConfig.VERSION_CODE,
    val isChecking: Boolean = false,
    val latestRelease: AppReleaseEntry? = null,
    val isUpdateAvailable: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkPath: String? = null,
    val needsInstallPermission: Boolean = false,
    val errorMessage: String? = null,
    val lastCheckedMillis: Long = 0L,
    val upgradeLog: List<AppReleaseEntry> = BundledUpgradeLog.entries
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAssetDto> = emptyList()
)

@Serializable
private data class GitHubReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L
)

object BundledUpgradeLog {
    val entries: List<AppReleaseEntry> = listOf(
        AppReleaseEntry(
            tagName = "v2.3.0",
            title = "Liquid Glass UI, 120 FPS & In-App Updater",
            publishedDate = "Dec 2026",
            summaryBullets = listOf(
                "120Hz display refresh targeting, Baseline Profile, and zero-allocation scrolling optimizations",
                "iPhone Liquid Glass unified floating nav capsule with sliding glass lens and inline Voice/AI pill",
                "Rounded Liquid Glass squircle icons and refreshed adaptive launcher emblem",
                "GitHub Releases in-app updater with live APK download progress and Upgrade Log",
                "Edge-to-edge IME-aware dialogs with sticky action footers and Activity/Budgets polish"
            ),
            rawBody = "",
            htmlUrl = "https://github.com/roshzxn/zenith-app/releases",
            isBundledFallback = true
        ),
        AppReleaseEntry(
            tagName = "v2.2.0",
            title = "IME Fixes, Smart Notification Policies & Home Widgets",
            publishedDate = "Dec 2026",
            summaryBullets = listOf(
                "Customizable dashboard widgets (Monthly Cash Flow, Weekly Spend, Budget Progress) & launcher widgets",
                "WhatsApp/UPI notification app selector and Gemini-assisted category intelligence",
                "Form keyboard/IME handling upgrades across transaction & UPI modals"
            ),
            rawBody = "",
            htmlUrl = "https://github.com/roshzxn/zenith-app/releases",
            isBundledFallback = true
        ),
        AppReleaseEntry(
            tagName = "v2.1.0",
            title = "UPI Intelligence, Home Widgets & Smart Alerts",
            publishedDate = "Dec 2026",
            summaryBullets = listOf(
                "Customizable dashboard widgets (Monthly Cash Flow, Weekly Spend, Budget Progress) & launcher widgets",
                "WhatsApp/UPI notification app selector and Gemini-assisted category intelligence",
                "Recurring bill pattern detector and scheduled bill/budget alerts"
            ),
            rawBody = "",
            htmlUrl = "https://github.com/roshzxn/zenith-app/releases",
            isBundledFallback = true
        ),
        AppReleaseEntry(
            tagName = "v2.0",
            title = "Family Mode, Realtime Chat & Cloud Sync",
            publishedDate = "Nov 2026",
            summaryBullets = listOf(
                "Shared Family Mode with role permissions, member attribution, and live Supabase Realtime chat",
                "ML Kit receipt OCR scanner, UPI QR scanner, and voice transaction capture",
                "Obsidian Navy, Light Frost, and OLED Pure Black themes with biometric vault lock"
            ),
            rawBody = "",
            htmlUrl = "https://github.com/roshzxn/zenith-app/releases",
            isBundledFallback = true
        )
    )
}

object AppUpdateService {

    const val GITHUB_RELEASES_API =
        "https://api.github.com/repos/roshzxn/zenith-app/releases?per_page=10"
    const val GITHUB_RELEASES_PAGE =
        "https://github.com/roshzxn/zenith-app/releases"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun fetchReleases(
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): Result<Pair<AppReleaseEntry?, List<AppReleaseEntry>>> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(GITHUB_RELEASES_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Zenith-Android/${BuildConfig.VERSION_NAME}")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("GitHub Releases returned HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val remoteReleases = parseGitHubReleasesJson(body)
                val latestStable = remoteReleases.firstOrNull { !it.isPrerelease }
                    ?: remoteReleases.firstOrNull()
                val mergedLog = mergeWithBundledChangelog(remoteReleases)
                val hasNewer = latestStable != null && isNewerVersion(latestStable.tagName, currentVersionName)
                (if (hasNewer) latestStable else latestStable) to mergedLog
            }
        }
    }

    fun parseGitHubReleasesJson(rawJson: String): List<AppReleaseEntry> {
        if (rawJson.isBlank()) return emptyList()
        val parsed = runCatching { json.decodeFromString<List<GitHubReleaseDto>>(rawJson) }
            .getOrDefault(emptyList())

        return parsed
            .filter { !it.draft && it.tagName.isNotBlank() }
            .map { dto ->
                val apkAsset = dto.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
                }
                AppReleaseEntry(
                    tagName = dto.tagName.trim(),
                    title = dto.name.trim().ifBlank { dto.tagName.trim() },
                    publishedDate = dto.publishedAt.take(10).ifBlank { "Recent" },
                    summaryBullets = parseChangelogBullets(dto.body),
                    rawBody = dto.body,
                    apkDownloadUrl = apkAsset?.browserDownloadUrl,
                    apkSizeBytes = apkAsset?.size ?: 0L,
                    htmlUrl = dto.htmlUrl.ifBlank { GITHUB_RELEASES_PAGE },
                    isPrerelease = dto.prerelease,
                    isBundledFallback = false
                )
            }
    }

    fun parseChangelogBullets(body: String): List<String> {
        if (body.isBlank()) return emptyList()
        return body.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("<!--") }
            .map { line ->
                line.removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .replace("**", "")
                    .replace("`", "")
                    .trim()
            }
            .filter { it.isNotBlank() }
            .take(8)
            .toList()
    }

    fun mergeWithBundledChangelog(remoteReleases: List<AppReleaseEntry>): List<AppReleaseEntry> {
        if (remoteReleases.isEmpty()) return BundledUpgradeLog.entries
        val seenTags = HashSet<String>()
        val merged = ArrayList<AppReleaseEntry>(remoteReleases.size + BundledUpgradeLog.entries.size)
        remoteReleases.forEach { entry ->
            val norm = normalizeTagKey(entry.tagName)
            if (seenTags.add(norm)) merged.add(entry)
        }
        BundledUpgradeLog.entries.forEach { fallback ->
            val norm = normalizeTagKey(fallback.tagName)
            if (seenTags.add(norm)) merged.add(fallback)
        }
        return merged
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseSemverParts(remoteTag)
        val currentParts = parseSemverParts(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        val remoteIsPre = remoteTag.contains('-', ignoreCase = true)
        val currentIsPre = currentVersion.contains('-', ignoreCase = true)
        return !remoteIsPre && currentIsPre
    }

    private fun normalizeTagKey(raw: String): String {
        val parts = parseSemverParts(raw)
        return if (parts.isEmpty()) raw.trim().lowercase() else parts.joinToString(".")
    }

    private fun parseSemverParts(raw: String): List<Int> {
        val clean = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        val rawParts = clean.split('.')
            .mapNotNull { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull()
            }
        val padded = rawParts.toMutableList()
        while (padded.size < 3) padded.add(0)
        return padded
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseEntry,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val downloadUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() }
                ?: error("No APK asset attached to release ${release.tagName}")

            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { old ->
                if (old.isFile && old.name.endsWith(".apk")) old.delete()
            }
            val safeTag = release.tagName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(updatesDir, "zenith-update-$safeTag.apk")

            val request = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "Zenith-Android/${BuildConfig.VERSION_NAME}")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Download failed with HTTP ${response.code}")
                }
                val body = response.body ?: error("Empty download response")
                val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                var downloaded = 0L
                val buffer = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                        output.flush()
                    }
                }
                if (targetFile.length() <= 0L) {
                    error("Downloaded APK file was empty")
                }
            }
            targetFile
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
        } else {
            true
        }
    }

    fun openUnknownAppSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
