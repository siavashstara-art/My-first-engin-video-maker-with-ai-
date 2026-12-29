package com.example

import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.feature.livecall.AvatarEmotion
import com.example.afrina.feature.livecall.LiveVideoCallEngine
import com.example.afrina.feature.livecall.PhonemeLipSyncEngine
import com.example.afrina.feature.livecall.VisemeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveVideoCallLipSyncTest {

    @Test
    fun persianTextGeneratesRichVisemeTimeline() {
        val timeline = PhonemeLipSyncEngine.buildTimeline("سلام! من نفس هستم و آماده‌ام.")
        assertTrue(timeline.isNotEmpty())
        assertTrue(PhonemeLipSyncEngine.totalDurationMs(timeline) > 800L)
        assertTrue(timeline.any { it.viseme == VisemeType.AA })
        assertTrue(timeline.any { it.viseme == VisemeType.MM })
        assertEquals(VisemeType.REST, timeline.last().viseme)
    }

    @Test
    fun samplePoseCoordinatesBlinkingBreathingAndJaw() {
        val timeline = PhonemeLipSyncEngine.buildTimeline("آفرینا آماده است!")
        val speakingPose = PhonemeLipSyncEngine.samplePose(
            clockMs = 50L,
            isSpeaking = true,
            elapsedSpeechMs = 40L,
            timeline = timeline,
            emotion = AvatarEmotion.HAPPY,
        )
        assertTrue(speakingPose.blinkAmount > 0f)
        assertTrue(speakingPose.jawOpen > 0.1f)
        assertTrue(speakingPose.audioLevel > 0.1f)

        val idlePose = PhonemeLipSyncEngine.samplePose(
            clockMs = 1_200L,
            isSpeaking = false,
            elapsedSpeechMs = 0L,
            timeline = emptyList(),
            emotion = AvatarEmotion.WARM,
        )
        assertTrue(idlePose.jawOpen < 0.1f)
    }

    @Test
    fun offlineReplyRespondsSmartlyWithoutNetwork() {
        val weddingReply = LiveVideoCallEngine.buildOfflineReply("برای ماشین عروس و تالار چه پیشنهادی داری؟", AfrinaPersona.NAFAS)
        assertTrue(weddingReply.contains("عروس"))
        val salonReply = LiveVideoCallEngine.buildOfflineReply("بلور صورت در سالن زیبایی چطوره؟", AfrinaPersona.AVA)
        assertTrue(salonReply.contains("بلور"))
    }

    @Test
    fun emotionDetectionMatchesPersianTone() {
        assertEquals(AvatarEmotion.HAPPY, PhonemeLipSyncEngine.detectEmotion("تبریک و خوشحال شدم!"))
        assertEquals(AvatarEmotion.THOUGHTFUL, PhonemeLipSyncEngine.detectEmotion("چطور این مورد را بررسی کنیم؟"))
    }
}
