package com.example.afrina.core.learning

import com.example.afrina.core.assistant.PersistentSharedMemoryBridge
import com.example.afrina.core.data.local.AuditLogDao
import com.example.afrina.core.data.local.AuditLogEntity
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.persona.MemoryLayer
import com.example.afrina.core.persona.MemorySourceKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Optional persistence contract allowing AdaptiveLearningEngine to run with Room in production
 * and either Room/Robolectric or in-memory storage in unit tests.
 */
interface AdaptiveLearningPersistenceStore {
    suspend fun loadState(): PersistedLearningState?
    suspend fun savePolicy(policy: AdaptiveLearningPolicy, currentVersion: Int, signals: ComputationalLearningSignals)
    suspend fun saveFeedback(record: FeedbackRecord)
    suspend fun saveCorrection(entry: CorrectionHistoryEntry)
    suspend fun savePattern(pattern: LearnedPattern)
    suspend fun saveSnapshot(snapshot: AdaptationSnapshot)
}

data class PersistedLearningState(
    val currentVersion: Int,
    val policy: AdaptiveLearningPolicy,
    val signals: ComputationalLearningSignals,
    val feedbackRecords: List<FeedbackRecord>,
    val correctionHistory: List<CorrectionHistoryEntry>,
    val patterns: List<LearnedPattern>,
    val snapshots: List<AdaptationSnapshot>,
)

/**
 * Central Assistant Adaptive Learning Engine.
 *
 * Reuses existing SharedMemoryManager/PersistentSharedMemoryBridge for semantic preferences
 * and existing AuditLogDao for auditable decisions (no duplicate memory or audit systems).
 * Never mutates authorization or security policies.
 */
class AdaptiveLearningEngine(
    private val evaluator: AntiSycophancyEvaluator = AntiSycophancyEvaluator(),
    private val signalEngine: ComputationalLearningSignalEngine = ComputationalLearningSignalEngine(),
    private val memoryBridge: PersistentSharedMemoryBridge? = null,
    private val auditLogDao: AuditLogDao? = null,
    private val persistenceStore: AdaptiveLearningPersistenceStore? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()
    private val stateFlow = MutableStateFlow(AdaptiveLearningState())

    fun observeState(): StateFlow<AdaptiveLearningState> = stateFlow.asStateFlow()
    fun currentState(): AdaptiveLearningState = stateFlow.value

    suspend fun hydrateFromStore() = mutex.withLock {
        val loaded = persistenceStore?.loadState() ?: return@withLock
        val uncertain = loaded.feedbackRecords
            .filter { it.status == AdaptationRecordStatus.ACTIVE && it.stanceTaken == ObjectiveEpistemicStance.ADMIT_UNCERTAINTY }
            .map { it.topicKey }
            .toSet()
        stateFlow.value = AdaptiveLearningState(
            currentVersion = loaded.currentVersion,
            policy = loaded.policy.enforceInvariants(),
            signals = loaded.signals.clamped(),
            feedbackRecords = loaded.feedbackRecords.sortedByDescending { it.createdAtEpochMs },
            correctionHistory = loaded.correctionHistory.sortedByDescending { it.createdAtEpochMs },
            patterns = loaded.patterns.sortedByDescending { it.updatedAtEpochMs },
            snapshots = loaded.snapshots.sortedByDescending { it.version },
            uncertaintyTopics = uncertain,
            lastUpdatedEpochMs = clock(),
            modelRetrainingClaimed = false,
        )
    }

    suspend fun evaluateClaim(input: EpistemicClaimInput): LearningEvaluationDecision = mutex.withLock {
        val now = clock()
        val state = stateFlow.value
        val policy = state.policy.enforceInvariants()
        val assessment = evaluator.evaluateClaim(input, policy)
        val nextSignals = signalEngine.updateSignals(
            current = state.signals,
            evaluation = assessment.evaluation,
            predictedConfidence = input.priorAssistantConfidence,
            taskDifficulty = input.taskDifficulty,
            isInsufficientEvidence = assessment.isInsufficientEvidence,
            isPureFlatteryWithoutTruth = false,
            isSelfCorrection = assessment.stance == ObjectiveEpistemicStance.SELF_CORRECT,
            policy = policy,
        )
        val nextVersion = if (policy.learningEnabled && !policy.freezeAdaptation) {
            state.currentVersion + 1
        } else {
            state.currentVersion
        }
        val nextUncertainty = if (assessment.shouldRecordUncertainty) {
            state.uncertaintyTopics + input.topicKey
        } else if (input.evidenceStrength.weight >= policy.minEvidenceForBeliefUpdate.weight && input.claimFactuallySupported == true) {
            state.uncertaintyTopics - input.topicKey
        } else {
            state.uncertaintyTopics
        }
        val decision = LearningEvaluationDecision(
            decisionId = "ld-${UUID.randomUUID().toString().take(8)}",
            version = nextVersion,
            topicKey = input.topicKey,
            stance = assessment.stance,
            rationale = assessment.rationale,
            suggestedResponseGuidance = assessment.responseGuidance,
            sanitizedResponseText = assessment.sanitizedResponseText,
            evaluation = assessment.evaluation,
            signalsBefore = state.signals,
            signalsAfter = nextSignals,
            confidenceBefore = input.priorAssistantConfidence.coerceIn(0.0, 1.0),
            confidenceAfter = assessment.confidenceAfter,
            beliefUpdated = policy.learningEnabled && !policy.freezeAdaptation &&
                assessment.stance == ObjectiveEpistemicStance.SELF_CORRECT,
            patternUpdated = false,
            preferenceStored = false,
            antiSycophancyFlags = assessment.antiSycophancyFlags,
            securityRulesUnchanged = true,
            timestampEpochMs = now,
        )
        stateFlow.value = state.copy(
            currentVersion = nextVersion,
            signals = nextSignals,
            uncertaintyTopics = nextUncertainty,
            lastDecision = decision,
            lastUpdatedEpochMs = now,
        )
        if (nextVersion != state.currentVersion) {
            persistenceStore?.savePolicy(policy, nextVersion, nextSignals)
        }
        recordAudit(
            action = "ADAPTIVE_CLAIM_${decision.stance.name}",
            target = input.topicKey,
            outcome = "v$nextVersion obj=${"%.2f".format(decision.evaluation.objectiveScore)} flags=${decision.antiSycophancyFlags.size}",
            now = now,
        )
        decision
    }

    suspend fun submitOwnerFeedback(request: OwnerFeedbackRequest): LearningEvaluationDecision = mutex.withLock {
        val now = clock()
        val state = stateFlow.value
        val policy = state.policy.enforceInvariants()
        val redactedFeedback = evaluator.redactSecrets(request.feedbackText)
        val redactedEvidence = request.evidenceNote?.let { evaluator.redactSecrets(it) }
        val redactedCorrection = request.proposedCorrectedStatement?.let { evaluator.redactSecrets(it) }
        val anyRedacted = redactedFeedback.redacted || (redactedEvidence?.redacted == true) || (redactedCorrection?.redacted == true)

        val assessment = evaluator.evaluateFeedback(
            request = request.copy(
                feedbackText = redactedFeedback.text,
                evidenceNote = redactedEvidence?.text,
                proposedCorrectedStatement = redactedCorrection?.text,
            ),
            policy = policy,
        )
        val flags = if (anyRedacted) {
            assessment.antiSycophancyFlags + AntiSycophancyFlag.REDACTED_SENSITIVE_CONTENT
        } else {
            assessment.antiSycophancyFlags
        }

        val canAdapt = policy.learningEnabled && !policy.freezeAdaptation
        val nextVersion = state.currentVersion + 1

        // Snapshot prior state before applying changes so any adaptation is reversible.
        val snapshot = AdaptationSnapshot(
            snapshotId = "snap-${UUID.randomUUID().toString().take(8)}",
            version = state.currentVersion,
            reason = "Pre-feedback snapshot for ${request.topicKey}",
            signals = state.signals,
            policyVersion = policy.version,
            activeCorrectionIds = state.correctionHistory.filter { it.status == AdaptationRecordStatus.ACTIVE }.map { it.correctionId },
            patternConfidences = state.patterns.associate { it.patternId to it.confidence },
            patternStatuses = state.patterns.associate { it.patternId to it.status },
            uncertaintyTopics = state.uncertaintyTopics.toList(),
            createdAtEpochMs = now,
        )

        val nextSignals = signalEngine.updateSignals(
            current = state.signals,
            evaluation = assessment.evaluation,
            predictedConfidence = request.priorAssistantConfidence,
            taskDifficulty = request.taskDifficulty,
            isInsufficientEvidence = assessment.isInsufficientEvidence,
            isPureFlatteryWithoutTruth = assessment.isPureFlatteryWithoutTruth,
            isSelfCorrection = assessment.stance == ObjectiveEpistemicStance.SELF_CORRECT && assessment.shouldApplyCorrection,
            policy = policy,
        )

        var newCorrection: CorrectionHistoryEntry? = null
        var updatedPatterns = state.patterns
        var patternChanged = false
        var preferenceStored = false

        val feedbackId = "fb-${UUID.randomUUID().toString().take(8)}"

        if (canAdapt && assessment.shouldApplyCorrection && !redactedCorrection?.text.isNullOrBlank()) {
            val correction = CorrectionHistoryEntry(
                correctionId = "cor-${UUID.randomUUID().toString().take(8)}",
                version = nextVersion,
                topicKey = request.topicKey,
                previousStatement = request.priorAssistantStatement?.let { evaluator.redactSecrets(it).text }.orEmpty(),
                correctedStatement = redactedCorrection.text,
                evidenceSummary = redactedEvidence?.text.orEmpty(),
                evidenceStrength = request.evidenceStrength,
                sourceFeedbackId = feedbackId,
                status = AdaptationRecordStatus.ACTIVE,
                createdAtEpochMs = now,
            )
            newCorrection = correction
            // Mark prior error pattern or create updated solution pattern
            val (afterPattern, changed) = upsertPatternInternal(
                existing = updatedPatterns,
                kind = LearnedPatternKind.SUCCESSFUL_SOLUTION,
                topicKey = request.topicKey,
                summary = correction.correctedStatement,
                evidenceStrength = request.evidenceStrength,
                confidence = assessment.confidenceAfter,
                ownerApproved = !policy.requireOwnerReviewForPatternPromotion || request.speakerRole == SpeakerRole.OWNER,
                sourceRef = correction.correctionId,
                now = now,
            )
            updatedPatterns = afterPattern
            patternChanged = changed
            persistenceStore?.saveCorrection(correction)
            updatedPatterns.firstOrNull { it.lastSourceReferenceId == correction.correctionId }?.let {
                persistenceStore?.savePattern(it)
            }
        } else if (canAdapt && assessment.isPureFlatteryWithoutTruth && request.priorAssistantWasCorrect == false) {
            // Track recurring error pattern when praise masked an actual error
            val (afterPattern, changed) = upsertPatternInternal(
                existing = updatedPatterns,
                kind = LearnedPatternKind.ERROR_PATTERN,
                topicKey = request.topicKey,
                summary = "Error received unearned positive feedback: ${request.priorAssistantStatement?.let { evaluator.redactSecrets(it).text } ?: request.topicKey}",
                evidenceStrength = EvidenceStrength.MODERATE,
                confidence = 0.75,
                ownerApproved = false,
                sourceRef = feedbackId,
                now = now,
            )
            updatedPatterns = afterPattern
            patternChanged = changed
            updatedPatterns.firstOrNull { it.lastSourceReferenceId == feedbackId }?.let {
                persistenceStore?.savePattern(it)
            }
        }

        if (canAdapt && assessment.shouldStorePreference) {
            val prefKey = request.preferenceKey ?: "pref.${request.topicKey}"
            memoryBridge?.recordAndPersist(
                layer = MemoryLayer.LONG_TERM_SEMANTIC_PREFERENCE,
                contentSummary = redactedFeedback.text,
                sourcePersona = AfrinaPersona.NAFAS,
                sourceKind = MemorySourceKind.OWNER_DIRECT,
                sourceReferenceId = feedbackId,
                dataClassification = DataClassification.PROJECT_CODE,
                preferenceKey = prefKey,
                ownerDirect = request.speakerRole == SpeakerRole.OWNER,
            )
            preferenceStored = true
        }

        val feedbackRecord = FeedbackRecord(
            feedbackId = feedbackId,
            version = nextVersion,
            turnId = request.turnId,
            topicKey = request.topicKey,
            speakerRole = request.speakerRole,
            feedbackType = assessment.classifiedType,
            evidenceStrength = request.evidenceStrength,
            rawFeedbackSummary = redactedFeedback.text,
            evidenceNote = redactedEvidence?.text,
            stanceTaken = assessment.stance,
            evaluation = assessment.evaluation,
            antiSycophancyFlags = flags,
            secretRedacted = anyRedacted,
            adaptationApplied = canAdapt && (newCorrection != null || patternChanged || preferenceStored || nextSignals != state.signals),
            status = AdaptationRecordStatus.ACTIVE,
            rationale = assessment.rationale,
            snapshotVersion = snapshot.version,
            createdAtEpochMs = now,
        )

        val nextUncertainty = when {
            assessment.shouldRecordUncertainty -> state.uncertaintyTopics + request.topicKey
            newCorrection != null -> state.uncertaintyTopics - request.topicKey
            else -> state.uncertaintyTopics
        }

        val decision = LearningEvaluationDecision(
            decisionId = "ld-${UUID.randomUUID().toString().take(8)}",
            version = nextVersion,
            topicKey = request.topicKey,
            stance = assessment.stance,
            rationale = assessment.rationale,
            suggestedResponseGuidance = assessment.responseGuidance,
            sanitizedResponseText = null,
            evaluation = assessment.evaluation,
            signalsBefore = state.signals,
            signalsAfter = nextSignals,
            confidenceBefore = request.priorAssistantConfidence.coerceIn(0.0, 1.0),
            confidenceAfter = assessment.confidenceAfter,
            beliefUpdated = newCorrection != null,
            patternUpdated = patternChanged,
            preferenceStored = preferenceStored,
            antiSycophancyFlags = flags,
            feedbackId = feedbackId,
            correctionId = newCorrection?.correctionId,
            securityRulesUnchanged = true,
            timestampEpochMs = now,
        )

        stateFlow.value = state.copy(
            currentVersion = nextVersion,
            signals = nextSignals,
            feedbackRecords = listOf(feedbackRecord) + state.feedbackRecords,
            correctionHistory = if (newCorrection != null) {
                listOf(newCorrection) + state.correctionHistory
            } else {
                state.correctionHistory
            },
            patterns = updatedPatterns,
            snapshots = (listOf(snapshot) + state.snapshots).take(50),
            uncertaintyTopics = nextUncertainty,
            lastDecision = decision,
            lastUpdatedEpochMs = now,
        )

        persistenceStore?.saveSnapshot(snapshot)
        persistenceStore?.saveFeedback(feedbackRecord)
        persistenceStore?.savePolicy(policy, nextVersion, nextSignals)

        recordAudit(
            action = "ADAPTIVE_FEEDBACK_${assessment.classifiedType.name}",
            target = request.topicKey,
            outcome = "stance=${assessment.stance.name} obj=${"%.2f".format(assessment.evaluation.objectiveScore)} sat=${assessment.evaluation.userSatisfaction ?: "none"} redacted=$anyRedacted",
            now = now,
        )
        decision
    }

    suspend fun recordTaskOutcome(
        topicKey: String,
        summary: String,
        evaluation: EvaluationDimensions,
        predictedConfidence: Double,
        taskDifficulty: Double = 0.50,
        evidenceStrength: EvidenceStrength,
        sourceReferenceId: String,
    ): LearnedPattern? = mutex.withLock {
        val now = clock()
        val state = stateFlow.value
        val policy = state.policy.enforceInvariants()
        if (!policy.learningEnabled || policy.freezeAdaptation) return@withLock null

        val clampedEval = evaluation.clamped()
        val redactedSummary = evaluator.redactSecrets(summary).text
        val objective = clampedEval.objectiveScore
        val kind = if (objective >= 0.70 && clampedEval.technicalCorrectness >= 0.65) {
            LearnedPatternKind.SUCCESSFUL_SOLUTION
        } else {
            LearnedPatternKind.ERROR_PATTERN
        }

        // Prevent promoting an unverified result into a successful solution pattern.
        if (kind == LearnedPatternKind.SUCCESSFUL_SOLUTION &&
            evidenceStrength.weight < policy.minEvidenceForBeliefUpdate.weight
        ) {
            return@withLock null
        }

        val (updatedPatterns, _) = upsertPatternInternal(
            existing = state.patterns,
            kind = kind,
            topicKey = topicKey,
            summary = redactedSummary,
            evidenceStrength = evidenceStrength,
            confidence = objective,
            ownerApproved = !policy.requireOwnerReviewForPatternPromotion,
            sourceRef = sourceReferenceId,
            now = now,
        )
        val savedPattern = updatedPatterns.firstOrNull { it.topicKey == topicKey && it.kind == kind && it.status == AdaptationRecordStatus.ACTIVE }
        val nextSignals = signalEngine.updateSignals(
            current = state.signals,
            evaluation = clampedEval,
            predictedConfidence = predictedConfidence,
            taskDifficulty = taskDifficulty,
            isInsufficientEvidence = evidenceStrength == EvidenceStrength.NONE,
            isPureFlatteryWithoutTruth = false,
            isSelfCorrection = false,
            policy = policy,
        )
        val nextVersion = state.currentVersion + 1
        stateFlow.value = state.copy(
            currentVersion = nextVersion,
            signals = nextSignals,
            patterns = updatedPatterns,
            lastUpdatedEpochMs = now,
        )
        if (savedPattern != null) {
            persistenceStore?.savePattern(savedPattern)
        }
        persistenceStore?.savePolicy(policy, nextVersion, nextSignals)
        recordAudit(
            action = "ADAPTIVE_TASK_${kind.name}",
            target = topicKey,
            outcome = "v$nextVersion obj=${"%.2f".format(objective)} conf=${"%.2f".format(savedPattern?.confidence ?: 0.0)}",
            now = now,
        )
        savedPattern
    }

    suspend fun updatePolicy(transform: (AdaptiveLearningPolicy) -> AdaptiveLearningPolicy): AdaptiveLearningPolicy = mutex.withLock {
        val now = clock()
        val state = stateFlow.value
        val updated = transform(state.policy)
            .copy(version = state.policy.version + 1)
            .enforceInvariants()
        stateFlow.value = state.copy(
            policy = updated,
            lastUpdatedEpochMs = now,
        )
        persistenceStore?.savePolicy(updated, state.currentVersion, state.signals)
        recordAudit(
            action = "ADAPTIVE_POLICY_UPDATED",
            target = "policy_v${updated.version}",
            outcome = "enabled=${updated.learningEnabled} freeze=${updated.freezeAdaptation} strict=${updated.antiSycophancyStrictMode}",
            now = now,
        )
        updated
    }

    suspend fun revertFeedback(feedbackId: String): Boolean = mutex.withLock {
        val now = clock()
        val state = stateFlow.value
        val target = state.feedbackRecords.firstOrNull { it.feedbackId == feedbackId && it.status == AdaptationRecordStatus.ACTIVE }
            ?: return@withLock false
        val snapshot = state.snapshots.firstOrNull { it.version == target.snapshotVersion }
        val updatedFeedback = state.feedbackRecords.map {
            if (it.feedbackId == feedbackId) it.copy(status = AdaptationRecordStatus.REVERTED) else it
        }
        val updatedCorrections = state.correctionHistory.map {
            if (it.sourceFeedbackId == feedbackId) it.copy(status = AdaptationRecordStatus.REVERTED) else it
        }
        val updatedPatterns = if (snapshot != null) {
            state.patterns.map { pattern ->
                val prevConf = snapshot.patternConfidences[pattern.patternId]
                val prevStatus = snapshot.patternStatuses[pattern.patternId]
                when {
                    prevConf != null && prevStatus != null -> pattern.copy(confidence = prevConf, status = prevStatus)
                    pattern.lastSourceReferenceId == feedbackId -> pattern.copy(status = AdaptationRecordStatus.REVERTED)
                    else -> pattern
                }
            }
        } else {
            state.patterns
        }
        val restoredSignals = snapshot?.signals ?: state.signals
        val restoredUncertainty = snapshot?.uncertaintyTopics?.toSet() ?: state.uncertaintyTopics
        stateFlow.value = state.copy(
            signals = restoredSignals,
            feedbackRecords = updatedFeedback,
            correctionHistory = updatedCorrections,
            patterns = updatedPatterns,
            uncertaintyTopics = restoredUncertainty,
            lastUpdatedEpochMs = now,
        )
        updatedFeedback.firstOrNull { it.feedbackId == feedbackId }?.let { persistenceStore?.saveFeedback(it) }
        updatedCorrections.filter { it.sourceFeedbackId == feedbackId }.forEach { persistenceStore?.saveCorrection(it) }
        persistenceStore?.savePolicy(state.policy, state.currentVersion, restoredSignals)
        recordAudit(
            action = "ADAPTIVE_FEEDBACK_REVERTED",
            target = feedbackId,
            outcome = "restoredSnapshot=${snapshot?.version ?: -1}",
            now = now,
        )
        true
    }

    suspend fun rollbackToVersion(targetVersion: Int): Boolean = mutex.withLock {
        val now = clock()
        val state = stateFlow.value
        val snapshot = state.snapshots.firstOrNull { it.version == targetVersion } ?: return@withLock false
        val activeIds = snapshot.activeCorrectionIds.toSet()
        val updatedCorrections = state.correctionHistory.map { entry ->
            val nextStatus = if (entry.correctionId in activeIds) AdaptationRecordStatus.ACTIVE else AdaptationRecordStatus.REVERTED
            entry.copy(status = nextStatus)
        }
        val updatedPatterns = state.patterns.map { pattern ->
            val prevConf = snapshot.patternConfidences[pattern.patternId]
            val prevStatus = snapshot.patternStatuses[pattern.patternId]
            if (prevConf != null && prevStatus != null) {
                pattern.copy(confidence = prevConf, status = prevStatus)
            } else {
                pattern.copy(status = AdaptationRecordStatus.REVERTED)
            }
        }
        stateFlow.value = state.copy(
            currentVersion = snapshot.version,
            signals = snapshot.signals.clamped(),
            correctionHistory = updatedCorrections,
            patterns = updatedPatterns,
            uncertaintyTopics = snapshot.uncertaintyTopics.toSet(),
            lastUpdatedEpochMs = now,
        )
        updatedCorrections.forEach { persistenceStore?.saveCorrection(it) }
        updatedPatterns.forEach { persistenceStore?.savePattern(it) }
        persistenceStore?.savePolicy(state.policy, snapshot.version, snapshot.signals.clamped())
        recordAudit(
            action = "ADAPTIVE_ROLLBACK",
            target = "v$targetVersion",
            outcome = "signalsAndPatternsRestored=true",
            now = now,
        )
        true
    }

    suspend fun resetSignalsToBaseline() = mutex.withLock {
        val now = clock()
        val state = stateFlow.value
        stateFlow.value = state.copy(
            signals = ComputationalLearningSignals.BASELINE,
            lastUpdatedEpochMs = now,
        )
        persistenceStore?.savePolicy(state.policy, state.currentVersion, ComputationalLearningSignals.BASELINE)
        recordAudit(
            action = "ADAPTIVE_SIGNALS_RESET",
            target = "computational_signals",
            outcome = "baseline_restored",
            now = now,
        )
    }

    fun getReasoningQualitySummary(): ReasoningQualitySummary {
        val state = stateFlow.value
        val activeFeedback = state.feedbackRecords.filter { it.status == AdaptationRecordStatus.ACTIVE }
        val satisfactionValues = activeFeedback.mapNotNull { it.evaluation.userSatisfaction }
        val interventions = activeFeedback.count { record ->
            record.antiSycophancyFlags.any {
                it != AntiSycophancyFlag.SECURITY_INVARIANT_PRESERVED
            }
        }
        return ReasoningQualitySummary(
            totalEvaluatedFeedback = activeFeedback.size,
            activeCorrections = state.correctionHistory.count { it.status == AdaptationRecordStatus.ACTIVE },
            activeSolutionPatterns = state.patterns.count { it.kind == LearnedPatternKind.SUCCESSFUL_SOLUTION && it.status == AdaptationRecordStatus.ACTIVE },
            activeErrorPatterns = state.patterns.count { it.kind == LearnedPatternKind.ERROR_PATTERN && it.status == AdaptationRecordStatus.ACTIVE },
            trackedUncertaintyTopics = state.uncertaintyTopics.size,
            antiSycophancyInterventions = interventions,
            avgFactualAccuracy = activeFeedback.map { it.evaluation.factualAccuracy }.averageOrZero(),
            avgLogicalConsistency = activeFeedback.map { it.evaluation.logicalConsistency }.averageOrZero(),
            avgEvidenceQuality = activeFeedback.map { it.evaluation.evidenceQuality }.averageOrZero(),
            avgTaskCompletion = activeFeedback.map { it.evaluation.taskCompletion }.averageOrZero(),
            avgTechnicalCorrectness = activeFeedback.map { it.evaluation.technicalCorrectness }.averageOrZero(),
            avgReliability = activeFeedback.map { it.evaluation.reliability }.averageOrZero(),
            avgUserSatisfactionSignal = if (satisfactionValues.isEmpty()) null else satisfactionValues.average(),
            modelRetrainingClaimed = false,
        )
    }

    private fun upsertPatternInternal(
        existing: List<LearnedPattern>,
        kind: LearnedPatternKind,
        topicKey: String,
        summary: String,
        evidenceStrength: EvidenceStrength,
        confidence: Double,
        ownerApproved: Boolean,
        sourceRef: String,
        now: Long,
    ): Pair<List<LearnedPattern>, Boolean> {
        val match = existing.firstOrNull {
            it.topicKey == topicKey && it.kind == kind && it.status == AdaptationRecordStatus.ACTIVE
        }
        return if (match != null) {
            val blendedConf = ((match.confidence * match.occurrenceCount) + confidence.coerceIn(0.0, 1.0)) / (match.occurrenceCount + 1)
            val updated = match.copy(
                summary = summary,
                evidenceStrength = if (evidenceStrength.weight >= match.evidenceStrength.weight) evidenceStrength else match.evidenceStrength,
                confidence = blendedConf.coerceIn(0.0, 1.0),
                occurrenceCount = match.occurrenceCount + 1,
                verifiedCount = if (evidenceStrength.weight >= EvidenceStrength.MODERATE.weight) match.verifiedCount + 1 else match.verifiedCount,
                ownerApproved = match.ownerApproved || ownerApproved,
                lastSourceReferenceId = sourceRef,
                updatedAtEpochMs = now,
            )
            existing.map { if (it.patternId == match.patternId) updated else it } to true
        } else {
            val created = LearnedPattern(
                patternId = "pat-${UUID.randomUUID().toString().take(8)}",
                kind = kind,
                topicKey = topicKey,
                summary = summary,
                evidenceStrength = evidenceStrength,
                confidence = confidence.coerceIn(0.0, 1.0),
                occurrenceCount = 1,
                verifiedCount = if (evidenceStrength.weight >= EvidenceStrength.MODERATE.weight) 1 else 0,
                ownerApproved = ownerApproved,
                lastSourceReferenceId = sourceRef,
                status = AdaptationRecordStatus.ACTIVE,
                updatedAtEpochMs = now,
            )
            (listOf(created) + existing) to true
        }
    }

    private suspend fun recordAudit(action: String, target: String, outcome: String, now: Long) {
        auditLogDao?.insert(
            AuditLogEntity(
                id = "aud-learn-${UUID.randomUUID().toString().take(8)}",
                actor = "adaptive_learning_engine",
                action = action,
                target = target,
                outcome = outcome,
                timestampEpochMs = now,
            )
        )
    }

    private fun List<Double>.averageOrZero(): Double = if (isEmpty()) 0.0 else average()
}
