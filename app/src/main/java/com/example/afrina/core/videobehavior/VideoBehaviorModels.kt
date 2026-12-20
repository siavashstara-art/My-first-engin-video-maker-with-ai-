package com.example.afrina.core.videobehavior

internal fun Double.safeFiniteIn(min: Double, max: Double, fallback: Double): Double =
    if (this.isFinite()) this.coerceIn(min, max) else fallback.coerceIn(min, max)

internal fun Float.safeFiniteIn(min: Float, max: Float, fallback: Float): Float =
    if (this.isFinite()) this.coerceIn(min, max) else fallback.coerceIn(min, max)

/**
 * Exclusive computational behavior models for AI-generated VIDEO CHARACTERS and creative production.
 * Intentionally isolated from AFRINA's central assistant, memory, and adaptive learning systems.
 */
enum class CharacterEmotion {
    NEUTRAL,
    JOY,
    HAPPINESS,
    EXCITEMENT,
    CURIOSITY,
    INTEREST,
    SURPRISE,
    CONFIDENCE,
    RELIEF,
    TENDERNESS,
    LONGING,
    SHYNESS,
    EMPATHY,
    CONFUSION,
    HESITATION,
    ANXIETY,
    FEAR,
    DEFENSIVE_ALERT,
    ANGER,
    FRUSTRATION,
    SADNESS,
}

enum class SocialIntention {
    OBSERVE,
    ENGAGE,
    EXPLAIN,
    PERSUADE,
    REASSURE,
    PROTECT,
    LISTEN,
    WITHDRAW,
}

enum class StimulusKind {
    PRODUCT_REVEAL,
    UNEXPECTED_EVENT,
    AMBIGUOUS_INFORMATION,
    THREAT_OR_RISK,
    PROBLEM_RESOLVED,
    POSITIVE_NEWS,
    DIRECT_DIALOGUE,
    OTHER_CHARACTER_EMOTION,
    ENVIRONMENTAL_CHANGE,
    CALL_TO_ACTION,
    COMPLIMENT_OR_AFFECTION,
    LOSS_OR_DISTANCE,
    OBSTACLE_OR_CONFLICT,
    SOCIAL_SPOTLIGHT,
}

enum class VocalDeliveryStyle {
    NORMAL,
    WHISPERING,
    EXCITED,
    RESTRAINED,
    WARM_CONFIDENT,
    HESITANT,
}

enum class PostureKind {
    RELAXED_NEUTRAL,
    LEAN_FORWARD_ATTENTIVE,
    OPEN_CONFIDENT,
    CLOSED_DEFENSIVE,
    SLIGHT_RECOIL,
    CALM_EXHALED,
}

enum class HandGestureKind {
    NONE,
    SUBTLE_OPEN_PALM,
    POINT_TO_TARGET,
    EXAMINE_OBJECT,
    PRESENT_BENEFITS,
    DEFENSIVE_RAISE,
    REASSURING_CHEST_TOUCH,
    HESITANT_SELF_ADJUST,
}

enum class CreativeUseCase {
    COMMERCIAL_AD,
    PRODUCT_PRESENTATION,
    EDUCATIONAL_VIDEO,
    STORYTELLING,
    DIALOGUE_SCENE,
    CHARACTER_SHORT,
    SOCIAL_MEDIA_CONTENT,
}

/**
 * Structured computational emotional state for a video character.
 * Not a biological claim; used solely for coherent audiovisual performance planning.
 */
data class CharacterEmotionalState(
    val emotion: CharacterEmotion = CharacterEmotion.NEUTRAL,
    val intensity: Double = 0.25,
    val valence: Double = 0.05,
    val arousal: Double = 0.25,
    val confidence: Double = 0.65,
    val attention: Double = 0.55,
    val socialIntention: SocialIntention = SocialIntention.OBSERVE,
    val stressLevel: Double = 0.15,
    val transitionProgress: Double = 1.0,
    val recoveryFactor: Double = 0.50,
) {
    fun clamped(): CharacterEmotionalState = copy(
        intensity = intensity.safeFiniteIn(0.0, 1.0, 0.25),
        valence = valence.safeFiniteIn(-1.0, 1.0, 0.0),
        arousal = arousal.safeFiniteIn(0.0, 1.0, 0.25),
        confidence = confidence.safeFiniteIn(0.0, 1.0, 0.65),
        attention = attention.safeFiniteIn(0.0, 1.0, 0.55),
        stressLevel = stressLevel.safeFiniteIn(0.0, 1.0, 0.15),
        transitionProgress = transitionProgress.safeFiniteIn(0.0, 1.0, 1.0),
        recoveryFactor = recoveryFactor.safeFiniteIn(0.0, 1.0, 0.50),
    )
}

/**
 * Individual behavioral baseline so video characters react distinctly to the same event.
 */
data class CharacterBehaviorProfile(
    val characterId: String,
    val displayName: String,
    val expressiveness: Double = 0.65,
    val emotionalSensitivity: Double = 0.60,
    val gestureFrequency: Double = 0.55,
    val eyeContactPreference: Double = 0.70,
    val speakingRhythmBaseline: Double = 1.0,
    val behavioralRestraint: Double = 0.35,
    val recoverySpeed: Double = 0.55,
) {
    fun clamped(): CharacterBehaviorProfile = copy(
        expressiveness = expressiveness.safeFiniteIn(0.0, 1.0, 0.65),
        emotionalSensitivity = emotionalSensitivity.safeFiniteIn(0.0, 1.0, 0.60),
        gestureFrequency = gestureFrequency.safeFiniteIn(0.0, 1.0, 0.55),
        eyeContactPreference = eyeContactPreference.safeFiniteIn(0.0, 1.0, 0.70),
        speakingRhythmBaseline = speakingRhythmBaseline.safeFiniteIn(0.65, 1.45, 1.0),
        behavioralRestraint = behavioralRestraint.safeFiniteIn(0.0, 1.0, 0.35),
        recoverySpeed = recoverySpeed.safeFiniteIn(0.1, 1.0, 0.55),
    )

    companion object {
        val EXPRESSIVE_PRESENTER = CharacterBehaviorProfile(
            characterId = "char_presenter_expressive",
            displayName = "Expressive Commercial Presenter",
            expressiveness = 0.88,
            emotionalSensitivity = 0.75,
            gestureFrequency = 0.82,
            eyeContactPreference = 0.88,
            speakingRhythmBaseline = 1.06,
            behavioralRestraint = 0.18,
            recoverySpeed = 0.72,
        )
        val CALM_EDUCATOR = CharacterBehaviorProfile(
            characterId = "char_educator_calm",
            displayName = "Calm Educator",
            expressiveness = 0.58,
            emotionalSensitivity = 0.48,
            gestureFrequency = 0.46,
            eyeContactPreference = 0.80,
            speakingRhythmBaseline = 0.94,
            behavioralRestraint = 0.52,
            recoverySpeed = 0.78,
        )
        val RESERVED_SPECIALIST = CharacterBehaviorProfile(
            characterId = "char_specialist_reserved",
            displayName = "Reserved Technical Specialist",
            expressiveness = 0.35,
            emotionalSensitivity = 0.35,
            gestureFrequency = 0.28,
            eyeContactPreference = 0.62,
            speakingRhythmBaseline = 0.92,
            behavioralRestraint = 0.75,
            recoverySpeed = 0.82,
        )
        val ENERGETIC_STORYTELLER = CharacterBehaviorProfile(
            characterId = "char_storyteller_dynamic",
            displayName = "Dynamic Storyteller",
            expressiveness = 0.92,
            emotionalSensitivity = 0.84,
            gestureFrequency = 0.86,
            eyeContactPreference = 0.74,
            speakingRhythmBaseline = 1.12,
            behavioralRestraint = 0.15,
            recoverySpeed = 0.60,
        )
    }
}

data class SceneStimulus(
    val stimulusId: String,
    val kind: StimulusKind,
    val description: String,
    val intensity: Double = 0.75,
    val targetId: String? = null,
    val dialogueLine: String? = null,
    val otherCharacterEmotion: CharacterEmotion? = null,
    val durationMs: Long = 2_400L,
)

data class EmotionalTransition(
    val fromEmotion: CharacterEmotion,
    val toEmotion: CharacterEmotion,
    val transitionDurationMs: Long,
    val recoveryPhase: Boolean = false,
    val rationale: String,
)

// --- 5 Coordinated Multichannel Outputs ---

data class FacialDynamics(
    val smileIntensity: Double,
    val frownIntensity: Double,
    val eyebrowRaise: Double,
    val eyebrowFurrow: Double,
    val eyeOpenness: Double,
    val eyelidRelaxation: Double,
    val blinkRatePerMin: Int,
    val facialTension: Double,
    val microExpression: String,
    val microExpressionDurationMs: Long,
    val transitionBlendMs: Long,
)

data class GazeDynamics(
    val eyeContactStrength: Double,
    val gazeTarget: String,
    val attentionShiftDeg: Double,
    val avoidanceStrength: Double,
    val gazeDurationMs: Long,
    val saccadeCount: Int,
)

data class VocalDynamics(
    val deliveryStyle: VocalDeliveryStyle,
    val pitchShift: Double,
    val pitchVariation: Double,
    val speakingRateMultiplier: Double,
    val emotionalIntensity: Double,
    val pauseBeforeMs: Long,
    val hesitationCount: Int,
    val voiceTremor: Double,
    val hasLaughter: Boolean = false,
    val hasCrying: Boolean = false,
)

data class RespiratoryDynamics(
    val breathsPerMinute: Int,
    val breathDepth: Double,
    val hasSigh: Boolean,
    val recoveryBreathingActive: Boolean,
    val speechBreathPauseMs: Long,
    val chestExpansionScale: Float,
    val speechBreathSyncRatio: Float = 0.85f,
)

data class BodyGestureDynamics(
    val posture: PostureKind,
    val torsoTiltXDeg: Float,
    val torsoTwistYDeg: Float,
    val headNodXDeg: Float,
    val headTurnYDeg: Float,
    val shoulderTension: Double,
    val handGesture: HandGestureKind,
    val gestureAmplitude: Double,
    val bodyOrientationDeg: Float,
    val transitionDurationMs: Long,
)

/**
 * Single temporally coherent beat inside a scene behavior timeline.
 */
data class SceneBehaviorBeat(
    val beatId: String,
    val characterId: String,
    val startMs: Long,
    val durationMs: Long,
    val initialState: CharacterEmotionalState,
    val triggeringEvent: SceneStimulus,
    val emotionalTransition: EmotionalTransition,
    val facial: FacialDynamics,
    val gaze: GazeDynamics,
    val vocal: VocalDynamics,
    val respiratory: RespiratoryDynamics,
    val body: BodyGestureDynamics,
    val finalState: CharacterEmotionalState,
    val dialogueText: String?,
)

data class CharacterSceneBehaviorPlan(
    val planId: String,
    val sceneTitle: String,
    val useCase: CreativeUseCase,
    val characterProfile: CharacterBehaviorProfile,
    val beats: List<SceneBehaviorBeat>,
    val totalDurationMs: Long,
    val coherentAcrossChannels: Boolean,
    val videoActuallyRendered: Boolean = false,
)

data class DialogueTurnInput(
    val turnId: String,
    val speakerId: String,
    val listenerIds: List<String>,
    val stimulusKind: StimulusKind,
    val lineText: String,
    val targetId: String? = null,
    val intensity: Double = 0.72,
    val durationMs: Long = 2_800L,
)

data class MultiCharacterScenePlan(
    val sceneId: String,
    val sceneTitle: String,
    val useCase: CreativeUseCase,
    val characterPlans: Map<String, CharacterSceneBehaviorPlan>,
    val turnOrderCharacterIds: List<String>,
    val totalDurationMs: Long,
    val videoActuallyRendered: Boolean = false,
)

// --- Phase 5: Interactive Avatar Models ---

enum class SignalEpistemicKind {
    /** Directly observed text, audio energy, timing, or explicit UI action. */
    OBSERVABLE_SIGNAL,
    /** Tentative contextual interpretation — never treated as certain knowledge of private emotion. */
    INFERRED_STATE,
}

data class AvatarInteractionSignal(
    val signalId: String,
    val userUtterance: String,
    val observableCue: String,
    val stimulusKind: StimulusKind,
    val intensity: Double = 0.65,
    val epistemicKind: SignalEpistemicKind = SignalEpistemicKind.OBSERVABLE_SIGNAL,
    val inferenceConfidence: Double = 0.0,
    val targetId: String = "user",
)

data class ConversationContextEntry(
    val turnNumber: Int,
    val userText: String,
    val avatarEmotion: CharacterEmotion,
    val epistemicKind: SignalEpistemicKind,
)

data class InteractiveAvatarResponse(
    val characterId: String,
    val turnNumber: Int,
    val responseBeat: SceneBehaviorBeat,
    val observedSignalSummary: String,
    val epistemicKind: SignalEpistemicKind,
    val inferenceConfidenceCapped: Double,
    val contextWindowSize: Int,
    val privateUserEmotionClaimed: Boolean = false,
)

