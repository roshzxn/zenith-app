package com.zenith.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush

// =========================================================================
// ZUPPI DESIGN SYSTEM & MULTI-THEME PALETTE ("Your Money. Your Control.")
// =========================================================================

// --- Core Zuppi Brand Tokens ---
val ZuppiLime = Color(0xFFB6FF3B)                // Brand primary (16.36:1 AAA on #0A0A0A)
val ZuppiGlowGreen = Color(0xFF5BE26B)           // Secondary brand glow (11.82:1 AAA on #0A0A0A)
val ZuppiDeepBlack = Color(0xFF0A0A0A)           // Deep carbon base & ink on lime fills
val ZuppiCharcoal = Color(0xFF1F1F1F)            // Brand slate card
val ZuppiLightBrandGreen = Color(0xFF3F6212)     // Light-mode Lime-800 (7.08:1 AAA on white)
val ZuppiLightBrandFill = Color(0xFF4D7C0F)      // Light-mode button fill (5.12:1 AA w/ white)

// --- Dark Surface Architecture (Zuppi Carbon Charcoal) ---
val SlateDarkBackground = Color(0xFF0A0D0A)      // Deep moss-carbon base
val SlateDarkSurface = Color(0xFF111611)         // Primary dark card surface
val SlateDarkSurfaceVariant = Color(0xFF192119)  // Elevated container / input fields
val SlateDarkBorder = Color(0xFF283428)          // Clean outline border
val SlateDarkBorderSubtle = Color(0x22B6FF3B)    // Subtle lime-tinted glass border

// --- Light Surface Architecture (Crisp Fresh Porcelain) ---
val LightBackground = Color(0xFFF4F8F0)          // Crisp fresh sage-porcelain canvas
val LightSurface = Color(0xFFFFFFFF)             // Pure white card surface
val LightSurfaceVariant = Color(0xFFEDF3E8)      // Elevated container / input fields
val LightBorder = Color(0xFFCBD5C4)              // Crisp soft-sage border
val LightBorderSubtle = Color(0xFFD6E0CE)        // Clear card outline on porcelain

// --- Typography Tokens ---
val SlateDarkTextPrimary = Color(0xFFF8FAFC)     // Ultra-crisp primary text (dark)
val SlateDarkTextSecondary = Color(0xFF9AA79B)   // Muted sage-slate subtitle (dark)
val SlateDarkTextMuted = Color(0xFF839386)       // Accessible tertiary captions (>=4.5:1)

val LightTextPrimary = Color(0xFF0F1711)         // Deep charcoal-green primary text (light)
val LightTextSecondary = Color(0xFF435247)       // Slate-sage secondary subtitle (light)
val LightTextMuted = Color(0xFF526256)           // Accessible tertiary captions (>=5.6:1 on frost)

// --- Minimalist Glass & Elevation Tokens ---
val GlassCardBg = Color(0x16FFFFFF)              // 8.5% clean translucent glass
val GlassCardBgElevated = Color(0x22FFFFFF)      // 13% elevated glass
val GlassCardBgHover = Color(0x2BFFFFFF)         // 17% hover
val GlassBorderColor = Color(0x16FFFFFF)         // Hairline glass border
val GlassBorderHighlight = Color(0x45B6FF3B)     // Soft Zuppi Lime glow
val GlassSurfaceDark = Color(0xCC0C120C)         // 80% dark carbon glass

// --- Brand Primary & Secondary (Mapped cleanly to Zuppi Lime / Glow) ---
val EmeraldDarkPrimary = ZuppiLime               // Electric Lime primary (dark/OLED)
val LightIndigoPrimary = ZuppiLightBrandGreen    // WCAG AAA Lime-800 for light surfaces
val EmeraldDarkContainer = Color(0xFF1A290D)     // Deep lime-moss container
val LightIndigoContainer = Color(0xFFE7F5D0)     // Soft lime-tinted light container
val EmeraldOnPrimary = ZuppiDeepBlack            // #0A0A0A ink on #B6FF3B (16.36:1 AAA)
val EmeraldOnContainer = Color(0xFFE5FFAC)
val PastelIndigo = ZuppiLime
val PastelIndigoContainer = Color(0x24B6FF3B)

// --- Secondary Accent (Mint Cyan & Soft Teal) ---
val GoldAccent = Color(0xFF06B6D4)               // Clean Cyan accent
val CyanDarkSecondary = Color(0xFF06B6D4)
val LightCyanAccent = Color(0xFF0891B2)          // Deep readable cyan for light surfaces
val GoldContainer = Color(0xFF083344)
val GoldOnContainer = Color(0xFFCFFAFE)
val PastelCyan = Color(0xFF22D3EE)
val PastelCyanContainer = Color(0x2622D3EE)

// --- Semantic Financial Indicators (Cool Mint Emerald kept distinct from Brand Lime) ---
val IncomeGreen = Color(0xFF10B981)              // Mint Emerald (Income)
val LightIncomeGreen = Color(0xFF047857)         // High-contrast emerald for light cards
val IncomeGreenContainer = Color(0xFF064E3B)
val IncomeGreenOnContainer = Color(0xFFA7F3D0)
val PastelGreen = Color(0xFF34D399)
val PastelGreenContainer = Color(0x2634D399)

val ExpenseRed = Color(0xFFF43F5E)               // Coral Rose Red
val LightExpenseRed = Color(0xFFE11D48)          // High-contrast rose for light cards
val ExpenseRedContainer = Color(0xFF881337)
val ExpenseRedOnContainer = Color(0xFFFECDD3)
val PastelRose = Color(0xFFFB7185)
val PastelRoseContainer = Color(0x26FB7185)

val GoalAmber = Color(0xFFF59E0B)                // Warm Sunset Amber
val LightGoalAmber = Color(0xFFB45309)           // High-contrast accessible amber (>=4.7:1)
val GoalAmberContainer = Color(0xFF78350F)
val GoalAmberOnContainer = Color(0xFFFEF3C7)
val PastelAmber = Color(0xFFFBBF24)
val PastelAmberContainer = Color(0x26FBBF24)

val PastelPurple = Color(0xFFA78BFA)             // Soft Purple for AI & Analytics
val LightPurpleAccent = Color(0xFF7C3AED)        // High-contrast purple for light cards
val PastelPurpleContainer = Color(0x26A78BFA)

// --- Ambient & Gradient Brushes ---
val AmbientBackgroundBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF111C0A), // Soft ambient moss-lime zenith
        Color(0xFF0A0E0A), // Zuppi carbon base
        Color(0xFF070907)  // Deep floor
    )
)

val LightBackgroundBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFFEDF6E2), // Soft fresh lime-tint top wash
        Color(0xFFF5F8F2), // Clean porcelain body
        Color(0xFFF0F4EC)  // Subtle cool sage floor
    )
)

val HeroCardGradient = Brush.linearGradient(
    colors = listOf(
        Color(0xFF1A2B0E), // Deep Zuppi moss glow corner
        Color(0xFF0E140E), // Carbon Slate
        Color(0xFF080A08)  // Base dark
    )
)

val LightHeroCardGradient = Brush.linearGradient(
    colors = listOf(
        Color(0xFFFFFFFF), // Crisp white highlight
        Color(0xFFF1F8E8), // Soft fresh lime wash
        Color(0xFFDFECCB)  // Layered frosted lime finish
    )
)

val FamilyHeroCardGradient = HeroCardGradient

val AiCardGradient = Brush.linearGradient(
    colors = listOf(
        Color(0xFF12260A), // Deep Moss
        Color(0xFF0E1714), // Carbon Teal
        Color(0xFF0C2A24)  // Glow Emerald-Teal
    )
)

val GlassBorderBrush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.28f),
        Color(0xFFB6FF3B).copy(alpha = 0.36f),
        Color.White.copy(alpha = 0.08f)
    )
)

// --- OLED Pure Black (#000000) Tokens ---
val OledPureBlackBackground = Color(0xFF000000)      // True #000000 pure black
val OledPureBlackSurface = Color(0xFF080A08)         // Pitch moss-black card surface
val OledPureBlackSurfaceVariant = Color(0xFF111511)  // Elevated container
val OledPureBlackBorder = Color(0xFF1E291C)          // Subtle lime-tinted contrast outline
val OledPureBlackBorderSubtle = Color(0x2EB6FF3B)

val OledBackgroundBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF000000),
        Color(0xFF000000),
        Color(0xFF000000)
    )
)

val OledHeroCardGradient = Brush.linearGradient(
    colors = listOf(
        Color(0xFF101C09),
        Color(0xFF070A07),
        Color(0xFF000000)
    )
)

val OledFamilyHeroCardGradient = OledHeroCardGradient
