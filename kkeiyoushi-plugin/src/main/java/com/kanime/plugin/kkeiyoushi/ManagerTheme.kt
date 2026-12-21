package com.kanime.plugin.kkeiyoushi

import android.content.Intent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class ManagerStyle(val glass: Boolean, val accent: Color, val back: Color)
internal val LocalManagerStyle = staticCompositionLocalOf { ManagerStyle(false, Color.Unspecified, Color.Unspecified) }

private fun Intent.role(name: String, fallback: Color) = Color(getIntExtra(name, fallback.toArgb()))

// The signed KAnime activity supplies its resolved Material roles, including dynamic
// colors. A standalone launch uses the warm classic theme and system night mode.
@Composable
internal fun ManagerTheme(options: Intent, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = options.getBooleanExtra("dark", isSystemInDarkTheme())
    val colors = remember(options, dark) {
        val base = if (dark) darkColorScheme(
            primary = Color(0xFFE8BC9A), onPrimary = Color(0xFF46290F),
            primaryContainer = Color(0xFF5E3F24), onPrimaryContainer = Color(0xFFFFDCC2),
            surface = Color(0xFF17120F), background = Color(0xFF17120F),
            surfaceContainerLow = Color(0xFF201A17), surfaceContainer = Color(0xFF241E1B),
            surfaceContainerHigh = Color(0xFF2F2825), surfaceContainerHighest = Color(0xFF3A3330),
            outlineVariant = Color(0xFF50443C)
        ) else lightColorScheme(
            primary = Color(0xFF6F4E37), onPrimary = Color.White,
            primaryContainer = Color(0xFFF1DFD0), onPrimaryContainer = Color(0xFF2A160A),
            surface = Color(0xFFFFF8F5), background = Color(0xFFFFF8F5),
            surfaceContainerLow = Color(0xFFFDF1EA), surfaceContainer = Color(0xFFF7EBE4),
            surfaceContainerHigh = Color(0xFFF1E5DE), surfaceContainerHighest = Color(0xFFEBDFD9),
            outlineVariant = Color(0xFFD6C3B8)
        )
        base.copy(
            primary = options.role("primary", base.primary),
            onPrimary = options.role("onPrimary", base.onPrimary),
            primaryContainer = options.role("primaryContainer", base.primaryContainer),
            onPrimaryContainer = options.role("onPrimaryContainer", base.onPrimaryContainer),
            secondary = options.role("secondary", base.secondary),
            onSecondary = options.role("onSecondary", base.onSecondary),
            secondaryContainer = options.role("secondaryContainer", base.secondaryContainer),
            onSecondaryContainer = options.role("onSecondaryContainer", base.onSecondaryContainer),
            tertiary = options.role("tertiary", base.tertiary),
            onTertiary = options.role("onTertiary", base.onTertiary),
            tertiaryContainer = options.role("tertiaryContainer", base.tertiaryContainer),
            onTertiaryContainer = options.role("onTertiaryContainer", base.onTertiaryContainer),
            error = options.role("error", base.error),
            onError = options.role("onError", base.onError),
            errorContainer = options.role("errorContainer", base.errorContainer),
            onErrorContainer = options.role("onErrorContainer", base.onErrorContainer),
            background = options.role("background", base.background),
            onBackground = options.role("onBackground", base.onBackground),
            surface = options.role("surface", base.surface),
            onSurface = options.role("onSurface", base.onSurface),
            surfaceVariant = options.role("surfaceVariant", base.surfaceVariant),
            onSurfaceVariant = options.role("onSurfaceVariant", base.onSurfaceVariant),
            outline = options.role("outline", base.outline),
            outlineVariant = options.role("outlineVariant", base.outlineVariant),
            surfaceDim = options.role("surfaceDim", base.surfaceDim),
            surfaceBright = options.role("surfaceBright", base.surfaceBright),
            surfaceContainerLowest = options.role("surfaceContainerLowest", base.surfaceContainerLowest),
            surfaceContainerLow = options.role("surfaceContainerLow", base.surfaceContainerLow),
            surfaceContainer = options.role("surfaceContainer", base.surfaceContainer),
            surfaceContainerHigh = options.role("surfaceContainerHigh", base.surfaceContainerHigh),
            surfaceContainerHighest = options.role("surfaceContainerHighest", base.surfaceContainerHighest),
            inverseSurface = options.role("inverseSurface", base.inverseSurface),
            inverseOnSurface = options.role("inverseOnSurface", base.inverseOnSurface),
            inversePrimary = options.role("inversePrimary", base.inversePrimary),
            surfaceTint = options.role("surfaceTint", base.surfaceTint),
            scrim = options.role("scrim", base.scrim)
        )
    }
    val typography = remember(context, options) {
        val resources = runCatching { context.packageManager.getResourcesForApplication(HOST) }.getOrNull()
        fun family(key: String) = runCatching {
            FontFamily(requireNotNull(resources).getFont(options.getIntExtra(key, 0)))
        }.getOrDefault(FontFamily.Default)
        val body = family("regularFont")
        val heading = family("headingFont")
        fun type(size: Int, height: Int, bold: Boolean = false) = TextStyle(
            fontFamily = if (bold) heading else body,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = size.sp, lineHeight = height.sp
        )
        Typography(
            headlineSmall = type(19, 26, true), titleLarge = type(18, 24, true),
            titleMedium = type(16, 22, true), titleSmall = type(14, 20, true),
            bodyLarge = type(15, 22), bodyMedium = type(14, 20), bodySmall = type(12, 18),
            labelLarge = type(14, 20, true), labelMedium = type(12, 16, true)
        )
    }
    val style = ManagerStyle(options.getBooleanExtra("glass", false),
        options.role("accent", if (dark) Color(0xFF78DED0) else Color(0xFF006B62)),
        options.role("back", if (dark) Color(0xFFA2DB96) else Color(0xFF30672E)))
    CompositionLocalProvider(LocalManagerStyle provides style) {
        MaterialTheme(colorScheme = colors, typography = typography, shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ), content = content)
    }
}
