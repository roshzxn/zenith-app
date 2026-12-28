package com.zenith.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.zenith.app.data.ai.GeminiApiKeyStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeminiApiKeyStoreTest {

    @Before
    fun setup() {
        GeminiApiKeyStore.resetForTest()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        GeminiApiKeyStore.init(ctx)
        GeminiApiKeyStore.clearUserApiKey()
    }

    @After
    fun tearDown() {
        GeminiApiKeyStore.clearUserApiKey()
        GeminiApiKeyStore.resetForTest()
    }

    @Test
    fun saveAndClearUserApiKey_updatesStateAndMasksProperly() {
        assertFalse(GeminiApiKeyStore.hasUserKey.value)
        assertNull(GeminiApiKeyStore.maskedUserKey.value)

        assertTrue(GeminiApiKeyStore.saveUserApiKey("  AIzaSyTestKeyValue1234567890  "))
        assertTrue(GeminiApiKeyStore.hasUserKey.value)
        assertEquals("AIza••••7890", GeminiApiKeyStore.maskedUserKey.value)
        assertEquals("AIzaSyTestKeyValue1234567890", GeminiApiKeyStore.getUserApiKey())

        // User BYOK key always takes priority even when dev fallback is disabled
        assertEquals(
            "AIzaSyTestKeyValue1234567890",
            GeminiApiKeyStore.resolveActiveApiKey(allowDevKeyFallback = false)
        )

        GeminiApiKeyStore.clearUserApiKey()
        assertFalse(GeminiApiKeyStore.hasUserKey.value)
        assertNull(GeminiApiKeyStore.getUserApiKey())
        assertEquals("", GeminiApiKeyStore.resolveActiveApiKey(allowDevKeyFallback = false))
    }

    @Test
    fun rejectPlaceholderOrBlankKeys() {
        assertFalse(GeminiApiKeyStore.saveUserApiKey(""))
        assertFalse(GeminiApiKeyStore.saveUserApiKey("   "))
        assertFalse(GeminiApiKeyStore.saveUserApiKey("MY_GEMINI_API_KEY"))
        assertFalse(GeminiApiKeyStore.saveUserApiKey("your_api_key_here"))
        assertFalse(GeminiApiKeyStore.hasUserKey.value)
    }

    @Test
    fun maskKey_handlesShortAndNormalKeys() {
        assertNull(GeminiApiKeyStore.maskKey(""))
        assertEquals("••••ab", GeminiApiKeyStore.maskKey("1234ab"))
        assertEquals("AIza••••WXYZ", GeminiApiKeyStore.maskKey("AIza1234567890WXYZ"))
    }
}
