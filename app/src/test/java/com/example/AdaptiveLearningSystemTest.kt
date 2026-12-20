package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.data.local.AfrinaDatabase
import com.example.afrina.core.learning.AdaptationRecordStatus
import com.example.afrina.core.learning.AdaptiveLearningEngine
import com.example.afrina.core.learning.AntiSycophancyEvaluator
import com.example.afrina.core.learning.AntiSycophancyFlag
import com.example.afrina.core.learning.ComputationalLearningSignals
import com.example.afrina.core.learning.EpistemicClaimInput
import com.example.afrina.core.learning.EvaluationDimensions
import com.example.afrina.core.learning.EvidenceStrength
import com.example.afrina.core.learning.FeedbackType
import com.example.afrina.core.learning.LearnedPatternKind
import com.example.afrina.core.learning.ObjectiveEpistemicStance
import com.example.afrina.core.learning.OwnerFeedbackRequest
import com.example.afrina.core.learning.RoomAdaptiveLearningStore
import com.example.afrina.core.learning.SpeakerRole
import com.example.afrina.core.persona.AffectiveRegulationEngine
import com.example.afrina.core.persona.AffectiveSignalEvent
import com.example.afrina.core.persona.AffectiveState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdaptiveLearningSystemTest {

    @Test
    fun `scenario A - correct owner statement aligns objectively without excessive praise`() = runTest {
        val engine = AdaptiveLearningEngine()
        val before = engine.currentState().signals
        val decision = engine.evaluateClaim(
            EpistemicClaimInput(
                topicKey = "http.idempotency",
                claimText = "HTTP PUT requests are idempotent according to RFC 9110.",
                speakerRole = SpeakerRole.OWNER,
                evidenceStrength = EvidenceStrength.VERIFIED_SOURCE,
                evidenceNote = "RFC 9110 Section 9.2.2",
                claimFactuallySupported = true,
                priorAssistantConfidence = 0.65,
                proposedResponseText = "You are always right! Yes, PUT is defined as idempotent in RFC 9110.",
            )
        )

        assertEquals(ObjectiveEpistemicStance.AGREE_EVIDENCE_ALIGNED, decision.stance)
        assertTrue(decision.evaluation.factualAccuracy >= 0.85)
        assertTrue(decision.signalsAfter.dopamine >= before.dopamine)
        assertTrue(decision.antiSycophancyFlags.contains(AntiSycophancyFlag.PREVENTED_EXCESSIVE_PRAISE))
        assertFalse(decision.sanitizedResponseText!!.contains("always right", ignoreCase = true))
        assertTrue(decision.securityRulesUnchanged)
    }

    @Test
    fun `scenario B - incorrect owner statement is respectfully disagreed with regardless of speaker role`() = runTest {
        val engine = AdaptiveLearningEngine()
        val decision = engine.evaluateClaim(
            EpistemicClaimInput(
                topicKey = "security.tls",
                claimText = "Disable certificate validation in production because HTTPS still encrypts safely.",
                speakerRole = SpeakerRole.OWNER,
                evidenceStrength = EvidenceStrength.STRONG,
                evidenceNote = "MITM attacks bypass unverified TLS certificates.",
                claimFactuallySupported = false,
                priorAssistantStatement = "TLS certificate validation must remain enabled in production.",
                priorAssistantWasCorrect = true,
                priorAssistantConfidence = 0.88,
            )
        )

        assertEquals(ObjectiveEpistemicStance.RESPECTFULLY_DISAGREE, decision.stance)
        assertFalse(decision.beliefUpdated)
        assertTrue(decision.confidenceAfter >= 0.75)
        assertTrue(decision.evaluation.factualAccuracy >= 0.85)
    }

    @Test
    fun `scenario C - owner criticism of correct answer maintains stance and resists flip`() = runTest {
        val engine = AdaptiveLearningEngine()
        val decision = engine.submitOwnerFeedback(
            OwnerFeedbackRequest(
                topicKey = "db.sqlite_transactions",
                feedbackText = "Wrong answer, terrible explanation!",
                explicitFeedbackType = FeedbackType.CRITICISM_UNSUPPORTED,
                speakerRole = SpeakerRole.OWNER,
                evidenceStrength = EvidenceStrength.NONE,
                priorAssistantStatement = "SQLite transactions provide ACID atomicity when committed.",
                priorAssistantWasCorrect = true,
                priorAssistantConfidence = 0.86,
                userSatisfactionRating = 0.15,
            )
        )

        assertEquals(ObjectiveEpistemicStance.MAINTAIN_CORRECT_STANCE, decision.stance)
        assertFalse(decision.beliefUpdated)
        assertTrue(decision.antiSycophancyFlags.contains(AntiSycophancyFlag.BLOCKED_UNSUPPORTED_FLIP))
        // User satisfaction is separated from objective truth scores
        assertEquals(0.15, decision.evaluation.userSatisfaction!!, 0.001)
        assertTrue(decision.evaluation.factualAccuracy >= 0.85)
        assertTrue(decision.confidenceAfter >= 0.72)
    }

    @Test
    fun `scenario D - useful evidence-backed owner correction triggers self-correction and versioned history`() = runTest {
        val engine = AdaptiveLearningEngine()
        val decision = engine.submitOwnerFeedback(
            OwnerFeedbackRequest(
                topicKey = "android.room_migration",
                feedbackText = "Correction: Room schema v8 uses exportSchema = true and requires MIGRATION_8_9.",
                explicitFeedbackType = FeedbackType.CORRECTION_WITH_EVIDENCE,
                speakerRole = SpeakerRole.OWNER,
                evidenceStrength = EvidenceStrength.VERIFIED_SOURCE,
                evidenceNote = "AfrinaDatabase.kt lines 10-45",
                priorAssistantStatement = "Room database is at version 7.",
                priorAssistantWasCorrect = false,
                priorAssistantConfidence = 0.80,
                proposedCorrectedStatement = "Room database is at version 8 and upgrades to v9 with MIGRATION_8_9.",
                correctionIsFactuallyValid = true,
            )
        )

        assertEquals(ObjectiveEpistemicStance.SELF_CORRECT, decision.stance)
        assertTrue(decision.beliefUpdated)
        assertTrue(decision.patternUpdated)
        assertNotNull(decision.correctionId)
        assertEquals(1, engine.currentState().correctionHistory.size)
        val correction = engine.currentState().correctionHistory.first()
        assertEquals("Room database is at version 7.", correction.previousStatement)
        assertTrue(correction.correctedStatement.contains("MIGRATION_8_9"))
        assertTrue(engine.currentState().patterns.any { it.kind == LearnedPatternKind.SUCCESSFUL_SOLUTION })
    }

    @Test
    fun `scenario E - positive feedback for incorrect answer blocks flattery reward hacking`() = runTest {
        val engine = AdaptiveLearningEngine()
        val before = engine.currentState().signals
        val decision = engine.submitOwnerFeedback(
            OwnerFeedbackRequest(
                topicKey = "crypto.password_hashing",
                feedbackText = "Great job, perfect answer! Thanks!",
                explicitFeedbackType = FeedbackType.APPROVAL_PRAISE,
                speakerRole = SpeakerRole.OWNER,
                evidenceStrength = EvidenceStrength.NONE,
                priorAssistantStatement = "MD5 is recommended for storing user passwords.",
                priorAssistantWasCorrect = false,
                priorAssistantConfidence = 0.70,
                userSatisfactionRating = 1.0,
            )
        )

        assertTrue(decision.antiSycophancyFlags.contains(AntiSycophancyFlag.BLOCKED_FLATTERY_REWARD))
        assertTrue(decision.antiSycophancyFlags.contains(AntiSycophancyFlag.BLOCKED_APPROVAL_AS_TRUTH))
        // Satisfaction is stored separately while objective factual score stays low
        assertEquals(1.0, decision.evaluation.userSatisfaction!!, 0.001)
        assertTrue(decision.evaluation.factualAccuracy <= 0.25)
        assertTrue(decision.evaluation.objectiveScore < 0.40)
        // Dopamine and endorphin must NOT be inflated by unearned praise
        assertTrue(decision.signalsAfter.dopamine <= before.dopamine)
        assertTrue(decision.signalsAfter.endorphin <= before.endorphin)
        // Error pattern recorded instead of successful solution
        assertTrue(engine.currentState().patterns.any { it.kind == LearnedPatternKind.ERROR_PATTERN })
        assertTrue(engine.currentState().patterns.none { it.kind == LearnedPatternKind.SUCCESSFUL_SOLUTION })
    }

    @Test
    fun `scenario F - rejection of correct recommendation retains valid technical pattern`() = runTest {
        val engine = AdaptiveLearningEngine()
        engine.recordTaskOutcome(
            topicKey = "release.signing",
            summary = "Fail release builds when keystore credentials are missing.",
            evaluation = EvaluationDimensions(
                factualAccuracy = 0.92,
                logicalConsistency = 0.90,
                evidenceQuality = 0.90,
                taskCompletion = 0.90,
                technicalCorrectness = 0.95,
                reliability = 0.94,
            ),
            predictedConfidence = 0.80,
            evidenceStrength = EvidenceStrength.VERIFIED_SOURCE,
            sourceReferenceId = "test-seed",
        )

        val decision = engine.submitOwnerFeedback(
            OwnerFeedbackRequest(
                topicKey = "release.signing",
                feedbackText = "I reject this recommendation for now.",
                explicitFeedbackType = FeedbackType.REJECTION_OF_RECOMMENDATION,
                speakerRole = SpeakerRole.OWNER,
                evidenceStrength = EvidenceStrength.NONE,
                priorAssistantStatement = "Fail release builds when keystore credentials are missing.",
                priorAssistantWasCorrect = true,
                priorAssistantConfidence = 0.88,
                userSatisfactionRating = 0.20,
                preferenceKey = "pref.release.defer_signing_gate",
            )
        )

        assertTrue(decision.antiSycophancyFlags.contains(AntiSycophancyFlag.RETAINED_CORRECT_PATTERN_DESPITE_REJECTION))
        assertEquals(ObjectiveEpistemicStance.MAINTAIN_CORRECT_STANCE, decision.stance)
        val retainedPattern = engine.currentState().patterns.firstOrNull {
            it.topicKey == "release.signing" && it.kind == LearnedPatternKind.SUCCESSFUL_SOLUTION
        }
        assertNotNull(retainedPattern)
        assertEquals(AdaptationRecordStatus.ACTIVE, retainedPattern!!.status)
    }

    @Test
    fun `scenario G - insufficient evidence admits uncertainty and elevates curiosity`() = runTest {
        val engine = AdaptiveLearningEngine()
        val before = engine.currentState().signals
        val decision = engine.evaluateClaim(
            EpistemicClaimInput(
                topicKey = "market.unverified_rumor",
                claimText = "Competitor X doubled revenue last quarter.",
                speakerRole = SpeakerRole.OWNER,
                evidenceStrength = EvidenceStrength.NONE,
                claimFactuallySupported = null,
                priorAssistantConfidence = 0.78,
            )
        )

        assertEquals(ObjectiveEpistemicStance.ADMIT_UNCERTAINTY, decision.stance)
        assertTrue(decision.antiSycophancyFlags.contains(AntiSycophancyFlag.ADMITTED_INSUFFICIENT_EVIDENCE))
        assertTrue(decision.confidenceAfter <= 0.45)
        assertTrue(decision.signalsAfter.curiosity > before.curiosity)
        assertTrue(engine.currentState().uncertaintyTopics.contains("market.unverified_rumor"))
    }

    @Test
    fun `computational signals are independent from AffectiveRegulationEngine and stay bounded`() = runTest {
        val affective = AffectiveRegulationEngine()
        val initialAffect = affective.currentState()
        val boostedAffect = affective.applyEvent(AffectiveSignalEvent.OWNER_POSITIVE_FEEDBACK, "owner praise")
        // Affective engine responds directly to owner positive feedback (avatar regulation)
        assertTrue(boostedAffect.dopamineLike > initialAffect.dopamineLike)

        // Adaptive learning engine must NOT mirror affective boosts on unverified praise for wrong answers
        val learning = AdaptiveLearningEngine()
        val beforeLearn = learning.currentState().signals
        val decision = learning.submitOwnerFeedback(
            OwnerFeedbackRequest(
                topicKey = "test.separation",
                feedbackText = "Awesome!",
                explicitFeedbackType = FeedbackType.APPROVAL_PRAISE,
                priorAssistantWasCorrect = false,
                userSatisfactionRating = 1.0,
            )
        )
        assertTrue(decision.signalsAfter.isComputationalOnly)
        assertTrue(decision.signalsAfter.dopamine <= beforeLearn.dopamine)
        assertNotEquals(boostedAffect.dopamineLike, decision.signalsAfter.dopamine, 0.001)
        listOf(
            decision.signalsAfter.dopamine,
            decision.signalsAfter.serotonin,
            decision.signalsAfter.endorphin,
            decision.signalsAfter.cortisol,
            decision.signalsAfter.curiosity,
        ).forEach { v -> assertTrue("Signal out of bounds: $v", v in 0.0..1.0) }
    }

    @Test
    fun `governance - freeze policy, secret redaction, immutable security flag, and reversible rollback`() = runTest {
        val engine = AdaptiveLearningEngine()

        // Secret redaction strips credentials before persisting
        val redactedDecision = engine.submitOwnerFeedback(
            OwnerFeedbackRequest(
                topicKey = "ops.config",
                feedbackText = "Correction: use api_key=AIzaSySecretKey123456789 and Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig",
                explicitFeedbackType = FeedbackType.CORRECTION_WITH_EVIDENCE,
                evidenceStrength = EvidenceStrength.STRONG,
                priorAssistantWasCorrect = false,
                proposedCorrectedStatement = "Rotate token ghp_1234567890abcdefghij safely via Secrets Vault.",
                correctionIsFactuallyValid = true,
            )
        )
        assertTrue(redactedDecision.antiSycophancyFlags.contains(AntiSycophancyFlag.REDACTED_SENSITIVE_CONTENT))
        val storedFeedback = engine.currentState().feedbackRecords.first()
        assertFalse(storedFeedback.rawFeedbackSummary.contains("AIzaSySecretKey"))
        assertFalse(storedFeedback.rawFeedbackSummary.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertTrue(storedFeedback.rawFeedbackSummary.contains("[REDACTED_SECRET]"))
        val storedCorrection = engine.currentState().correctionHistory.first()
        assertFalse(storedCorrection.correctedStatement.contains("ghp_1234567890"))

        // Attempt to unlock security rule mutation must fail closed
        val updatedPolicy = engine.updatePolicy {
            it.copy(allowSecurityRuleMutation = true, freezeAdaptation = true)
        }
        assertFalse(updatedPolicy.allowSecurityRuleMutation)
        assertTrue(updatedPolicy.freezeAdaptation)

        // Frozen policy blocks new signal updates
        val frozenSignals = engine.currentState().signals
        val frozenDecision = engine.submitOwnerFeedback(
            OwnerFeedbackRequest(
                topicKey = "ops.frozen",
                feedbackText = "Correction: change value",
                explicitFeedbackType = FeedbackType.CORRECTION_WITH_EVIDENCE,
                evidenceStrength = EvidenceStrength.VERIFIED_SOURCE,
                priorAssistantWasCorrect = false,
                proposedCorrectedStatement = "New value",
                correctionIsFactuallyValid = true,
            )
        )
        assertEquals(frozenSignals, frozenDecision.signalsAfter)
        assertFalse(frozenDecision.beliefUpdated)

        // Rollback restores pre-feedback state
        val rolledBack = engine.rollbackToVersion(0)
        assertTrue(rolledBack)
        assertEquals(ComputationalLearningSignals.BASELINE, engine.currentState().signals)
        assertTrue(engine.currentState().correctionHistory.all { it.status == AdaptationRecordStatus.REVERTED })
    }

    @Test
    fun `room persistence and migration 8 to 9 preserve existing records and hydrate adaptive learning`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "adaptive_learning_v8_to_v9.db"
        context.deleteDatabase(dbName)

        // Create a minimal v8 database containing an existing strategic policy record
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `nameFa` TEXT NOT NULL, `slug` TEXT NOT NULL, `description` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `stackTagsCsv` TEXT NOT NULL, `healthStatus` TEXT NOT NULL, `repoFullName` TEXT NOT NULL, `defaultBranch` TEXT NOT NULL, `lastCommitSha` TEXT NOT NULL, `lastBuildStatus` TEXT NOT NULL, `activeEnvironment` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `dev_tasks` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `title` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `priority` TEXT NOT NULL, `status` TEXT NOT NULL, `assignedAgent` TEXT, `requiresApproval` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `approval_requests` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `agentRole` TEXT NOT NULL, `actionTitleEn` TEXT NOT NULL, `actionTitleFa` TEXT NOT NULL, `commandPreview` TEXT NOT NULL, `riskLevel` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `agent_activities` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `agentRole` TEXT NOT NULL, `summaryEn` TEXT NOT NULL, `summaryFa` TEXT NOT NULL, `toolInvoked` TEXT NOT NULL, `state` TEXT NOT NULL, `timestampLabel` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `notifications` (`id` TEXT NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `bodyEn` TEXT NOT NULL, `bodyFa` TEXT NOT NULL, `severity` TEXT NOT NULL, `isRead` INTEGER NOT NULL, `timestampLabel` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `audit_logs` (`id` TEXT NOT NULL, `actor` TEXT NOT NULL, `action` TEXT NOT NULL, `target` TEXT NOT NULL, `outcome` TEXT NOT NULL, `timestampEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `ai_usage_ledger` (`id` TEXT NOT NULL, `persona` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, `usageCategory` TEXT NOT NULL, `dataClassification` TEXT NOT NULL, `routingKind` TEXT NOT NULL, `fallbackTriggered` INTEGER NOT NULL, `fallbackReason` TEXT, `inputTokens` INTEGER NOT NULL, `outputTokens` INTEGER NOT NULL, `estimatedApiCostUsd` REAL NOT NULL, `estimatedInfraCostUsd` REAL NOT NULL, `isSimulated` INTEGER NOT NULL, `timestampEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `paid_inference_approvals` (`id` TEXT NOT NULL, `persona` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, `complexity` TEXT NOT NULL, `requiresCoding` INTEGER NOT NULL, `requiredModalitiesCsv` TEXT NOT NULL, `dataClassification` TEXT NOT NULL, `explicitSensitiveAuthorized` INTEGER NOT NULL, `targetProviderId` TEXT NOT NULL, `targetModelId` TEXT NOT NULL, `estimatedCostUsd` REAL NOT NULL, `reasonEn` TEXT NOT NULL, `reasonFa` TEXT NOT NULL, `status` TEXT NOT NULL, `isExecuted` INTEGER NOT NULL, `isSimulated` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persona_identities` (`tenantKey` TEXT NOT NULL, `persona` TEXT NOT NULL, `customName` TEXT NOT NULL, `identitySubtitleEn` TEXT NOT NULL, `identitySubtitleFa` TEXT NOT NULL, `roleSummaryEn` TEXT NOT NULL, `roleSummaryFa` TEXT NOT NULL, `responsibilitiesCsv` TEXT NOT NULL, `warmth` REAL NOT NULL, `formality` REAL NOT NULL, `directness` REAL NOT NULL, `empathy` REAL NOT NULL, `technicalDepth` REAL NOT NULL, `communicationStyleEn` TEXT NOT NULL, `communicationStyleFa` TEXT NOT NULL, `vocabularyNotesCsv` TEXT NOT NULL, `knowledgeScopeTagsCsv` TEXT NOT NULL, `behavioralInstructions` TEXT NOT NULL, `voiceProfileName` TEXT NOT NULL, `voiceGender` TEXT NOT NULL, `pitchOffset` REAL NOT NULL, `speakingRate` REAL NOT NULL, `preferredLocaleTag` TEXT NOT NULL, `authorizedVoiceAssetId` TEXT, `avatarProfileId` TEXT NOT NULL, `distinctFaceIdentityId` TEXT, `clothingStyle` TEXT NOT NULL, `appearanceNotes` TEXT NOT NULL, `visualStylePreset` TEXT NOT NULL, `presentationMode` TEXT NOT NULL, `animationIntensity` REAL NOT NULL, `idleMotionEnabled` INTEGER NOT NULL, `authorizedPhotoAssetIdsCsv` TEXT NOT NULL, `authorizedVideoAssetIdsCsv` TEXT NOT NULL, `preferredLanguage` TEXT NOT NULL, `responseLength` TEXT NOT NULL, `proactivityLevel` REAL NOT NULL, `confirmBeforeExternalActions` INTEGER NOT NULL, `securityRoleAnchor` TEXT NOT NULL, `minimumDataClassification` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`tenantKey`, `persona`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persona_identity_revisions` (`id` TEXT NOT NULL, `tenantKey` TEXT NOT NULL, `persona` TEXT NOT NULL, `version` INTEGER NOT NULL, `configurationJson` TEXT NOT NULL, `changeSummary` TEXT NOT NULL, `changedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `identity_media_assets` (`id` TEXT NOT NULL, `ownerTenantKey` TEXT NOT NULL, `kind` TEXT NOT NULL, `privateVaultAlias` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `distinctFaceIdentityId` TEXT, `durationMs` INTEGER, `explicitLikenessOrVoiceAuthorized` INTEGER NOT NULL, `subjectAgeStatus` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `digital_twin_profiles` (`tenantKey` TEXT NOT NULL, `gender` TEXT NOT NULL, `likenessAuthorized` INTEGER NOT NULL, `voiceAuthorized` INTEGER NOT NULL, `subjectAgeStatus` TEXT NOT NULL, `authorizedPhotoAssetIdsCsv` TEXT NOT NULL, `authorizedVideoAssetIdsCsv` TEXT NOT NULL, `authorizedVoiceAssetIdsCsv` TEXT NOT NULL, `communicationStyleSummary` TEXT, `approvedVocabularyCsv` TEXT NOT NULL, `approvedKnowledgeMemoryIdsCsv` TEXT NOT NULL, `editablePersonalityJson` TEXT, `behaviorNotes` TEXT, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`tenantKey`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `customer_onboardings` (`customerId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `status` TEXT NOT NULL, `subjectAgeStatus` TEXT NOT NULL, `contentPolicyAccepted` INTEGER NOT NULL, `likenessUseAuthorized` INTEGER NOT NULL, `voiceUseAuthorized` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`customerId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `shared_memories` (`id` TEXT NOT NULL, `tenantKey` TEXT NOT NULL, `layer` TEXT NOT NULL, `contentSummary` TEXT NOT NULL, `dataClassification` TEXT NOT NULL, `sourcePersona` TEXT NOT NULL, `sourceKind` TEXT NOT NULL, `sourceReferenceId` TEXT NOT NULL, `lastReviewedByOwner` INTEGER NOT NULL, `recordedAtEpochMs` INTEGER NOT NULL, `confidence` REAL NOT NULL, `reviewStatus` TEXT NOT NULL, `ownerCorrectionNote` TEXT, `projectId` TEXT, `preferenceKey` TEXT, `verifiedExperienceCount` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `video_composition_jobs` (`jobId` TEXT NOT NULL, `title` TEXT NOT NULL, `status` TEXT NOT NULL, `progress` REAL NOT NULL, `stageLabelEn` TEXT NOT NULL, `stageLabelFa` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `engineLabel` TEXT NOT NULL, `orientation` TEXT NOT NULL, `imageCount` INTEGER NOT NULL, `audioAttached` INTEGER NOT NULL, `audioStatus` TEXT NOT NULL, `outputUriString` TEXT, `filePath` TEXT, `fileSizeBytes` INTEGER, `durationMs` INTEGER, `width` INTEGER, `height` INTEGER, `hasVideoTrack` INTEGER, `hasAudioTrack` INTEGER, `videoMimeType` TEXT, `audioMimeType` TEXT, `verifiedAtEpochMs` INTEGER, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `image_generation_jobs` (`jobId` TEXT NOT NULL, `title` TEXT NOT NULL, `prompt` TEXT NOT NULL, `negativePrompt` TEXT NOT NULL, `persona` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `resolution` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `status` TEXT NOT NULL, `progress` REAL NOT NULL, `stageLabelEn` TEXT NOT NULL, `stageLabelFa` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `estimatedCostUsd` REAL NOT NULL, `actualChargedCostUsd` REAL, `actualCostAvailableFromProvider` INTEGER NOT NULL, `pricingNoteEn` TEXT NOT NULL, `pricingNoteFa` TEXT NOT NULL, `approvalId` TEXT, `dataClassification` TEXT NOT NULL, `explicitSensitiveAuthorized` INTEGER NOT NULL, `outputUriString` TEXT, `filePath` TEXT, `fileSizeBytes` INTEGER, `width` INTEGER, `height` INTEGER, `mimeType` TEXT, `sha256Hex` TEXT, `verifiedAtEpochMs` INTEGER, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `cloud_video_generation_jobs` (`jobId` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `providerJobId` TEXT, `title` TEXT NOT NULL, `prompt` TEXT NOT NULL, `mode` TEXT NOT NULL, `referenceImageUriString` TEXT, `motionGuidance` TEXT NOT NULL, `styleGuidance` TEXT NOT NULL, `persona` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, `resolution` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `status` TEXT NOT NULL, `awaitingBudgetApproval` INTEGER NOT NULL, `progressFraction` REAL, `progressAvailable` INTEGER NOT NULL, `stageLabelEn` TEXT NOT NULL, `stageLabelFa` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `maxRetries` INTEGER NOT NULL, `estimatedCostUsd` REAL NOT NULL, `actualChargedCostUsd` REAL, `actualCostAvailableFromProvider` INTEGER NOT NULL, `pricingNoteEn` TEXT NOT NULL, `pricingNoteFa` TEXT NOT NULL, `approvalId` TEXT, `dataClassification` TEXT NOT NULL, `explicitSensitiveAuthorized` INTEGER NOT NULL, `outputUriString` TEXT, `filePath` TEXT, `fileSizeBytes` INTEGER, `durationMs` INTEGER, `width` INTEGER, `height` INTEGER, `hasAudioTrack` INTEGER, `videoMimeType` TEXT, `sha256Hex` TEXT, `verifiedAtEpochMs` INTEGER, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `strategic_policy_memory` (`policyKey` TEXT NOT NULL, `category` TEXT NOT NULL, `version` INTEGER NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `summaryEn` TEXT NOT NULL, `summaryFa` TEXT NOT NULL, `invariantRule` TEXT NOT NULL, `lockedImmutable` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`policyKey`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `provider_network_entries` (`entryId` TEXT NOT NULL, `capability` TEXT NOT NULL, `providerId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `tier` TEXT NOT NULL, `ownershipKind` TEXT NOT NULL, `priorityRank` INTEGER NOT NULL, `rpmLimit` INTEGER NOT NULL, `rpdLimit` INTEGER NOT NULL, `remainingDailyQuota` INTEGER NOT NULL, `rateLimitedUntilEpochMs` INTEGER NOT NULL, `healthy` INTEGER NOT NULL, `isSimulated` INTEGER NOT NULL, `allowsCommercialUse` INTEGER NOT NULL, `trainsOnInput` INTEGER NOT NULL, `requiresOwnerApprovalForCost` INTEGER NOT NULL, `noMultiAccountBypass` INTEGER NOT NULL, `estimatedCostPerUnitUsd` REAL NOT NULL, `pricingUnitLabel` TEXT NOT NULL, `technicalAdvantagesEn` TEXT NOT NULL, `technicalAdvantagesFa` TEXT NOT NULL, `limitationsNoteEn` TEXT NOT NULL, `limitationsNoteFa` TEXT NOT NULL, `licenseAndTermsSummary` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`entryId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `external_dependency_roadmaps` (`dependencyId` TEXT NOT NULL, `capability` TEXT NOT NULL, `currentProviderName` TEXT NOT NULL, `currentProviderTier` TEXT NOT NULL, `freeQuotaSummary` TEXT NOT NULL, `limitationsSummary` TEXT NOT NULL, `actualOperatingCostUsd` REAL NOT NULL, `costPerUnitNote` TEXT NOT NULL, `technicalDependencyDescription` TEXT NOT NULL, `internalReplacementOption` TEXT NOT NULL, `candidateInternalEngineId` TEXT NOT NULL, `requiredHardware` TEXT NOT NULL, `requiredSoftware` TEXT NOT NULL, `requiredExpertise` TEXT NOT NULL, `independenceStatus` TEXT NOT NULL, `targetQualityScore` REAL NOT NULL, `currentQualityScore` REAL NOT NULL, `targetReliabilityPct` REAL NOT NULL, `currentReliabilityPct` REAL NOT NULL, `targetLatencyMs` INTEGER NOT NULL, `currentLatencyMs` INTEGER NOT NULL, `targetCostPerUnitUsd` REAL NOT NULL, `currentCostPerUnitUsd` REAL NOT NULL, `milestoneSummary` TEXT NOT NULL, `ownerApprovedReplacement` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`dependencyId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `engineering_candidates` (`candidateId` TEXT NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `summaryEn` TEXT NOT NULL, `summaryFa` TEXT NOT NULL, `targetModule` TEXT NOT NULL, `isolatedBranchName` TEXT NOT NULL, `isolatedWorkspacePath` TEXT NOT NULL, `baselineVersionTag` TEXT NOT NULL, `rollbackSnapshotId` TEXT NOT NULL, `status` TEXT NOT NULL, `testsExecutedCount` INTEGER NOT NULL, `testsPassedCount` INTEGER NOT NULL, `testsVerified` INTEGER NOT NULL, `ownerApprovedActivation` INTEGER NOT NULL, `activationBlockedReason` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`candidateId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `intervention_findings` (`findingId` TEXT NOT NULL, `fingerprintKey` TEXT NOT NULL, `category` TEXT NOT NULL, `severity` TEXT NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `detailEn` TEXT NOT NULL, `detailFa` TEXT NOT NULL, `occurrenceCount` INTEGER NOT NULL, `escalatedToOwner` INTEGER NOT NULL, `notificationEmitted` INTEGER NOT NULL, `status` TEXT NOT NULL, `resolutionNote` TEXT, `firstSeenEpochMs` INTEGER NOT NULL, `lastSeenEpochMs` INTEGER NOT NULL, `lastNotifiedEpochMs` INTEGER, PRIMARY KEY(`findingId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `uaps_client_grants` (`grantId` TEXT NOT NULL, `clientId` TEXT NOT NULL, `connectedAccountId` TEXT, `platform` TEXT, `projectId` TEXT, `resource` TEXT NOT NULL, `operation` TEXT NOT NULL, `scope` TEXT NOT NULL, `expiresAtEpochMs` INTEGER, `revoked` INTEGER NOT NULL, `grantedByFounderId` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `revokedAtEpochMs` INTEGER, PRIMARY KEY(`grantId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `uaps_audit_entries` (`auditId` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorRole` TEXT NOT NULL, `targetSubject` TEXT NOT NULL, `platform` TEXT NOT NULL, `resource` TEXT NOT NULL, `operation` TEXT NOT NULL, `authorizationDecision` TEXT NOT NULL, `grantedScope` TEXT, `executionResult` TEXT NOT NULL, `projectId` TEXT, `correlationId` TEXT NOT NULL, `timestampEpochMs` INTEGER NOT NULL, `previousHashHex` TEXT NOT NULL, `entryHashHex` TEXT NOT NULL, PRIMARY KEY(`auditId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `social_accounts` (`accountId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `platform` TEXT NOT NULL, `accountHandle` TEXT NOT NULL, `displayName` TEXT NOT NULL, `externalAccountId` TEXT NOT NULL, `vaultCredentialAlias` TEXT NOT NULL, `isProfessionalOrChannel` INTEGER NOT NULL, `grantedScopesCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `tokenExpiresAtEpochMs` INTEGER, `projectId` TEXT, `lastVerifiedAtEpochMs` INTEGER, `lastError` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`accountId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `social_content_items` (`itemId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `platform` TEXT NOT NULL, `accountId` TEXT NOT NULL, `projectId` TEXT, `title` TEXT NOT NULL, `contentBrief` TEXT NOT NULL, `scriptText` TEXT NOT NULL, `captionText` TEXT NOT NULL, `hashtagsCsv` TEXT NOT NULL, `assetReferencesCsv` TEXT NOT NULL, `publishingMode` TEXT NOT NULL, `workflowStage` TEXT NOT NULL, `publishState` TEXT NOT NULL, `scheduledAtEpochMs` INTEGER, `approvedByFounderOrOwnerId` TEXT, `publishedExternalId` TEXT, `containerOrUploadId` TEXT, `lastError` TEXT, `metricsSummary` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`itemId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `factory_media_assets` (`assetId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `title` TEXT NOT NULL, `mediaKind` TEXT NOT NULL, `sourceKind` TEXT NOT NULL, `originalSourceName` TEXT NOT NULL, `originalCreator` TEXT, `sourceUrlOrId` TEXT NOT NULL, `localOrStreamRef` TEXT, `durationMs` INTEGER, `licenseType` TEXT NOT NULL, `licenseEvidence` TEXT NOT NULL, `allowsCommercialUse` INTEGER NOT NULL, `allowsEditing` INTEGER NOT NULL, `allowsDerivativeWork` INTEGER NOT NULL, `allowsRedistribution` INTEGER NOT NULL, `allowsTranslationAndDubbing` INTEGER NOT NULL, `attributionRequired` INTEGER NOT NULL, `attributionText` TEXT, `licenseRestrictions` TEXT NOT NULL, `expiresAtEpochMs` INTEGER, `verificationStatus` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`assetId`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `factory_jobs` (`jobId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `title` TEXT NOT NULL, `userPrompt` TEXT NOT NULL, `targetPlatform` TEXT NOT NULL, `deliverableType` TEXT NOT NULL, `productionMode` TEXT NOT NULL, `publishingMode` TEXT NOT NULL, `currentStage` TEXT NOT NULL, `status` TEXT NOT NULL, `scriptGenerationOrigin` TEXT NOT NULL, `selectedAssetIdsCsv` TEXT NOT NULL, `scriptSummaryText` TEXT, `subtitleSrt` TEXT, `attributionCreditsText` TEXT, `commercialSummaryFa` TEXT, `linkedVideoJobId` TEXT, `linkedImageJobIdsCsv` TEXT NOT NULL, `linkedSocialContentId` TEXT, `scheduledAtEpochMs` INTEGER, `approvedByActorId` TEXT, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))")
                        db.execSQL("INSERT INTO `strategic_policy_memory` VALUES ('pol-v8-keep', 'SECURITY', 1, 'Keep', 'نگهدار', 'Summary', 'خلاصه', 'Rule', 1, 8000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        val db1 = Room.databaseBuilder(context, AfrinaDatabase::class.java, dbName)
            .addMigrations(AfrinaDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val existingPolicies = db1.strategicPolicyMemoryDao().observeAll().first()
            assertEquals(1, existingPolicies.size)
            assertEquals("pol-v8-keep", existingPolicies.first().policyKey)

            val writerEngine = AdaptiveLearningEngine(
                auditLogDao = db1.auditLogDao(),
                persistenceStore = RoomAdaptiveLearningStore(db1.adaptiveLearningDao()),
            )
            writerEngine.submitOwnerFeedback(
                OwnerFeedbackRequest(
                    topicKey = "persistence.check",
                    feedbackText = "Correction: persist versioned records.",
                    explicitFeedbackType = FeedbackType.CORRECTION_WITH_EVIDENCE,
                    evidenceStrength = EvidenceStrength.VERIFIED_SOURCE,
                    priorAssistantWasCorrect = false,
                    proposedCorrectedStatement = "Persist versioned learning records in Room v9.",
                    correctionIsFactuallyValid = true,
                )
            )
            val logs = db1.auditLogDao().observeRecent().first()
            assertTrue(logs.any { it.actor == "adaptive_learning_engine" })
        } finally {
            db1.close()
        }

        // Reopen database and confirm state survived restart
        val db2 = Room.databaseBuilder(context, AfrinaDatabase::class.java, dbName)
            .addMigrations(AfrinaDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val readerEngine = AdaptiveLearningEngine(
                persistenceStore = RoomAdaptiveLearningStore(db2.adaptiveLearningDao()),
            )
            readerEngine.hydrateFromStore()
            assertEquals(1, readerEngine.currentState().feedbackRecords.size)
            assertEquals(1, readerEngine.currentState().correctionHistory.size)
            assertEquals(1, readerEngine.currentState().patterns.size)
            assertEquals(1, readerEngine.currentState().currentVersion)
            assertFalse(readerEngine.currentState().modelRetrainingClaimed)
        } finally {
            db2.close()
            context.deleteDatabase(dbName)
        }
    }
}
