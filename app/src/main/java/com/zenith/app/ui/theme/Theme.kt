package com.zenith.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.zenith.app.data.util.NumberFormatStyle

enum class ZenithThemeMode {
    LIGHT,
    OBSIDIAN_NAVY,
    OLED_BLACK
}

enum class ZenithAccentPreset(
    val displayName: String,
    val darkAccent: Color,
    val lightAccent: Color,
    val solidFill: Color,
    val swatchColor: Color,
    val onSolidFill: Color = Color.White
) {
    ZUPPI_LIME(
        displayName = "Zuppi Lime",
        darkAccent = ZuppiLime,
        lightAccent = ZuppiLightBrandGreen,
        solidFill = ZuppiLime,
        swatchColor = ZuppiLime,
        onSolidFill = ZuppiDeepBlack
    ),
    INDIGO(
        displayName = "Indigo",
        darkAccent = PastelIndigo,
        lightAccent = Color(0xFF4F46E5),
        solidFill = Color(0xFF4F46E5),
        swatchColor = Color(0xFF6366F1)
    ),
    EMERALD(
        displayName = "Emerald",
        darkAccent = PastelGreen,
        lightAccent = LightIncomeGreen,
        solidFill = Color(0xFF047857),
        swatchColor = Color(0xFF10B981)
    ),
    ROSHZEN(
        displayName = "RoshZen",
        darkAccent = Color(0xFFC084FC),
        lightAccent = Color(0xFF7C3AED),
        solidFill = Color(0xFF6D28D9),
        swatchColor = Color(0xFF9333EA)
    ),
    CYAN(
        displayName = "Cyan",
        darkAccent = PastelCyan,
        lightAccent = LightCyanAccent,
        solidFill = Color(0xFF0E7490),
        swatchColor = Color(0xFF06B6D4)
    ),
    AMBER(
        displayName = "Gold",
        darkAccent = PastelAmber,
        lightAccent = LightGoalAmber,
        solidFill = Color(0xFFB45309),
        swatchColor = Color(0xFFF59E0B)
    );

    companion object {
        fun fromName(raw: String?): ZenithAccentPreset {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ZUPPI_LIME
        }
    }
}

enum class ZenithMotionSpec(val label: String) {
    FLUID("Fluid"),
    CRISP("Crisp"),
    REDUCED("Minimal");

    fun durationMs(baseMs: Int): Int {
        return when (this) {
            FLUID -> baseMs
            CRISP -> (baseMs * 0.65f).toInt().coerceAtLeast(60)
            REDUCED -> 1
        }
    }

    val isReduced: Boolean get() = this == REDUCED

    companion object {
        fun fromName(raw: String?): ZenithMotionSpec {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FLUID
        }
    }
}

enum class ZenithCardDensity(val label: String) {
    COMFORTABLE("Cozy"),
    COMPACT("Compact");

    companion object {
        fun fromName(raw: String?): ZenithCardDensity {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMFORTABLE
        }
    }
}

val LocalThemeMode = compositionLocalOf { ZenithThemeMode.OBSIDIAN_NAVY }
val LocalAccentPreset = compositionLocalOf { ZenithAccentPreset.ZUPPI_LIME }
val LocalMotionSpec = compositionLocalOf { ZenithMotionSpec.FLUID }
val LocalCardDensity = compositionLocalOf { ZenithCardDensity.COMFORTABLE }
val LocalNumberFormatStyle = compositionLocalOf { NumberFormatStyle.INTERNATIONAL }
val LocalFontPreset = compositionLocalOf { ZenithFontPreset.ZENITH_SANS }

private val LightColorScheme =
    lightColorScheme(
        primary = LightIndigoPrimary,
        onPrimary = Color.White,
        primaryContainer = LightIndigoContainer,
        onPrimaryContainer = Color(0xFF1E1B4B),
        secondary = LightCyanAccent,
        secondaryContainer = Color(0xFFE0E7FF),
        onSecondaryContainer = Color(0xFF1E1B4B),
        background = LightBackground,
        surface = LightSurface,
        surfaceVariant = LightSurfaceVariant,
        onBackground = LightTextPrimary,
        onSurface = LightTextPrimary,
        onSurfaceVariant = LightTextSecondary,
        outline = LightBorder
    )

private val DarkColorScheme =
    darkColorScheme(
        primary = EmeraldDarkPrimary,
        onPrimary = EmeraldOnPrimary,
        primaryContainer = EmeraldDarkContainer,
        onPrimaryContainer = EmeraldOnContainer,
        secondary = GoldAccent,
        secondaryContainer = GoldContainer,
        onSecondaryContainer = GoldOnContainer,
        background = SlateDarkBackground,
        surface = SlateDarkSurface,
        surfaceVariant = SlateDarkSurfaceVariant,
        onBackground = SlateDarkTextPrimary,
        onSurface = SlateDarkTextPrimary,
        onSurfaceVariant = SlateDarkTextSecondary,
        outline = SlateDarkBorder
    )

private val OledColorScheme =
    darkColorScheme(
        primary = EmeraldDarkPrimary,
        onPrimary = EmeraldOnPrimary,
        primaryContainer = Color(0xFF14122E),
        onPrimaryContainer = EmeraldOnContainer,
        secondary = GoldAccent,
        secondaryContainer = Color(0xFF041C24),
        onSecondaryContainer = GoldOnContainer,
        background = OledPureBlackBackground,
        surface = OledPureBlackSurface,
        surfaceVariant = OledPureBlackSurfaceVariant,
        onBackground = SlateDarkTextPrimary,
        onSurface = SlateDarkTextPrimary,
        onSurfaceVariant = SlateDarkTextSecondary,
        outline = OledPureBlackBorder
    )

object ZenithTheme {
    val mode: ZenithThemeMode
        @Composable
        get() = LocalThemeMode.current

    val accentPreset: ZenithAccentPreset
        @Composable
        get() = LocalAccentPreset.current

    val onAccentFill: Color
        @Composable
        get() = LocalAccentPreset.current.onSolidFill

    val motionSpec: ZenithMotionSpec
        @Composable
        get() = LocalMotionSpec.current

    val cardDensity: ZenithCardDensity
        @Composable
        get() = LocalCardDensity.current

    val numberFormat: NumberFormatStyle
        @Composable
        get() = LocalNumberFormatStyle.current

    val fontPreset: ZenithFontPreset
        @Composable
        get() = LocalFontPreset.current

    val isDark: Boolean
        @Composable
        get() = LocalThemeMode.current != ZenithThemeMode.LIGHT

    val isOled: Boolean
        @Composable
        get() = LocalThemeMode.current == ZenithThemeMode.OLED_BLACK

    val backgroundBrush: Brush
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightBackgroundBrush
            ZenithThemeMode.OBSIDIAN_NAVY -> AmbientBackgroundBrush
            ZenithThemeMode.OLED_BLACK -> OledBackgroundBrush
        }

    val heroGradient: Brush
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightHeroCardGradient
            ZenithThemeMode.OBSIDIAN_NAVY -> HeroCardGradient
            ZenithThemeMode.OLED_BLACK -> OledHeroCardGradient
        }

    val cardSurface: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightSurface
            ZenithThemeMode.OBSIDIAN_NAVY -> SlateDarkSurface
            ZenithThemeMode.OLED_BLACK -> OledPureBlackSurface
        }

    val cardGlassBackground: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> Color(0xF5FFFFFF)
            ZenithThemeMode.OBSIDIAN_NAVY -> SlateDarkSurface.copy(alpha = 0.85f)
            ZenithThemeMode.OLED_BLACK -> OledPureBlackSurface
        }

    val cardVariantSurface: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightSurfaceVariant
            ZenithThemeMode.OBSIDIAN_NAVY -> SlateDarkSurfaceVariant
            ZenithThemeMode.OLED_BLACK -> OledPureBlackSurfaceVariant
        }

    val glassCardBg: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightSurface.copy(alpha = 0.92f)
            ZenithThemeMode.OBSIDIAN_NAVY -> GlassCardBg
            ZenithThemeMode.OLED_BLACK -> OledPureBlackSurface
        }

    val glassCardBgElevated: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightSurfaceVariant
            ZenithThemeMode.OBSIDIAN_NAVY -> GlassCardBgElevated
            ZenithThemeMode.OLED_BLACK -> OledPureBlackSurfaceVariant
        }

    val borderColor: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightBorderSubtle
            ZenithThemeMode.OBSIDIAN_NAVY -> GlassBorderColor
            ZenithThemeMode.OLED_BLACK -> OledPureBlackBorder
        }

    val textPrimary: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightTextPrimary else SlateDarkTextPrimary

    val textSecondary: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightTextSecondary else SlateDarkTextSecondary

    val textMuted: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightTextMuted else SlateDarkTextMuted

    val accentIndigo: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) {
            LocalAccentPreset.current.lightAccent
        } else {
            LocalAccentPreset.current.darkAccent
        }

    val accentCyan: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightCyanAccent else PastelCyan

    val accentGreen: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightIncomeGreen else PastelGreen

    val accentRed: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightExpenseRed else PastelRose

    val accentAmber: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightGoalAmber else PastelAmber

    val accentPurple: Color
        @Composable
        get() = if (LocalThemeMode.current == ZenithThemeMode.LIGHT) LightPurpleAccent else PastelPurple

    val heroBorderColor: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> Color(0xFFBFCBFF)
            ZenithThemeMode.OBSIDIAN_NAVY -> GlassBorderColor
            ZenithThemeMode.OLED_BLACK -> OledPureBlackBorder
        }

    // Accessible deep solid action fills for white text/icons across all 3 themes (WCAG AA >= 5.0:1)
    val solidGreen: Color
        @Composable
        get() = Color(0xFF047857) // Emerald 700 (5.48:1 with white text)

    val solidIndigo: Color
        @Composable
        get() = LocalAccentPreset.current.solidFill

    val solidRed: Color
        @Composable
        get() = Color(0xFFBE123C) // Rose 700 (6.29:1 with white text)

    val solidAmber: Color
        @Composable
        get() = Color(0xFFB45309) // Amber 700 (5.02:1 with white text)

    val scrimFloor: Color
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> Color(0xFFF0F6EC)
            ZenithThemeMode.OBSIDIAN_NAVY -> Color(0xFF060906)
            ZenithThemeMode.OLED_BLACK -> OledPureBlackBackground
        }

    val navBarBrush: Brush
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightNavBarBrush
            ZenithThemeMode.OBSIDIAN_NAVY -> DarkNavBarBrush
            ZenithThemeMode.OLED_BLACK -> OledNavBarBrush
        }

    val navBarBorderBrush: Brush
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightNavBarBorderBrush
            ZenithThemeMode.OLED_BLACK -> OledNavBarBorderBrush
            ZenithThemeMode.OBSIDIAN_NAVY -> DarkNavBarBorderBrush
        }

    val navLensBrush: Brush
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightNavLensBrush
            ZenithThemeMode.OBSIDIAN_NAVY -> DarkNavLensBrush
            ZenithThemeMode.OLED_BLACK -> OledNavLensBrush
        }

    val navLensBorderBrush: Brush
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightNavLensBorderBrush
            ZenithThemeMode.OBSIDIAN_NAVY -> DarkNavLensBorderBrush
            ZenithThemeMode.OLED_BLACK -> OledNavLensBorderBrush
        }

    val glassIconRimBrush: Brush
        @Composable
        get() = when (LocalThemeMode.current) {
            ZenithThemeMode.LIGHT -> LightGlassIconRimBrush
            ZenithThemeMode.OBSIDIAN_NAVY -> DarkGlassIconRimBrush
            ZenithThemeMode.OLED_BLACK -> DarkGlassIconRimBrush
        }

    @Composable
    fun filterChipColors(
        selectedAccent: Color = accentPreset.solidFill,
        selectedText: Color = accentPreset.swatchColor
    ): SelectableChipColors = FilterChipDefaults.filterChipColors(
        containerColor = Color.Transparent,
        labelColor = textSecondary,
        iconColor = textSecondary,
        selectedContainerColor = selectedAccent.copy(alpha = if (isDark) 0.20f else 0.14f),
        selectedLabelColor = selectedText,
        selectedLeadingIconColor = selectedText
    )

    @Composable
    fun filterChipBorder(
        selected: Boolean,
        selectedColor: Color = accentPreset.swatchColor
    ): BorderStroke = FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = selected,
        borderColor = borderColor,
        selectedBorderColor = selectedColor.copy(alpha = if (isDark) 0.72f else 0.65f),
        borderWidth = 1.dp,
        selectedBorderWidth = 1.25.dp
    )
}

private val LightNavBarBrush = Brush.verticalGradient(
    listOf(Color(0xFAFFFFFF), Color(0xF0EDF4E8), Color(0xF8FFFFFF))
)
private val DarkNavBarBrush = Brush.verticalGradient(
    listOf(Color(0xF2151E14), Color(0xF70C120C), Color(0xFC080B08))
)
private val OledNavBarBrush = Brush.verticalGradient(
    listOf(Color(0xF4101610), Color(0xFA050705))
)
private val LightNavBarBorderBrush = Brush.linearGradient(
    listOf(Color(0xFFFFFFFF), Color(0xFFCBD5C4), Color(0xFFFFFFFF))
)
private val OledNavBarBorderBrush = Brush.linearGradient(
    listOf(Color(0x66FFFFFF), Color(0x38B6FF3B), Color(0x33FFFFFF))
)
private val DarkNavBarBorderBrush = Brush.linearGradient(
    listOf(
        Color(0x68FFFFFF),
        Color(0x4CB6FF3B),
        Color(0x20FFFFFF),
        Color(0x4A5BE26B)
    )
)
private val LightNavLensBrush = Brush.verticalGradient(
    listOf(Color(0xFFFFFFFF), Color(0xE6E7F5D0))
)
private val DarkNavLensBrush = Brush.verticalGradient(
    listOf(Color(0x3DFFFFFF), Color(0x28B6FF3B), Color(0x18FFFFFF))
)
private val OledNavLensBrush = Brush.verticalGradient(
    listOf(Color(0x33FFFFFF), Color(0x24B6FF3B))
)
private val LightNavLensBorderBrush = Brush.linearGradient(
    listOf(Color(0xFFFFFFFF), Color(0x663F6212), Color(0x88FFFFFF))
)
private val DarkNavLensBorderBrush = Brush.linearGradient(
    listOf(Color(0x75FFFFFF), Color(0x52B6FF3B), Color(0x33FFFFFF))
)
private val OledNavLensBorderBrush = Brush.linearGradient(
    listOf(Color(0x60FFFFFF), Color(0x48B6FF3B))
)
private val LightGlassIconRimBrush = Brush.linearGradient(
    listOf(Color(0xFFFFFFFF), Color(0x66CBD5E1))
)
private val DarkGlassIconRimBrush = Brush.linearGradient(
    listOf(Color(0x55FFFFFF), Color(0x18FFFFFF))
)

@Composable
fun CashFlowTheme(
    isDarkMode: Boolean = true,
    isOledBlack: Boolean = false,
    accentPreset: ZenithAccentPreset = ZenithAccentPreset.ZUPPI_LIME,
    motionSpec: ZenithMotionSpec = ZenithMotionSpec.FLUID,
    cardDensity: ZenithCardDensity = ZenithCardDensity.COMFORTABLE,
    numberFormatStyle: NumberFormatStyle = NumberFormatStyle.INTERNATIONAL,
    fontPreset: ZenithFontPreset = ZenithFontPreset.ZENITH_SANS,
    content: @Composable () -> Unit,
) {
    val themeMode = when {
        !isDarkMode -> ZenithThemeMode.LIGHT
        isOledBlack -> ZenithThemeMode.OLED_BLACK
        else -> ZenithThemeMode.OBSIDIAN_NAVY
    }
    val baseScheme = when (themeMode) {
        ZenithThemeMode.LIGHT -> LightColorScheme
        ZenithThemeMode.OLED_BLACK -> OledColorScheme
        ZenithThemeMode.OBSIDIAN_NAVY -> DarkColorScheme
    }
    val colorScheme = baseScheme.copy(
        primary = if (themeMode == ZenithThemeMode.LIGHT) accentPreset.lightAccent else accentPreset.swatchColor,
        onPrimary = if (themeMode == ZenithThemeMode.LIGHT) Color.White else accentPreset.onSolidFill
    )
    val activeTypography = androidx.compose.runtime.remember(fontPreset) {
        buildZenithTypography(fontPreset)
    }

    CompositionLocalProvider(
        LocalThemeMode provides themeMode,
        LocalAccentPreset provides accentPreset,
        LocalMotionSpec provides motionSpec,
        LocalCardDensity provides cardDensity,
        LocalNumberFormatStyle provides numberFormatStyle,
        LocalFontPreset provides fontPreset
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = activeTypography,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    CashFlowTheme(isDarkMode = darkTheme, isOledBlack = false, content = content)
}
