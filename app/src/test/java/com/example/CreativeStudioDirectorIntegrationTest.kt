package com.example

import com.example.afrina.core.authority.SocialPlatform
import com.example.afrina.core.factory.ConversationalVideoDirector
import com.example.afrina.core.factory.PipelineStageStatus
import com.example.afrina.core.factory.ProductionBriefRequest
import com.example.afrina.core.videobehavior.CharacterBehaviorProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CreativeStudioDirectorIntegrationTest {

    private val director = ConversationalVideoDirector()

    @Test
    fun `30 to 60s Persian ad brief connects concept, scenes, behavior plan, specs, and honest BLOCKED QC`() {
        val plan = director.directProductionFromBrief(
            request = ProductionBriefRequest(
                rawBrief = "یک ریلز تبلیغاتی فروش ۶۰ ثانیه‌ای برای کتری هوشمند آفرینا بساز",
                productName = "کتری هوشمند آفرینا",
                preferredPlatform = SocialPlatform.INSTAGRAM,
                characterProfile = CharacterBehaviorProfile.EXPRESSIVE_PRESENTER,
                languageCode = "fa",
            ),
            vertexVeoGatewayConfigured = false,
            firebaseBlazeConfigured = false,
            androidTtsReady = true,
        )

        assertEquals("9:16", plan.aspectRatio)
        assertEquals(60, plan.totalDurationSeconds)
        assertEquals(4, plan.scenes.size)
        assertEquals(60_000L, plan.scenes.sumOf { it.durationMs })
        assertTrue(plan.behaviorPlan.coherentAcrossChannels)
        assertTrue(plan.ttsSegmentSpecs.isNotEmpty())
        assertEquals(plan.scenes.size, plan.subtitleCues.size)
        assertTrue(plan.scenes.all { it.persianDialogueLine.isNotBlank() })
        assertFalse(plan.actualVideoRendered)
        assertEquals(PipelineStageStatus.BLOCKED, plan.qualityControl.status)
        assertTrue(plan.qualityControl.blockingIssues.isNotEmpty())
        assertTrue(plan.clarifyingQuestions.isNotEmpty())
    }

    @Test
    fun `long-form educational video remains supported in 16 to 9 and reports VERIFIED only with real file`() {
        val tempFile = File.createTempFile("afrina_qc_check_", ".mp4")
        try {
            tempFile.writeBytes(ByteArray(2048) { (it % 127).toByte() })
            val plan = director.directProductionFromBrief(
                request = ProductionBriefRequest(
                    rawBrief = "یک ویدیوی آموزشی یوتیوب ۳ دقیقه درباره مدیریت هزینه هوش مصنوعی",
                    targetAudience = "توسعه‌دهندگان فارسی‌زبان",
                    preferredDurationSeconds = 180,
                    preferredPlatform = SocialPlatform.YOUTUBE,
                    characterProfile = CharacterBehaviorProfile.CALM_EDUCATOR,
                ),
                vertexVeoGatewayConfigured = true,
                androidTtsReady = true,
                renderedOutputFile = tempFile,
            )

            assertEquals("16:9", plan.aspectRatio)
            assertEquals(180, plan.totalDurationSeconds)
            assertEquals(3, plan.scenes.size)
            assertTrue(plan.qualityControl.characterConsistent)
            assertTrue(plan.qualityControl.scriptToSceneConsistent)
            assertTrue(plan.qualityControl.emotionalContinuityValid)
            assertTrue(plan.qualityControl.outputFileVerified)
            assertEquals(PipelineStageStatus.IMPLEMENTED_VERIFIED, plan.qualityControl.status)
            assertTrue(plan.actualVideoRendered)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun `conversational video director stays decoupled from central assistant adaptive learning`() {
        val directorFile = File("src/main/java/com/example/afrina/core/factory/ConversationalVideoDirector.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/java/com/example/afrina/core/factory/ConversationalVideoDirector.kt")
        val content = directorFile.readText()
        assertFalse(content.contains("import com.example.afrina.core.learning."))
        assertFalse(content.contains("FounderExecutiveAssistant"))
        assertFalse(content.contains("AffectiveRegulationEngine"))
    }

    @Test
    fun `native English and Arabic generation paths work independently with separate language preferences`() {
        val enPlan = director.directProductionFromBrief(
            request = ProductionBriefRequest(
                rawBrief = "Create a 45s product reel for Smart Kettle Pro",
                productName = "Smart Kettle Pro",
                preferredDurationSeconds = 45,
                preferredPlatform = SocialPlatform.INSTAGRAM,
                languagePreferences = com.example.afrina.core.factory.NativeLanguagePreferences(
                    uiLanguage = "fa",
                    conversationLanguage = "fa",
                    contentLanguage = "en",
                    voiceLanguage = "en",
                ),
            ),
        )
        assertEquals("en", enPlan.languageCode)
        assertTrue(enPlan.scenes.first().persianDialogueLine.contains("Smart Kettle Pro"))
        assertTrue(enPlan.scenes.first().persianDialogueLine.contains("Hold on"))
        // Conversation clarifying question follows conversationLanguage ("fa") independently of contentLanguage ("en")
        assertTrue(enPlan.clarifyingQuestions.first().contains("مخاطب"))

        val arPlan = director.directProductionFromBrief(
            request = ProductionBriefRequest(
                rawBrief = "اعلان 45 ثانية للمنتج الذكي",
                productName = "الغلاية الذكية",
                preferredDurationSeconds = 45,
                preferredPlatform = SocialPlatform.INSTAGRAM,
                languagePreferences = com.example.afrina.core.factory.NativeLanguagePreferences(
                    uiLanguage = "ar",
                    conversationLanguage = "ar",
                    contentLanguage = "ar",
                    voiceLanguage = "ar",
                ),
            ),
        )
        assertEquals("ar", arPlan.languageCode)
        assertTrue(arPlan.scenes.first().persianDialogueLine.contains("انتظر لحظة"))
        assertTrue(arPlan.clarifyingQuestions.first().contains("الجمهور"))
    }
}
