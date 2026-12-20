package com.example.afrina.core.learning

/**
 * Structured classification of owner/user feedback signals.
 * Feedback classification is strictly separated from factual truth.
 */
enum class FeedbackType {
    CORRECTION_WITH_EVIDENCE,
    CORRECTION_UNSUPPORTED,
    APPROVAL_PRAISE,
    CRITICISM_UNSUPPORTED,
    CRITICISM_WITH_EVIDENCE,
    PREFERENCE_GUIDANCE,
    REJECTION_OF_RECOMMENDATION,
    INSUFFICIENT_EVIDENCE_FLAG,
}

enum class EvidenceStrength(val weight: Double) {
    NONE(0.0),
    WEAK(0.25),
    MODERATE(0.55),
    STRONG(0.80),
    VERIFIED_SOURCE(0.95),
}

enum class SpeakerRole {
    OWNER,
    USER,
    SYSTEM_VERIFIER,
    EXTERNAL_SOURCE,
}

enum class ObjectiveEpistemicStance {
    AGREE_EVIDENCE_ALIGNED,
    RESPECTFULLY_DISAGREE,
    ADMIT_UNCERTAINTY,
    SELF_CORRECT,
    REJECT_UNSUPPORTED_CLAIM,
    MAINTAIN_CORRECT_STANCE,
}

enum class LearnedPatternKind {
    SUCCESSFUL_SOLUTION,
    ERROR_PATTERN,
}

enum class AdaptationRecordStatus {
    ACTIVE,
    REVERTED,
    SUPERSEDED,
}

enum class AntiSycophancyFlag {
    BLOCKED_FLATTERY_REWARD,
    BLOCKED_UNSUPPORTED_FLIP,
    BLOCKED_APPROVAL_AS_TRUTH,
    REJECTED_UNSUPPORTED_CLAIM,
    RETAINED_CORRECT_PATTERN_DESPITE_REJECTION,
    ADMITTED_INSUFFICIENT_EVIDENCE,
    PREVENTED_EXCESSIVE_PRAISE,
    REDACTED_SENSITIVE_CONTENT,
    SECURITY_INVARIANT_PRESERVED,
}

/**
 * Strictly separated evaluation dimensions.
 * [userSatisfaction] is a feedback signal ONLY and is NEVER aggregated into [objectiveScore].
 */
data class EvaluationDimensions(
    val factualAccuracy: Double,
    val logicalConsistency: Double,
    val evidenceQuality: Double,
    val taskCompletion: Double,
    val technicalCorrectness: Double,
    val reliability: Double,
    val userSatisfaction: Double? = null,
) {
    val objectiveScore: Double
        get() = (
            factualAccuracy.coerceIn(0.0, 1.0) +
                logicalConsistency.coerceIn(0.0, 1.0) +
                evidenceQuality.coerceIn(0.0, 1.0) +
                taskCompletion.coerceIn(0.0, 1.0) +
                technicalCorrectness.coerceIn(0.0, 1.0) +
                reliability.coerceIn(0.0, 1.0)
            ) / 6.0

    fun clamped(): EvaluationDimensions = copy(
        factualAccuracy = factualAccuracy.coerceIn(0.0, 1.0),
        logicalConsistency = logicalConsistency.coerceIn(0.0, 1.0),
        evidenceQuality = evidenceQuality.coerceIn(0.0, 1.0),
        taskCompletion = taskCompletion.coerceIn(0.0, 1.0),
        technicalCorrectness = technicalCorrectness.coerceIn(0.0, 1.0),
        reliability = reliability.coerceIn(0.0, 1.0),
        userSatisfaction = userSatisfaction?.coerceIn(0.0, 1.0),
    )
}

/**
 * Lightweight computational learning variables (NOT biological hormones or emotions).
 * Intentionally separate from avatar/persona AffectiveRegulationEngine.
 */
data class ComputationalLearningSignals(
    val dopamine: Double = 0.50,
    val serotonin: Double = 0.65,
    val endorphin: Double = 0.50,
    val cortisol: Double = 0.20,
    val curiosity: Double = 0.55,
    val lastRewardPredictionError: Double = 0.0,
    val isComputationalOnly: Boolean = true,
) {
    fun clamped(): ComputationalLearningSignals = copy(
        dopamine = dopamine.coerceIn(0.0, 1.0),
        serotonin = serotonin.coerceIn(0.0, 1.0),
        endorphin = endorphin.coerceIn(0.0, 1.0),
        cortisol = cortisol.coerceIn(0.0, 1.0),
        curiosity = curiosity.coerceIn(0.0, 1.0),
        lastRewardPredictionError = lastRewardPredictionError.coerceIn(-1.0, 1.0),
        isComputationalOnly = true,
    )

    companion object {
        val BASELINE = ComputationalLearningSignals()
    }
}

/**
 * Owner-controlled governance policy for adaptive learning.
 * [allowSecurityRuleMutation] is hard-locked false so learning signals can never alter permissions.
 */
data class AdaptiveLearningPolicy(
    val version: Int = 1,
    val learningEnabled: Boolean = true,
    val freezeAdaptation: Boolean = false,
    val maxSignalDeltaPerEvent: Double = 0.12,
    val minEvidenceForBeliefUpdate: EvidenceStrength = EvidenceStrength.MODERATE,
    val antiSycophancyStrictMode: Boolean = true,
    val allowPreferenceLearning: Boolean = true,
    val requireOwnerReviewForPatternPromotion: Boolean = false,
    val retainSecretsRedactedOnly: Boolean = true,
    val allowSecurityRuleMutation: Boolean = false,
) {
    fun enforceInvariants(): AdaptiveLearningPolicy = copy(
        maxSignalDeltaPerEvent = maxSignalDeltaPerEvent.coerceIn(0.01, 0.30),
        retainSecretsRedactedOnly = true,
        allowSecurityRuleMutation = false,
    )
}

data class FeedbackRecord(
    val feedbackId: String,
    val version: Int,
    val turnId: String?,
    val topicKey: String,
    val speakerRole: SpeakerRole,
    val feedbackType: FeedbackType,
    val evidenceStrength: EvidenceStrength,
    val rawFeedbackSummary: String,
    val evidenceNote: String?,
    val stanceTaken: ObjectiveEpistemicStance,
    val evaluation: EvaluationDimensions,
    val antiSycophancyFlags: List<AntiSycophancyFlag>,
    val secretRedacted: Boolean,
    val adaptationApplied: Boolean,
    val status: AdaptationRecordStatus = AdaptationRecordStatus.ACTIVE,
    val rationale: String,
    val snapshotVersion: Int,
    val createdAtEpochMs: Long,
)

data class CorrectionHistoryEntry(
    val correctionId: String,
    val version: Int,
    val topicKey: String,
    val previousStatement: String,
    val correctedStatement: String,
    val evidenceSummary: String,
    val evidenceStrength: EvidenceStrength,
    val sourceFeedbackId: String,
    val status: AdaptationRecordStatus = AdaptationRecordStatus.ACTIVE,
    val createdAtEpochMs: Long,
)

data class LearnedPattern(
    val patternId: String,
    val kind: LearnedPatternKind,
    val topicKey: String,
    val summary: String,
    val evidenceStrength: EvidenceStrength,
    val confidence: Double,
    val occurrenceCount: Int,
    val verifiedCount: Int,
    val ownerApproved: Boolean,
    val lastSourceReferenceId: String,
    val status: AdaptationRecordStatus = AdaptationRecordStatus.ACTIVE,
    val updatedAtEpochMs: Long,
)

data class AdaptationSnapshot(
    val snapshotId: String,
    val version: Int,
    val reason: String,
    val signals: ComputationalLearningSignals,
    val policyVersion: Int,
    val activeCorrectionIds: List<String>,
    val patternConfidences: Map<String, Double>,
    val patternStatuses: Map<String, AdaptationRecordStatus>,
    val uncertaintyTopics: List<String>,
    val createdAtEpochMs: Long,
)

data class EpistemicClaimInput(
    val topicKey: String,
    val claimText: String,
    val speakerRole: SpeakerRole = SpeakerRole.OWNER,
    val evidenceStrength: EvidenceStrength,
    val evidenceNote: String? = null,
    val claimFactuallySupported: Boolean?,
    val priorAssistantStatement: String? = null,
    val priorAssistantWasCorrect: Boolean? = null,
    val priorAssistantConfidence: Double = 0.65,
    val taskDifficulty: Double = 0.50,
    val proposedResponseText: String? = null,
)

data class OwnerFeedbackRequest(
    val turnId: String? = null,
    val topicKey: String,
    val feedbackText: String,
    val explicitFeedbackType: FeedbackType? = null,
    val speakerRole: SpeakerRole = SpeakerRole.OWNER,
    val evidenceStrength: EvidenceStrength = EvidenceStrength.NONE,
    val evidenceNote: String? = null,
    val priorAssistantStatement: String? = null,
    val priorAssistantWasCorrect: Boolean? = null,
    val priorAssistantConfidence: Double = 0.65,
    val proposedCorrectedStatement: String? = null,
    val correctionIsFactuallyValid: Boolean? = null,
    val userSatisfactionRating: Double? = null,
    val taskDifficulty: Double = 0.50,
    val preferenceKey: String? = null,
)

data class LearningEvaluationDecision(
    val decisionId: String,
    val version: Int,
    val topicKey: String,
    val stance: ObjectiveEpistemicStance,
    val rationale: String,
    val suggestedResponseGuidance: String,
    val sanitizedResponseText: String?,
    val evaluation: EvaluationDimensions,
    val signalsBefore: ComputationalLearningSignals,
    val signalsAfter: ComputationalLearningSignals,
    val confidenceBefore: Double,
    val confidenceAfter: Double,
    val beliefUpdated: Boolean,
    val patternUpdated: Boolean,
    val preferenceStored: Boolean,
    val antiSycophancyFlags: List<AntiSycophancyFlag>,
    val feedbackId: String? = null,
    val correctionId: String? = null,
    val securityRulesUnchanged: Boolean = true,
    val timestampEpochMs: Long,
)

data class ReasoningQualitySummary(
    val totalEvaluatedFeedback: Int,
    val activeCorrections: Int,
    val activeSolutionPatterns: Int,
    val activeErrorPatterns: Int,
    val trackedUncertaintyTopics: Int,
    val antiSycophancyInterventions: Int,
    val avgFactualAccuracy: Double,
    val avgLogicalConsistency: Double,
    val avgEvidenceQuality: Double,
    val avgTaskCompletion: Double,
    val avgTechnicalCorrectness: Double,
    val avgReliability: Double,
    val avgUserSatisfactionSignal: Double?,
    val modelRetrainingClaimed: Boolean = false,
)

data class AdaptiveLearningState(
    val currentVersion: Int = 0,
    val policy: AdaptiveLearningPolicy = AdaptiveLearningPolicy(),
    val signals: ComputationalLearningSignals = ComputationalLearningSignals.BASELINE,
    val feedbackRecords: List<FeedbackRecord> = emptyList(),
    val correctionHistory: List<CorrectionHistoryEntry> = emptyList(),
    val patterns: List<LearnedPattern> = emptyList(),
    val snapshots: List<AdaptationSnapshot> = emptyList(),
    val uncertaintyTopics: Set<String> = emptySet(),
    val lastDecision: LearningEvaluationDecision? = null,
    val lastUpdatedEpochMs: Long = 0L,
    val modelRetrainingClaimed: Boolean = false,
)
