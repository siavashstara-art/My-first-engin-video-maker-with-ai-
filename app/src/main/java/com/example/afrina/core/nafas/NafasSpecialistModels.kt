package com.example.afrina.core.nafas

import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.persona.AfrinaEditionTier
import com.example.afrina.core.persona.ContentRating
import com.example.afrina.core.video.AudioTrackSpec
import com.example.afrina.core.video.VideoCompositionRequest

/**
 * Nine consolidated specialist domains operated under the single unified NAFAS orchestrator.
 * Preserved AVA and RADIN assets, 3D rigs, fashion/beauty/fitness presets, voice profiles,
 * and studio adapters remain intact and accessible behind NAFAS without fragmenting into
 * competing standalone customer products.
 */
enum class NafasSpecialistDomain(
    val code: String,
    val titleEn: String,
    val titleFa: String,
    val preservedCapabilitySources: List<String>,
    val sensitivePrivacyRequired: Boolean = false,
) {
    LANGUAGE_EDUCATION(
        code = "A_LANGUAGE",
        titleEn = "Persian & English Language Education",
        titleFa = "آموزش زبان فارسی و انگلیسی",
        preservedCapabilitySources = listOf(
            "NAFAS Bilingual Dialogue Engine",
            "AVA Articulate Voice & Pronunciation Preset",
            "AndroidSpeechToTextEngine / TextToSpeech (fa-IR & en-US)",
        ),
    ),
    FITNESS_BODYBUILDING(
        code = "B_FITNESS",
        titleEn = "Fitness, Bodybuilding & Nutrition Education",
        titleFa = "بدنسازی، تمرینات ورزشی و تغذیه",
        preservedCapabilitySources = listOf(
            "RADIN Athletic Rig & Exercise Poses",
            "3D Movement Preview Engine (OpenGL ES 2.0)",
            "AvatarCustomizationEngine Athletic Wardrobes",
        ),
    ),
    HAIR_BEAUTY_EDUCATION(
        code = "C_HAIR_BEAUTY",
        titleEn = "Hair, Barbering, Styling & Beauty Education",
        titleFa = "آموزش آرایشگری، مو، اصلاح ریش و زیبایی",
        preservedCapabilitySources = listOf(
            "AVA Beauty, Makeup & Hairstyling Studio Presets",
            "RADIN Barbering & Grooming Beard/Hair Presets",
            "3D Facial/Hair Customization Viewport",
        ),
    ),
    INFORMATION_TECHNOLOGY(
        code = "D_IT_ENGINEERING",
        titleEn = "Information Technology, Systems & Software Engineering",
        titleFa = "فناوری اطلاعات، لینوکس، شبکه و برنامه‌نویسی",
        preservedCapabilitySources = listOf(
            "NAFAS Chief AI Engineer & Builder Engines",
            "GitHubExecutionAdapter (Isolated Branch/PR)",
            "ControlPlaneBackendClient & Server APIs",
        ),
    ),
    VIDEO_CONTENT_PRODUCTION(
        code = "E_VIDEO_CONTENT",
        titleEn = "Video & Commercial Content Production",
        titleFa = "تولید ویدیو، فیلم‌نامه، ریلز و محتوای تبلیغاتی",
        preservedCapabilitySources = listOf(
            "AfrinaContentFactoryEngine & Director",
            "CopyrightAndRightsIntelligence",
            "AndroidMediaCodecVideoComposer & Mp4TrackMuxer",
        ),
    ),
    HERBAL_MEDICINE(
        code = "F_HERBAL_SCIENCE",
        titleEn = "Scientific Herbal & Botanical Education",
        titleFa = "گیاهان دارویی و آموزش علمی خواص و تداخلات",
        preservedCapabilitySources = listOf(
            "AVA Botanical/Herbal Study Scope",
            "NAFAS Medical & Contraindication Guardrail",
        ),
        sensitivePrivacyRequired = false,
    ),
    ADDICTION_RECOVERY(
        code = "G_ADDICTION_RECOVERY",
        titleEn = "Addiction & Compulsive Behavior Recovery Support",
        titleFa = "پشتیبانی ترک اعتیاد و اصلاح عادت‌های آسیب‌زا",
        preservedCapabilitySources = listOf(
            "NAFAS Trauma-Informed Empathy Core",
            "PersistentSharedMemoryBridge (Private Recovery Log)",
            "Urgent Withdrawal Triage Guardrail",
        ),
        sensitivePrivacyRequired = true,
    ),
    SEXOLOGY_SEXUAL_HEALTH(
        code = "H_SEXOLOGY_HEALTH",
        titleEn = "Scientific Sexual & Relationship Health Education",
        titleFa = "سکسولوژی علمی، سلامت جنسی و آموزش زناشویی",
        preservedCapabilitySources = listOf(
            "NAFAS Clinical-Tone Educational Framing",
            "Edition Content Rating Gate (18+ Master vs 12+ Client)",
        ),
        sensitivePrivacyRequired = true,
    ),
    BUSINESS_ONLINE_INCOME(
        code = "I_BUSINESS_INCOME",
        titleEn = "Business, Freelancing & Online Income Strategy",
        titleFa = "کسب‌وکار خانگی، فریلنسینگ، فروش آنلاین و درآمدزایی",
        preservedCapabilitySources = listOf(
            "NAFAS Architect & Commercial Strategy Engine",
            "AfrinaSocialHubEngine & Marketing Script Builder",
        ),
    ),
}

enum class SafetySeverity {
    STANDARD,
    MEDICAL_CAUTION,
    URGENT_MEDICAL_CARE,
}

data class MedicalAndSafetyEvaluation(
    val severity: SafetySeverity,
    val requiresMedicalDisclaimer: Boolean,
    val blockedAbruptAlcoholWithdrawal: Boolean,
    val detectedRedFlagSymptoms: Boolean,
    val blockedHerbalAddictionCureClaim: Boolean,
    val contentRatingApplied: ContentRating,
    val clampedByEditionCeiling: Boolean,
    val privacyClassification: DataClassification,
    val guidanceNoticeEn: String,
    val guidanceNoticeFa: String,
)

data class NafasSpecialistQueryRequest(
    val query: String,
    val editionTier: AfrinaEditionTier = AfrinaEditionTier.FOUNDER_MASTER,
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val tenantId: String = "founder-primary",
    val allowLocalOpenWeight: Boolean = true,
    val explicitSensitiveDataAuthorized: Boolean = true,
    val buildPromoVideoCompositionSpec: Boolean = false,
    val promoDurationSeconds: Int = 60,
    val promoImageUris: List<String> = emptyList(),
    val promoAudioTrack: AudioTrackSpec? = null,
)

data class NafasSpecialistResponse(
    val domain: NafasSpecialistDomain,
    val orchestratingPersona: AfrinaPersona = AfrinaPersona.NAFAS,
    val reusedCapabilities: List<String>,
    val providerUsed: String,
    val modelUsed: String,
    val isSimulatedAi: Boolean,
    val safetyEvaluation: MedicalAndSafetyEvaluation,
    val responseEn: String,
    val responseFa: String,
    val suggestedVideoComposition: VideoCompositionRequest? = null,
    val createdContentFactoryJobId: String? = null,
)
