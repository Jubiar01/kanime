package com.kanime.app.ui.components

import androidx.compose.foundation.BorderStroke
import com.kanime.app.ui.theme.LocalClassicTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.ui.semantics.semantics
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalWindowSizeClass
import com.kanime.app.ui.theme.LocalChristmasTheme
import com.kanime.app.ui.theme.ChristmasSeekGradientEnd
import com.kanime.app.ui.theme.ChristmasSeekGradientStart
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.LocalLiquidGlass
import com.kanime.app.ui.theme.liquidSelection
import com.kanime.app.ui.theme.glassBorder
import com.kanime.app.ui.theme.glassSheen
import com.kanime.app.ui.theme.glassTint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.selection.selectable
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.ui.theme.christmasCardFrame
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeMotion
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalLowPowerDevice
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.PillShape

enum class KanimeButtonStyle {
    Primary,
    Tonal,
    Outlined
}

@Composable
fun KanimeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    style: KanimeButtonStyle = KanimeButtonStyle.Tonal,
    enabled: Boolean = true
) {
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    !enabled -> LocalContentColor.current
                    style == KanimeButtonStyle.Primary -> IconTint.onPrimary
                    else -> IconTint.TEAL.color
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    when (style) {
        KanimeButtonStyle.Primary -> KanimeFilledButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            content = content
        )

        KanimeButtonStyle.Tonal -> KanimeTonalButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            content = content
        )

        KanimeButtonStyle.Outlined -> KanimeOutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            content = content
        )
    }
}

@Composable
fun KanimeMediaIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconTint: IconTint = IconTint.GREEN
) {
    val colors = if (selected) {
        IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = iconTint.color
        )
    } else {
        IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
            contentColor = iconTint.color
        )
    }

    KanimeTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        modifier = modifier.size(size)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun KanimeFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    iconTint: IconTint = IconTint.TEAL
) {
    KanimeChoiceChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = if (leadingIcon != null) {
            {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = iconTint.color,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else null,
        modifier = modifier
    )
}

@Composable
internal fun KanimeBrandIcon(modifier: Modifier) {
    val ocean = colorResource(R.color.kanime_ocean)
    val midnight = colorResource(R.color.kanime_midnight)
    val indigo = colorResource(R.color.kanime_indigo)
    val background = remember(ocean, midnight, indigo) {
        Brush.linearGradient(listOf(ocean, midnight, indigo))
    }
    Image(
        painter = painterResource(R.drawable.kanime_glass),
        contentDescription = stringResource(R.string.app_name),
        modifier = modifier.background(background, RoundedCornerShape(26))
    )
}

@Composable
fun KanimeTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = title,
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background.glassTint(floating = true),
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
    )
}

data class KanimeNavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val isBadgeError: Boolean = false,
    val iconTint: IconTint = IconTint.GREEN
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KanimeNavigationBar(
    items: List<KanimeNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current || LocalLowPowerDevice.current
    val haptics = LocalHapticFeedback.current
    fun select(item: KanimeNavItem) {
        if (item.id != selectedId) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelect(item.id)
    }

    val classic = LocalClassicTheme.current
    val christmas = LocalChristmasTheme.current
    // Classic and Christmas share the floating pill dock whose active tab grows to show its label.
    val solidDock = classic || christmas
    val scheme = MaterialTheme.colorScheme
    if (!solidDock && !LocalGlassTheme.current) {
        val showLabels = LocalWindowSizeClass.current.screenWidthDp >=
            items.size * 68 * LocalDensity.current.fontScale
        ShortNavigationBar(
            modifier = modifier,
            containerColor = scheme.surfaceContainer
        ) {
            items.forEach { item ->
                val selected = item.id == selectedId
                ShortNavigationBarItem(
                    selected = selected,
                    onClick = { select(item) },
                    modifier = Modifier.semantics { contentDescription = item.label },
                    icon = { NavBarIcon(item, selected, LocalContentColor.current) },
                    label = if (showLabels) {
                        {
                            Text(
                                text = item.label,
                                style = if (selected) MaterialTheme.typography.labelSmallEmphasized
                                    else MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                        }
                    } else null,
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIndicatorColor = scheme.primary,
                        selectedIconColor = scheme.onPrimary,
                        selectedTextColorTopIconPosition = scheme.primary
                    )
                )
            }
        }
        return
    }

    val light = scheme.background.luminance() > 0.5f
    val container = when {
        !solidDock -> scheme.surface.glassTint(floating = true)
        christmas -> (if (light) scheme.surfaceContainerLowest else scheme.surfaceContainerHigh).copy(alpha = 0.96f)
        light -> scheme.surfaceContainerLowest.copy(alpha = 0.94f)
        else -> scheme.surfaceContainerHigh.copy(alpha = 0.94f)
    }
    val lowPower = LocalLowPowerDevice.current
    // Holly red melting into candle gold, matching the Christmas seek bar. Built once per theme flip.
    val festiveRim = remember(christmas, light) {
        if (christmas) BorderStroke(
            1.dp,
            Brush.horizontalGradient(
                listOf(
                    ChristmasSeekGradientStart.copy(alpha = if (light) 0.55f else 0.7f),
                    ChristmasSeekGradientEnd.copy(alpha = if (light) 0.75f else 0.85f)
                )
            )
        ) else null
    }
    val liquid = LocalLiquidGlass.current
    val showLabel = items.size < 5 || (
        LocalWindowSizeClass.current.screenWidthDp >= (if (liquid) 380 else 360) &&
            LocalDensity.current.fontScale <= (if (liquid) 1.05f else 1.2f)
    )
    val gap = 4.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(start = KanimeSpacing.md, end = KanimeSpacing.md, top = 4.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = PillShape,
            color = container,
            // Shadows are the costly part of the dock on weak GPUs, so shrink them there.
            shadowElevation = if (solidDock) (if (lowPower) 4.dp else 12.dp) else 0.dp,
            tonalElevation = if (!solidDock) 0.dp else if (light) 2.dp else 4.dp,
            border = when {
                festiveRim != null -> festiveRim
                classic -> BorderStroke(
                    0.8.dp, scheme.outlineVariant.copy(alpha = if (light) 0.42f else 0.28f)
                )
                else -> glassBorder()
            },
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .glassSheen(PillShape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
                    .liquidSelection(items.indexOfFirst { it.id == selectedId }, items.size, gap),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val isSelected = item.id == selectedId
                    KanimeNavBarItem(
                        item = item,
                        isSelected = isSelected,
                        showLabel = showLabel,
                        reducedMotion = reducedMotion,
                        onClick = { select(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.KanimeNavBarItem(
    item: KanimeNavItem,
    isSelected: Boolean,
    showLabel: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (LocalLiquidGlass.current) {
        // Only the shared highlight animates, even when switching several tabs in a row.
        val colors = MaterialTheme.colorScheme
        val tint = if (isSelected) colors.onSurface else colors.onSurfaceVariant
        Column(
            modifier = modifier
                .weight(1f)
                .heightIn(min = KanimeSpacing.minTouchTarget)
                .selectable(
                    selected = isSelected,
                    interactionSource = null,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick
                )
                .clearAndSetSemantics { contentDescription = item.label },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NavBarIcon(item, isSelected, tint)
            if (showLabel) {
                Text(
                    text = item.label,
                    color = tint,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        return
    }

    val weight by animateFloatAsState(
        targetValue = if (isSelected && showLabel) 2.4f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "NavItemWeight"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        animationSpec = if (reducedMotion) snap() else tween(KanimeMotion.Short4),
        label = "NavIndicatorBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (reducedMotion) snap() else tween(KanimeMotion.Short3),
        label = "NavContentColor"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.93f else 1f,
        animationSpec = KanimeMotion.pressSpring(),
        label = "NavPressScale"
    )

    val labelEnter = if (reducedMotion) {
        EnterTransition.None
    } else {
        expandHorizontally(
            animationSpec = tween(KanimeMotion.Medium2, easing = KanimeMotion.Emphasized),
            expandFrom = Alignment.Start
        ) + fadeIn(tween(KanimeMotion.Short4, delayMillis = 60))
    }
    val labelExit = if (reducedMotion) {
        ExitTransition.None
    } else {
        shrinkHorizontally(
            animationSpec = tween(KanimeMotion.Short4, easing = KanimeMotion.Emphasized),
            shrinkTowards = Alignment.Start
        ) + fadeOut(tween(KanimeMotion.Short3))
    }

    Box(
        modifier = modifier
            .weight(weight)
            .heightIn(min = KanimeSpacing.minTouchTarget)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(PillShape)
            .background(indicatorColor)
            .selectable(
                selected = isSelected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .clearAndSetSemantics { contentDescription = item.label },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            NavBarIcon(item, isSelected, item.iconTint.color)
            AnimatedVisibility(
                visible = isSelected && showLabel,
                enter = labelEnter,
                exit = labelExit
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun NavBarIcon(item: KanimeNavItem, isSelected: Boolean, tint: Color) {
    BadgedBox(
        badge = {
            if (item.badgeCount > 0) {
                Badge(
                    containerColor = if (item.isBadgeError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (item.isBadgeError) {
                        MaterialTheme.colorScheme.onError
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                ) {
                    Text(
                        text = if (item.badgeCount > 99) "99+" else "${item.badgeCount}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    ) {
        Icon(
            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun KanimeNavigationRail(
    items: List<KanimeNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null
) {
    val useIconTints = LocalClassicTheme.current || (LocalGlassTheme.current && !LocalLiquidGlass.current)
    Row(modifier = modifier.fillMaxHeight()) {
        NavigationRail(
            modifier = Modifier.glassSheen(RectangleShape),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.glassTint(),
            header = header
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items.forEach { item ->
                    val isSelected = item.id == selectedId
                    NavigationRailItem(
                        selected = isSelected,
                        onClick = { onSelect(item.id) },
                        alwaysShowLabel = true,
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (item.badgeCount > 0) {
                                        Badge(
                                            containerColor = if (item.isBadgeError) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            contentColor = if (item.isBadgeError) {
                                                MaterialTheme.colorScheme.onError
                                            } else {
                                                MaterialTheme.colorScheme.onPrimary
                                            }
                                        ) {
                                            Text(
                                                text = if (item.badgeCount > 99) "99+" else "${item.badgeCount}",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            }
                        },
                        label = {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = if (useIconTints) item.iconTint.color else MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = if (useIconTints) item.iconTint.color else MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
            if (footer != null) {
                Box(modifier = Modifier.padding(bottom = KanimeSpacing.md)) {
                    footer()
                }
            }
        }
        VerticalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanimeBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!visible) return
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.glassTint(floating = true),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
        sheetMaxWidth = 680.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(PillShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f))
            )
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding()
                .imePadding(),
            content = content
        )
    }
}

/**
 * Consistent modal sheet header with a tonal icon badge, title/subtitle, optional action slot,
 * and an accessible dismiss button.
 */
@Composable
fun KanimeBottomSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onCloseClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = IconTint.TEAL.color,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailingAction != null) {
            trailingAction()
        }

        if (onCloseClick != null) {
            Surface(
                onClick = onCloseClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = IconTint.CORAL.color,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Draw-phase shimmer state shared across skeletons to avoid per-item infinite transitions.
 */
@Composable
fun rememberSharedShimmerPhase(): State<Float> {
    if (LocalReducedMotion.current || LocalLowPowerDevice.current) {
        return remember {
            object : State<Float> {
                override val value: Float = 0f
            }
        }
    }
    val transition = rememberInfiniteTransition(label = "KanimeSharedShimmer")
    return transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ShimmerPhase"
    )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    phaseState: State<Float>? = null
) {
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    if (LocalReducedMotion.current || LocalLowPowerDevice.current) {
        Box(
            modifier = modifier
                .clip(shape)
                .drawBehind {
                    drawRect(color = base)
                }
        )
        return
    }
    val activePhase = phaseState ?: rememberSharedShimmerPhase()
    val shimmerColors = remember(base, highlight) { listOf(base, highlight, base) }

    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                val p = activePhase.value
                val startX = size.width * p
                val span = (size.width * 0.7f).coerceAtLeast(120f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = shimmerColors,
                        start = Offset(startX, 0f),
                        end = Offset(startX + span, size.height * 0.6f)
                    )
                )
            }
    )
}

@Composable
fun AnimeCardSkeleton(
    modifier: Modifier = Modifier,
    phaseState: State<Float>? = null
) {
    val shared = phaseState ?: rememberSharedShimmerPhase()
    val posterShape = KanimeCardDefaults.shape()
    Column(modifier = modifier) {
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .christmasCardFrame(posterShape),
            shape = posterShape,
            phaseState = shared
        )
        Spacer(modifier = Modifier.height(KanimeSpacing.sm))
        ShimmerBox(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .fillMaxWidth(0.84f)
                .height(14.dp),
            shape = PillShape,
            phaseState = shared
        )
        Spacer(modifier = Modifier.height(6.dp))
        ShimmerBox(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .fillMaxWidth(0.56f)
                .height(14.dp),
            shape = PillShape,
            phaseState = shared
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
fun HeroBannerSkeleton(modifier: Modifier = Modifier, statusBarInset: Dp = 0.dp) {
    val windowSize = LocalWindowSizeClass.current
    val immersive = heroBannerIsImmersive(windowSize, LocalChristmasTheme.current)
    val shape = heroBannerShape(immersive)
    ShimmerBox(
        modifier = modifier
            .fillMaxWidth()
            .height(heroBannerHeight(windowSize) + if (immersive) statusBarInset else 0.dp)
            .christmasCardFrame(shape),
        shape = shape
    )
}

/**
 * Minimalist empty or error state with a single clear action.
 */
@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = KanimeSpacing.xl, vertical = KanimeSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(60.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = IconTint.BLUE.color,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(KanimeSpacing.lg))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(modifier = Modifier.height(KanimeSpacing.lg))
            KanimeButton(
                text = actionLabel,
                onClick = onAction,
                style = KanimeButtonStyle.Primary
            )
        }
    }
}

@Composable
fun KanimeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    steps: Int = 0
) {
    val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val sliderState = remember(valueRange, steps) {
        SliderState(
            value = clamped,
            steps = steps,
            trackRange = valueRange
        )
    }
    SideEffect {
        if (!isDragged && kotlin.math.abs(sliderState.value - clamped) > 0.0005f) {
            sliderState.value = clamped
        }
    }
    Slider(
        state = sliderState,
        onValueChange = { next ->
            sliderState.value = next
            onValueChange(next)
        },
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interactionSource
    )
}

@Preview(name = "Components Light Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "Components Dark Phone", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Composable
private fun KanimeComponentsPreview() {
    val navItems = listOf(
        KanimeNavItem("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
        KanimeNavItem("explore", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
        KanimeNavItem("library", "Library", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder, badgeCount = 4),
        KanimeNavItem("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
    )
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KanimeTopAppBar(
                        title = {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KanimeFilterChip(label = "All", selected = true, onClick = {})
                        KanimeFilterChip(label = "Airing", selected = false, onClick = {})
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KanimeButton(text = "Play", icon = Icons.Default.PlayArrow, style = KanimeButtonStyle.Primary, onClick = {})
                        KanimeButton(text = "Save", style = KanimeButtonStyle.Tonal, onClick = {})
                    }
                }
                KanimeNavigationBar(items = navItems, selectedId = "home", onSelect = {})
            }
        }
    }
}
