package com.example

import com.example.afrina.core.video.FrameRenderMath
import com.example.afrina.core.video.SubtitlePosition
import com.example.afrina.core.video.SubtitleStyle
import com.example.afrina.core.video.TimedSubtitleCue
import com.example.afrina.core.video.VideoTransitionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFrameRenderMathTest {

    @Test
    fun `foreground rectangle preserves image aspect ratio across portrait and landscape targets`() {
        val portraitTargetW = 720
        val portraitTargetH = 1280
        val landscapeSrcW = 1920
        val landscapeSrcH = 1080
        val srcRatio = landscapeSrcW.toFloat() / landscapeSrcH.toFloat()

        for (step in listOf(0f, 0.5f, 1f)) {
            val rect = FrameRenderMath.computeAspectPreservingForegroundRect(
                srcWidth = landscapeSrcW,
                srcHeight = landscapeSrcH,
                dstWidth = portraitTargetW,
                dstHeight = portraitTargetH,
                slideIndex = 0,
                slideProgress = step,
                kenBurnsEnabled = true,
            )
            val drawnRatio = rect.width / rect.height
            assertEquals(srcRatio, drawnRatio, 0.002f)
        }

        val startRect = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = landscapeSrcW,
            srcHeight = landscapeSrcH,
            dstWidth = portraitTargetW,
            dstHeight = portraitTargetH,
            slideIndex = 0,
            slideProgress = 0f,
            kenBurnsEnabled = true,
        )
        val endRect = FrameRenderMath.computeAspectPreservingForegroundRect(
            srcWidth = landscapeSrcW,
            srcHeight = landscapeSrcH,
            dstWidth = portraitTargetW,
            dstHeight = portraitTargetH,
            slideIndex = 0,
            slideProgress = 1f,
            kenBurnsEnabled = true,
        )
        assertTrue("Ken Burns zoom should expand slide 0", endRect.width > startRect.width)
    }

    @Test
    fun `cover backdrop fills destination viewport cleanly`() {
        val backdrop = FrameRenderMath.computeCoverBackdropRect(
            srcWidth = 800,
            srcHeight = 1200,
            dstWidth = 1280,
            dstHeight = 720,
        )
        assertTrue(backdrop.width >= 1280f)
        assertTrue(backdrop.height >= 720f)
    }

    @Test
    fun `transition timing clamps to slide duration and ignores cut or single slide`() {
        assertEquals(0L, FrameRenderMath.computeEffectiveTransitionMs(1, 3000L, 500L, VideoTransitionType.CROSS_FADE))
        assertEquals(0L, FrameRenderMath.computeEffectiveTransitionMs(3, 3000L, 500L, VideoTransitionType.CUT))
        assertEquals(800L, FrameRenderMath.computeEffectiveTransitionMs(3, 2000L, 1500L, VideoTransitionType.SLIDE_LEFT))
    }

    @Test
    fun `frame timeline sampler triggers transition only near slide boundary`() {
        val midFrame = FrameRenderMath.sampleFrameState(
            frameIndex = 24,
            fps = 24,
            imageCount = 2,
            perImageDurationMs = 3_000L,
            effectiveTransitionMs = 500L,
        )
        assertEquals(0, midFrame.slideIndex)
        assertNull(midFrame.nextSlideIndex)
        assertEquals(0f, midFrame.transitionProgress, 0.001f)

        val transitionFrame = FrameRenderMath.sampleFrameState(
            frameIndex = 66, // 2750ms inside 3000ms slide with 500ms transition
            fps = 24,
            imageCount = 2,
            perImageDurationMs = 3_000L,
            effectiveTransitionMs = 500L,
        )
        assertEquals(0, transitionFrame.slideIndex)
        assertEquals(1, transitionFrame.nextSlideIndex)
        assertEquals(0.5f, transitionFrame.transitionProgress, 0.02f)
    }

    @Test
    fun `persian rtl detection and timed subtitle cues resolve accurately`() {
        assertTrue(FrameRenderMath.containsRtlCharacters("سلام آفرینا 2026"))
        assertFalse(FrameRenderMath.containsRtlCharacters("Hello AFRINA 2026"))

        val defaultStyle = SubtitleStyle(position = SubtitlePosition.BOTTOM)
        val cues = listOf(
            TimedSubtitleCue(id = "c1", text = "زیرنویس اول", startTimeMs = 1_000L, endTimeMs = 2_500L),
        )
        val insideCue = FrameRenderMath.resolveCaptionsForTimestamp(
            timeMs = 1_500L,
            slideCaption = "Fallback",
            globalCaption = "Global",
            subtitleCues = cues,
            defaultStyle = defaultStyle,
        )
        assertEquals(1, insideCue.size)
        assertEquals("زیرنویس اول", insideCue.first().text)

        val outsideCue = FrameRenderMath.resolveCaptionsForTimestamp(
            timeMs = 3_000L,
            slideCaption = "",
            globalCaption = "English Global Caption",
            subtitleCues = cues,
            defaultStyle = defaultStyle,
        )
        assertNotNull(outsideCue.firstOrNull())
        assertEquals("English Global Caption", outsideCue.first().text)
    }

    @Test
    fun `audio envelope gain computes fade in plateau and fade out accurately`() {
        val total = 5_000L
        assertEquals(0f, FrameRenderMath.computeAudioEnvelopeGain(0L, total, 1.2f, 1_000L, 1_000L), 0.001f)
        assertEquals(0.6f, FrameRenderMath.computeAudioEnvelopeGain(500L, total, 1.2f, 1_000L, 1_000L), 0.001f)
        assertEquals(1.2f, FrameRenderMath.computeAudioEnvelopeGain(2_500L, total, 1.2f, 1_000L, 1_000L), 0.001f)
        assertEquals(0.6f, FrameRenderMath.computeAudioEnvelopeGain(4_500L, total, 1.2f, 1_000L, 1_000L), 0.001f)
        assertEquals(0f, FrameRenderMath.computeAudioEnvelopeGain(5_000L, total, 1.2f, 1_000L, 1_000L), 0.001f)
    }
}
