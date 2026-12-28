package com.zenith.app.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.zenith.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

sealed interface GeminiKeyValidationResult {
    data object Valid : GeminiKeyValidationResult
    data class InvalidKey(val message: String) : GeminiKeyValidationResult
    data class QuotaOrRestricted(val message: String) : GeminiKeyValidationResult
    data class NetworkError(val message: String) : GeminiKeyValidationResult
}

/**
 * Encrypted on-device Bring-Your-Own-Key (BYOK) store for the user's personal Gemini API key.
 * - Uses Android Keystore (AES-256-GCM) with zero extra dependencies.
 * - Stored in a dedicated preferences file never synced to cloud or included in exports/backups.
 * - Public release APKs do NOT bundle a developer key; users enter their own key here.
 */
object GeminiApiKeyStore {
    private const val PREFS_NAME = "zenith_secure_ai_prefs"
    private const val KEY_ENCRYPTED_API_KEY = "encrypted_gemini_api_key"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "zenith_gemini_byok_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private var appContext: Context? = null
    @Volatile
    private var inMemoryFallbackKey: String? = null

    private val _hasUserKey = MutableStateFlow(false)
    val hasUserKey: StateFlow<Boolean> = _hasUserKey.asStateFlow()

    private val _maskedUserKey = MutableStateFlow<String?>(null)
    val maskedUserKey: StateFlow<String?> = _maskedUserKey.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        refreshState()
    }

    internal fun resetForTest() {
        appContext = null
        inMemoryFallbackKey = null
        _hasUserKey.value = false
        _maskedUserKey.value = null
    }

    fun hasValidDevBuildKey(): Boolean {
        if (!BuildConfig.DEBUG) return false
        val key = try { BuildConfig.GEMINI_API_KEY } catch (_: Exception) { "" }
        return isUsableKey(key)
    }

    fun isUsableKey(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        return clean.isNotBlank() &&
            clean != "MY_GEMINI_API_KEY" &&
            clean != "your_api_key_here"
    }

    fun maskKey(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (!isUsableKey(clean)) return null
        return if (clean.length <= 8) {
            "••••${clean.takeLast(2)}"
        } else {
            "${clean.take(4)}••••${clean.takeLast(4)}"
        }
    }

    fun saveUserApiKey(rawKey: String): Boolean {
        val clean = rawKey.trim()
        if (!isUsableKey(clean)) return false

        val ctx = appContext
        if (ctx == null) {
            inMemoryFallbackKey = clean
            _hasUserKey.value = true
            _maskedUserKey.value = maskKey(clean)
            return true
        }

        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val encoded = try {
            encryptWithKeystore(clean)
        } catch (_: Throwable) {
            // Fallback for Robolectric/emulators without hardware AndroidKeyStore provider
            if (isRobolectric()) {
                inMemoryFallbackKey = clean
                prefs.edit().putString(KEY_ENCRYPTED_API_KEY, "mem:${encodeB64(clean.toByteArray(Charsets.UTF_8))}").apply()
                _hasUserKey.value = true
                _maskedUserKey.value = maskKey(clean)
                return true
            }
            return false
        }
        inMemoryFallbackKey = clean
        prefs.edit().putString(KEY_ENCRYPTED_API_KEY, encoded).apply()
        _hasUserKey.value = true
        _maskedUserKey.value = maskKey(clean)
        return true
    }

    fun getUserApiKey(): String? {
        inMemoryFallbackKey?.takeIf { isUsableKey(it) }?.let { return it }
        val ctx = appContext ?: return null
        val stored = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ENCRYPTED_API_KEY, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null

        val decrypted = try {
            if (stored.startsWith("mem:") && isRobolectric()) {
                String(decodeB64(stored.removePrefix("mem:")), Charsets.UTF_8)
            } else {
                decryptWithKeystore(stored)
            }
        } catch (_: Throwable) {
            null
        }?.trim()

        if (isUsableKey(decrypted)) {
            inMemoryFallbackKey = decrypted
            return decrypted
        }
        return null
    }

    fun clearUserApiKey() {
        inMemoryFallbackKey = null
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.remove(KEY_ENCRYPTED_API_KEY)
            ?.apply()
        _hasUserKey.value = false
        _maskedUserKey.value = null
    }

    /**
     * Resolves the active API key for Gemini requests:
     * 1) User's own BYOK key (encrypted on device)
     * 2) Local `.env` key ONLY in debug builds (never in public release builds)
     * 3) Empty string (offline fallback)
     */
    fun resolveActiveApiKey(allowDevKeyFallback: Boolean = BuildConfig.DEBUG): String {
        getUserApiKey()?.let { return it }
        if (allowDevKeyFallback && hasValidDevBuildKey()) {
            return BuildConfig.GEMINI_API_KEY.trim()
        }
        return ""
    }

    fun refreshState() {
        val key = getUserApiKey()
        _hasUserKey.value = key != null
        _maskedUserKey.value = maskKey(key)
    }

    /**
     * Verifies the API key with a lightweight zero-token GET to Google's models endpoint.
     */
    suspend fun validateApiKey(rawKey: String): GeminiKeyValidationResult = withContext(Dispatchers.IO) {
        val clean = rawKey.trim()
        if (!isUsableKey(clean) || clean.length < 16) {
            return@withContext GeminiKeyValidationResult.InvalidKey("Please enter a valid Gemini API key.")
        }
        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("x-goog-api-key", clean)
                connectTimeout = 6000
                readTimeout = 8000
            }
            when (val code = conn.responseCode) {
                200 -> GeminiKeyValidationResult.Valid
                400, 401 -> GeminiKeyValidationResult.InvalidKey("This API key was rejected by Google. Check for typos and try again.")
                403 -> GeminiKeyValidationResult.QuotaOrRestricted("Key is restricted or lacks Gemini API permission.")
                429 -> GeminiKeyValidationResult.QuotaOrRestricted("Key hit a rate limit right now. Try again in a moment.")
                else -> GeminiKeyValidationResult.NetworkError("Google returned HTTP $code. Please retry.")
            }
        } catch (_: Exception) {
            GeminiKeyValidationResult.NetworkError("Could not reach Google to verify the key. Check your internet connection.")
        } finally {
            conn?.disconnect()
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptWithKeystore(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return "${encodeB64(iv)}:${encodeB64(cipherBytes)}"
    }

    private fun decryptWithKeystore(stored: String): String? {
        val parts = stored.split(":")
        if (parts.size != 2) return null
        val iv = decodeB64(parts[0])
        val cipherBytes = decodeB64(parts[1])
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }

    private fun encodeB64(bytes: ByteArray): String = try {
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Throwable) {
        java.util.Base64.getEncoder().encodeToString(bytes)
    }

    private fun decodeB64(text: String): ByteArray = try {
        Base64.decode(text, Base64.NO_WRAP)
    } catch (_: Throwable) {
        java.util.Base64.getDecoder().decode(text)
    }

    private fun isRobolectric(): Boolean = try {
        android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    } catch (_: Throwable) {
        true
    }
}
