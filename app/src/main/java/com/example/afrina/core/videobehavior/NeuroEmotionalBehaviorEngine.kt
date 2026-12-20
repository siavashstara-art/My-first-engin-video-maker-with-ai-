package com.example.afrina.core.videobehavior

import java.util.UUID
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Deterministic stimulus-response & multichannel behavior engine for AI video characters.
 * Produces temporally coherent timelines where facial, gaze, vocal, respiratory, and body
 * channels all originate from the same emotional state and character baseline profile.
 *
 * Strictly isolated from AFRINA's central assistant, adaptive learning, and memory systems.
 */
class NeuroEmotionalBehaviorEngine {

    /**
     * Generates a coherent single-character scene behavior timeline from ordered scene stimuli.
     */
    fun buildSceneBehaviorPlan(
        sceneTitle: String,
        useCase: CreativeUseCase,
        profile: CharacterBehaviorProfile,
        stimuli: List<SceneStimulus>,
        initialState: CharacterEmotionalState = CharacterEmotionalState(),
    ): CharacterSceneBehaviorPlan {
        val safeProfile = profile.clamped()
        val beats = mutableListOf<SceneBehaviorBeat>()
        var currentState = initialState.clamped()
        var cursorMs = 0L

        stimuli.forEachIndexed { idx, stimulus ->
            val safeIntensity = stimulus.intensity.safeFiniteIn(0.05, 1.0, 0.5)
            val safeDurationMs = stimulus.durationMs.coerceIn(500L, 60_000L)
            val safeStimulus = stimulus.copy(intensity = safeIntensity, durationMs = safeDurationMs)
            val transitionTargets = resolveTransitionChain(currentState, safeStimulus, safeProfile)
            val perPhaseMs = (safeDurationMs / transitionTargets.size).coerceAtLeast(500L)

            transitionTargets.forEachIndexed { phaseIdx, target ->
                val targetState = computeTargetState(
                    current = currentState,
                    targetEmotion = target.emotion,
                    socialIntention = target.intention,
                    stimulusIntensity = safeIntensity,
                    profile = safeProfile,
                    isRecovery = target.isRecovery,
                )
                val transition = EmotionalTransition(
                    fromEmotion = currentState.emotion,
                    toEmotion = targetState.emotion,
                    transitionDurationMs = (perPhaseMs * 0.45).toLong().coerceIn(220L, 1_400L),
                    recoveryPhase = target.isRecovery,
                    rationale = target.rationale,
                )
                val channels = synthesizeChannels(
                    state = targetState,
                    profile = safeProfile,
                    stimulus = stimulus,
                    isRecoveryPhase = target.isRecovery,
                    transitionDurationMs = transition.transitionDurationMs,
                )
                val dialogue = if (phaseIdx == transitionTargets.lastIndex) stimulus.dialogueLine else null
                beats += SceneBehaviorBeat(
                    beatId = "beat-${idx + 1}-${phaseIdx + 1}",
                    characterId = safeProfile.characterId,
                    startMs = cursorMs,
                    durationMs = perPhaseMs,
                    initialState = currentState,
                    triggeringEvent = stimulus,
                    emotionalTransition = transition,
                    facial = channels.facial,
                    gaze = channels.gaze,
                    vocal = channels.vocal,
                    respiratory = channels.respiratory,
                    body = channels.body,
                    finalState = targetState,
                    dialogueText = dialogue,
                )
                cursorMs += perPhaseMs
                currentState = targetState
            }
        }

        val coherent = verifyMultichannelCoherence(beats)
        return CharacterSceneBehaviorPlan(
            planId = "vbp-${UUID.randomUUID().toString().take(8)}",
            sceneTitle = sceneTitle,
            useCase = useCase,
            characterProfile = safeProfile,
            beats = beats,
            totalDurationMs = cursorMs,
            coherentAcrossChannels = coherent,
            videoActuallyRendered = false,
        )
    }

    /**
     * Built-in creative template: character notices a product, becomes curious, examines it,
     * grows interested, smiles naturally, and confidently introduces its benefits.
     */
    fun buildProductPresentationArc(
        productName: String,
        profile: CharacterBehaviorProfile = CharacterBehaviorProfile.EXPRESSIVE_PRESENTER,
        benefitPitchLine: String = "This is thoughtfully designed to save you time and deliver consistent quality.",
    ): CharacterSceneBehaviorPlan {
        val stimuli = listOf(
            SceneStimulus(
                stimulusId = "prod-reveal",
                kind = StimulusKind.PRODUCT_REVEAL,
                description = "Character notices $productName entering frame and examines it closely.",
                intensity = 0.72,
                targetId = productName,
                durationMs = 2_400L,
            ),
            SceneStimulus(
                stimulusId = "prod-interest",
                kind = StimulusKind.POSITIVE_NEWS,
                description = "Character discovers a standout detail of $productName and smiles naturally.",
                intensity = 0.78,
                targetId = productName,
                durationMs = 2_000L,
            ),
            SceneStimulus(
                stimulusId = "prod-present",
                kind = StimulusKind.CALL_TO_ACTION,
                description = "Character turns to camera and confidently introduces the benefits of $productName.",
                intensity = 0.85,
                targetId = "camera",
                dialogueLine = benefitPitchLine,
                durationMs = 3_200L,
            ),
        )
        return buildSceneBehaviorPlan(
            sceneTitle = "Product Presentation: $productName",
            useCase = CreativeUseCase.PRODUCT_PRESENTATION,
            profile = profile,
            stimuli = stimuli,
        )
    }

    /**
     * Coordinates multi-character dialogue turns with attention exchange, reciprocal facial
     * reactions, turn-taking pauses, and posture/gaze orientation toward the active speaker.
     */
    fun buildDialogueInteractionPlan(
        sceneTitle: String,
        useCase: CreativeUseCase = CreativeUseCase.DIALOGUE_SCENE,
        profiles: List<CharacterBehaviorProfile>,
        turns: List<DialogueTurnInput>,
    ): MultiCharacterScenePlan {
        val profileMap = profiles.associateBy { it.characterId }
        val stateMap = profiles.associate { it.characterId to CharacterEmotionalState() }.toMutableMap()
        val beatsByChar = profiles.associate { it.characterId to mutableListOf<SceneBehaviorBeat>() }
        var cursorMs = 0L

        for (turn in turns) {
            val speakerProfile = profileMap[turn.speakerId]?.clamped() ?: continue
            val speakerCurrent = stateMap.getValue(turn.speakerId)
            val speakerStimulus = SceneStimulus(
                stimulusId = turn.turnId,
                kind = turn.stimulusKind,
                description = "Speaking turn directed to ${turn.listenerIds.joinToString()}",
                intensity = turn.intensity,
                targetId = turn.targetId ?: turn.listenerIds.firstOrNull() ?: "camera",
                dialogueLine = turn.lineText,
                durationMs = turn.durationMs,
            )
            val speakerPlan = buildSceneBehaviorPlan(
                sceneTitle = sceneTitle,
                useCase = useCase,
                profile = speakerProfile,
                stimuli = listOf(speakerStimulus),
                initialState = speakerCurrent,
            )
            val speakerBeats = speakerPlan.beats.map { it.copy(startMs = it.startMs + cursorMs) }
            beatsByChar.getValue(turn.speakerId).addAll(speakerBeats)
            val speakerFinal = speakerBeats.last().finalState
            stateMap[turn.speakerId] = speakerFinal

            val turnSpanMs = speakerPlan.totalDurationMs

            // Every listener reacts reciprocally to the speaker's final emotional state
            for (listenerId in turn.listenerIds) {
                val listenerProfile = profileMap[listenerId]?.clamped() ?: continue
                val listenerCurrent = stateMap.getValue(listenerId)
                val listenerStimulus = SceneStimulus(
                    stimulusId = "${turn.turnId}-rx-$listenerId",
                    kind = StimulusKind.OTHER_CHARACTER_EMOTION,
                    description = "Listening and reacting to ${speakerProfile.displayName} expressing ${speakerFinal.emotion}",
                    intensity = (speakerFinal.intensity * 0.80).coerceIn(0.25, 0.90),
                    targetId = turn.speakerId,
                    otherCharacterEmotion = speakerFinal.emotion,
                    durationMs = turnSpanMs,
                )
                val reactionPlan = buildSceneBehaviorPlan(
                    sceneTitle = sceneTitle,
                    useCase = useCase,
                    profile = listenerProfile,
                    stimuli = listOf(listenerStimulus),
                    initialState = listenerCurrent,
                )
                val shiftedReaction = reactionPlan.beats.map { it.copy(startMs = it.startMs + cursorMs) }
                beatsByChar.getValue(listenerId).addAll(shiftedReaction)
                stateMap[listenerId] = shiftedReaction.last().finalState
            }
            cursorMs += turnSpanMs
        }

        val charPlans = profiles.associate { p ->
            val beats = beatsByChar.getValue(p.characterId)
            p.characterId to CharacterSceneBehaviorPlan(
                planId = "vbp-${p.characterId.take(12)}-${UUID.randomUUID().toString().take(6)}",
                sceneTitle = sceneTitle,
                useCase = useCase,
                characterProfile = p.clamped(),
                beats = beats,
                totalDurationMs = cursorMs,
                coherentAcrossChannels = verifyMultichannelCoherence(beats),
                videoActuallyRendered = false,
            )
        }

        return MultiCharacterScenePlan(
            sceneId = "msp-${UUID.randomUUID().toString().take(8)}",
            sceneTitle = sceneTitle,
            useCase = useCase,
            characterPlans = charPlans,
            turnOrderCharacterIds = turns.map { it.speakerId },
            totalDurationMs = cursorMs,
            videoActuallyRendered = false,
        )
    }

    /**
     * Checks temporal & cross-channel coherence across every beat in a plan.
     */
    fun verifyMultichannelCoherence(beats: List<SceneBehaviorBeat>): Boolean {
        if (beats.isEmpty()) return true
        for (i in beats.indices) {
            val beat = beats[i]
            // Timeline continuity: beat[i].startMs matches prior beat end
            if (i > 0) {
                val prev = beats[i - 1]
                if (beat.startMs != prev.startMs + prev.durationMs) return false
                if (beat.initialState.emotion != prev.finalState.emotion) return false
            }
            // Cross-channel sanity: high fear/stress cannot simultaneously produce wide happy smile
            if (beat.finalState.emotion in setOf(CharacterEmotion.FEAR, CharacterEmotion.DEFENSIVE_ALERT) &&
                beat.facial.smileIntensity > 0.25
            ) {
                return false
            }
            // High stress should never produce slow relaxed yawn breathing outside recovery
            if (beat.finalState.stressLevel > 0.65 && !beat.emotionalTransition.recoveryPhase &&
                beat.respiratory.breathsPerMinute < 14
            ) {
                return false
            }
            // Happiness or Joy should carry positive smile & non-negative valence
            if ((beat.finalState.emotion == CharacterEmotion.HAPPINESS || beat.finalState.emotion == CharacterEmotion.JOY) &&
                beat.finalState.valence <= 0.0
            ) {
                return false
            }
            // No NaN or Infinity leakage in primary state variables
            if (!beat.finalState.intensity.isFinite() ||
                !beat.finalState.valence.isFinite() ||
                !beat.finalState.arousal.isFinite() ||
                !beat.finalState.stressLevel.isFinite()
            ) {
                return false
            }
        }
        return true
    }

    /**
     * Time-dependent recovery toward calm character baseline using exponential decay.
     * Guards against negative elapsedMs, NaN, and runaway values.
     */
    fun stepRecovery(
        current: CharacterEmotionalState,
        elapsedMs: Long,
        profile: CharacterBehaviorProfile,
    ): CharacterEmotionalState {
        val safeCurrent = current.clamped()
        val safeProfile = profile.clamped()
        val dtSec = (elapsedMs.coerceIn(0L, 120_000L)) / 1000.0
        val decayRate = 0.18 + (safeProfile.recoverySpeed * 0.42)
        val alpha = 1.0 - exp(-decayRate * dtSec)

        fun approach(v: Double, target: Double): Double = (v + (target - v) * alpha)

        val newStress = approach(safeCurrent.stressLevel, 0.12).safeFiniteIn(0.0, 1.0, 0.12)
        val newIntensity = approach(safeCurrent.intensity, 0.25).safeFiniteIn(0.0, 1.0, 0.25)
        val newArousal = approach(safeCurrent.arousal, 0.28).safeFiniteIn(0.0, 1.0, 0.28)
        val newValence = approach(safeCurrent.valence, 0.08).safeFiniteIn(-1.0, 1.0, 0.08)
        val newEmotion = if (newIntensity <= 0.30 && dtSec >= 3.0) CharacterEmotion.NEUTRAL else safeCurrent.emotion

        return safeCurrent.copy(
            emotion = newEmotion,
            intensity = newIntensity,
            valence = newValence,
            arousal = newArousal,
            stressLevel = newStress,
            recoveryFactor = safeProfile.recoverySpeed,
            transitionProgress = alpha.safeFiniteIn(0.0, 1.0, 1.0),
        ).clamped()
    }

    /**
     * Combines multiple simultaneous stimuli via normalized intensity-weighted blending.
     * Dominant emotion comes from the highest-weight stimulus while valence/arousal/stress
     * reflect all active stimuli smoothly without overflow.
     */
    fun processSimultaneousStimuli(
        current: CharacterEmotionalState,
        stimuli: List<SceneStimulus>,
        profile: CharacterBehaviorProfile,
    ): CharacterEmotionalState {
        val safeCurrent = current.clamped()
        val safeProfile = profile.clamped()
        if (stimuli.isEmpty()) return safeCurrent

        val candidates = stimuli.map { stim ->
            val safeI = stim.intensity.safeFiniteIn(0.05, 1.0, 0.5)
            val target = resolveTransitionChain(safeCurrent, stim.copy(intensity = safeI), safeProfile).first()
            val projected = computeTargetState(
                current = safeCurrent,
                targetEmotion = target.emotion,
                socialIntention = target.intention,
                stimulusIntensity = safeI,
                profile = safeProfile,
                isRecovery = target.isRecovery,
            )
            safeI to projected
        }
        val totalWeight = candidates.sumOf { it.first }.coerceAtLeast(1e-6)
        val dominant = candidates.maxBy { it.first }.second

        val blendedValence = candidates.sumOf { (w, s) -> (w / totalWeight) * s.valence }.safeFiniteIn(-1.0, 1.0, 0.0)
        val blendedArousal = candidates.sumOf { (w, s) -> (w / totalWeight) * s.arousal }.safeFiniteIn(0.0, 1.0, 0.3)
        val blendedStress = candidates.sumOf { (w, s) -> (w / totalWeight) * s.stressLevel }.safeFiniteIn(0.0, 1.0, 0.2)
        val blendedIntensity = candidates.sumOf { (w, s) -> (w / totalWeight) * s.intensity }.safeFiniteIn(0.0, 1.0, 0.3)
        val blendedConfidence = candidates.sumOf { (w, s) -> (w / totalWeight) * s.confidence }.safeFiniteIn(0.0, 1.0, 0.6)
        val blendedAttention = candidates.sumOf { (w, s) -> (w / totalWeight) * s.attention }.safeFiniteIn(0.0, 1.0, 0.6)

        return dominant.copy(
            intensity = blendedIntensity,
            valence = blendedValence,
            arousal = blendedArousal,
            stressLevel = blendedStress,
            confidence = blendedConfidence,
            attention = blendedAttention,
            recoveryFactor = safeProfile.recoverySpeed,
        ).clamped()
    }

    private data class TransitionPhaseTarget(
        val emotion: CharacterEmotion,
        val intention: SocialIntention,
        val isRecovery: Boolean,
        val rationale: String,
    )

    private data class MultichannelBundle(
        val facial: FacialDynamics,
        val gaze: GazeDynamics,
        val vocal: VocalDynamics,
        val respiratory: RespiratoryDynamics,
        val body: BodyGestureDynamics,
    )

    private fun resolveTransitionChain(
        current: CharacterEmotionalState,
        stimulus: SceneStimulus,
        profile: CharacterBehaviorProfile,
    ): List<TransitionPhaseTarget> = when (stimulus.kind) {
        StimulusKind.PRODUCT_REVEAL -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.CURIOSITY,
                intention = SocialIntention.OBSERVE,
                isRecovery = false,
                rationale = "Product reveal triggers focused curiosity and visual inspection.",
            ),
            TransitionPhaseTarget(
                emotion = CharacterEmotion.INTEREST,
                intention = SocialIntention.ENGAGE,
                isRecovery = false,
                rationale = "Inspection shifts curiosity into engaged interest.",
            ),
        )
        StimulusKind.UNEXPECTED_EVENT -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.SURPRISE,
                intention = SocialIntention.OBSERVE,
                isRecovery = false,
                rationale = "Unexpected event elicits immediate surprise.",
            ),
            TransitionPhaseTarget(
                emotion = CharacterEmotion.CURIOSITY,
                intention = SocialIntention.OBSERVE,
                isRecovery = true,
                rationale = "Surprise transitions smoothly into curious appraisal.",
            ),
        )
        StimulusKind.AMBIGUOUS_INFORMATION -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.CONFUSION,
                intention = SocialIntention.OBSERVE,
                isRecovery = false,
                rationale = "Ambiguity induces cognitive confusion.",
            ),
            TransitionPhaseTarget(
                emotion = CharacterEmotion.HESITATION,
                intention = SocialIntention.LISTEN,
                isRecovery = false,
                rationale = "Unresolved confusion leads to cautious hesitation.",
            ),
        )
        StimulusKind.THREAT_OR_RISK -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.FEAR,
                intention = SocialIntention.PROTECT,
                isRecovery = false,
                rationale = "Perceived threat triggers fear and elevated alertness.",
            ),
            TransitionPhaseTarget(
                emotion = CharacterEmotion.DEFENSIVE_ALERT,
                intention = SocialIntention.PROTECT,
                isRecovery = false,
                rationale = "Fear consolidates into defensive posture and watchful gaze.",
            ),
        )
        StimulusKind.PROBLEM_RESOLVED -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.RELIEF,
                intention = SocialIntention.REASSURE,
                isRecovery = true,
                rationale = "Resolution triggers relief with deeper recovery breathing.",
            ),
        )
        StimulusKind.POSITIVE_NEWS -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.HAPPINESS,
                intention = SocialIntention.ENGAGE,
                isRecovery = false,
                rationale = "Positive development elicits natural happiness and warm smile.",
            ),
        )
        StimulusKind.CALL_TO_ACTION -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.CONFIDENCE,
                intention = SocialIntention.PERSUADE,
                isRecovery = false,
                rationale = "Delivering key benefit aligns with confident open presence.",
            ),
        )
        StimulusKind.DIRECT_DIALOGUE -> listOf(
            TransitionPhaseTarget(
                emotion = if (profile.behavioralRestraint > 0.65) CharacterEmotion.INTEREST else CharacterEmotion.CONFIDENCE,
                intention = SocialIntention.EXPLAIN,
                isRecovery = false,
                rationale = "Direct dialogue promotes attentive explanation.",
            ),
        )
        StimulusKind.ENVIRONMENTAL_CHANGE -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.CURIOSITY,
                intention = SocialIntention.OBSERVE,
                isRecovery = current.stressLevel > 0.4,
                rationale = "Environment change redirects attention calmly.",
            ),
        )
        StimulusKind.COMPLIMENT_OR_AFFECTION -> listOf(
            TransitionPhaseTarget(
                emotion = if (profile.behavioralRestraint > 0.55) CharacterEmotion.SHYNESS else CharacterEmotion.TENDERNESS,
                intention = SocialIntention.ENGAGE,
                isRecovery = false,
                rationale = "Warm compliment elicits shyness for restrained profiles or tenderness for expressive ones.",
            ),
            TransitionPhaseTarget(
                emotion = CharacterEmotion.JOY,
                intention = SocialIntention.ENGAGE,
                isRecovery = true,
                rationale = "Affection settles smoothly into genuine warmth and joy.",
            ),
        )
        StimulusKind.LOSS_OR_DISTANCE -> listOf(
            TransitionPhaseTarget(
                emotion = CharacterEmotion.LONGING,
                intention = SocialIntention.WITHDRAW,
                isRecovery = false,
                rationale = "Separation or memory cue triggers longing.",
            ),
            TransitionPhaseTarget(
                emotion = CharacterEmotion.SADNESS,
                intention = SocialIntention.LISTEN,
                isRecovery = false,
                rationale = "Unresolved longing softens into restrained sadness.",
            ),
        )
        StimulusKind.OBSTACLE_OR_CONFLICT -> listOf(
            TransitionPhaseTarget(
                emotion = if (profile.behavioralRestraint > 0.60) CharacterEmotion.ANXIETY else CharacterEmotion.ANGER,
                intention = SocialIntention.PROTECT,
                isRecovery = false,
                rationale = "Conflict triggers controlled tension (anxiety or anger based on character baseline).",
            ),
        )
        StimulusKind.SOCIAL_SPOTLIGHT -> listOf(
            TransitionPhaseTarget(
                emotion = if (profile.eyeContactPreference < 0.65) CharacterEmotion.SHYNESS else CharacterEmotion.EXCITEMENT,
                intention = SocialIntention.ENGAGE,
                isRecovery = false,
                rationale = "Social attention triggers shyness in low-eye-contact profiles or excitement in confident presenters.",
            ),
        )
        StimulusKind.OTHER_CHARACTER_EMOTION -> listOf(
            when (stimulus.otherCharacterEmotion) {
                CharacterEmotion.FEAR, CharacterEmotion.DEFENSIVE_ALERT, CharacterEmotion.SADNESS, CharacterEmotion.ANXIETY, CharacterEmotion.LONGING ->
                    TransitionPhaseTarget(
                        emotion = CharacterEmotion.EMPATHY,
                        intention = SocialIntention.REASSURE,
                        isRecovery = false,
                        rationale = "Reciprocal empathy responds to the other character's distress.",
                    )
                CharacterEmotion.HAPPINESS ->
                    TransitionPhaseTarget(
                        emotion = CharacterEmotion.HAPPINESS,
                        intention = SocialIntention.ENGAGE,
                        isRecovery = false,
                        rationale = "Reciprocal warmth mirrors positive happiness during dialogue.",
                    )
                CharacterEmotion.JOY, CharacterEmotion.EXCITEMENT ->
                    TransitionPhaseTarget(
                        emotion = CharacterEmotion.JOY,
                        intention = SocialIntention.ENGAGE,
                        isRecovery = false,
                        rationale = "Reciprocal warmth mirrors energetic joy during dialogue.",
                    )
                CharacterEmotion.CONFUSION, CharacterEmotion.HESITATION, CharacterEmotion.SHYNESS ->
                    TransitionPhaseTarget(
                        emotion = CharacterEmotion.INTEREST,
                        intention = SocialIntention.EXPLAIN,
                        isRecovery = false,
                        rationale = "Attentive interest supports clarifying the other character's uncertainty.",
                    )
                else ->
                    TransitionPhaseTarget(
                        emotion = CharacterEmotion.INTEREST,
                        intention = SocialIntention.LISTEN,
                        isRecovery = true,
                        rationale = "Attentive listening maintains conversational rapport.",
                    )
            }
        )
    }

    private fun computeTargetState(
        current: CharacterEmotionalState,
        targetEmotion: CharacterEmotion,
        socialIntention: SocialIntention,
        stimulusIntensity: Double,
        profile: CharacterBehaviorProfile,
        isRecovery: Boolean,
    ): CharacterEmotionalState {
        val amp = (stimulusIntensity * (0.55 + profile.emotionalSensitivity * 0.55) * (1.0 - profile.behavioralRestraint * 0.40))
            .coerceIn(0.15, 0.98)
        val (baseValence, baseArousal, baseConfidence, baseAttention, baseStress) = when (targetEmotion) {
            CharacterEmotion.NEUTRAL -> StateTuple(0.05, 0.22, 0.65, 0.55, 0.12)
            CharacterEmotion.JOY -> StateTuple(0.88, 0.72, 0.85, 0.86, 0.06)
            CharacterEmotion.HAPPINESS -> StateTuple(0.82, 0.66, 0.82, 0.82, 0.08)
            CharacterEmotion.EXCITEMENT -> StateTuple(0.76, 0.90, 0.78, 0.94, 0.22)
            CharacterEmotion.SURPRISE -> StateTuple(0.08, 0.80, 0.50, 0.92, 0.35)
            CharacterEmotion.CURIOSITY -> StateTuple(0.28, 0.52, 0.62, 0.88, 0.18)
            CharacterEmotion.INTEREST -> StateTuple(0.42, 0.56, 0.72, 0.90, 0.14)
            CharacterEmotion.TENDERNESS -> StateTuple(0.68, 0.30, 0.74, 0.84, 0.08)
            CharacterEmotion.LONGING -> StateTuple(-0.34, 0.32, 0.42, 0.66, 0.38)
            CharacterEmotion.SHYNESS -> StateTuple(0.14, 0.46, 0.32, 0.54, 0.40)
            CharacterEmotion.CONFUSION -> StateTuple(-0.22, 0.50, 0.34, 0.76, 0.42)
            CharacterEmotion.HESITATION -> StateTuple(-0.18, 0.38, 0.30, 0.62, 0.48)
            CharacterEmotion.ANXIETY -> StateTuple(-0.56, 0.76, 0.28, 0.84, 0.78)
            CharacterEmotion.FEAR -> StateTuple(-0.78, 0.88, 0.22, 0.94, 0.85)
            CharacterEmotion.DEFENSIVE_ALERT -> StateTuple(-0.55, 0.78, 0.42, 0.92, 0.72)
            CharacterEmotion.ANGER -> StateTuple(-0.76, 0.86, 0.72, 0.88, 0.80)
            CharacterEmotion.RELIEF -> StateTuple(0.58, 0.28, 0.76, 0.66, 0.15)
            CharacterEmotion.CONFIDENCE -> StateTuple(0.62, 0.54, 0.92, 0.86, 0.10)
            CharacterEmotion.EMPATHY -> StateTuple(0.20, 0.36, 0.70, 0.90, 0.24)
            CharacterEmotion.FRUSTRATION -> StateTuple(-0.62, 0.74, 0.48, 0.72, 0.68)
            CharacterEmotion.SADNESS -> StateTuple(-0.68, 0.24, 0.35, 0.48, 0.52)
        }
        val blendStress = if (isRecovery) {
            (current.stressLevel * (1.0 - profile.recoverySpeed * 0.65)).coerceAtMost(baseStress + 0.08)
        } else {
            (baseStress * (0.6 + amp * 0.4)).coerceIn(0.05, 0.98)
        }
        return CharacterEmotionalState(
            emotion = targetEmotion,
            intensity = amp,
            valence = (baseValence * (0.55 + amp * 0.45)).coerceIn(-1.0, 1.0),
            arousal = (baseArousal * (0.60 + amp * 0.40)).coerceIn(0.05, 1.0),
            confidence = baseConfidence,
            attention = baseAttention,
            socialIntention = socialIntention,
            stressLevel = blendStress,
            transitionProgress = 1.0,
            recoveryFactor = profile.recoverySpeed,
        ).clamped()
    }

    private data class StateTuple(
        val valence: Double,
        val arousal: Double,
        val confidence: Double,
        val attention: Double,
        val stress: Double,
    )

    private fun synthesizeChannels(
        state: CharacterEmotionalState,
        profile: CharacterBehaviorProfile,
        stimulus: SceneStimulus,
        isRecoveryPhase: Boolean,
        transitionDurationMs: Long,
    ): MultichannelBundle {
        val expr = (profile.expressiveness * (1.0 - profile.behavioralRestraint * 0.45)).coerceIn(0.15, 1.0)
        val i = state.intensity

        // A. Facial Dynamics
        val smile = when (state.emotion) {
            CharacterEmotion.JOY -> 0.94 * i * expr
            CharacterEmotion.HAPPINESS -> 0.88 * i * expr
            CharacterEmotion.EXCITEMENT -> 0.82 * i * expr
            CharacterEmotion.TENDERNESS -> 0.54 * i * expr
            CharacterEmotion.CONFIDENCE -> 0.48 * i * expr
            CharacterEmotion.RELIEF -> 0.42 * i * expr
            CharacterEmotion.SHYNESS -> 0.36 * i * expr
            CharacterEmotion.INTEREST -> 0.28 * i * expr
            CharacterEmotion.EMPATHY -> 0.22 * i * expr
            else -> 0.0
        }.safeFiniteIn(0.0, 1.0, 0.0)
        val frown = when (state.emotion) {
            CharacterEmotion.ANGER -> 0.82 * i * expr
            CharacterEmotion.FRUSTRATION -> 0.72 * i * expr
            CharacterEmotion.SADNESS -> 0.65 * i * expr
            CharacterEmotion.LONGING -> 0.42 * i * expr
            CharacterEmotion.ANXIETY -> 0.48 * i * expr
            CharacterEmotion.FEAR, CharacterEmotion.DEFENSIVE_ALERT -> 0.45 * i * expr
            CharacterEmotion.CONFUSION -> 0.28 * i * expr
            else -> 0.0
        }.safeFiniteIn(0.0, 1.0, 0.0)
        val browRaise = when (state.emotion) {
            CharacterEmotion.SURPRISE -> 0.90 * i * expr
            CharacterEmotion.EXCITEMENT -> 0.64 * i * expr
            CharacterEmotion.CURIOSITY -> 0.55 * i * expr
            CharacterEmotion.FEAR -> 0.62 * i * expr
            CharacterEmotion.ANXIETY -> 0.38 * i * expr
            CharacterEmotion.INTEREST -> 0.30 * i * expr
            else -> 0.0
        }.safeFiniteIn(0.0, 1.0, 0.0)
        val browFurrow = when (state.emotion) {
            CharacterEmotion.ANGER -> 0.86 * i * expr
            CharacterEmotion.FRUSTRATION -> 0.78 * i * expr
            CharacterEmotion.CONFUSION -> 0.68 * i * expr
            CharacterEmotion.DEFENSIVE_ALERT -> 0.55 * i * expr
            CharacterEmotion.ANXIETY -> 0.52 * i * expr
            CharacterEmotion.LONGING -> 0.35 * i * expr
            CharacterEmotion.HESITATION -> 0.32 * i * expr
            else -> 0.0
        }.safeFiniteIn(0.0, 1.0, 0.0)
        val eyeOpen = when (state.emotion) {
            CharacterEmotion.SURPRISE, CharacterEmotion.EXCITEMENT -> 0.95
            CharacterEmotion.FEAR, CharacterEmotion.ANGER -> 0.90
            CharacterEmotion.CURIOSITY, CharacterEmotion.INTEREST, CharacterEmotion.ANXIETY -> 0.78
            CharacterEmotion.SHYNESS, CharacterEmotion.TENDERNESS -> 0.56
            CharacterEmotion.RELIEF, CharacterEmotion.SADNESS, CharacterEmotion.LONGING -> 0.50
            else -> 0.65
        }
        val microExpr = when (state.emotion) {
            CharacterEmotion.SURPRISE -> "brief_brow_flash"
            CharacterEmotion.JOY -> "bright_duchenne_smile"
            CharacterEmotion.EXCITEMENT -> "wide_eye_energetic_lift"
            CharacterEmotion.TENDERNESS -> "warm_soft_gaze_smile"
            CharacterEmotion.LONGING -> "distant_soft_brow_tilt"
            CharacterEmotion.SHYNESS -> "downcast_cheek_smile"
            CharacterEmotion.ANXIETY -> "micro_brow_pinch_quick_blink"
            CharacterEmotion.ANGER -> "tight_jaw_brow_clamp"
            CharacterEmotion.CURIOSITY -> "subtle_head_tilt_squint"
            CharacterEmotion.CONFUSION -> "inner_brow_knit"
            CharacterEmotion.HESITATION -> "lip_press"
            CharacterEmotion.FEAR -> "rapid_lid_widen"
            CharacterEmotion.RELIEF -> "jaw_release_soft_exhale"
            CharacterEmotion.HAPPINESS -> "duchenne_eye_crinkle"
            CharacterEmotion.CONFIDENCE -> "steady_chin_lift"
            CharacterEmotion.EMPATHY -> "soft_brow_tilt"
            else -> "neutral_settle"
        }
        val facial = FacialDynamics(
            smileIntensity = smile,
            frownIntensity = frown,
            eyebrowRaise = browRaise,
            eyebrowFurrow = browFurrow,
            eyeOpenness = eyeOpen,
            eyelidRelaxation = (1.0 - state.stressLevel * 0.75).safeFiniteIn(0.1, 1.0, 0.8),
            blinkRatePerMin = (14 + (state.stressLevel * 12).roundToInt()).coerceIn(10, 30),
            facialTension = (state.stressLevel * 0.85).safeFiniteIn(0.0, 1.0, 0.1),
            microExpression = microExpr,
            microExpressionDurationMs = if (state.arousal > 0.7) 180L else 280L,
            transitionBlendMs = transitionDurationMs,
        )

        // B. Gaze Dynamics
        val avoid = when (state.emotion) {
            CharacterEmotion.SHYNESS -> (0.72 * (1.0 - profile.eyeContactPreference * 0.3))
            CharacterEmotion.HESITATION -> (0.55 * (1.0 - profile.eyeContactPreference * 0.4))
            CharacterEmotion.SADNESS, CharacterEmotion.LONGING -> 0.50
            CharacterEmotion.ANXIETY -> 0.40
            CharacterEmotion.CONFUSION -> 0.25
            else -> 0.0
        }.safeFiniteIn(0.0, 1.0, 0.0)
        val gazeTarget = stimulus.targetId ?: if (avoid > 0.4) "down_left_off_axis" else "camera"
        val eyeContact = (profile.eyeContactPreference * state.attention * (1.0 - avoid * 0.65)).safeFiniteIn(0.1, 1.0, 0.6)
        val gaze = GazeDynamics(
            eyeContactStrength = eyeContact,
            gazeTarget = gazeTarget,
            attentionShiftDeg = if (gazeTarget == "camera") 0.0 else if (avoid > 0.4) -16.0 else 12.0,
            avoidanceStrength = avoid,
            gazeDurationMs = (stimulus.durationMs * 0.65).toLong().coerceAtLeast(450L),
            saccadeCount = if (state.arousal > 0.65) 4 else 2,
        )

        // C. Vocal Dynamics
        val delivery = when (state.emotion) {
            CharacterEmotion.FEAR, CharacterEmotion.SHYNESS, CharacterEmotion.TENDERNESS -> VocalDeliveryStyle.WHISPERING
            CharacterEmotion.JOY, CharacterEmotion.HAPPINESS, CharacterEmotion.EXCITEMENT, CharacterEmotion.SURPRISE ->
                if (expr > 0.55) VocalDeliveryStyle.EXCITED else VocalDeliveryStyle.WARM_CONFIDENT
            CharacterEmotion.CONFIDENCE -> VocalDeliveryStyle.WARM_CONFIDENT
            CharacterEmotion.HESITATION, CharacterEmotion.CONFUSION, CharacterEmotion.ANXIETY -> VocalDeliveryStyle.HESITANT
            CharacterEmotion.DEFENSIVE_ALERT, CharacterEmotion.EMPATHY, CharacterEmotion.LONGING -> VocalDeliveryStyle.RESTRAINED
            else -> VocalDeliveryStyle.NORMAL
        }
        val pitchShift = when (state.emotion) {
            CharacterEmotion.EXCITEMENT, CharacterEmotion.SURPRISE -> 0.14 * i
            CharacterEmotion.JOY, CharacterEmotion.HAPPINESS -> 0.10 * i
            CharacterEmotion.FEAR, CharacterEmotion.ANXIETY -> 0.08 * i
            CharacterEmotion.ANGER -> -0.06 * i
            CharacterEmotion.CONFIDENCE -> -0.02
            CharacterEmotion.SADNESS, CharacterEmotion.LONGING, CharacterEmotion.RELIEF -> -0.08 * i
            else -> 0.0
        }.safeFiniteIn(-0.25, 0.25, 0.0)
        val rateMult = (profile.speakingRhythmBaseline * when (state.emotion) {
            CharacterEmotion.EXCITEMENT, CharacterEmotion.SURPRISE, CharacterEmotion.FEAR, CharacterEmotion.ANGER -> 1.14
            CharacterEmotion.JOY, CharacterEmotion.HAPPINESS -> 1.08
            CharacterEmotion.CONFIDENCE -> 1.02
            CharacterEmotion.ANXIETY -> 1.06
            CharacterEmotion.HESITATION, CharacterEmotion.CONFUSION, CharacterEmotion.SHYNESS -> 0.84
            CharacterEmotion.RELIEF, CharacterEmotion.SADNESS, CharacterEmotion.LONGING, CharacterEmotion.TENDERNESS -> 0.86
            else -> 1.0
        }).safeFiniteIn(0.65, 1.45, 1.0)
        val vocal = VocalDynamics(
            deliveryStyle = delivery,
            pitchShift = pitchShift,
            pitchVariation = (0.18 + expr * 0.35 + state.arousal * 0.25).safeFiniteIn(0.05, 0.90, 0.25),
            speakingRateMultiplier = rateMult,
            emotionalIntensity = i,
            pauseBeforeMs = when (state.emotion) {
                CharacterEmotion.HESITATION, CharacterEmotion.CONFUSION, CharacterEmotion.SHYNESS -> 480L
                CharacterEmotion.RELIEF, CharacterEmotion.LONGING -> 360L
                CharacterEmotion.SURPRISE -> 220L
                else -> 120L
            },
            hesitationCount = when (state.emotion) {
                CharacterEmotion.HESITATION, CharacterEmotion.SHYNESS -> 2
                CharacterEmotion.CONFUSION, CharacterEmotion.ANXIETY -> 1
                else -> 0
            },
            voiceTremor = when (state.emotion) {
                CharacterEmotion.FEAR -> (0.55 * i).safeFiniteIn(0.0, 1.0, 0.0)
                CharacterEmotion.ANXIETY -> (0.38 * i).safeFiniteIn(0.0, 1.0, 0.0)
                CharacterEmotion.SADNESS -> (0.28 * i).safeFiniteIn(0.0, 1.0, 0.0)
                else -> 0.0
            },
            hasLaughter = (state.emotion == CharacterEmotion.JOY || state.emotion == CharacterEmotion.EXCITEMENT) && i > 0.72 && expr > 0.60,
            hasCrying = state.emotion == CharacterEmotion.SADNESS && i > 0.78 && expr > 0.62,
        )

        // D. Respiratory Dynamics
        val bpm = when {
            isRecoveryPhase && state.emotion == CharacterEmotion.RELIEF -> 11
            state.stressLevel > 0.65 -> (20 + (state.stressLevel * 8).roundToInt()).coerceAtMost(28)
            state.arousal > 0.70 -> 18
            state.emotion == CharacterEmotion.RELIEF || state.emotion == CharacterEmotion.TENDERNESS -> 12
            else -> 14
        }
        val respiratory = RespiratoryDynamics(
            breathsPerMinute = bpm,
            breathDepth = if (isRecoveryPhase || state.emotion == CharacterEmotion.RELIEF) 0.88 else (0.55 - state.stressLevel * 0.22).safeFiniteIn(0.28, 0.95, 0.55),
            hasSigh = state.emotion == CharacterEmotion.RELIEF || state.emotion == CharacterEmotion.LONGING || (isRecoveryPhase && state.stressLevel < 0.25),
            recoveryBreathingActive = isRecoveryPhase,
            speechBreathPauseMs = if (bpm >= 20) 200L else 380L,
            chestExpansionScale = (1.0f + (if (isRecoveryPhase) 0.032f else 0.018f + (bpm - 12) * 0.0012f)).safeFiniteIn(1.005f, 1.045f, 1.02f),
            speechBreathSyncRatio = (0.92f - (state.stressLevel.toFloat() * 0.28f)).safeFiniteIn(0.55f, 0.98f, 0.85f),
        )

        // E. Body & Gesture Dynamics
        val gestureAmp = (profile.gestureFrequency * (0.45 + expr * 0.55)).safeFiniteIn(0.10, 1.0, 0.5)
        val bodySpec = when (state.emotion) {
            CharacterEmotion.CURIOSITY -> BodySpec(PostureKind.LEAN_FORWARD_ATTENTIVE, 6f, 0f, -4f, 10f, 8f, HandGestureKind.EXAMINE_OBJECT)
            CharacterEmotion.INTEREST -> BodySpec(PostureKind.LEAN_FORWARD_ATTENTIVE, 4f, 0f, 3f, 5f, 4f, HandGestureKind.POINT_TO_TARGET)
            CharacterEmotion.SURPRISE -> BodySpec(PostureKind.SLIGHT_RECOIL, -5f, 0f, -6f, 0f, 0f, HandGestureKind.SUBTLE_OPEN_PALM)
            CharacterEmotion.EXCITEMENT -> BodySpec(PostureKind.OPEN_CONFIDENT, 4f, 0f, 5f, 4f, 0f, HandGestureKind.PRESENT_BENEFITS)
            CharacterEmotion.JOY, CharacterEmotion.HAPPINESS -> BodySpec(PostureKind.OPEN_CONFIDENT, 2f, 0f, 4f, 3f, 0f, HandGestureKind.SUBTLE_OPEN_PALM)
            CharacterEmotion.TENDERNESS -> BodySpec(PostureKind.LEAN_FORWARD_ATTENTIVE, 4f, 0f, 5f, 3f, 2f, HandGestureKind.REASSURING_CHEST_TOUCH)
            CharacterEmotion.LONGING -> BodySpec(PostureKind.CALM_EXHALED, -2f, 2f, -3f, -8f, -6f, HandGestureKind.REASSURING_CHEST_TOUCH)
            CharacterEmotion.SHYNESS -> BodySpec(PostureKind.RELAXED_NEUTRAL, -3f, -5f, 6f, -12f, -10f, HandGestureKind.HESITANT_SELF_ADJUST)
            CharacterEmotion.CONFUSION -> BodySpec(PostureKind.RELAXED_NEUTRAL, 1f, 3f, -2f, 12f, 6f, HandGestureKind.HESITANT_SELF_ADJUST)
            CharacterEmotion.HESITATION, CharacterEmotion.ANXIETY -> BodySpec(PostureKind.RELAXED_NEUTRAL, -2f, -4f, 4f, -10f, -8f, HandGestureKind.HESITANT_SELF_ADJUST)
            CharacterEmotion.ANGER -> BodySpec(PostureKind.LEAN_FORWARD_ATTENTIVE, 7f, 0f, -3f, 0f, 0f, HandGestureKind.POINT_TO_TARGET)
            CharacterEmotion.FEAR -> BodySpec(PostureKind.CLOSED_DEFENSIVE, -8f, -6f, -4f, -8f, -16f, HandGestureKind.DEFENSIVE_RAISE)
            CharacterEmotion.DEFENSIVE_ALERT -> BodySpec(PostureKind.CLOSED_DEFENSIVE, -4f, -8f, 0f, 6f, -18f, HandGestureKind.DEFENSIVE_RAISE)
            CharacterEmotion.RELIEF -> BodySpec(PostureKind.CALM_EXHALED, -1f, 0f, 5f, 0f, 0f, HandGestureKind.REASSURING_CHEST_TOUCH)
            CharacterEmotion.CONFIDENCE -> BodySpec(PostureKind.OPEN_CONFIDENT, 2f, 0f, 1f, 0f, 0f, HandGestureKind.PRESENT_BENEFITS)
            CharacterEmotion.EMPATHY -> BodySpec(PostureKind.LEAN_FORWARD_ATTENTIVE, 5f, 0f, 6f, 4f, 4f, HandGestureKind.REASSURING_CHEST_TOUCH)
            else -> BodySpec(PostureKind.RELAXED_NEUTRAL, 0f, 0f, 0f, 0f, 0f, HandGestureKind.NONE)
        }
        val body = BodyGestureDynamics(
            posture = bodySpec.posture,
            torsoTiltXDeg = (bodySpec.torsoTilt * (0.6f + expr.toFloat() * 0.4f)),
            torsoTwistYDeg = torsoTwistScaled(bodySpec.posture, bodySpec.bodyOrient),
            headNodXDeg = bodySpec.headNod,
            headTurnYDeg = bodySpec.headTurn,
            shoulderTension = (state.stressLevel * 0.85).safeFiniteIn(0.0, 1.0, 0.1),
            handGesture = if (abs(gestureAmp) < 0.22 && bodySpec.gesture != HandGestureKind.DEFENSIVE_RAISE) HandGestureKind.NONE else bodySpec.gesture,
            gestureAmplitude = gestureAmp,
            bodyOrientationDeg = bodySpec.bodyOrient,
            transitionDurationMs = transitionDurationMs,
        )

        return MultichannelBundle(facial, gaze, vocal, respiratory, body)
    }

    private fun torsoTwistScaled(posture: PostureKind, orient: Float): Float =
        if (posture == PostureKind.CLOSED_DEFENSIVE) orient * 0.35f else orient * 0.2f

    private data class BodySpec(
        val posture: PostureKind,
        val torsoTilt: Float,
        val torsoTwist: Float,
        val headNod: Float,
        val headTurn: Float,
        val bodyOrient: Float,
        val gesture: HandGestureKind,
    )
}

/**
 * Stateful real-time interactive avatar session (Script 02 Phase 5).
 * Strictly distinguishes observable interaction signals from bounded-confidence inferred states.
 * Never claims certainty about a user's private emotions.
 */
class InteractiveAvatarSession(
    private val profile: CharacterBehaviorProfile,
    private val engine: NeuroEmotionalBehaviorEngine = NeuroEmotionalBehaviorEngine(),
    private val maxContextTurns: Int = 12,
) {
    private val safeProfile = profile.clamped()
    private var currentState = CharacterEmotionalState()
    private var turnCounter = 0
    private val context = ArrayDeque<ConversationContextEntry>()

    @Synchronized
    fun currentEmotionState(): CharacterEmotionalState = currentState

    @Synchronized
    fun contextHistory(): List<ConversationContextEntry> = context.toList()

    @Synchronized
    fun handleInteraction(signal: AvatarInteractionSignal): InteractiveAvatarResponse {
        turnCounter += 1
        val cappedConfidence = if (signal.epistemicKind == SignalEpistemicKind.INFERRED_STATE) {
            signal.inferenceConfidence.safeFiniteIn(0.0, 0.65, 0.35)
        } else {
            1.0
        }
        val stimulus = SceneStimulus(
            stimulusId = signal.signalId,
            kind = signal.stimulusKind,
            description = signal.observableCue.ifBlank { signal.userUtterance.take(120) },
            intensity = signal.intensity.safeFiniteIn(0.1, 1.0, 0.6),
            targetId = signal.targetId,
            dialogueLine = signal.userUtterance,
            durationMs = 2_400L,
        )
        val plan = engine.buildSceneBehaviorPlan(
            sceneTitle = "Interactive Turn $turnCounter",
            useCase = CreativeUseCase.DIALOGUE_SCENE,
            profile = safeProfile,
            stimuli = listOf(stimulus),
            initialState = currentState,
        )
        val beat = plan.beats.last()
        currentState = beat.finalState

        context.addLast(
            ConversationContextEntry(
                turnNumber = turnCounter,
                userText = signal.userUtterance.take(240),
                avatarEmotion = beat.finalState.emotion,
                epistemicKind = signal.epistemicKind,
            )
        )
        while (context.size > maxContextTurns.coerceAtLeast(1)) {
            context.removeFirst()
        }

        return InteractiveAvatarResponse(
            characterId = safeProfile.characterId,
            turnNumber = turnCounter,
            responseBeat = beat,
            observedSignalSummary = signal.observableCue.ifBlank { "direct_user_utterance" },
            epistemicKind = signal.epistemicKind,
            inferenceConfidenceCapped = cappedConfidence,
            contextWindowSize = context.size,
            privateUserEmotionClaimed = false,
        )
    }

    @Synchronized
    fun recoverAfterSilence(elapsedMs: Long): CharacterEmotionalState {
        currentState = engine.stepRecovery(currentState, elapsedMs, safeProfile)
        return currentState
    }
}

