package com.zenith.app

import androidx.compose.ui.text.font.FontFamily
import com.zenith.app.ui.theme.InterFontFamily
import com.zenith.app.ui.theme.ZenithFontPreset
import com.zenith.app.ui.theme.buildZenithTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypographyPresetTest {

    @Test
    fun font_preset_from_name_defaults_to_zenith_sans() {
        assertEquals(ZenithFontPreset.ZENITH_SANS, ZenithFontPreset.fromName(null))
        assertEquals(ZenithFontPreset.ZENITH_SANS, ZenithFontPreset.fromName("unknown"))
        assertEquals(ZenithFontPreset.TECHNICAL, ZenithFontPreset.fromName("technical"))
        assertEquals(ZenithFontPreset.EDITORIAL, ZenithFontPreset.fromName("EDITORIAL"))
        assertEquals(ZenithFontPreset.SYSTEM, ZenithFontPreset.fromName("system"))
    }

    @Test
    fun typography_builder_applies_expected_font_families() {
        assertEquals(InterFontFamily, buildZenithTypography(ZenithFontPreset.ZENITH_SANS).bodyLarge.fontFamily)
        assertEquals(FontFamily.Monospace, buildZenithTypography(ZenithFontPreset.TECHNICAL).displayLarge.fontFamily)
        assertEquals(FontFamily.Serif, buildZenithTypography(ZenithFontPreset.EDITORIAL).titleLarge.fontFamily)
        assertEquals(FontFamily.Default, buildZenithTypography(ZenithFontPreset.SYSTEM).bodyMedium.fontFamily)
        ZenithFontPreset.entries.forEach { preset ->
            val typo = buildZenithTypography(preset)
            assertNotNull(typo.headlineLarge.fontFamily)
            assertTrue(preset.label.isNotBlank())
            assertTrue(preset.description.isNotBlank())
            assertTrue(preset.previewSample.none { it in '\u0B80'..'\u0BFF' })
        }
    }
}
