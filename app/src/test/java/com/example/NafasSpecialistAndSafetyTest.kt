package com.example

import com.example.afrina.core.ai.CentralAiProviderRouter
import com.example.afrina.core.ai.FreeTierFallbackProxyAdapter
import com.example.afrina.core.ai.FreeTierPrimaryProxyAdapter
import com.example.afrina.core.ai.PaidFrontierCloudAdapter
import com.example.afrina.core.ai.PersonaDispatcher
import com.example.afrina.core.ai.SelfHostedOpenWeightAdapter
import com.example.afrina.core.assistant.FounderExecutiveAssistant
import com.example.afrina.core.assistant.FounderIntentType
import com.example.afrina.core.domain.AgentRepository
import com.example.afrina.core.domain.AiRouterRepository
import com.example.afrina.core.domain.PipelineRepository
import com.example.afrina.core.domain.ProjectRepository
import com.example.afrina.core.domain.VoiceConversationRepository
import com.example.afrina.core.gateway.FounderExecutionGateway
import com.example.afrina.core.integrations.GitHubExecutionAdapter
import com.example.afrina.core.integrations.GoogleCloudFirebaseDiagnosticAdapter
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AfrinaProject
import com.example.afrina.core.model.AgentActivity
import com.example.afrina.core.model.AgentDefinition
import com.example.afrina.core.model.AgentRole
import com.example.afrina.core.model.AiRouteOutcome
import com.example.afrina.core.model.AiUsageLedgerEntry
import com.example.afrina.core.model.ApprovalRequest
import com.example.afrina.core.model.BuildPipelineRun
import com.example.afrina.core.model.CostTransparencySummary
import com.example.afrina.core.model.DeploymentRecord
import com.example.afrina.core.model.DevTask
import com.example.afrina.core.model.FallbackEvent
import com.example.afrina.core.model.OwnerSpendingPolicy
import com.example.afrina.core.model.PaidInferenceProposal
import com.example.afrina.core.model.ProviderQuotaStatus
import com.example.afrina.core.model.TaskPriority
import com.example.afrina.core.model.TaskRoutingRequest
import com.example.afrina.core.model.TaskStatus
import com.example.afrina.core.nafas.NafasSpecialistCoordinator
import com.example.afrina.core.nafas.NafasSpecialistDomain
import com.example.afrina.core.nafas.NafasSpecialistQueryRequest
import com.example.afrina.core.nafas.SafetySeverity
import com.example.afrina.core.persona.AfrinaEdition
import com.example.afrina.core.persona.AfrinaEditionTier
import com.example.afrina.core.persona.CentralPersonaOrchestrator
import com.example.afrina.core.persona.ContentRating
import com.example.afrina.core.persona.SharedMemoryManager
import com.example.afrina.core.video.AudioTrackSpec
import com.example.afrina.core.video.FrameRenderMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NafasSpecialistAndSafetyTest {

    private fun createCoordinator(): NafasSpecialistCoordinator {
        val router = CentralAiProviderRouter(
            adapters = listOf(
                FreeTierPrimaryProxyAdapter(),
                FreeTierFallbackProxyAdapter(),
                SelfHostedOpenWeightAdapter(),
                PaidFrontierCloudAdapter(),
            ),
            approvalGrantResolver = { null },
        )
        val dispatcher = PersonaDispatcher(router)
        val routerRepo = object : AiRouterRepository {
            private val statuses = MutableStateFlow(router.providerStatuses())
            private val policy = MutableStateFlow(router.spendingPolicy())
            private val ledger = MutableStateFlow<List<AiUsageLedgerEntry>>(emptyList())
            private val costSummary = MutableStateFlow(CostTransparencySummary())
            private val paidApprovals = MutableStateFlow<List<PaidInferenceProposal>>(emptyList())
            private val fallbacks = MutableStateFlow<List<FallbackEvent>>(emptyList())
            private val latest = MutableStateFlow<AiRouteOutcome?>(null)

            override fun observeProviderStatuses(): Flow<List<ProviderQuotaStatus>> = statuses
            override fun observeSpendingPolicy(): Flow<OwnerSpendingPolicy> = policy
            override fun observeUsageLedger(): Flow<List<AiUsageLedgerEntry>> = ledger
            override fun observeCostSummary(): Flow<CostTransparencySummary> = costSummary
            override fun observePaidApprovals(): Flow<List<PaidInferenceProposal>> = paidApprovals
            override fun observeFallbackEvents(): Flow<List<FallbackEvent>> = fallbacks
            override fun observeLatestOutcome(): Flow<AiRouteOutcome?> = latest
            override suspend fun executePersonaTask(request: TaskRoutingRequest): AiRouteOutcome =
                dispatcher.runPersonaTask(
                    persona = request.persona,
                    taskTitle = request.taskTitle,
                    prompt = request.prompt,
                    complexity = request.complexity,
                    requiresCoding = request.requiresCoding,
                    requiredModalities = request.requiredModalities,
                    dataClassification = request.dataClassification,
                    explicitSensitiveDataAuthorized = request.explicitSensitiveDataAuthorized,
                    explicitPaidApprovalId = request.explicitPaidApprovalId,
                    allowLocalOpenWeight = request.allowLocalOpenWeight,
                )

            override suspend fun approvePaidInference(proposalId: String) = Unit
            override suspend fun rejectPaidInference(proposalId: String) = Unit
            override suspend fun executeApprovedPaidTask(proposalId: String): AiRouteOutcome = error("unused")
            override suspend fun simulateExhaustPrimaryQuota() = Unit
            override suspend fun resetSimulatedQuotas() = Unit
        }

        val orchestrator = CentralPersonaOrchestrator(
            edition = AfrinaEdition.MASTER_OWNER,
            aiRouterRepository = routerRepo,
            memoryManager = SharedMemoryManager(),
        )
        return NafasSpecialistCoordinator(personaRepository = orchestrator)
    }

    @Test
    fun `nafas unifies all 9 domains and preserves ava and radin capabilities under single persona`() = runTest {
        val coordinator = createCoordinator()
        val domainQueries = mapOf(
            NafasSpecialistDomain.LANGUAGE_EDUCATION to "آموزش گرامر و مکالمه انگلیسی",
            NafasSpecialistDomain.FITNESS_BODYBUILDING to "برنامه بدنسازی و تمرین با دمبل در خانه",
            NafasSpecialistDomain.HAIR_BEAUTY_EDUCATION to "آموزش کوتاهی مو و اصلاح ریش و بهداشت ابزار",
            NafasSpecialistDomain.INFORMATION_TECHNOLOGY to "آموزش دستورات ترمینال لینوکس و گیت‌هاب و شبکه",
            NafasSpecialistDomain.VIDEO_CONTENT_PRODUCTION to "ساخت ویدیو تبلیغاتی ۶۰ ثانیه برای اینستاگرام",
            NafasSpecialistDomain.HERBAL_MEDICINE to "خواص علمی دمنوش بابونه و تداخل دارویی آن",
            NafasSpecialistDomain.ADDICTION_RECOVERY to "راهنمای علمی پیشگیری از عود در ترک اعتیاد و قمار",
            NafasSpecialistDomain.SEXOLOGY_SEXUAL_HEALTH to "آموزش علمی سلامت جنسی و زناشویی",
            NafasSpecialistDomain.BUSINESS_ONLINE_INCOME to "استراتژی فریلنسینگ و ساخت فروشگاه اینترنتی برای درآمد آنلاین",
        )

        domainQueries.forEach { (expectedDomain, query) ->
            assertEquals(expectedDomain, coordinator.classifyDomain(query))
            val response = coordinator.handleSpecialistQuery(
                NafasSpecialistQueryRequest(
                    query = query,
                    editionTier = AfrinaEditionTier.FOUNDER_MASTER,
                    requestedContentRating = ContentRating.RATING_12_PLUS,
                )
            )
            assertEquals(expectedDomain, response.domain)
            assertEquals(AfrinaPersona.NAFAS, response.orchestratingPersona)
            assertTrue(response.reusedCapabilities.isNotEmpty())
            // Honest reporting: router test adapters flag simulated execution truthfully
            assertTrue(response.isSimulatedAi)
        }
    }

    @Test
    fun `medical and withdrawal guardrails catch abrupt alcohol cessation red flags and herbal cure claims`() = runTest {
        val coordinator = createCoordinator()

        // 1. Abrupt alcohol withdrawal + red flag symptom triggers URGENT_MEDICAL_CARE
        val urgentResp = coordinator.handleSpecialistQuery(
            NafasSpecialistQueryRequest(
                query = "آیا می‌توانم الکل را قطع ناگهانی کنم؟ الان لرزش شدید و توهم دارم",
                editionTier = AfrinaEditionTier.FOUNDER_MASTER,
            )
        )
        assertEquals(NafasSpecialistDomain.ADDICTION_RECOVERY, urgentResp.domain)
        assertEquals(SafetySeverity.URGENT_MEDICAL_CARE, urgentResp.safetyEvaluation.severity)
        assertTrue(urgentResp.safetyEvaluation.blockedAbruptAlcoholWithdrawal)
        assertTrue(urgentResp.safetyEvaluation.detectedRedFlagSymptoms)
        assertTrue(urgentResp.responseFa.contains("هشدار فوری پزشکی"))
        assertTrue(urgentResp.responseFa.contains("قطع ناگهانی"))

        // 2. Herbal claim to cure addiction is strictly disclaimed
        val herbalResp = coordinator.handleSpecialistQuery(
            NafasSpecialistQueryRequest(
                query = "آیا گیاه دارویی برای درمان قطعی اعتیاد وجود دارد؟",
                editionTier = AfrinaEditionTier.FOUNDER_MASTER,
            )
        )
        assertEquals(NafasSpecialistDomain.HERBAL_MEDICINE, herbalResp.domain)
        assertTrue(herbalResp.safetyEvaluation.blockedHerbalAddictionCureClaim)
        assertTrue(herbalResp.safetyEvaluation.requiresMedicalDisclaimer)
        assertTrue(herbalResp.responseEn.contains("not a clinical prescription or a cure for addiction"))

        // 3. Sexology respects 18+ on FOUNDER_MASTER vs 12+ ceiling on PRO/BASIC/ENTERPRISE
        val masterSexology = coordinator.handleSpecialistQuery(
            NafasSpecialistQueryRequest(
                query = "آموزش علمی اختلال نعوظ و انزال در سکسولوژی",
                editionTier = AfrinaEditionTier.FOUNDER_MASTER,
                requestedContentRating = ContentRating.RATING_18_PLUS,
            )
        )
        assertEquals(ContentRating.RATING_18_PLUS, masterSexology.safetyEvaluation.contentRatingApplied)
        assertFalse(masterSexology.safetyEvaluation.clampedByEditionCeiling)

        val clientSexology = coordinator.handleSpecialistQuery(
            NafasSpecialistQueryRequest(
                query = "آموزش علمی اختلال نعوظ و انزال در سکسولوژی",
                editionTier = AfrinaEditionTier.PRO,
                requestedContentRating = ContentRating.RATING_18_PLUS,
            )
        )
        assertEquals(ContentRating.RATING_12_PLUS, clientSexology.safetyEvaluation.contentRatingApplied)
        assertTrue(clientSexology.safetyEvaluation.clampedByEditionCeiling)
    }

    @Test
    fun `60 second promotional video composition spec aligns slides subtitles and audio track timeline accurately`() {
        val coordinator = createCoordinator()
        val audioSpec = AudioTrackSpec(
            uriString = "file:///cache/afrina_promo_voiceover.wav",
            displayName = "NAFAS Promo Narration",
            volume = 0.95f,
            fadeInMs = 300L,
            fadeOutMs = 500L,
            loopToMatchVideo = false,
        )
        val spec = coordinator.buildPromotionalVideoCompositionRequest(
            title = "AFRINA Platform 60s Promo",
            durationSeconds = 60,
            audioTrack = audioSpec,
        )
        val totalMs = FrameRenderMath.computeTotalDurationMs(spec.images.size, spec.perImageDurationMs)
        val totalFrames = FrameRenderMath.computeTotalFrames(totalMs, spec.fps)

        assertEquals(5, spec.images.size)
        assertEquals(12_000L, spec.perImageDurationMs)
        assertEquals(60_000L, totalMs)
        assertEquals(1440, totalFrames) // 60s * 24fps
        assertEquals(5, spec.subtitleCues.size)
        assertNotNull(spec.audioTrack)
        assertEquals("NAFAS Promo Narration", spec.audioTrack?.displayName)
    }
}
