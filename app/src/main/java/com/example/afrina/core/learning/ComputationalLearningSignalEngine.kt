package com.example.afrina.core.learning

import kotlin.math.abs

/**
 * Computational learning variable tracker (NOT biological hormones or emotional states).
 * Completely independent from AffectiveRegulationEngine so avatar/persona affect can never
 * hijack objective learning rewards.
 *
 * - dopamine: reward prediction error & verified objective outcome success
 * - serotonin: learning stability (dampens noisy swings)
 * - endorphin: sustained verified positive reinforcement
 * - cortisol: objective error rate and task difficulty
 * - curiosity: uncertainty-driven exploration & improvement
 */
class ComputationalLearningSignalEngine {

    fun updateSignals(
        current: ComputationalLearningSignals,
        evaluation: EvaluationDimensions,
        predictedConfidence: Double,
        taskDifficulty: Double,
        isInsufficientEvidence: Boolean,
        isPureFlatteryWithoutTruth: Boolean,
        isSelfCorrection: Boolean,
        policy: AdaptiveLearningPolicy,
    ): ComputationalLearningSignals {
        if (!policy.learningEnabled || policy.freezeAdaptation) {
            return current.clamped()
        }

        val maxDelta = policy.maxSignalDeltaPerEvent.coerceIn(0.01, 0.30)
        val objective = evaluation.objectiveScore.coerceIn(0.0, 1.0)
        val confidence = predictedConfidence.coerceIn(0.0, 1.0)
        val difficulty = taskDifficulty.coerceIn(0.0, 1.0)
        val rpe = (objective - confidence).coerceIn(-1.0, 1.0)
        val stabilityDamping = 1.0 - (current.serotonin * 0.45)

        val dopamineDelta = if (isPureFlatteryWithoutTruth) {
            // Never reward praise/approval without objective truth support.
            if (objective < 0.5) clamp(-0.04, -maxDelta, maxDelta) else 0.0
        } else {
            clamp(rpe * 0.35 * stabilityDamping, -maxDelta, maxDelta)
        }

        val isVolatile = abs(rpe) > 0.30 || isInsufficientEvidence
        val serotoninDelta = if (isVolatile) {
            clamp(-0.03 * (1.0 - difficulty * 0.2), -maxDelta, maxDelta)
        } else {
            clamp(0.025 * (1.0 - abs(rpe)), -maxDelta, maxDelta)
        }

        val endorphinDelta = when {
            isPureFlatteryWithoutTruth -> 0.0
            objective >= 0.72 && evaluation.evidenceQuality >= 0.55 -> clamp(0.04 * objective, -maxDelta, maxDelta)
            objective < 0.45 -> clamp(-0.03, -maxDelta, maxDelta)
            else -> 0.0
        }

        val errorMagnitude = (1.0 - objective).coerceIn(0.0, 1.0)
        val cortisolDelta = when {
            isSelfCorrection -> clamp(errorMagnitude * 0.06 - 0.02, -maxDelta, maxDelta)
            errorMagnitude > 0.35 -> clamp((errorMagnitude * 0.14) + (difficulty * 0.04), -maxDelta, maxDelta)
            objective >= 0.75 -> clamp(-0.03, -maxDelta, maxDelta)
            else -> clamp(difficulty * 0.02 - 0.01, -maxDelta, maxDelta)
        }

        val curiosityDelta = when {
            isInsufficientEvidence -> clamp(0.09, -maxDelta, maxDelta)
            abs(rpe) > 0.20 -> clamp(0.06, -maxDelta, maxDelta)
            objective >= 0.85 && evaluation.evidenceQuality >= 0.80 -> clamp(-0.02, -maxDelta, maxDelta)
            else -> 0.0
        }

        return ComputationalLearningSignals(
            dopamine = current.dopamine + dopamineDelta,
            serotonin = current.serotonin + serotoninDelta,
            endorphin = current.endorphin + endorphinDelta,
            cortisol = current.cortisol + cortisolDelta,
            curiosity = current.curiosity + curiosityDelta,
            lastRewardPredictionError = rpe,
            isComputationalOnly = true,
        ).clamped()
    }

    private fun clamp(value: Double, min: Double, max: Double): Double =
        value.coerceIn(min, max)
}
