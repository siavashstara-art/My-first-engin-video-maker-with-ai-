package com.example.afrina.core.factory

import com.example.afrina.core.authority.SocialPlatform
import com.example.afrina.core.videobehavior.CharacterBehaviorProfile
import com.example.afrina.core.videobehavior.CharacterSceneBehaviorPlan
import com.example.afrina.core.videobehavior.CreativeUseCase
import com.example.afrina.core.videobehavior.NeuroEmotionalBehaviorEngine
import com.example.afrina.core.videobehavior.ProviderBehaviorCompatibilityReport
import com.example.afrina.core.videobehavior.SceneStimulus
import com.example.afrina.core.videobehavior.StimulusKind
import com.example.afrina.core.videobehavior.TtsBehaviorSegmentSpec
import com.example.afrina.core.videobehavior.VeoBehaviorPromptSpec
import com.example.afrina.core.videobehavior.VideoProviderBehaviorMapper
import com.example.afrina.core.video.TimedSubtitleCue
import java.io.File
import java.util.UUID

/**
 * Production Creative Studio Director connecting:
 * User Brief -> Concept -> Script -> Scene Plan -> Character Definition
 * -> Emotional Behavior Plan -> Visual/Voice/Subtitle Specs -> Quality Control Checklist.
 *
 * Strictly separates:
 * - Central assistant adaptive learning (core/learning — NOT imported here!)
 * - Character neuro-emotional behavior (core/videobehavior)
 * - Video production orchestration (core/factory)
 */
enum class PipelineStageStatus {
    IMPLEMENTED_VERIFIED,
    IMPLEMENTED_NOT_VERIFIED,
    PARTIALLY_IMPLEMENTED,
    MISSING,
    BLOCKED,
}

data class NativeLanguagePreferences(
    val uiLanguage: String = "fa",
    val conversationLanguage: String = "fa",
    val contentLanguage: String = "fa",
    val voiceLanguage: String = "fa",
)

data class ProductionBriefRequest(
    val rawBrief: String,
    val isVoiceInput: Boolean = false,
    val targetAudience: String? = null,
    val objective: String? = null,
    val productName: String? = null,
    val preferredDurationSeconds: Int? = null,
    val preferredPlatform: SocialPlatform? = null,
    val characterProfile: CharacterBehaviorProfile = CharacterBehaviorProfile.EXPRESSIVE_PRESENTER,
    val languageCode: String = "fa",
    val languagePreferences: NativeLanguagePreferences = NativeLanguagePreferences(
        uiLanguage = languageCode,
        conversationLanguage = languageCode,
        contentLanguage = languageCode,
        voiceLanguage = languageCode,
    ),
)

data class DirectorSceneSpec(
    val sceneNumber: Int,
    val title: String,
    val startMs: Long,
    val durationMs: Long,
    val visualPrompt: String,
    val persianDialogueLine: String,
    val soundAndMusicNote: String,
    val stimulusKind: StimulusKind,
    val targetId: String?,
)

data class ProductionQualityControlReport(
    val characterConsistent: Boolean,
    val scriptToSceneConsistent: Boolean,
    val emotionalContinuityValid: Boolean,
    val voiceAndTimingReady: Boolean,
    val aspectRatioValid: Boolean,
    val outputFileVerified: Boolean,
    val blockingIssues: List<String>,
    val status: PipelineStageStatus,
)

data class DirectedVideoProductionPlan(
    val productionId: String,
    val title: String,
    val objective: String,
    val targetAudience: String,
    val creativeConcept: String,
    val deliverableType: ContentDeliverableType,
    val targetPlatform: SocialPlatform,
    val aspectRatio: String,
    val totalDurationSeconds: Int,
    val languageCode: String,
    val characterProfile: CharacterBehaviorProfile,
    val scenes: List<DirectorSceneSpec>,
    val behaviorPlan: CharacterSceneBehaviorPlan,
    val veoPromptSpec: VeoBehaviorPromptSpec,
    val ttsSegmentSpecs: List<TtsBehaviorSegmentSpec>,
    val subtitleCues: List<TimedSubtitleCue>,
    val providerReports: List<ProviderBehaviorCompatibilityReport>,
    val clarifyingQuestions: List<String>,
    val qualityControl: ProductionQualityControlReport,
    val actualVideoRendered: Boolean = false,
)

class ConversationalVideoDirector(
    private val behaviorEngine: NeuroEmotionalBehaviorEngine = NeuroEmotionalBehaviorEngine(),
    private val providerMapper: VideoProviderBehaviorMapper = VideoProviderBehaviorMapper(),
) {

    fun directProductionFromBrief(
        request: ProductionBriefRequest,
        vertexVeoGatewayConfigured: Boolean = false,
        firebaseBlazeConfigured: Boolean = false,
        androidTtsReady: Boolean = false,
        renderedOutputFile: File? = null,
    ): DirectedVideoProductionPlan {
        val parsed = VoiceTextContentCommandParser.parse(
            rawCommand = request.rawBrief,
            explicitPlatform = request.preferredPlatform,
            isVoiceInput = request.isVoiceInput,
        )

        val isShortAd = parsed.deliverableType == ContentDeliverableType.SALES_REEL_60S ||
            parsed.deliverableType == ContentDeliverableType.REEL ||
            parsed.deliverableType == ContentDeliverableType.STORY ||
            (request.preferredDurationSeconds ?: parsed.targetDurationSeconds) in 30..60

        val durationSeconds = (request.preferredDurationSeconds ?: if (isShortAd) {
            parsed.targetDurationSeconds.coerceIn(30, 60)
        } else {
            parsed.targetDurationSeconds.coerceIn(30, 300)
        })

        val contentLang = normalizeLang(request.languagePreferences.contentLanguage.ifBlank { request.languageCode })
        val objective = request.objective?.takeIf { it.isNotBlank() } ?: when (contentLang) {
            "en" -> if (isShortAd) "Fast product introduction, trust building, and clear CTA for ${request.productName ?: parsed.topic}" else "Structured educational storytelling about ${parsed.topic}"
            "ar" -> if (isShortAd) "تعريف سريع وبناء ثقة ودعوة واضحة لاتخاذ إجراء لـ ${request.productName ?: parsed.topic}" else "شرح تعليمي متكامل حول ${parsed.topic}"
            else -> if (isShortAd) "معرفی سریع، جلب اعتماد و دعوت به اقدام برای ${request.productName ?: parsed.topic}" else "آموزش و روایت منسجم درباره ${parsed.topic}"
        }
        val audience = request.targetAudience?.takeIf { it.isNotBlank() } ?: when (contentLang) {
            "en" -> "English-speaking social media viewers (${parsed.targetPlatform.displayNameEn})"
            "ar" -> "الجمهور الناطق بالعربية على منصات التواصل (${parsed.targetPlatform.displayNameEn})"
            else -> "مخاطبان فارسی‌زبان شبکه‌های اجتماعی (${parsed.targetPlatform.displayNameEn})"
        }
        val productLabel = request.productName?.takeIf { it.isNotBlank() } ?: parsed.topic

        val aspectRatio = when (parsed.targetPlatform) {
            SocialPlatform.INSTAGRAM -> "9:16"
            SocialPlatform.YOUTUBE -> if (parsed.deliverableType == ContentDeliverableType.YOUTUBE_SHORT) "9:16" else "16:9"
            SocialPlatform.TELEGRAM -> "9:16"
        }

        // Ask ONLY essential questions when critical info is missing (in native conversation language)
        val convLang = normalizeLang(request.languagePreferences.conversationLanguage.ifBlank { contentLang })
        val questions = buildList {
            if (request.targetAudience.isNullOrBlank()) {
                add(
                    when (convLang) {
                        "en" -> "Who is the exact target audience (age/profession) for this video?"
                        "ar" -> "من هو الجمهور المستهدف الدقيق لهذا الفيديو؟"
                        else -> "مخاطب هدف دقیق این ویدیو چه گروه سنی یا شغلی است؟"
                    }
                )
            }
            if (isShortAd && request.productName.isNullOrBlank() && parsed.topic.length < 4) {
                add(
                    when (convLang) {
                        "en" -> "What is the product name or core benefit to highlight in the first 10 seconds?"
                        "ar" -> "ما اسم المنتج أو الميزة الأساسية التي يجب إبرازها في أول 10 ثوانٍ؟"
                        else -> "نام دقیق محصول یا مزیت اصلی که باید در ۱۰ ثانیه اول برجسته شود چیست؟"
                    }
                )
            }
        }

        val scenes = buildScenesForDuration(
            productLabel = productLabel,
            durationSeconds = durationSeconds,
            isShortAd = isShortAd,
            aspectRatio = aspectRatio,
            languageCode = contentLang,
        )

        val stimuli = scenes.map { scene ->
            SceneStimulus(
                stimulusId = "scene-${scene.sceneNumber}",
                kind = scene.stimulusKind,
                description = scene.title,
                intensity = if (scene.sceneNumber == scenes.lastIndex + 1) 0.85 else 0.75,
                targetId = scene.targetId,
                dialogueLine = scene.persianDialogueLine,
                durationMs = scene.durationMs,
            )
        }

        val useCase = when {
            isShortAd && !request.productName.isNullOrBlank() -> CreativeUseCase.PRODUCT_PRESENTATION
            isShortAd -> CreativeUseCase.COMMERCIAL_AD
            parsed.toneDial < 0.35f -> CreativeUseCase.EDUCATIONAL_VIDEO
            else -> CreativeUseCase.STORYTELLING
        }

        val behaviorPlan = behaviorEngine.buildSceneBehaviorPlan(
            sceneTitle = "${parsed.topic} ($durationSeconds s)",
            useCase = useCase,
            profile = request.characterProfile,
            stimuli = stimuli,
        )

        val veoSpec = providerMapper.toVeoPromptSpec(behaviorPlan)
        val ttsSpecs = providerMapper.toTtsSegmentSpecs(behaviorPlan)
        val subtitleCues = providerMapper.toSubtitleCues(behaviorPlan)
        val providerReports = providerMapper.inspectCompatibilityMatrix(
            vertexVeoGatewayConfigured = vertexVeoGatewayConfigured,
            firebaseBlazeConfigured = firebaseBlazeConfigured,
            androidTtsReady = androidTtsReady,
        )

        val qc = evaluateQualityControl(
            scenes = scenes,
            behaviorPlan = behaviorPlan,
            subtitleCues = subtitleCues,
            aspectRatio = aspectRatio,
            renderedOutputFile = renderedOutputFile,
            vertexVeoGatewayConfigured = vertexVeoGatewayConfigured,
        )

        val concept = when (contentLang) {
            "en" -> if (isShortAd) {
                "Short ${durationSeconds}s commercial with fast visual hook, coherent character reaction, and clear CTA"
            } else {
                "${durationSeconds}s educational/storytelling video with calm pacing, emotional continuity, and timed subtitles"
            }
            "ar" -> if (isShortAd) {
                "إعلان قصير مدته $durationSeconds ثانية بخطاف بصري سريع وتفاعل طبيعي للشخصية ودعوة واضحة"
            } else {
                "فيديو تعليمي/قصصي مدته $durationSeconds ثانية بإيقاع هادئ وتواصل عاطفي متناسق وترجمة متزامنة"
            }
            else -> if (isShortAd) {
                "تبلیغ کوتاه $durationSeconds ثانیه‌ای با قلاب بصری سریع، واکنش واقعی کاراکتر و دعوت به اقدام شفاف"
            } else {
                "ویدیوی آموزشی/داستانی $durationSeconds ثانیه‌ای با ریتم آرام، تداوم احساسی و زیرنویس فارسی"
            }
        }

        return DirectedVideoProductionPlan(
            productionId = "prod-${UUID.randomUUID().toString().take(8)}",
            title = parsed.topic,
            objective = objective,
            targetAudience = audience,
            creativeConcept = concept,
            deliverableType = parsed.deliverableType,
            targetPlatform = parsed.targetPlatform,
            aspectRatio = aspectRatio,
            totalDurationSeconds = durationSeconds,
            languageCode = contentLang,
            characterProfile = request.characterProfile,
            scenes = scenes,
            behaviorPlan = behaviorPlan,
            veoPromptSpec = veoSpec,
            ttsSegmentSpecs = ttsSpecs,
            subtitleCues = subtitleCues,
            providerReports = providerReports,
            clarifyingQuestions = questions,
            qualityControl = qc,
            actualVideoRendered = qc.outputFileVerified,
        )
    }

    private fun normalizeLang(raw: String): String = when (raw.trim().lowercase().take(2)) {
        "en" -> "en"
        "ar" -> "ar"
        else -> "fa"
    }

    fun evaluateQualityControl(
        scenes: List<DirectorSceneSpec>,
        behaviorPlan: CharacterSceneBehaviorPlan,
        subtitleCues: List<TimedSubtitleCue>,
        aspectRatio: String,
        renderedOutputFile: File?,
        vertexVeoGatewayConfigured: Boolean,
    ): ProductionQualityControlReport {
        val characterConsistent = behaviorPlan.beats.all {
            it.characterId == behaviorPlan.characterProfile.characterId
        }
        val scriptToSceneConsistent = scenes.isNotEmpty() &&
            scenes.all { it.persianDialogueLine.isNotBlank() } &&
            subtitleCues.size == scenes.size
        val emotionalContinuityValid = behaviorPlan.coherentAcrossChannels
        val voiceAndTimingReady = subtitleCues.all { it.endTimeMs > it.startTimeMs }
        val aspectRatioValid = aspectRatio in setOf("9:16", "16:9", "1:1")
        val outputFileVerified = renderedOutputFile != null &&
            renderedOutputFile.exists() &&
            renderedOutputFile.isFile &&
            renderedOutputFile.length() > 1024L

        val blockers = buildList {
            if (!vertexVeoGatewayConfigured) {
                add("Vertex AI Veo OAuth2 backend gateway not configured for live generative video rendering.")
            }
            if (!outputFileVerified) {
                add("No verified final MP4 file present on disk yet; planning complete, live render pending provider/device execution.")
            }
        }
        val status = when {
            characterConsistent && scriptToSceneConsistent && emotionalContinuityValid &&
                voiceAndTimingReady && aspectRatioValid && outputFileVerified -> PipelineStageStatus.IMPLEMENTED_VERIFIED
            !vertexVeoGatewayConfigured && !outputFileVerified -> PipelineStageStatus.BLOCKED
            else -> PipelineStageStatus.IMPLEMENTED_NOT_VERIFIED
        }

        return ProductionQualityControlReport(
            characterConsistent = characterConsistent,
            scriptToSceneConsistent = scriptToSceneConsistent,
            emotionalContinuityValid = emotionalContinuityValid,
            voiceAndTimingReady = voiceAndTimingReady,
            aspectRatioValid = aspectRatioValid,
            outputFileVerified = outputFileVerified,
            blockingIssues = blockers,
            status = status,
        )
    }

    private fun buildScenesForDuration(
        productLabel: String,
        durationSeconds: Int,
        isShortAd: Boolean,
        aspectRatio: String,
        languageCode: String = "fa",
    ): List<DirectorSceneSpec> {
        val totalMs = durationSeconds * 1_000L
        return if (isShortAd) {
            val s1 = (totalMs * 0.25).toLong()
            val s2 = (totalMs * 0.25).toLong()
            val s3 = (totalMs * 0.25).toLong()
            val s4 = totalMs - s1 - s2 - s3
            val (t1, d1, m1, t2, d2, m2, t3, d3, m3, t4, d4, m4) = when (languageCode) {
                "en" -> NativeShortAdLines(
                    "Visual Hook & Reveal: $productLabel",
                    "Hold on — have you taken a real look at $productLabel yet?",
                    "Light attention-grabbing intro beat",
                    "Key Benefit Examination",
                    "It solves the exact bottleneck that used to slow your workflow down.",
                    "Warm, steady background groove",
                    "Trust & Clarity",
                    "Simple, transparent, and ready to use without unnecessary friction.",
                    "Softened rhythm with clear vocal presence",
                    "Clear Call to Action",
                    "Ready to try $productLabel today? Send a message and we will guide you.",
                    "Gentle closing swell with clean tail pause",
                )
                "ar" -> NativeShortAdLines(
                    "خطاف بصري وكشف $productLabel",
                    "انتظر لحظة! هل جرّبت $productLabel من قبل؟",
                    "إيقاع افتتاحي خفيف يجذب الانتباه",
                    "عرض الميزة الأساسية",
                    "يعالج تحديداً المشكلة التي كانت تستنزف وقتك كل يوم.",
                    "موسيقى خلفية دافئة ومتوازنة",
                    "بناء الثقة والوضوح",
                    "بسيط وشفاف وجاهز للاستخدام دون أي تعقيد إضافي.",
                    "هدوء الإيقاع مع وضوح كامل للصوت",
                    "دعوة واضحة لاتخاذ إجراء",
                    "إذا أردت تجربة $productLabel الآن، راسلنا وسنساعدك فوراً.",
                    "خاتمة لطيفة مع توقف نظيف في النهاية",
                )
                else -> NativeShortAdLines(
                    "قلاب بصری و مواجهه با $productLabel",
                    "یه لحظه صبر کن! تا حالا به «$productLabel» دقت کردی؟",
                    "ضرباهنگ شروع سبک و توجه برانگیز",
                    "بررسی مزیت کلیدی",
                    "دقیقاً همون مشکلی رو حل می‌کنه که همیشه وقتت رو می‌گرفت.",
                    "موزیک پس‌زمینه گرم و منظم",
                    "ایجاد اطمینان و رفع تردید",
                    "خیلی ساده، شفاف و آماده استفاده‌ست؛ بدون دردسر اضافه.",
                    "نرم شدن ریتم و شفافیت کامل صدا",
                    "دعوت به اقدام پایانی",
                    "اگر می‌خوای «$productLabel» رو همین الان امتحان کنی، پیام بده تا راهنماییت کنیم.",
                    "اوج ملایم پایانی و مکث تمیز انتها",
                )
            }
            listOf(
                DirectorSceneSpec(
                    sceneNumber = 1,
                    title = t1,
                    startMs = 0L,
                    durationMs = s1,
                    visualPrompt = "$aspectRatio framing: character notices $productLabel, curious gaze, natural studio light.",
                    persianDialogueLine = d1,
                    soundAndMusicNote = m1,
                    stimulusKind = StimulusKind.PRODUCT_REVEAL,
                    targetId = productLabel,
                ),
                DirectorSceneSpec(
                    sceneNumber = 2,
                    title = t2,
                    startMs = s1,
                    durationMs = s2,
                    visualPrompt = "$aspectRatio framing: closer angle, character examines $productLabel with growing interest.",
                    persianDialogueLine = d2,
                    soundAndMusicNote = m2,
                    stimulusKind = StimulusKind.POSITIVE_NEWS,
                    targetId = productLabel,
                ),
                DirectorSceneSpec(
                    sceneNumber = 3,
                    title = t3,
                    startMs = s1 + s2,
                    durationMs = s3,
                    visualPrompt = "$aspectRatio framing: relaxed smile, steady eye contact, calm posture.",
                    persianDialogueLine = d3,
                    soundAndMusicNote = m3,
                    stimulusKind = StimulusKind.PROBLEM_RESOLVED,
                    targetId = "camera",
                ),
                DirectorSceneSpec(
                    sceneNumber = 4,
                    title = t4,
                    startMs = s1 + s2 + s3,
                    durationMs = s4,
                    visualPrompt = "$aspectRatio framing: confident open posture, warm direct eye contact toward camera.",
                    persianDialogueLine = d4,
                    soundAndMusicNote = m4,
                    stimulusKind = StimulusKind.CALL_TO_ACTION,
                    targetId = "camera",
                ),
            )
        } else {
            val seg = totalMs / 3L
            val lines = when (languageCode) {
                "en" -> listOf(
                    Triple("Opening & Topic: $productLabel", "Today we walk through $productLabel step by step with clarity.", "Calm educational bed"),
                    Triple("Core Breakdown", "The key principle is evaluating real evidence and practical fit before deciding.", "Focused narration clarity"),
                    Triple("Closing Summary", "With this structured workflow, your results stay reliable and repeatable.", "Clean professional close"),
                )
                "ar" -> listOf(
                    Triple("مقدمة وطرح موضوع $productLabel", "اليوم نشرح موضوع $productLabel خطوة بخطوة وبأسلوب واضح.", "موسيقى تعليمية هادئة"),
                    Triple("الشرح الأساسي والنقاط المهمة", "المبدأ الأهم هو التحقق من الأدلة والجدوى العملية قبل القرار.", "تركيز كامل على التعليق الصوتي"),
                    Triple("الخلاصة النهائية", "بهذا الأسلوب المنظم، تصبح نتائجك أكثر موثوقية وقابلية للتكرار.", "نهاية هادئة ومهنية"),
                )
                else -> listOf(
                    Triple("شروع و طرح موضوع $productLabel", "امروز قدم‌به‌قدم موضوع «$productLabel» رو ساده و دقیق بررسی می‌کنیم.", "موسیقی آرام آموزشی"),
                    Triple("توضیح اصلی و نکات کلیدی", "نکته مهم اینه که قبل از تصمیم، شواهد و کاربرد واقعی رو بسنجی.", "تمرکز کامل روی گویندگی"),
                    Triple("جمع‌بندی نهایی", "با این روش، انتخابت مطمئن‌تر و قابل تکرارتر میشه.", "پایان آرام و حرفه‌ای"),
                )
            }
            listOf(
                DirectorSceneSpec(
                    sceneNumber = 1,
                    title = lines[0].first,
                    startMs = 0L,
                    durationMs = seg,
                    visualPrompt = "$aspectRatio framing: calm educator greets viewer and introduces $productLabel.",
                    persianDialogueLine = lines[0].second,
                    soundAndMusicNote = lines[0].third,
                    stimulusKind = StimulusKind.ENVIRONMENTAL_CHANGE,
                    targetId = "camera",
                ),
                DirectorSceneSpec(
                    sceneNumber = 2,
                    title = lines[1].first,
                    startMs = seg,
                    durationMs = seg,
                    visualPrompt = "$aspectRatio framing: attentive forward posture, clear hand explanation gesture.",
                    persianDialogueLine = lines[1].second,
                    soundAndMusicNote = lines[1].third,
                    stimulusKind = StimulusKind.DIRECT_DIALOGUE,
                    targetId = "camera",
                ),
                DirectorSceneSpec(
                    sceneNumber = 3,
                    title = lines[2].first,
                    startMs = seg * 2L,
                    durationMs = totalMs - (seg * 2L),
                    visualPrompt = "$aspectRatio framing: confident reassuring finish toward camera.",
                    persianDialogueLine = lines[2].second,
                    soundAndMusicNote = lines[2].third,
                    stimulusKind = StimulusKind.CALL_TO_ACTION,
                    targetId = "camera",
                ),
            )
        }
    }

    private data class NativeShortAdLines(
        val t1: String, val d1: String, val m1: String,
        val t2: String, val d2: String, val m2: String,
        val t3: String, val d3: String, val m3: String,
        val t4: String, val d4: String, val m4: String,
    )
}
