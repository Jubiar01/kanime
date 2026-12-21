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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.KanimeWindowWidthSizeClass
import com.kanime.app.ui.theme.GlassTone
import com.kanime.app.ui.theme.LocalClassicTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.LocalPlayerGlass
import com.kanime.app.ui.theme.liquidPanelGlass
import com.kanime.app.ui.theme.playerGlassSheetBorder
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.PillShape

object KanimeButtonDefaults {
    val Shape: Shape = PillShape
    val IconButtonSize = 40.dp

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
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun KanimeButtonBase(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    colors: ButtonColors,
    border: BorderStroke?,
    contentPadding: PaddingValues,
    interactionSource: MutableInteractionSource?,
    content: @Composable RowScope.() -> Unit,
    classicGradient: Boolean = false,
    glassTone: GlassTone = GlassTone.Normal,
    customColors: Boolean = false
) {
    if (LocalPlayerGlass.current && LocalLiquidGlass.current && !customColors) {
        PlayerGlassButton(
            onClick, modifier, enabled, shape, glassTone, contentPadding, interactionSource, content
        )
    } else if (LocalClassicTheme.current) {
        val window = LocalWindowSizeClass.current
        val minHeight = when {
            window.isCompactWidth -> 42.dp
            window.widthSizeClass == KanimeWindowWidthSizeClass.Expanded -> 48.dp
            else -> 44.dp
        }
        val source = interactionSource ?: remember { MutableInteractionSource() }
        val gradient = if (enabled && classicGradient) remember(colors.containerColor) {
            Brush.verticalGradient(listOf(lerp(colors.containerColor, Color.White, 0.14f), colors.containerColor))
        } else null
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.minimumInteractiveComponentSize()
                .kanimePressScale(source, 0.97f)
                .semantics { role = Role.Button },
            shape = shape,
            color = when {
                !enabled -> colors.disabledContainerColor
                gradient != null -> Color.Transparent
                else -> colors.containerColor
            },
            contentColor = if (enabled) colors.contentColor else colors.disabledContentColor,
            border = border ?: if (gradient != null) remember {
                BorderStroke(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)))
            } else null,
            interactionSource = source
        ) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                Row(
                    modifier = Modifier
                        .then(if (gradient != null) Modifier.background(gradient) else Modifier)
                        .defaultMinSize(minWidth = 64.dp, minHeight = minHeight)
                        .padding(contentPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    } else if (LocalReducedMotion.current || LocalLowPowerDevice.current || shape != PillShape) {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            elevation = null,
            border = border,
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content
        )
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            colors = colors,
            elevation = null,
            border = border,
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = content
        )
    }
}

/** Frosted button used everywhere inside the player dialog while Liquid Glass is on. */
@Composable
private fun PlayerGlassButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    tone: GlassTone,
    contentPadding: PaddingValues,
    interactionSource: MutableInteractionSource?,
    content: @Composable RowScope.() -> Unit
) {
    val window = LocalWindowSizeClass.current
    val minHeight = when {
        window.isCompactWidth -> 42.dp
        window.widthSizeClass == KanimeWindowWidthSizeClass.Expanded -> 48.dp
        else -> 44.dp
    }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .kanimePressScale(source, 0.97f)
            .semantics { role = Role.Button }
            .liquidPanelGlass(shape, tone),
        shape = shape,
        color = Color.Transparent,
        contentColor = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.38f),
        interactionSource = source
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = 64.dp, minHeight = minHeight)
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
    KanimeButtonBase(
        onClick, modifier, enabled, shape,
        colors ?: ButtonDefaults.buttonColors(),
        border, contentPadding, interactionSource, content,
        classicGradient = colors == null,
        glassTone = GlassTone.Strong,
        customColors = colors != null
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
    KanimeButtonBase(
        onClick, modifier, enabled, shape,
        colors ?: ButtonDefaults.filledTonalButtonColors(),
        border ?: if (LocalClassicTheme.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        } else null,
        contentPadding, interactionSource, content,
        glassTone = GlassTone.Normal,
        customColors = colors != null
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
    KanimeButtonBase(
        onClick, modifier, enabled, shape,
        colors ?: ButtonDefaults.outlinedButtonColors(),
        border ?: if (LocalClassicTheme.current) {
            val scheme = MaterialTheme.colorScheme
            BorderStroke(1.25.dp, if (enabled) scheme.outline.copy(alpha = 0.6f) else scheme.onSurface.copy(alpha = 0.12f))
        } else ButtonDefaults.outlinedButtonBorder(enabled),
        contentPadding, interactionSource, content,
        glassTone = GlassTone.Outline,
        customColors = colors != null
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
    KanimeButtonBase(
        onClick, modifier, enabled, shape,
        colors ?: ButtonDefaults.textButtonColors(),
        null, contentPadding, interactionSource, content,
        glassTone = GlassTone.Flat,
        customColors = colors != null
    )
}

/** Classic uses separate filter chips. Other styles use a connected single-choice group. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun <T> KanimeChoiceGroup(
    options: List<T>,
    selectedOption: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    equalWidths: Boolean = false,
    icon: ((T) -> ImageVector)? = null,
    iconTint: (T) -> IconTint = { IconTint.TEAL },
    label: @Composable (T) -> String
) {
    val classic = LocalClassicTheme.current
    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(
            if (classic) KanimeSpacing.sm else ButtonGroupDefaults.ConnectedSpaceBetween
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { index, option ->
            val checked = option == selectedOption
            if (classic) {
                KanimeFilterChip(
                    label = label(option),
                    leadingIcon = icon?.invoke(option),
                    iconTint = iconTint(option),
                    selected = checked,
                    onClick = { onSelect(option) }
                )
                return@forEachIndexed
            }
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = checked,
                onCheckedChange = { if (it) onSelect(option) },
                shapes = shapes,
                modifier = Modifier
                    .then(if (equalWidths) Modifier.weight(1f) else Modifier)
                    .semantics {
                        role = Role.RadioButton
                        selected = checked
                    },
                contentPadding = PaddingValues(horizontal = if (equalWidths) 6.dp else 12.dp, vertical = 10.dp)
            ) {
                if (icon != null) {
                    Icon(icon(option), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    label(option),
                    style = if (checked) MaterialTheme.typography.labelLargeEmphasized
                        else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Modifier.kanimePressScale(source: MutableInteractionSource, pressedScale: Float): Modifier {
    if (LocalReducedMotion.current || LocalLowPowerDevice.current) return this
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (LocalClassicTheme.current) KanimeMotion.pressSpring() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "KanimePressScale"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun kanimeStateColor(targetValue: Color, label: String): Color {
    if (LocalReducedMotion.current || LocalLowPowerDevice.current) return targetValue
    return animateColorAsState(
        targetValue = targetValue,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = label
    ).value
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
    glassTone: GlassTone? = null,
    content: @Composable () -> Unit
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val glass = if (glassTone != null) Modifier.liquidPanelGlass(CircleShape, glassTone) else Modifier

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(KanimeButtonDefaults.IconButtonSize)
            .kanimePressScale(source, 0.9f)
            .semantics { role = Role.Button }
            .then(glass),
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
    val glass = colors == null && LocalPlayerGlass.current && LocalLiquidGlass.current
    KanimeIconButtonBase(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        glassTone = if (glass) GlassTone.Normal else null,
        containerColor = when {
            glass -> Color.Transparent
            !enabled -> colors?.disabledContainerColor ?: scheme.onSurface.copy(alpha = 0.12f)
            else -> colors?.containerColor ?: scheme.secondaryContainer
        },
        contentColor = when {
            !enabled -> colors?.disabledContentColor ?: scheme.onSurface.copy(alpha = 0.38f)
            else -> colors?.contentColor ?: scheme.onSecondaryContainer
        },
        border = if (glass) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.3f)),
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
    activeContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    shapeOverride: Shape? = null
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val background = kanimeStateColor(
        targetValue = if (active) activeContainerColor else containerColor,
        label = "ControlChipBackground"
    )
    val foreground = kanimeStateColor(
        targetValue = if (active) activeContentColor else contentColor,
        label = "ControlChipForeground"
    )
    val resolvedForeground = if (enabled) foreground else foreground.copy(alpha = 0.42f)
    // Callers that already paint their own glass pass a transparent container; leave those alone.
    val panel = LocalPlayerGlass.current && LocalLiquidGlass.current && background.alpha > 0f
    val chipShape = shapeOverride ?: if (!LocalClassicTheme.current && active) MaterialTheme.shapes.small else CircleShape
    val outline = kanimeStateColor(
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
            .kanimePressScale(source, 0.95f)
            .semantics { role = if (showChevron) Role.DropdownList else Role.Button }
            .then(if (panel) Modifier.liquidPanelGlass(chipShape, if (active) GlassTone.Strong else GlassTone.Normal) else Modifier),
        shape = chipShape,
        color = if (panel) Color.Transparent else background,
        contentColor = resolvedForeground,
        border = if (bordered && !panel) BorderStroke(1.dp, outline) else null,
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
    val background = kanimeStateColor(
        targetValue = if (selected) selectedContainerColor else containerColor,
        label = "PillChipBackground"
    )
    val foreground = kanimeStateColor(
        targetValue = if (selected) selectedContentColor else contentColor,
        label = "PillChipForeground"
    )
    val panel = LocalPlayerGlass.current && LocalLiquidGlass.current && background.alpha > 0f
    val chipShape = if (!LocalClassicTheme.current && selected) MaterialTheme.shapes.small else CircleShape

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = if (compact) 32.dp else 38.dp)
            .kanimePressScale(source, 0.95f)
            .semantics { role = Role.Button }
            .then(if (panel) Modifier.liquidPanelGlass(chipShape, if (selected) GlassTone.Strong else GlassTone.Normal) else Modifier),
        shape = chipShape,
        color = if (panel) Color.Transparent else background,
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
        shape = if (!LocalClassicTheme.current && selected && shape == PillShape) MaterialTheme.shapes.small else shape,
        colors = colors ?: FilterChipDefaults.filterChipColors(
            containerColor = scheme.surfaceContainerHigh,
            labelColor = scheme.onSurface,
            iconColor = IconTint.INDIGO.color,
            selectedContainerColor = scheme.primaryContainer,
            selectedLabelColor = scheme.onPrimaryContainer,
            selectedLeadingIconColor = IconTint.GREEN.color,
            selectedTrailingIconColor = IconTint.GREEN.color
        ),
        border = border ?: if (LocalPlayerGlass.current && LocalLiquidGlass.current) {
            playerGlassSheetBorder()
        } else FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = scheme.outlineVariant.copy(alpha = 0.5f),
            selectedBorderColor = scheme.primary.copy(alpha = 0.32f)
        ),
        interactionSource = source,
        modifier = modifier
            .heightIn(min = 40.dp)
            .kanimePressScale(source, 0.96f)
    )
}
