package com.zenith.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.zenith.app.R

val InterFontFamily = FontFamily(
    Font(resId = R.font.inter_regular, weight = FontWeight.Normal),
    Font(resId = R.font.inter_medium, weight = FontWeight.Medium),
    Font(resId = R.font.inter_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.inter_bold, weight = FontWeight.Bold),
    Font(resId = R.font.inter_extrabold, weight = FontWeight.ExtraBold),
    Font(resId = R.font.inter_extrabold, weight = FontWeight.Black)
)

val SoraFontFamily = FontFamily(
    Font(resId = R.font.sora_semibold, weight = FontWeight.Normal),
    Font(resId = R.font.sora_semibold, weight = FontWeight.Medium),
    Font(resId = R.font.sora_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.sora_bold, weight = FontWeight.Bold),
    Font(resId = R.font.sora_bold, weight = FontWeight.ExtraBold),
    Font(resId = R.font.sora_bold, weight = FontWeight.Black)
)

enum class ZenithFontPreset(
    val label: String,
    val description: String,
    val previewSample: String
) {
    ZENITH_SANS(
        label = "Zuppi Sans",
        description = "Bundled Inter — clean & immune to decorative system fonts",
        previewSample = "Clean & Sharp"
    ),
    TECHNICAL(
        label = "Technical",
        description = "Monospace precision for ledger numbers and audits",
        previewSample = "Tabular & Exact"
    ),
    EDITORIAL(
        label = "Editorial",
        description = "Refined serif contrast for calm financial reading",
        previewSample = "Warm & Classic"
    ),
    SYSTEM(
        label = "System",
        description = "Follow your phone's default system typeface",
        previewSample = "Device Default"
    );

    fun toFontFamily(): FontFamily = when (this) {
        ZENITH_SANS -> InterFontFamily
        TECHNICAL -> FontFamily.Monospace
        EDITORIAL -> FontFamily.Serif
        SYSTEM -> FontFamily.Default
    }

    companion object {
        fun fromName(raw: String?): ZenithFontPreset {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ZENITH_SANS
        }
    }
}

fun buildZenithTypography(preset: ZenithFontPreset): Typography {
    val family = preset.toFontFamily()
    // Sora renders crisp alphabetic headlines matching the Zuppi brand board; Inter handles rupee/tabular numerals.
    val displayFamily = if (preset == ZenithFontPreset.ZENITH_SANS) SoraFontFamily else family
    val tightTracking = if (preset == ZenithFontPreset.ZENITH_SANS) (-0.3).sp else 0.sp
    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 32.sp,
            lineHeight = 40.sp,
            letterSpacing = tightTracking
        ),
        headlineLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
            lineHeight = 36.sp,
            letterSpacing = tightTracking
        ),
        headlineMedium = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            letterSpacing = tightTracking
        ),
        headlineSmall = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 28.sp,
            letterSpacing = 0.sp
        ),
        titleLarge = TextStyle(
            fontFamily = displayFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = 0.sp
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.sp
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.1.sp
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.1.sp
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.1.sp
        )
    )
}

// Default typography uses bundled Inter so decorative OEM system fonts never break financial readability
val Typography: Typography = buildZenithTypography(ZenithFontPreset.ZENITH_SANS)
