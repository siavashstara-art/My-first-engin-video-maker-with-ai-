package com.example.afrina.core.learning

import com.example.afrina.core.data.local.AdaptiveCorrectionHistoryEntity
import com.example.afrina.core.data.local.AdaptiveFeedbackRecordEntity
import com.example.afrina.core.data.local.AdaptiveLearnedPatternEntity
import com.example.afrina.core.data.local.AdaptiveLearningDao
import com.example.afrina.core.data.local.AdaptiveLearningStateEntity
import com.example.afrina.core.data.local.AdaptiveSnapshotEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Room-backed persistence implementation for [AdaptiveLearningEngine].
 * Uses built-in org.json so no extra serialization plugin is required in :app.
 */
class RoomAdaptiveLearningStore(
    private val dao: AdaptiveLearningDao,
    private val stateKey: String = DEFAULT_STATE_KEY,
) : AdaptiveLearningPersistenceStore {

    override suspend fun loadState(): PersistedLearningState? {
        val header = dao.getState(stateKey)
        val feedback = dao.getAllFeedback().mapNotNull { runCatching { decodeFeedback(it.payloadJson) }.getOrNull() }
        val corrections = dao.getAllCorrections().mapNotNull { runCatching { decodeCorrection(it.payloadJson) }.getOrNull() }
        val patterns = dao.getAllPatterns().mapNotNull { runCatching { decodePattern(it.payloadJson) }.getOrNull() }
        val snapshots = dao.getAllSnapshots().mapNotNull { runCatching { decodeSnapshot(it.payloadJson) }.getOrNull() }

        if (header == null && feedback.isEmpty() && corrections.isEmpty() && patterns.isEmpty()) {
            return null
        }
        val policy = header?.let { runCatching { decodePolicy(it.policyJson) }.getOrNull() } ?: AdaptiveLearningPolicy()
        val signals = header?.let { runCatching { decodeSignals(it.signalsJson) }.getOrNull() } ?: ComputationalLearningSignals.BASELINE

        return PersistedLearningState(
            currentVersion = header?.currentVersion ?: 0,
            policy = policy.enforceInvariants(),
            signals = signals.clamped(),
            feedbackRecords = feedback,
            correctionHistory = corrections,
            patterns = patterns,
            snapshots = snapshots,
        )
    }

    override suspend fun savePolicy(
        policy: AdaptiveLearningPolicy,
        currentVersion: Int,
        signals: ComputationalLearningSignals,
    ) {
        dao.upsertState(
            AdaptiveLearningStateEntity(
                stateKey = stateKey,
                currentVersion = currentVersion,
                policyJson = encodePolicy(policy.enforceInvariants()),
                signalsJson = encodeSignals(signals.clamped()),
                updatedAtEpochMs = System.currentTimeMillis(),
            )
        )
    }

    override suspend fun saveFeedback(record: FeedbackRecord) {
        dao.upsertFeedback(
            AdaptiveFeedbackRecordEntity(
                feedbackId = record.feedbackId,
                version = record.version,
                topicKey = record.topicKey,
                feedbackType = record.feedbackType.name,
                stanceTaken = record.stanceTaken.name,
                status = record.status.name,
                payloadJson = encodeFeedback(record),
                createdAtEpochMs = record.createdAtEpochMs,
            )
        )
    }

    override suspend fun saveCorrection(entry: CorrectionHistoryEntry) {
        dao.upsertCorrection(
            AdaptiveCorrectionHistoryEntity(
                correctionId = entry.correctionId,
                version = entry.version,
                topicKey = entry.topicKey,
                sourceFeedbackId = entry.sourceFeedbackId,
                status = entry.status.name,
                payloadJson = encodeCorrection(entry),
                createdAtEpochMs = entry.createdAtEpochMs,
            )
        )
    }

    override suspend fun savePattern(pattern: LearnedPattern) {
        dao.upsertPattern(
            AdaptiveLearnedPatternEntity(
                patternId = pattern.patternId,
                kind = pattern.kind.name,
                topicKey = pattern.topicKey,
                status = pattern.status.name,
                confidence = pattern.confidence,
                payloadJson = encodePattern(pattern),
                updatedAtEpochMs = pattern.updatedAtEpochMs,
            )
        )
    }

    override suspend fun saveSnapshot(snapshot: AdaptationSnapshot) {
        dao.upsertSnapshot(
            AdaptiveSnapshotEntity(
                snapshotId = snapshot.snapshotId,
                version = snapshot.version,
                payloadJson = encodeSnapshot(snapshot),
                createdAtEpochMs = snapshot.createdAtEpochMs,
            )
        )
    }

    private fun encodePolicy(p: AdaptiveLearningPolicy): String = JSONObject().apply {
        put("version", p.version)
        put("learningEnabled", p.learningEnabled)
        put("freezeAdaptation", p.freezeAdaptation)
        put("maxSignalDeltaPerEvent", p.maxSignalDeltaPerEvent)
        put("minEvidenceForBeliefUpdate", p.minEvidenceForBeliefUpdate.name)
        put("antiSycophancyStrictMode", p.antiSycophancyStrictMode)
        put("allowPreferenceLearning", p.allowPreferenceLearning)
        put("requireOwnerReviewForPatternPromotion", p.requireOwnerReviewForPatternPromotion)
        put("retainSecretsRedactedOnly", p.retainSecretsRedactedOnly)
        put("allowSecurityRuleMutation", p.allowSecurityRuleMutation)
    }.toString()

    private fun decodePolicy(raw: String): AdaptiveLearningPolicy = JSONObject(raw).let { o ->
        AdaptiveLearningPolicy(
            version = o.optInt("version", 1),
            learningEnabled = o.optBoolean("learningEnabled", true),
            freezeAdaptation = o.optBoolean("freezeAdaptation", false),
            maxSignalDeltaPerEvent = o.optDouble("maxSignalDeltaPerEvent", 0.12),
            minEvidenceForBeliefUpdate = runCatching {
                EvidenceStrength.valueOf(o.optString("minEvidenceForBeliefUpdate"))
            }.getOrDefault(EvidenceStrength.MODERATE),
            antiSycophancyStrictMode = o.optBoolean("antiSycophancyStrictMode", true),
            allowPreferenceLearning = o.optBoolean("allowPreferenceLearning", true),
            requireOwnerReviewForPatternPromotion = o.optBoolean("requireOwnerReviewForPatternPromotion", false),
            retainSecretsRedactedOnly = true,
            allowSecurityRuleMutation = false,
        )
    }

    private fun encodeSignals(s: ComputationalLearningSignals): String = JSONObject().apply {
        put("dopamine", s.dopamine)
        put("serotonin", s.serotonin)
        put("endorphin", s.endorphin)
        put("cortisol", s.cortisol)
        put("curiosity", s.curiosity)
        put("lastRewardPredictionError", s.lastRewardPredictionError)
    }.toString()

    private fun decodeSignals(raw: String): ComputationalLearningSignals = JSONObject(raw).let { o ->
        ComputationalLearningSignals(
            dopamine = o.optDouble("dopamine", 0.50),
            serotonin = o.optDouble("serotonin", 0.65),
            endorphin = o.optDouble("endorphin", 0.50),
            cortisol = o.optDouble("cortisol", 0.20),
            curiosity = o.optDouble("curiosity", 0.55),
            lastRewardPredictionError = o.optDouble("lastRewardPredictionError", 0.0),
            isComputationalOnly = true,
        )
    }

    private fun encodeFeedback(r: FeedbackRecord): String = JSONObject().apply {
        put("feedbackId", r.feedbackId)
        put("version", r.version)
        put("turnId", r.turnId ?: JSONObject.NULL)
        put("topicKey", r.topicKey)
        put("speakerRole", r.speakerRole.name)
        put("feedbackType", r.feedbackType.name)
        put("evidenceStrength", r.evidenceStrength.name)
        put("rawFeedbackSummary", r.rawFeedbackSummary)
        put("evidenceNote", r.evidenceNote ?: JSONObject.NULL)
        put("stanceTaken", r.stanceTaken.name)
        put("evaluation", JSONObject().apply {
            put("factualAccuracy", r.evaluation.factualAccuracy)
            put("logicalConsistency", r.evaluation.logicalConsistency)
            put("evidenceQuality", r.evaluation.evidenceQuality)
            put("taskCompletion", r.evaluation.taskCompletion)
            put("technicalCorrectness", r.evaluation.technicalCorrectness)
            put("reliability", r.evaluation.reliability)
            put("userSatisfaction", r.evaluation.userSatisfaction ?: JSONObject.NULL)
        })
        put("flags", JSONArray(r.antiSycophancyFlags.map { it.name }))
        put("secretRedacted", r.secretRedacted)
        put("adaptationApplied", r.adaptationApplied)
        put("status", r.status.name)
        put("rationale", r.rationale)
        put("snapshotVersion", r.snapshotVersion)
        put("createdAtEpochMs", r.createdAtEpochMs)
    }.toString()

    private fun decodeFeedback(raw: String): FeedbackRecord = JSONObject(raw).let { o ->
        val ev = o.getJSONObject("evaluation")
        val flagsArr = o.optJSONArray("flags") ?: JSONArray()
        FeedbackRecord(
            feedbackId = o.getString("feedbackId"),
            version = o.getInt("version"),
            turnId = o.optStringOrNull("turnId"),
            topicKey = o.getString("topicKey"),
            speakerRole = SpeakerRole.valueOf(o.getString("speakerRole")),
            feedbackType = FeedbackType.valueOf(o.getString("feedbackType")),
            evidenceStrength = EvidenceStrength.valueOf(o.getString("evidenceStrength")),
            rawFeedbackSummary = o.getString("rawFeedbackSummary"),
            evidenceNote = o.optStringOrNull("evidenceNote"),
            stanceTaken = ObjectiveEpistemicStance.valueOf(o.getString("stanceTaken")),
            evaluation = EvaluationDimensions(
                factualAccuracy = ev.getDouble("factualAccuracy"),
                logicalConsistency = ev.getDouble("logicalConsistency"),
                evidenceQuality = ev.getDouble("evidenceQuality"),
                taskCompletion = ev.getDouble("taskCompletion"),
                technicalCorrectness = ev.getDouble("technicalCorrectness"),
                reliability = ev.getDouble("reliability"),
                userSatisfaction = if (ev.isNull("userSatisfaction")) null else ev.optDouble("userSatisfaction"),
            ),
            antiSycophancyFlags = (0 until flagsArr.length()).mapNotNull { i ->
                runCatching { AntiSycophancyFlag.valueOf(flagsArr.getString(i)) }.getOrNull()
            },
            secretRedacted = o.optBoolean("secretRedacted", false),
            adaptationApplied = o.optBoolean("adaptationApplied", false),
            status = AdaptationRecordStatus.valueOf(o.optString("status", AdaptationRecordStatus.ACTIVE.name)),
            rationale = o.optString("rationale", ""),
            snapshotVersion = o.optInt("snapshotVersion", 0),
            createdAtEpochMs = o.getLong("createdAtEpochMs"),
        )
    }

    private fun encodeCorrection(c: CorrectionHistoryEntry): String = JSONObject().apply {
        put("correctionId", c.correctionId)
        put("version", c.version)
        put("topicKey", c.topicKey)
        put("previousStatement", c.previousStatement)
        put("correctedStatement", c.correctedStatement)
        put("evidenceSummary", c.evidenceSummary)
        put("evidenceStrength", c.evidenceStrength.name)
        put("sourceFeedbackId", c.sourceFeedbackId)
        put("status", c.status.name)
        put("createdAtEpochMs", c.createdAtEpochMs)
    }.toString()

    private fun decodeCorrection(raw: String): CorrectionHistoryEntry = JSONObject(raw).let { o ->
        CorrectionHistoryEntry(
            correctionId = o.getString("correctionId"),
            version = o.getInt("version"),
            topicKey = o.getString("topicKey"),
            previousStatement = o.optString("previousStatement", ""),
            correctedStatement = o.getString("correctedStatement"),
            evidenceSummary = o.optString("evidenceSummary", ""),
            evidenceStrength = EvidenceStrength.valueOf(o.getString("evidenceStrength")),
            sourceFeedbackId = o.getString("sourceFeedbackId"),
            status = AdaptationRecordStatus.valueOf(o.optString("status", AdaptationRecordStatus.ACTIVE.name)),
            createdAtEpochMs = o.getLong("createdAtEpochMs"),
        )
    }

    private fun encodePattern(p: LearnedPattern): String = JSONObject().apply {
        put("patternId", p.patternId)
        put("kind", p.kind.name)
        put("topicKey", p.topicKey)
        put("summary", p.summary)
        put("evidenceStrength", p.evidenceStrength.name)
        put("confidence", p.confidence)
        put("occurrenceCount", p.occurrenceCount)
        put("verifiedCount", p.verifiedCount)
        put("ownerApproved", p.ownerApproved)
        put("lastSourceReferenceId", p.lastSourceReferenceId)
        put("status", p.status.name)
        put("updatedAtEpochMs", p.updatedAtEpochMs)
    }.toString()

    private fun decodePattern(raw: String): LearnedPattern = JSONObject(raw).let { o ->
        LearnedPattern(
            patternId = o.getString("patternId"),
            kind = LearnedPatternKind.valueOf(o.getString("kind")),
            topicKey = o.getString("topicKey"),
            summary = o.getString("summary"),
            evidenceStrength = EvidenceStrength.valueOf(o.getString("evidenceStrength")),
            confidence = o.getDouble("confidence"),
            occurrenceCount = o.getInt("occurrenceCount"),
            verifiedCount = o.getInt("verifiedCount"),
            ownerApproved = o.optBoolean("ownerApproved", false),
            lastSourceReferenceId = o.getString("lastSourceReferenceId"),
            status = AdaptationRecordStatus.valueOf(o.optString("status", AdaptationRecordStatus.ACTIVE.name)),
            updatedAtEpochMs = o.getLong("updatedAtEpochMs"),
        )
    }

    private fun encodeSnapshot(s: AdaptationSnapshot): String = JSONObject().apply {
        put("snapshotId", s.snapshotId)
        put("version", s.version)
        put("reason", s.reason)
        put("signals", JSONObject(encodeSignals(s.signals)))
        put("policyVersion", s.policyVersion)
        put("activeCorrectionIds", JSONArray(s.activeCorrectionIds))
        put("patternConfidences", JSONObject().apply {
            s.patternConfidences.forEach { (k, v) -> put(k, v) }
        })
        put("patternStatuses", JSONObject().apply {
            s.patternStatuses.forEach { (k, v) -> put(k, v.name) }
        })
        put("uncertaintyTopics", JSONArray(s.uncertaintyTopics))
        put("createdAtEpochMs", s.createdAtEpochMs)
    }.toString()

    private fun decodeSnapshot(raw: String): AdaptationSnapshot = JSONObject(raw).let { o ->
        val activeCorr = o.optJSONArray("activeCorrectionIds") ?: JSONArray()
        val unc = o.optJSONArray("uncertaintyTopics") ?: JSONArray()
        val confObj = o.optJSONObject("patternConfidences") ?: JSONObject()
        val statObj = o.optJSONObject("patternStatuses") ?: JSONObject()
        val confMap = mutableMapOf<String, Double>()
        confObj.keys().forEach { k -> confMap[k] = confObj.optDouble(k, 0.5) }
        val statMap = mutableMapOf<String, AdaptationRecordStatus>()
        statObj.keys().forEach { k ->
            runCatching { AdaptationRecordStatus.valueOf(statObj.getString(k)) }.getOrNull()?.let { statMap[k] = it }
        }
        AdaptationSnapshot(
            snapshotId = o.getString("snapshotId"),
            version = o.getInt("version"),
            reason = o.optString("reason", ""),
            signals = decodeSignals(o.getJSONObject("signals").toString()),
            policyVersion = o.optInt("policyVersion", 1),
            activeCorrectionIds = (0 until activeCorr.length()).map { activeCorr.getString(it) },
            patternConfidences = confMap,
            patternStatuses = statMap,
            uncertaintyTopics = (0 until unc.length()).map { unc.getString(it) },
            createdAtEpochMs = o.getLong("createdAtEpochMs"),
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    companion object {
        const val DEFAULT_STATE_KEY = "default"
    }
}
