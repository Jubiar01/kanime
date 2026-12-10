package com.kanime.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kanime.app.R

internal enum class ChristmasCardStyle { Panel, Poster, Hero }

/** Adds static trim inside the card's bounds. The snow follows its actual corner radii. */
@Composable
internal fun Modifier.christmasCardFrame(
    shape: Shape,
    style: ChristmasCardStyle = ChristmasCardStyle.Panel
): Modifier {
    if (!LocalChristmasTheme.current) return this

    val illustrated = style != ChristmasCardStyle.Panel
    val hat = if (illustrated) painterResource(R.drawable.christmas_hat) else null
    val parcels = if (illustrated) painterResource(R.drawable.christmas_parcels) else null
    val tree = if (style == ChristmasCardStyle.Hero) painterResource(R.drawable.christmas_fir) else null
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        if (outline !is Outline.Rounded || size.minDimension <= 0f) {
            return@drawWithCache onDrawWithContent { drawContent() }
        }
        val width = size.width
        val left = outline.roundRect.topLeftCornerRadius
        val right = outline.roundRect.topRightCornerRadius
        val depth = when (style) {
            ChristmasCardStyle.Panel -> 2.5.dp
            ChristmasCardStyle.Poster -> 4.5.dp
            ChristmasCardStyle.Hero -> 7.dp
        }.toPx().coerceAtMost(size.height * 0.08f)
        val snow = Path().apply {
            // Trace the two quarter ellipses, then return along the uneven lip of the snow.
            moveTo(0f, left.y)
            cubicTo(0f, left.y * 0.448f, left.x * 0.448f, 0f, left.x, 0f)
            lineTo(width - right.x, 0f)
            cubicTo(width - right.x * 0.448f, 0f, width, right.y * 0.448f, width, right.y)
            cubicTo(width - right.x * 0.32f, depth, width * 0.94f, depth * 1.4f, width * 0.88f, depth)
            cubicTo(width * 0.79f, depth * 0.3f, width * 0.76f, depth * 1.5f, width * 0.68f, depth * 0.8f)
            cubicTo(width * 0.57f, 0f, width * 0.48f, depth * 1.3f, width * 0.39f, depth * 0.68f)
            cubicTo(width * 0.29f, depth * 0.2f, width * 0.22f, depth * 1.55f, width * 0.15f, depth)
            cubicTo(left.x, depth * 0.8f, left.x * 0.25f, depth, 0f, left.y)
            close()
        }
        val snowColor = Brush.verticalGradient(
            listOf(Color.White, Color(0xFFFFF8EE), Color(0xFFD5CCD4)),
            endY = depth * 1.4f
        )
        val trim = Brush.linearGradient(
            listOf(Color(0xFFF4CD8B), Color(0xFFC48248), Color(0xFFFFE3A7))
        )
        val rim = Stroke(if (illustrated) 1.5.dp.toPx() else 1.dp.toPx())
        val hero = style == ChristmasCardStyle.Hero
        val hatWidth = minOf((if (hero) 54.dp else 31.dp).toPx(), width * 0.27f, size.height * 0.26f)
        val hatSize = Size(hatWidth, hatWidth * (40f / 48f))
        val giftWidth = hatWidth * 0.80f
        val giftSize = Size(giftWidth, giftWidth * (40f / 44f))
        val inset = minOf(4.dp.toPx(), width * 0.035f)
        val hatOnLeft = hero == (layoutDirection == LayoutDirection.Ltr)
        val hatX = if (hatOnLeft) inset else width - hatWidth - inset
        val giftX = if (hatOnLeft) width - giftWidth - inset else inset
        val giftY = size.height - giftSize.height - inset
        val treeSize = Size(hatWidth, hatWidth * (76f / 48f))
        val treeX = if (hatOnLeft) width - treeSize.width else 0f

        onDrawWithContent {
            drawContent()
            drawOutline(outline, trim, style = rim, alpha = if (illustrated) 0.96f else 0.58f)
            drawPath(snow, snowColor)
            if (hat != null && parcels != null) {
                translate(hatX, inset) { with(hat) { draw(hatSize) } }
                if (tree != null) {
                    translate(treeX, giftY - treeSize.height * 0.77f) { with(tree) { draw(treeSize) } }
                }
                translate(giftX, giftY) { with(parcels) { draw(giftSize) } }
            }
        }
    }
}
