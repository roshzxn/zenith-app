package com.zenith.app.data.ai.live

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.zenith.app.BuildConfig
import com.zenith.app.data.ai.GeminiApiKeyStore
import com.zenith.app.data.network.SupabaseClientConfig
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface LiveAuthResult {
    data class EphemeralToken(val token: String, val model: String = GEMINI_LIVE_DEFAULT_MODEL) : LiveAuthResult
    data class DirectApiKey(val apiKey: String, val model: String = GEMINI_LIVE_DEFAULT_MODEL) : LiveAuthResult
    data class Unavailable(
        val reason: String,
        val isOffline: Boolean = false,
        val missingApiKey: Boolean = false
    ) : LiveAuthResult
}

object GeminiLiveTokenProvider {

    fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Throwable) {
            true
        }
    }

    fun hasAnyKeyOrTokenCapability(allowDevDirectKey: Boolean): Boolean {
        if (GeminiApiKeyStore.getUserApiKey() != null) return true
        val hasSupabaseUser = runCatching {
            SupabaseClientConfig.isConfigured && SupabaseClientConfig.supabase.auth.currentAccessTokenOrNull() != null
        }.getOrDefault(false)
        if (hasSupabaseUser) return true
        return allowDevDirectKey && GeminiApiKeyStore.hasValidDevBuildKey()
    }

    fun describeAuthMode(context: Context, allowDevDirectKey: Boolean): String {
        val hasUserKey = GeminiApiKeyStore.getUserApiKey() != null
        val hasSupabaseUser = runCatching {
            SupabaseClientConfig.isConfigured && SupabaseClientConfig.supabase.auth.currentAccessTokenOrNull() != null
        }.getOrDefault(false)
        return when {
            !isNetworkConnected(context) -> "Offline • local voice ready"
            hasUserKey -> "Your API Key (BYOK)"
            hasSupabaseUser -> "Cloud Ephemeral Token"
            allowDevDirectKey && GeminiApiKeyStore.hasValidDevBuildKey() -> "Dev Build Key"
            else -> "API key not set"
        }
    }

    suspend fun resolve(
        context: Context,
        allowDevDirectKey: Boolean = BuildConfig.DEBUG
    ): LiveAuthResult = withContext(Dispatchers.IO) {
        if (!isNetworkConnected(context)) {
            return@withContext LiveAuthResult.Unavailable(
                reason = "You appear to be offline. Switching to quick offline voice entry.",
                isOffline = true
            )
        }

        // 1. User's own BYOK key (encrypted on-device, works for Guest & signed-in users)
        GeminiApiKeyStore.getUserApiKey()?.let { userKey ->
            runCatching { Log.i("GeminiLiveAuth", "Resolved auth=BYOK") }
            return@withContext LiveAuthResult.DirectApiKey(
                apiKey = userKey,
                model = GEMINI_LIVE_DEFAULT_MODEL
            )
        }

        // 2. Supabase Edge Function ephemeral token (if deployed & user is signed in)
        val t0 = System.currentTimeMillis()
        fetchEphemeralTokenFromSupabase()?.let { ephemeral ->
            runCatching { Log.i("GeminiLiveAuth", "Resolved auth=SUPABASE_TOKEN (${System.currentTimeMillis() - t0}ms)") }
            return@withContext ephemeral
        }

        // 3. Local debug `.env` key ONLY in debug builds (never exposed in public releases)
        if (allowDevDirectKey && GeminiApiKeyStore.hasValidDevBuildKey()) {
            runCatching { Log.i("GeminiLiveAuth", "Resolved auth=DEV_BUILD_KEY (after supabase=${System.currentTimeMillis() - t0}ms)") }
            return@withContext LiveAuthResult.DirectApiKey(
                apiKey = BuildConfig.GEMINI_API_KEY.trim(),
                model = GEMINI_LIVE_DEFAULT_MODEL
            )
        }

        runCatching { Log.w("GeminiLiveAuth", "Resolved auth=UNAVAILABLE (after supabase=${System.currentTimeMillis() - t0}ms)") }
        LiveAuthResult.Unavailable(
            reason = "Add your free Gemini API key in Settings to start live voice conversations.",
            isOffline = false,
            missingApiKey = true
        )
    }

    private fun fetchEphemeralTokenFromSupabase(): LiveAuthResult.EphemeralToken? {
        if (!SupabaseClientConfig.isConfigured) return null
        val accessToken = runCatching {
            SupabaseClientConfig.supabase.auth.currentAccessTokenOrNull()
        }.getOrNull() ?: return null
        val baseUrl = try { BuildConfig.SUPABASE_URL.trimEnd('/') } catch (_: Exception) { "" }
        val anonKey = try { BuildConfig.SUPABASE_ANON_KEY } catch (_: Exception) { "" }
        if (baseUrl.isBlank() || anonKey.isBlank()) return null

        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$baseUrl/functions/v1/gemini-live-token")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Content-Type", "application/json")
                connectTimeout = 5000
                readTimeout = 7000
                doOutput = true
            }
            conn.outputStream.use { it.write("{}".toByteArray()) }
            val code = conn.responseCode
            runCatching { Log.i("GeminiLiveAuth", "Supabase token HTTP $code") }
            if (code == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val token = json.optString("token", "")
                val model = json.optString("model", GEMINI_LIVE_DEFAULT_MODEL).ifBlank { GEMINI_LIVE_DEFAULT_MODEL }
                if (token.isNotBlank()) LiveAuthResult.EphemeralToken(token, model) else null
            } else {
                null
            }
        } catch (e: Exception) {
            runCatching { Log.w("GeminiLiveAuth", "Supabase token fetch failed: ${e.javaClass.simpleName}") }
            null
        } finally {
            conn?.disconnect()
        }
    }
}
