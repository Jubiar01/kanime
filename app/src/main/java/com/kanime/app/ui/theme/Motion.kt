package com.kanime.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun kanimeMotionScheme(
    tier: PerformanceTier,
    reducedMotion: Boolean,
    classic: Boolean = false
): MotionScheme = when {
    reducedMotion || tier == PerformanceTier.LOW -> InstantMotion
    classic || tier == PerformanceTier.MID -> MotionScheme.standard()
    else -> MotionScheme.expressive()
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private object InstantMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/** Material 3 motion tokens and reduced-motion composition local. */
object KanimeMotion {
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val Short3 = 150
    const val Short4 = 200
    const val Medium1 = 250
    const val Medium2 = 300
    const val Medium3 = 350

    fun pressSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun dotSpring() = spring<Dp>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun pageTween(reducedMotion: Boolean) = tween<Float>(
        durationMillis = if (reducedMotion) 0 else Medium3,
        easing = Emphasized
    )

    fun fadeInTween(reducedMotion: Boolean) = tween<Float>(
        durationMillis = if (reducedMotion) 0 else Short4,
        easing = EmphasizedDecelerate
    )

    fun fadeOutTween(reducedMotion: Boolean) = tween<Float>(
        durationMillis = if (reducedMotion) 0 else Short3,
        easing = EmphasizedAccelerate
    )
}

val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalLowPowerDevice = staticCompositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}
