package com.zenith.app

import com.zenith.app.ui.components.GoogleAvatarLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleAvatarLoaderTest {

    @Test
    fun normalizeHttpsUrl_acceptsHttpsAndRejectsUnsafeSchemes() {
        assertEquals(
            "https://lh3.googleusercontent.com/a/example",
            GoogleAvatarLoader.normalizeHttpsUrl("\"https://lh3.googleusercontent.com/a/example\"")
        )
        assertNull(GoogleAvatarLoader.normalizeHttpsUrl(null))
        assertNull(GoogleAvatarLoader.normalizeHttpsUrl(""))
        assertNull(GoogleAvatarLoader.normalizeHttpsUrl("http://lh3.googleusercontent.com/a/insecure"))
        assertNull(GoogleAvatarLoader.normalizeHttpsUrl("file:///etc/passwd"))
        assertNull(GoogleAvatarLoader.normalizeHttpsUrl("javascript:alert(1)"))
    }
}
