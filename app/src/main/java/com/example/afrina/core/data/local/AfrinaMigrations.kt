package com.example.afrina.core.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Non-destructive Room schema migrations (v1..v8 -> v9).
 * Ensures all 33 canonical v9 tables exist matching exported schema 9.json
 * while preserving existing user records across legacy column/table layouts.
 */
object AfrinaMigrations {
    private val PROJECTS_V9_SQL = "CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `nameFa` TEXT NOT NULL, `slug` TEXT NOT NULL, `description` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `stackTagsCsv` TEXT NOT NULL, `healthStatus` TEXT NOT NULL, `repoFullName` TEXT NOT NULL, `defaultBranch` TEXT NOT NULL, `lastCommitSha` TEXT NOT NULL, `lastBuildStatus` TEXT NOT NULL, `activeEnvironment` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    private val AUDIT_LOGS_V9_SQL = "CREATE TABLE IF NOT EXISTS `audit_logs` (`id` TEXT NOT NULL, `actor` TEXT NOT NULL, `action` TEXT NOT NULL, `target` TEXT NOT NULL, `outcome` TEXT NOT NULL, `timestampEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    private val APPROVAL_REQUESTS_V9_SQL = "CREATE TABLE IF NOT EXISTS `approval_requests` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `agentRole` TEXT NOT NULL, `actionTitleEn` TEXT NOT NULL, `actionTitleFa` TEXT NOT NULL, `commandPreview` TEXT NOT NULL, `riskLevel` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"

    private val V9_CREATE_TABLE_SQL: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `nameFa` TEXT NOT NULL, `slug` TEXT NOT NULL, `description` TEXT NOT NULL, `descriptionFa` TEXT NOT NULL, `stackTagsCsv` TEXT NOT NULL, `healthStatus` TEXT NOT NULL, `repoFullName` TEXT NOT NULL, `defaultBranch` TEXT NOT NULL, `lastCommitSha` TEXT NOT NULL, `lastBuildStatus` TEXT NOT NULL, `activeEnvironment` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `dev_tasks` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `title` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `priority` TEXT NOT NULL, `status` TEXT NOT NULL, `assignedAgent` TEXT, `requiresApproval` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `approval_requests` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `agentRole` TEXT NOT NULL, `actionTitleEn` TEXT NOT NULL, `actionTitleFa` TEXT NOT NULL, `commandPreview` TEXT NOT NULL, `riskLevel` TEXT NOT NULL, `status` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `agent_activities` (`id` TEXT NOT NULL, `projectId` TEXT NOT NULL, `agentRole` TEXT NOT NULL, `summaryEn` TEXT NOT NULL, `summaryFa` TEXT NOT NULL, `toolInvoked` TEXT NOT NULL, `state` TEXT NOT NULL, `timestampLabel` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `notifications` (`id` TEXT NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `bodyEn` TEXT NOT NULL, `bodyFa` TEXT NOT NULL, `severity` TEXT NOT NULL, `isRead` INTEGER NOT NULL, `timestampLabel` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `audit_logs` (`id` TEXT NOT NULL, `actor` TEXT NOT NULL, `action` TEXT NOT NULL, `target` TEXT NOT NULL, `outcome` TEXT NOT NULL, `timestampEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `ai_usage_ledger` (`id` TEXT NOT NULL, `persona` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, `usageCategory` TEXT NOT NULL, `dataClassification` TEXT NOT NULL, `routingKind` TEXT NOT NULL, `fallbackTriggered` INTEGER NOT NULL, `fallbackReason` TEXT, `inputTokens` INTEGER NOT NULL, `outputTokens` INTEGER NOT NULL, `estimatedApiCostUsd` REAL NOT NULL, `estimatedInfraCostUsd` REAL NOT NULL, `isSimulated` INTEGER NOT NULL, `timestampEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `paid_inference_approvals` (`id` TEXT NOT NULL, `persona` TEXT NOT NULL, `taskTitle` TEXT NOT NULL, `complexity` TEXT NOT NULL, `requiresCoding` INTEGER NOT NULL, `requiredModalitiesCsv` TEXT NOT NULL, `dataClassification` TEXT NOT NULL, `explicitSensitiveAuthorized` INTEGER NOT NULL, `targetProviderId` TEXT NOT NULL, `targetModelId` TEXT NOT NULL, `estimatedCostUsd` REAL NOT NULL, `reasonEn` TEXT NOT NULL, `reasonFa` TEXT NOT NULL, `status` TEXT NOT NULL, `isExecuted` INTEGER NOT NULL, `isSimulated` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `persona_identities` (`tenantKey` TEXT NOT NULL, `persona` TEXT NOT NULL, `customName` TEXT NOT NULL, `identitySubtitleEn` TEXT NOT NULL, `identitySubtitleFa` TEXT NOT NULL, `roleSummaryEn` TEXT NOT NULL, `roleSummaryFa` TEXT NOT NULL, `responsibilitiesCsv` TEXT NOT NULL, `warmth` REAL NOT NULL, `formality` REAL NOT NULL, `directness` REAL NOT NULL, `empathy` REAL NOT NULL, `technicalDepth` REAL NOT NULL, `communicationStyleEn` TEXT NOT NULL, `communicationStyleFa` TEXT NOT NULL, `vocabularyNotesCsv` TEXT NOT NULL, `knowledgeScopeTagsCsv` TEXT NOT NULL, `behavioralInstructions` TEXT NOT NULL, `voiceProfileName` TEXT NOT NULL, `voiceGender` TEXT NOT NULL, `pitchOffset` REAL NOT NULL, `speakingRate` REAL NOT NULL, `preferredLocaleTag` TEXT NOT NULL, `authorizedVoiceAssetId` TEXT, `avatarProfileId` TEXT NOT NULL, `distinctFaceIdentityId` TEXT, `clothingStyle` TEXT NOT NULL, `appearanceNotes` TEXT NOT NULL, `visualStylePreset` TEXT NOT NULL, `presentationMode` TEXT NOT NULL, `animationIntensity` REAL NOT NULL, `idleMotionEnabled` INTEGER NOT NULL, `authorizedPhotoAssetIdsCsv` TEXT NOT NULL, `authorizedVideoAssetIdsCsv` TEXT NOT NULL, `preferredLanguage` TEXT NOT NULL, `responseLength` TEXT NOT NULL, `proactivityLevel` REAL NOT NULL, `confirmBeforeExternalActions` INTEGER NOT NULL, `securityRoleAnchor` TEXT NOT NULL, `minimumDataClassification` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`tenantKey`, `persona`))",
        "CREATE TABLE IF NOT EXISTS `persona_identity_revisions` (`id` TEXT NOT NULL, `tenantKey` TEXT NOT NULL, `persona` TEXT NOT NULL, `version` INTEGER NOT NULL, `configurationJson` TEXT NOT NULL, `changeSummary` TEXT NOT NULL, `changedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `identity_media_assets` (`id` TEXT NOT NULL, `ownerTenantKey` TEXT NOT NULL, `kind` TEXT NOT NULL, `privateVaultAlias` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `distinctFaceIdentityId` TEXT, `durationMs` INTEGER, `explicitLikenessOrVoiceAuthorized` INTEGER NOT NULL, `subjectAgeStatus` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `digital_twin_profiles` (`tenantKey` TEXT NOT NULL, `gender` TEXT NOT NULL, `likenessAuthorized` INTEGER NOT NULL, `voiceAuthorized` INTEGER NOT NULL, `subjectAgeStatus` TEXT NOT NULL, `authorizedPhotoAssetIdsCsv` TEXT NOT NULL, `authorizedVideoAssetIdsCsv` TEXT NOT NULL, `authorizedVoiceAssetIdsCsv` TEXT NOT NULL, `communicationStyleSummary` TEXT, `approvedVocabularyCsv` TEXT NOT NULL, `approvedKnowledgeMemoryIdsCsv` TEXT NOT NULL, `editablePersonalityJson` TEXT, `behaviorNotes` TEXT, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`tenantKey`))",
        "CREATE TABLE IF NOT EXISTS `customer_onboardings` (`customerId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `status` TEXT NOT NULL, `subjectAgeStatus` TEXT NOT NULL, `contentPolicyAccepted` INTEGER NOT NULL, `likenessUseAuthorized` INTEGER NOT NULL, `voiceUseAuthorized` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`customerId`))",
        "CREATE TABLE IF NOT EXISTS `shared_memories` (`id` TEXT NOT NULL, `tenantKey` TEXT NOT NULL, `layer` TEXT NOT NULL, `contentSummary` TEXT NOT NULL, `dataClassification` TEXT NOT NULL, `sourcePersona` TEXT NOT NULL, `sourceKind` TEXT NOT NULL, `sourceReferenceId` TEXT NOT NULL, `lastReviewedByOwner` INTEGER NOT NULL, `recordedAtEpochMs` INTEGER NOT NULL, `confidence` REAL NOT NULL, `reviewStatus` TEXT NOT NULL, `ownerCorrectionNote` TEXT, `projectId` TEXT, `preferenceKey` TEXT, `verifiedExperienceCount` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `video_composition_jobs` (`jobId` TEXT NOT NULL, `title` TEXT NOT NULL, `status` TEXT NOT NULL, `progress` REAL NOT NULL, `stageLabelEn` TEXT NOT NULL, `stageLabelFa` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `engineLabel` TEXT NOT NULL, `orientation` TEXT NOT NULL, `imageCount` INTEGER NOT NULL, `audioAttached` INTEGER NOT NULL, `audioStatus` TEXT NOT NULL, `outputUriString` TEXT, `filePath` TEXT, `fileSizeBytes` INTEGER, `durationMs` INTEGER, `width` INTEGER, `height` INTEGER, `hasVideoTrack` INTEGER, `hasAudioTrack` INTEGER, `videoMimeType` TEXT, `audioMimeType` TEXT, `verifiedAtEpochMs` INTEGER, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))",
        "CREATE TABLE IF NOT EXISTS `image_generation_jobs` (`jobId` TEXT NOT NULL, `title` TEXT NOT NULL, `prompt` TEXT NOT NULL, `negativePrompt` TEXT NOT NULL, `persona` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `resolution` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `status` TEXT NOT NULL, `progress` REAL NOT NULL, `stageLabelEn` TEXT NOT NULL, `stageLabelFa` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `estimatedCostUsd` REAL NOT NULL, `actualChargedCostUsd` REAL, `actualCostAvailableFromProvider` INTEGER NOT NULL, `pricingNoteEn` TEXT NOT NULL, `pricingNoteFa` TEXT NOT NULL, `approvalId` TEXT, `dataClassification` TEXT NOT NULL, `explicitSensitiveAuthorized` INTEGER NOT NULL, `outputUriString` TEXT, `filePath` TEXT, `fileSizeBytes` INTEGER, `width` INTEGER, `height` INTEGER, `mimeType` TEXT, `sha256Hex` TEXT, `verifiedAtEpochMs` INTEGER, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))",
        "CREATE TABLE IF NOT EXISTS `cloud_video_generation_jobs` (`jobId` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `providerJobId` TEXT, `title` TEXT NOT NULL, `prompt` TEXT NOT NULL, `mode` TEXT NOT NULL, `referenceImageUriString` TEXT, `motionGuidance` TEXT NOT NULL, `styleGuidance` TEXT NOT NULL, `persona` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, `resolution` TEXT NOT NULL, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `status` TEXT NOT NULL, `awaitingBudgetApproval` INTEGER NOT NULL, `progressFraction` REAL, `progressAvailable` INTEGER NOT NULL, `stageLabelEn` TEXT NOT NULL, `stageLabelFa` TEXT NOT NULL, `executionMode` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `maxRetries` INTEGER NOT NULL, `estimatedCostUsd` REAL NOT NULL, `actualChargedCostUsd` REAL, `actualCostAvailableFromProvider` INTEGER NOT NULL, `pricingNoteEn` TEXT NOT NULL, `pricingNoteFa` TEXT NOT NULL, `approvalId` TEXT, `dataClassification` TEXT NOT NULL, `explicitSensitiveAuthorized` INTEGER NOT NULL, `outputUriString` TEXT, `filePath` TEXT, `fileSizeBytes` INTEGER, `durationMs` INTEGER, `width` INTEGER, `height` INTEGER, `hasAudioTrack` INTEGER, `videoMimeType` TEXT, `sha256Hex` TEXT, `verifiedAtEpochMs` INTEGER, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))",
        "CREATE TABLE IF NOT EXISTS `strategic_policy_memory` (`policyKey` TEXT NOT NULL, `category` TEXT NOT NULL, `version` INTEGER NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `summaryEn` TEXT NOT NULL, `summaryFa` TEXT NOT NULL, `invariantRule` TEXT NOT NULL, `lockedImmutable` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`policyKey`))",
        "CREATE TABLE IF NOT EXISTS `provider_network_entries` (`entryId` TEXT NOT NULL, `capability` TEXT NOT NULL, `providerId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `tier` TEXT NOT NULL, `ownershipKind` TEXT NOT NULL, `priorityRank` INTEGER NOT NULL, `rpmLimit` INTEGER NOT NULL, `rpdLimit` INTEGER NOT NULL, `remainingDailyQuota` INTEGER NOT NULL, `rateLimitedUntilEpochMs` INTEGER NOT NULL, `healthy` INTEGER NOT NULL, `isSimulated` INTEGER NOT NULL, `allowsCommercialUse` INTEGER NOT NULL, `trainsOnInput` INTEGER NOT NULL, `requiresOwnerApprovalForCost` INTEGER NOT NULL, `noMultiAccountBypass` INTEGER NOT NULL, `estimatedCostPerUnitUsd` REAL NOT NULL, `pricingUnitLabel` TEXT NOT NULL, `technicalAdvantagesEn` TEXT NOT NULL, `technicalAdvantagesFa` TEXT NOT NULL, `limitationsNoteEn` TEXT NOT NULL, `limitationsNoteFa` TEXT NOT NULL, `licenseAndTermsSummary` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`entryId`))",
        "CREATE TABLE IF NOT EXISTS `external_dependency_roadmaps` (`dependencyId` TEXT NOT NULL, `capability` TEXT NOT NULL, `currentProviderName` TEXT NOT NULL, `currentProviderTier` TEXT NOT NULL, `freeQuotaSummary` TEXT NOT NULL, `limitationsSummary` TEXT NOT NULL, `actualOperatingCostUsd` REAL NOT NULL, `costPerUnitNote` TEXT NOT NULL, `technicalDependencyDescription` TEXT NOT NULL, `internalReplacementOption` TEXT NOT NULL, `candidateInternalEngineId` TEXT NOT NULL, `requiredHardware` TEXT NOT NULL, `requiredSoftware` TEXT NOT NULL, `requiredExpertise` TEXT NOT NULL, `independenceStatus` TEXT NOT NULL, `targetQualityScore` REAL NOT NULL, `currentQualityScore` REAL NOT NULL, `targetReliabilityPct` REAL NOT NULL, `currentReliabilityPct` REAL NOT NULL, `targetLatencyMs` INTEGER NOT NULL, `currentLatencyMs` INTEGER NOT NULL, `targetCostPerUnitUsd` REAL NOT NULL, `currentCostPerUnitUsd` REAL NOT NULL, `milestoneSummary` TEXT NOT NULL, `ownerApprovedReplacement` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`dependencyId`))",
        "CREATE TABLE IF NOT EXISTS `engineering_candidates` (`candidateId` TEXT NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `summaryEn` TEXT NOT NULL, `summaryFa` TEXT NOT NULL, `targetModule` TEXT NOT NULL, `isolatedBranchName` TEXT NOT NULL, `isolatedWorkspacePath` TEXT NOT NULL, `baselineVersionTag` TEXT NOT NULL, `rollbackSnapshotId` TEXT NOT NULL, `status` TEXT NOT NULL, `testsExecutedCount` INTEGER NOT NULL, `testsPassedCount` INTEGER NOT NULL, `testsVerified` INTEGER NOT NULL, `ownerApprovedActivation` INTEGER NOT NULL, `activationBlockedReason` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`candidateId`))",
        "CREATE TABLE IF NOT EXISTS `intervention_findings` (`findingId` TEXT NOT NULL, `fingerprintKey` TEXT NOT NULL, `category` TEXT NOT NULL, `severity` TEXT NOT NULL, `titleEn` TEXT NOT NULL, `titleFa` TEXT NOT NULL, `detailEn` TEXT NOT NULL, `detailFa` TEXT NOT NULL, `occurrenceCount` INTEGER NOT NULL, `escalatedToOwner` INTEGER NOT NULL, `notificationEmitted` INTEGER NOT NULL, `status` TEXT NOT NULL, `resolutionNote` TEXT, `firstSeenEpochMs` INTEGER NOT NULL, `lastSeenEpochMs` INTEGER NOT NULL, `lastNotifiedEpochMs` INTEGER, PRIMARY KEY(`findingId`))",
        "CREATE TABLE IF NOT EXISTS `uaps_client_grants` (`grantId` TEXT NOT NULL, `clientId` TEXT NOT NULL, `connectedAccountId` TEXT, `platform` TEXT, `projectId` TEXT, `resource` TEXT NOT NULL, `operation` TEXT NOT NULL, `scope` TEXT NOT NULL, `expiresAtEpochMs` INTEGER, `revoked` INTEGER NOT NULL, `grantedByFounderId` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `revokedAtEpochMs` INTEGER, PRIMARY KEY(`grantId`))",
        "CREATE TABLE IF NOT EXISTS `uaps_audit_entries` (`auditId` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorRole` TEXT NOT NULL, `targetSubject` TEXT NOT NULL, `platform` TEXT NOT NULL, `resource` TEXT NOT NULL, `operation` TEXT NOT NULL, `authorizationDecision` TEXT NOT NULL, `grantedScope` TEXT, `executionResult` TEXT NOT NULL, `projectId` TEXT, `correlationId` TEXT NOT NULL, `timestampEpochMs` INTEGER NOT NULL, `previousHashHex` TEXT NOT NULL, `entryHashHex` TEXT NOT NULL, PRIMARY KEY(`auditId`))",
        "CREATE TABLE IF NOT EXISTS `social_accounts` (`accountId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `platform` TEXT NOT NULL, `accountHandle` TEXT NOT NULL, `displayName` TEXT NOT NULL, `externalAccountId` TEXT NOT NULL, `vaultCredentialAlias` TEXT NOT NULL, `isProfessionalOrChannel` INTEGER NOT NULL, `grantedScopesCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `tokenExpiresAtEpochMs` INTEGER, `projectId` TEXT, `lastVerifiedAtEpochMs` INTEGER, `lastError` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`accountId`))",
        "CREATE TABLE IF NOT EXISTS `social_content_items` (`itemId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `platform` TEXT NOT NULL, `accountId` TEXT NOT NULL, `projectId` TEXT, `title` TEXT NOT NULL, `contentBrief` TEXT NOT NULL, `scriptText` TEXT NOT NULL, `captionText` TEXT NOT NULL, `hashtagsCsv` TEXT NOT NULL, `assetReferencesCsv` TEXT NOT NULL, `publishingMode` TEXT NOT NULL, `workflowStage` TEXT NOT NULL, `publishState` TEXT NOT NULL, `scheduledAtEpochMs` INTEGER, `approvedByFounderOrOwnerId` TEXT, `publishedExternalId` TEXT, `containerOrUploadId` TEXT, `lastError` TEXT, `metricsSummary` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`itemId`))",
        "CREATE TABLE IF NOT EXISTS `factory_media_assets` (`assetId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `title` TEXT NOT NULL, `mediaKind` TEXT NOT NULL, `sourceKind` TEXT NOT NULL, `originalSourceName` TEXT NOT NULL, `originalCreator` TEXT, `sourceUrlOrId` TEXT NOT NULL, `localOrStreamRef` TEXT, `durationMs` INTEGER, `licenseType` TEXT NOT NULL, `licenseEvidence` TEXT NOT NULL, `allowsCommercialUse` INTEGER NOT NULL, `allowsEditing` INTEGER NOT NULL, `allowsDerivativeWork` INTEGER NOT NULL, `allowsRedistribution` INTEGER NOT NULL, `allowsTranslationAndDubbing` INTEGER NOT NULL, `attributionRequired` INTEGER NOT NULL, `attributionText` TEXT, `licenseRestrictions` TEXT NOT NULL, `expiresAtEpochMs` INTEGER, `verificationStatus` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`assetId`))",
        "CREATE TABLE IF NOT EXISTS `factory_jobs` (`jobId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `title` TEXT NOT NULL, `userPrompt` TEXT NOT NULL, `targetPlatform` TEXT NOT NULL, `deliverableType` TEXT NOT NULL, `productionMode` TEXT NOT NULL, `publishingMode` TEXT NOT NULL, `currentStage` TEXT NOT NULL, `status` TEXT NOT NULL, `scriptGenerationOrigin` TEXT NOT NULL, `selectedAssetIdsCsv` TEXT NOT NULL, `scriptSummaryText` TEXT, `subtitleSrt` TEXT, `attributionCreditsText` TEXT, `commercialSummaryFa` TEXT, `linkedVideoJobId` TEXT, `linkedImageJobIdsCsv` TEXT NOT NULL, `linkedSocialContentId` TEXT, `scheduledAtEpochMs` INTEGER, `approvedByActorId` TEXT, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))",
        "CREATE TABLE IF NOT EXISTS `adaptive_learning_state` (`stateKey` TEXT NOT NULL, `currentVersion` INTEGER NOT NULL, `policyJson` TEXT NOT NULL, `signalsJson` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`stateKey`))",
        "CREATE TABLE IF NOT EXISTS `adaptive_feedback_records` (`feedbackId` TEXT NOT NULL, `version` INTEGER NOT NULL, `topicKey` TEXT NOT NULL, `feedbackType` TEXT NOT NULL, `stanceTaken` TEXT NOT NULL, `status` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`feedbackId`))",
        "CREATE TABLE IF NOT EXISTS `adaptive_correction_history` (`correctionId` TEXT NOT NULL, `version` INTEGER NOT NULL, `topicKey` TEXT NOT NULL, `sourceFeedbackId` TEXT NOT NULL, `status` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`correctionId`))",
        "CREATE TABLE IF NOT EXISTS `adaptive_learned_patterns` (`patternId` TEXT NOT NULL, `kind` TEXT NOT NULL, `topicKey` TEXT NOT NULL, `status` TEXT NOT NULL, `confidence` REAL NOT NULL, `payloadJson` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`patternId`))",
        "CREATE TABLE IF NOT EXISTS `adaptive_snapshots` (`snapshotId` TEXT NOT NULL, `version` INTEGER NOT NULL, `payloadJson` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`snapshotId`))",
    )

    private val V8_TABLES_SQL: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `uaps_client_grants` (`grantId` TEXT NOT NULL, `clientId` TEXT NOT NULL, `connectedAccountId` TEXT, `platform` TEXT, `projectId` TEXT, `resource` TEXT NOT NULL, `operation` TEXT NOT NULL, `scope` TEXT NOT NULL, `expiresAtEpochMs` INTEGER, `revoked` INTEGER NOT NULL, `grantedByFounderId` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `revokedAtEpochMs` INTEGER, PRIMARY KEY(`grantId`))",
        "CREATE TABLE IF NOT EXISTS `uaps_audit_entries` (`auditId` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorRole` TEXT NOT NULL, `targetSubject` TEXT NOT NULL, `platform` TEXT NOT NULL, `resource` TEXT NOT NULL, `operation` TEXT NOT NULL, `authorizationDecision` TEXT NOT NULL, `grantedScope` TEXT, `executionResult` TEXT NOT NULL, `projectId` TEXT, `correlationId` TEXT NOT NULL, `timestampEpochMs` INTEGER NOT NULL, `previousHashHex` TEXT NOT NULL, `entryHashHex` TEXT NOT NULL, PRIMARY KEY(`auditId`))",
        "CREATE TABLE IF NOT EXISTS `social_accounts` (`accountId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `platform` TEXT NOT NULL, `accountHandle` TEXT NOT NULL, `displayName` TEXT NOT NULL, `externalAccountId` TEXT NOT NULL, `vaultCredentialAlias` TEXT NOT NULL, `isProfessionalOrChannel` INTEGER NOT NULL, `grantedScopesCsv` TEXT NOT NULL, `status` TEXT NOT NULL, `tokenExpiresAtEpochMs` INTEGER, `projectId` TEXT, `lastVerifiedAtEpochMs` INTEGER, `lastError` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`accountId`))",
        "CREATE TABLE IF NOT EXISTS `social_content_items` (`itemId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `platform` TEXT NOT NULL, `accountId` TEXT NOT NULL, `projectId` TEXT, `title` TEXT NOT NULL, `contentBrief` TEXT NOT NULL, `scriptText` TEXT NOT NULL, `captionText` TEXT NOT NULL, `hashtagsCsv` TEXT NOT NULL, `assetReferencesCsv` TEXT NOT NULL, `publishingMode` TEXT NOT NULL, `workflowStage` TEXT NOT NULL, `publishState` TEXT NOT NULL, `scheduledAtEpochMs` INTEGER, `approvedByFounderOrOwnerId` TEXT, `publishedExternalId` TEXT, `containerOrUploadId` TEXT, `lastError` TEXT, `metricsSummary` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`itemId`))",
        "CREATE TABLE IF NOT EXISTS `factory_media_assets` (`assetId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `title` TEXT NOT NULL, `mediaKind` TEXT NOT NULL, `sourceKind` TEXT NOT NULL, `originalSourceName` TEXT NOT NULL, `originalCreator` TEXT, `sourceUrlOrId` TEXT NOT NULL, `localOrStreamRef` TEXT, `durationMs` INTEGER, `licenseType` TEXT NOT NULL, `licenseEvidence` TEXT NOT NULL, `allowsCommercialUse` INTEGER NOT NULL, `allowsEditing` INTEGER NOT NULL, `allowsDerivativeWork` INTEGER NOT NULL, `allowsRedistribution` INTEGER NOT NULL, `allowsTranslationAndDubbing` INTEGER NOT NULL, `attributionRequired` INTEGER NOT NULL, `attributionText` TEXT, `licenseRestrictions` TEXT NOT NULL, `expiresAtEpochMs` INTEGER, `verificationStatus` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`assetId`))",
        "CREATE TABLE IF NOT EXISTS `factory_jobs` (`jobId` TEXT NOT NULL, `ownerTenantId` TEXT NOT NULL, `title` TEXT NOT NULL, `userPrompt` TEXT NOT NULL, `targetPlatform` TEXT NOT NULL, `deliverableType` TEXT NOT NULL, `productionMode` TEXT NOT NULL, `publishingMode` TEXT NOT NULL, `currentStage` TEXT NOT NULL, `status` TEXT NOT NULL, `scriptGenerationOrigin` TEXT NOT NULL, `selectedAssetIdsCsv` TEXT NOT NULL, `scriptSummaryText` TEXT, `subtitleSrt` TEXT, `attributionCreditsText` TEXT, `commercialSummaryFa` TEXT, `linkedVideoJobId` TEXT, `linkedImageJobIdsCsv` TEXT NOT NULL, `linkedSocialContentId` TEXT, `scheduledAtEpochMs` INTEGER, `approvedByActorId` TEXT, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`jobId`))",
    )

    private val MIGRATION_1_2 = object : Migration(1, 2) { override fun migrate(db: SupportSQLiteDatabase) = Unit }
    private val MIGRATION_2_3 = object : Migration(2, 3) { override fun migrate(db: SupportSQLiteDatabase) = Unit }
    private val MIGRATION_3_4 = object : Migration(3, 4) { override fun migrate(db: SupportSQLiteDatabase) = Unit }
    private val MIGRATION_4_5 = object : Migration(4, 5) { override fun migrate(db: SupportSQLiteDatabase) = Unit }
    private val MIGRATION_5_6 = object : Migration(5, 6) { override fun migrate(db: SupportSQLiteDatabase) = Unit }
    private val MIGRATION_6_7 = object : Migration(6, 7) { override fun migrate(db: SupportSQLiteDatabase) = Unit }
    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            V8_TABLES_SQL.forEach { db.execSQL(it) }
        }
    }
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            migrateToV9(db)
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
    )

    private fun migrateToV9(db: SupportSQLiteDatabase) {
        migrateLegacyProjectsIfNeeded(db)
        migrateLegacyAuditLogsIfNeeded(db)
        migrateLegacyApprovalsIfNeeded(db)
        V9_CREATE_TABLE_SQL.forEach { db.execSQL(it) }
    }

    private fun migrateLegacyProjectsIfNeeded(db: SupportSQLiteDatabase) {
        if (!tableExists(db, "projects")) return
        val cols = tableColumns(db, "projects")
        if ("projectId" !in cols || "id" in cols) return

        val tempSql = PROJECTS_V9_SQL.replace("`projects`", "`projects_v9_mig`")
        db.execSQL("DROP TABLE IF EXISTS `projects_v9_mig`")
        db.execSQL(tempSql)
        db.execSQL(
            """
            INSERT OR IGNORE INTO `projects_v9_mig` (
                `id`, `name`, `nameFa`, `slug`, `description`, `descriptionFa`,
                `stackTagsCsv`, `healthStatus`, `repoFullName`, `defaultBranch`,
                `lastCommitSha`, `lastBuildStatus`, `activeEnvironment`, `updatedAtEpochMs`
            )
            SELECT
                `projectId`, `title`, `title`, LOWER(REPLACE(`title`, ' ', '-')), `description`, `description`,
                '', 'HEALTHY', '', 'main',
                '', 'UNKNOWN', 'local', `updatedAt`
            FROM `projects`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `projects`")
        db.execSQL("ALTER TABLE `projects_v9_mig` RENAME TO `projects`")
    }

    private fun migrateLegacyAuditLogsIfNeeded(db: SupportSQLiteDatabase) {
        if (!tableExists(db, "audit_logs")) return
        val cols = tableColumns(db, "audit_logs")
        val expected = setOf("id", "actor", "action", "target", "outcome", "timestampEpochMs")
        if (cols == expected || !cols.containsAll(expected)) return

        val tempSql = AUDIT_LOGS_V9_SQL.replace("`audit_logs`", "`audit_logs_v9_mig`")
        db.execSQL("DROP TABLE IF EXISTS `audit_logs_v9_mig`")
        db.execSQL(tempSql)
        db.execSQL(
            """
            INSERT OR IGNORE INTO `audit_logs_v9_mig` (`id`, `actor`, `action`, `target`, `outcome`, `timestampEpochMs`)
            SELECT `id`, `actor`, `action`, `target`, `outcome`, `timestampEpochMs` FROM `audit_logs`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `audit_logs`")
        db.execSQL("ALTER TABLE `audit_logs_v9_mig` RENAME TO `audit_logs`")
    }

    private fun migrateLegacyApprovalsIfNeeded(db: SupportSQLiteDatabase) {
        if (!tableExists(db, "approvals")) return
        db.execSQL(APPROVAL_REQUESTS_V9_SQL)
        val cols = tableColumns(db, "approvals")
        val required = setOf("approvalId", "title", "description", "requestedBy", "timestamp", "status")
        if (cols.containsAll(required)) {
            db.execSQL(
                """
                INSERT OR IGNORE INTO `approval_requests` (
                    `id`, `projectId`, `agentRole`, `actionTitleEn`, `actionTitleFa`,
                    `commandPreview`, `riskLevel`, `status`, `createdAtEpochMs`
                )
                SELECT
                    `approvalId`, '', `requestedBy`, `title`, `title`,
                    `description`, 'MEDIUM', `status`, `timestamp`
                FROM `approvals`
                """.trimIndent()
            )
        }
        db.execSQL("DROP TABLE `approvals`")
    }

    private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
        return db.query(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
            arrayOf(tableName),
        ).use { cursor -> cursor.moveToFirst() }
    }

    private fun tableColumns(db: SupportSQLiteDatabase, tableName: String): Set<String> {
        val result = mutableSetOf<String>()
        db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) result.add(cursor.getString(nameIdx))
            }
        }
        return result
    }
}
