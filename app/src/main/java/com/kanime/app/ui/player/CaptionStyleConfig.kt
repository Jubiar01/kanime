package com.kanime.app.ui.player

import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.util.TypedValue
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.kanime.app.R
import kotlin.math.roundToInt

enum class CaptionFont(val id: String, val label: String) {
    CRUNCHY("fira", "Anime"),
    GEIST("geist", "Geist"),
    SANS_SERIF("sans_serif", "Sans-Serif"),
    SERIF("serif", "Serif"),
    MONOSPACE("monospace", "Monospace"),
    CASUAL("casual", "Casual");

    companion object {
        fun fromId(id: String?): CaptionFont = entries.firstOrNull { it.id == id } ?: CRUNCHY
    }
}

enum class CaptionTextSize(
    val id: String,
    val label: String,
    val fractionalSize: Float,
    val previewSp: Float
) {
    SMALL("small", "Small", 0.042f, 12f),
    MEDIUM("medium", "Medium", 0.060f, 16f),
    LARGE("large", "Large", 0.068f, 18f),
    EXTRA_LARGE("xl", "XL", 0.084f, 21f);

    companion object {
        fun fromId(id: String?): CaptionTextSize = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class CaptionColor(val id: String, val label: String, val argb: Int) {
    WHITE("white", "White", 0xFFFFFFFF.toInt()),
    YELLOW("yellow", "Yellow", 0xFFFFE066.toInt()),
    CYAN("cyan", "Cyan", 0xFF70FBF7.toInt()),
    GREEN("green", "Green", 0xFF86EFAC.toInt()),
    PINK("pink", "Pink", 0xFFFFA6C9.toInt());

    companion object {
        fun fromId(id: String?): CaptionColor = entries.firstOrNull { it.id == id } ?: WHITE
    }
}

enum class CaptionEdgeStyle(val id: String, val label: String, val compatEdgeType: Int) {
    OUTLINE("outline", "Outline", CaptionStyleCompat.EDGE_TYPE_OUTLINE),
    DROP_SHADOW("shadow", "Shadow", CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW),
    RAISED("raised", "Raised", CaptionStyleCompat.EDGE_TYPE_RAISED),
    NONE("none", "None", CaptionStyleCompat.EDGE_TYPE_NONE);

    companion object {
        fun fromId(id: String?): CaptionEdgeStyle = entries.firstOrNull { it.id == id } ?: OUTLINE
    }
}

enum class CaptionBackground(val id: String, val label: String, val argb: Int) {
    NONE("none", "None", AndroidColor.TRANSPARENT),
    TRANSLUCENT("translucent", "Translucent", 0x88000000.toInt()),
    SOLID_BLACK("solid_black", "Black Box", 0xDD000000.toInt());

    companion object {
        fun fromId(id: String?): CaptionBackground = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class CaptionPosition(val id: String, val label: String, val bottomPaddingFraction: Float) {
    LOW("low", "Low", 0.065f),
    NORMAL("normal", "Normal", 0.105f),
    HIGH("high", "High", 0.165f);

    companion object {
        fun fromId(id: String?): CaptionPosition = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

internal data class CaptionViewMarginsDp(
    val horizontal: Int,
    val top: Int,
    val bottom: Int
)

internal data class ResolvedCaptionLayout(
    val margins: CaptionViewMarginsDp,
    val useFixedSpTextSize: Boolean,
    val textSizeSp: Float,
    val fractionalTextSize: Float,
    val bottomPaddingFraction: Float
)

/**
 * Resolves subtitle margins, text sizing mode, and bottom offset across PiP, inline portrait,
 * portrait fullscreen, and landscape fullscreen modes.
 */
internal fun resolveCaptionLayout(
    textSize: CaptionTextSize,
    position: CaptionPosition,
    isLandscape: Boolean,
    isInPip: Boolean = false,
    isFullscreen: Boolean = isLandscape,
    viewportWidthDp: Float = 0f,
    viewportHeightDp: Float = 0f,
    videoAspectRatio: Float = 16f / 9f,
    videoFillsHeight: Boolean = false,
    isClassic43: Boolean = false,
    areControlsVisible: Boolean = false
): ResolvedCaptionLayout {
    if (isInPip) {
        return ResolvedCaptionLayout(
            margins = CaptionViewMarginsDp(horizontal = 8, top = 6, bottom = 8),
            useFixedSpTextSize = false,
            textSizeSp = 0f,
            fractionalTextSize = textSize.fractionalSize,
            bottomPaddingFraction = position.bottomPaddingFraction
        )
    }

    if (isLandscape) {
        val safeWidthDp = viewportWidthDp.takeIf { it > 0f } ?: 844f
        val safeHeightDp = viewportHeightDp.takeIf { it > 0f } ?: 390f

        if (!isFullscreen) {
            val inlineHorizontalDp = (safeWidthDp * 0.05f).roundToInt().coerceIn(14, 32)
            val inlineBottomDp = when (position) {
                CaptionPosition.LOW -> 10
                CaptionPosition.NORMAL -> 16
                CaptionPosition.HIGH -> 26
            }
            val inlineScale = (safeHeightDp / 240f).coerceIn(0.85f, 1.15f)
            return ResolvedCaptionLayout(
                margins = CaptionViewMarginsDp(horizontal = inlineHorizontalDp, top = 8, bottom = inlineBottomDp),
                useFixedSpTextSize = false,
                textSizeSp = 0f,
                fractionalTextSize = (textSize.fractionalSize * inlineScale).coerceIn(0.042f, 0.11f),
                bottomPaddingFraction = 0f
            )
        }

        val isCompactLandscape = safeWidthDp < 680f || safeHeightDp < 370f
        val isTabletLandscape = safeHeightDp >= 600f && safeWidthDp >= 600f
        val aspectRatio = safeWidthDp / safeHeightDp.coerceAtLeast(1f)

        val horizontalDp = when {
            isTabletLandscape -> (safeWidthDp * 0.11f).roundToInt().coerceIn(48, 156)
            aspectRatio >= 1.95f -> (safeWidthDp * 0.095f).roundToInt().coerceIn(40, 112)
            isCompactLandscape -> (safeWidthDp * 0.055f).roundToInt().coerceIn(24, 48)
            else -> (safeWidthDp * 0.075f).roundToInt().coerceIn(32, 88)
        }
        val topDp = (safeHeightDp * 0.035f).roundToInt().coerceIn(10, 26)

        val baseLow = (safeHeightDp * 0.045f).roundToInt().coerceIn(16, 36)
        val baseNormal = (safeHeightDp * 0.075f).roundToInt().coerceIn(baseLow + 8, 60)
        val baseHigh = (safeHeightDp * 0.125f).roundToInt().coerceIn(baseNormal + 12, 108)

        val maxHudFloor = (safeHeightDp * 0.34f).roundToInt().coerceAtLeast(baseLow)
        val hudFloor = when {
            isTabletLandscape -> 118
            isCompactLandscape -> 92
            else -> 106
        }.coerceAtMost(maxHudFloor)

        val bottomDp = if (areControlsVisible) {
            val lowHud = maxOf(baseLow, hudFloor)
            val normalHud = maxOf(baseNormal, lowHud + 10)
            val highHud = maxOf(baseHigh, normalHud + 14)
            when (position) {
                CaptionPosition.LOW -> lowHud
                CaptionPosition.NORMAL -> normalHud
                CaptionPosition.HIGH -> highHud
            }
        } else {
            when (position) {
                CaptionPosition.LOW -> baseLow
                CaptionPosition.NORMAL -> baseNormal
                CaptionPosition.HIGH -> baseHigh
            }
        }

        // Compress growth on large tablets and gently boost on cramped multi-window panes,
        // then compensate for active top/bottom padding so captions never resize when the HUD fades.
        val heightScaleMultiplier = when {
            safeHeightDp > 450f -> ((450f + (safeHeightDp - 450f) * 0.35f) / safeHeightDp).coerceIn(0.62f, 1.0f)
            safeHeightDp < 340f -> (340f / safeHeightDp).coerceIn(1.0f, 1.12f)
            else -> 1.0f
        }
        val contentHeightDp = (safeHeightDp - topDp - bottomDp).coerceAtLeast(safeHeightDp * 0.45f)
        val paddingCompensation = safeHeightDp / contentHeightDp
        val responsiveFraction = (textSize.fractionalSize * heightScaleMultiplier * paddingCompensation)
            .coerceIn(0.036f, 0.145f)

        return ResolvedCaptionLayout(
            margins = CaptionViewMarginsDp(horizontal = horizontalDp, top = topDp, bottom = bottomDp),
            useFixedSpTextSize = false,
            textSizeSp = 0f,
            fractionalTextSize = responsiveFraction,
            bottomPaddingFraction = 0f
        )
    }

    val safeWidthDp = viewportWidthDp.takeIf { it > 0f } ?: 390f

    if (isFullscreen) {
        val safeHeightDp = viewportHeightDp.takeIf { it > 0f } ?: 844f
        val widthScale = (safeWidthDp / 390f).coerceIn(0.92f, 1.30f)
        val baseSp = when (textSize) {
            CaptionTextSize.SMALL -> 12.5f
            CaptionTextSize.MEDIUM -> 15.0f
            CaptionTextSize.LARGE -> 17.5f
            CaptionTextSize.EXTRA_LARGE -> 20.0f
        }
        val textSizeSp = baseSp * widthScale
        val horizontalDp = (safeWidthDp * 0.05f).roundToInt().coerceIn(16, 40)

        val effectiveAspect = when {
            isClassic43 -> 4f / 3f
            videoAspectRatio > 0.2f -> videoAspectRatio
            else -> 16f / 9f
        }
        val renderedVideoHeightDp = if (videoFillsHeight) {
            safeHeightDp
        } else {
            (safeWidthDp / effectiveAspect).coerceAtMost(safeHeightDp)
        }
        val bottomLetterboxDp = ((safeHeightDp - renderedVideoHeightDp) / 2f).coerceAtLeast(0f)
        val hudFloorDp = if (areControlsVisible) 182 else 40
        val belowNormalOffsetDp = (36f + textSizeSp * 0.8f).roundToInt()

        val bottomDp = when (position) {
            CaptionPosition.HIGH -> if (bottomLetterboxDp >= 48f) {
                bottomLetterboxDp.roundToInt() + 14
            } else {
                (safeHeightDp * 0.24f).roundToInt().coerceAtLeast(hudFloorDp)
            }
            CaptionPosition.NORMAL -> if (bottomLetterboxDp > 24f) {
                (bottomLetterboxDp.roundToInt() - belowNormalOffsetDp).coerceAtLeast(hudFloorDp)
            } else {
                maxOf(72, hudFloorDp)
            }
            CaptionPosition.LOW -> if (bottomLetterboxDp > 24f) {
                (bottomLetterboxDp.roundToInt() - (belowNormalOffsetDp + 56)).coerceAtLeast(hudFloorDp)
            } else {
                maxOf(36, hudFloorDp)
            }
        }

        return ResolvedCaptionLayout(
            margins = CaptionViewMarginsDp(horizontal = horizontalDp, top = 24, bottom = bottomDp),
            useFixedSpTextSize = true,
            textSizeSp = textSizeSp,
            fractionalTextSize = textSize.fractionalSize,
            bottomPaddingFraction = 0f
        )
    }

    // Inline 16:9 portrait player: fixed SP size keeps captions crisp across all screen densities
    val widthScale = (safeWidthDp / 390f).coerceIn(0.92f, 1.25f)
    val baseSp = when (textSize) {
        CaptionTextSize.SMALL -> 11.5f
        CaptionTextSize.MEDIUM -> 13.5f
        CaptionTextSize.LARGE -> 15.5f
        CaptionTextSize.EXTRA_LARGE -> 17.5f
    }
    val bottomDp = when (position) {
        CaptionPosition.LOW -> 10
        CaptionPosition.NORMAL -> 16
        CaptionPosition.HIGH -> 26
    }
    return ResolvedCaptionLayout(
        margins = CaptionViewMarginsDp(horizontal = 16, top = 8, bottom = bottomDp),
        useFixedSpTextSize = true,
        textSizeSp = baseSp * widthScale,
        fractionalTextSize = textSize.fractionalSize,
        bottomPaddingFraction = position.bottomPaddingFraction
    )
}

internal fun computeCaptionViewMarginsDp(
    position: CaptionPosition,
    isLandscape: Boolean,
    isInPip: Boolean = false,
    isFullscreen: Boolean = isLandscape,
    viewportWidthDp: Float = 0f,
    viewportHeightDp: Float = 0f,
    videoAspectRatio: Float = 16f / 9f,
    videoFillsHeight: Boolean = false,
    isClassic43: Boolean = false,
    areControlsVisible: Boolean = false
): CaptionViewMarginsDp = resolveCaptionLayout(
    textSize = CaptionTextSize.MEDIUM,
    position = position,
    isLandscape = isLandscape,
    isInPip = isInPip,
    isFullscreen = isFullscreen,
    viewportWidthDp = viewportWidthDp,
    viewportHeightDp = viewportHeightDp,
    videoAspectRatio = videoAspectRatio,
    videoFillsHeight = videoFillsHeight,
    isClassic43 = isClassic43,
    areControlsVisible = areControlsVisible
).margins

data class CaptionStyleSettings(
    val font: CaptionFont = CaptionFont.CRUNCHY,
    val textSize: CaptionTextSize = CaptionTextSize.MEDIUM,
    val textColor: CaptionColor = CaptionColor.WHITE,
    val edgeStyle: CaptionEdgeStyle = CaptionEdgeStyle.OUTLINE,
    val background: CaptionBackground = CaptionBackground.NONE,
    val position: CaptionPosition = CaptionPosition.NORMAL,
    val isBold: Boolean = true,
    val preserveEmbeddedStyles: Boolean = false
)

@UnstableApi
fun applyCaptionStyle(
    context: Context,
    subtitleView: SubtitleView?,
    style: CaptionStyleSettings,
    isLandscape: Boolean = false,
    isInPip: Boolean = false,
    isFullscreen: Boolean = isLandscape,
    viewportWidthDp: Float = 0f,
    viewportHeightDp: Float = 0f,
    videoAspectRatio: Float = 16f / 9f,
    videoFillsHeight: Boolean = false,
    isClassic43: Boolean = false,
    areControlsVisible: Boolean = false
) {
    subtitleView ?: return
    val typefaceStyle = if (style.isBold) Typeface.BOLD else Typeface.NORMAL
    val typeface = when (style.font) {
        CaptionFont.CRUNCHY -> {
            val fontRes = if (style.isBold) R.font.fira_sans_bold else R.font.fira_sans_medium
            ResourcesCompat.getFont(context, fontRes) ?: Typeface.create(Typeface.SANS_SERIF, typefaceStyle)
        }
        CaptionFont.GEIST -> {
            val fontRes = if (style.isBold) R.font.geist_bold else R.font.geist_medium
            ResourcesCompat.getFont(context, fontRes) ?: Typeface.create(Typeface.SANS_SERIF, typefaceStyle)
        }
        CaptionFont.SANS_SERIF -> Typeface.create(Typeface.SANS_SERIF, typefaceStyle)
        CaptionFont.SERIF -> Typeface.create(Typeface.SERIF, typefaceStyle)
        CaptionFont.MONOSPACE -> Typeface.create(Typeface.MONOSPACE, typefaceStyle)
        CaptionFont.CASUAL -> Typeface.create("casual", typefaceStyle)
    }

    val compatStyle = CaptionStyleCompat(
        style.textColor.argb,
        style.background.argb,
        AndroidColor.TRANSPARENT,
        style.edgeStyle.compatEdgeType,
        AndroidColor.BLACK,
        typeface
    )
    val density = context.resources.displayMetrics.density
    val resolved = resolveCaptionLayout(
        textSize = style.textSize,
        position = style.position,
        isLandscape = isLandscape,
        isInPip = isInPip,
        isFullscreen = isFullscreen,
        viewportWidthDp = viewportWidthDp,
        viewportHeightDp = viewportHeightDp,
        videoAspectRatio = videoAspectRatio,
        videoFillsHeight = videoFillsHeight,
        isClassic43 = isClassic43,
        areControlsVisible = areControlsVisible
    )
    val hPadPx = (resolved.margins.horizontal * density).toInt()
    val topPadPx = (resolved.margins.top * density).toInt()
    val bottomPadPx = (resolved.margins.bottom * density).toInt()

    subtitleView.setApplyEmbeddedStyles(style.preserveEmbeddedStyles)
    subtitleView.setApplyEmbeddedFontSizes(style.preserveEmbeddedStyles)
    subtitleView.setStyle(compatStyle)
    if (resolved.useFixedSpTextSize) {
        subtitleView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, resolved.textSizeSp)
    } else {
        subtitleView.setFractionalTextSize(resolved.fractionalTextSize)
    }
    subtitleView.setBottomPaddingFraction(resolved.bottomPaddingFraction)
    subtitleView.setPadding(hPadPx, topPadPx, hPadPx, bottomPadPx)

    // The thick outline is drawn by our own view; boxed or embedded styles stay with Media3.
    val useOutlined = style.edgeStyle == CaptionEdgeStyle.OUTLINE &&
        style.background == CaptionBackground.NONE &&
        !style.preserveEmbeddedStyles
    var outlined = subtitleView.outlinedCaptionView()
    if (useOutlined) {
        if (outlined == null) {
            outlined = OutlinedCaptionView(context)
            subtitleView.addView(outlined)
        }
        val sizePx = if (resolved.useFixedSpTextSize) {
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP,
                resolved.textSizeSp,
                context.resources.displayMetrics
            )
        } else 0f
        outlined.configure(
            style.textColor.argb,
            typeface,
            sizePx,
            resolved.fractionalTextSize,
            resolved.bottomPaddingFraction
        )
        subtitleView.showStockOutput(false)
    } else {
        if (outlined != null) subtitleView.removeView(outlined)
        subtitleView.showStockOutput(true)
    }
}
