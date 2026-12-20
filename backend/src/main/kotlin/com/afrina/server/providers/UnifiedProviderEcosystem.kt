package com.afrina.server.providers

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
enum class ProviderKind {
    HUGGING_FACE_HUB,
    OPENROUTER,
    COMFYUI_SELF_HOSTED,
    DOMESTIC_IRAN_API,
    INTERNATIONAL_FREE_TIER,
    GEMINI_FREE_TIER,
}

@Serializable
enum class ProviderModality {
    TEXT,
    IMAGE,
    VIDEO,
    AUDIO,
}

@Serializable
enum class PricingClassification {
    GENUINELY_FREE_TIER,
    SELF_HOSTED_ZERO_API_COST,
    QUOTA_LIMITED_FREE,
    PAID_PER_USAGE,
    UNKNOWN_REQUIRES_VERIFICATION,
}

@Serializable
data class UnifiedModelDescriptor(
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val modalities: Set<ProviderModality>,
    val pricing: PricingClassification,
    val isOpenSource: Boolean = false,
    val inferenceFreeVerified: Boolean = false,
    val promptCostPer1kUsd: Double? = null,
    val completionCostPer1kUsd: Double? = null,
    val imageCostPerUnitUsd: Double? = null,
    val requiresHardwareGpu: Boolean = false,
    val warning: String? = null,
)

@Serializable
data class ProviderCapabilityMetadata(
    val providerId: String,
    val displayName: String,
    val kind: ProviderKind,
    val supportedModalities: Set<ProviderModality>,
    val supportsDynamicModelDiscovery: Boolean,
    val supportsUserOwnedApiKey: Boolean,
    val requiresSelfHostedHardware: Boolean,
    val configuredOnBackend: Boolean,
    val defaultPriorityRank: Int,
    val quotaRemaining: Int? = null,
    val pricingNote: String,
    val warnings: List<String> = emptyList(),
)

@Serializable
data class UnifiedProviderRequest(
    val modality: ProviderModality,
    val prompt: String,
    val preferredProviderId: String? = null,
    val preferredModelId: String? = null,
    val allowPaidFallback: Boolean = false,
    val explicitOwnerPaidApproval: Boolean = false,
    val maxEstimatedCostUsd: Double = 0.0,
    val userOwnedApiKey: String? = null, // Never persisted in plaintext or logged
    val selfHostedInfraAvailable: Boolean = false,
)

@Serializable
data class UnifiedProviderResponse(
    val ok: Boolean,
    val providerId: String?,
    val modelId: String?,
    val outputText: String? = null,
    val outputArtifactRef: String? = null,
    val pricingClassification: PricingClassification? = null,
    val estimatedCostUsd: Double = 0.0,
    val paidFallbackBlocked: Boolean = false,
    val attemptedProviders: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null,
    val latencyMs: Long = 0L,
)

@Serializable
data class ProviderUsageMetrics(
    val providerId: String,
    val successCount: Int,
    val failureCount: Int,
    val totalLatencyMs: Long,
    val averageLatencyMs: Long,
    val totalEstimatedCostUsd: Double,
    val lastFailureMessage: String? = null,
)

/**
 * Shared adapter contract so every AI provider (Hugging Face, OpenRouter, ComfyUI,
 * domestic Iranian services, Gemini, etc.) plugs into ONE unified ecosystem.
 */
interface UnifiedAiProviderAdapter {
    val providerId: String
    val kind: ProviderKind
    fun metadata(): ProviderCapabilityMetadata
    fun discoverModels(apiKeyOverride: String? = null): Result<List<UnifiedModelDescriptor>>
    fun execute(request: UnifiedProviderRequest): UnifiedProviderResponse
}

/**
 * 1. Hugging Face Hub adapter — dynamic model discovery + metadata.
 * IMPORTANT: Never conflates open-source model availability with free inference availability.
 */
class HuggingFaceHubAdapter(
    private val backendApiToken: String? = System.getenv("AFRINA_HF_TOKEN")?.takeIf { it.isNotBlank() },
    private val httpClient: OkHttpClient = defaultHttpClient(),
) : UnifiedAiProviderAdapter {
    override val providerId: String = "huggingface-hub"
    override val kind: ProviderKind = ProviderKind.HUGGING_FACE_HUB
    private val json = Json { ignoreUnknownKeys = true }

    override fun metadata() = ProviderCapabilityMetadata(
        providerId = providerId,
        displayName = "Hugging Face Hub",
        kind = kind,
        supportedModalities = setOf(ProviderModality.TEXT, ProviderModality.IMAGE, ProviderModality.AUDIO),
        supportsDynamicModelDiscovery = true,
        supportsUserOwnedApiKey = true,
        requiresSelfHostedHardware = false,
        configuredOnBackend = !backendApiToken.isNullOrBlank(),
        defaultPriorityRank = 20,
        pricingNote = "Model discovery is free; inference endpoints depend on quota/credits and are NOT assumed free.",
        warnings = listOf("Hugging Face model availability must not be confused with free inference availability."),
    )

    override fun discoverModels(apiKeyOverride: String?): Result<List<UnifiedModelDescriptor>> = runCatching {
        val reqBuilder = Request.Builder()
            .url("https://huggingface.co/api/models?sort=downloads&direction=-1&limit=10")
            .get()
        val key = apiKeyOverride?.takeIf { it.isNotBlank() } ?: backendApiToken
        if (!key.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $key")
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Hugging Face API HTTP ${resp.code}")
            val arr = json.parseToJsonElement(raw).jsonArray
            arr.mapNotNull { el ->
                val id = el.jsonObject["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val pipelineTag = el.jsonObject["pipeline_tag"]?.jsonPrimitive?.content.orEmpty()
                val modality = when {
                    "image" in pipelineTag -> ProviderModality.IMAGE
                    "audio" in pipelineTag || "speech" in pipelineTag -> ProviderModality.AUDIO
                    else -> ProviderModality.TEXT
                }
                UnifiedModelDescriptor(
                    providerId = providerId,
                    modelId = id,
                    displayName = id,
                    modalities = setOf(modality),
                    pricing = PricingClassification.UNKNOWN_REQUIRES_VERIFICATION,
                    isOpenSource = true,
                    inferenceFreeVerified = false,
                    warning = "Open-source listing does not guarantee free inference API access.",
                )
            }
        }
    }

    override fun execute(request: UnifiedProviderRequest): UnifiedProviderResponse {
        val key = request.userOwnedApiKey?.takeIf { it.isNotBlank() } ?: backendApiToken
        if (key.isNullOrBlank()) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = request.preferredModelId,
                warnings = listOf("Hugging Face inference token missing; model discovery does not imply free inference."),
                errorMessage = "AFRINA_HF_TOKEN or user-owned Hugging Face key required.",
            )
        }
        return UnifiedProviderResponse(
            ok = false,
            providerId = providerId,
            modelId = request.preferredModelId,
            pricingClassification = PricingClassification.UNKNOWN_REQUIRES_VERIFICATION,
            paidFallbackBlocked = !request.explicitOwnerPaidApproval,
            warnings = listOf("Verify inference endpoint pricing/credits before executing Hugging Face hosted inference."),
            errorMessage = "Hosted inference pricing unverified; refusing silent billable call.",
        )
    }
}

/**
 * 2. OpenRouter adapter — dynamic model discovery & real pricing checks.
 * CRITICAL RULE: Free text-model allowance (`:free` / prompt==0 & completion==0) must NEVER
 * be treated as free image-generation access.
 */
class OpenRouterAdapter(
    private val backendApiKey: String? = System.getenv("AFRINA_OPENROUTER_API_KEY")?.takeIf { it.isNotBlank() },
    private val httpClient: OkHttpClient = defaultHttpClient(),
) : UnifiedAiProviderAdapter {
    override val providerId: String = "openrouter"
    override val kind: ProviderKind = ProviderKind.OPENROUTER
    private val json = Json { ignoreUnknownKeys = true }

    override fun metadata() = ProviderCapabilityMetadata(
        providerId = providerId,
        displayName = "OpenRouter",
        kind = kind,
        supportedModalities = setOf(ProviderModality.TEXT, ProviderModality.IMAGE),
        supportsDynamicModelDiscovery = true,
        supportsUserOwnedApiKey = true,
        requiresSelfHostedHardware = false,
        configuredOnBackend = !backendApiKey.isNullOrBlank(),
        defaultPriorityRank = 10,
        pricingNote = "Tracks live prompt/completion/image prices; paid fallback disabled unless explicitly authorized.",
        warnings = listOf("OpenRouter free text-model allowance does NOT grant free image-generation access."),
    )

    override fun discoverModels(apiKeyOverride: String?): Result<List<UnifiedModelDescriptor>> = runCatching {
        val reqBuilder = Request.Builder().url("https://openrouter.ai/api/v1/models").get()
        val key = apiKeyOverride?.takeIf { it.isNotBlank() } ?: backendApiKey
        if (!key.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $key")
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("OpenRouter API HTTP ${resp.code}")
            val data = json.parseToJsonElement(raw).jsonObject["data"]?.jsonArray ?: return@runCatching emptyList()
            data.mapNotNull { item ->
                val obj = item.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val pricing = obj["pricing"]?.jsonObject
                val promptPrice = pricing?.get("prompt")?.jsonPrimitive?.content?.toDoubleOrNull()
                val completionPrice = pricing?.get("completion")?.jsonPrimitive?.content?.toDoubleOrNull()
                val imagePrice = pricing?.get("image")?.jsonPrimitive?.content?.toDoubleOrNull()
                val isImageModel = id.contains("image", ignoreCase = true) || id.contains("flux", ignoreCase = true) || (imagePrice ?: 0.0) > 0.0
                val isFreeText = !isImageModel && promptPrice == 0.0 && completionPrice == 0.0
                val classification = when {
                    isImageModel && (imagePrice == null || imagePrice > 0.0) -> PricingClassification.PAID_PER_USAGE
                    isFreeText -> PricingClassification.GENUINELY_FREE_TIER
                    promptPrice != null && completionPrice != null -> PricingClassification.PAID_PER_USAGE
                    else -> PricingClassification.UNKNOWN_REQUIRES_VERIFICATION
                }
                UnifiedModelDescriptor(
                    providerId = providerId,
                    modelId = id,
                    displayName = obj["name"]?.jsonPrimitive?.content ?: id,
                    modalities = if (isImageModel) setOf(ProviderModality.IMAGE) else setOf(ProviderModality.TEXT),
                    pricing = classification,
                    inferenceFreeVerified = isFreeText,
                    promptCostPer1kUsd = promptPrice?.let { it * 1000.0 },
                    completionCostPer1kUsd = completionPrice?.let { it * 1000.0 },
                    imageCostPerUnitUsd = imagePrice,
                    warning = if (isImageModel) "Verify actual image-generation pricing; free text allowance does not apply." else null,
                )
            }
        }
    }

    override fun execute(request: UnifiedProviderRequest): UnifiedProviderResponse {
        val key = request.userOwnedApiKey?.takeIf { it.isNotBlank() } ?: backendApiKey
        if (request.modality == ProviderModality.IMAGE && !request.explicitOwnerPaidApproval) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = request.preferredModelId,
                pricingClassification = PricingClassification.PAID_PER_USAGE,
                paidFallbackBlocked = true,
                warnings = listOf("OpenRouter free text-model allowance does NOT cover image generation. Verify image pricing and approve explicitly."),
                errorMessage = "Image generation on OpenRouter blocked without verified free price or explicit owner approval.",
            )
        }
        if (key.isNullOrBlank()) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = request.preferredModelId,
                errorMessage = "AFRINA_OPENROUTER_API_KEY or user-owned OpenRouter key required.",
            )
        }
        val modelId = request.preferredModelId?.takeIf { it.isNotBlank() } ?: "openrouter/auto:free"
        val isExplicitFree = modelId.endsWith(":free")
        if (!isExplicitFree && !request.explicitOwnerPaidApproval) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = modelId,
                pricingClassification = PricingClassification.PAID_PER_USAGE,
                paidFallbackBlocked = true,
                errorMessage = "Non-free OpenRouter model blocked without explicit owner approval.",
            )
        }
        val escaped = request.prompt.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        val body = """{"model":"$modelId","messages":[{"role":"user","content":"$escaped"}]}"""
        val req = Request.Builder()
            .url("https://openrouter.ai/api/v1/chat/completions")
            .header("Authorization", "Bearer $key")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("OpenRouter HTTP ${resp.code}")
                val content = json.parseToJsonElement(raw).jsonObject["choices"]
                    ?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")
                    ?.jsonPrimitive?.content.orEmpty()
                UnifiedProviderResponse(
                    ok = true,
                    providerId = providerId,
                    modelId = modelId,
                    outputText = content,
                    pricingClassification = if (isExplicitFree) PricingClassification.GENUINELY_FREE_TIER else PricingClassification.PAID_PER_USAGE,
                    estimatedCostUsd = 0.0,
                )
            }
        }.getOrElse { err ->
            UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = modelId,
                errorMessage = err.message ?: "OpenRouter call failed",
            )
        }
    }
}

/**
 * 3. ComfyUI self-hosted visual workflow adapter.
 * Preferred when local/private GPU hardware is available ($0.00 external API fee).
 */
class ComfyUiAdapter(
    private val baseUrl: String? = System.getenv("AFRINA_COMFYUI_URL")?.takeIf { it.isNotBlank() },
    private val httpClient: OkHttpClient = defaultHttpClient(),
) : UnifiedAiProviderAdapter {
    override val providerId: String = "comfyui-self-hosted"
    override val kind: ProviderKind = ProviderKind.COMFYUI_SELF_HOSTED

    override fun metadata() = ProviderCapabilityMetadata(
        providerId = providerId,
        displayName = "ComfyUI (Self-Hosted Workflow Engine)",
        kind = kind,
        supportedModalities = setOf(ProviderModality.IMAGE, ProviderModality.VIDEO),
        supportsDynamicModelDiscovery = false,
        supportsUserOwnedApiKey = false,
        requiresSelfHostedHardware = true,
        configuredOnBackend = !baseUrl.isNullOrBlank(),
        defaultPriorityRank = 5,
        pricingNote = "$0.00 external API fee when self-hosted hardware is available; uses local compute.",
        warnings = if (baseUrl.isNullOrBlank()) listOf("AFRINA_COMFYUI_URL not configured; requires self-hosted ComfyUI worker.") else emptyList(),
    )

    override fun discoverModels(apiKeyOverride: String?): Result<List<UnifiedModelDescriptor>> =
        if (baseUrl.isNullOrBlank()) {
            Result.failure(IllegalStateException("ComfyUI endpoint not configured."))
        } else {
            Result.success(
                listOf(
                    UnifiedModelDescriptor(
                        providerId = providerId,
                        modelId = "comfyui-default-workflow",
                        displayName = "ComfyUI Local Pipeline",
                        modalities = setOf(ProviderModality.IMAGE, ProviderModality.VIDEO),
                        pricing = PricingClassification.SELF_HOSTED_ZERO_API_COST,
                        isOpenSource = true,
                        inferenceFreeVerified = true,
                        requiresHardwareGpu = true,
                    )
                )
            )
        }

    override fun execute(request: UnifiedProviderRequest): UnifiedProviderResponse {
        val url = baseUrl?.trimEnd('/')
        if (url.isNullOrBlank() || !request.selfHostedInfraAvailable) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = "comfyui-default-workflow",
                pricingClassification = PricingClassification.SELF_HOSTED_ZERO_API_COST,
                errorMessage = "ComfyUI self-hosted worker not configured or hardware unavailable.",
            )
        }
        val escaped = request.prompt.replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = """{"prompt":{"text":"$escaped"}}"""
        val req = Request.Builder()
            .url("$url/prompt")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("ComfyUI HTTP ${resp.code}")
                UnifiedProviderResponse(
                    ok = true,
                    providerId = providerId,
                    modelId = request.preferredModelId ?: "comfyui-default-workflow",
                    outputArtifactRef = resp.body?.string()?.take(200),
                    pricingClassification = PricingClassification.SELF_HOSTED_ZERO_API_COST,
                    estimatedCostUsd = 0.0,
                )
            }
        }.getOrElse { err ->
            UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = request.preferredModelId,
                errorMessage = err.message ?: "ComfyUI workflow submission failed",
            )
        }
    }
}

/**
 * 4. Pluggable Domestic Iranian AI provider adapter (OpenAI-compatible endpoint configured by owner).
 * Never hardcodes fake endpoints or unverified free-quota promises.
 */
class DomesticIranAiAdapter(
    private val displayNameLabel: String = "Domestic Iranian AI Provider",
    private val baseUrl: String? = System.getenv("AFRINA_DOMESTIC_AI_URL")?.takeIf { it.isNotBlank() },
    private val apiKey: String? = System.getenv("AFRINA_DOMESTIC_AI_KEY")?.takeIf { it.isNotBlank() },
    private val declaredFreeQuota: Boolean = false,
) : UnifiedAiProviderAdapter {
    override val providerId: String = "domestic-ir-ai"
    override val kind: ProviderKind = ProviderKind.DOMESTIC_IRAN_API

    override fun metadata() = ProviderCapabilityMetadata(
        providerId = providerId,
        displayName = displayNameLabel,
        kind = kind,
        supportedModalities = setOf(ProviderModality.TEXT),
        supportsDynamicModelDiscovery = false,
        supportsUserOwnedApiKey = true,
        requiresSelfHostedHardware = false,
        configuredOnBackend = !baseUrl.isNullOrBlank(),
        defaultPriorityRank = 15,
        pricingNote = if (declaredFreeQuota) "Owner-verified free/quota-based domestic offering." else "Pricing/quota must be verified before enabling.",
        warnings = if (baseUrl.isNullOrBlank()) listOf("Configure AFRINA_DOMESTIC_AI_URL and AFRINA_DOMESTIC_AI_KEY to enable.") else emptyList(),
    )

    override fun discoverModels(apiKeyOverride: String?): Result<List<UnifiedModelDescriptor>> =
        if (baseUrl.isNullOrBlank()) {
            Result.failure(IllegalStateException("Domestic Iranian AI endpoint not configured."))
        } else {
            Result.success(
                listOf(
                    UnifiedModelDescriptor(
                        providerId = providerId,
                        modelId = "domestic-default",
                        displayName = displayNameLabel,
                        modalities = setOf(ProviderModality.TEXT),
                        pricing = if (declaredFreeQuota) PricingClassification.QUOTA_LIMITED_FREE else PricingClassification.UNKNOWN_REQUIRES_VERIFICATION,
                        inferenceFreeVerified = declaredFreeQuota,
                    )
                )
            )
        }

    override fun execute(request: UnifiedProviderRequest): UnifiedProviderResponse {
        val key = request.userOwnedApiKey?.takeIf { it.isNotBlank() } ?: apiKey
        if (baseUrl.isNullOrBlank() || key.isNullOrBlank()) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = request.preferredModelId,
                errorMessage = "Domestic Iranian AI endpoint/key not configured on backend.",
            )
        }
        if (!declaredFreeQuota && !request.explicitOwnerPaidApproval) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = providerId,
                modelId = request.preferredModelId,
                pricingClassification = PricingClassification.UNKNOWN_REQUIRES_VERIFICATION,
                paidFallbackBlocked = true,
                errorMessage = "Domestic provider quota/pricing unverified; owner approval required.",
            )
        }
        return UnifiedProviderResponse(
            ok = false,
            providerId = providerId,
            modelId = request.preferredModelId,
            errorMessage = "Live domestic provider HTTP call requires verified endpoint schema configuration.",
        )
    }
}

/**
 * Unified Free-First Multi-Provider Router & Registry.
 * Single shared provider ecosystem for AFRINA (no separate integrations per module).
 */
class UnifiedMultiProviderEcosystem(
    private val adapters: List<UnifiedAiProviderAdapter> = listOf(
        ComfyUiAdapter(),
        OpenRouterAdapter(),
        DomesticIranAiAdapter(),
        HuggingFaceHubAdapter(),
    ),
) {
    private val quotaUsage = ConcurrentHashMap<String, Int>()
    private val failureCounts = ConcurrentHashMap<String, Int>()
    private val latencyTotalsMs = ConcurrentHashMap<String, Long>()
    private val costTotalsUsd = ConcurrentHashMap<String, Double>()
    private val lastFailures = ConcurrentHashMap<String, String>()

    fun listProviderMetadata(): List<ProviderCapabilityMetadata> =
        adapters.sortedBy { it.metadata().defaultPriorityRank }.map { it.metadata() }

    fun discoverAllModels(userApiKeys: Map<String, String> = emptyMap()): Map<String, Result<List<UnifiedModelDescriptor>>> =
        adapters.associate { adapter ->
            adapter.providerId to adapter.discoverModels(userApiKeys[adapter.providerId])
        }

    fun usageCounters(): Map<String, Int> = quotaUsage.toMap()

    fun usageMetrics(): List<ProviderUsageMetrics> = adapters.map { adapter ->
        val id = adapter.providerId
        val okCount = quotaUsage[id] ?: 0
        val failCount = failureCounts[id] ?: 0
        val totalCalls = (okCount + failCount).coerceAtLeast(1)
        val totalLat = latencyTotalsMs[id] ?: 0L
        ProviderUsageMetrics(
            providerId = id,
            successCount = okCount,
            failureCount = failCount,
            totalLatencyMs = totalLat,
            averageLatencyMs = if (okCount + failCount == 0) 0L else totalLat / totalCalls,
            totalEstimatedCostUsd = costTotalsUsd[id] ?: 0.0,
            lastFailureMessage = lastFailures[id],
        )
    }

    fun routeAndExecute(request: UnifiedProviderRequest): UnifiedProviderResponse {
        val eligible = adapters
            .filter { request.modality in it.metadata().supportedModalities }
            .sortedWith(
                compareBy<UnifiedAiProviderAdapter>(
                    { if (it.providerId == request.preferredProviderId) 0 else 1 },
                    { if (request.selfHostedInfraAvailable && it.metadata().requiresSelfHostedHardware) 0 else 1 },
                    { it.metadata().defaultPriorityRank },
                )
            )

        val attempted = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var paidBlocked = false
        var overallLatencyMs = 0L

        for (adapter in eligible) {
            val meta = adapter.metadata()
            // Skip self-hosted engines when infra isn't marked viable
            if (meta.requiresSelfHostedHardware && !request.selfHostedInfraAvailable) {
                continue
            }
            attempted += adapter.providerId
            val startedMs = System.currentTimeMillis()
            val resp = adapter.execute(request)
            val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(0L)
            overallLatencyMs += elapsedMs
            latencyTotalsMs.merge(adapter.providerId, elapsedMs, Long::plus)
            warnings += resp.warnings
            if (resp.paidFallbackBlocked) paidBlocked = true
            if (resp.ok) {
                quotaUsage.merge(adapter.providerId, 1, Int::plus)
                costTotalsUsd.merge(adapter.providerId, resp.estimatedCostUsd, Double::plus)
                return resp.copy(
                    attemptedProviders = attempted,
                    warnings = warnings.distinct(),
                    latencyMs = elapsedMs,
                )
            } else {
                failureCounts.merge(adapter.providerId, 1, Int::plus)
                resp.errorMessage?.let { lastFailures[adapter.providerId] = it.take(200) }
            }
        }

        // Paid fallback disabled by default
        if (!request.allowPaidFallback || !request.explicitOwnerPaidApproval) {
            return UnifiedProviderResponse(
                ok = false,
                providerId = null,
                modelId = request.preferredModelId,
                paidFallbackBlocked = paidBlocked || !request.allowPaidFallback,
                attemptedProviders = attempted,
                warnings = (warnings + "Paid fallback disabled by default under Owner-First Free-First policy.").distinct(),
                errorMessage = "No eligible free or self-hosted provider succeeded; paid fallback blocked without explicit owner authorization.",
                latencyMs = overallLatencyMs,
            )
        }

        return UnifiedProviderResponse(
            ok = false,
            providerId = null,
            modelId = request.preferredModelId,
            attemptedProviders = attempted,
            warnings = warnings.distinct(),
            errorMessage = "No provider succeeded for modality ${request.modality}.",
            latencyMs = overallLatencyMs,
        )
    }
}

private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .build()
