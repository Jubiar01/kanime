package com.kanime.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Indication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.christmasCardFrame

/**
 * KAnime card design system.
 *
 * One responsive shape scale, one tonal surface, one hairline border and one press motion are
 * shared by every card in the app (poster cards, episode rows, schedule rows, panels, ...), so
 * the whole UI reads as a single family and scales cleanly from small phones to tablets.
 */
object KanimeCardDefaults {

    /** Default card container: a quiet tonal surface that works in light and dark. */
    val containerColor: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerLow

    /** Raised variant for cards that sit on top of another card (banners, nested panels). */
    val raisedContainerColor: Color
        @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh

    /**
     * Corner radius that grows with the window: tight on small phones, softer on tablets.
     * [extra] lets nested or small elements (thumbnails, chips) step the radius up or down.
     */
    @Composable
    fun shape(extra: Dp = 0.dp): Shape {
        val window = LocalWindowSizeClass.current
        val base = when {
            window.isCompactWidth -> 14.dp
            window.widthSizeClass == KanimeWindowWidthSizeClass.Compact -> 18.dp
            window.widthSizeClass == KanimeWindowWidthSizeClass.Medium -> 20.dp
            else -> 22.dp
        }
        val radius = (base + extra).coerceAtLeast(4.dp)
        return remember(radius) { RoundedCornerShape(radius) }
    }

    /** Hairline outline that keeps cards defined without heavy shadows. */
    @Composable
    fun border(): BorderStroke {
        val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
        return BorderStroke(
            width = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.42f else 0.24f)
        )
    }
}

/**
 * Smooth press feedback shared by cards: a spring scale-down on press, no ripple clutter.
 * Honors reduced-motion and low-power settings.
 */
@Composable
fun Modifier.kanimePressable(
    onClick: () -> Unit,
    role: Role = Role.Button,
    pressedScale: Float = 0.97f,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    indication: Indication? = null
): Modifier {
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) pressedScale else 1f,
        animationSpec = KanimeMotion.pressSpring(),
        label = "KanimePressScale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = indication,
            role = role,
            onClick = onClick
        )
}

/**
 * The KAnime card container. Pass [onClick] to make it interactive (spring press + ripple);
 * leave it null for static panels. Colors animate smoothly when [containerColor] changes
 * (for example a selected or "now playing" state).
 */
@Composable
fun KanimeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = KanimeCardDefaults.shape(),
    containerColor: Color = KanimeCardDefaults.containerColor,
    border: BorderStroke? = KanimeCardDefaults.border(),
    role: Role = Role.Button,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val animatedContainer by animateColorAsState(
        targetValue = containerColor,
        animationSpec = if (reducedMotion) snap() else tween(KanimeMotion.Short4),
        label = "KanimeCardContainer"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && !reducedMotion) 0.985f else 1f,
        animationSpec = KanimeMotion.pressSpring(),
        label = "KanimeCardPressScale"
    )

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .christmasCardFrame(shape),
        shape = shape,
        color = animatedContainer,
        border = border
    ) {
        if (onClick != null) {
            val indication = ripple(color = MaterialTheme.colorScheme.primary)
            val tapModifier = if (onLongClick == null) {
                Modifier.clickable(interactionSource, indication, role = role, onClick = onClick)
            } else {
                Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = indication,
                    role = role,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClickLabel,
                    onClick = onClick
                )
            }
            Box(
                modifier = Modifier.clip(shape).then(tapModifier),
                propagateMinConstraints = true
            ) {
                content()
            }
        } else {
            content()
        }
    }
}
