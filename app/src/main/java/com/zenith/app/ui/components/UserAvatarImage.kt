package com.zenith.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Lightweight, dependency-free avatar loader with memory + disk cache.
 * Restricts downloads to HTTPS URLs and caps payloads at 2 MB for safety.
 */
object GoogleAvatarLoader {
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val CACHE_DIR = "avatars"

    private val memoryCache = object : LruCache<String, Bitmap>(16) {}

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    internal fun normalizeHttpsUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.trim('"') ?: return null
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        return trimmed
    }

    private fun cacheKey(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun peekCached(url: String?): Bitmap? {
        val safeUrl = normalizeHttpsUrl(url) ?: return null
        return memoryCache.get(cacheKey(safeUrl))
    }

    suspend fun load(context: Context, rawUrl: String?): Bitmap? = withContext(Dispatchers.IO) {
        val safeUrl = normalizeHttpsUrl(rawUrl) ?: return@withContext null
        val key = cacheKey(safeUrl)
        memoryCache.get(key)?.let { return@withContext it }

        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val file = File(dir, "$key.img")

        // Serve from disk cache first for instant offline rendering
        if (file.exists() && file.length() in 1..MAX_BYTES.toLong()) {
            decodeSampled(file.readBytes())?.let { bm ->
                memoryCache.put(key, bm)
                return@withContext bm
            }
        }

        // Skip real network calls under Robolectric tests
        if (android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            return@withContext null
        }

        val request = Request.Builder()
            .url(safeUrl)
            .get()
            .build()
        runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body ?: return@use null
                val len = body.contentLength()
                if (len > MAX_BYTES) return@use null
                val bytes = body.bytes()
                if (bytes.isEmpty() || bytes.size > MAX_BYTES) return@use null
                val bm = decodeSampled(bytes) ?: return@use null
                runCatching { file.writeBytes(bytes) }
                memoryCache.put(key, bm)
                bm
            }
        }.getOrNull()
    }

    fun clearCache(context: Context) {
        memoryCache.evictAll()
        runCatching {
            File(context.cacheDir, CACHE_DIR).deleteRecursively()
        }
    }

    private fun decodeSampled(bytes: ByteArray): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / sample > 256) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }
}

@Composable
fun UserAvatarImage(
    avatarUrl: String?,
    fallbackInitial: String,
    fallbackFontSize: TextUnit,
    fallbackTextColor: Color,
    contentDescription: String = "Account avatar"
) {
    val context = LocalContext.current
    var bitmap by remember(avatarUrl) { mutableStateOf(GoogleAvatarLoader.peekCached(avatarUrl)) }

    LaunchedEffect(avatarUrl) {
        if (avatarUrl.isNullOrBlank()) {
            bitmap = null
        } else if (bitmap == null) {
            bitmap = GoogleAvatarLoader.load(context.applicationContext, avatarUrl)
        }
    }

    Crossfade(
        targetState = bitmap,
        animationSpec = tween(220),
        label = "user_avatar_crossfade"
    ) { loaded ->
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = fallbackInitial,
                fontSize = fallbackFontSize,
                fontWeight = FontWeight.Black,
                color = fallbackTextColor
            )
        }
    }
}
