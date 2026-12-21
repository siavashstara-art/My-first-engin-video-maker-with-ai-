package com.afrina.server.platform

import com.afrina.server.config.ServerConfig
import com.afrina.server.errors.AuthorizationException
import com.afrina.server.errors.CapabilityUnavailableException
import com.afrina.server.errors.ValidationException
import com.afrina.server.governance.EditionGovernancePolicy
import com.afrina.server.models.CapabilityType
import com.afrina.server.models.ContentRating
import com.afrina.server.models.CostPricingStatus
import com.afrina.server.models.CreateAudioAiRequest
import com.afrina.server.models.CreateContentAiRequest
import com.afrina.server.models.CreateImageGenerationRequest
import com.afrina.server.models.CreateTextReasoningRequest
import com.afrina.server.models.CreateVideoGenerationRequest
import com.afrina.server.models.DataClassification
import com.afrina.server.models.GenerationJobResponse
import com.afrina.server.models.JobStatus
import com.afrina.server.models.Role
import com.afrina.server.models.ServerErrorCode
import com.afrina.server.models.SubmitAsyncJobRequest
import com.afrina.server.models.UsageRecordResponse
import com.afrina.server.security.TokenCrypto
import com.afrina.server.store.GatewayBackendStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
private data class SignedDownloadClaims(
    val jobId: String,
    val tenantId: String,
    val fileRelativePath: String,
    val expEpochSec: Long,
)

/**
 * Upstream AI transport abstraction so server unit tests can verify HTTP calls cleanly
 * while runtime dispatches exclusively to real configured upstream providers (Gemini / Video).
 * Never synthesizes fake AI completions when credentials are absent.
 */
interface UpstreamAiDispatcher {
    fun invokeGeminiText(apiKey: String, modelId: String, prompt: String): Result<String>
    fun invokeVideoProvider(endpointUrl: String, apiKey: String, prompt: String): Result<String>
}

class OkHttpUpstreamAiDispatcher : UpstreamAiDispatcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    override fun invokeGeminiText(apiKey: String, modelId: String, prompt: String): Result<String> = runCatching {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${modelId}:generateContent"
        val escapedPrompt = prompt.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        val payload = """{"contents":[{"parts":[{"text":"$escapedPrompt"}]}]}"""
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Upstream Gemini API HTTP ${resp.code}: ${body.take(200)}")
            }
            body
        }
    }

    override fun invokeVideoProvider(endpointUrl: String, apiKey: String, prompt: String): Result<String> = runCatching {
        val escaped = prompt.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        val payload = """{"prompt":"$escaped"}"""
        val req = Request.Builder()
            .url(endpointUrl)
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Upstream Video API HTTP ${resp.code}: ${body.take(200)}")
            }
            body
        }
    }
}

class JobAndAiExecutionService(
    private val config: ServerConfig,
    private val store: GatewayBackendStore,
    private val platform: DeveloperPlatformService,
    private val upstreamDispatcher: UpstreamAiDispatcher = OkHttpUpstreamAiDispatcher(),
    private val providerEcosystem: com.afrina.server.providers.UnifiedMultiProviderEcosystem? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jobsById = ConcurrentHashMap<String, GenerationJobResponse>()
    private val jobsByIdempotency = ConcurrentHashMap<String, String>()

    fun submitImageJob(caller: CallerIdentity, req: CreateImageGenerationRequest): GenerationJobResponse {
        if (req.prompt.isBlank()) throw ValidationException("Image prompt must not be blank.")
        enforceContentRatingAndPrivacy(
            caller = caller,
            requestedRating = req.requestedContentRating,
            classification = req.dataClassification,
            explicitSensitiveAuthorized = req.explicitSensitiveDataAuthorized,
        )
        val enrichedPrompt = buildString {
            append("[Mode:${req.transformationMode}] ")
            append(req.prompt.trim())
            if (!req.referenceImageBase64OrUrl.isNullOrBlank()) {
                append(" | ReferenceProvided=true")
            }
        }
        return executeManagedAiJob(
            caller = caller,
            capability = CapabilityType.IMAGE_GENERATION,
            modelId = req.modelId,
            dataClassification = req.dataClassification,
            requestedRating = req.requestedContentRating,
            explicitBudgetApprovalId = req.explicitBudgetApprovalId,
            idempotencyKey = req.idempotencyKey,
            prompt = enrichedPrompt,
            estimatedCostUsd = 0.0,
        )
    }

    fun submitVideoJob(caller: CallerIdentity, req: CreateVideoGenerationRequest): GenerationJobResponse {
        if (req.prompt.isBlank()) throw ValidationException("Video prompt must not be blank.")
        enforceContentRatingAndPrivacy(
            caller = caller,
            requestedRating = req.requestedContentRating,
            classification = req.dataClassification,
            explicitSensitiveAuthorized = req.explicitSensitiveDataAuthorized,
        )
        return executeManagedAiJob(
            caller = caller,
            capability = CapabilityType.CLOUD_GENERATIVE_VIDEO,
            modelId = req.modelId,
            dataClassification = req.dataClassification,
            requestedRating = req.requestedContentRating,
            explicitBudgetApprovalId = req.explicitBudgetApprovalId,
            idempotencyKey = req.idempotencyKey,
            prompt = req.prompt,
            estimatedCostUsd = null, // Cloud video requires explicit Founder cost approval
        )
    }

    fun createOwnerOrderVideoApproval(ownerCaller: CallerIdentity): String =
        platform.createSpendingApproval(
            caller = ownerCaller,
            req = com.afrina.server.models.CreateSpendingApprovalRequest(
                capability = CapabilityType.CLOUD_GENERATIVE_VIDEO,
                maxApprovedCostUsd = 2.0,
                allowUnknownCost = true,
                allowSensitiveData = false,
                targetUserId = ownerCaller.userId,
                targetAppId = ownerCaller.appId,
                ttlSeconds = 300L,
            ),
        ).approvalId

    fun submitTextReasoning(caller: CallerIdentity, req: CreateTextReasoningRequest): GenerationJobResponse {
        if (req.prompt.isBlank()) throw ValidationException("Prompt must not be blank.")
        enforceContentRatingAndPrivacy(
            caller = caller,
            requestedRating = req.requestedContentRating,
            classification = req.dataClassification,
            explicitSensitiveAuthorized = req.explicitSensitiveDataAuthorized,
        )
        return executeManagedAiJob(
            caller = caller,
            capability = CapabilityType.TEXT_REASONING,
            modelId = req.modelId,
            dataClassification = req.dataClassification,
            requestedRating = req.requestedContentRating,
            explicitBudgetApprovalId = req.explicitBudgetApprovalId,
            idempotencyKey = null,
            prompt = "[Persona:${req.personaMode}] ${req.prompt}",
            estimatedCostUsd = 0.0,
        )
    }

    fun submitAudioJob(caller: CallerIdentity, req: CreateAudioAiRequest): GenerationJobResponse {
        if (req.textOrAudioRef.isBlank()) throw ValidationException("textOrAudioRef must not be blank.")
        enforceContentRatingAndPrivacy(
            caller = caller,
            requestedRating = req.requestedContentRating,
            classification = req.dataClassification,
            explicitSensitiveAuthorized = req.explicitSensitiveDataAuthorized,
        )
        return executeManagedAiJob(
            caller = caller,
            capability = CapabilityType.AUDIO_TTS_STT,
            modelId = "afrina-voice-${req.mode.lowercase()}",
            dataClassification = req.dataClassification,
            requestedRating = req.requestedContentRating,
            explicitBudgetApprovalId = req.explicitBudgetApprovalId,
            idempotencyKey = null,
            prompt = req.textOrAudioRef,
            estimatedCostUsd = 0.0,
        )
    }

    fun submitContentJob(caller: CallerIdentity, req: CreateContentAiRequest): GenerationJobResponse {
        if (req.topic.isBlank()) throw ValidationException("Content topic must not be blank.")
        enforceContentRatingAndPrivacy(
            caller = caller,
            requestedRating = req.requestedContentRating,
            classification = req.dataClassification,
            explicitSensitiveAuthorized = req.explicitSensitiveDataAuthorized,
        )
        return executeManagedAiJob(
            caller = caller,
            capability = CapabilityType.CONTENT_GENERATION,
            modelId = "gemini-2.5-flash",
            dataClassification = req.dataClassification,
            requestedRating = req.requestedContentRating,
            explicitBudgetApprovalId = req.explicitBudgetApprovalId,
            idempotencyKey = null,
            prompt = "Create ${req.platform} (${req.language}) content in ${req.tone} tone about: ${req.topic}",
            estimatedCostUsd = 0.0,
        )
    }

    fun submitGenericAsyncJob(caller: CallerIdentity, req: SubmitAsyncJobRequest): GenerationJobResponse {
        if (req.payloadJson.isBlank()) throw ValidationException("payloadJson must not be blank.")
        enforceContentRatingAndPrivacy(
            caller = caller,
            requestedRating = req.requestedContentRating,
            classification = req.dataClassification,
            explicitSensitiveAuthorized = req.explicitSensitiveDataAuthorized,
        )
        val estimatedCost = if (req.capability == CapabilityType.CLOUD_GENERATIVE_VIDEO) null else 0.0
        return executeManagedAiJob(
            caller = caller,
            capability = req.capability,
            modelId = req.modelId,
            dataClassification = req.dataClassification,
            requestedRating = req.requestedContentRating,
            explicitBudgetApprovalId = req.explicitBudgetApprovalId,
            idempotencyKey = req.idempotencyKey,
            prompt = req.payloadJson,
            estimatedCostUsd = estimatedCost,
        )
    }

    private fun executeManagedAiJob(
        caller: CallerIdentity,
        capability: CapabilityType,
        modelId: String,
        dataClassification: DataClassification,
        requestedRating: ContentRating,
        explicitBudgetApprovalId: String?,
        idempotencyKey: String?,
        prompt: String,
        estimatedCostUsd: Double?,
    ): GenerationJobResponse {
        if (!idempotencyKey.isNullOrBlank()) {
            val idemKey = "${caller.tenantId}:${caller.appId}:$idempotencyKey"
            jobsByIdempotency[idemKey]?.let { existingId ->
                jobsById[existingId]?.let { return it }
            }
        }

        if (caller.authMethod == "TELEGRAM_WEBHOOK" && caller.appId == "telegram-gateway" && store.getApplication(caller.appId) == null) {
            store.putApplication(
                com.afrina.server.models.ApplicationSummary(
                    appId = "telegram-gateway",
                    name = "AFRINA Telegram Bot Gateway",
                    ownerUserId = caller.userId,
                    tenantId = "founder-primary",
                    editionTier = com.afrina.server.models.EditionTier.FOUNDER_MASTER,
                    maxContentRating = ContentRating.RATING_18_PLUS,
                    status = com.afrina.server.models.ApplicationStatus.ACTIVE,
                    allowedCapabilities = CapabilityType.entries.toList(),
                    rateLimitPerMinute = config.appRateLimitPerMinute,
                    dailyQuota = 50_000,
                    monthlyQuota = 1_000_000,
                    callerUserId = caller.userId,
                    callerRole = caller.role,
                    createdAtEpochMs = store.nowMs(),
                )
            )
        }

        platform.consumeQuotaAndAuthorizeApp(caller, capability)

        val jobId = "job-${UUID.randomUUID().toString().take(10)}"
        val approval = platform.verifyAndConsumeSpendingApproval(
            approvalId = explicitBudgetApprovalId,
            caller = caller,
            capability = capability,
            estimatedCostUsd = estimatedCostUsd,
            isSensitiveData = dataClassification.isSensitiveOwnerData,
            jobId = jobId,
        )

        val now = store.nowMs()
        val providerId = when (capability) {
            CapabilityType.CLOUD_GENERATIVE_VIDEO -> "vertex-veo-proxy"
            CapabilityType.IMAGE_GENERATION,
            CapabilityType.TEXT_REASONING,
            CapabilityType.CONTENT_GENERATION -> "gemini-server-proxy"
            CapabilityType.AUDIO_TTS_STT -> "afrina-audio-engine"
            CapabilityType.CLIENT_DEV_SANDBOX -> "afrina-client-sandbox"
        }

        // Dispatch strictly to configured upstream providers; fail honestly when credentials are missing.
        val dispatchResult: Result<String> = when (capability) {
            CapabilityType.CLOUD_GENERATIVE_VIDEO -> {
                val url = config.videoProviderUrl
                val key = config.videoProviderKey
                if (url.isNullOrBlank() || key.isNullOrBlank()) {
                    recordFailedJobAndThrowUnavailable(
                        jobId = jobId,
                        caller = caller,
                        capability = capability,
                        providerId = providerId,
                        modelId = modelId,
                        dataClassification = dataClassification,
                        requestedRating = requestedRating,
                        approvalId = approval?.approvalId,
                        idempotencyKey = idempotencyKey,
                        estimatedCostUsd = estimatedCostUsd,
                        now = now,
                        reason = "Cloud video provider credentials (AFRINA_VIDEO_PROVIDER_URL / AFRINA_VIDEO_PROVIDER_KEY) are not configured on server.",
                    )
                } else {
                    upstreamDispatcher.invokeVideoProvider(url, key, prompt)
                }
            }
            CapabilityType.IMAGE_GENERATION,
            CapabilityType.TEXT_REASONING,
            CapabilityType.CONTENT_GENERATION,
            CapabilityType.AUDIO_TTS_STT -> {
                val key = config.geminiApiKey
                if (!key.isNullOrBlank()) {
                    upstreamDispatcher.invokeGeminiText(key, modelId, prompt)
                } else {
                    val modality = when (capability) {
                        CapabilityType.IMAGE_GENERATION -> com.afrina.server.providers.ProviderModality.IMAGE
                        CapabilityType.AUDIO_TTS_STT -> com.afrina.server.providers.ProviderModality.AUDIO
                        else -> com.afrina.server.providers.ProviderModality.TEXT
                    }
                    val ecoResp = providerEcosystem?.routeAndExecute(
                        com.afrina.server.providers.UnifiedProviderRequest(
                            modality = modality,
                            prompt = prompt,
                            preferredModelId = modelId,
                            allowPaidFallback = false,
                            explicitOwnerPaidApproval = false,
                            selfHostedInfraAvailable = false,
                        )
                    )
                    if (ecoResp != null && ecoResp.ok) {
                        Result.success("""{"provider":"${ecoResp.providerId}","model":"${ecoResp.modelId}","output":"${ecoResp.outputText ?: ecoResp.outputArtifactRef.orEmpty()}"}""")
                    } else {
                        recordFailedJobAndThrowUnavailable(
                            jobId = jobId,
                            caller = caller,
                            capability = capability,
                            providerId = providerId,
                            modelId = modelId,
                            dataClassification = dataClassification,
                            requestedRating = requestedRating,
                            approvalId = approval?.approvalId,
                            idempotencyKey = idempotencyKey,
                            estimatedCostUsd = estimatedCostUsd,
                            now = now,
                            reason = "Upstream AI provider secret (AFRINA_GEMINI_API_KEY) or self-hosted GPU endpoint is not configured on server.",
                        )
                    }
                }
            }
            CapabilityType.CLIENT_DEV_SANDBOX -> {
                Result.success("""{"sandbox":"READY","tenantId":"${caller.tenantId}"}""")
            }
        }

        val completedJob = if (dispatchResult.isSuccess) {
            val payloadBytes = dispatchResult.getOrThrow().toByteArray(Charsets.UTF_8)
            val artifactRelPath = writeArtifactConfined(jobId, caller.tenantId, payloadBytes)
            val sha256 = TokenCrypto.sha256Hex(String(payloadBytes, Charsets.UTF_8))
            val expiresAtEpochMs = now + (config.mediaExpirationSeconds * 1000L)
            val signedToken = issueSignedOutputToken(jobId, caller.tenantId, artifactRelPath, expiresAtEpochMs / 1000L)
            GenerationJobResponse(
                jobId = jobId,
                userId = caller.userId,
                tenantId = caller.tenantId,
                appId = caller.appId,
                capability = capability,
                providerId = providerId,
                providerOperationId = "op-${jobId.takeLast(6)}",
                modelId = modelId,
                status = JobStatus.COMPLETED,
                progressPercent = 100,
                stageMessage = "Completed via configured provider '$providerId'",
                idempotencyKey = idempotencyKey,
                dataClassification = dataClassification,
                requestedContentRating = requestedRating,
                retryCount = 0,
                maxRetries = 2,
                costStatus = if (estimatedCostUsd == null) CostPricingStatus.COST_UNKNOWN else CostPricingStatus.ACTUAL,
                estimatedCostUsd = estimatedCostUsd ?: 0.0,
                actualCostUsd = estimatedCostUsd ?: 0.0,
                approvalId = approval?.approvalId,
                outputDownloadPath = "/v1/jobs/$jobId/output",
                signedDownloadUrl = "/v1/jobs/$jobId/output?token=$signedToken",
                outputMimeType = "application/json",
                outputSizeBytes = payloadBytes.size.toLong(),
                outputSha256 = sha256,
                outputExpiresAtEpochMs = expiresAtEpochMs,
                errorCode = null,
                errorMessage = null,
                createdAtEpochMs = now,
                updatedAtEpochMs = store.nowMs(),
            )
        } else {
            val errMsg = dispatchResult.exceptionOrNull()?.message ?: "Upstream provider failed."
            GenerationJobResponse(
                jobId = jobId,
                userId = caller.userId,
                tenantId = caller.tenantId,
                appId = caller.appId,
                capability = capability,
                providerId = providerId,
                providerOperationId = null,
                modelId = modelId,
                status = JobStatus.FAILED,
                progressPercent = 0,
                stageMessage = "Provider dispatch failed",
                idempotencyKey = idempotencyKey,
                dataClassification = dataClassification,
                requestedContentRating = requestedRating,
                retryCount = 0,
                maxRetries = 2,
                costStatus = CostPricingStatus.ESTIMATED,
                estimatedCostUsd = estimatedCostUsd ?: 0.0,
                actualCostUsd = 0.0,
                approvalId = approval?.approvalId,
                outputDownloadPath = null,
                signedDownloadUrl = null,
                outputMimeType = null,
                outputSizeBytes = null,
                outputSha256 = null,
                outputExpiresAtEpochMs = null,
                errorCode = ServerErrorCode.PROVIDER_ERROR,
                errorMessage = errMsg,
                createdAtEpochMs = now,
                updatedAtEpochMs = store.nowMs(),
            )
        }

        jobsById[jobId] = completedJob
        if (!idempotencyKey.isNullOrBlank()) {
            jobsByIdempotency["${caller.tenantId}:${caller.appId}:$idempotencyKey"] = jobId
        }
        platform.recordUsage(
            UsageRecordResponse(
                recordId = "usg-${UUID.randomUUID().toString().take(8)}",
                jobId = jobId,
                tenantId = caller.tenantId,
                appId = caller.appId,
                capability = capability,
                providerId = providerId,
                modelId = modelId,
                units = 1.0,
                unitType = "request",
                costStatus = completedJob.costStatus,
                estimatedCostUsd = completedJob.estimatedCostUsd,
                actualCostUsd = completedJob.actualCostUsd,
                createdAtEpochMs = completedJob.updatedAtEpochMs,
            )
        )
        return completedJob
    }

    private fun recordFailedJobAndThrowUnavailable(
        jobId: String,
        caller: CallerIdentity,
        capability: CapabilityType,
        providerId: String,
        modelId: String,
        dataClassification: DataClassification,
        requestedRating: ContentRating,
        approvalId: String?,
        idempotencyKey: String?,
        estimatedCostUsd: Double?,
        now: Long,
        reason: String,
    ): Nothing {
        val failedJob = GenerationJobResponse(
            jobId = jobId,
            userId = caller.userId,
            tenantId = caller.tenantId,
            appId = caller.appId,
            capability = capability,
            providerId = providerId,
            providerOperationId = null,
            modelId = modelId,
            status = JobStatus.FAILED,
            progressPercent = 0,
            stageMessage = "Capability unavailable: missing upstream credentials",
            idempotencyKey = idempotencyKey,
            dataClassification = dataClassification,
            requestedContentRating = requestedRating,
            retryCount = 0,
            maxRetries = 0,
            costStatus = if (estimatedCostUsd == null) CostPricingStatus.COST_UNKNOWN else CostPricingStatus.ESTIMATED,
            estimatedCostUsd = estimatedCostUsd ?: 0.0,
            actualCostUsd = 0.0,
            approvalId = approvalId,
            outputDownloadPath = null,
            signedDownloadUrl = null,
            outputMimeType = null,
            outputSizeBytes = null,
            outputSha256 = null,
            outputExpiresAtEpochMs = null,
            errorCode = ServerErrorCode.CAPABILITY_UNAVAILABLE,
            errorMessage = reason,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        jobsById[jobId] = failedJob
        store.recordGatewayAudit(caller.userId, caller.role.name, "AI_CAPABILITY_UNAVAILABLE", capability.name, reason)
        throw CapabilityUnavailableException(reason)
    }

    fun getJob(caller: CallerIdentity, jobId: String): GenerationJobResponse {
        val job = jobsById[jobId] ?: throw ValidationException("Job '$jobId' not found.")
        if (!caller.founderVerified && job.tenantId != caller.tenantId && job.userId != caller.userId) {
            store.recordGatewayAudit(caller.userId, caller.role.name, "CROSS_TENANT_JOB_BLOCKED", jobId, "FORBIDDEN")
            throw AuthorizationException("Cross-tenant access denied for job '$jobId'.")
        }
        return job
    }

    fun listJobs(caller: CallerIdentity): List<GenerationJobResponse> =
        jobsById.values
            .filter { caller.founderVerified || it.tenantId == caller.tenantId || it.userId == caller.userId }
            .sortedByDescending { it.createdAtEpochMs }

    fun listAllJobsInternal(): List<GenerationJobResponse> = jobsById.values.toList()

    fun cancelJob(caller: CallerIdentity, jobId: String): GenerationJobResponse {
        val existing = getJob(caller, jobId)
        if (existing.status.isTerminal) return existing
        val cancelled = existing.copy(
            status = JobStatus.CANCELLED,
            stageMessage = "Cancelled by caller",
            updatedAtEpochMs = store.nowMs(),
        )
        jobsById[jobId] = cancelled
        return cancelled
    }

    fun downloadJobOutputBytes(jobId: String, token: String): Pair<String, ByteArray> {
        val payloadJson = TokenCrypto.verifyAndExtractPayload(token.trim(), store.signingSecret())
            ?: throw AuthorizationException("Invalid or tampered signed output token.")
        val claims = runCatching { json.decodeFromString<SignedDownloadClaims>(payloadJson) }.getOrNull()
            ?: throw AuthorizationException("Malformed download token claims.")
        if (claims.jobId != jobId) {
            throw AuthorizationException("Output token is bound to another job.")
        }
        if ((store.nowMs() / 1000L) >= claims.expEpochSec) {
            throw AuthorizationException("Signed output URL has expired.")
        }
        val baseDir = config.localStorageDir.canonicalFile
        val targetFile = File(baseDir, claims.fileRelativePath).canonicalFile
        if (!targetFile.path.startsWith(baseDir.path + File.separator)) {
            throw AuthorizationException("Path traversal violation on output retrieval.")
        }
        if (!targetFile.exists() || !targetFile.isFile) {
            throw ValidationException("Output artifact file no longer exists.")
        }
        return "application/json" to targetFile.readBytes()
    }

    private fun enforceContentRatingAndPrivacy(
        caller: CallerIdentity,
        requestedRating: ContentRating,
        classification: DataClassification,
        explicitSensitiveAuthorized: Boolean,
    ) {
        val ratingResult = EditionGovernancePolicy.evaluateContentRating(caller.editionTier, requestedRating)
        if (!ratingResult.allowed) {
            store.recordGatewayAudit(
                caller.userId,
                caller.role.name,
                "EDITION_CONTENT_RATING_BLOCKED",
                requestedRating.name,
                ratingResult.ruleCode,
            )
            throw AuthorizationException(ratingResult.reason)
        }
        if (classification.isSensitiveOwnerData && !explicitSensitiveAuthorized) {
            throw AuthorizationException(
                "Sensitive classification '${classification.name}' requires explicit authorization flag."
            )
        }
    }

    private fun writeArtifactConfined(jobId: String, tenantId: String, bytes: ByteArray): String {
        val safeTenant = tenantId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val relPath = "$safeTenant/$jobId.json"
        val baseDir = config.localStorageDir.canonicalFile
        val outFile = File(baseDir, relPath).canonicalFile
        if (!outFile.path.startsWith(baseDir.path + File.separator)) {
            throw AuthorizationException("Invalid storage output path.")
        }
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(bytes)
        return relPath
    }

    private fun issueSignedOutputToken(
        jobId: String,
        tenantId: String,
        relPath: String,
        expEpochSec: Long,
    ): String {
        val claims = SignedDownloadClaims(
            jobId = jobId,
            tenantId = tenantId,
            fileRelativePath = relPath,
            expEpochSec = expEpochSec,
        )
        return TokenCrypto.signJwtLikePayload(json.encodeToString(claims), store.signingSecret())
    }
}
