package com.afrina.server

import com.afrina.server.config.ServerConfig
import com.afrina.server.factory.AiFactoryService
import com.afrina.server.models.ApplicationStatus
import com.afrina.server.platform.DeveloperPlatformService
import com.afrina.server.platform.JobAndAiExecutionService
import com.afrina.server.platform.UpstreamAiDispatcher
import com.afrina.server.security.MultiDimensionRateLimiter
import com.afrina.server.store.GatewayBackendStore
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AiFactoryAndPlatformBackendTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun testTempStorageDir(): String =
        File(System.getProperty("java.io.tmpdir"), "afrina-test-storage-${System.nanoTime()}").apply { mkdirs() }.absolutePath

    @Test
    fun `external api client end to end auth job execution signed download rotation revocation rate limit quota and zero dollar spending`() = testApplication {
        var fakeClockMs = 1_720_000_000_000L
        val upstreamCalls = mutableListOf<String>()
        val fakeUpstream = object : UpstreamAiDispatcher {
            override fun invokeGeminiText(apiKey: String, modelId: String, prompt: String): Result<String> {
                upstreamCalls += "$modelId:$prompt"
                return Result.success("""{"candidates":[{"content":{"parts":[{"text":"Verified Gemini response for: ${prompt.take(60)}"}]}}]}""")
            }

            override fun invokeVideoProvider(endpointUrl: String, apiKey: String, prompt: String): Result<String> {
                upstreamCalls += "video:$prompt"
                return Result.success("""{"operationName":"operations/veo-real-101","status":"SUCCEEDED"}""")
            }
        }

        val storageDir = File(testTempStorageDir())
        val config = ServerConfig(
            accessTokenTtlSeconds = 600L,
            refreshTokenTtlSeconds = 3600L,
            geminiApiKey = "test-gemini-upstream-key",
            videoProviderUrl = "https://video.example.internal/v1/generate",
            videoProviderKey = "test-video-upstream-key",
            localStorageDir = storageDir,
            ipRateLimitPerMinute = 100,
            userRateLimitPerMinute = 100,
            appRateLimitPerMinute = 5,
            endpointRateLimitPerMinute = 100,
            ownerBootstrapSecret = "test-factory-bootstrap-secret",
        )
        val store = GatewayBackendStore(config = config, clockEpochMs = { fakeClockMs }, clearExistingData = true)
        val rateLimiter = MultiDimensionRateLimiter(
            ipLimitPerMinute = 100,
            userLimitPerMinute = 100,
            defaultAppLimitPerMinute = 5,
            endpointLimitPerMinute = 100,
            nowProvider = { fakeClockMs },
        )
        val platform = DeveloperPlatformService(config, store, rateLimiter)
        val jobs = JobAndAiExecutionService(config, store, platform, fakeUpstream)
        val factory = AiFactoryService(store, platform)

        application {
            afrinaModule(
                config = config,
                store = store,
                rateLimiter = rateLimiter,
                platformService = platform,
                jobAndAiService = jobs,
                factoryService = factory,
            )
        }

        // 1. Bootstrap Founder & login
        assertEquals(
            HttpStatusCode.Created,
            client.post("/v1/auth/bootstrap-owner") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"founder@afrina.dev","displayName":"Founder","password":"FounderStrongPassword!123","bootstrapSecret":"test-factory-bootstrap-secret"}""")
            }.status,
        )
        val founderLogin = client.post("/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"founder@afrina.dev","password":"FounderStrongPassword!123"}""")
        }
        val founderToken = json.parseToJsonElement(founderLogin.bodyAsText()).jsonObject["data"]!!
            .jsonObject["accessToken"]!!.jsonPrimitive.content

        // 2. Register External Developer A & Developer B, then login to receive scoped JWTs
        val devARes = client.post("/v1/developers/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"dev-a@external.app","displayName":"Dev A","password":"DevAPassword!123","organizationName":"External App Co","editionTier":"PRO"}""")
        }
        assertEquals(HttpStatusCode.Created, devARes.status)
        val devAToken = json.parseToJsonElement(
            client.post("/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"dev-a@external.app","password":"DevAPassword!123"}""")
            }.bodyAsText()
        ).jsonObject["data"]!!.jsonObject["accessToken"]!!.jsonPrimitive.content

        val devBRes = client.post("/v1/developers/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"dev-b@other.app","displayName":"Dev B","password":"DevBPassword!123","organizationName":"Other Co","editionTier":"BASIC"}""")
        }
        assertEquals(HttpStatusCode.Created, devBRes.status)
        val devBToken = json.parseToJsonElement(
            client.post("/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"dev-b@other.app","password":"DevBPassword!123"}""")
            }.bodyAsText()
        ).jsonObject["data"]!!.jsonObject["accessToken"]!!.jsonPrimitive.content

        // 3. Developer A registers an external application with rateLimitPerMinute=5, dailyQuota=5
        val appCreateRes = client.post("/v1/apps") {
            header(HttpHeaders.Authorization, "Bearer $devAToken")
            contentType(ContentType.Application.Json)
            setBody("""{"appId":"ext-weather-app","name":"External Wellness App","allowedCapabilities":["TEXT_REASONING","CONTENT_GENERATION","AUDIO_TTS_STT","CLOUD_GENERATIVE_VIDEO"],"rateLimitPerMinute":5,"dailyQuota":5,"monthlyQuota":100}""")
        }
        assertEquals(HttpStatusCode.Created, appCreateRes.status)
        val appCreateJson = json.parseToJsonElement(appCreateRes.bodyAsText()).jsonObject["data"]!!.jsonObject
        val initialSecret = appCreateJson["initialCredential"]!!.jsonObject["clientSecret"]!!.jsonPrimitive.content
        val initialCredId = appCreateJson["initialCredential"]!!.jsonObject["credentialId"]!!.jsonPrimitive.content
        assertTrue(initialSecret.startsWith("$initialCredId.afkey_"))

        // 4. Unauthenticated / invalid API key calls fail 401
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.post("/v1/ai/chat") {
                contentType(ContentType.Application.Json)
                setBody("""{"prompt":"Hello"}""")
            }.status,
        )
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.post("/v1/ai/chat") {
                header("X-Afrina-Api-Key", "afkey_invalid_999999")
                contentType(ContentType.Application.Json)
                setBody("""{"prompt":"Hello"}""")
            }.status,
        )

        // 5. External app calls /v1/ai/chat using ONLY X-Afrina-Api-Key -> real job + signed download URL
        val chatRes = client.post("/v1/ai/chat") {
            header("X-Afrina-Api-Key", initialSecret)
            contentType(ContentType.Application.Json)
            setBody("""{"prompt":"Explain aerobic recovery scientifically","personaMode":"NAFAS","requestedContentRating":"RATING_12_PLUS"}""")
        }
        assertEquals(HttpStatusCode.Created, chatRes.status)
        val chatJob = json.parseToJsonElement(chatRes.bodyAsText()).jsonObject["data"]!!.jsonObject
        val chatJobId = chatJob["jobId"]!!.jsonPrimitive.content
        val signedUrl = chatJob["signedDownloadUrl"]!!.jsonPrimitive.content
        assertEquals("COMPLETED", chatJob["status"]!!.jsonPrimitive.content)
        assertEquals("gemini-server-proxy", chatJob["providerId"]!!.jsonPrimitive.content)
        assertTrue(upstreamCalls.any { it.contains("Explain aerobic recovery scientifically") })

        // 6. Poll job status & retrieve generated output via signed URL
        val pollRes = client.get("/v1/jobs/$chatJobId") {
            header("X-Afrina-Api-Key", initialSecret)
        }
        assertEquals(HttpStatusCode.OK, pollRes.status)

        val dlRes = client.get(signedUrl) {
            header("X-Afrina-Api-Key", initialSecret)
        }
        assertEquals(HttpStatusCode.OK, dlRes.status)
        assertTrue(dlRes.bodyAsText().contains("Verified Gemini response"))

        // Tampered signed token is rejected 403
        val tamperedRes = client.get("${signedUrl}tamper") {
            header("X-Afrina-Api-Key", initialSecret)
        }
        assertEquals(HttpStatusCode.Forbidden, tamperedRes.status)

        // Tenant B isolation: Dev B cannot view Dev A app, job, or download output
        assertEquals(
            HttpStatusCode.Forbidden,
            client.get("/v1/jobs/$chatJobId") {
                header(HttpHeaders.Authorization, "Bearer $devBToken")
            }.status,
        )
        assertEquals(
            HttpStatusCode.Forbidden,
            client.get("/v1/apps/ext-weather-app/usage") {
                header(HttpHeaders.Authorization, "Bearer $devBToken")
            }.status,
        )

        // 7. Key Rotation -> old key immediately stops working, new key works
        val rotateRes = client.post("/v1/apps/ext-weather-app/credentials/$initialCredId/rotate") {
            header(HttpHeaders.Authorization, "Bearer $devAToken")
        }
        assertEquals(HttpStatusCode.OK, rotateRes.status)
        val rotatedSecret = json.parseToJsonElement(rotateRes.bodyAsText()).jsonObject["data"]!!
            .jsonObject["clientSecret"]!!.jsonPrimitive.content

        assertEquals(
            HttpStatusCode.Unauthorized,
            client.post("/v1/ai/content") {
                header("X-Afrina-Api-Key", initialSecret)
                contentType(ContentType.Application.Json)
                setBody("""{"topic":"Persian Coffee","platform":"INSTAGRAM"}""")
            }.status,
        )

        // 8. Paid video blocked under $0.00 default cap -> requires explicit Founder approval -> single-use
        val blockedVideoRes = client.post("/v1/ai/video") {
            header("X-Afrina-Api-Key", rotatedSecret)
            contentType(ContentType.Application.Json)
            setBody("""{"prompt":"60s athletic highlight","durationSeconds":5}""")
        }
        assertEquals(HttpStatusCode.Forbidden, blockedVideoRes.status)

        val spendingAprRes = client.post("/v1/billing/approvals") {
            header(HttpHeaders.Authorization, "Bearer $founderToken")
            contentType(ContentType.Application.Json)
            setBody("""{"capability":"CLOUD_GENERATIVE_VIDEO","allowUnknownCost":true,"targetAppId":"ext-weather-app","ttlSeconds":300}""")
        }
        assertEquals(HttpStatusCode.Created, spendingAprRes.status)
        val approvalId = json.parseToJsonElement(spendingAprRes.bodyAsText()).jsonObject["data"]!!
            .jsonObject["approvalId"]!!.jsonPrimitive.content

        val paidVideoRes = client.post("/v1/ai/video") {
            header("X-Afrina-Api-Key", rotatedSecret)
            contentType(ContentType.Application.Json)
            setBody("""{"prompt":"60s athletic highlight","durationSeconds":5,"explicitBudgetApprovalId":"$approvalId"}""")
        }
        assertEquals(HttpStatusCode.Created, paidVideoRes.status)

        // Replay of consumed single-use approval fails 403
        assertEquals(
            HttpStatusCode.Forbidden,
            client.post("/v1/ai/video") {
                header("X-Afrina-Api-Key", rotatedSecret)
                contentType(ContentType.Application.Json)
                setBody("""{"prompt":"Second video attempt","durationSeconds":5,"explicitBudgetApprovalId":"$approvalId"}""")
            }.status,
        )

        // 9. Usage telemetry check & 3rd/4th calls hit app rate limit / daily quota cleanly
        val contentRes2 = client.post("/v1/ai/content") {
            header("X-Afrina-Api-Key", rotatedSecret)
            contentType(ContentType.Application.Json)
            setBody("""{"topic":"Herbal tea science","platform":"INSTAGRAM"}""")
        }
        assertEquals(HttpStatusCode.Created, contentRes2.status)

        // Now 3 jobs completed today (chat + paidVideo + content2) -> 4th hits rate limit or daily quota
        val quotaOrRateRes = client.post("/v1/ai/chat") {
            header("X-Afrina-Api-Key", rotatedSecret)
            contentType(ContentType.Application.Json)
            setBody("""{"prompt":"Fourth request"}""")
        }
        assertTrue(
            quotaOrRateRes.status == HttpStatusCode.TooManyRequests ||
                quotaOrRateRes.status == HttpStatusCode.Forbidden
        )

        val usageRes = client.get("/v1/apps/ext-weather-app/usage") {
            header(HttpHeaders.Authorization, "Bearer $devAToken")
        }
        assertEquals(HttpStatusCode.OK, usageRes.status)
        val usageData = json.parseToJsonElement(usageRes.bodyAsText()).jsonObject["data"]!!.jsonObject
        assertEquals(3, usageData["completedJobs"]!!.jsonPrimitive.int)

        // 10. Revoke credential manually -> verify cannot authenticate afterwards
        val credsList = client.get("/v1/apps/ext-weather-app/credentials") {
            header(HttpHeaders.Authorization, "Bearer $devAToken")
        }
        val activeCredId = json.parseToJsonElement(credsList.bodyAsText()).jsonObject["data"]!!
            .jsonArray.first { !it.jsonObject["revoked"]!!.jsonPrimitive.boolean }
            .jsonObject["credentialId"]!!.jsonPrimitive.content
        assertTrue(activeCredId != initialCredId)

        assertEquals(
            HttpStatusCode.OK,
            client.post("/v1/apps/ext-weather-app/credentials/$activeCredId/revoke") {
                header(HttpHeaders.Authorization, "Bearer $devAToken")
            }.status,
        )
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.post("/v1/ai/chat") {
                header("X-Afrina-Api-Key", rotatedSecret)
                contentType(ContentType.Application.Json)
                setBody("""{"prompt":"After revocation"}""")
            }.status,
        )
    }

    @Test
    fun `missing upstream api keys return honest 503 capability unavailable instead of fake output`() = testApplication {
        val storageDir = File(testTempStorageDir())
        val config = ServerConfig(
            geminiApiKey = "", // Missing key!
            localStorageDir = storageDir,
            ownerBootstrapSecret = "test-factory-bootstrap-secret",
        )
        val store = GatewayBackendStore(config = config, clearExistingData = true)
        val rateLimiter = MultiDimensionRateLimiter(100, 100, 100, 100)
        val platform = DeveloperPlatformService(config, store, rateLimiter)
        val jobs = JobAndAiExecutionService(config, store, platform)
        val factory = AiFactoryService(store, platform)

        application {
            afrinaModule(config = config, store = store, platformService = platform, jobAndAiService = jobs, factoryService = factory)
        }

        client.post("/v1/auth/bootstrap-owner") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"founder@afrina.dev","displayName":"Founder","password":"FounderStrongPassword!123","bootstrapSecret":"test-factory-bootstrap-secret"}""")
        }
        val founderLogin = client.post("/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"founder@afrina.dev","password":"FounderStrongPassword!123"}""")
        }
        val founderToken = json.parseToJsonElement(founderLogin.bodyAsText()).jsonObject["data"]!!
            .jsonObject["accessToken"]!!.jsonPrimitive.content

        val failRes = client.post("/v1/ai/chat") {
            header(HttpHeaders.Authorization, "Bearer $founderToken")
            contentType(ContentType.Application.Json)
            setBody("""{"prompt":"Hello without key"}""")
        }
        assertEquals(HttpStatusCode.ServiceUnavailable, failRes.status)
        val errCode = json.parseToJsonElement(failRes.bodyAsText()).jsonObject["error"]!!
            .jsonObject["code"]!!.jsonPrimitive.content
        assertEquals("CAPABILITY_UNAVAILABLE", errCode)
    }

    @Test
    fun `ai factory governance founder sovereignty 18 plus vs 12 plus ratings and enterprise isolated dev rollback`() = testApplication {
        val storageDir = File(testTempStorageDir())
        val fakeUpstream = object : UpstreamAiDispatcher {
            override fun invokeGeminiText(apiKey: String, modelId: String, prompt: String): Result<String> =
                Result.success("""{"candidates":[{"content":{"parts":[{"text":"OK"}]}}]}""")
            override fun invokeVideoProvider(endpointUrl: String, apiKey: String, prompt: String): Result<String> =
                Result.success("""{"status":"OK"}""")
        }
        val config = ServerConfig(
            geminiApiKey = "test-gemini-upstream-key",
            localStorageDir = storageDir,
            ownerBootstrapSecret = "test-factory-bootstrap-secret",
        )
        val store = GatewayBackendStore(config = config, clearExistingData = true)
        val rateLimiter = MultiDimensionRateLimiter(100, 100, 100, 100)
        val platform = DeveloperPlatformService(config, store, rateLimiter)
        val jobs = JobAndAiExecutionService(config, store, platform, fakeUpstream)
        val factory = AiFactoryService(store, platform)

        application {
            afrinaModule(config = config, store = store, platformService = platform, jobAndAiService = jobs, factoryService = factory)
        }

        // Bootstrap Founder (FOUNDER_MASTER, 18+)
        client.post("/v1/auth/bootstrap-owner") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"founder@afrina.dev","displayName":"Founder","password":"FounderStrongPassword!123","bootstrapSecret":"test-factory-bootstrap-secret"}""")
        }
        val founderLogin = client.post("/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"founder@afrina.dev","password":"FounderStrongPassword!123"}""")
        }
        val founderToken = json.parseToJsonElement(founderLogin.bodyAsText()).jsonObject["data"]!!
            .jsonObject["accessToken"]!!.jsonPrimitive.content

        // Founder can use 18+ scientific sexology educational rating
        val founderAdultRes = client.post("/v1/ai/chat") {
            header(HttpHeaders.Authorization, "Bearer $founderToken")
            contentType(ContentType.Application.Json)
            setBody("""{"prompt":"Scientific sexual health guide","requestedContentRating":"RATING_18_PLUS"}""")
        }
        assertEquals(HttpStatusCode.Created, founderAdultRes.status)

        // Founder uses AFRINA AI FACTORY to spawn an isolated ENTERPRISE customer edition & a PRO customer edition
        val entOrderRes = client.post("/v1/factory/orders") {
            header(HttpHeaders.Authorization, "Bearer $founderToken")
            contentType(ContentType.Application.Json)
            setBody("""{"customerEmail":"cto@shopco.com","customerPassword":"EnterprisePassword!123","brandName":"ShopCo AI","assistantName":"Nafas ShopCo","editionTier":"ENTERPRISE","requirementBrief":"E-commerce assistant & client web engineering","deliverables":["ANDROID_APK","ENTERPRISE_SUITE","DOCS_GUIDE"],"founderConfirmed":true}""")
        }
        assertEquals(HttpStatusCode.Created, entOrderRes.status)
        val entOrderData = json.parseToJsonElement(entOrderRes.bodyAsText()).jsonObject["data"]!!.jsonObject
        val entProfile = entOrderData["tenantProfile"]!!.jsonObject
        assertEquals("ENTERPRISE", entProfile["editionTier"]!!.jsonPrimitive.content)
        assertEquals("RATING_12_PLUS", entProfile["maxContentRating"]!!.jsonPrimitive.content)
        assertFalse(entProfile["canModifyAfrinaCore"]!!.jsonPrimitive.boolean)
        assertFalse(entProfile["canCreateEcosystemAi"]!!.jsonPrimitive.boolean)
        assertTrue(entProfile["canDevelopClientProjects"]!!.jsonPrimitive.boolean)

        val proOrderRes = client.post("/v1/factory/orders") {
            header(HttpHeaders.Authorization, "Bearer $founderToken")
            contentType(ContentType.Application.Json)
            setBody("""{"customerEmail":"creator@pro.com","customerPassword":"ProUserPassword!123","brandName":"ProCreator","editionTier":"PRO","requirementBrief":"Pro content creation","founderConfirmed":true}""")
        }
        assertEquals(HttpStatusCode.Created, proOrderRes.status)

        // Login as Enterprise user and Pro user
        val entToken = json.parseToJsonElement(
            client.post("/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"cto@shopco.com","password":"EnterprisePassword!123"}""")
            }.bodyAsText()
        ).jsonObject["data"]!!.jsonObject["accessToken"]!!.jsonPrimitive.content

        val proToken = json.parseToJsonElement(
            client.post("/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody("""{"email":"creator@pro.com","password":"ProUserPassword!123"}""")
            }.bodyAsText()
        ).jsonObject["data"]!!.jsonObject["accessToken"]!!.jsonPrimitive.content

        // 12+ ceiling strictly enforced for ENTERPRISE and PRO (16+ / 18+ blocked with 403!)
        assertEquals(
            HttpStatusCode.Forbidden,
            client.post("/v1/ai/chat") {
                header(HttpHeaders.Authorization, "Bearer $entToken")
                contentType(ContentType.Application.Json)
                setBody("""{"prompt":"Adult test","requestedContentRating":"RATING_18_PLUS"}""")
            }.status,
        )
        assertEquals(
            HttpStatusCode.Forbidden,
            client.post("/v1/ai/chat") {
                header(HttpHeaders.Authorization, "Bearer $proToken")
                contentType(ContentType.Application.Json)
                setBody("""{"prompt":"16 plus test","requestedContentRating":"RATING_16_PLUS"}""")
            }.status,
        )

        // Enterprise & Pro CANNOT access AI Factory or AFRINA Core mutation endpoints
        assertEquals(
            HttpStatusCode.Forbidden,
            client.post("/v1/factory/orders") {
                header(HttpHeaders.Authorization, "Bearer $entToken")
                contentType(ContentType.Application.Json)
                setBody("""{"customerEmail":"rogue@x.com","customerPassword":"RoguePassword!123","brandName":"Rogue","editionTier":"BASIC","requirementBrief":"Unauthorized","founderConfirmed":true}""")
            }.status,
        )
        assertEquals(
            HttpStatusCode.Forbidden,
            client.post("/v1/founder/core/changes") {
                header(HttpHeaders.Authorization, "Bearer $entToken")
                contentType(ContentType.Application.Json)
                setBody("""{"targetModulePath":"app/core/security","changeSummary":"Bypass","patchNotes":"patch","founderConfirmed":true}""")
            }.status,
        )
        val proClientDevAttempt = client.post("/v1/client-dev/projects") {
            header(HttpHeaders.Authorization, "Bearer $proToken")
            contentType(ContentType.Application.Json)
            setBody("""{"projectName":"Pro Shop","projectKind":"ECOMMERCE_STORE","repositorySlug":"pro/shop","employerApproved":true}""")
        }
        assertEquals(HttpStatusCode.Forbidden, proClientDevAttempt.status)

        // Enterprise CAN develop isolated e-commerce website, record revisions, and rollback!
        val clientProjectRes = client.post("/v1/client-dev/projects") {
            header(HttpHeaders.Authorization, "Bearer $entToken")
            contentType(ContentType.Application.Json)
            setBody("""{"projectName":"ShopCo Storefront","projectKind":"ECOMMERCE_STORE","repositorySlug":"shopco/storefront-web","employerApproved":true}""")
        }
        assertEquals(HttpStatusCode.Created, clientProjectRes.status)
        val clientProjectId = json.parseToJsonElement(clientProjectRes.bodyAsText()).jsonObject["data"]!!
            .jsonObject["projectId"]!!.jsonPrimitive.content

        val rev1Res = client.post("/v1/client-dev/projects/$clientProjectId/changes") {
            header(HttpHeaders.Authorization, "Bearer $entToken")
            contentType(ContentType.Application.Json)
            setBody("""{"targetFilePath":"src/checkout/CartService.ts","changeType":"STORE_SETUP","summary":"Implement checkout cart calculation","contentSnapshot":"export const cart = 1;","employerApproved":true}""")
        }
        assertEquals(HttpStatusCode.Created, rev1Res.status)
        val rev1Id = json.parseToJsonElement(rev1Res.bodyAsText()).jsonObject["data"]!!
            .jsonObject["revisionId"]!!.jsonPrimitive.content

        val rev2Res = client.post("/v1/client-dev/projects/$clientProjectId/changes") {
            header(HttpHeaders.Authorization, "Bearer $entToken")
            contentType(ContentType.Application.Json)
            setBody("""{"targetFilePath":"src/checkout/CartService.ts","changeType":"BUG_FIX","summary":"Fix tax rounding bug","contentSnapshot":"export const cart = 2;","employerApproved":true}""")
        }
        assertEquals(HttpStatusCode.Created, rev2Res.status)

        // Enterprise targeting AFRINA core inside a client change request is BLOCKED!
        assertEquals(
            HttpStatusCode.Forbidden,
            client.post("/v1/client-dev/projects/$clientProjectId/changes") {
                header(HttpHeaders.Authorization, "Bearer $entToken")
                contentType(ContentType.Application.Json)
                setBody("""{"targetFilePath":"afrina-core/EditionGovernancePolicy.kt","changeType":"BUG_FIX","summary":"Tamper","contentSnapshot":"x","employerApproved":true}""")
            }.status,
        )

        // Rollback client code to v1
        val rollbackRes = client.post("/v1/client-dev/projects/$clientProjectId/rollback/$rev1Id") {
            header(HttpHeaders.Authorization, "Bearer $entToken")
            contentType(ContentType.Application.Json)
            setBody("""{"employerApproved":true}""")
        }
        assertEquals(HttpStatusCode.OK, rollbackRes.status)
        assertEquals(3, json.parseToJsonElement(rollbackRes.bodyAsText()).jsonObject["data"]!!.jsonObject["versionNumber"]!!.jsonPrimitive.int)

        // Founder core change history & rollback works exclusively for FOUNDER_MASTER
        val coreRev1 = client.post("/v1/founder/core/changes") {
            header(HttpHeaders.Authorization, "Bearer $founderToken")
            contentType(ContentType.Application.Json)
            setBody("""{"targetModulePath":"core/nafas/NafasSpecialistCoordinator.kt","changeSummary":"Add safety check","patchNotes":"diff","founderConfirmed":true}""")
        }
        assertEquals(HttpStatusCode.Created, coreRev1.status)
        val coreRev1Id = json.parseToJsonElement(coreRev1.bodyAsText()).jsonObject["data"]!!
            .jsonObject["revisionId"]!!.jsonPrimitive.content

        val coreRollback = client.post("/v1/founder/core/rollback/$coreRev1Id") {
            header(HttpHeaders.Authorization, "Bearer $founderToken")
            contentType(ContentType.Application.Json)
            setBody("""{"founderConfirmed":true}""")
        }
        assertEquals(HttpStatusCode.OK, coreRollback.status)
    }
}
