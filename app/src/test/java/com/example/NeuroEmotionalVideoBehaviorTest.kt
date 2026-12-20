package com.example

import com.example.afrina.core.cloudvideo.CloudVideoLimits
import com.example.afrina.core.videobehavior.BehaviorChannel
import com.example.afrina.core.videobehavior.BehaviorSupportLevel
import com.example.afrina.core.videobehavior.CharacterBehaviorProfile
import com.example.afrina.core.videobehavior.CharacterEmotion
import com.example.afrina.core.videobehavior.CreativeUseCase
import com.example.afrina.core.videobehavior.DialogueTurnInput
import com.example.afrina.core.videobehavior.HandGestureKind
import com.example.afrina.core.videobehavior.NeuroEmotionalBehaviorEngine
import com.example.afrina.core.videobehavior.PostureKind
import com.example.afrina.core.videobehavior.SceneStimulus
import com.example.afrina.core.videobehavior.StimulusKind
import com.example.afrina.core.videobehavior.VideoProviderBehaviorMapper
import com.example.afrina.core.videobehavior.VocalDeliveryStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuroEmotionalVideoBehaviorTest {

    private val engine = NeuroEmotionalBehaviorEngine()
    private val mapper = VideoProviderBehaviorMapper()

    @Test
    fun `stimulus-response chains produce coherent emotional transitions and recovery`() {
        val stimuli = listOf(
            SceneStimulus("s1", StimulusKind.UNEXPECTED_EVENT, "Sudden chime off-camera", intensity = 0.8),
            SceneStimulus("s2", StimulusKind.AMBIGUOUS_INFORMATION, "Unclear product label", intensity = 0.7),
            SceneStimulus("s3", StimulusKind.THREAT_OR_RISK, "Glass nearly falls", intensity = 0.9),
            SceneStimulus("s4", StimulusKind.PROBLEM_RESOLVED, "Glass caught safely", intensity = 0.8),
        )
        val plan = engine.buildSceneBehaviorPlan(
            sceneTitle = "Story Reaction Sequence",
            useCase = CreativeUseCase.STORYTELLING,
            profile = CharacterBehaviorProfile.ENERGETIC_STORYTELLER,
            stimuli = stimuli,
        )

        assertTrue(plan.coherentAcrossChannels)
        assertFalse(plan.videoActuallyRendered)

        val emotions = plan.beats.map { it.finalState.emotion }
        assertTrue(emotions.containsAll(listOf(
            CharacterEmotion.SURPRISE,
            CharacterEmotion.CURIOSITY,
            CharacterEmotion.CONFUSION,
            CharacterEmotion.HESITATION,
            CharacterEmotion.FEAR,
            CharacterEmotion.DEFENSIVE_ALERT,
            CharacterEmotion.RELIEF,
        )))

        // Fear & defensive beats must show protective posture, no happy smile, elevated breathing
        val fearBeat = plan.beats.first { it.finalState.emotion == CharacterEmotion.FEAR }
        assertEquals(PostureKind.CLOSED_DEFENSIVE, fearBeat.body.posture)
        assertEquals(HandGestureKind.DEFENSIVE_RAISE, fearBeat.body.handGesture)
        assertEquals(VocalDeliveryStyle.WHISPERING, fearBeat.vocal.deliveryStyle)
        assertTrue(fearBeat.facial.smileIntensity < 0.05)
        assertTrue(fearBeat.respiratory.breathsPerMinute >= 18)

        // Relief beat must enter recovery with deeper breathing and sigh
        val reliefBeat = plan.beats.first { it.finalState.emotion == CharacterEmotion.RELIEF }
        assertTrue(reliefBeat.emotionalTransition.recoveryPhase)
        assertTrue(reliefBeat.respiratory.recoveryBreathingActive)
        assertTrue(reliefBeat.respiratory.hasSigh)
        assertTrue(reliefBeat.respiratory.breathsPerMinute < fearBeat.respiratory.breathsPerMinute)
        assertTrue(reliefBeat.finalState.stressLevel < fearBeat.finalState.stressLevel)

        // Timeline continuity across all beats
        for (i in 1 until plan.beats.size) {
            val prev = plan.beats[i - 1]
            val curr = plan.beats[i]
            assertEquals(prev.startMs + prev.durationMs, curr.startMs)
            assertEquals(prev.finalState.emotion, curr.initialState.emotion)
        }
    }

    @Test
    fun `product presentation arc coordinates curiosity, interest, smile, and confident pitch`() {
        val plan = engine.buildProductPresentationArc(
            productName = "Smart Kettle Pro",
            profile = CharacterBehaviorProfile.EXPRESSIVE_PRESENTER,
            benefitPitchLine = "Boils water quietly in ninety seconds with precise temperature control.",
        )

        assertTrue(plan.coherentAcrossChannels)
        assertEquals(CreativeUseCase.PRODUCT_PRESENTATION, plan.useCase)
        val emotions = plan.beats.map { it.finalState.emotion }
        assertEquals(
            listOf(
                CharacterEmotion.CURIOSITY,
                CharacterEmotion.INTEREST,
                CharacterEmotion.HAPPINESS,
                CharacterEmotion.CONFIDENCE,
            ),
            emotions,
        )

        val curiousBeat = plan.beats[0]
        assertEquals("Smart Kettle Pro", curiousBeat.gaze.gazeTarget)
        assertEquals(HandGestureKind.EXAMINE_OBJECT, curiousBeat.body.handGesture)

        val happyBeat = plan.beats[2]
        assertTrue(happyBeat.facial.smileIntensity > 0.35)

        val pitchBeat = plan.beats[3]
        assertEquals("camera", pitchBeat.gaze.gazeTarget)
        assertEquals(HandGestureKind.PRESENT_BENEFITS, pitchBeat.body.handGesture)
        assertEquals(VocalDeliveryStyle.WARM_CONFIDENT, pitchBeat.vocal.deliveryStyle)
        assertTrue(pitchBeat.finalState.confidence >= 0.85)
    }

    @Test
    fun `different character profiles react distinctly to identical stimulus`() {
        val stimulus = listOf(
            SceneStimulus("news", StimulusKind.POSITIVE_NEWS, "Launch hits target", intensity = 0.85)
        )
        val expressive = engine.buildSceneBehaviorPlan(
            "Launch Reaction", CreativeUseCase.SOCIAL_MEDIA_CONTENT,
            CharacterBehaviorProfile.EXPRESSIVE_PRESENTER, stimulus
        ).beats.first()
        val reserved = engine.buildSceneBehaviorPlan(
            "Launch Reaction", CreativeUseCase.EDUCATIONAL_VIDEO,
            CharacterBehaviorProfile.RESERVED_SPECIALIST, stimulus
        ).beats.first()

        assertTrue(expressive.facial.smileIntensity > reserved.facial.smileIntensity)
        assertTrue(expressive.body.gestureAmplitude > reserved.body.gestureAmplitude)
        assertTrue(expressive.vocal.speakingRateMultiplier > reserved.vocal.speakingRateMultiplier)
        assertTrue(expressive.finalState.intensity > reserved.finalState.intensity)
    }

    @Test
    fun `multi-character dialogue exchanges attention and produces reciprocal reactions`() {
        val host = CharacterBehaviorProfile.EXPRESSIVE_PRESENTER
        val guest = CharacterBehaviorProfile.CALM_EDUCATOR
        val scene = engine.buildDialogueInteractionPlan(
            sceneTitle = "Two-Character Product Q&A",
            profiles = listOf(host, guest),
            turns = listOf(
                DialogueTurnInput(
                    turnId = "t1",
                    speakerId = host.characterId,
                    listenerIds = listOf(guest.characterId),
                    stimulusKind = StimulusKind.POSITIVE_NEWS,
                    lineText = "Customers love how quickly it heats up!",
                    durationMs = 2_400L,
                ),
                DialogueTurnInput(
                    turnId = "t2",
                    speakerId = guest.characterId,
                    listenerIds = listOf(host.characterId),
                    stimulusKind = StimulusKind.DIRECT_DIALOGUE,
                    lineText = "And the thermal insulation keeps it warm safely.",
                    durationMs = 2_800L,
                ),
            ),
        )

        val hostPlan = scene.characterPlans.getValue(host.characterId)
        val guestPlan = scene.characterPlans.getValue(guest.characterId)
        assertTrue(hostPlan.coherentAcrossChannels)
        assertTrue(guestPlan.coherentAcrossChannels)
        assertEquals(hostPlan.totalDurationMs, guestPlan.totalDurationMs)
        assertFalse(scene.videoActuallyRendered)

        // During turn 1 guest reacts to host's happiness with gaze targeting host
        val guestRx = guestPlan.beats.first()
        assertEquals(host.characterId, guestRx.gaze.gazeTarget)
        assertEquals(CharacterEmotion.HAPPINESS, guestRx.finalState.emotion)

        // During turn 2 host listens attentively targeting guest
        val hostRx = hostPlan.beats.last()
        assertEquals(guest.characterId, hostRx.gaze.gazeTarget)
        assertEquals(CharacterEmotion.INTEREST, hostRx.finalState.emotion)
    }

    @Test
    fun `provider compatibility mapper reports honest capabilities, limitations, and real bridges`() {
        val reports = mapper.inspectCompatibilityMatrix(
            vertexVeoGatewayConfigured = false,
            firebaseBlazeConfigured = false,
            androidTtsReady = true,
        )
        assertTrue(reports.isNotEmpty())
        assertTrue(reports.all { !it.actualVideoGenerated })

        val veo = reports.first { it.providerId == "google-vertex-ai-veo" }
        assertEquals(BehaviorSupportLevel.PROMPT_GUIDED_ONLY, veo.supportLevel)
        assertFalse(veo.runtimeCurrentlyReady)
        assertTrue(veo.unsupportedChannels.contains(BehaviorChannel.VOCAL_DYNAMICS))

        val rig = reports.first { it.providerId == "local-3d-procedural-rig" }
        assertEquals(BehaviorSupportLevel.PARTIAL_PARAMETER_CONTROL, rig.supportLevel)
        assertTrue(rig.unsupportedChannels.contains(BehaviorChannel.FACIAL_DYNAMICS))

        val composer = reports.first { it.providerId == "local-mediacodec-composer" }
        assertEquals(BehaviorSupportLevel.STATIC_KEYFRAME_ONLY, composer.supportLevel)

        val tts = reports.first { it.providerId == "android-system-tts" }
        assertTrue(tts.runtimeCurrentlyReady)
        assertEquals(BehaviorSupportLevel.PARTIAL_PARAMETER_CONTROL, tts.supportLevel)

        // Bridge outputs respect real module constraints
        val plan = engine.buildProductPresentationArc("Studio Mic")
        val veoSpec = mapper.toVeoPromptSpec(plan)
        assertTrue(veoSpec.prompt.length <= CloudVideoLimits.MAX_PROMPT_LENGTH)
        assertTrue(veoSpec.motionGuidance.length <= CloudVideoLimits.MAX_GUIDANCE_LENGTH)
        assertTrue(veoSpec.styleGuidance.length <= CloudVideoLimits.MAX_GUIDANCE_LENGTH)
        assertTrue(veoSpec.requestedDurationSeconds in listOf(5, 6, 8))

        val pose = mapper.toAvatarRigPose(plan.beats.first(), elapsedSec = 0.5f)
        assertTrue(pose.breathScaleXZ in 0.95f..1.05f)
        assertTrue(pose.leftElbowXDeg < 0f)

        val ttsSpecs = mapper.toTtsSegmentSpecs(plan)
        assertEquals(1, ttsSpecs.size)
        assertTrue(ttsSpecs.first().pitch in 0.6f..1.5f)
        assertTrue(ttsSpecs.first().speechRate in 0.6f..1.8f)
        assertFalse(ttsSpecs.first().whisperSupported)
        assertFalse(ttsSpecs.first().voiceTremorSupported)
        assertFalse(ttsSpecs.first().sighSynthesisSupported)

        val cues = mapper.toSubtitleCues(plan)
        assertEquals(1, cues.size)
        assertTrue(cues.first().endTimeMs > cues.first().startTimeMs)
    }

    @Test
    fun `all 12 requested emotions, invalid inputs, recovery, and simultaneous stimuli stay bounded`() {
        val requiredEmotions = listOf(
            CharacterEmotion.JOY,
            CharacterEmotion.SADNESS,
            CharacterEmotion.ANXIETY,
            CharacterEmotion.EXCITEMENT,
            CharacterEmotion.SHYNESS,
            CharacterEmotion.ANGER,
            CharacterEmotion.TENDERNESS,
            CharacterEmotion.LONGING,
            CharacterEmotion.CURIOSITY,
            CharacterEmotion.SURPRISE,
            CharacterEmotion.RELIEF,
            CharacterEmotion.CONFIDENCE,
        )
        assertTrue(CharacterEmotion.entries.containsAll(requiredEmotions))

        // Invalid NaN/Infinity/negative inputs must sanitize cleanly without NaN leakage
        val dirtyPlan = engine.buildSceneBehaviorPlan(
            sceneTitle = "Invalid Input Guard",
            useCase = CreativeUseCase.CHARACTER_SHORT,
            profile = CharacterBehaviorProfile(
                characterId = "dirty",
                displayName = "Dirty",
                expressiveness = Double.NaN,
                emotionalSensitivity = Double.POSITIVE_INFINITY,
                gestureFrequency = -5.0,
                eyeContactPreference = Double.NaN,
                speakingRhythmBaseline = Double.NaN,
                behavioralRestraint = Double.NEGATIVE_INFINITY,
                recoverySpeed = Double.NaN,
            ),
            stimuli = listOf(
                SceneStimulus("nan-stim", StimulusKind.COMPLIMENT_OR_AFFECTION, "Warm praise", intensity = Double.NaN, durationMs = -100L),
                SceneStimulus("loss-stim", StimulusKind.LOSS_OR_DISTANCE, "Farewell", intensity = 9.0, durationMs = 2_000L),
                SceneStimulus("conflict-stim", StimulusKind.OBSTACLE_OR_CONFLICT, "Blocked path", intensity = 0.85, durationMs = 1_500L),
                SceneStimulus("spot-stim", StimulusKind.SOCIAL_SPOTLIGHT, "Spotlight", intensity = 0.8, durationMs = 1_500L),
            ),
        )
        assertTrue(dirtyPlan.coherentAcrossChannels)
        assertTrue(dirtyPlan.beats.all { it.finalState.valence.isFinite() && it.respiratory.speechBreathSyncRatio in 0.5f..1.0f })

        // Multiple simultaneous stimuli blend smoothly without overflow
        val baseState = com.example.afrina.core.videobehavior.CharacterEmotionalState()
        val blended = engine.processSimultaneousStimuli(
            current = baseState,
            stimuli = listOf(
                SceneStimulus("pos", StimulusKind.POSITIVE_NEWS, "Good news", intensity = 0.9),
                SceneStimulus("threat", StimulusKind.THREAT_OR_RISK, "Small risk", intensity = 0.4),
            ),
            profile = CharacterBehaviorProfile.EXPRESSIVE_PRESENTER,
        )
        assertTrue(blended.valence.isFinite() && blended.valence in -1.0..1.0)
        assertTrue(blended.stressLevel > 0.08 && blended.stressLevel < 0.85)

        // Time-dependent recovery decays stress and intensity toward baseline
        val stressed = blended.copy(emotion = CharacterEmotion.ANXIETY, intensity = 0.92, stressLevel = 0.85, arousal = 0.88)
        val after5s = engine.stepRecovery(stressed, elapsedMs = 5_000L, profile = CharacterBehaviorProfile.CALM_EDUCATOR)
        val afterNegative = engine.stepRecovery(stressed, elapsedMs = -1_000L, profile = CharacterBehaviorProfile.CALM_EDUCATOR)
        assertTrue(after5s.stressLevel < stressed.stressLevel)
        assertTrue(after5s.intensity < stressed.intensity)
        assertEquals(stressed.stressLevel, afterNegative.stressLevel, 0.001)
    }

    @Test
    fun `interactive avatar maintains context, respects observable vs inferred epistemic limits, and recovers`() {
        val session = com.example.afrina.core.videobehavior.InteractiveAvatarSession(
            profile = CharacterBehaviorProfile.EXPRESSIVE_PRESENTER,
            engine = engine,
            maxContextTurns = 3,
        )
        val resp1 = session.handleInteraction(
            com.example.afrina.core.videobehavior.AvatarInteractionSignal(
                signalId = "sig-1",
                userUtterance = "Thank you, that was really helpful!",
                observableCue = "explicit positive text",
                stimulusKind = StimulusKind.COMPLIMENT_OR_AFFECTION,
                intensity = 0.85,
                epistemicKind = com.example.afrina.core.videobehavior.SignalEpistemicKind.INFERRED_STATE,
                inferenceConfidence = 0.99, // Must be capped to <= 0.65
            )
        )
        assertFalse(resp1.privateUserEmotionClaimed)
        assertTrue(resp1.inferenceConfidenceCapped <= 0.65)
        assertEquals(CharacterEmotion.JOY, resp1.responseBeat.finalState.emotion)
        assertTrue(resp1.responseBeat.vocal.hasLaughter || resp1.responseBeat.facial.smileIntensity > 0.5)

        val resp2 = session.handleInteraction(
            com.example.afrina.core.videobehavior.AvatarInteractionSignal(
                signalId = "sig-2",
                userUtterance = "Wait, this step feels risky.",
                observableCue = "explicit risk keyword",
                stimulusKind = StimulusKind.OBSTACLE_OR_CONFLICT,
                intensity = 0.78,
                epistemicKind = com.example.afrina.core.videobehavior.SignalEpistemicKind.OBSERVABLE_SIGNAL,
            )
        )
        assertEquals(2, resp2.contextWindowSize)
        assertEquals(2, session.contextHistory().size)
        val recovered = session.recoverAfterSilence(elapsedMs = 8_000L)
        assertTrue(recovered.stressLevel < resp2.responseBeat.finalState.stressLevel)
    }
}

