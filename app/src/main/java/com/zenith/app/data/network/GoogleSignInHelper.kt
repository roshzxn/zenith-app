package com.zenith.app.data.network

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Base64
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.zenith.app.BuildConfig
import java.security.MessageDigest
import java.security.SecureRandom

sealed class GoogleCredentialResult {
    data class Success(
        val idToken: String,
        val rawNonce: String,
        val email: String?,
        val displayName: String?,
        val avatarUrl: String? = null
    ) : GoogleCredentialResult()

    data object Cancelled : GoogleCredentialResult()
    data class FallbackToOAuth(val reason: String) : GoogleCredentialResult()
    data class Error(val message: String) : GoogleCredentialResult()
}

object GoogleSignInHelper {
    private const val TAG = "GoogleSignInHelper"

    val webClientId: String
        get() = try {
            BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        } catch (_: Exception) {
            ""
        }

    val isNativeConfigured: Boolean
        get() {
            val id = webClientId
            return id.isNotBlank() &&
                id.endsWith(".apps.googleusercontent.com") &&
                !id.startsWith("your_google_web_client_id")
        }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    suspend fun requestGoogleIdToken(context: Context): GoogleCredentialResult {
        if (!isNativeConfigured) {
            return GoogleCredentialResult.FallbackToOAuth("Native Google Client ID not configured")
        }

        val activityContext = context.findActivity() ?: context
        val rawNonce = generateRawNonce()
        val hashedNonce = sha256Hex(rawNonce)

        // Use explicit Sign-In-With-Google option (recommended for button taps over One-Tap GetGoogleIdOption).
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .setNonce(hashedNonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        val credentialManager = CredentialManager.create(activityContext)
        return try {
            val response = credentialManager.getCredential(
                context = activityContext,
                request = request
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                GoogleCredentialResult.Success(
                    idToken = googleCred.idToken,
                    rawNonce = rawNonce,
                    email = googleCred.id,
                    displayName = googleCred.displayName,
                    avatarUrl = googleCred.profilePictureUri?.toString()
                )
            } else {
                Log.w(TAG, "Unexpected credential type: ${credential.type}")
                GoogleCredentialResult.FallbackToOAuth("Unexpected credential type")
            }
        } catch (_: GetCredentialCancellationException) {
            Log.d(TAG, "User cancelled Google Credential Manager dialog")
            GoogleCredentialResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "NoCredentialException (${e.type}): ${e.message}")
            GoogleCredentialResult.FallbackToOAuth("No native Google credential returned")
        } catch (e: GetCredentialUnsupportedException) {
            Log.w(TAG, "Credential Manager unsupported: ${e.message}")
            GoogleCredentialResult.FallbackToOAuth("Credential Manager unsupported on device")
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(TAG, "GoogleIdTokenParsingException: ${e.message}")
            GoogleCredentialResult.FallbackToOAuth("Could not parse Google ID token")
        } catch (e: GetCredentialException) {
            val msg = e.message.orEmpty()
            Log.e(TAG, "GetCredentialException (${e::class.java.simpleName}, type=${e.type}): $msg")
            if (msg.contains("cancel", ignoreCase = true) ||
                e.type.contains("CANCEL", ignoreCase = true)
            ) {
                GoogleCredentialResult.Cancelled
            } else {
                // Fall back cleanly to Supabase browser OAuth (uses Web Client ID/Secret, bypasses Android SHA-1 issues).
                GoogleCredentialResult.FallbackToOAuth(msg.ifBlank { e.type })
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected Credential Manager failure (${e::class.java.simpleName}): ${e.message}")
            GoogleCredentialResult.FallbackToOAuth(e.message ?: "unknown error")
        }
    }

    private fun generateRawNonce(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
