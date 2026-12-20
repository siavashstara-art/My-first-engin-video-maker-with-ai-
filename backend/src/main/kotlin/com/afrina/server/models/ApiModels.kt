package com.afrina.server.models

import kotlinx.serialization.Serializable

@Serializable
enum class ServerErrorCode {
    VALIDATION_ERROR,
    AUTHENTICATION_ERROR,
    AUTHORIZATION_ERROR,
    RATE_LIMIT_EXCEEDED,
    PROVIDER_ERROR,
    INFRASTRUCTURE_ERROR,
    INSUFFICIENT_APPROVAL,
    CAPABILITY_UNAVAILABLE,
}

@Serializable
enum class Role {
    OWNER,
    ADMIN,
    DEVELOPER,
    USER,
    SERVICE,
}

@Serializable
enum class ApplicationStatus {
    ACTIVE,
    SUSPENDED,
    REVOKED,
}

@Serializable
enum class EditionTier {
    FOUNDER_MASTER,
    BASIC,
    PRO,
    ENTERPRISE,
}

@Serializable
enum class ContentRating(val minAge: Int) {
    RATING_ALL(0),
    RATING_12_PLUS(12),
    RATING_16_PLUS(16),
    RATING_18_PLUS(18),
}

@Serializable
enum class FactoryGovernanceAction {
    MODIFY_AFRINA_CORE,
    UPGRADE_AFRINA_CORE,
    CREATE_ECOSYSTEM_AI,
    CREATE_ECOSYSTEM_PERSONA_AVATAR,
    PRODUCE_WHITE_LABEL_TWIN,
    USE_GENERAL_ASSISTANT,
    USE_PRO_CONTENT_FACTORY,
    DEVELOP_CLIENT_OWN_PROJECT,
}

@Serializable
enum class CapabilityType {
    IMAGE_GENERATION,
    CLOUD_GENERATIVE_VIDEO,
    TEXT_REASONING,
    AUDIO_TTS_STT,
    CONTENT_GENERATION,
    CLIENT_DEV_SANDBOX,
}

/**
 * Reuses AFRINA Android DataClassification contract for privacy protection.
 */
@Serializable
enum class DataClassification {
    PUBLIC_OR_SYNTHETIC,
    OWNER_PRIVATE,
    DIGITAL_TWIN_SENSITIVE;

    val isSensitiveOwnerData: Boolean
        get() = this == OWNER_PRIVATE || this == DIGITAL_TWIN_SENSITIVE
}

@Serializable
enum class JobStatus {
    SUBMITTED,
    QUEUED,
    RUNNING,
    PROGRESS,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

@Serializable
enum class CostPricingStatus {
    ESTIMATED,
    ACTUAL,
    COST_UNKNOWN,
}

@Serializable
data class ApiErrorDetail(
    val code: ServerErrorCode,
    val message: String,
    val retryable: Boolean = false,
)

@Serializable
data class ApiErrorEnvelope(
    val ok: Boolean = false,
    val requestId: String,
    val error: ApiErrorDetail,
)

@Serializable
data class ApiEnvelope<T>(
    val ok: Boolean = true,
    val requestId: String,
    val data: T,
)

@Serializable
data class CapabilityStatusSummary(
    val capability: CapabilityType,
    val providerId: String,
    val available: Boolean,
    val reason: String,
)

@Serializable
data class HealthStatusResponse(
    val status: String,
    val readiness: String,
    val databaseConnected: Boolean,
    val schemaVersion: Int,
    val storageBackend: String,
    val persistentSigningSecretConfigured: Boolean,
    val defaultOwnerAutoSpendLimitUsd: Double,
    val capabilities: List<CapabilityStatusSummary>,
    val timestampEpochMs: Long,
)

@Serializable
data class UserSummary(
    val userId: String,
    val email: String,
    val displayName: String,
    val role: Role,
    val status: String,
    val createdAtEpochMs: Long,
)

@Serializable
data class BootstrapOwnerRequest(
    val email: String,
    val displayName: String,
    val password: String,
    val bootstrapSecret: String? = null,
    val defaultAppName: String = "AFRINA Android Core Client",
)

@Serializable
data class BootstrapOwnerResponse(
    val owner: UserSummary,
    val application: ApplicationSummary,
    val appClientId: String,
    val appClientSecret: String,
)

@Serializable
data class RegisterRequest(
    val email: String,
    val displayName: String,
    val password: String,
)

@Serializable
data class LoginRequest(
    val email: String,
    val password: String,
)

@Serializable
data class RefreshTokenRequest(
    val refreshToken: String,
)

@Serializable
data class LogoutRequest(
    val refreshToken: String? = null,
)

@Serializable
data class LogoutResponse(
    val loggedOut: Boolean,
    val revokedSession: Boolean,
)

@Serializable
data class AuthTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long,
    val user: UserSummary,
    val appId: String,
)

@Serializable
data class CreateApplicationRequest(
    val appId: String,
    val name: String,
    val allowedCapabilities: List<CapabilityType>,
    val rateLimitPerMinute: Int = 120,
    val dailyQuota: Int = 1000,
    val monthlyQuota: Int = 25_000,
    val editionTier: EditionTier? = null,
    val tenantId: String? = null,
)

@Serializable
data class ApplicationCredentialIssued(
    val credentialId: String,
    val appId: String,
    val keyPrefix: String,
    val clientSecret: String,
)

@Serializable
data class ApiCredentialMetadata(
    val credentialId: String,
    val appId: String,
    val keyPrefix: String,
    val revoked: Boolean,
    val createdAtEpochMs: Long,
    val revokedAtEpochMs: Long? = null,
)

@Serializable
data class UpdateApplicationStatusRequest(
    val status: ApplicationStatus,
)

@Serializable
data class CreateApplicationResponse(
    val application: ApplicationSummary,
    val initialCredential: ApplicationCredentialIssued,
)

@Serializable
data class ApplicationSummary(
    val appId: String,
    val name: String,
    val ownerUserId: String,
    val tenantId: String = ownerUserId,
    val editionTier: EditionTier = EditionTier.BASIC,
    val maxContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val status: ApplicationStatus,
    val allowedCapabilities: List<CapabilityType>,
    val rateLimitPerMinute: Int,
    val dailyQuota: Int = 1000,
    val monthlyQuota: Int = 25_000,
    val callerUserId: String? = null,
    val callerRole: Role? = null,
    val createdAtEpochMs: Long,
)

@Serializable
data class CreateSpendingApprovalRequest(
    val capability: CapabilityType,
    val maxApprovedCostUsd: Double? = null,
    val allowUnknownCost: Boolean = false,
    val allowSensitiveData: Boolean = false,
    val targetUserId: String? = null,
    val targetAppId: String? = null,
    val ttlSeconds: Long = 3600L,
)

@Serializable
data class SpendingApprovalSummary(
    val approvalId: String,
    val approvedByUserId: String,
    val forUserId: String?,
    val appId: String?,
    val capability: CapabilityType,
    val maxApprovedCostUsd: Double?,
    val allowUnknownCost: Boolean,
    val allowSensitiveData: Boolean,
    val expiresAtEpochMs: Long,
    val consumedByJobId: String?,
)

@Serializable
data class CreateImageGenerationRequest(
    val prompt: String,
    val negativePrompt: String = "",
    val aspectRatio: String = "1:1",
    val resolution: String = "1K",
    val modelId: String = "gemini-nano-banana-2.1",
    val referenceImageBase64OrUrl: String? = null,
    val transformationMode: String = "STANDARD", // STANDARD, FACE_AGING, VIRTUAL_TRY_ON, POSTER
    val dataClassification: DataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val explicitSensitiveDataAuthorized: Boolean = false,
    val explicitBudgetApprovalId: String? = null,
    val idempotencyKey: String? = null,
)

@Serializable
data class CreateVideoGenerationRequest(
    val mode: String = "TEXT_TO_VIDEO",
    val prompt: String,
    val referenceImageUri: String? = null,
    val durationSeconds: Int = 5,
    val aspectRatio: String = "16:9",
    val resolution: String = "720p",
    val motionInstruction: String = "",
    val styleInstruction: String = "",
    val modelId: String = "cloud-video-default",
    val dataClassification: DataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val explicitSensitiveDataAuthorized: Boolean = false,
    val explicitBudgetApprovalId: String? = null,
    val idempotencyKey: String? = null,
)

@Serializable
data class CreateAudioAiRequest(
    val mode: String = "TTS", // TTS, STT
    val textOrAudioRef: String,
    val localeTag: String = "fa-IR",
    val voiceProfileName: String = "Nafas Core Voice",
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val dataClassification: DataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
    val explicitSensitiveDataAuthorized: Boolean = false,
    val explicitBudgetApprovalId: String? = null,
)

@Serializable
data class CreateContentAiRequest(
    val topic: String,
    val platform: String = "INSTAGRAM",
    val language: String = "fa",
    val tone: String = "executive",
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val dataClassification: DataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
    val explicitSensitiveDataAuthorized: Boolean = false,
    val explicitBudgetApprovalId: String? = null,
)

@Serializable
data class CreateTextReasoningRequest(
    val prompt: String,
    val personaMode: String = "NAFAS",
    val modelId: String = "gemini-2.5-flash",
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val dataClassification: DataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
    val explicitSensitiveDataAuthorized: Boolean = false,
    val explicitBudgetApprovalId: String? = null,
)

@Serializable
data class SubmitAsyncJobRequest(
    val capability: CapabilityType,
    val payloadJson: String,
    val modelId: String = "afrina-default",
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val dataClassification: DataClassification = DataClassification.PUBLIC_OR_SYNTHETIC,
    val explicitSensitiveDataAuthorized: Boolean = false,
    val explicitBudgetApprovalId: String? = null,
    val idempotencyKey: String? = null,
)

@Serializable
data class GenerationJobResponse(
    val jobId: String,
    val userId: String,
    val tenantId: String = userId,
    val appId: String,
    val capability: CapabilityType,
    val providerId: String,
    val providerOperationId: String?,
    val modelId: String,
    val status: JobStatus,
    val progressPercent: Int,
    val stageMessage: String,
    val idempotencyKey: String?,
    val dataClassification: DataClassification,
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val retryCount: Int,
    val maxRetries: Int,
    val costStatus: CostPricingStatus,
    val estimatedCostUsd: Double?,
    val actualCostUsd: Double?,
    val approvalId: String?,
    val outputDownloadPath: String?,
    val signedDownloadUrl: String? = null,
    val outputMimeType: String?,
    val outputSizeBytes: Long?,
    val outputSha256: String?,
    val outputExpiresAtEpochMs: Long?,
    val errorCode: ServerErrorCode?,
    val errorMessage: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Serializable
data class UsageRecordResponse(
    val recordId: String,
    val jobId: String,
    val tenantId: String = "",
    val appId: String,
    val capability: CapabilityType,
    val providerId: String,
    val modelId: String,
    val units: Double,
    val unitType: String,
    val costStatus: CostPricingStatus,
    val estimatedCostUsd: Double?,
    val actualCostUsd: Double?,
    val createdAtEpochMs: Long,
)

@Serializable
data class UsageMeResponse(
    val userId: String,
    val tenantId: String = userId,
    val appId: String,
    val editionTier: EditionTier = EditionTier.BASIC,
    val dailyQuotaLimit: Int = 1000,
    val dailyQuotaUsed: Int = 0,
    val monthlyQuotaLimit: Int = 25_000,
    val monthlyQuotaUsed: Int = 0,
    val totalJobs: Int,
    val completedJobs: Int,
    val failedJobs: Int,
    val estimatedTotalUsd: Double,
    val actualTotalUsd: Double,
    val records: List<UsageRecordResponse>,
)

@Serializable
data class CreateDeveloperRequest(
    val email: String,
    val displayName: String,
    val password: String,
    val organizationName: String = "",
    val editionTier: EditionTier = EditionTier.BASIC,
)

@Serializable
enum class FactoryDeliverableTarget {
    ANDROID_APK,
    ANDROID_AAB,
    PWA,
    WEB_PANEL,
    ENTERPRISE_SUITE,
    DOCS_GUIDE,
}

@Serializable
data class FactoryOrderRequest(
    val customerEmail: String,
    val customerPassword: String,
    val brandName: String,
    val assistantName: String = "Nafas",
    val editionTier: EditionTier = EditionTier.BASIC,
    val requirementBrief: String,
    val primaryLanguage: String = "fa-IR",
    val visualThemeColorHex: String = "#B85D3B",
    val avatarStyleSummary: String = "Executive 3D Humanoid",
    val avatarAssetSource: String = "assets/avatars/test_reference_avatar.glb",
    val avatarSourceAuthorized: Boolean = true,
    val voiceProfileName: String = "Custom Tenant Voice",
    val specialistFocusTags: List<String> = listOf("customer_support"),
    val deliverables: List<FactoryDeliverableTarget> = listOf(FactoryDeliverableTarget.ANDROID_APK, FactoryDeliverableTarget.DOCS_GUIDE),
    val founderConfirmed: Boolean = false,
)

@Serializable
data class FactoryTenantProfile(
    val tenantId: String,
    val ownerUserId: String,
    val brandName: String,
    val assistantName: String,
    val editionTier: EditionTier,
    val maxContentRating: ContentRating,
    val visualThemeColorHex: String,
    val avatarAssetSource: String,
    val avatarStyleSummary: String,
    val voiceProfileName: String,
    val primaryLanguage: String,
    val memoryNamespace: String,
    val knowledgeTags: List<String>,
    val allowedCapabilities: List<CapabilityType>,
    val canModifyAfrinaCore: Boolean = false,
    val canCreateEcosystemAi: Boolean = false,
    val canSelfUpgrade: Boolean = false,
    val canDevelopClientProjects: Boolean = false,
    val createdAtEpochMs: Long,
)

@Serializable
data class FactoryDeliverableStatus(
    val target: FactoryDeliverableTarget,
    val readiness: String, // MANIFEST_GENERATED_REQUIRES_CI_BUILD, PACKAGE_SPEC_READY, DOCS_READY
    val artifactPath: String,
    val verificationNote: String,
)

@Serializable
data class FactoryTestVerificationItem(
    val checkName: String,
    val passed: Boolean,
    val detail: String,
)

@Serializable
data class FactoryOrderResponse(
    val orderId: String,
    val managedBy: String = "NAFAS_FACTORY_MANAGER",
    val status: String,
    val requirementAnalysisSummary: String,
    val tenantProfile: FactoryTenantProfile,
    val provisionedApp: CreateApplicationResponse,
    val deliverables: List<FactoryDeliverableStatus>,
    val verifications: List<FactoryTestVerificationItem>,
    val createdAtEpochMs: Long,
)

@Serializable
data class CreateClientProjectRequest(
    val projectName: String,
    val projectKind: String, // WEBSITE, ECOMMERCE_STORE, MOBILE_APP, CUSTOM_TOOL
    val repositorySlug: String,
    val employerApproved: Boolean = false,
)

@Serializable
data class ClientProjectSummary(
    val projectId: String,
    val tenantId: String,
    val ownerUserId: String,
    val projectName: String,
    val projectKind: String,
    val repositorySlug: String,
    val activeRevisionId: String? = null,
    val createdAtEpochMs: Long,
)

@Serializable
data class ClientCodeChangeRequest(
    val targetFilePath: String,
    val changeType: String, // FEATURE_CODE, BUG_FIX, ERROR_LOG_DIAGNOSIS, STORE_SETUP, CUSTOM_TOOL
    val summary: String,
    val contentSnapshot: String,
    val employerApproved: Boolean = false,
)

@Serializable
data class ClientCodeRevision(
    val revisionId: String,
    val projectId: String,
    val tenantId: String,
    val versionNumber: Int,
    val targetFilePath: String,
    val changeType: String,
    val summary: String,
    val contentSha256: String,
    val rolledBackFromRevisionId: String? = null,
    val active: Boolean,
    val createdByUserId: String,
    val createdAtEpochMs: Long,
)

@Serializable
data class FounderCoreChangeRequest(
    val targetModulePath: String,
    val changeSummary: String,
    val patchNotes: String,
    val founderConfirmed: Boolean = false,
)

@Serializable
data class FounderCoreRevision(
    val revisionId: String,
    val versionNumber: Int,
    val targetModulePath: String,
    val changeSummary: String,
    val contentSha256: String,
    val active: Boolean,
    val rolledBackFromRevisionId: String? = null,
    val authorUserId: String,
    val createdAtEpochMs: Long,
)

@Serializable
data class EditionPolicyEvaluationRequest(
    val action: FactoryGovernanceAction,
    val requestedContentRating: ContentRating = ContentRating.RATING_12_PLUS,
    val targetTenantId: String? = null,
    val targetProjectPath: String? = null,
    val employerApproved: Boolean = false,
    val founderConfirmed: Boolean = false,
)

@Serializable
data class EditionPolicyEvaluationResponse(
    val allowed: Boolean,
    val tier: EditionTier,
    val action: FactoryGovernanceAction,
    val requestedContentRating: ContentRating,
    val maxAllowedContentRating: ContentRating,
    val ruleCode: String,
    val reason: String,
)

@Serializable
data class ExternalApiEndpointSpec(
    val method: String,
    val path: String,
    val capability: String,
    val description: String,
)

@Serializable
data class ExternalIntegrationCatalogResponse(
    val appId: String,
    val tenantId: String,
    val editionTier: EditionTier,
    val authHeaders: List<String>,
    val allowedCapabilities: List<CapabilityType>,
    val endpoints: List<ExternalApiEndpointSpec>,
    val exampleCurl: String,
)
