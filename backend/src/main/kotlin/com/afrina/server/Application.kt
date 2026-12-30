package com.afrina.server

import com.afrina.server.config.ServerConfig
import com.afrina.server.errors.AfrinaServerException
import com.afrina.server.factory.AiFactoryService
import com.afrina.server.models.ApiEnvelope
import com.afrina.server.models.ApiErrorDetail
import com.afrina.server.models.ApiErrorEnvelope
import com.afrina.server.models.ApplicationStatus
import com.afrina.server.models.BootstrapOwnerRequest
import com.afrina.server.models.ClientCodeChangeRequest
import com.afrina.server.models.CreateApplicationRequest
import com.afrina.server.models.CreateAudioAiRequest
import com.afrina.server.models.CreateClientProjectRequest
import com.afrina.server.models.CreateContentAiRequest
import com.afrina.server.models.CreateDeveloperRequest
import com.afrina.server.models.CreateImageGenerationRequest
import com.afrina.server.models.CreateSpendingApprovalRequest
import com.afrina.server.models.CreateTextReasoningRequest
import com.afrina.server.models.CreateVideoGenerationRequest
import com.afrina.server.models.EditionPolicyEvaluationRequest
import com.afrina.server.models.FactoryOrderRequest
import com.afrina.server.models.FounderCoreChangeRequest
import com.afrina.server.models.LoginRequest
import com.afrina.server.models.LogoutRequest
import com.afrina.server.models.RefreshTokenRequest
import com.afrina.server.models.RegisterRequest
import com.afrina.server.models.Role
import com.afrina.server.models.ServerErrorCode
import com.afrina.server.models.SubmitAsyncJobRequest
import com.afrina.server.platform.DeveloperPlatformService
import com.afrina.server.platform.JobAndAiExecutionService
import com.afrina.server.providers.UnifiedMultiProviderEcosystem
import com.afrina.server.providers.UnifiedProviderRequest
import com.afrina.server.security.MultiDimensionRateLimiter
import com.afrina.server.store.GatewayBackendStore
import com.afrina.server.store.GatewayEvaluationRequest
import com.afrina.server.telegram.OkHttpTelegramBotTransport
import com.afrina.server.telegram.RegisterTelegramWebhookRequest
import com.afrina.server.telegram.TelegramConfig
import com.afrina.server.telegram.TelegramUpdate
import com.afrina.server.telegram.TelegramWebhookService
import com.afrina.server.uaps.ConnectSocialAccountRequest
import com.afrina.server.uaps.CreateClientGrantRequest
import com.afrina.server.uaps.CreateSocialContentRequest
import com.afrina.server.uaps.PublishSocialContentRequest
import com.afrina.server.uaps.UapsAuthorizeRequest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class ApprovalDecisionPayload(
    val approved: Boolean,
    val reason: String? = null,
)

@Serializable
data class UpdateApplicationStatusPayload(
    val status: ApplicationStatus,
)

@Serializable
data class ClientRollbackPayload(
    val employerApproved: Boolean = false,
)

@Serializable
data class FounderRollbackPayload(
    val founderConfirmed: Boolean = false,
)

fun main() {
    val config = ServerConfig()
    embeddedServer(Netty, host = config.host, port = config.port) {
        afrinaModule(config = config)
    }.start(wait = true)
}

fun Application.afrinaModule(
    config: ServerConfig = ServerConfig(),
    store: GatewayBackendStore = GatewayBackendStore(config),
    rateLimiter: MultiDimensionRateLimiter = MultiDimensionRateLimiter(
        ipLimitPerMinute = config.ipRateLimitPerMinute,
        userLimitPerMinute = config.userRateLimitPerMinute,
        defaultAppLimitPerMinute = config.appRateLimitPerMinute,
        endpointLimitPerMinute = config.endpointRateLimitPerMinute,
    ),
    platformService: DeveloperPlatformService = DeveloperPlatformService(config, store, rateLimiter),
    providerEcosystem: UnifiedMultiProviderEcosystem = UnifiedMultiProviderEcosystem(),
    jobAndAiService: JobAndAiExecutionService = JobAndAiExecutionService(config, store, platformService, providerEcosystem = providerEcosystem),
    factoryService: AiFactoryService = AiFactoryService(store, platformService),
    telegramConfig: TelegramConfig = TelegramConfig(),
    telegramService: TelegramWebhookService = TelegramWebhookService(
        config = telegramConfig,
        transport = OkHttpTelegramBotTransport(telegramConfig),
        jobAndAiService = jobAndAiService,
        rateLimiter = rateLimiter,
    ),
) {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                prettyPrint = false
                encodeDefaults = true
            }
        )
    }

    install(CallLogging)

    intercept(io.ktor.server.application.ApplicationCallPipeline.Call) {
        val contentLength = context.request.headers[HttpHeaders.ContentLength]?.toLongOrNull()
        if (contentLength != null && contentLength > config.maxRequestBodyBytes) {
            context.respond(
                HttpStatusCode.PayloadTooLarge,
                ApiErrorEnvelope(
                    ok = false,
                    requestId = UUID.randomUUID().toString().take(8),
                    error = ApiErrorDetail(
                        code = ServerErrorCode.VALIDATION_ERROR,
                        message = "Request body exceeds configured limit (${config.maxRequestBodyBytes} bytes).",
                        retryable = false,
                    ),
                ),
            )
            finish()
        }
    }

    install(CORS) {
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Patch)
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowHeader("X-Afrina-Api-Key")
        allowHeader("X-Afrina-Content-Rating")
        config.corsAllowedOrigins.forEach { origin ->
            allowHost(origin.removePrefix("https://").removePrefix("http://"))
        }
    }

    install(StatusPages) {
        exception<AfrinaServerException> { call, cause ->
            val requestId = UUID.randomUUID().toString().take(8)
            call.respond(
                cause.httpStatus,
                ApiErrorEnvelope(
                    ok = false,
                    requestId = requestId,
                    error = ApiErrorDetail(
                        code = cause.code,
                        message = cause.message,
                        retryable = cause.retryable,
                    ),
                ),
            )
        }
        exception<Throwable> { call, cause ->
            cause.printStackTrace()
            val requestId = UUID.randomUUID().toString().take(8)
            call.respond(
                HttpStatusCode.InternalServerError,
                ApiErrorEnvelope(
                    ok = false,
                    requestId = requestId,
                    error = ApiErrorDetail(
                        code = ServerErrorCode.INFRASTRUCTURE_ERROR,
                        message = cause.message ?: "Unexpected server error",
                        retryable = false,
                    ),
                ),
            )
        }
    }

    routing {
        get("/v1/system/health") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            call.respond(ApiEnvelope(requestId = reqId, data = store.healthStatus()))
        }

        post("/v1/auth/bootstrap-owner") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val body = call.receive<BootstrapOwnerRequest>()
            val result = store.bootstrapOwner(body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = result))
        }

        post("/v1/auth/register") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val body = call.receive<RegisterRequest>()
            val user = store.registerStandardUser(body.email, body.displayName, body.password)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = user))
        }

        post("/v1/auth/login") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val body = call.receive<LoginRequest>()
            val tokens = store.login(body)
            call.respond(ApiEnvelope(requestId = reqId, data = tokens))
        }

        post("/v1/auth/refresh") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val body = call.receive<RefreshTokenRequest>()
            val tokens = store.refresh(body)
            call.respond(ApiEnvelope(requestId = reqId, data = tokens))
        }

        post("/v1/auth/logout") {
            val reqId = UUID.randomUUID().toString().take(8)
            val authHeader = call.request.headers[HttpHeaders.Authorization]
            val body = runCatching { call.receive<LogoutRequest>() }.getOrNull()
            val response = store.logout(authHeader, body?.refreshToken)
            call.respond(ApiEnvelope(requestId = reqId, data = response))
        }

        get("/v1/gateway/capabilities") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.capabilityMatrix()))
        }

        post("/v1/gateway/evaluate") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            rateLimiter.checkApp(claims.appId, config.appRateLimitPerMinute)
            val body = call.receive<GatewayEvaluationRequest>()
            val decision = store.evaluateGatewayAction(claims, body)
            call.respond(ApiEnvelope(requestId = reqId, data = decision))
        }

        post("/v1/gateway/approvals/{approvalId}") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val approvalId = call.parameters["approvalId"].orEmpty()
            val decision = call.receive<ApprovalDecisionPayload>()
            val resolved = store.resolveApproval(claims, approvalId, decision.approved)
            call.respond(ApiEnvelope(requestId = reqId, data = resolved))
        }

        get("/v1/gateway/approvals") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.listPendingApprovals(claims)))
        }

        get("/v1/gateway/audit") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.listAuditLogs(claims)))
        }

        // --- UNIVERSAL AUTHORITY & PERMISSION SYSTEM (UAPS) ---
        post("/v1/uaps/grants") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val body = call.receive<CreateClientGrantRequest>()
            val grant = store.grantClientPermission(claims, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = grant))
        }

        post("/v1/uaps/grants/{grantId}/revoke") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val grantId = call.parameters["grantId"].orEmpty()
            val updated = store.revokeClientPermission(claims, grantId)
            call.respond(ApiEnvelope(requestId = reqId, data = updated))
        }

        get("/v1/uaps/grants") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.listClientGrants(claims)))
        }

        post("/v1/uaps/authorize") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val body = call.receive<UapsAuthorizeRequest>()
            val decision = store.authorizeUniversalAction(claims, body)
            call.respond(ApiEnvelope(requestId = reqId, data = decision))
        }

        get("/v1/uaps/audit") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.listUniversalAuditEntries(claims)))
        }

        // --- AFRINA SOCIAL HUB (INSTAGRAM, YOUTUBE, TELEGRAM ONLY) ---
        post("/v1/social/accounts") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val body = call.receive<ConnectSocialAccountRequest>()
            val tenantParam = call.request.queryParameters["tenantId"] ?: claims.sub
            val account = store.connectSocialAccount(claims, body, tenantParam)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = account))
        }

        get("/v1/social/accounts") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.listSocialAccounts(claims)))
        }

        post("/v1/social/accounts/{accountId}/revoke") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val accountId = call.parameters["accountId"].orEmpty()
            val updated = store.revokeSocialAccount(claims, accountId)
            call.respond(ApiEnvelope(requestId = reqId, data = updated))
        }

        post("/v1/social/content") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val body = call.receive<CreateSocialContentRequest>()
            val tenantParam = call.request.queryParameters["tenantId"] ?: claims.sub
            val item = store.createSocialContent(claims, body, tenantParam)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = item))
        }

        get("/v1/social/content") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.listSocialContent(claims)))
        }

        post("/v1/social/content/{itemId}/approve") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val itemId = call.parameters["itemId"].orEmpty()
            val decision = call.receive<ApprovalDecisionPayload>()
            val item = store.approveSocialContent(claims, itemId, decision.approved)
            call.respond(ApiEnvelope(requestId = reqId, data = item))
        }

        post("/v1/social/content/{itemId}/publish") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            val itemId = call.parameters["itemId"].orEmpty()
            val body = runCatching { call.receive<PublishSocialContentRequest>() }.getOrDefault(PublishSocialContentRequest())
            val item = store.publishSocialContent(claims, itemId, body)
            call.respond(ApiEnvelope(requestId = reqId, data = item))
        }

        get("/v1/social/analytics") {
            val reqId = UUID.randomUUID().toString().take(8)
            val claims = store.verifyAccessToken(call.request.headers[HttpHeaders.Authorization].orEmpty())
            rateLimiter.checkUser(claims.sub)
            call.respond(ApiEnvelope(requestId = reqId, data = store.socialAnalytics(claims)))
        }

        // --- DEVELOPER PLATFORM, APPS, CREDENTIALS & QUOTAS ---
        post("/v1/developers/register") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val body = call.receive<CreateDeveloperRequest>()
            val dev = platformService.registerDeveloper(body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = dev))
        }

        post("/v1/apps") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val body = call.receive<CreateApplicationRequest>()
            val created = platformService.createApplication(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = created))
        }

        get("/v1/apps") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.listApplications(caller)))
        }

        get("/v1/apps/{appId}") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val appId = call.parameters["appId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.getApplication(caller, appId)))
        }

        post("/v1/apps/{appId}/status") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val appId = call.parameters["appId"].orEmpty()
            val body = call.receive<UpdateApplicationStatusPayload>()
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.updateApplicationStatus(caller, appId, body.status)))
        }

        post("/v1/apps/{appId}/credentials") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val appId = call.parameters["appId"].orEmpty()
            val cred = platformService.issueCredential(caller, appId)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = cred))
        }

        get("/v1/apps/{appId}/credentials") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val appId = call.parameters["appId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.listCredentials(caller, appId)))
        }

        post("/v1/apps/{appId}/credentials/{credentialId}/rotate") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val appId = call.parameters["appId"].orEmpty()
            val credId = call.parameters["credentialId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.rotateCredential(caller, appId, credId)))
        }

        post("/v1/apps/{appId}/credentials/{credentialId}/revoke") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val appId = call.parameters["appId"].orEmpty()
            val credId = call.parameters["credentialId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.revokeCredential(caller, appId, credId)))
        }

        get("/v1/apps/integration-catalog") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val app = store.getApplication(caller.appId)
            val capabilities = app?.allowedCapabilities ?: com.afrina.server.models.CapabilityType.entries
            val endpoints = listOf(
                com.afrina.server.models.ExternalApiEndpointSpec(
                    method = "POST",
                    path = "/v1/ai/chat",
                    capability = "TEXT_REASONING",
                    description = "پرسش‌وپاسخ و تحلیل متنی نفس",
                ),
                com.afrina.server.models.ExternalApiEndpointSpec(
                    method = "POST",
                    path = "/v1/ai/image",
                    capability = "IMAGE_GENERATION",
                    description = "ساخت تصویر یا پردازش تصویری (شامل transformationMode: STANDARD, FACE_AGING, POSTER)",
                ),
                com.afrina.server.models.ExternalApiEndpointSpec(
                    method = "POST",
                    path = "/v1/ai/content",
                    capability = "CONTENT_GENERATION",
                    description = "تولید سناریو و محتوای چندپلتفرمه (اینستاگرام/یوتیوب/تلگرام)",
                ),
                com.afrina.server.models.ExternalApiEndpointSpec(
                    method = "POST",
                    path = "/v1/ai/audio",
                    capability = "AUDIO_TTS_STT",
                    description = "تبدیل متن/گفتار و خدمات صوتی",
                ),
                com.afrina.server.models.ExternalApiEndpointSpec(
                    method = "POST",
                    path = "/v1/providers/execute",
                    capability = "UNIFIED_ECOSYSTEM",
                    description = "اجرا روی شبکه ارائه‌دهندگان رایگان/سرور شخصی (مثل ComfyUI با GPU اختصاصی)",
                ),
                com.afrina.server.models.ExternalApiEndpointSpec(
                    method = "GET",
                    path = "/v1/jobs/{jobId}",
                    capability = "JOB_STATUS",
                    description = "پیگیری وضعیت کار و دریافت لینک دانلود امن خروجی",
                ),
            )
            val catalog = com.afrina.server.models.ExternalIntegrationCatalogResponse(
                appId = caller.appId,
                tenantId = caller.tenantId,
                editionTier = caller.editionTier,
                authHeaders = listOf("X-Afrina-Api-Key: <credentialId>.<clientSecret>", "Authorization: Bearer <jwt>"),
                allowedCapabilities = capabilities,
                endpoints = endpoints,
                exampleCurl = """curl -X POST <BASE_URL>/v1/ai/image -H "Content-Type: application/json" -H "X-Afrina-Api-Key: <YOUR_API_KEY>" -d '{"prompt":"portrait age progression","transformationMode":"FACE_AGING","aspectRatio":"1:1"}'""",
            )
            call.respond(ApiEnvelope(requestId = reqId, data = catalog))
        }

        // --- SPENDING APPROVALS ($0 AUTO-LIMIT) & USAGE METERING ---
        post("/v1/billing/approvals") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val body = call.receive<CreateSpendingApprovalRequest>()
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = platformService.createSpendingApproval(caller, body)))
        }

        get("/v1/billing/approvals") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.listSpendingApprovals(caller)))
        }

        get("/v1/usage/me") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.getUsageMe(caller, jobAndAiService.listAllJobsInternal())))
        }

        get("/v1/apps/{appId}/usage") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val appId = call.parameters["appId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = platformService.getAppUsage(caller, appId, jobAndAiService.listAllJobsInternal())))
        }

        // --- MULTI-MODAL AI ENGINE & MANAGED ASYNC JOBS ---
        post("/v1/ai/image") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            val body = call.receive<CreateImageGenerationRequest>()
            val job = jobAndAiService.submitImageJob(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = job))
        }

        post("/v1/ai/video") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            val body = call.receive<CreateVideoGenerationRequest>()
            val job = jobAndAiService.submitVideoJob(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = job))
        }

        post("/v1/ai/audio") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            val body = call.receive<CreateAudioAiRequest>()
            val job = jobAndAiService.submitAudioJob(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = job))
        }

        post("/v1/ai/content") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            val body = call.receive<CreateContentAiRequest>()
            val job = jobAndAiService.submitContentJob(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = job))
        }

        post("/v1/ai/chat") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            val body = call.receive<CreateTextReasoningRequest>()
            val job = jobAndAiService.submitTextReasoning(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = job))
        }

        post("/v1/jobs") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            val body = call.receive<SubmitAsyncJobRequest>()
            val job = jobAndAiService.submitGenericAsyncJob(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = job))
        }

        get("/v1/jobs") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = jobAndAiService.listJobs(caller)))
        }

        get("/v1/jobs/{jobId}") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val jobId = call.parameters["jobId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = jobAndAiService.getJob(caller, jobId)))
        }

        post("/v1/jobs/{jobId}/cancel") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val jobId = call.parameters["jobId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = jobAndAiService.cancelJob(caller, jobId)))
        }

        get("/v1/jobs/{jobId}/output") {
            val jobId = call.parameters["jobId"].orEmpty()
            val token = call.request.queryParameters["token"].orEmpty()
            val (mimeType, bytes) = jobAndAiService.downloadJobOutputBytes(jobId, token)
            call.respondBytes(bytes = bytes, contentType = ContentType.parse(mimeType))
        }

        // --- EDITION GOVERNANCE & AFRINA AI FACTORY (FOUNDER ONLY) ---
        post("/v1/governance/evaluate") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val body = call.receive<EditionPolicyEvaluationRequest>()
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.evaluateGovernance(caller, body)))
        }

        post("/v1/factory/orders") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val body = call.receive<FactoryOrderRequest>()
            val order = factoryService.createFactoryOrder(caller, body)
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = order))
        }

        get("/v1/factory/orders") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.listFactoryOrders(caller)))
        }

        get("/v1/factory/tenants") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.listTenants(caller)))
        }

        // --- ENTERPRISE CLIENT ISOLATED DEV SANDBOX & FOUNDER CORE REVISIONS ---
        post("/v1/client-dev/projects") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val body = call.receive<CreateClientProjectRequest>()
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = factoryService.createClientProject(caller, body)))
        }

        get("/v1/client-dev/projects") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.listClientProjects(caller)))
        }

        post("/v1/client-dev/projects/{projectId}/changes") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val projectId = call.parameters["projectId"].orEmpty()
            val body = call.receive<ClientCodeChangeRequest>()
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = factoryService.recordClientCodeChange(caller, projectId, body)))
        }

        get("/v1/client-dev/projects/{projectId}/revisions") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val projectId = call.parameters["projectId"].orEmpty()
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.listClientRevisions(caller, projectId)))
        }

        post("/v1/client-dev/projects/{projectId}/rollback/{revisionId}") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val projectId = call.parameters["projectId"].orEmpty()
            val revisionId = call.parameters["revisionId"].orEmpty()
            val body = runCatching { call.receive<ClientRollbackPayload>() }.getOrDefault(ClientRollbackPayload())
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.rollbackClientProject(caller, projectId, revisionId, body.employerApproved)))
        }

        post("/v1/founder/core/changes") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val body = call.receive<FounderCoreChangeRequest>()
            call.respond(HttpStatusCode.Created, ApiEnvelope(requestId = reqId, data = factoryService.recordFounderCoreChange(caller, body)))
        }

        get("/v1/founder/core/revisions") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.listFounderCoreRevisions(caller)))
        }

        post("/v1/founder/core/rollback/{revisionId}") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val revisionId = call.parameters["revisionId"].orEmpty()
            val body = runCatching { call.receive<FounderRollbackPayload>() }.getOrDefault(FounderRollbackPayload())
            call.respond(ApiEnvelope(requestId = reqId, data = factoryService.rollbackFounderCoreChange(caller, revisionId, body.founderConfirmed)))
        }

        // --- TELEGRAM BOT WEBHOOK & OWNER GATEWAY (DIRECT BOT API, NO PAID MIDDLEWARE) ---
        post("/v1/webhooks/telegram") {
            val reqId = UUID.randomUUID().toString().take(8)
            rateLimiter.checkIp(call.request.origin.remoteAddress)
            val secretHeader = call.request.headers["X-Telegram-Bot-Api-Secret-Token"]
            val update = call.receive<TelegramUpdate>()
            val ack = telegramService.handleWebhookUpdate(secretHeader, update)
            call.respond(HttpStatusCode.OK, ApiEnvelope(requestId = reqId, data = ack))
        }

        post("/v1/telegram/webhook/register") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            if (caller.role != Role.OWNER || !caller.founderVerified) {
                throw com.afrina.server.errors.AuthorizationException("Owner permission required to register Telegram webhook.")
            }
            val body = call.receive<RegisterTelegramWebhookRequest>()
            val result = telegramService.registerWebhook(body)
            result.fold(
                onSuccess = {
                    call.respond(ApiEnvelope(requestId = reqId, data = mapOf("registered" to true)))
                },
                onFailure = { err ->
                    throw com.afrina.server.errors.ValidationException(err.message ?: "Telegram webhook registration failed.")
                },
            )
        }

        get("/v1/telegram/status") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            if (caller.role != Role.OWNER || !caller.founderVerified) {
                throw com.afrina.server.errors.AuthorizationException("Owner permission required to inspect Telegram gateway status.")
            }
            call.respond(ApiEnvelope(requestId = reqId, data = telegramService.statusSnapshot()))
        }

        get("/v1/telegram/orders") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            if (caller.role != Role.OWNER || !caller.founderVerified) {
                throw com.afrina.server.errors.AuthorizationException("Owner permission required to inspect Telegram video orders.")
            }
            call.respond(ApiEnvelope(requestId = reqId, data = telegramService.listCustomerOrders()))
        }

        post("/v1/telegram/orders/{orderId}/approve") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            if (caller.role != Role.OWNER || !caller.founderVerified) {
                throw com.afrina.server.errors.AuthorizationException("Owner permission required to approve Telegram video orders.")
            }
            val orderId = call.parameters["orderId"].orEmpty()
            val updated = telegramService.approveCustomerOrder(orderId)
            call.respond(ApiEnvelope(requestId = reqId, data = updated))
        }

        // --- UNIFIED FREE-FIRST MULTI-PROVIDER ECOSYSTEM ---
        get("/v1/providers") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = providerEcosystem.listProviderMetadata()))
        }

        get("/v1/providers/models") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val discovered = providerEcosystem.discoverAllModels().mapValues { (_, res) ->
                res.getOrElse { emptyList() }
            }
            call.respond(ApiEnvelope(requestId = reqId, data = discovered))
        }

        get("/v1/providers/metrics") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            call.respond(ApiEnvelope(requestId = reqId, data = providerEcosystem.usageMetrics()))
        }

        post("/v1/providers/execute") {
            val reqId = UUID.randomUUID().toString().take(8)
            val caller = platformService.authenticateCaller(
                call.request.headers[HttpHeaders.Authorization],
                call.request.headers["X-Afrina-Api-Key"],
            )
            rateLimiter.checkUser(caller.userId)
            val body = call.receive<UnifiedProviderRequest>()
            val approvalHeader = call.request.headers["X-Afrina-Spending-Approval-Id"]
            // Require verified OWNER and an explicit single-use spending approval before allowing paid fallback
            val safeReq = if (body.explicitOwnerPaidApproval || body.allowPaidFallback) {
                if (caller.role != Role.OWNER || !caller.founderVerified || approvalHeader.isNullOrBlank()) {
                    body.copy(explicitOwnerPaidApproval = false, allowPaidFallback = false)
                } else {
                    platformService.verifyAndConsumeSpendingApproval(
                        approvalId = approvalHeader,
                        caller = caller,
                        capability = com.afrina.server.models.CapabilityType.TEXT_REASONING,
                        estimatedCostUsd = null,
                        isSensitiveData = false,
                        jobId = "prov-$reqId",
                    )
                    body
                }
            } else {
                body
            }
            val result = providerEcosystem.routeAndExecute(safeReq)
            call.respond(ApiEnvelope(requestId = reqId, data = result))
        }
    }
}
