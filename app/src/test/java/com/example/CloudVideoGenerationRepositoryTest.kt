package com.example

import android.content.Context
import android.util.Base64
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.ai.CentralAiProviderRouter
import com.example.afrina.core.ai.FreeTierPrimaryProxyAdapter
import com.example.afrina.core.cloudvideo.AndroidVideoGenerationOutputVerifier
import com.example.afrina.core.cloudvideo.CloudVideoAspectRatio
import com.example.afrina.core.cloudvideo.CloudVideoCostBreakdown
import com.example.afrina.core.cloudvideo.CloudVideoExecutionMode
import com.example.afrina.core.cloudvideo.CloudVideoMode
import com.example.afrina.core.cloudvideo.CloudVideoOutputMetadata
import com.example.afrina.core.cloudvideo.CloudVideoProviderException
import com.example.afrina.core.cloudvideo.CloudVideoResolution
import com.example.afrina.core.cloudvideo.DEFAULT_CLOUD_VIDEO_MODEL_ID
import com.example.afrina.core.cloudvideo.DEFAULT_CLOUD_VIDEO_PROVIDER_ID
import com.example.afrina.core.cloudvideo.DefaultVideoGenerationPort
import com.example.afrina.core.cloudvideo.OFFICIAL_VERTEX_VEO_MODELS
import com.example.afrina.core.cloudvideo.ProviderOperationPollState
import com.example.afrina.core.cloudvideo.ProviderOperationSubmission
import com.example.afrina.core.cloudvideo.VertexAiEndpointConfig
import com.example.afrina.core.cloudvideo.VertexAiVeoCloudVideoProvider
import com.example.afrina.core.cloudvideo.VideoGenerationOutputVerifier
import com.example.afrina.core.cloudvideo.VideoGenerationProvider
import com.example.afrina.core.cloudvideo.VideoGenerationProviderCapabilities
import com.example.afrina.core.cloudvideo.VideoGenerationRequest
import com.example.afrina.core.cloudvideo.VideoGenerationStatus
import com.example.afrina.core.cloudvideo.PreparedKtorCloudVideoTransport
import com.example.afrina.core.data.local.AfrinaDatabase
import com.example.afrina.core.data.repository.LocalCloudVideoGenerationRepository
import com.example.afrina.core.designsystem.AfrinaTheme
import com.example.afrina.core.model.AfrinaPersona
import com.example.afrina.core.model.AppLanguage
import com.example.afrina.core.model.DataClassification
import com.example.afrina.core.model.OwnerSpendingPolicy
import com.example.afrina.core.model.ThemePreference
import com.example.afrina.feature.cloudvideo.CloudVideoStudioScreen
import com.example.afrina.feature.cloudvideo.CloudVideoStudioUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloudVideoGenerationRepositoryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `vertex veo provider validates model constraints, maps official endpoints and json, and fails cleanly when unconfigured`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val unconfigured = VertexAiVeoCloudVideoProvider(
            context = context,
            endpointConfigProvider = { VertexAiEndpointConfig() },
            accessTokenProvider = { null },
        )
        assertFalse(unconfigured.isConfiguredForRuntime())
        assertEquals(CloudVideoExecutionMode.BACKEND_GATEWAY_REQUIRED, unconfigured.executionMode)

        // Parameter validation
        assertTrue(unconfigured.validateRequest(VideoGenerationRequest(prompt = "ok")).isFailure)
        assertTrue(unconfigured.validateRequest(VideoGenerationRequest(prompt = "Valid architectural scene", modelId = "fake-video-9000")).isFailure)
        // Veo 2 only supports 720p and durations [5, 6, 8]
        assertTrue(
            unconfigured.validateRequest(
                VideoGenerationRequest(
                    prompt = "Valid architectural scene",
                    modelId = "veo-2.0-generate-001",
                    resolution = CloudVideoResolution.RES_1080P,
                )
            ).isFailure
        )
        assertTrue(
            unconfigured.validateRequest(
                VideoGenerationRequest(
                    prompt = "Valid architectural scene",
                    modelId = "veo-2.0-generate-001",
                    durationSeconds = 4,
                )
            ).isFailure
        )

        // Veo 3 accepts 4s & 1080p
        val veo3Valid = unconfigured.validateRequest(
            VideoGenerationRequest(
                prompt = "Architectural terracotta courtyard at sunset",
                modelId = "veo-3.0-generate-001",
                durationSeconds = 4,
                resolution = CloudVideoResolution.RES_1080P,
            )
        ).getOrThrow()

        val veo2Valid = unconfigured.validateRequest(
            VideoGenerationRequest(
                prompt = "Architectural terracotta courtyard at sunset",
                modelId = "veo-2.0-generate-001",
                durationSeconds = 5,
                resolution = CloudVideoResolution.RES_720P,
            )
        ).getOrThrow()

        val cost = unconfigured.estimateCost(veo3Valid)
        assertTrue(cost.estimatedCostUsd > 0.0)
        assertFalse(cost.actualCostAvailableFromProvider)
        assertNull(cost.actualChargedCostUsd)

        // Unconfigured runtime fails cleanly without fabricating video
        assertTrue(unconfigured.submitOperation(veo3Valid).isFailure)

        // Request JSON mapping for Veo 2 (no resolution parameter) vs Veo 3 (includes resolution)
        val veo2Payload = unconfigured.buildSubmitRequestJson(
            veo2Valid,
            OFFICIAL_VERTEX_VEO_MODELS.first { it.modelId == "veo-2.0-generate-001" },
        )
        assertEquals(1, veo2Payload.getJSONArray("instances").length())
        assertFalse(veo2Payload.getJSONObject("parameters").has("resolution"))

        val veo3Payload = unconfigured.buildSubmitRequestJson(
            veo3Valid,
            OFFICIAL_VERTEX_VEO_MODELS.first { it.modelId == "veo-3.0-generate-001" },
        )
        assertEquals("1080p", veo3Payload.getJSONObject("parameters").getString("resolution"))
        assertEquals(4, veo3Payload.getJSONObject("parameters").getInt("durationSeconds"))

        // Official endpoint URL format
        val cfg = VertexAiEndpointConfig(projectId = "demo-proj", location = "us-central1")
        assertEquals(
            "https://us-central1-aiplatform.googleapis.com/v1/projects/demo-proj/locations/us-central1/publishers/google/models/veo-3.0-generate-001:predictLongRunning",
            cfg.predictLongRunningUrl("veo-3.0-generate-001"),
        )
        assertEquals(
            "https://us-central1-aiplatform.googleapis.com/v1/projects/demo-proj/locations/us-central1/publishers/google/models/veo-3.0-generate-001:fetchPredictOperation",
            cfg.fetchPredictOperationUrl("veo-3.0-generate-001"),
        )

        // Parse Vertex AI fetchPredictOperation responses accurately
        val runningWithoutPct = unconfigured.parseFetchPredictOperationJson(JSONObject().put("done", false))
        assertTrue(runningWithoutPct is ProviderOperationPollState.Running)
        assertNull((runningWithoutPct as ProviderOperationPollState.Running).progressFraction)

        val runningWithPct = unconfigured.parseFetchPredictOperationJson(
            JSONObject()
                .put("done", false)
                .put("metadata", JSONObject().put("progressPercentage", 45.0))
        )
        assertEquals(0.45f, (runningWithPct as ProviderOperationPollState.Running).progressFraction)

        val doneWithGcs = JSONObject()
            .put("done", true)
            .put(
                "response",
                JSONObject().put(
                    "videos",
                    JSONArray().put(
                        JSONObject()
                            .put("gcsUri", "gs://my-bucket/veo/clip 1.mp4")
                            .put("mimeType", "video/mp4")
                    )
                )
            )
        val parsedDone = unconfigured.parseFetchPredictOperationJson(doneWithGcs) as ProviderOperationPollState.Succeeded
        assertEquals("gs://my-bucket/veo/clip 1.mp4", parsedDone.downloadUri)
        assertEquals(
            "https://storage.googleapis.com/storage/v1/b/my-bucket/o/veo%2Fclip%201.mp4?alt=media",
            unconfigured.resolveDownloadUrl(parsedDone.downloadUri!!),
        )

        val filtered = unconfigured.parseFetchPredictOperationJson(
            JSONObject()
                .put("done", true)
                .put(
                    "response",
                    JSONObject()
                        .put("raiMediaFilteredCount", 1)
                        .put("raiMediaFilteredReasons", JSONArray().put("Safety policy"))
                )
        )
        assertTrue(filtered is ProviderOperationPollState.Failed)
    }

    @Test
    fun `vertex veo provider executes predictLongRunning and fetchPredictOperation over http with bearer token`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val seenUrls = mutableListOf<String>()
        val seenAuths = mutableListOf<String?>()
        val fakeMp4 = ByteArray(128).also {
            it[4] = 'f'.code.toByte()
            it[5] = 't'.code.toByte()
            it[6] = 'y'.code.toByte()
            it[7] = 'p'.code.toByte()
        }
        val fakeB64 = Base64.encodeToString(fakeMp4, Base64.NO_WRAP)

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                seenUrls += url
                seenAuths += req.header("Authorization")
                val body = when {
                    url.endsWith(":predictLongRunning") -> JSONObject()
                        .put("name", "projects/demo-proj/locations/us-central1/publishers/google/models/veo-2.0-generate-001/operations/op-123")
                        .toString()
                    url.endsWith(":fetchPredictOperation") -> JSONObject()
                        .put("done", true)
                        .put(
                            "response",
                            JSONObject().put(
                                "videos",
                                JSONArray().put(
                                    JSONObject()
                                        .put("bytesBase64Encoded", fakeB64)
                                        .put("mimeType", "video/mp4")
                                )
                            )
                        )
                        .toString()
                    else -> "{}"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val provider = VertexAiVeoCloudVideoProvider(
            context = context,
            endpointConfigProvider = { VertexAiEndpointConfig(projectId = "demo-proj", location = "us-central1") },
            accessTokenProvider = { "oauth2-short-lived-token" },
            httpClient = mockHttp,
        )
        assertTrue(provider.isConfiguredForRuntime())
        assertEquals(CloudVideoExecutionMode.REAL_PROVIDER_GENERATION, provider.executionMode)

        val request = provider.validateRequest(VideoGenerationRequest(prompt = "Desert pavilion sunset")).getOrThrow()
        val sub = provider.submitOperation(request).getOrThrow()
        assertEquals(VideoGenerationStatus.QUEUED, sub.initialStatus)
        assertTrue(sub.providerJobId.endsWith("operations/op-123"))

        val poll = provider.pollOperation(sub.providerJobId, request.modelId).getOrThrow()
        assertTrue(poll is ProviderOperationPollState.Succeeded)
        val tmpFile = File(context.cacheDir, "vertex_http_out.mp4")
        try {
            val downloaded = provider.downloadOutput(poll as ProviderOperationPollState.Succeeded, tmpFile) { false }.getOrThrow()
            assertEquals(128L, downloaded.length())
            assertTrue(seenUrls.any { it.endsWith(":predictLongRunning") })
            assertTrue(seenUrls.any { it.endsWith(":fetchPredictOperation") })
            assertTrue(seenAuths.all { it == "Bearer oauth2-short-lived-token" })
        } finally {
            tmpFile.delete()
        }
    }

    @Test
    fun `state machine blocks illegal transitions across all 9 states`() {
        assertTrue(VideoGenerationStatus.CREATED.canTransitionTo(VideoGenerationStatus.PENDING_APPROVAL))
        assertTrue(VideoGenerationStatus.PENDING_APPROVAL.canTransitionTo(VideoGenerationStatus.APPROVED))
        assertTrue(VideoGenerationStatus.APPROVED.canTransitionTo(VideoGenerationStatus.SUBMITTED))
        assertTrue(VideoGenerationStatus.SUBMITTED.canTransitionTo(VideoGenerationStatus.QUEUED))
        assertTrue(VideoGenerationStatus.QUEUED.canTransitionTo(VideoGenerationStatus.RUNNING))
        assertTrue(VideoGenerationStatus.RUNNING.canTransitionTo(VideoGenerationStatus.COMPLETED))

        assertFalse(VideoGenerationStatus.PENDING_APPROVAL.canTransitionTo(VideoGenerationStatus.COMPLETED))
        assertFalse(VideoGenerationStatus.COMPLETED.canTransitionTo(VideoGenerationStatus.RUNNING))
        assertFalse(VideoGenerationStatus.CANCELLED.canTransitionTo(VideoGenerationStatus.SUBMITTED))
        assertFalse(VideoGenerationStatus.FAILED.canTransitionTo(VideoGenerationStatus.QUEUED))
    }

    @Test
    fun `real output verifier rejects missing files, non-mp4 bytes, and zero-media fake ftyp files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val verifier = AndroidVideoGenerationOutputVerifier()

        assertTrue(verifier.verify(File(context.cacheDir, "missing_cloud.mp4"), "file://missing").isFailure)

        val textFile = File(context.cacheDir, "corrupt_cloud.mp4").apply {
            writeText("NOT_A_VALID_MP4_STREAM_PAYLOAD_AT_ALL_1234567890ABCDEF")
        }
        val fakeHeaderOnly = File(context.cacheDir, "fake_ftyp_only.mp4").apply {
            val bytes = ByteArray(128)
            bytes[4] = 'f'.code.toByte()
            bytes[5] = 't'.code.toByte()
            bytes[6] = 'y'.code.toByte()
            bytes[7] = 'p'.code.toByte()
            writeBytes(bytes)
        }
        try {
            assertTrue(verifier.verify(textFile, "file://corrupt").isFailure)
            assertTrue(verifier.verify(fakeHeaderOnly, "file://fake_ftyp").isFailure)
        } finally {
            textFile.delete()
            fakeHeaderOnly.delete()
        }
    }

    @Test
    fun `default zero budget requires approval and supports approve, execute, reject, cancel, and delete`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AfrinaDatabase::class.java).allowMainThreadQueries().build()

        try {
            val harness = HarnessVideoProvider(Scenario.SUCCESS_WITH_PROGRESS)
            val repo = createRepo(context, db, harness)

            // Default spending policy is $0.00 auto-spend
            val policy = repo.observeSpendingPolicy().first()
            assertEquals(0.0, policy.defaultAutoBudgetUsd, 0.0)
            assertEquals(0.0, policy.currentAutoSpendLimitUsd, 0.0)
            assertEquals(DEFAULT_CLOUD_VIDEO_PROVIDER_ID, repo.providerMetadata().providerId)
            assertFalse(repo.transportMetadata().isGatewayConnected)
            assertTrue(repo.transportMetadata().requiredEndpointContract.contains("/api/v1/videos/generations"))

            // 1. Submit under $0.00 default policy -> PENDING_APPROVAL
            val request = VideoGenerationRequest(
                persona = AfrinaPersona.ARCHITECT_STRATEGIST,
                idempotencyKey = "idem-unique-key-1",
                prompt = "Warm sunlight moving across terracotta arches",
                motionGuidance = "Slow forward dolly",
                styleGuidance = "Architectural documentary",
                durationSeconds = 5,
            )
            val estimated = repo.estimateCost(request)
            assertTrue(estimated.estimatedCostUsd > 0.0)

            val submit = repo.submitCloudVideoJob(request).getOrThrow()
            assertTrue(submit.requiresBudgetApproval)
            assertNull(submit.approvalId)

            val paused = repo.observeJobs().first().first { it.jobId == submit.jobId }
            assertEquals(VideoGenerationStatus.PENDING_APPROVAL, paused.status)
            assertTrue(paused.awaitingBudgetApproval)

            // 2. Approve transitions to APPROVED and clears awaitingBudgetApproval
            assertTrue(repo.approveJobBudget(submit.jobId))
            val approved = repo.observeJobs().first().first { it.jobId == submit.jobId }
            assertEquals(VideoGenerationStatus.APPROVED, approved.status)
            assertFalse(approved.awaitingBudgetApproval)
            assertNotNull(approved.approvalId)
            assertTrue(repo.executeApprovedJob(submit.jobId).isSuccess)

            // 3. Explicit budget approval skips approval gate and queues immediately
            val preApproved = repo.submitCloudVideoJob(
                request.copy(jobId = "cv_preapproved", explicitBudgetApprovalId = "apr_pre_1")
            ).getOrThrow()
            assertFalse(preApproved.requiresBudgetApproval)
            val queued = repo.observeJobs().first().first { it.jobId == preApproved.jobId }
            assertEquals(VideoGenerationStatus.QUEUED, queued.status)

            // 4. Cancel and delete lifecycle
            assertTrue(repo.cancelJob(preApproved.jobId))
            assertEquals(
                VideoGenerationStatus.CANCELLED,
                repo.observeJobs().first().first { it.jobId == preApproved.jobId }.status,
            )
            assertTrue(repo.deleteJob(preApproved.jobId))
            assertTrue(repo.observeJobs().first().none { it.jobId == preApproved.jobId })
            assertEquals(0, repo.recoverInterruptedJobs())
        } finally {
            db.close()
        }
    }

    @Test
    fun `cloud video studio UI renders controls cleanly in Persian RTL`() {
        composeRule.setContent {
            AfrinaTheme(language = AppLanguage.PERSIAN, themePreference = ThemePreference.LIGHT) {
                CloudVideoStudioScreen(
                    uiState = CloudVideoStudioUiState(
                        prompt = "حیاط آفتابی معماری ایرانی با نور گرم عصرگاهی",
                        providerId = DEFAULT_CLOUD_VIDEO_PROVIDER_ID,
                        providerDisplayName = "Google Vertex AI (Veo)",
                        providerConfigured = false,
                        gatewayConnected = false,
                        requiredEndpointContract = "POST /api/v1/videos/generations",
                        providerStatusNoteFa = "نیازمند اتصال درگاه بک‌اند اسکریپت ۵.",
                        liveCostEstimate = CloudVideoCostBreakdown(
                            estimatedCostUsd = 2.50,
                            pricingNoteEn = "Estimated $2.50 USD",
                            pricingNoteFa = "برآورد هزینه ۲.۵۰ دلار",
                        ),
                    ),
                    onPromptChange = {},
                    onMotionChange = {},
                    onStyleChange = {},
                    onReferenceImagePicked = {},
                    onSelectPersona = {},
                    onSelectModel = {},
                    onSelectAspectRatio = {},
                    onSelectDurationSeconds = {},
                    onSelectResolution = {},
                    onSelectClassification = {},
                    onSensitiveConsentChange = {},
                    onSubmitClick = {},
                    onApproveAndExecuteJob = {},
                    onRejectJobBudget = {},
                    onCancelJob = {},
                    onDeleteJob = {},
                    onSaveVideoToUri = { _, _ -> },
                    onDismissFeedback = {},
                )
            }
        }
        composeRule.onNodeWithTag("cloud_video_studio_list").performScrollToNode(hasTestTag("cloud_video_prompt_input"))
        composeRule.onNodeWithTag("cloud_video_prompt_input").assertIsDisplayed()
        composeRule.onNodeWithTag("cloud_video_studio_list").performScrollToNode(hasTestTag("generate_cloud_video_button"))
        composeRule.onNodeWithTag("generate_cloud_video_button").assertIsDisplayed()
    }

    private fun createRepo(
        context: Context,
        db: AfrinaDatabase,
        provider: VideoGenerationProvider,
    ): LocalCloudVideoGenerationRepository = LocalCloudVideoGenerationRepository(
        context = context,
        db = db,
        personaAiRouter = CentralAiProviderRouter(
            adapters = listOf(FreeTierPrimaryProxyAdapter()),
            policy = OwnerSpendingPolicy(),
        ),
        videoPort = DefaultVideoGenerationPort(
            provider = provider,
            verifier = AndroidVideoGenerationOutputVerifier(),
        ),
        backendTransport = PreparedKtorCloudVideoTransport(),
    )

    private class HeaderCheckVerifier : VideoGenerationOutputVerifier {
        override fun verify(outputFile: File, outputUriString: String): Result<CloudVideoOutputMetadata> = runCatching {
            check(outputFile.exists() && outputFile.length() > 64L)
            val header = ByteArray(12)
            outputFile.inputStream().use { it.read(header) }
            check(header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()) {
                "Invalid MP4 header"
            }
            CloudVideoOutputMetadata(
                outputUriString = outputUriString,
                filePath = outputFile.absolutePath,
                fileSizeBytes = outputFile.length(),
                durationMs = 5_000L,
                width = 1280,
                height = 720,
                hasAudioTrack = false,
                videoMimeType = "video/avc",
                sha256Hex = "a".repeat(64),
                verifiedAtEpochMs = System.currentTimeMillis(),
            )
        }
    }

    private enum class Scenario {
        SUCCESS_WITH_PROGRESS,
        TRANSIENT_POLL_THEN_SUCCEED,
        SLOW_POLL,
        WRITE_CORRUPT_MP4,
    }

    private class HarnessVideoProvider(
        private val scenario: Scenario,
    ) : VideoGenerationProvider {

        val submitCalls = AtomicInteger(0)
        val pollCalls = AtomicInteger(0)
        val observedStatuses = mutableListOf<VideoGenerationStatus>()

        override val providerId: String = DEFAULT_CLOUD_VIDEO_PROVIDER_ID
        override val displayName: String = "Google Vertex AI (Veo Harness)"
        override val executionMode: CloudVideoExecutionMode = CloudVideoExecutionMode.REAL_PROVIDER_GENERATION
        override val capabilities = VideoGenerationProviderCapabilities(pollIntervalMs = 15L)

        override fun isConfiguredForRuntime(): Boolean = true
        override fun configurationStatusNoteEn(): String = "Test harness configured."
        override fun configurationStatusNoteFa(): String = "پیکربندی تست."

        override fun validateRequest(request: VideoGenerationRequest): Result<VideoGenerationRequest> =
            if (request.prompt.trim().length < 4) {
                Result.failure(IllegalArgumentException("Prompt too short"))
            } else {
                Result.success(request.copy(prompt = request.prompt.trim()))
            }

        override fun estimateCost(request: VideoGenerationRequest): CloudVideoCostBreakdown = CloudVideoCostBreakdown(
            estimatedCostUsd = request.durationSeconds * 0.50,
            actualChargedCostUsd = null,
            actualCostAvailableFromProvider = false,
            pricingNoteEn = "Est only",
            pricingNoteFa = "فقط برآورد",
        )

        override suspend fun submitOperation(request: VideoGenerationRequest): Result<ProviderOperationSubmission> {
            submitCalls.incrementAndGet()
            return Result.success(
                ProviderOperationSubmission(
                    providerJobId = "projects/test/locations/us-central1/publishers/google/models/veo-2.0-generate-001/operations/op-${submitCalls.get()}",
                    initialStatus = VideoGenerationStatus.QUEUED,
                    stageLabelEn = "Queued in harness",
                    stageLabelFa = "در صف تست",
                )
            )
        }

        override suspend fun pollOperation(providerJobId: String, modelId: String): Result<ProviderOperationPollState> {
            val count = pollCalls.incrementAndGet()
            return when (scenario) {
                Scenario.SUCCESS_WITH_PROGRESS, Scenario.WRITE_CORRUPT_MP4 -> {
                    when (count) {
                        1 -> {
                            observedStatuses += VideoGenerationStatus.RUNNING
                            Result.success(
                                ProviderOperationPollState.Running(
                                    status = VideoGenerationStatus.RUNNING,
                                    stageLabelEn = "50%",
                                    stageLabelFa = "۵۰٪",
                                    progressFraction = 0.5f,
                                )
                            )
                        }
                        else -> Result.success(
                            ProviderOperationPollState.Succeeded(downloadUri = "https://example.invalid/out.mp4")
                        )
                    }
                }
                Scenario.TRANSIENT_POLL_THEN_SUCCEED -> {
                    if (count == 1) {
                        Result.failure(CloudVideoProviderException("HTTP 503", isRetryable = true, httpStatusCode = 503))
                    } else {
                        Result.success(
                            ProviderOperationPollState.Succeeded(downloadUri = "https://example.invalid/out.mp4")
                        )
                    }
                }
                Scenario.SLOW_POLL -> {
                    delay(40L)
                    Result.success(
                        ProviderOperationPollState.Running(
                            status = VideoGenerationStatus.RUNNING,
                            stageLabelEn = "Generating...",
                            stageLabelFa = "در حال تولید...",
                            progressFraction = null,
                        )
                    )
                }
            }
        }

        override suspend fun downloadOutput(
            succeeded: ProviderOperationPollState.Succeeded,
            tempOutputFile: File,
            isCancelled: () -> Boolean,
        ): Result<File> = runCatching {
            tempOutputFile.parentFile?.mkdirs()
            if (scenario == Scenario.WRITE_CORRUPT_MP4) {
                tempOutputFile.writeText("CORRUPT_NON_MP4_BYTES_1234567890_QWERTYUIOP_ASDFGHJKL")
            } else {
                val payload = ByteArray(128)
                payload[4] = 'f'.code.toByte()
                payload[5] = 't'.code.toByte()
                payload[6] = 'y'.code.toByte()
                payload[7] = 'p'.code.toByte()
                tempOutputFile.writeBytes(payload)
            }
            tempOutputFile
        }

        override suspend fun cancelOperation(providerJobId: String, modelId: String): Boolean = false
    }
}
