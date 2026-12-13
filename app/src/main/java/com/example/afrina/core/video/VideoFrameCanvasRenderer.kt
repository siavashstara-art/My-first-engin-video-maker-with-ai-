package com.example.afrina.core.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlin.math.roundToInt

/**
 * Renders single video frames onto a reusable ARGB_8888 Bitmap with:
 * - Warm studio gradient + dimmed cover backdrop for mismatched aspect ratios
 * - Aspect-preserving Ken Burns pan & zoom
 * - Cross-fade and slide transitions
 * - Positioned & styled Persian RTL / English LTR captions (using bundled Vazirmatn when available)
 */
class VideoFrameCanvasRenderer(
    private val targetWidth: Int,
    private val targetHeight: Int,
    context: Context? = null,
) {
    val frameBitmap: Bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(frameBitmap)

    private val customTypeface: Typeface? = context?.let { ctx ->
        runCatching { ResourcesCompat.getFont(ctx, R.font.vazirmatn) }.getOrNull()
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, targetWidth.toFloat(), targetHeight.toFloat(),
            intArrayOf(0xFF1A1613.toInt(), 0xFF28211C.toInt(), 0xFF1A1613.toInt()),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    private val backdropImagePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        alpha = 68
    }
    private val foregroundPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        isSubpixelText = true
    }

    private val tempRect = RectF()
    private val pillRect = RectF()

    fun drawFrame(
        currentBitmap: Bitmap,
        nextBitmap: Bitmap?,
        sampleState: FrameSampleState,
        transitionType: VideoTransitionType,
        kenBurnsEnabled: Boolean,
        captions: List<ResolvedCaptionDraw>,
    ) {
        canvas.drawRect(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat(), bgPaint)

        val t = sampleState.transitionProgress
        when {
            nextBitmap == null || t <= 0f || transitionType == VideoTransitionType.CUT -> {
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    alpha = 255,
                    translateX = 0f,
                )
            }

            transitionType == VideoTransitionType.CROSS_FADE -> {
                val curAlpha = ((1f - t) * 255f).roundToInt().coerceIn(0, 255)
                val nextAlpha = (t * 255f).roundToInt().coerceIn(0, 255)
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    alpha = curAlpha,
                    translateX = 0f,
                )
                drawSlide(
                    bitmap = nextBitmap,
                    slideIndex = sampleState.nextSlideIndex ?: (sampleState.slideIndex + 1),
                    slideProgress = 0f,
                    kenBurnsEnabled = kenBurnsEnabled,
                    alpha = nextAlpha,
                    translateX = 0f,
                )
            }

            transitionType == VideoTransitionType.SLIDE_LEFT -> {
                val smooth = t * t * (3f - 2f * t)
                val shift = targetWidth.toFloat() * smooth
                drawSlide(
                    bitmap = currentBitmap,
                    slideIndex = sampleState.slideIndex,
                    slideProgress = sampleState.slideProgress,
                    kenBurnsEnabled = kenBurnsEnabled,
                    alpha = 255,
                    translateX = -shift,
                )
                drawSlide(
                    bitmap = nextBitmap,
                    slideIndex = sampleState.nextSlideIndex ?: (sampleState.slideIndex + 1),
                    slideProgress = 0f,
                    kenBurnsEnabled = kenBurnsEnabled,
                    alpha = 255,
                    translateX = targetWidth.toFloat() - shift,
                )
            }
        }

        captions.forEach { caption ->
            drawCaption(caption.text, caption.style)
        }
    }

    private fun drawSlide(
        bitmap: Bitmap,
        slideIndex: Int,
        slideProgress: Float,
        kenBurnsEnabled: Boolean,
        alpha: Int,
        translateX: Float,
    ) {
        if (alpha <= 0) return

        canvas.save()
        if (translateX != 0f) {
            canvas.translate(translateX, 0f)
        }
        canvas.clipRect(0f, 0f, targetWidth.toFloat(), targetHeight.toFloat())

        val backdrop = FrameRenderMath.computeCoverBackdropRect(
            srcWidth = bitmap.width,
            srcHeight = bitmap.height,
            dstWidth = targetWidth,
            dstHeight = targetHeight,
        )
        backdropImagePaint.alpha = ((alpha / 255f) * 68f).roundToInt().coerceIn(0, 255)
        tempRect.set(backdrop.left, backdrop.top, backdrop.right, backdrop.bottom)
        canvas.drawBitmap(bitmap, null, tempRect, backdropImagePaint)

        val fg = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = bitmap.width,
            srcHeight = bitmap.height,
            dstWidth = targetWidth,
            dstHeight = targetHeight,
            slideIndex = slideIndex,
            slideProgress = slideProgress,
            kenBurnsEnabled = kenBurnsEnabled,
        )
        foregroundPaint.alpha = alpha
        tempRect.set(fg.left, fg.top, fg.right, fg.bottom)
        canvas.drawBitmap(bitmap, null, tempRect, foregroundPaint)

        canvas.restore()
    }

    private fun drawCaption(text: String, style: SubtitleStyle) {
        if (text.isBlank()) return
        val horizontalMargin = targetWidth * 0.08f
        val maxTextWidth = (targetWidth - horizontalMargin * 2f).roundToInt().coerceAtLeast(120)

        val densityFactor = (targetHeight.coerceAtMost(targetWidth) / 720f).coerceAtLeast(1f)
        val scaledTextSize = style.fontSizeSp.coerceIn(14f, 54f) * densityFactor * 1.45f

        textPaint.color = style.textColorArgb
        textPaint.textSize = scaledTextSize
        val baseTypeface = customTypeface ?: Typeface.SANS_SERIF
        textPaint.typeface = Typeface.create(
            baseTypeface,
            if (style.bold) Typeface.BOLD else Typeface.NORMAL,
        )
        textPaint.setShadowLayer(4f, 0f, 2f, 0xAA000000.toInt())

        val isRtl = when (style.alignment) {
            SubtitleTextAlignment.RTL -> true
            SubtitleTextAlignment.LTR -> false
            SubtitleTextAlignment.CENTER -> FrameRenderMath.containsRtlCharacters(text)
            SubtitleTextAlignment.AUTO_BIDI -> FrameRenderMath.containsRtlCharacters(text)
        }

        val layoutAlignment = when (style.alignment) {
            SubtitleTextAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
            SubtitleTextAlignment.RTL -> Layout.Alignment.ALIGN_NORMAL
            SubtitleTextAlignment.LTR -> Layout.Alignment.ALIGN_NORMAL
            SubtitleTextAlignment.AUTO_BIDI -> Layout.Alignment.ALIGN_CENTER
        }
        val textDir = if (isRtl) {
            TextDirectionHeuristics.FIRSTSTRONG_RTL
        } else {
            TextDirectionHeuristics.FIRSTSTRONG_LTR
        }

        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, textPaint, maxTextWidth)
            .setAlignment(layoutAlignment)
            .setTextDirection(textDir)
            .setIncludePad(false)
            .setLineSpacing(6f, 1.08f)
            .build()

        var contentMaxLineW = 0f
        for (i in 0 until layout.lineCount) {
            contentMaxLineW = maxOf(contentMaxLineW, layout.getLineWidth(i))
        }
        val padX = 28f
        val padY = 18f
        val boxW = (contentMaxLineW + padX * 2f).coerceAtMost(maxTextWidth + padX * 2f)
        val boxH = layout.height + padY * 2f

        val topY = when (style.position) {
            SubtitlePosition.TOP -> targetHeight * 0.08f
            SubtitlePosition.CENTER -> (targetHeight - boxH) * 0.5f
            SubtitlePosition.BOTTOM -> targetHeight - boxH - (targetHeight * 0.08f)
        }

        val pillLeft = (targetWidth - boxW) * 0.5f
        pillRect.set(pillLeft, topY, pillLeft + boxW, topY + boxH)

        scrimPaint.color = style.backgroundColorArgb
        if (style.roundedPill) {
            canvas.drawRoundRect(pillRect, 22f, 22f, scrimPaint)
        } else {
            canvas.drawRect(pillRect, scrimPaint)
        }

        canvas.save()
        val textStartX = when (layoutAlignment) {
            Layout.Alignment.ALIGN_CENTER -> (targetWidth - maxTextWidth) * 0.5f
            else -> if (isRtl) pillRect.right - padX - maxTextWidth else pillRect.left + padX
        }
        canvas.translate(textStartX, topY + padY)
        layout.draw(canvas)
        canvas.restore()
    }

    fun release() {
        frameBitmap.recycle()
    }
}
