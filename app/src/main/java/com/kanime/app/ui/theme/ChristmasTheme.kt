package com.kanime.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Christmas ("Festival of Pines") palettes. Light = snow white with pine green, holly red and
 * candle gold accents. Dark = cranberry night with the same accents lifted for contrast.
 * Every Material 3 role is filled so the whole app (nav bar, chips, cards, dialogs) flips at once.
 */

// LIGHT SCHEME — Snow Morning
val ChristmasLightPrimary = Color(0xFF2F6B3C)               // pine green
val ChristmasLightOnPrimary = Color(0xFFFFFFFF)
val ChristmasLightPrimaryContainer = Color(0xFFB5EFBB)
val ChristmasLightOnPrimaryContainer = Color(0xFF00210A)

val ChristmasLightSecondary = Color(0xFFA33A32)             // holly red
val ChristmasLightOnSecondary = Color(0xFFFFFFFF)
val ChristmasLightSecondaryContainer = Color(0xFFFFDAD5)
val ChristmasLightOnSecondaryContainer = Color(0xFF410004)

val ChristmasLightTertiary = Color(0xFF7A5900)              // candle gold
val ChristmasLightOnTertiary = Color(0xFFFFFFFF)
val ChristmasLightTertiaryContainer = Color(0xFFFFDE9B)
val ChristmasLightOnTertiaryContainer = Color(0xFF261A00)

val ChristmasLightError = Color(0xFFBA1A1A)
val ChristmasLightOnError = Color(0xFFFFFFFF)
val ChristmasLightErrorContainer = Color(0xFFFFDAD6)
val ChristmasLightOnErrorContainer = Color(0xFF410002)

val ChristmasLightBackground = Color(0xFFFAFAF4)            // snow paper
val ChristmasLightOnBackground = Color(0xFF1A1C18)
val ChristmasLightSurface = Color(0xFFFAFAF4)
val ChristmasLightOnSurface = Color(0xFF1A1C18)
val ChristmasLightSurfaceVariant = Color(0xFFDEE4D9)        // frost tint
val ChristmasLightOnSurfaceVariant = Color(0xFF424940)

val ChristmasLightOutline = Color(0xFF72796F)
val ChristmasLightOutlineVariant = Color(0xFFC2C9BD)

val ChristmasLightSurfaceDim = Color(0xFFDADBD4)
val ChristmasLightSurfaceBright = Color(0xFFFAFAF4)
val ChristmasLightSurfaceContainerLowest = Color(0xFFFFFFFF)
val ChristmasLightSurfaceContainerLow = Color(0xFFF4F5EE)
val ChristmasLightSurfaceContainer = Color(0xFFEEEFE8)
val ChristmasLightSurfaceContainerHigh = Color(0xFFE8E9E2)
val ChristmasLightSurfaceContainerHighest = Color(0xFFE3E4DD)

val ChristmasLightInverseSurface = Color(0xFF2F312C)
val ChristmasLightInverseOnSurface = Color(0xFFF1F1EA)
val ChristmasLightInversePrimary = Color(0xFF9AD49E)
val ChristmasLightSurfaceTint = Color(0xFF2F6B3C)
val ChristmasLightScrim = Color(0xFF000000)

// DARK SCHEME — Pine Night
val ChristmasDarkPrimary = Color(0xFF9AD49E)
val ChristmasDarkOnPrimary = Color(0xFF003914)
val ChristmasDarkPrimaryContainer = Color(0xFF1D5327)
val ChristmasDarkOnPrimaryContainer = Color(0xFFB5EFBB)

val ChristmasDarkSecondary = Color(0xFFFFB4AC)
val ChristmasDarkOnSecondary = Color(0xFF5C1510)
val ChristmasDarkSecondaryContainer = Color(0xFF7E2B24)
val ChristmasDarkOnSecondaryContainer = Color(0xFFFFDAD5)

val ChristmasDarkTertiary = Color(0xFFE9C16C)
val ChristmasDarkOnTertiary = Color(0xFF442B00)
val ChristmasDarkTertiaryContainer = Color(0xFF633F00)
val ChristmasDarkOnTertiaryContainer = Color(0xFFFFDE9B)

val ChristmasDarkError = Color(0xFFFFB4AB)
val ChristmasDarkOnError = Color(0xFF690005)
val ChristmasDarkErrorContainer = Color(0xFF93000A)
val ChristmasDarkOnErrorContainer = Color(0xFFFFDAD6)

val ChristmasDarkBackground = Color(0xFF211015)             // cranberry velvet
val ChristmasDarkOnBackground = Color(0xFFF8EBE4)
val ChristmasDarkSurface = Color(0xFF211015)
val ChristmasDarkOnSurface = Color(0xFFF8EBE4)
val ChristmasDarkSurfaceVariant = Color(0xFF514247)
val ChristmasDarkOnSurfaceVariant = Color(0xFFDBCAD0)

val ChristmasDarkOutline = Color(0xFFAD9198)
val ChristmasDarkOutlineVariant = Color(0xFF59434A)

val ChristmasDarkSurfaceDim = Color(0xFF211015)
val ChristmasDarkSurfaceBright = Color(0xFF493139)
val ChristmasDarkSurfaceContainerLowest = Color(0xFF180D10)
val ChristmasDarkSurfaceContainerLow = Color(0xFF2B191E)
val ChristmasDarkSurfaceContainer = Color(0xFF342025)
val ChristmasDarkSurfaceContainerHigh = Color(0xFF40282E)
val ChristmasDarkSurfaceContainerHighest = Color(0xFF4A3137)

val ChristmasDarkInverseSurface = Color(0xFFF6E8E3)
val ChristmasDarkInverseOnSurface = Color(0xFF352126)
val ChristmasDarkInversePrimary = Color(0xFF2F6B3C)
val ChristmasDarkSurfaceTint = Color(0xFF9AD49E)
val ChristmasDarkScrim = Color(0xFF000000)

// Seek bar accents — holly red melting into candle gold, snowball thumb with pine ring.
val ChristmasSeekGradientStart = Color(0xFFC8382F)
val ChristmasSeekGradientEnd = Color(0xFFE9B44C)
val ChristmasSeekThumbCore = Color(0xFFFFFFFF)
val ChristmasSeekThumbRing = Color(0xFF2F6B3C)
val ChristmasSeekBuffered = Color(0x59FFFFFF)

/** True when the Christmas theme (festive palette + snowfall) is active. */
val LocalChristmasTheme = staticCompositionLocalOf { false }
