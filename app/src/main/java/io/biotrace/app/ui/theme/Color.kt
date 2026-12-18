package io.biotrace.app.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// =============================================================================
// VitalSync Design System Color Palette (Light-First Minimal)
// =============================================================================

// Brand Tokens (from VitalSync logo)
val VitalTealPrimary = Color(0xFF0F6E68)
val VitalForestDark = Color(0xFF0E3B3A)
val VitalMintAccent = Color(0xFF3FD2A8)
val VitalMintSoft = Color(0xFFE3F7F0)
val VitalTealSoft = Color(0xFFE5F0EE)

// Background & Surfaces
val AppBackgroundGradientStart = Color(0xFFA0A1E0) // hsla(239, 51%, 75%, 1)
val AppBackgroundGradientEnd = Color(0xFF81C3D1)   // hsla(191, 47%, 66%, 1)
val AppCanvasBackground = Color(0xFF91B2D9)
val CardSurface = Color(0xBDFFFFFF)
val InnerWellSurface = Color(0x73FFFFFF)
val CardBorder = Color(0x8CFFFFFF)
val DividerSubtle = Color(0xFFDCE6E4)

fun Modifier.appBackgroundGradient(): Modifier = drawBehind {
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(AppBackgroundGradientStart, AppBackgroundGradientEnd),
            start = Offset(size.width, size.height),
            end = Offset.Zero
        )
    )
}

// Brand & Primary Accents
val BioOrangePrimary = Color(0xFF0F6E68) // Mapped to VitalSync Teal for primary metric accents
val BioOrangeSoftTint = Color(0xFFE5F0EE)
val BioOrangeGradientTop = Color(0x330F6E68)
val BioOrangeGradientBottom = Color(0x000F6E68)

// Semantic Metric Accents (tuned for light surfaces)
val EmeraldPrimary = Color(0xFF0F6E68)
val EmeraldSoftTint = Color(0xFFE3F7F0)

val SolarAmberPrimary = Color(0xFFD97706)
val SolarAmberSoftTint = Color(0xFFFEF3C7)

val CobaltBluePrimary = Color(0xFF0284C7)
val CobaltBlueSoftTint = Color(0xFFE0F2FE)

val IndigoSleepPrimary = Color(0xFF4F46E5)
val IndigoSleepSoftTint = Color(0xFFE0E7FF)

val CoralAlertPrimary = Color(0xFFDC2626)
val CoralAlertSoftTint = Color(0xFFFEE2E2)

val HeartRateRedPrimary = Color(0xFFE11D48)
val HeartRateRedSoftTint = Color(0xFFFFE4E6)

// Typography Colors
val TextPrimary = Color(0xFF0E3B3A)
val TextSecondary = Color(0xFF516B68)
val TextMuted = Color(0xFF7A918E)
val TextWhite = Color(0xFFFFFFFF)

// Semantic & Avatar Tokens
val BioTraceDot = VitalMintAccent
val ProfileAvatarBg = VitalMintSoft
val ProfileAvatarIcon = VitalTealPrimary
val CopilotGlowStart = VitalTealPrimary
val CopilotGlowEnd = VitalMintAccent
val CopilotBadgeBg = VitalMintSoft
val CopilotBadgeText = VitalTealPrimary
val StrainAlertBg = CoralAlertSoftTint
val StrainAlertBorder = Color(0xFFFECACA)
val StrainAlertText = CoralAlertPrimary
val SleepDeepColor = Color(0xFF4F46E5)
val SleepRemColor = Color(0xFF0284C7)
val SleepLightColor = Color(0xFF3FD2A8)

// =============================================================================
// Compatibility Aliases
// =============================================================================
val LightBackground = AppCanvasBackground
val PureWhite = TextWhite
val SoftInputBg = InnerWellSurface

val BioOrange = BioOrangePrimary
val BioOrangeBright = VitalTealPrimary
val BioOrangeLight = BioOrangeSoftTint
val BioOrangeDark = VitalForestDark

val ClinicalEmerald = EmeraldPrimary
val ClinicalEmeraldDark = VitalForestDark
val MintBadgeBg = VitalMintSoft
val MintBadgeText = VitalTealPrimary

val MacroProteinColor = EmeraldPrimary
val MacroCarbsColor = SolarAmberPrimary
val MacroFatsColor = TextSecondary

val CorrelationPeachBg = BioOrangeSoftTint
val CorrelationPeachBorder = CardBorder

val TextDark = TextPrimary
val TextGray = TextSecondary

val AlertRed = CoralAlertPrimary
val AlertRedLight = CoralAlertSoftTint
val AlertRedText = CoralAlertPrimary

val DarkBackground = AppCanvasBackground
val DarkSurface = CardSurface
val DarkSurfaceElevated = CardSurface
val DarkSurfaceBorder = CardBorder
val DarkInputBg = InnerWellSurface
val BioRed = HeartRateRedPrimary
val BioRedBright = HeartRateRedPrimary
val BioRedDark = VitalForestDark
val BioRedGlow = Color(0x26E11D48)
val StatusGreen = VitalMintAccent
val StatusOptimalBadge = VitalMintSoft
val StatusOptimalText = VitalTealPrimary

val HeroCardBg = CardSurface
val HeroCardTextPrimary = TextPrimary
val HeroCardTextSecondary = TextSecondary
val HeroCardTrack = DividerSubtle
val HeroCardButtonSecondary = InnerWellSurface

// Core Material theme mappings
val Primary = VitalTealPrimary
val OnPrimary = TextWhite
val PrimaryContainer = VitalMintSoft
val OnPrimaryContainer = VitalForestDark

val Secondary = TextSecondary
val OnSecondary = TextWhite
val SecondaryContainer = InnerWellSurface
val OnSecondaryContainer = TextPrimary

val Tertiary = VitalMintAccent
val OnTertiary = VitalForestDark
val TertiaryContainer = VitalMintSoft
val OnTertiaryContainer = VitalForestDark

val Error = CoralAlertPrimary
val OnError = TextWhite
val ErrorContainer = CoralAlertSoftTint
val OnErrorContainer = CoralAlertPrimary

val Background = AppCanvasBackground
val OnBackground = TextPrimary
val Surface = CardSurface
val OnSurface = TextPrimary
val SurfaceVariant = InnerWellSurface
val OnSurfaceVariant = TextSecondary
val Outline = CardBorder

// Metric indicators
val MetricHeartRate = HeartRateRedPrimary
val MetricHrv = VitalTealPrimary
val MetricSteps = SolarAmberPrimary
val MetricSleep = IndigoSleepPrimary
val MetricCalories = BioOrangePrimary
val MetricOxygen = CobaltBluePrimary
