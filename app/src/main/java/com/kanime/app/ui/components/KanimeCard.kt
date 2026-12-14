package com.kanime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Indication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.glassBorder
import com.kanime.app.ui.theme.glassSheen
import com.kanime.app.ui.theme.glassTint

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
        val radius = (base + extra + if (LocalLiquidGlass.current) 6.dp else 0.dp).coerceAtLeast(4.dp)
        return remember(radius) { RoundedCornerShape(radius) }
    }

    /** Hairline outline that keeps cards defined without heavy shadows. */
    @Composable
    fun border(): BorderStroke {
        if (LocalGlassTheme.current) return glassBorder()
        val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
        return BorderStroke(
            width = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.42f else 0.24f)
        )
    }
}

/**
 * Cards use the theme's press motion or a ripple when motion is reduced.
 */
@Composable
fun Modifier.kanimePressable(
    onClick: () -> Unit,
    role: Role = Role.Button,
    pressedScale: Float = 0.97f,
    interactionSource: MutableInteractionSource? = null,
    indication: Indication? = null
): Modifier {
    if (LocalReducedMotion.current || LocalLowPowerDevice.current) {
        return clickable(interactionSource, indication ?: ripple(), role = role, onClick = onClick)
    }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    return kanimePressScale(source, pressedScale)
        .clickable(source, indication, role = role, onClick = onClick)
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
    val scheme = MaterialTheme.colorScheme
    val neutral = containerColor == scheme.surfaceContainerLow || containerColor == scheme.surfaceContainerHigh
    val animatedContainer = kanimeStateColor(
        targetValue = if (neutral) containerColor.glassTint() else containerColor,
        label = "KanimeCardContainer"
    )
    // Static panels and low-power cards don't need a press observer or a rendering layer.
    val interactionSource = if (onClick != null && !LocalReducedMotion.current && !LocalLowPowerDevice.current) {
        remember { MutableInteractionSource() }
    } else null
    val card = if (interactionSource != null) modifier.kanimePressScale(interactionSource, 0.985f) else modifier

    Surface(
        modifier = card
            .christmasCardFrame(shape)
            .glassSheen(shape),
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
                modifier = tapModifier,
                propagateMinConstraints = true
            ) {
                content()
            }
        } else {
            content()
        }
    }
}
