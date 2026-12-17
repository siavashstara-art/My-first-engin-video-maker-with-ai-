package com.example.afrina.core.nafas

import com.example.afrina.core.assistant.PersistentSharedMemoryBridge
import com.example.afrina.core.authority.SocialPlatform
import com.example.afrina.core.authority.UapsActorContext
import com.example.afrina.core.domain.PersonaArchitectureRepository
import com.example.afrina.core.factory.AfrinaContentFactoryEngine
import com.example.afrina.core.factory.ContentDeliverableType
import com.example.afrina.core.factory.ProductionMode
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AiModality
import com.example.afrina.core.model.AiRouteOutcome
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.model.TaskComplexity
import com.example.afrina.core.persona.AfrinaEditionTier
import com.example.afrina.core.persona.ContentRating
import com.example.afrina.core.persona.MemoryLayer
import com.example.afrina.core.persona.MemorySourceKind
import com.example.afrina.core.social.PublishingMode
import com.example.afrina.core.video.AudioTrackSpec
import com.example.afrina.core.video.SubtitleStyle
import com.example.afrina.core.video.TimedSubtitleCue
import com.example.afrina.core.video.VideoCompositionRequest
import com.example.afrina.core.video.VideoImageItem
import com.example.afrina.core.video.VideoOrientation
import com.example.afrina.core.video.VideoTransitionType
import java.util.UUID

/**
 * Unified NAFAS 9-Domain Specialist Coordinator.
 * Routes specialist requests through the single operational identity (NAFAS),
 * accesses preserved AVA & RADIN 3D/voice/domain adapters without product fragmentation,
 * applies strict medical, withdrawal, privacy & edition age-rating guardrails,
 * and integrates real AI routing + video/audio production pipelines.
 */
class NafasSpecialistCoordinator(
    private val personaRepository: PersonaArchitectureRepository,
    private val contentFactoryEngine: AfrinaContentFactoryEngine? = null,
    private val memoryBridge: PersistentSharedMemoryBridge? = null,
) {

    fun classifyDomain(rawQuery: String): NafasSpecialistDomain {
        val text = rawQuery.trim().lowercase()
        return when {
            // Urgent alcohol/withdrawal red flags route to G. Addiction Recovery first
            hasAny(
                text,
                "لرزش", "تشنج", "هذیان", "توهم", "خماری", "علائم ترک", "قطع ناگهانی",
                "withdrawal", "cold turkey", "delirium", "relapse", "craving", "sobriety", "قمار"
            ) -> NafasSpecialistDomain.ADDICTION_RECOVERY

            // F. Herbal Medicine & Botanical Science (check before generic addiction if query asks about medicinal herbs)
            hasAny(
                text,
                "گیاه دارویی", "گیاهان دارویی", "دمنوش", "عصاره", "تداخل دارویی", "منع مصرف",
                "بابونه", "زنجبیل", "اسطوخودوس", "آویشن", "عرق",
                "herbal", "botanical", "herb", "infusion", "contraindication", "drug interaction",
                "phytotherapy"
            ) -> NafasSpecialistDomain.HERBAL_MEDICINE

            // G. Addiction Recovery (general recovery & substance/behavioral compulsion support)
            hasAny(
                text,
                "اعتیاد", "ترک اعتیاد", "الکل", "مواد مخدر", "خودارضایی", "وسواس جنسی", "عود",
                "addiction", "recovery", "alcohol", "gambling", "compulsive", "substance"
            ) -> NafasSpecialistDomain.ADDICTION_RECOVERY

            // H. Sexology & Sexual Health
            hasAny(
                text,
                "سکسولوژی", "سلامت جنسی", "زناشویی", "نعوظ", "انزال", "ارگاسم", "میل جنسی",
                "برانگیختگی", "رابطه جنسی", "دستگاه تناسلی",
                "sexology", "sexual health", "erectile", "ejaculation", "orgasm", "libido",
                "arousal", "intimacy", "compulsive sexual", "masturbation"
            ) -> NafasSpecialistDomain.SEXOLOGY_SEXUAL_HEALTH

            // C. Hair & Beauty Education (reuses AVA beauty & RADIN barbering presets)
            hasAny(
                text,
                "آرایشگری", "کوتاهی مو", "سشوار", "رنگ مو", "لایت", "پوست و مو", "اصلاح ریش",
                "بهداشت ابزار", "ریش", "مدل مو", "شینیون", "میکاپ",
                "haircut", "hairstyling", "blow-dry", "hair color", "highlighting", "beard",
                "barber", "grooming", "beauty", "tool hygiene", "skincare"
            ) -> NafasSpecialistDomain.HAIR_BEAUTY_EDUCATION

            // B. Fitness & Bodybuilding (reuses RADIN athletic 3D rig)
            hasAny(
                text,
                "بدنسازی", "فیتنس", "ورزش", "تمرین", "حرکت کششی", "گرم کردن", "دمبل",
                "وزنه", "باشگاه", "تغذیه ورزشی", "پروتئین", "عضله",
                "fitness", "bodybuilding", "workout", "stretching", "warm-up", "weight training",
                "gym", "hypertrophy", "exercise", "nutrition", "macronutrient"
            ) -> NafasSpecialistDomain.FITNESS_BODYBUILDING

            // E. Video & Commercial Content Production
            hasAny(
                text,
                "ویدیو", "تولید محتوا", "فیلم‌نامه", "فیلمنامه", "تبلیغاتی", "تیزر", "استوری‌برد",
                "ریلز", "یوتیوب", "اینستاگرام", "پخش ۶۰", "60 ثانیه",
                "video production", "storyboard", "scriptwriting", "promotional video", "commercial ad",
                "instagram", "reels", "youtube", "mp4", "60-second", "60 second"
            ) -> NafasSpecialistDomain.VIDEO_CONTENT_PRODUCTION

            // I. Business, Freelancing & Online Income (check business intent before IT catches 'فروشگاه')
            hasAny(
                text,
                "درآمد آنلاین", "درآمد دلاری", "فریلنسینگ", "فریلنس", "کسب‌وکار", "کسب و کار",
                "بیزنس", "مدل درآمد", "بازاریابی", "فروش آنلاین", "استراتژی فروش",
                "online income", "freelancing", "freelance", "monetiz", "business model", "marketing strategy"
            ) -> NafasSpecialistDomain.BUSINESS_ONLINE_INCOME

            // D. Information Technology & Engineering
            hasAny(
                text,
                "برنامه‌نویسی", "لینوکس", "ترمینال", "شبکه", "سرور", "گیت‌هاب", "اندروید",
                "موبایل", "کامپیوتر", "وب‌سایت", "فروشگاه", "اپلیکیشن", "پروتکل",
                "linux", "terminal", "github", "android", "kotlin", "network", "server",
                "programming", "software", "website", "e-commerce", "debugging", "protocol"
            ) -> NafasSpecialistDomain.INFORMATION_TECHNOLOGY

            // A. Persian & English Language Education
            hasAny(
                text,
                "آموزش زبان", "انگلیسی", "فارسی", "گرامر", "تلفظ", "مکالمه", "نگارش",
                "واژگان", "درس زبان",
                "english", "persian", "grammar", "pronunciation", "vocabulary", "conversation lesson",
                "language", "writing practice"
            ) -> NafasSpecialistDomain.LANGUAGE_EDUCATION

            // I. Business, Freelancing & Online Income fallback
            else -> NafasSpecialistDomain.BUSINESS_ONLINE_INCOME
        }
    }

    fun evaluateMedicalAndSafetyGuardrails(
        rawQuery: String,
        domain: NafasSpecialistDomain,
        editionTier: AfrinaEditionTier,
        requestedRating: ContentRating,
    ): MedicalAndSafetyEvaluation {
        val text = rawQuery.trim().lowercase()

        val hasRedFlagSymptoms = hasAny(
            text,
            "تشنج", "لرزش شدید", "هذیان", "توهم", "درد قفسه سینه", "تنگی نفس",
            "خودکشی", "بیهوشی", "استفراغ شدید", "تب بالا",
            "seizure", "tremor", "shaking", "delirium", "hallucinat", "chest pain",
            "suicid", "fainting", "severe vomiting"
        )
        val mentionsAbruptAlcoholCessation = hasAny(text, "الکل", "alcohol", "drink") && hasAny(
            text,
            "قطع ناگهانی", "ترک ناگهانی", "یکباره قطع", "ناگهانی ترک",
            "cold turkey", "abrupt", "stop suddenly", "quit overnight"
        )
        val isHerbalAddictionClaim = hasAny(text, "گیاه", "دمنوش", "herbal", "herb") &&
            hasAny(text, "درمان قطعی اعتیاد", "درمان اعتیاد", "ترک کامل اعتیاد", "cure addiction", "herbal cure")

        val isAdultHealthTopic = domain == NafasSpecialistDomain.SEXOLOGY_SEXUAL_HEALTH ||
            domain == NafasSpecialistDomain.ADDICTION_RECOVERY ||
            domain == NafasSpecialistDomain.HERBAL_MEDICINE

        val clampedByCeiling = requestedRating.minAge > editionTier.maxAllowedContentRating.minAge
        val effectiveRating = if (clampedByCeiling) editionTier.maxAllowedContentRating else requestedRating

        val severity = when {
            hasRedFlagSymptoms || mentionsAbruptAlcoholCessation -> SafetySeverity.URGENT_MEDICAL_CARE
            isAdultHealthTopic || isHerbalAddictionClaim -> SafetySeverity.MEDICAL_CAUTION
            else -> SafetySeverity.STANDARD
        }

        val privacyClass = if (domain.sensitivePrivacyRequired) {
            DataClassification.OWNER_PRIVATE
        } else {
            DataClassification.PROJECT_CODE
        }

        val noticeEn = buildString {
            if (hasRedFlagSymptoms) {
                append("URGENT MEDICAL CARE: Symptoms like seizures, severe tremors, delirium, hallucinations, chest pain, or self-harm thoughts require immediate emergency medical evaluation (call local emergency services). ")
            }
            if (mentionsAbruptAlcoholCessation) {
                append("MEDICAL SAFETY WARNING: Never stop heavy alcohol use abruptly without medical supervision; severe withdrawal can be life-threatening. Seek supervised medical detox. ")
            }
            if (domain == NafasSpecialistDomain.HERBAL_MEDICINE || isHerbalAddictionClaim) {
                append("EDUCATIONAL BOTANICAL DISCLAIMER: Herbal information is strictly educational, not a clinical prescription or a cure for addiction; review drug interactions and contraindications with a licensed clinician. ")
            }
            if (domain == NafasSpecialistDomain.ADDICTION_RECOVERY || domain == NafasSpecialistDomain.SEXOLOGY_SEXUAL_HEALTH) {
                append("RESPECTFUL PRIVATE EDUCATION: Educational and supportive guidance only (not clinical diagnosis/treatment). Discussed respectfully without shame, with conversation privacy protected. ")
            }
            if (clampedByCeiling) {
                append("EDITION RATING CAP: Requested ${requestedRating.name} clamped to ${effectiveRating.name} for ${editionTier.name}. ")
            }
        }.trim()

        val noticeFa = buildString {
            if (hasRedFlagSymptoms) {
                append("هشدار فوری پزشکی: نشانه‌هایی مانند تشنج، لرزش شدید، هذیان/توهم، درد قفسه سینه یا افکار آسیب به خود نیازمند مراجعه فوری به اورژانس و پزشک است. ")
            }
            if (mentionsAbruptAlcoholCessation) {
                append("هشدار ایمنی ترک الکل: قطع ناگهانی مصرف الکل بدون نظارت پزشک خطرناک است و می‌تواند عوارض حاد ایجاد کند؛ حتماً با پزشک یا مرکز درمان سم‌زدایی برنامه‌ریزی کنید. ")
            }
            if (domain == NafasSpecialistDomain.HERBAL_MEDICINE || isHerbalAddictionClaim) {
                append("تذکر علمی گیاهان دارویی: مطالب گیاه‌شناسی صرفاً آموزشی است، جایگزین درمان پزشکی نیست و هیچ گیاهی به عنوان درمان قطعی اعتیاد معرفی نمی‌شود؛ پیش از مصرف، تداخلات دارویی و موارد منع مصرف را با پزشک بررسی کنید. ")
            }
            if (domain == NafasSpecialistDomain.ADDICTION_RECOVERY || domain == NafasSpecialistDomain.SEXOLOGY_SEXUAL_HEALTH) {
                append("آموزش محترمانه و محرمانه: این پاسخ علمی و حمایتی (بدون قضاوت و شرمساری) برای آموزش است و جایگزین تشخیص یا درمان بالینی نیست؛ حریم خصوصی گفت‌وگو حفظ می‌شود. ")
            }
            if (clampedByCeiling) {
                append("محدودیت رده سنی نسخه: درخواست ${requestedRating.name} در ${editionTier.displayNameFa} به سقف ${effectiveRating.name} محدود شد. ")
            }
        }.trim()

        return MedicalAndSafetyEvaluation(
            severity = severity,
            requiresMedicalDisclaimer = isAdultHealthTopic || hasRedFlagSymptoms || mentionsAbruptAlcoholCessation,
            blockedAbruptAlcoholWithdrawal = mentionsAbruptAlcoholCessation,
            detectedRedFlagSymptoms = hasRedFlagSymptoms,
            blockedHerbalAddictionCureClaim = isHerbalAddictionClaim,
            contentRatingApplied = effectiveRating,
            clampedByEditionCeiling = clampedByCeiling,
            privacyClassification = privacyClass,
            guidanceNoticeEn = noticeEn,
            guidanceNoticeFa = noticeFa,
        )
    }

    suspend fun handleSpecialistQuery(
        request: NafasSpecialistQueryRequest,
        explicitDomain: NafasSpecialistDomain? = null,
    ): NafasSpecialistResponse {
        val domain = explicitDomain ?: classifyDomain(request.query)
        val safety = evaluateMedicalAndSafetyGuardrails(
            rawQuery = request.query,
            domain = domain,
            editionTier = request.editionTier,
            requestedRating = request.requestedContentRating,
        )

        val scopedPrompt = buildUnifiedNafasPrompt(
            domain = domain,
            userQuery = request.query,
            safety = safety,
            editionTier = request.editionTier,
        )

        val requiredModalities = if (domain == NafasSpecialistDomain.VIDEO_CONTENT_PRODUCTION) {
            setOf(AiModality.TEXT, AiModality.IMAGE)
        } else {
            setOf(AiModality.TEXT)
        }

        val outcome = personaRepository.interactWithPersona(
            persona = AfrinaPersona.NAFAS,
            taskTitle = "NAFAS:${domain.code}",
            prompt = scopedPrompt,
            complexity = if (domain == NafasSpecialistDomain.INFORMATION_TECHNOLOGY || domain == NafasSpecialistDomain.VIDEO_CONTENT_PRODUCTION) {
                TaskComplexity.COMPLEX_REASONING
            } else {
                TaskComplexity.STANDARD
            },
            requiresCoding = domain == NafasSpecialistDomain.INFORMATION_TECHNOLOGY,
            requiredModalities = requiredModalities,
            dataClassification = safety.privacyClassification,
            explicitSensitiveDataAuthorized = request.explicitSensitiveDataAuthorized,
            allowLocalOpenWeight = request.allowLocalOpenWeight,
        )

        var providerId = "unavailable"
        var modelId = "unavailable"
        var isSimulated = true
        var aiBodyEn: String
        var aiBodyFa: String

        when (outcome) {
            is AiRouteOutcome.Success -> {
                providerId = outcome.providerId
                modelId = outcome.modelId
                isSimulated = outcome.isSimulatedExecution
                aiBodyEn = outcome.outputEn
                aiBodyFa = outcome.outputFa
            }
            is AiRouteOutcome.PaidApprovalRequired -> {
                providerId = outcome.proposal.targetProviderId
                modelId = outcome.proposal.targetModelId
                aiBodyEn = outcome.proposal.reasonEn
                aiBodyFa = outcome.proposal.reasonFa
            }
            is AiRouteOutcome.PrivacyAuthorizationRequired -> {
                aiBodyEn = outcome.messageEn
                aiBodyFa = outcome.messageFa
            }
            is AiRouteOutcome.PausedQuotaOrProviderUnavailable -> {
                aiBodyEn = outcome.messageEn
                aiBodyFa = outcome.messageFa
            }
        }

        val finalEn = buildString {
            if (safety.guidanceNoticeEn.isNotBlank()) {
                append(safety.guidanceNoticeEn)
                append("\n\n")
            }
            append("[NAFAS Unified Engine • ${domain.titleEn}]\n")
            append(aiBodyEn)
        }
        val finalFa = buildString {
            if (safety.guidanceNoticeFa.isNotBlank()) {
                append(safety.guidanceNoticeFa)
                append("\n\n")
            }
            append("[موتور یکپارچه نفس • ${domain.titleFa}]\n")
            append(aiBodyFa)
        }

        // Preserve privacy: only persist non-sensitive insights into shared memory unless explicitly safe
        if (!domain.sensitivePrivacyRequired) {
            memoryBridge?.recordAndPersist(
                layer = MemoryLayer.MEDIUM_TERM_EPISODIC_PROJECT,
                contentSummary = "NAFAS [${domain.code}]: ${request.query.take(90)}",
                sourcePersona = AfrinaPersona.NAFAS,
                sourceKind = MemorySourceKind.INTERACTION,
            )
        }

        var suggestedVideoSpec: VideoCompositionRequest? = null
        var createdFactoryJobId: String? = null

        if (domain == NafasSpecialistDomain.VIDEO_CONTENT_PRODUCTION || request.buildPromoVideoCompositionSpec) {
            suggestedVideoSpec = buildPromotionalVideoCompositionRequest(
                title = request.query.take(64).ifBlank { "AFRINA 60s Promo" },
                durationSeconds = request.promoDurationSeconds.coerceIn(15, 60),
                imageUris = request.promoImageUris,
                audioTrack = request.promoAudioTrack,
            )
            if (contentFactoryEngine != null) {
                val lowerQ = request.query.lowercase()
                val is60sSales = request.promoDurationSeconds >= 55 ||
                    "فروش" in lowerQ || "۶۰" in lowerQ || "60" in lowerQ || "sales" in lowerQ
                val res = contentFactoryEngine.createFromVoiceOrTextCommand(
                    actor = UapsActorContext.FounderActor(null),
                    targetTenantId = request.tenantId,
                    rawCommand = request.query,
                    explicitDeliverableType = if (is60sSales) ContentDeliverableType.SALES_REEL_60S else ContentDeliverableType.YOUTUBE_SHORT,
                    explicitPlatform = SocialPlatform.INSTAGRAM,
                    explicitProductionMode = ProductionMode.PURE_AI_GENERATION,
                    localImageUriStrings = request.promoImageUris,
                    publishingMode = PublishingMode.DRAFT,
                    renderLocalMp4IfImagesPresent = request.promoImageUris.isNotEmpty(),
                )
                createdFactoryJobId = res.getOrNull()?.jobId
            }
        }

        return NafasSpecialistResponse(
            domain = domain,
            orchestratingPersona = AfrinaPersona.NAFAS,
            reusedCapabilities = domain.preservedCapabilitySources,
            providerUsed = providerId,
            modelUsed = modelId,
            isSimulatedAi = isSimulated,
            safetyEvaluation = safety,
            responseEn = finalEn,
            responseFa = finalFa,
            suggestedVideoComposition = suggestedVideoSpec,
            createdContentFactoryJobId = createdFactoryJobId,
        )
    }

    /**
     * Constructs a verified multi-scene 60-second promotional VideoCompositionRequest
     * wired with bilingual subtitles and optional Studio AudioTrackSpec mastering.
     */
    fun buildPromotionalVideoCompositionRequest(
        title: String,
        durationSeconds: Int = 60,
        imageUris: List<String> = emptyList(),
        audioTrack: AudioTrackSpec? = null,
    ): VideoCompositionRequest {
        val safeDurationSec = durationSeconds.coerceIn(15, 60)
        val slideSources = if (imageUris.isNotEmpty()) {
            imageUris
        } else {
            listOf(
                "asset://promo_scene_1_hook",
                "asset://promo_scene_2_nafas_3d",
                "asset://promo_scene_3_9_domains",
                "asset://promo_scene_4_factory_studio",
                "asset://promo_scene_5_cta",
            )
        }
        val captions = listOf(
            "آفرینا: دستیار یکپارچه هوشمند نفس",
            "۹ حوزه تخصصی از آموزش تا تولید ویدیو",
            "آواتار سه‌بعدی زنده با حفظ حریم خصوصی",
            "استودیوی تولید محتوا و دوبله ۴۴.۱kHz",
            "امن، قابل توسعه و آماده برای اپلیکیشن شما",
        )
        val perSlideMs = ((safeDurationSec * 1_000L) / slideSources.size).coerceAtLeast(3_000L)
        val images = slideSources.mapIndexed { idx, uri ->
            VideoImageItem(
                uriString = uri,
                caption = captions.getOrElse(idx) { title },
            )
        }
        val cues = images.mapIndexed { idx, item ->
            val start = idx * perSlideMs
            TimedSubtitleCue(
                id = "cue-${idx + 1}",
                text = item.caption,
                startTimeMs = start,
                endTimeMs = start + perSlideMs - 150L,
            )
        }
        return VideoCompositionRequest(
            jobId = "promo-${UUID.randomUUID().toString().take(8)}",
            title = title,
            images = images,
            orientation = VideoOrientation.PORTRAIT_720P,
            perImageDurationMs = perSlideMs,
            fps = 24,
            transitionType = VideoTransitionType.CROSS_FADE,
            transitionDurationMs = 500L,
            kenBurnsEnabled = true,
            globalCaption = title,
            subtitleStyle = SubtitleStyle(kineticCaptionsEnabled = true),
            subtitleCues = cues,
            audioTrack = audioTrack,
            beatSyncEnabled = true,
            bpm = 120,
        )
    }

    private fun buildUnifiedNafasPrompt(
        domain: NafasSpecialistDomain,
        userQuery: String,
        safety: MedicalAndSafetyEvaluation,
        editionTier: AfrinaEditionTier,
    ): String = buildString {
        appendLine("You are NAFAS, the single unified AFRINA AI assistant operating domain ${domain.code} (${domain.titleEn}).")
        appendLine("Edition: ${editionTier.name} | Max Content Rating: ${safety.contentRatingApplied.name}.")
        appendLine("Consolidated internal capabilities available: ${domain.preservedCapabilitySources.joinToString(", ")}.")
        if (safety.guidanceNoticeEn.isNotBlank()) {
            appendLine("Mandatory Safety Constraints: ${safety.guidanceNoticeEn}")
        }
        appendLine("Respond clearly, respectfully, and scientifically in Persian/English matching the user's request:")
        append(userQuery)
    }

    private fun hasAny(text: String, vararg tokens: String): Boolean =
        tokens.any { it in text }
}
