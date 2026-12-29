package com.kanime.app.ui.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import kotlin.math.ceil
import kotlin.math.min

/** Stroke width relative to the text size; about half of it shows outside each glyph. */
internal const val CAPTION_STROKE_RATIO = 0.17f

/**
 * Streaming-style captions: a thick black outline plus a soft drop shadow, which Media3's
 * SubtitleView cannot draw. Lives inside the SubtitleView so it shares its padding and visibility.
 */
@UnstableApi
internal class OutlinedCaptionView(context: Context) : View(context) {
    private var cues: List<Cue> = emptyList()
    private var textColor = Color.WHITE
    private var typeface: Typeface = Typeface.DEFAULT_BOLD
    private var fixedTextSizePx = 0f
    private var fraction = 0.06f
    private var bottomFraction = 0f
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    fun configure(color: Int, face: Typeface, sizePx: Float, sizeFraction: Float, bottomPadding: Float) {
        textColor = color
        typeface = face
        fixedTextSizePx = sizePx
        fraction = sizeFraction
        bottomFraction = bottomPadding
        invalidate()
    }

    fun setCues(value: List<Cue>) {
        cues = value
        // Image subtitles (PGS, VobSub) keep the stock renderer.
        val imageCues = value.any { it.bitmap != null }
        visibility = if (imageCues) INVISIBLE else VISIBLE
        (parent as? SubtitleView)?.showStockOutput(imageCues)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val textSize = if (fixedTextSizePx > 0f) fixedTextSizePx else height * fraction
        paint.textSize = textSize
        paint.typeface = typeface

        // Default-positioned cues stack upwards from the bottom.
        var floor = height * (1f - bottomFraction) - textSize * 0.15f
        for (cue in cues.asReversed()) {
            val text = cue.text?.let(::cleaned) ?: continue
            if (text.isBlank()) continue

            val maxWidth = (width * if (cue.size != Cue.DIMEN_UNSET) min(cue.size, 1f) else 0.94f)
                .toInt().coerceAtLeast(1)
            val natural = ceil(Layout.getDesiredWidth(text, paint)).toInt()
            val layoutWidth = natural.coerceIn(1, maxWidth)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.02f)
                .setIncludePad(false)
                .build()

            val anchorX = if (cue.position != Cue.DIMEN_UNSET) cue.position * width else width / 2f
            val left = when (cue.positionAnchor) {
                Cue.ANCHOR_TYPE_START -> anchorX
                Cue.ANCHOR_TYPE_END -> anchorX - layoutWidth
                else -> anchorX - layoutWidth / 2f
            }.coerceIn(0f, (width - layoutWidth).coerceAtLeast(0).toFloat())

            // Signs and notes carry an explicit line; dialogue does not.
            val placedTop: Float? = when {
                cue.line == Cue.DIMEN_UNSET -> null
                cue.lineType == Cue.LINE_TYPE_NUMBER ->
                    if (cue.line >= 0f) cue.line * layout.getLineBottom(0) else null
                else -> {
                    val y = cue.line * height
                    when (cue.lineAnchor) {
                        Cue.ANCHOR_TYPE_END -> y - layout.height
                        Cue.ANCHOR_TYPE_MIDDLE -> y - layout.height / 2f
                        else -> y
                    }
                }
            }
            val top = (placedTop ?: (floor - layout.height).also { floor = it })
                .coerceIn(0f, (height - layout.height).coerceAtLeast(0).toFloat())

            canvas.save()
            canvas.translate(left, top)
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeWidth = textSize * CAPTION_STROKE_RATIO
            paint.color = Color.BLACK
            paint.setShadowLayer(textSize * 0.08f, 0f, textSize * 0.07f, 0xB3000000.toInt())
            layout.draw(canvas)
            paint.style = Paint.Style.FILL
            paint.color = textColor
            paint.clearShadowLayer()
            layout.draw(canvas)
            canvas.restore()
        }
    }

    /** Keeps italics and bold, drops embedded colours and sizes that would fight the style. */
    private fun cleaned(source: CharSequence): CharSequence =
        SpannableStringBuilder(source).also { out ->
            listOf(
                ForegroundColorSpan::class.java,
                BackgroundColorSpan::class.java,
                AbsoluteSizeSpan::class.java,
                RelativeSizeSpan::class.java
            ).forEach { type -> out.getSpans(0, out.length, type).forEach(out::removeSpan) }
        }
}

@UnstableApi
internal fun SubtitleView.outlinedCaptionView(): OutlinedCaptionView? =
    (0 until childCount).firstNotNullOfOrNull { getChildAt(it) as? OutlinedCaptionView }

@UnstableApi
internal fun SubtitleView.showStockOutput(show: Boolean) {
    for (i in 0 until childCount) {
        val child = getChildAt(i)
        if (child !is OutlinedCaptionView) child.visibility = if (show) View.VISIBLE else View.INVISIBLE
    }
}
