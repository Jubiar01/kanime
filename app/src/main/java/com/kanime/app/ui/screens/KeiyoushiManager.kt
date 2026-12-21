package com.kanime.app.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.kanime.app.R
import com.kanime.app.data.manga.KEI_PACKAGE
import com.kanime.app.data.manga.hasKeiProvider
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalGlassTheme

// Share the resolved palette (including dynamic or seasonal colors) with the signed
// companion. The companion never needs access to the app's private preferences.
@Composable
internal fun openExtensionManager(suggestMangaPill: Boolean = false): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val colors = MaterialTheme.colorScheme
    val glass = LocalGlassTheme.current
    val accent = IconTint.TEAL.color
    val back = IconTint.GREEN.color
    return {
        runCatching {
            check(context.hasKeiProvider())
            launcher.launch(Intent("com.kanime.plugin.SOURCE").setPackage(KEI_PACKAGE).apply {
                putExtra("suggestMangaPill", suggestMangaPill)
                putExtra("glass", glass)
                putExtra("dark", colors.surface.luminance() < 0.3f)
                putExtra("accent", accent.toArgb())
                putExtra("back", back.toArgb())
                putExtra("regularFont", R.font.geist_regular)
                putExtra("headingFont", R.font.geist_semibold)
                putExtra("primary", colors.primary.toArgb())
                putExtra("onPrimary", colors.onPrimary.toArgb())
                putExtra("primaryContainer", colors.primaryContainer.toArgb())
                putExtra("onPrimaryContainer", colors.onPrimaryContainer.toArgb())
                putExtra("secondary", colors.secondary.toArgb())
                putExtra("onSecondary", colors.onSecondary.toArgb())
                putExtra("secondaryContainer", colors.secondaryContainer.toArgb())
                putExtra("onSecondaryContainer", colors.onSecondaryContainer.toArgb())
                putExtra("tertiary", colors.tertiary.toArgb())
                putExtra("onTertiary", colors.onTertiary.toArgb())
                putExtra("tertiaryContainer", colors.tertiaryContainer.toArgb())
                putExtra("onTertiaryContainer", colors.onTertiaryContainer.toArgb())
                putExtra("error", colors.error.toArgb())
                putExtra("onError", colors.onError.toArgb())
                putExtra("errorContainer", colors.errorContainer.toArgb())
                putExtra("onErrorContainer", colors.onErrorContainer.toArgb())
                putExtra("background", colors.background.toArgb())
                putExtra("onBackground", colors.onBackground.toArgb())
                putExtra("surface", colors.surface.toArgb())
                putExtra("onSurface", colors.onSurface.toArgb())
                putExtra("surfaceVariant", colors.surfaceVariant.toArgb())
                putExtra("onSurfaceVariant", colors.onSurfaceVariant.toArgb())
                putExtra("outline", colors.outline.toArgb())
                putExtra("outlineVariant", colors.outlineVariant.toArgb())
                putExtra("surfaceDim", colors.surfaceDim.toArgb())
                putExtra("surfaceBright", colors.surfaceBright.toArgb())
                putExtra("surfaceContainerLowest", colors.surfaceContainerLowest.toArgb())
                putExtra("surfaceContainerLow", colors.surfaceContainerLow.toArgb())
                putExtra("surfaceContainer", colors.surfaceContainer.toArgb())
                putExtra("surfaceContainerHigh", colors.surfaceContainerHigh.toArgb())
                putExtra("surfaceContainerHighest", colors.surfaceContainerHighest.toArgb())
                putExtra("inverseSurface", colors.inverseSurface.toArgb())
                putExtra("inverseOnSurface", colors.inverseOnSurface.toArgb())
                putExtra("inversePrimary", colors.inversePrimary.toArgb())
                putExtra("surfaceTint", colors.surfaceTint.toArgb())
                putExtra("scrim", colors.scrim.toArgb())
            })
        }.onFailure {
            Toast.makeText(context, "Install KKeiyoushi signed with this KAnime build.", Toast.LENGTH_LONG).show()
        }
    }
}
