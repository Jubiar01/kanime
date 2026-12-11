package com.kanime.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Softly fades the edge(s) of a horizontally scrolling row that still has hidden content, so
 * overflowing chips read as "scrollable" instead of looking clipped.
 *
 * Apply it *before* [horizontalScroll] in the modifier chain so the mask covers the viewport,
 * not the scrolled content. Edges only fade while there is something to scroll towards, and the
 * leading/trailing sides are swapped automatically for RTL layouts.
 */
@Composable
fun Modifier.fadingHorizontalEdges(
    scrollState: ScrollState,
    edgeWidth: Dp = 20.dp
): Modifier {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = minOf(edgeWidth.toPx(), size.width / 3f)
            if (fade <= 0f) return@drawWithContent

            val canScrollStartward = scrollState.canScrollBackward
            val canScrollEndward = scrollState.canScrollForward
            val fadeLeft = if (isRtl) canScrollEndward else canScrollStartward
            val fadeRight = if (isRtl) canScrollStartward else canScrollEndward

            if (fadeLeft) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.Black),
                        startX = 0f,
                        endX = fade
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fade, size.height),
                    blendMode = BlendMode.DstIn
                )
            }
            if (fadeRight) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startX = size.width - fade,
                        endX = size.width
                    ),
                    topLeft = Offset(size.width - fade, 0f),
                    size = Size(fade, size.height),
                    blendMode = BlendMode.DstIn
                )
            }
        }
}

/**
 * Drop-in replacement for `Modifier.horizontalScroll(rememberScrollState())` on chip rows:
 * same scrolling, plus fading edges that signal hidden chips.
 */
@Composable
fun Modifier.chipRowScroll(edgeWidth: Dp = 20.dp): Modifier {
    val scrollState = rememberScrollState()
    return this
        .fadingHorizontalEdges(scrollState, edgeWidth)
        .horizontalScroll(scrollState)
}
