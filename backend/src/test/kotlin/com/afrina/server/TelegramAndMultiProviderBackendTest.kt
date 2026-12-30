package com.afrina.server

import com.afrina.server.config.ServerConfig
import com.afrina.server.platform.DeveloperPlatformService
import com.afrina.server.platform.JobAndAiExecutionService
import com.afrina.server.providers.ComfyUiAdapter
import com.afrina.server.providers.DomesticIranAiAdapter
import com.afrina.server.providers.HuggingFaceHubAdapter
import com.afrina.server.providers.OpenRouterAdapter
import com.afrina.server.providers.PricingClassification
import com.afrina.server.providers.ProviderKind
import com.afrina.server.providers.ProviderModality
import com.afrina.server.providers.UnifiedAiProviderAdapter
import com.afrina.server.providers.UnifiedModelDescriptor
import com.afrina.server.providers.UnifiedMultiProviderEcosystem
import com.afrina.server.providers.UnifiedProviderRequest
import com.afrina.server.providers.UnifiedProviderResponse
import com.afrina.server.security.MultiDimensionRateLimiter
import com.afrina.server.store.GatewayBackendStore
import com.afrina.server.telegram.RegisterTelegramWebhookRequest
import com.afrina.server.telegram.TelegramBotTransport
import com.afrina.server.telegram.TelegramChat
import com.afrina.server.telegram.TelegramConfig
import com.afrina.server.telegram.TelegramIncomingMessage
import com.afrina.server.telegram.TelegramUpdate
import com.afrina.server.telegram.TelegramUser
import com.afrina.server.telegram.TelegramWebhookService
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTelegramBotTransport(
    private val configured: Boolean = true,
    private val failWithMessage: String? = null,
) : TelegramBotTransport {
    var lastWebhookUrl: String? = null
    var lastSecretToken: String? = null
    val sentMessages = mutableListOf<Pair<Long, String>>()
    val sentPhotos = mutableListOf<Triple<Long, String, String>>()
    val sentVideos = mutableListOf<Triple<Long, String, String>>()

    override fun isConfigured(): Boolean = configured

    override fun registerWebhook(webhookUrl: String, secretToken: String, dropPendingUpdates: Boolean): Result<Unit> {
        if (failWithMessage != null) return Result.failure(IllegalStateException(failWithMessage))
        lastWebhookUrl = webhookUrl
        lastSecretToken = secretToken
        return Result.success(Unit)
    }

    override fun sendMessage(chatId: Long, text: String): Result<Unit> {
        if (failWithMessage != null) return Result.failure(IllegalStateException(failWithMessage))
        sentMessages += chatId to text
        return Result.success(Unit)
    }

    override fun sendPhoto(chatId: Long, photoUrlOrFileId: String, caption: String?): Result<Unit> {
        if (failWithMessage != null) return Result.failure(IllegalStateException(failWithMessage))
        sentPhotos += Triple(chatId, photoUrlOrFileId, caption.orEmpty())
        return Result.success(Unit)
    }

    override fun sendVideo(chatId: Long, videoUrlOrFileId: String, caption: String?): Result<Unit> {
        if (failWithMessage != null) return Result.failure(IllegalStateException(failWithMessage))
        sentVideos += Triple(chatId, videoUrlOrFileId, caption.orEmpty())
        return Result.success(Unit)
    }

    override fun sendDocument(chatId: Long, documentUrlOrFileId: String, caption: String?): Result<Unit> {
        if (failWithMessage != null) return Result.failure(IllegalStateException(failWithMessage))
        sentMessages += chatId to "DOC:$documentUrlOrFileId|${caption.orEmpty()}"
        return Result.success(Unit)
    }
}

class TelegramAndMultiProviderBackendTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `telegram webhook validates HTTPS, secret header, roles, dedup, assistant routing, and redacts token errors`() =
        testApplication {
            val fakeSecret = "test-webhook-secret-xyz"
            val fakeToken = "123456789:TEST_TOKEN_NEVER_LOG_ABCDEFGHIJK"
            val config = ServerConfig(
                accessTokenTtlSeconds = 300L,
                refreshTokenTtlSeconds = 3600L,
                ownerBootstrapSecret = "test-tg-bootstrap-secret",
            )
            val store = GatewayBackendStore(config = config, clearExistingData = true)
            val rateLimiter = MultiDimensionRateLimiter(
                ipLimitPerMinute = 100,
                userLimitPerMinute = 100,
                defaultAppLimitPerMinute = 100,
                endpointLimitPerMinute = 100,
            )
            val platformService = DeveloperPlatformService(config, store, rateLimiter)
            val jobService = JobAndAiExecutionService(config, store, platformService)
            val fakeTransport = FakeTelegramBotTransport()
            val tgConfig = TelegramConfig(
                botToken = fakeToken,
                webhookSecretToken = fakeSecret,
                ownerTelegramUserIds = setOf(1001L),
                authorizedTelegramUserIds = setOf(2002L),
            )
            val tgService = TelegramWebhookService(
                config = tgConfig,
                transport = fakeTransport,
                jobAndAiService = jobService,
                rateLimiter = rateLimiter,
                runAsyncInlineForTest = true,
            )

            // 1. Webhook registration rejects HTTP and accepts HTTPS with secret token
            assertTrue(tgService.registerWebhook(RegisterTelegramWebhookRequest("http://insecure.example/wh")).isFailure)
            assertTrue(tgService.registerWebhook(RegisterTelegramWebhookRequest("https://afrina.example/v1/webhooks/telegram")).isSuccess)
            assertEquals("https://afrina.example/v1/webhooks/telegram", fakeTransport.lastWebhookUrl)
            assertEquals(fakeSecret, fakeTransport.lastSecretToken)

            application {
                afrinaModule(
                    config = config,
                    store = store,
                    rateLimiter = rateLimiter,
                    platformService = platformService,
                    jobAndAiService = jobService,
                    telegramConfig = tgConfig,
                    telegramService = tgService,
                )
            }

            // 2 & 3. Missing or wrong secret token returns 401
            val badSecretRes = client.post("/v1/webhooks/telegram") {
                contentType(ContentType.Application.Json)
                header("X-Telegram-Bot-Api-Secret-Token", "wrong-secret")
                setBody("""{"update_id":1,"message":{"message_id":1,"chat":{"id":999,"type":"private"},"from":{"id":1001},"text":"/status"}}""")
            }
            assertEquals(HttpStatusCode.Unauthorized, badSecretRes.status)

            val okRes = client.post("/v1/webhooks/telegram") {
                contentType(ContentType.Application.Json)
                header("X-Telegram-Bot-Api-Secret-Token", fakeSecret)
                setBody("""{"update_id":1,"message":{"message_id":1,"chat":{"id":1001,"type":"private"},"from":{"id":1001},"text":"/status"}}""")
            }
            assertEquals(HttpStatusCode.OK, okRes.status)
            assertTrue(okRes.bodyAsText().contains("STATUS_SENT"))

            // 4. Unauthorized user rejected; authorized non-owner blocked from /owner_status
            val unauthAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(2L, TelegramIncomingMessage(messageId = 2L, from = TelegramUser(9999L), chat = TelegramChat(9999L), text = "/status"))
            )
            assertFalse(unauthAck.accepted)
            assertEquals("UNAUTHORIZED_REJECTED", unauthAck.disposition)

            val nonOwnerAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(3L, TelegramIncomingMessage(messageId = 3L, from = TelegramUser(2002L), chat = TelegramChat(2002L), text = "/owner_status"))
            )
            assertFalse(nonOwnerAck.accepted)
            assertEquals("OWNER_COMMAND_DENIED", nonOwnerAck.disposition)

            // 5. Duplicate update_id ignored without re-executing
            val dupAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(1L, TelegramIncomingMessage(messageId = 1L, from = TelegramUser(1001L), chat = TelegramChat(1001L), text = "/status"))
            )
            assertEquals("DUPLICATE_IGNORED", dupAck.disposition)

            // 6 & 7. /ask routes through existing JobAndAiExecutionService and preserves context
            val askAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(4L, TelegramIncomingMessage(messageId = 4L, from = TelegramUser(1001L), chat = TelegramChat(1001L), text = "/ask hello AFRINA"))
            )
            assertEquals("ASSISTANT_QUEUED", askAck.disposition)
            assertTrue(fakeTransport.sentMessages.any { it.first == 1001L })

            // 8. Owner-only status endpoint enforces token & hides secret
            val boot = client.post("/v1/auth/bootstrap-owner") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"owner@afrina.dev","displayName":"Owner","password":"StrongPassword!123","bootstrapSecret":"test-tg-bootstrap-secret"}""")
            }
            assertEquals(HttpStatusCode.Created, boot.status)
            val login = client.post("/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"owner@afrina.dev","password":"StrongPassword!123"}""")
            }
            val accessToken = json.parseToJsonElement(login.bodyAsText())
                .jsonObject["data"]!!.jsonObject["accessToken"]!!.jsonPrimitive.content
            val statusRes = client.get("/v1/telegram/status") {
                header(HttpHeaders.Authorization, "Bearer $accessToken")
            }
            assertEquals(HttpStatusCode.OK, statusRes.status)
            val body = statusRes.bodyAsText()
            assertFalse(body.contains(fakeToken))
            assertFalse(body.contains(fakeSecret))

            // 9. Telegram API errors are redacted and never leak bot token
            val failingTransport = FakeTelegramBotTransport(
                configured = true,
                failWithMessage = "Request failed for https://api.telegram.org/bot$fakeToken/sendMessage"
            )
            val failingService = TelegramWebhookService(
                config = tgConfig,
                transport = failingTransport,
                jobAndAiService = jobService,
                rateLimiter = rateLimiter,
                runAsyncInlineForTest = true,
            )
            val failReg = failingService.registerWebhook(RegisterTelegramWebhookRequest("https://afrina.example/wh"))
            assertTrue(failReg.isFailure)
            val redactedErr = failingService.statusSnapshot().lastErrorRedacted.orEmpty()
            assertFalse(redactedErr.contains(fakeToken))
            assertTrue(redactedErr.contains("[REDACTED_BOT_TOKEN]"))
        }

    @Test
    fun `unified free-first multi-provider policy blocks unapproved paid calls and OpenRouter images`() {
        val fakeComfy = object : UnifiedAiProviderAdapter {
            override val providerId = "comfyui-self-hosted"
            override val kind = ProviderKind.COMFYUI_SELF_HOSTED
            override fun metadata() = ComfyUiAdapter(baseUrl = "http://localhost:8188").metadata()
            override fun discoverModels(apiKeyOverride: String?) = Result.success(emptyList<UnifiedModelDescriptor>())
            override fun execute(request: UnifiedProviderRequest) = UnifiedProviderResponse(
                ok = true,
                providerId = providerId,
                modelId = "comfyui-default-workflow",
                outputArtifactRef = "local://comfy/out.png",
                pricingClassification = PricingClassification.SELF_HOSTED_ZERO_API_COST,
                estimatedCostUsd = 0.0,
            )
        }

        val ecosystem = UnifiedMultiProviderEcosystem(
            adapters = listOf(
                fakeComfy,
                OpenRouterAdapter(backendApiKey = null),
                DomesticIranAiAdapter(baseUrl = null, apiKey = null),
                HuggingFaceHubAdapter(backendApiToken = null),
            )
        )

        // OpenRouter image generation MUST be blocked without explicit owner approval (free text != free image)
        val openRouterImg = OpenRouterAdapter(backendApiKey = "dummy-key").execute(
            UnifiedProviderRequest(
                modality = ProviderModality.IMAGE,
                prompt = "product photo",
                allowPaidFallback = false,
                explicitOwnerPaidApproval = false,
            )
        )
        assertFalse(openRouterImg.ok)
        assertTrue(openRouterImg.paidFallbackBlocked)

        // Hugging Face refuses silent billable inference even with a key when pricing is unverified
        val hfExec = HuggingFaceHubAdapter(backendApiToken = "dummy-hf").execute(
            UnifiedProviderRequest(modality = ProviderModality.TEXT, prompt = "test")
        )
        assertFalse(hfExec.ok)
        assertTrue(hfExec.paidFallbackBlocked)

        // Without self-hosted hardware, paid fallback stays disabled by default
        val blocked = ecosystem.routeAndExecute(
            UnifiedProviderRequest(
                modality = ProviderModality.IMAGE,
                prompt = "product shot",
                selfHostedInfraAvailable = false,
            )
        )
        assertFalse(blocked.ok)
        assertTrue(blocked.paidFallbackBlocked)

        // With self-hosted ComfyUI available, it is selected at $0.00 external API cost
        val localOk = ecosystem.routeAndExecute(
            UnifiedProviderRequest(
                modality = ProviderModality.IMAGE,
                prompt = "product shot",
                selfHostedInfraAvailable = true,
            )
        )
        assertTrue(localOk.ok)
        assertEquals("comfyui-self-hosted", localOk.providerId)
        assertEquals(0.0, localOk.estimatedCostUsd, 0.0001)
        assertTrue(localOk.latencyMs >= 0L)

        // Real telemetry tracks successes, failures, latency, and $0.00 total external cost
        val metrics = ecosystem.usageMetrics()
        val comfyMetrics = metrics.first { it.providerId == "comfyui-self-hosted" }
        assertEquals(1, comfyMetrics.successCount)
        assertEquals(0.0, comfyMetrics.totalEstimatedCostUsd, 0.0001)
        val openRouterMetrics = metrics.first { it.providerId == "openrouter" }
        assertTrue(openRouterMetrics.failureCount >= 1)
    }

    @Test
    fun `telegram storefront handles customer order, payment, owner approval, and video delivery`() =
        testApplication {
            val fakeSecret = "storefront-secret-123"
            val config = ServerConfig(
                geminiApiKey = "test-gemini-key",
                videoProviderUrl = "https://video.example.internal/generate",
                videoProviderKey = "video-secret",
            )
            val store = GatewayBackendStore(config = config, clearExistingData = true)
            val rateLimiter = MultiDimensionRateLimiter(100, 100, 100, 100)
            val platformService = DeveloperPlatformService(config, store, rateLimiter)
            val okDispatcher = object : com.afrina.server.platform.UpstreamAiDispatcher {
                override fun invokeGeminiText(apiKey: String, modelId: String, prompt: String) =
                    Result.success("""{"ok":true,"script":"persian sales hook"}""")

                override fun invokeVideoProvider(endpointUrl: String, apiKey: String, prompt: String) =
                    Result.success("""{"video":"https://cdn.afrina.local/promo.mp4"}""")
            }
            val jobService = JobAndAiExecutionService(config, store, platformService, okDispatcher)
            val fakeTransport = FakeTelegramBotTransport()
            val tgConfig = TelegramConfig(
                botToken = "987654:TEST_STOREFRONT_TOKEN",
                webhookSecretToken = fakeSecret,
                ownerTelegramUserIds = setOf(1001L),
                authorizedTelegramUserIds = emptySet(),
                customerStorefrontEnabled = true,
            )
            val tgService = TelegramWebhookService(
                config = tgConfig,
                transport = fakeTransport,
                jobAndAiService = jobService,
                rateLimiter = rateLimiter,
                runAsyncInlineForTest = true,
            )

            // 1. Public customer views packages
            val pkgAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(10L, TelegramIncomingMessage(10L, TelegramUser(5555L, firstName = "Sara"), TelegramChat(5555L), text = "/packages")),
            )
            assertTrue(pkgAck.accepted)
            assertEquals("STOREFRONT_PACKAGES_SENT", pkgAck.disposition)

            // 2. Customer creates promo video order
            val ordAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(11L, TelegramIncomingMessage(11L, TelegramUser(5555L, firstName = "Sara"), TelegramChat(5555L), text = "/order_video REEL_30S کلینیک زیبایی سالن‌یار")),
            )
            assertTrue(ordAck.accepted)
            assertEquals("ORDER_CREATED", ordAck.disposition)
            val orderId = ordAck.jobId!!

            // 3. Customer submits payment reference -> owner notified
            val payAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(12L, TelegramIncomingMessage(12L, TelegramUser(5555L, firstName = "Sara"), TelegramChat(5555L), text = "/pay $orderId REF-998877")),
            )
            assertTrue(payAck.accepted)
            assertEquals("PAYMENT_SUBMITTED", payAck.disposition)
            assertTrue(fakeTransport.sentMessages.any { it.first == 1001L && it.second.contains(orderId) })

            // 4. Non-owner rejected on /orders; owner inspects and approves
            val blockedOrders = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(13L, TelegramIncomingMessage(13L, TelegramUser(5555L), TelegramChat(5555L), text = "/orders")),
            )
            assertFalse(blockedOrders.accepted)
            assertEquals("OWNER_COMMAND_DENIED", blockedOrders.disposition)

            val approveAck = tgService.handleWebhookUpdate(
                fakeSecret,
                TelegramUpdate(14L, TelegramIncomingMessage(14L, TelegramUser(1001L), TelegramChat(1001L), text = "/approve_order $orderId")),
            )
            assertTrue(approveAck.accepted)
            assertEquals("ORDER_APPROVAL_QUEUED", approveAck.disposition)

            // 5. Video delivered directly to customer chatId
            assertTrue(fakeTransport.sentVideos.any { it.first == 5555L && it.third.contains(orderId) })
            val finalOrder = tgService.listCustomerOrders().first { it.orderId == orderId }
            assertEquals(com.afrina.server.telegram.TelegramOrderStatus.DELIVERED, finalOrder.status)
        }

    @Test
    fun `external apps like SalonYar and FaceGuard can register, get API keys, inspect catalog, and call AI endpoints`() =
        testApplication {
            val config = ServerConfig(
                geminiApiKey = "test-gemini-key",
                ownerBootstrapSecret = "test-tg-bootstrap-secret",
            )
            val store = GatewayBackendStore(config = config, clearExistingData = true)
            val rateLimiter = MultiDimensionRateLimiter(200, 200, 200, 200)
            val platformService = DeveloperPlatformService(config, store, rateLimiter)
            val fakeDispatcher = object : com.afrina.server.platform.UpstreamAiDispatcher {
                override fun invokeGeminiText(apiKey: String, modelId: String, prompt: String) =
                    Result.success("""{"ok":true,"promptEcho":"${prompt.take(40)}"}""")

                override fun invokeVideoProvider(endpointUrl: String, apiKey: String, prompt: String) =
                    Result.success("""{"ok":true}""")
            }
            val jobService = JobAndAiExecutionService(config, store, platformService, fakeDispatcher)

            application {
                afrinaModule(
                    config = config,
                    store = store,
                    rateLimiter = rateLimiter,
                    platformService = platformService,
                    jobAndAiService = jobService,
                )
            }

            // Bootstrap owner and login
            client.post("/v1/auth/bootstrap-owner") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"founder@afrina.dev","displayName":"Founder","password":"StrongPassword!123","bootstrapSecret":"test-tg-bootstrap-secret"}""")
            }
            val login = client.post("/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"founder@afrina.dev","password":"StrongPassword!123"}""")
            }
            val token = json.parseToJsonElement(login.bodyAsText())
                .jsonObject["data"]!!.jsonObject["accessToken"]!!.jsonPrimitive.content

            // Register external client app "faceguard-app" (or SalonYar)
            val createAppRes = client.post("/v1/apps") {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody("""{"appId":"faceguard-app","name":"FaceGuard External Client","allowedCapabilities":["IMAGE_GENERATION","TEXT_REASONING","CONTENT_GENERATION"],"editionTier":"PRO"}""")
            }
            assertEquals(HttpStatusCode.Created, createAppRes.status)
            val clientSecret = json.parseToJsonElement(createAppRes.bodyAsText())
                .jsonObject["data"]!!.jsonObject["initialCredential"]!!.jsonObject["clientSecret"]!!.jsonPrimitive.content

            // External app fetches integration catalog using X-Afrina-Api-Key
            val catalogRes = client.get("/v1/apps/integration-catalog") {
                header("X-Afrina-Api-Key", clientSecret)
            }
            assertEquals(HttpStatusCode.OK, catalogRes.status)
            assertTrue(catalogRes.bodyAsText().contains("FACE_AGING"))
            assertTrue(catalogRes.bodyAsText().contains("/v1/ai/image"))

            // External app submits a FACE_AGING image job via X-Afrina-Api-Key
            val imgJobRes = client.post("/v1/ai/image") {
                contentType(ContentType.Application.Json)
                header("X-Afrina-Api-Key", clientSecret)
                setBody("""{"prompt":"Realistic 30-year age progression","transformationMode":"FACE_AGING","aspectRatio":"1:1"}""")
            }
            assertEquals(HttpStatusCode.Created, imgJobRes.status)
            val bodyText = imgJobRes.bodyAsText()
            assertTrue(bodyText.contains("COMPLETED"))
            assertTrue(bodyText.contains("faceguard-app"))
        }
}
