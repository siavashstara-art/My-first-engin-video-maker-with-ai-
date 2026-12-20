package com.example.afrina.core.videobehavior

import com.example.afrina.core.avatar3d.AvatarRigPose
import com.example.afrina.core.cloudvideo.CloudVideoLimits
import com.example.afrina.core.cloudvideo.DEFAULT_CLOUD_VIDEO_MODEL_ID
import com.example.afrina.core.cloudvideo.OFFICIAL_VERTEX_VEO_MODELS
import com.example.afrina.core.video.TimedSubtitleCue
import kotlin.math.sin

enum class BehaviorSupportLevel {
    DIRECT_NATIVE_CONTROL,
    PROMPT_GUIDED_ONLY,
    PARTIAL_PARAMETER_CONTROL,
    STATIC_KEYFRAME_ONLY,
    UNSUPPORTED,
}

enum class BehaviorChannel {
    FACIAL_DYNAMICS,
    GAZE_DYNAMICS,
    VOCAL_DYNAMICS,
    RESPIRATORY_DYNAMICS,
    BODY_AND_GESTURE,
    MULTI_CHARACTER_INTERACTION,
}

data class ProviderBehaviorCompatibilityReport(
    val providerId: String,
    val displayName: String,
    val runtimeCurrentlyReady: Boolean,
    val supportLevel: BehaviorSupportLevel,
    val supportedChannels: Set<BehaviorChannel>,
    val unsupportedChannels: Set<BehaviorChannel>,
    val limitations: List<String>,
    val recommendedFallback: String,
    val actualVideoGenerated: Boolean = false,
)

data class VeoBehaviorPromptSpec(
    val modelId: String,
    val prompt: String,
    val motionGuidance: String,
    val styleGuidance: String,
    val requestedDurationSeconds: Int,
    val supportedByModelDuration: Boolean,
)

data class TtsBehaviorSegmentSpec(
    val beatId: String,
    val textToSpeak: String,
    val pitch: Float,
    val speechRate: Float,
    val whisperSupported: Boolean = false,
    val voiceTremorSupported: Boolean = false,
    val sighSynthesisSupported: Boolean = false,
    val fallbackNote: String,
)

/**
 * Truthfully maps a [CharacterSceneBehaviorPlan] to the real video, 3D avatar, image,
 * and TTS providers actually present in this AFRINA codebase.
 * Never claims that generating a behavior plan equals rendering an animated video.
 */
class VideoProviderBehaviorMapper {

    fun inspectCompatibilityMatrix(
        vertexVeoGatewayConfigured: Boolean = false,
        firebaseBlazeConfigured: Boolean = false,
        androidTtsReady: Boolean = false,
    ): List<ProviderBehaviorCompatibilityReport> = listOf(
        ProviderBehaviorCompatibilityReport(
            providerId = "google-vertex-ai-veo",
            displayName = "Google Vertex AI (Veo)",
            runtimeCurrentlyReady = vertexVeoGatewayConfigured,
            supportLevel = BehaviorSupportLevel.PROMPT_GUIDED_ONLY,
            supportedChannels = setOf(
                BehaviorChannel.FACIAL_DYNAMICS,
                BehaviorChannel.GAZE_DYNAMICS,
                BehaviorChannel.RESPIRATORY_DYNAMICS,
                BehaviorChannel.BODY_AND_GESTURE,
                BehaviorChannel.MULTI_CHARACTER_INTERACTION,
            ),
            unsupportedChannels = setOf(BehaviorChannel.VOCAL_DYNAMICS),
            limitations = listOf(
                "Prompt-guided only: no structured facial blendshape, AU, or frame-locked gaze API.",
                "Veo models support 5-8s clips; longer plans must be split into multiple shots.",
                "Live execution requires the Ktor backend OAuth2 service-account gateway (not bundled inside the APK).",
                "No direct control over voice tremor, whispering, or breath-synced TTS.",
            ),
            recommendedFallback = "Split timeline into 5-8s shots using toVeoPromptSpec(); pair with AndroidMediaCodecVideoComposer + AndroidTextToSpeechOutputPort if backend gateway is unavailable.",
            actualVideoGenerated = false,
        ),
        ProviderBehaviorCompatibilityReport(
            providerId = "local-3d-procedural-rig",
            displayName = "Local OpenGL ES 3D Avatar Rig (Procedural3DAvatarRigBuilder)",
            runtimeCurrentlyReady = true,
            supportLevel = BehaviorSupportLevel.PARTIAL_PARAMETER_CONTROL,
            supportedChannels = setOf(
                BehaviorChannel.BODY_AND_GESTURE,
                BehaviorChannel.RESPIRATORY_DYNAMICS,
                BehaviorChannel.MULTI_CHARACTER_INTERACTION,
            ),
            unsupportedChannels = setOf(
                BehaviorChannel.FACIAL_DYNAMICS,
                BehaviorChannel.GAZE_DYNAMICS,
                BehaviorChannel.VOCAL_DYNAMICS,
            ),
            limitations = listOf(
                "Drives torso tilt/twist, head nod/turn, shoulder/elbow gestures, and chest breathScaleXZ directly.",
                "No facial morph targets/blendshapes (no smile, frown, brow, eyelid, or pupil geometry control yet).",
                "No finger articulation or lip-sync viseme animation.",
            ),
            recommendedFallback = "Use toAvatarRigPose() for real-time 3D posture/head/breathing preview and pair with AndroidTextToSpeechOutputPort for spoken lines.",
            actualVideoGenerated = false,
        ),
        ProviderBehaviorCompatibilityReport(
            providerId = "android-system-tts",
            displayName = "Android TextToSpeech (AndroidTextToSpeechOutputPort)",
            runtimeCurrentlyReady = androidTtsReady,
            supportLevel = BehaviorSupportLevel.PARTIAL_PARAMETER_CONTROL,
            supportedChannels = setOf(BehaviorChannel.VOCAL_DYNAMICS),
            unsupportedChannels = setOf(
                BehaviorChannel.FACIAL_DYNAMICS,
                BehaviorChannel.GAZE_DYNAMICS,
                BehaviorChannel.RESPIRATORY_DYNAMICS,
                BehaviorChannel.BODY_AND_GESTURE,
                BehaviorChannel.MULTI_CHARACTER_INTERACTION,
            ),
            limitations = listOf(
                "Only global utterance-level pitch (0.6..1.5) and speechRate (0.6..1.8) are supported.",
                "Does NOT support true whispering, voice tremor, mid-sentence emotional contour, or sigh audio synthesis.",
            ),
            recommendedFallback = "Use toTtsSegmentSpec() with punctuation/ellipsis pauses as an explicit approximation for hesitations.",
            actualVideoGenerated = false,
        ),
        ProviderBehaviorCompatibilityReport(
            providerId = "local-mediacodec-composer",
            displayName = "Android MediaCodec H.264/AAC Composer (Local MP4)",
            runtimeCurrentlyReady = true,
            supportLevel = BehaviorSupportLevel.STATIC_KEYFRAME_ONLY,
            supportedChannels = emptySet(),
            unsupportedChannels = BehaviorChannel.entries.toSet(),
            limitations = listOf(
                "Assembles still images, transitions, timed subtitle cues, and audio into a verified MP4.",
                "Does NOT synthesize facial motion, eye movement, breathing animation, or skeletal gestures.",
            ),
            recommendedFallback = "Generate per-beat emotional keyframe images, attach audio track, and export via AndroidMediaCodecVideoComposer using toSubtitleCues().",
            actualVideoGenerated = false,
        ),
        ProviderBehaviorCompatibilityReport(
            providerId = "firebase-ai-logic-gemini",
            displayName = "Firebase AI Logic (Gemini Image)",
            runtimeCurrentlyReady = firebaseBlazeConfigured,
            supportLevel = BehaviorSupportLevel.STATIC_KEYFRAME_ONLY,
            supportedChannels = setOf(
                BehaviorChannel.FACIAL_DYNAMICS,
                BehaviorChannel.GAZE_DYNAMICS,
                BehaviorChannel.BODY_AND_GESTURE,
            ),
            unsupportedChannels = setOf(
                BehaviorChannel.VOCAL_DYNAMICS,
                BehaviorChannel.RESPIRATORY_DYNAMICS,
                BehaviorChannel.MULTI_CHARACTER_INTERACTION,
            ),
            limitations = listOf(
                "Produces static keyframe images only (no temporal video animation or audio).",
                "Live calls require an active Firebase Blaze billing plan.",
            ),
            recommendedFallback = "Use prompt descriptions per beat to create keyframe stills, then sequence them with AndroidMediaCodecVideoComposer.",
            actualVideoGenerated = false,
        ),
    )

    /**
     * Real bridge to [AvatarRigPose] in Procedural3DAvatarRigBuilder.kt.
     * Maps posture, head nod/turn, gesture shoulders/elbows, and chest breathScaleXZ directly.
     */
    fun toAvatarRigPose(beat: SceneBehaviorBeat, elapsedSec: Float): AvatarRigPose {
        val freq = (beat.respiratory.breathsPerMinute / 60f) * (2f * Math.PI.toFloat())
        val breathWave = sin(elapsedSec * freq)
        val breathAmp = (beat.respiratory.chestExpansionScale - 1.0f).coerceIn(0.005f, 0.045f)
        val gestureScale = beat.body.gestureAmplitude.toFloat().coerceIn(0.1f, 1.0f)

        val (lShoulderX, lElbowX, rShoulderX, rElbowX) = when (beat.body.handGesture) {
            HandGestureKind.EXAMINE_OBJECT -> Quad(-35f * gestureScale, -55f * gestureScale, -22f * gestureScale, -40f * gestureScale)
            HandGestureKind.POINT_TO_TARGET -> Quad(-6f, -10f, -52f * gestureScale, -28f * gestureScale)
            HandGestureKind.PRESENT_BENEFITS -> Quad(-28f * gestureScale, -42f * gestureScale, -32f * gestureScale, -45f * gestureScale)
            HandGestureKind.DEFENSIVE_RAISE -> Quad(-72f * gestureScale, -85f * gestureScale, -72f * gestureScale, -85f * gestureScale)
            HandGestureKind.REASSURING_CHEST_TOUCH -> Quad(-10f, -12f, -44f * gestureScale, -88f * gestureScale)
            HandGestureKind.SUBTLE_OPEN_PALM -> Quad(-18f * gestureScale, -30f * gestureScale, -22f * gestureScale, -34f * gestureScale)
            HandGestureKind.HESITANT_SELF_ADJUST -> Quad(-12f, -20f, -38f * gestureScale, -72f * gestureScale)
            HandGestureKind.NONE -> Quad(0f, -8f, 0f, -8f)
        }
        val shoulderLift = (beat.body.shoulderTension * 8.0).toFloat()

        return AvatarRigPose(
            rootOffsetY = breathWave * 0.006f,
            rootYawDeg = beat.body.bodyOrientationDeg,
            torsoTiltXDeg = beat.body.torsoTiltXDeg,
            torsoTwistYDeg = beat.body.torsoTwistYDeg,
            headNodXDeg = beat.body.headNodXDeg + breathWave * 1.1f,
            headTurnYDeg = beat.body.headTurnYDeg,
            leftShoulderXDeg = lShoulderX,
            leftShoulderZDeg = 10f + shoulderLift,
            leftElbowXDeg = lElbowX,
            rightShoulderXDeg = rShoulderX,
            rightShoulderZDeg = -10f - shoulderLift,
            rightElbowXDeg = rElbowX,
            breathScaleXZ = 1.0f + breathWave * breathAmp,
        )
    }

    /**
     * Converts a behavior plan into a validated prompt spec respecting [CloudVideoLimits].
     */
    fun toVeoPromptSpec(
        plan: CharacterSceneBehaviorPlan,
        modelId: String = DEFAULT_CLOUD_VIDEO_MODEL_ID,
    ): VeoBehaviorPromptSpec {
        val modelSpec = OFFICIAL_VERTEX_VEO_MODELS.firstOrNull { it.modelId == modelId }
        val durationSec = ((plan.totalDurationMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        val supportedDuration = modelSpec?.supportedDurationsSeconds?.contains(durationSec) == true
        val clampedDuration = if (modelSpec != null) {
            modelSpec.supportedDurationsSeconds.minByOrNull { kotlin.math.abs(it - durationSec) } ?: durationSec
        } else {
            durationSec
        }

        val beatLines = plan.beats.joinToString(" ") { b ->
            val tSec = b.startMs / 1000.0
            "[${"%.1f".format(tSec)}s] ${b.emotionalTransition.fromEmotion}->${b.finalState.emotion}: " +
                "face=${b.facial.microExpression}(smile=${"%.2f".format(b.facial.smileIntensity)},browRaise=${"%.2f".format(b.facial.eyebrowRaise)}), " +
                "gaze=${b.gaze.gazeTarget}(contact=${"%.2f".format(b.gaze.eyeContactStrength)}), " +
                "breath=${b.respiratory.breathsPerMinute}bpm${if (b.respiratory.hasSigh) "+sigh" else ""}, " +
                "posture=${b.body.posture}, gesture=${b.body.handGesture}."
        }
        val prompt = "${plan.sceneTitle} (${plan.useCase}). Character: ${plan.characterProfile.displayName}. $beatLines"
            .take(CloudVideoLimits.MAX_PROMPT_LENGTH)
        val motion = "Coherent transitions: ${plan.beats.joinToString(" -> ") { it.finalState.emotion.name.lowercase() }}; natural breathing and gaze shifts."
            .take(CloudVideoLimits.MAX_GUIDANCE_LENGTH)
        val style = "Realistic human-inspired cinematic performance for ${plan.useCase.name.lowercase().replace('_', ' ')}."
            .take(CloudVideoLimits.MAX_GUIDANCE_LENGTH)

        return VeoBehaviorPromptSpec(
            modelId = modelId,
            prompt = prompt,
            motionGuidance = motion,
            styleGuidance = style,
            requestedDurationSeconds = clampedDuration,
            supportedByModelDuration = supportedDuration,
        )
    }

    /**
     * Maps VocalDynamics to real AndroidTextToSpeechOutputPort pitch/rate clamps (0.6..1.5 / 0.6..1.8).
     */
    fun toTtsSegmentSpecs(plan: CharacterSceneBehaviorPlan): List<TtsBehaviorSegmentSpec> =
        plan.beats.mapNotNull { beat ->
            val text = beat.dialogueText?.trim().takeIf { !it.isNullOrBlank() } ?: return@mapNotNull null
            val annotatedText = if (beat.vocal.hesitationCount > 0) {
                "... $text"
            } else {
                text
            }
            val notes = buildList {
                if (beat.vocal.deliveryStyle == VocalDeliveryStyle.WHISPERING) add("whisper unsupported by Android TTS")
                if (beat.vocal.voiceTremor > 0.05) add("voice tremor unsupported by Android TTS")
                if (beat.respiratory.hasSigh) add("sigh audio synthesis unsupported by Android TTS")
                if (beat.vocal.hasLaughter) add("natural laughter synthesis unsupported by Android TTS")
                if (beat.vocal.hasCrying) add("natural crying/sob synthesis unsupported by Android TTS")
            }
            TtsBehaviorSegmentSpec(
                beatId = beat.beatId,
                textToSpeak = annotatedText,
                pitch = (1.0 + beat.vocal.pitchShift).toFloat().coerceIn(0.6f, 1.5f),
                speechRate = beat.vocal.speakingRateMultiplier.toFloat().coerceIn(0.6f, 1.8f),
                whisperSupported = false,
                voiceTremorSupported = false,
                sighSynthesisSupported = false,
                fallbackNote = if (notes.isEmpty()) {
                    "Mapped to utterance pitch and speechRate only."
                } else {
                    "Pitch/rate applied; limitations: ${notes.joinToString("; ")}."
                },
            )
        }

    /**
     * Maps scene beats with dialogue into real [TimedSubtitleCue] objects for AndroidMediaCodecVideoComposer.
     */
    fun toSubtitleCues(plan: CharacterSceneBehaviorPlan): List<TimedSubtitleCue> =
        plan.beats.mapNotNull { beat ->
            val line = beat.dialogueText?.trim().takeIf { !it.isNullOrBlank() } ?: return@mapNotNull null
            TimedSubtitleCue(
                id = "vb-${beat.beatId}",
                text = line,
                startTimeMs = beat.startMs,
                endTimeMs = (beat.startMs + beat.durationMs - 60L).coerceAtLeast(beat.startMs + 300L),
            )
        }

    private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)
}
