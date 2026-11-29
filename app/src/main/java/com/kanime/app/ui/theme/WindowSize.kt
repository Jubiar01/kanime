package com.kanime.app.ui.theme

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

enum class KanimeWindowWidthSizeClass {
    Compact,  // < 600dp (phones in portrait)
    Medium,   // 600..839dp (foldables unfolded, small tablets, phones in landscape)
    Expanded  // >= 840dp (tablets, large landscape)
}

enum class KanimeWindowHeightSizeClass {
    Compact,  // < 480dp (phone landscape, split-screen)
    Medium,   // 480..899dp
    Expanded  // >= 900dp
}

@Immutable
data class KanimeWindowSize(
    val widthSizeClass: KanimeWindowWidthSizeClass,
    val heightSizeClass: KanimeWindowHeightSizeClass,
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val isLandscape: Boolean
) {
    val isCompactWidth: Boolean
        get() = screenWidthDp < 360

    val useNavigationRail: Boolean
        get() = widthSizeClass != KanimeWindowWidthSizeClass.Compact ||
            heightSizeClass == KanimeWindowHeightSizeClass.Compact

    // Avoid squeezing a two-pane detail layout into short phone landscape windows.
    val useTwoPaneDetail: Boolean
        get() = widthSizeClass != KanimeWindowWidthSizeClass.Compact &&
            heightSizeClass != KanimeWindowHeightSizeClass.Compact

    val horizontalPadding: Dp
        get() = when {
            isCompactWidth -> KanimeSpacing.md
            widthSizeClass == KanimeWindowWidthSizeClass.Compact -> KanimeSpacing.lg
            widthSizeClass == KanimeWindowWidthSizeClass.Medium -> KanimeSpacing.xl
            else -> KanimeSpacing.xxl
        }

    val cardWidth: Dp
        get() = when {
            isCompactWidth -> 128.dp
            widthSizeClass == KanimeWindowWidthSizeClass.Compact -> 148.dp
            widthSizeClass == KanimeWindowWidthSizeClass.Medium -> 164.dp
            else -> 180.dp
        }

    val gridMinCellSize: Dp
        get() = when {
            isCompactWidth -> 124.dp
            widthSizeClass == KanimeWindowWidthSizeClass.Compact -> 142.dp
            widthSizeClass == KanimeWindowWidthSizeClass.Medium -> 158.dp
            else -> 174.dp
        }
}

val LocalWindowSizeClass = compositionLocalOf {
    KanimeWindowSize(
        widthSizeClass = KanimeWindowWidthSizeClass.Compact,
        heightSizeClass = KanimeWindowHeightSizeClass.Medium,
        screenWidthDp = 390,
        screenHeightDp = 844,
        isLandscape = false
    )
}

@Composable
fun rememberKanimeWindowSize(): KanimeWindowSize {
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize

    return remember(windowSize, density, config.screenWidthDp, config.screenHeightDp, config.orientation) {
        val widthDp = if (windowSize.width > 0) {
            (windowSize.width / density.density).roundToInt()
        } else {
            config.screenWidthDp
        }
        val heightDp = if (windowSize.height > 0) {
            (windowSize.height / density.density).roundToInt()
        } else {
            config.screenHeightDp
        }
        val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE || widthDp > heightDp
        val widthClass = when {
            widthDp < 600 -> KanimeWindowWidthSizeClass.Compact
            widthDp < 840 -> KanimeWindowWidthSizeClass.Medium
            else -> KanimeWindowWidthSizeClass.Expanded
        }
        val heightClass = when {
            heightDp < 480 -> KanimeWindowHeightSizeClass.Compact
            heightDp < 900 -> KanimeWindowHeightSizeClass.Medium
            else -> KanimeWindowHeightSizeClass.Expanded
        }
        KanimeWindowSize(
            widthSizeClass = widthClass,
            heightSizeClass = heightClass,
            screenWidthDp = widthDp,
            screenHeightDp = heightDp,
            isLandscape = isLandscape
        )
    }
}
