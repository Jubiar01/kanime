package com.kanime.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape

object KanimeButtonDefaults {
    val Shape: Shape = PillShape
    val IconButtonSize = 40.dp
    val MinWidth = 64.dp

    @Composable
    fun minHeight(): Dp {
        val window = LocalWindowSizeClass.current
        return when {
            window.isCompactWidth -> 42.dp
            window.widthSizeClass == KanimeWindowWidthSizeClass.Expanded -> 48.dp
            else -> 44.dp
        }
    }

    @Composable
    fun filledPadding(): PaddingValues {
        val window = LocalWindowSizeClass.current
        val horizontal = when {
            window.isCompactWidth -> 16.dp
            window.widthSizeClass == KanimeWindowWidthSizeClass.Expanded -> 26.dp
            else -> 20.dp
        }
        return PaddingValues(horizontal = horizontal, vertical = 10.dp)
    }

    @Composable
    fun textPadding(): PaddingValues {
        val window = LocalWindowSizeClass.current
        val horizontal = if (window.isCompactWidth) 10.dp else 14.dp
        return PaddingValues(horizontal = horizontal, vertical = 8.dp)
    }

    @Composable
    fun labelStyle() = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    )
}

@Composable
private fun rememberPressScale(
    source: MutableInteractionSource,
    enabled: Boolean,
    pressedScale: Float
): State<Float> {
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val pressed by source.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (!reducedMotion && enabled && pressed) pressedScale else 1f,
        animationSpec = KanimeMotion.pressSpring(),
        label = "KanimePressScale"
    )
}

@Composable
private fun KanimeButtonBase(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    containerColor: Color,
    containerBrush: Brush?,
    contentColor: Color,
    border: BorderStroke?,
    contentPadding: PaddingValues,
    interactionSource: MutableInteractionSource?,
    content: @Composable RowScope.() -> Unit
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val scale by rememberPressScale(source, enabled, 0.97f)
    val minHeight = KanimeButtonDefaults.minHeight()
    val useBrush = containerBrush != null && enabled

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { role = Role.Button },
        shape = shape,
        color = if (useBrush) Color.Transparent else containerColor,
        contentColor = contentColor,
        border = border,
        interactionSource = source
    ) {
        ProvideTextStyle(KanimeButtonDefaults.labelStyle()) {
            Row(
                modifier = Modifier
                    .then(if (useBrush && containerBrush != null) Modifier.background(containerBrush) else Modifier)
                    .defaultMinSize(
                        minWidth = KanimeButtonDefaults.MinWidth,
                        minHeight = minHeight
                    )
                    .padding(contentPadding),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
fun KanimeFilledButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = KanimeButtonDefaults.Shape,
    colors: ButtonColors? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = KanimeButtonDefaults.filledPadding(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val disabledContainer = scheme.onSurface.copy(alpha = 0.12f)
    val disabledContent = scheme.onSurface.copy(alpha = 0.38f)
    val brush = if (colors == null) {
        Brush.verticalGradient(listOf(lerp(scheme.primary, Color.White, 0.14f), scheme.primary))
    } else null
    val resolvedBorder = border ?: if (colors == null && enabled) {
        BorderStroke(
            1.dp,
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent))
        )
    } else null

    KanimeButtonBase(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        containerColor = when {
            !enabled -> colors?.disabledContainerColor ?: disabledContainer
            else -> colors?.containerColor ?: scheme.primary
        },
        containerBrush = brush,
        contentColor = when {
            !enabled -> colors?.disabledContentColor ?: disabledContent
            else -> colors?.contentColor ?: scheme.onPrimary
        },
        border = resolvedBorder,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun KanimeTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = KanimeButtonDefaults.Shape,
    colors: ButtonColors? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = KanimeButtonDefaults.filledPadding(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    KanimeButtonBase(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        containerColor = when {
            !enabled -> colors?.disabledContainerColor ?: scheme.onSurface.copy(alpha = 0.12f)
            else -> colors?.containerColor ?: scheme.secondaryContainer
        },
        containerBrush = null,
        contentColor = when {
            !enabled -> colors?.disabledContentColor ?: scheme.onSurface.copy(alpha = 0.38f)
            else -> colors?.contentColor ?: scheme.onSecondaryContainer
        },
        border = border ?: BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun KanimeOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = KanimeButtonDefaults.Shape,
    colors: ButtonColors? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = KanimeButtonDefaults.filledPadding(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    KanimeButtonBase(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        containerColor = Color.Transparent,
        containerBrush = null,
        contentColor = when {
            !enabled -> colors?.disabledContentColor ?: scheme.onSurface.copy(alpha = 0.38f)
            else -> colors?.contentColor ?: scheme.primary
        },
        border = border ?: BorderStroke(
            1.25.dp,
            if (enabled) scheme.outline.copy(alpha = 0.6f) else scheme.onSurface.copy(alpha = 0.12f)
        ),
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun KanimeTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = KanimeButtonDefaults.Shape,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues = KanimeButtonDefaults.textPadding(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    KanimeButtonBase(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        containerColor = Color.Transparent,
        containerBrush = null,
        contentColor = when {
            !enabled -> colors?.disabledContentColor ?: scheme.onSurface.copy(alpha = 0.38f)
            else -> colors?.contentColor ?: scheme.primary
        },
        border = null,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
private fun KanimeIconButtonBase(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke?,
    interactionSource: MutableInteractionSource?,
    content: @Composable () -> Unit
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val scale by rememberPressScale(source, enabled, 0.9f)

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(KanimeButtonDefaults.IconButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { role = Role.Button },
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        interactionSource = source
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
fun KanimeIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit
) {
    val base = LocalContentColor.current
    KanimeIconButtonBase(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerColor = when {
            !enabled -> colors?.disabledContainerColor ?: Color.Transparent
            else -> colors?.containerColor ?: Color.Transparent
        },
        contentColor = when {
            !enabled -> colors?.disabledContentColor ?: base.copy(alpha = 0.38f)
            else -> colors?.contentColor?.takeIf { it != Color.Unspecified } ?: base
        },
        border = null,
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun KanimeTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    KanimeIconButtonBase(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        containerColor = when {
            !enabled -> colors?.disabledContainerColor ?: scheme.onSurface.copy(alpha = 0.12f)
            else -> colors?.containerColor ?: scheme.secondaryContainer
        },
        contentColor = when {
            !enabled -> colors?.disabledContentColor ?: scheme.onSurface.copy(alpha = 0.38f)
            else -> colors?.contentColor ?: scheme.onSecondaryContainer
        },
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.3f)),
        interactionSource = interactionSource,
        content = content
    )
}

@Composable
fun KanimeControlChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    compact: Boolean = false,
    showChevron: Boolean = true,
    bordered: Boolean = true,
    enabled: Boolean = true,
    height: Dp = if (compact) 34.dp else 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    activeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by rememberPressScale(source, enabled, 0.95f)
    val background by animateColorAsState(
        targetValue = if (active) activeContainerColor else containerColor,
        label = "ControlChipBackground"
    )
    val foreground by animateColorAsState(
        targetValue = if (active) activeContentColor else contentColor,
        label = "ControlChipForeground"
    )
    val resolvedForeground = if (enabled) foreground else foreground.copy(alpha = 0.42f)
    val outline by animateColorAsState(
        targetValue = when {
            !bordered -> Color.Transparent
            active -> activeContentColor.copy(alpha = 0.24f)
            else -> scheme.outlineVariant.copy(alpha = 0.5f)
        },
        label = "ControlChipOutline"
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { role = if (showChevron) Role.DropdownList else Role.Button },
        shape = CircleShape,
        color = background,
        contentColor = resolvedForeground,
        border = if (bordered) BorderStroke(1.dp, outline) else null,
        interactionSource = source
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = height)
                .padding(horizontal = if (compact) 11.dp else 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    !enabled -> resolvedForeground
                    active -> IconTint.GREEN.on(background)
                    else -> IconTint.BLUE.on(background)
                },
                modifier = Modifier.size(if (compact) 16.dp else 18.dp)
            )
            Spacer(modifier = Modifier.width(if (compact) 5.dp else 7.dp))
            Text(
                text = label,
                fontFamily = GeistFontFamily,
                fontSize = if (compact) 12.sp else 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(
                        max = (if (compact) 132.dp else 188.dp) *
                            LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
                    )
                    .weight(1f, fill = false)
            )
            if (showChevron) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = if (enabled) IconTint.TEAL.on(background) else resolvedForeground,
                    modifier = Modifier.size(if (compact) 15.dp else 17.dp)
                )
            }
        }
    }
}

@Composable
fun KanimePillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    val source = remember { MutableInteractionSource() }
    val scale by rememberPressScale(source, enabled, 0.95f)
    val background by animateColorAsState(
        targetValue = if (selected) selectedContainerColor else containerColor,
        label = "PillChipBackground"
    )
    val foreground by animateColorAsState(
        targetValue = if (selected) selectedContentColor else contentColor,
        label = "PillChipForeground"
    )

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = if (compact) 32.dp else 38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { role = Role.Button },
        shape = CircleShape,
        color = background,
        contentColor = foreground,
        interactionSource = source
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (enabled) IconTint.GREEN.on(background) else LocalContentColor.current,
                    modifier = Modifier.size(if (compact) 13.dp else 15.dp)
                )
            }
            Text(
                text = label,
                fontFamily = GeistFontFamily,
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun KanimeChoiceChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    showCheck: Boolean = true,
    shape: Shape = PillShape,
    colors: SelectableChipColors? = null,
    border: BorderStroke? = null
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by rememberPressScale(source, enabled, 0.96f)
    val resolvedLeading: (@Composable () -> Unit)? = leadingIcon ?: if (selected && showCheck) {
        {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize)
            )
        }
    } else null

    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            ProvideTextStyle(
                MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            ) {
                label()
            }
        },
        leadingIcon = resolvedLeading,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = colors ?: FilterChipDefaults.filterChipColors(
            containerColor = scheme.surfaceContainerHigh,
            labelColor = scheme.onSurface,
            iconColor = IconTint.INDIGO.color,
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
            selectedLeadingIconColor = IconTint.GREEN.color,
            selectedTrailingIconColor = IconTint.GREEN.color
        ),
        border = border ?: FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = scheme.outlineVariant.copy(alpha = 0.5f),
            selectedBorderColor = scheme.primary.copy(alpha = 0.32f)
        ),
        interactionSource = source,
        modifier = modifier
            .heightIn(min = 40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    )
}
