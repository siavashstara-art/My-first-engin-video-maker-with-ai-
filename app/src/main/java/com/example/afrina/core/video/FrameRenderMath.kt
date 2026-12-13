package com.example.afrina.core.video

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

data class FrameSampleState(
    val slideIndex: Int,
    val slideProgress: Float,
    val nextSlideIndex: Int?,
    val transitionProgress: Float,
)

data class ResolvedCaptionDraw(
    val text: String,
    val style: SubtitleStyle,
)

object FrameRenderMath {

    fun computeEffectiveTransitionMs(
        imageCount: Int,
        perImageDurationMs: Long,
        requestedTransitionMs: Long,
        transitionType: VideoTransitionType,
    ): Long {
        if (imageCount <= 1 || transitionType == VideoTransitionType.CUT || requestedTransitionMs <= 0L) {
            return 0L
        }
        val maxAllowed = (perImageDurationMs * 2L) / 5L
        return min(requestedTransitionMs, maxAllowed).coerceAtLeast(0L)
    }

    fun computeTotalDurationMs(
        imageCount: Int,
        perImageDurationMs: Long,
    ): Long {
        if (imageCount <= 0 || perImageDurationMs <= 0L) return 0L
        return imageCount * perImageDurationMs
    }

    fun computeTotalFrames(
        totalDurationMs: Long,
        fps: Int,
    ): Int {
        if (totalDurationMs <= 0L || fps <= 0) return 0
        return ((totalDurationMs * fps) / 1_000L).toInt().coerceAtLeast(1)
    }

    fun sampleFrameState(
        frameIndex: Int,
        fps: Int,
        imageCount: Int,
        perImageDurationMs: Long,
        effectiveTransitionMs: Long,
    ): FrameSampleState {
        require(imageCount > 0) { "imageCount must be > 0" }
        require(fps > 0) { "fps must be > 0" }
        require(perImageDurationMs > 0L) { "perImageDurationMs must be > 0" }

        val timeMs = (frameIndex * 1_000L) / fps
        val rawSlide = (timeMs / perImageDurationMs).toInt().coerceIn(0, imageCount - 1)
        val slideStartMs = rawSlide * perImageDurationMs
        val elapsedInSlideMs = (timeMs - slideStartMs).coerceIn(0L, perImageDurationMs)
        val slideProgress = (elapsedInSlideMs.toFloat() / perImageDurationMs.toFloat()).coerceIn(0f, 1f)

        val transitionStartMs = perImageDurationMs - effectiveTransitionMs
        val hasNext = rawSlide < imageCount - 1 && effectiveTransitionMs > 0L
        val transitionProgress = if (hasNext && elapsedInSlideMs >= transitionStartMs) {
            ((elapsedInSlideMs - transitionStartMs).toFloat() / effectiveTransitionMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        return FrameSampleState(
            slideIndex = rawSlide,
            slideProgress = slideProgress,
            nextSlideIndex = if (hasNext && transitionProgress > 0f) rawSlide + 1 else null,
            transitionProgress = transitionProgress,
        )
    }

    /**
     * Computes foreground image destination rectangle strictly preserving source aspect ratio
     * (`width / height == srcWidth / srcHeight`) with smooth Ken Burns zoom & pan.
     */
    fun computeAspectPreservingForegroundRect(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
        slideIndex: Int,
        slideProgress: Float,
        kenBurnsEnabled: Boolean,
    ): NormalizedRect {
        require(srcWidth > 0 && srcHeight > 0) { "Source dimensions must be positive" }
        require(dstWidth > 0 && dstHeight > 0) { "Destination dimensions must be positive" }

        val srcAspect = srcWidth.toFloat() / srcHeight.toFloat()
        val dstAspect = dstWidth.toFloat() / dstHeight.toFloat()

        // Use uniform fit scale when aspect ratios differ markedly to avoid cropping subjects,
        // or slight cover-fit when aspect orientations align closely.
        val aspectDelta = abs(srcAspect - dstAspect) / max(srcAspect, dstAspect)
        val baseScale = if (aspectDelta <= 0.18f) {
            max(dstWidth.toFloat() / srcWidth.toFloat(), dstHeight.toFloat() / srcHeight.toFloat())
        } else {
            min(dstWidth.toFloat() / srcWidth.toFloat(), dstHeight.toFloat() / srcHeight.toFloat())
        }

        val t = slideProgress.coerceIn(0f, 1f)
        val smoothT = t * t * (3f - 2f * t) // smoothstep easing
        val zoom = if (!kenBurnsEnabled) {
            1.0f
        } else if (slideIndex % 2 == 0) {
            1.00f + (0.10f * smoothT)
        } else {
            1.10f - (0.10f * smoothT)
        }

        val uniformScale = baseScale * zoom
        val drawnW = srcWidth.toFloat() * uniformScale
        val drawnH = srcHeight.toFloat() * uniformScale

        val maxPanX = max(0f, (drawnW - dstWidth) * 0.35f) + (dstWidth * 0.015f)
        val maxPanY = max(0f, (drawnH - dstHeight) * 0.35f) + (dstHeight * 0.015f)
        val panFactor = if (!kenBurnsEnabled) 0f else (smoothT - 0.5f) * 2f
        val dirX = if (slideIndex % 2 == 0) 1f else -1f
        val dirY = if (slideIndex % 3 == 0) -1f else 1f

        val offsetX = if (kenBurnsEnabled) dirX * panFactor * min(maxPanX, drawnW * 0.04f) else 0f
        val offsetY = if (kenBurnsEnabled) dirY * panFactor * min(maxPanY, drawnH * 0.03f) else 0f

        val left = ((dstWidth - drawnW) / 2f) + offsetX
        val top = ((dstHeight - drawnH) / 2f) + offsetY
        return NormalizedRect(
            left = left,
            top = top,
            right = left + drawnW,
            bottom = top + drawnH,
        )
    }

    /**
     * Computes uniform cover-fit rectangle for subtle dimmed background fill behind mismatched aspect ratios.
     */
    fun computeCoverBackdropRect(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
    ): NormalizedRect {
        val scale = max(dstWidth.toFloat() / srcWidth.toFloat(), dstHeight.toFloat() / srcHeight.toFloat())
        val drawnW = srcWidth * scale
        val drawnH = srcHeight * scale
        val left = (dstWidth - drawnW) / 2f
        val top = (dstHeight - drawnH) / 2f
        return NormalizedRect(left, top, left + drawnW, top + drawnH)
    }

    fun resolveCaptionsForTimestamp(
        timeMs: Long,
        slideCaption: String,
        globalCaption: String,
        subtitleCues: List<TimedSubtitleCue>,
        defaultStyle: SubtitleStyle,
    ): List<ResolvedCaptionDraw> {
        val activeTimed = subtitleCues
            .filter { it.text.isNotBlank() && timeMs >= it.startTimeMs && timeMs < it.endTimeMs }
            .map { cue ->
                ResolvedCaptionDraw(
                    text = cue.text.trim(),
                    style = cue.style ?: defaultStyle,
                )
            }
        if (activeTimed.isNotEmpty()) {
            return activeTimed
        }

        val fallbackText = slideCaption.trim().ifEmpty { globalCaption.trim() }
        return if (fallbackText.isNotEmpty()) {
            listOf(ResolvedCaptionDraw(text = fallbackText, style = defaultStyle))
        } else {
            emptyList()
        }
    }

    fun containsRtlCharacters(text: String): Boolean =
        text.any { ch ->
            ch in '\u0600'..'\u06FF' ||
                ch in '\u0750'..'\u077F' ||
                ch in '\u08A0'..'\u08FF' ||
                ch in '\uFB50'..'\uFDFF' ||
                ch in '\uFE70'..'\uFEFF'
        }

    fun computeAudioEnvelopeGain(
        timelineTimeMs: Long,
        totalAudioDurationMs: Long,
        baseVolume: Float,
        fadeInMs: Long,
        fadeOutMs: Long,
    ): Float {
        if (totalAudioDurationMs <= 0L) return 0f
        var envelope = 1.0f
        if (fadeInMs > 0L && timelineTimeMs < fadeInMs) {
            envelope *= (timelineTimeMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        if (fadeOutMs > 0L) {
            val fadeOutStart = (totalAudioDurationMs - fadeOutMs).coerceAtLeast(0L)
            if (timelineTimeMs >= fadeOutStart) {
                val remaining = (totalAudioDurationMs - timelineTimeMs).coerceAtLeast(0L)
                envelope *= (remaining.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
            }
        }
        return (baseVolume.coerceIn(0f, VideoExportLimits.MAX_VOLUME) * envelope).coerceAtLeast(0f)
    }
}
