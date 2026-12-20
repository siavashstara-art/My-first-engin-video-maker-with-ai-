package com.example.afrina.core.integrations

import com.example.afrina.core.network.SecureHttpClientFactory
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@JsonClass(generateAdapter = true)
data class BackendHealthResponse(
    val service: String = "",
    val status: String = "",
    val founderBootstrapped: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class BackendLoginRequest(
    val email: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class BackendAuthResponse(
    val accessToken: String = "",
    val refreshToken: String = "",
    val tokenType: String = "Bearer",
    val expiresInSeconds: Long = 0L,
    val role: String = "",
    val subjectId: String = "",
    val editionTier: String = "BASIC",
    val maxContentRating: String = "RATING_12_PLUS",
)

@JsonClass(generateAdapter = true)
data class BackendGovernanceEvalRequest(
    val action: String,
    val targetTenantId: String? = null,
    val targetPath: String? = null,
    val employerApproved: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class BackendGovernanceEvalResponse(
    val allowed: Boolean = false,
    val actorEditionTier: String = "",
    val maxContentRating: String = "",
    val reason: String = "",
)

@JsonClass(generateAdapter = true)
data class BackendFactoryOrderRequest(
    val customerId: String,
    val brandName: String,
    val editionTier: String,
    val personaName: String = "Nafas",
    val avatarModelAssetPath: String = "avatars/test_reference_avatar.glb",
    val voiceProfile: String = "fa-ir-nafas",
    val allowedCapabilities: List<String> = listOf("chat", "content", "audio"),
)

@JsonClass(generateAdapter = true)
data class BackendFactoryOrderResponse(
    val orderId: String = "",
    val customerId: String = "",
    val brandName: String = "",
    val editionTier: String = "",
    val maxContentRating: String = "",
    val tenantNamespace: String = "",
    val primaryAppId: String = "",
    val status: String = "",
)

@JsonClass(generateAdapter = true)
data class BackendClientProjectRequest(
    val name: String,
    val projectType: String,
    val repositoryUrlOrSlug: String,
)

@JsonClass(generateAdapter = true)
data class BackendClientProjectResponse(
    val projectId: String = "",
    val ownerTenantId: String = "",
    val name: String = "",
    val projectType: String = "",
    val currentRevision: Int = 0,
    val rollbackSupported: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class BackendAiChatRequest(
    val prompt: String,
    val domain: String = "GENERAL",
    val requestedContentRating: String = "RATING_12_PLUS",
)

@JsonClass(generateAdapter = true)
data class BackendAiJobResponse(
    val jobId: String = "",
    val status: String = "",
    val providerId: String = "",
    val modelId: String = "",
    val contentRatingApplied: String = "",
    val outputPreview: String? = null,
    val downloadUrl: String? = null,
    val failureReason: String? = null,
)

data class ExternalClientAppCreated(
    val appId: String,
    val name: String,
    val tenantId: String,
    val editionTier: String,
    val apiKey: String,
    val allowedCapabilities: List<String>,
)

/**
 * Real HTTP client connecting the Android app to the `:backend` Ktor Control-Plane Server
 * when the Founder configures a live VPS/Cloud backend URL. Fails closed if URL is blank or unreachable.
 */
class ControlPlaneBackendClient(
    private val okHttpClient: OkHttpClient = SecureHttpClientFactory.createClient(enableBodyLogs = false),
) {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val healthAdapter = moshi.adapter(BackendHealthResponse::class.java)
    private val loginReqAdapter = moshi.adapter(BackendLoginRequest::class.java)
    private val authRespAdapter = moshi.adapter(BackendAuthResponse::class.java)
    private val govReqAdapter = moshi.adapter(BackendGovernanceEvalRequest::class.java)
    private val govRespAdapter = moshi.adapter(BackendGovernanceEvalResponse::class.java)
    private val orderReqAdapter = moshi.adapter(BackendFactoryOrderRequest::class.java)
    private val orderRespAdapter = moshi.adapter(BackendFactoryOrderResponse::class.java)
    private val projectReqAdapter = moshi.adapter(BackendClientProjectRequest::class.java)
    private val projectRespAdapter = moshi.adapter(BackendClientProjectResponse::class.java)
    private val chatReqAdapter = moshi.adapter(BackendAiChatRequest::class.java)
    private val jobRespAdapter = moshi.adapter(BackendAiJobResponse::class.java)

    suspend fun checkHealth(baseUrl: String): Result<BackendHealthResponse> = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(baseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("آدرس سرور بک‌اند وارد نشده یا نامعتبر است."))
        runCatching {
            val req = Request.Builder().url("$normalized/v1/system/health").get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("خطای سلامت بک‌اند: HTTP ${resp.code}")
                }
                val body = unwrapEnvelopeData(resp.body?.string().orEmpty())
                healthAdapter.fromJson(body) ?: throw IllegalStateException("پاسخ سلامت بک‌اند نامعتبر است.")
            }
        }
    }

    suspend fun loginFounder(
        baseUrl: String,
        email: String,
        password: String,
    ): Result<BackendAuthResponse> = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(baseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("آدرس سرور بک‌اند نامعتبر است."))
        runCatching {
            val payload = loginReqAdapter.toJson(BackendLoginRequest(email.trim(), password))
            val req = Request.Builder()
                .url("$normalized/v1/auth/login")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("احراز هویت بک‌اند رد شد (HTTP ${resp.code}).")
                }
                val body = unwrapEnvelopeData(resp.body?.string().orEmpty())
                authRespAdapter.fromJson(body) ?: throw IllegalStateException("پاسخ ورود بک‌اند نامعتبر است.")
            }
        }
    }

    suspend fun evaluateGovernance(
        baseUrl: String,
        accessToken: String,
        request: BackendGovernanceEvalRequest,
    ): Result<BackendGovernanceEvalResponse> = postAuthorizedJson(
        baseUrl = baseUrl,
        path = "/v1/governance/evaluate",
        accessToken = accessToken,
        apiKey = null,
        jsonBody = govReqAdapter.toJson(request),
        parser = { govRespAdapter.fromJson(it) },
    )

    suspend fun createFactoryOrder(
        baseUrl: String,
        accessToken: String,
        request: BackendFactoryOrderRequest,
    ): Result<BackendFactoryOrderResponse> = postAuthorizedJson(
        baseUrl = baseUrl,
        path = "/v1/factory/orders",
        accessToken = accessToken,
        apiKey = null,
        jsonBody = orderReqAdapter.toJson(request),
        parser = { orderRespAdapter.fromJson(it) },
    )

    suspend fun createClientProject(
        baseUrl: String,
        accessToken: String,
        request: BackendClientProjectRequest,
    ): Result<BackendClientProjectResponse> = postAuthorizedJson(
        baseUrl = baseUrl,
        path = "/v1/client-dev/projects",
        accessToken = accessToken,
        apiKey = null,
        jsonBody = projectReqAdapter.toJson(request),
        parser = { projectRespAdapter.fromJson(it) },
    )

    suspend fun submitAiChatWithApiKey(
        baseUrl: String,
        apiKey: String,
        request: BackendAiChatRequest,
    ): Result<BackendAiJobResponse> = postAuthorizedJson(
        baseUrl = baseUrl,
        path = "/v1/ai/chat",
        accessToken = null,
        apiKey = apiKey,
        jsonBody = chatReqAdapter.toJson(request),
        parser = { jobRespAdapter.fromJson(it) },
    )

    suspend fun fetchJobStatus(
        baseUrl: String,
        accessToken: String?,
        apiKey: String?,
        jobId: String,
    ): Result<BackendAiJobResponse> = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(baseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("آدرس سرور بک‌اند نامعتبر است."))
        runCatching {
            val builder = Request.Builder().url("$normalized/v1/jobs/${jobId.trim()}").get()
            applyCredentials(builder, accessToken, apiKey)
            okHttpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("خطا در وضعیت کار هوش مصنوعی (HTTP ${resp.code})")
                }
                val body = resp.body?.string().orEmpty()
                jobRespAdapter.fromJson(body) ?: throw IllegalStateException("پاسخ کار نامعتبر است.")
            }
        }
    }

    suspend fun listProvidersJson(
        baseUrl: String,
        accessToken: String?,
        apiKey: String?,
    ): Result<String> = getAuthorizedJson(baseUrl, "/v1/providers", accessToken, apiKey)

    suspend fun getProviderMetricsJson(
        baseUrl: String,
        accessToken: String?,
        apiKey: String?,
    ): Result<String> = getAuthorizedJson(baseUrl, "/v1/providers/metrics", accessToken, apiKey)

    suspend fun getTelegramStatusJson(
        baseUrl: String,
        accessToken: String,
    ): Result<String> = getAuthorizedJson(baseUrl, "/v1/telegram/status", accessToken, null)

    suspend fun executeUnifiedProviderJson(
        baseUrl: String,
        accessToken: String?,
        apiKey: String?,
        jsonBody: String,
    ): Result<String> = postAuthorizedJson(
        baseUrl = baseUrl,
        path = "/v1/providers/execute",
        accessToken = accessToken,
        apiKey = apiKey,
        jsonBody = jsonBody,
        parser = { it.takeIf { s -> s.isNotBlank() } },
    )

    suspend fun createExternalClientApp(
        baseUrl: String,
        accessToken: String,
        appId: String,
        name: String,
        allowedCapabilities: List<String> = listOf(
            "TEXT_REASONING",
            "IMAGE_GENERATION",
            "CONTENT_GENERATION",
            "AUDIO_TTS_STT",
            "VIDEO_GENERATION",
        ),
        editionTier: String = "PRO",
    ): Result<ExternalClientAppCreated> = withContext(Dispatchers.IO) {
        val cleanId = appId.trim().lowercase().replace(" ", "-")
        val cleanName = name.trim().ifBlank { cleanId }
        val payload = org.json.JSONObject().apply {
            put("appId", cleanId)
            put("name", cleanName)
            put("allowedCapabilities", org.json.JSONArray(allowedCapabilities))
            put("editionTier", editionTier)
        }.toString()
        postAuthorizedJson(
            baseUrl = baseUrl,
            path = "/v1/apps",
            accessToken = accessToken,
            apiKey = null,
            jsonBody = payload,
            parser = { raw ->
                val data = org.json.JSONObject(unwrapEnvelopeData(raw))
                val appObj = data.optJSONObject("application") ?: return@postAuthorizedJson null
                val credObj = data.optJSONObject("initialCredential") ?: return@postAuthorizedJson null
                val capsJson = appObj.optJSONArray("allowedCapabilities")
                val caps = buildList {
                    if (capsJson != null) {
                        for (i in 0 until capsJson.length()) add(capsJson.optString(i))
                    }
                }
                ExternalClientAppCreated(
                    appId = appObj.optString("appId", cleanId),
                    name = appObj.optString("name", cleanName),
                    tenantId = appObj.optString("tenantId", ""),
                    editionTier = appObj.optString("editionTier", editionTier),
                    apiKey = credObj.optString("clientSecret", ""),
                    allowedCapabilities = caps,
                )
            },
        )
    }

    suspend fun issueExternalAppApiKey(
        baseUrl: String,
        accessToken: String,
        appId: String,
    ): Result<String> = postAuthorizedJson(
        baseUrl = baseUrl,
        path = "/v1/apps/${appId.trim()}/credentials",
        accessToken = accessToken,
        apiKey = null,
        jsonBody = "{}",
        parser = { raw ->
            val data = org.json.JSONObject(unwrapEnvelopeData(raw))
            data.optString("clientSecret").takeIf { it.isNotBlank() }
        },
    )

    suspend fun listExternalAppsJson(
        baseUrl: String,
        accessToken: String,
    ): Result<String> = getAuthorizedJson(baseUrl, "/v1/apps", accessToken, null)

    suspend fun fetchIntegrationCatalogJson(
        baseUrl: String,
        accessToken: String?,
        apiKey: String?,
    ): Result<String> = getAuthorizedJson(baseUrl, "/v1/apps/integration-catalog", accessToken, apiKey)

    private fun unwrapEnvelopeData(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return trimmed
        return runCatching {
            val obj = org.json.JSONObject(trimmed)
            val data = obj.opt("data")
            when (data) {
                is org.json.JSONObject -> data.toString()
                is org.json.JSONArray -> data.toString()
                else -> trimmed
            }
        }.getOrDefault(trimmed)
    }

    private suspend fun getAuthorizedJson(
        baseUrl: String,
        path: String,
        accessToken: String?,
        apiKey: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(baseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("آدرس سرور بک‌اند نامعتبر است."))
        runCatching {
            val builder = Request.Builder().url("$normalized$path").get()
            applyCredentials(builder, accessToken, apiKey)
            okHttpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("خطای درخواست به $path (HTTP ${resp.code})")
                }
                resp.body?.string().orEmpty().takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("پاسخ خالی از $path")
            }
        }
    }

    private suspend fun <T> postAuthorizedJson(
        baseUrl: String,
        path: String,
        accessToken: String?,
        apiKey: String?,
        jsonBody: String,
        parser: (String) -> T?,
    ): Result<T> = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(baseUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("آدرس سرور بک‌اند نامعتبر است."))
        runCatching {
            val builder = Request.Builder()
                .url("$normalized$path")
                .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            applyCredentials(builder, accessToken, apiKey)
            okHttpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("خطای درخواست به $path (HTTP ${resp.code})")
                }
                val body = unwrapEnvelopeData(resp.body?.string().orEmpty())
                parser(body) ?: throw IllegalStateException("پاسخ نامعتبر از $path")
            }
        }
    }

    private fun applyCredentials(
        builder: Request.Builder,
        accessToken: String?,
        apiKey: String?,
    ) {
        if (!accessToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer ${accessToken.trim()}")
        }
        if (!apiKey.isNullOrBlank()) {
            builder.header("X-Afrina-Api-Key", apiKey.trim())
        }
    }

    private fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://localhost") && !trimmed.startsWith("http://127.0.0.1") && !trimmed.startsWith("http://10.0.2.2")) {
            return null
        }
        return trimmed
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
    }
}
