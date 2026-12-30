package com.example.afrina.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String = "",
    val name: String = "",
    val nameFa: String = "",
    val slug: String = "",
    val description: String = "",
    val descriptionFa: String = "",
    val stackTagsCsv: String = "",
    val healthStatus: String = "",
    val repoFullName: String = "",
    val defaultBranch: String = "",
    val lastCommitSha: String = "",
    val lastBuildStatus: String = "",
    val activeEnvironment: String = "",
    val updatedAtEpochMs: Long = 0L,
) {
    val projectId: String get() = id
    val title: String get() = name
}

@Entity(tableName = "dev_tasks")
data class DevTaskEntity(
    @PrimaryKey val id: String = "",
    val projectId: String = "",
    val title: String = "",
    val titleFa: String = "",
    val priority: String = "",
    val status: String = "",
    val assignedAgent: String? = null,
    val requiresApproval: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "approval_requests")
data class ApprovalEntity(
    @PrimaryKey val id: String = "",
    val projectId: String = "",
    val agentRole: String = "",
    val actionTitleEn: String = "",
    val actionTitleFa: String = "",
    val commandPreview: String = "",
    val riskLevel: String = "",
    val status: String = "",
    val createdAtEpochMs: Long = 0L,
) {
    val approvalId: String get() = id
}

@Entity(tableName = "agent_activities")
data class AgentActivityEntity(
    @PrimaryKey val id: String = "",
    val projectId: String = "",
    val agentRole: String = "",
    val summaryEn: String = "",
    val summaryFa: String = "",
    val toolInvoked: String = "",
    val state: String = "",
    val timestampLabel: String = "",
    val createdAtEpochMs: Long = 0L,
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String = "",
    val titleEn: String = "",
    val titleFa: String = "",
    val bodyEn: String = "",
    val bodyFa: String = "",
    val severity: String = "",
    val isRead: Boolean = false,
    val timestampLabel: String = "",
    val createdAtEpochMs: Long = 0L,
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String = "",
    val actor: String = "",
    val action: String = "",
    val target: String = "",
    val outcome: String = "",
    val timestampEpochMs: Long = 0L,
)

@Entity(tableName = "ai_usage_ledger")
data class AiUsageLedgerEntity(
    @PrimaryKey val id: String = "",
    val persona: String = "",
    val providerId: String = "",
    val modelId: String = "",
    val taskTitle: String = "",
    val usageCategory: String = "",
    val dataClassification: String = "",
    val routingKind: String = "",
    val fallbackTriggered: Boolean = false,
    val fallbackReason: String? = null,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val estimatedApiCostUsd: Double = 0.0,
    val estimatedInfraCostUsd: Double = 0.0,
    val isSimulated: Boolean = false,
    val timestampEpochMs: Long = 0L,
)

@Entity(tableName = "paid_inference_approvals")
data class PaidInferenceApprovalEntity(
    @PrimaryKey val id: String = "",
    val persona: String = "",
    val taskTitle: String = "",
    val complexity: String = "",
    val requiresCoding: Boolean = false,
    val requiredModalitiesCsv: String = "",
    val dataClassification: String = "",
    val explicitSensitiveAuthorized: Boolean = false,
    val targetProviderId: String = "",
    val targetModelId: String = "",
    val estimatedCostUsd: Double = 0.0,
    val reasonEn: String = "",
    val reasonFa: String = "",
    val status: String = "",
    val isExecuted: Boolean = false,
    val isSimulated: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "persona_identities", primaryKeys = ["tenantKey", "persona"])
data class PersonaIdentityConfigEntity(
    val tenantKey: String = "",
    val persona: String = "",
    val customName: String = "",
    val identitySubtitleEn: String = "",
    val identitySubtitleFa: String = "",
    val roleSummaryEn: String = "",
    val roleSummaryFa: String = "",
    val responsibilitiesCsv: String = "",
    val warmth: Double = 0.0,
    val formality: Double = 0.0,
    val directness: Double = 0.0,
    val empathy: Double = 0.0,
    val technicalDepth: Double = 0.0,
    val communicationStyleEn: String = "",
    val communicationStyleFa: String = "",
    val vocabularyNotesCsv: String = "",
    val knowledgeScopeTagsCsv: String = "",
    val behavioralInstructions: String = "",
    val voiceProfileName: String = "",
    val voiceGender: String = "",
    val pitchOffset: Double = 0.0,
    val speakingRate: Double = 0.0,
    val preferredLocaleTag: String = "",
    val authorizedVoiceAssetId: String? = null,
    val avatarProfileId: String = "",
    val distinctFaceIdentityId: String? = null,
    val clothingStyle: String = "",
    val appearanceNotes: String = "",
    val visualStylePreset: String = "",
    val presentationMode: String = "",
    val animationIntensity: Double = 0.0,
    val idleMotionEnabled: Boolean = false,
    val authorizedPhotoAssetIdsCsv: String = "",
    val authorizedVideoAssetIdsCsv: String = "",
    val preferredLanguage: String = "",
    val responseLength: String = "",
    val proactivityLevel: Double = 0.0,
    val confirmBeforeExternalActions: Boolean = false,
    val securityRoleAnchor: String = "",
    val minimumDataClassification: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "persona_identity_revisions")
data class PersonaIdentityRevisionEntity(
    @PrimaryKey val id: String = "",
    val tenantKey: String = "",
    val persona: String = "",
    val version: Int = 0,
    val configurationJson: String = "",
    val changeSummary: String = "",
    val changedAtEpochMs: Long = 0L,
)

@Entity(tableName = "identity_media_assets")
data class IdentityMediaAssetEntity(
    @PrimaryKey val id: String = "",
    val ownerTenantKey: String = "",
    val kind: String = "",
    val privateVaultAlias: String = "",
    val mimeType: String = "",
    val distinctFaceIdentityId: String? = null,
    val durationMs: Long? = null,
    val explicitLikenessOrVoiceAuthorized: Boolean = false,
    val subjectAgeStatus: String = "",
    val createdAtEpochMs: Long = 0L,
)

@Entity(tableName = "digital_twin_profiles")
data class DigitalTwinProfileEntity(
    @PrimaryKey val tenantKey: String = "",
    val gender: String = "",
    val likenessAuthorized: Boolean = false,
    val voiceAuthorized: Boolean = false,
    val subjectAgeStatus: String = "",
    val authorizedPhotoAssetIdsCsv: String = "",
    val authorizedVideoAssetIdsCsv: String = "",
    val authorizedVoiceAssetIdsCsv: String = "",
    val communicationStyleSummary: String? = null,
    val approvedVocabularyCsv: String = "",
    val approvedKnowledgeMemoryIdsCsv: String = "",
    val editablePersonalityJson: String? = null,
    val behaviorNotes: String? = null,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "customer_onboardings")
data class CustomerOnboardingEntity(
    @PrimaryKey val customerId: String = "",
    val displayName: String = "",
    val status: String = "",
    val subjectAgeStatus: String = "",
    val contentPolicyAccepted: Boolean = false,
    val likenessUseAuthorized: Boolean = false,
    val voiceUseAuthorized: Boolean = false,
    val createdAtEpochMs: Long = 0L,
)

@Entity(tableName = "shared_memories")
data class SharedMemoryEntity(
    @PrimaryKey val id: String = "",
    val tenantKey: String = "",
    val layer: String = "",
    val contentSummary: String = "",
    val dataClassification: String = "",
    val sourcePersona: String = "",
    val sourceKind: String = "",
    val sourceReferenceId: String = "",
    val lastReviewedByOwner: Boolean = false,
    val recordedAtEpochMs: Long = 0L,
    val confidence: Double = 0.0,
    val reviewStatus: String = "",
    val ownerCorrectionNote: String? = null,
    val projectId: String? = null,
    val preferenceKey: String? = null,
    val verifiedExperienceCount: Int = 0,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "video_composition_jobs")
data class VideoCompositionJobEntity(
    @PrimaryKey val jobId: String = "",
    val title: String = "",
    val status: String = "",
    val progress: Double = 0.0,
    val stageLabelEn: String = "",
    val stageLabelFa: String = "",
    val executionMode: String = "",
    val engineLabel: String = "",
    val orientation: String = "",
    val imageCount: Int = 0,
    val audioAttached: Int = 0,
    val audioStatus: String = "",
    val outputUriString: String? = null,
    val filePath: String? = null,
    val fileSizeBytes: Long? = null,
    val durationMs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val hasVideoTrack: Boolean? = null,
    val hasAudioTrack: Boolean? = null,
    val videoMimeType: String? = null,
    val audioMimeType: String? = null,
    val verifiedAtEpochMs: Long? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "image_generation_jobs")
data class ImageGenerationJobEntity(
    @PrimaryKey val jobId: String = "",
    val title: String = "",
    val prompt: String = "",
    val negativePrompt: String = "",
    val persona: String = "",
    val aspectRatio: String = "",
    val resolution: String = "",
    val providerId: String = "",
    val modelId: String = "",
    val status: String = "",
    val progress: Double = 0.0,
    val stageLabelEn: String = "",
    val stageLabelFa: String = "",
    val executionMode: String = "",
    val estimatedCostUsd: Double = 0.0,
    val actualChargedCostUsd: Double? = null,
    val actualCostAvailableFromProvider: Boolean = false,
    val pricingNoteEn: String = "",
    val pricingNoteFa: String = "",
    val approvalId: String? = null,
    val dataClassification: String = "",
    val explicitSensitiveAuthorized: Boolean = false,
    val outputUriString: String? = null,
    val filePath: String? = null,
    val fileSizeBytes: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val mimeType: String? = null,
    val sha256Hex: String? = null,
    val verifiedAtEpochMs: Long? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "cloud_video_generation_jobs")
data class CloudVideoGenerationJobEntity(
    @PrimaryKey val jobId: String = "",
    val idempotencyKey: String = "",
    val providerJobId: String? = null,
    val title: String = "",
    val prompt: String = "",
    val mode: String = "",
    val referenceImageUriString: String? = null,
    val motionGuidance: String = "",
    val styleGuidance: String = "",
    val persona: String = "",
    val aspectRatio: String = "",
    val durationSeconds: Int = 0,
    val resolution: String = "",
    val providerId: String = "",
    val modelId: String = "",
    val status: String = "",
    val awaitingBudgetApproval: Int = 0,
    val progressFraction: Double? = null,
    val progressAvailable: Int = 0,
    val stageLabelEn: String = "",
    val stageLabelFa: String = "",
    val executionMode: String = "",
    val retryCount: Int = 0,
    val maxRetries: Int = 0,
    val estimatedCostUsd: Double = 0.0,
    val actualChargedCostUsd: Double? = null,
    val actualCostAvailableFromProvider: Boolean = false,
    val pricingNoteEn: String = "",
    val pricingNoteFa: String = "",
    val approvalId: String? = null,
    val dataClassification: String = "",
    val explicitSensitiveAuthorized: Boolean = false,
    val outputUriString: String? = null,
    val filePath: String? = null,
    val fileSizeBytes: Long? = null,
    val durationMs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val hasAudioTrack: Boolean? = null,
    val videoMimeType: String? = null,
    val sha256Hex: String? = null,
    val verifiedAtEpochMs: Long? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "strategic_policy_memory")
data class StrategicPolicyMemoryEntity(
    @PrimaryKey val policyKey: String = "",
    val category: String = "",
    val version: Int = 0,
    val titleEn: String = "",
    val titleFa: String = "",
    val summaryEn: String = "",
    val summaryFa: String = "",
    val invariantRule: String = "",
    val lockedImmutable: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "provider_network_entries")
data class ProviderNetworkEntryEntity(
    @PrimaryKey val entryId: String = "",
    val capability: String = "",
    val providerId: String = "",
    val displayName: String = "",
    val tier: String = "",
    val ownershipKind: String = "",
    val priorityRank: Int = 0,
    val rpmLimit: Int = 0,
    val rpdLimit: Int = 0,
    val remainingDailyQuota: Int = 0,
    val rateLimitedUntilEpochMs: Long = 0L,
    val healthy: Boolean = false,
    val isSimulated: Boolean = false,
    val allowsCommercialUse: Boolean = false,
    val trainsOnInput: Boolean = false,
    val requiresOwnerApprovalForCost: Boolean = false,
    val noMultiAccountBypass: Boolean = false,
    val estimatedCostPerUnitUsd: Double = 0.0,
    val pricingUnitLabel: String = "",
    val technicalAdvantagesEn: String = "",
    val technicalAdvantagesFa: String = "",
    val limitationsNoteEn: String = "",
    val limitationsNoteFa: String = "",
    val licenseAndTermsSummary: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "external_dependency_roadmaps")
data class ExternalDependencyRoadmapEntity(
    @PrimaryKey val dependencyId: String = "",
    val capability: String = "",
    val currentProviderName: String = "",
    val currentProviderTier: String = "",
    val freeQuotaSummary: String = "",
    val limitationsSummary: String = "",
    val actualOperatingCostUsd: Double = 0.0,
    val costPerUnitNote: String = "",
    val technicalDependencyDescription: String = "",
    val internalReplacementOption: String = "",
    val candidateInternalEngineId: String = "",
    val requiredHardware: String = "",
    val requiredSoftware: String = "",
    val requiredExpertise: String = "",
    val independenceStatus: String = "",
    val targetQualityScore: Double = 0.0,
    val currentQualityScore: Double = 0.0,
    val targetReliabilityPct: Double = 0.0,
    val currentReliabilityPct: Double = 0.0,
    val targetLatencyMs: Long = 0L,
    val currentLatencyMs: Long = 0L,
    val targetCostPerUnitUsd: Double = 0.0,
    val currentCostPerUnitUsd: Double = 0.0,
    val milestoneSummary: String = "",
    val ownerApprovedReplacement: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "engineering_candidates")
data class EngineeringCandidateEntity(
    @PrimaryKey val candidateId: String = "",
    val titleEn: String = "",
    val titleFa: String = "",
    val summaryEn: String = "",
    val summaryFa: String = "",
    val targetModule: String = "",
    val isolatedBranchName: String = "",
    val isolatedWorkspacePath: String = "",
    val baselineVersionTag: String = "",
    val rollbackSnapshotId: String = "",
    val status: String = "",
    val testsExecutedCount: Int = 0,
    val testsPassedCount: Int = 0,
    val testsVerified: Boolean = false,
    val ownerApprovedActivation: Boolean = false,
    val activationBlockedReason: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "intervention_findings")
data class InterventionFindingEntity(
    @PrimaryKey val findingId: String = "",
    val fingerprintKey: String = "",
    val category: String = "",
    val severity: String = "",
    val titleEn: String = "",
    val titleFa: String = "",
    val detailEn: String = "",
    val detailFa: String = "",
    val occurrenceCount: Int = 0,
    val escalatedToOwner: Boolean = false,
    val notificationEmitted: Boolean = false,
    val status: String = "",
    val resolutionNote: String? = null,
    val firstSeenEpochMs: Long = 0L,
    val lastSeenEpochMs: Long = 0L,
    val lastNotifiedEpochMs: Long? = null,
)

@Entity(tableName = "uaps_client_grants")
data class UapsClientGrantEntity(
    @PrimaryKey val grantId: String = "",
    val clientId: String = "",
    val connectedAccountId: String? = null,
    val platform: String? = null,
    val projectId: String? = null,
    val resource: String = "",
    val operation: String = "",
    val scope: String = "",
    val expiresAtEpochMs: Long? = null,
    val revoked: Boolean = false,
    val grantedByFounderId: String = "",
    val createdAtEpochMs: Long = 0L,
    val revokedAtEpochMs: Long? = null,
)

@Entity(tableName = "uaps_audit_entries")
data class UapsAuditEntity(
    @PrimaryKey val auditId: String = "",
    val actorId: String = "",
    val actorRole: String = "",
    val targetSubject: String = "",
    val platform: String = "",
    val resource: String = "",
    val operation: String = "",
    val authorizationDecision: String = "",
    val grantedScope: String? = null,
    val executionResult: String = "",
    val projectId: String? = null,
    val correlationId: String = "",
    val timestampEpochMs: Long = 0L,
    val previousHashHex: String = "",
    val entryHashHex: String = "",
)

@Entity(tableName = "social_accounts")
data class SocialAccountEntity(
    @PrimaryKey val accountId: String = "",
    val ownerTenantId: String = "",
    val platform: String = "",
    val accountHandle: String = "",
    val displayName: String = "",
    val externalAccountId: String = "",
    val vaultCredentialAlias: String = "",
    val isProfessionalOrChannel: Boolean = false,
    val grantedScopesCsv: String = "",
    val status: String = "",
    val tokenExpiresAtEpochMs: Long? = null,
    val projectId: String? = null,
    val lastVerifiedAtEpochMs: Long? = null,
    val lastError: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "social_content_items")
data class SocialContentItemEntity(
    @PrimaryKey val itemId: String = "",
    val ownerTenantId: String = "",
    val platform: String = "",
    val accountId: String = "",
    val projectId: String? = null,
    val title: String = "",
    val contentBrief: String = "",
    val scriptText: String = "",
    val captionText: String = "",
    val hashtagsCsv: String = "",
    val assetReferencesCsv: String = "",
    val publishingMode: String = "",
    val workflowStage: String = "",
    val publishState: String = "",
    val scheduledAtEpochMs: Long? = null,
    val approvedByFounderOrOwnerId: String? = null,
    val publishedExternalId: String? = null,
    val containerOrUploadId: String? = null,
    val lastError: String? = null,
    val metricsSummary: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "factory_media_assets")
data class FactoryMediaAssetEntity(
    @PrimaryKey val assetId: String = "",
    val ownerTenantId: String = "",
    val title: String = "",
    val mediaKind: String = "",
    val sourceKind: String = "",
    val originalSourceName: String = "",
    val originalCreator: String? = null,
    val sourceUrlOrId: String = "",
    val localOrStreamRef: String? = null,
    val durationMs: Long? = null,
    val licenseType: String = "",
    val licenseEvidence: String = "",
    val allowsCommercialUse: Boolean = false,
    val allowsEditing: Boolean = false,
    val allowsDerivativeWork: Boolean = false,
    val allowsRedistribution: Boolean = false,
    val allowsTranslationAndDubbing: Boolean = false,
    val attributionRequired: Boolean = false,
    val attributionText: String? = null,
    val licenseRestrictions: String = "",
    val expiresAtEpochMs: Long? = null,
    val verificationStatus: String = "",
    val createdAtEpochMs: Long = 0L,
)

@Entity(tableName = "factory_jobs")
data class ContentFactoryJobEntity(
    @PrimaryKey val jobId: String = "",
    val ownerTenantId: String = "",
    val title: String = "",
    val userPrompt: String = "",
    val targetPlatform: String = "",
    val deliverableType: String = "",
    val productionMode: String = "",
    val publishingMode: String = "",
    val currentStage: String = "",
    val status: String = "",
    val scriptGenerationOrigin: String = "",
    val selectedAssetIdsCsv: String = "",
    val scriptSummaryText: String? = null,
    val subtitleSrt: String? = null,
    val attributionCreditsText: String? = null,
    val commercialSummaryFa: String? = null,
    val linkedVideoJobId: String? = null,
    val linkedImageJobIdsCsv: String = "",
    val linkedSocialContentId: String? = null,
    val scheduledAtEpochMs: Long? = null,
    val approvedByActorId: String? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "adaptive_learning_state")
data class AdaptiveLearningStateEntity(
    @PrimaryKey val stateKey: String = "",
    val currentVersion: Int = 0,
    val policyJson: String = "",
    val signalsJson: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "adaptive_feedback_records")
data class AdaptiveFeedbackRecordEntity(
    @PrimaryKey val feedbackId: String = "",
    val version: Int = 0,
    val topicKey: String = "",
    val feedbackType: String = "",
    val stanceTaken: String = "",
    val status: String = "",
    val payloadJson: String = "",
    val createdAtEpochMs: Long = 0L,
)

@Entity(tableName = "adaptive_correction_history")
data class AdaptiveCorrectionHistoryEntity(
    @PrimaryKey val correctionId: String = "",
    val version: Int = 0,
    val topicKey: String = "",
    val sourceFeedbackId: String = "",
    val status: String = "",
    val payloadJson: String = "",
    val createdAtEpochMs: Long = 0L,
)

@Entity(tableName = "adaptive_learned_patterns")
data class AdaptiveLearnedPatternEntity(
    @PrimaryKey val patternId: String = "",
    val kind: String = "",
    val topicKey: String = "",
    val status: String = "",
    val confidence: Double = 0.0,
    val payloadJson: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Entity(tableName = "adaptive_snapshots")
data class AdaptiveSnapshotEntity(
    @PrimaryKey val snapshotId: String = "",
    val version: Int = 0,
    val payloadJson: String = "",
    val createdAtEpochMs: Long = 0L,
)
