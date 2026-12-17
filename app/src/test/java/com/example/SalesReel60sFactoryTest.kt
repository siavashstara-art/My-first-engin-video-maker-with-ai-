package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.authority.EmergencyControlCenter
import com.example.afrina.core.authority.SocialPlatform
import com.example.afrina.core.authority.UniversalAuthoritySystem
import com.example.afrina.core.data.local.AfrinaDatabase
import com.example.afrina.core.domain.VaultCryptoManager
import com.example.afrina.core.domain.VaultTransportSecretProvider
import com.example.afrina.core.domain.VideoCompositionRepository
import com.example.afrina.core.factory.AfrinaContentFactoryEngine
import com.example.afrina.core.factory.ContentDeliverableType
import com.example.afrina.core.factory.FactoryJobStatus
import com.example.afrina.core.factory.LicensedMediaDiscoveryClient
import com.example.afrina.core.factory.VoiceTextContentCommandParser
import com.example.afrina.core.gateway.FounderExecutionGateway
import com.example.afrina.core.social.AfrinaSocialHubEngine
import com.example.afrina.core.social.PublishingMode
import com.example.afrina.core.social.RealSocialPlatformTransport
import com.example.afrina.core.video.FrameRenderMath
import com.example.afrina.core.video.VideoCompositionJob
import com.example.afrina.core.video.VideoCompositionRequest
import com.example.afrina.core.video.VideoOrientation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SalesReel60sFactoryTest {

    private lateinit var context: Context
    private lateinit var db: AfrinaDatabase

    private class InMemoryVault : VaultCryptoManager, VaultTransportSecretProvider {
        private val secrets = linkedMapOf<String, String>()
        override fun isHardwareVaultAvailable(): Boolean = true
        override fun hasStoredCredential(alias: String): Boolean = secrets.containsKey(alias)
        override fun storeEncryptedCredential(alias: String, plaintext: String): Result<Unit> {
            secrets[alias] = plaintext
            return Result.success(Unit)
        }
        override fun readDecryptedCredentialMasked(alias: String): String? = secrets[alias]?.let { "***" }
        override fun deleteCredential(alias: String) {
            secrets.remove(alias)
        }
        override fun readCredentialForAuthorizedTransport(alias: String): String? = secrets[alias]
    }

    private class RecordingVideoRepository : VideoCompositionRepository {
        val submittedRequests = mutableListOf<VideoCompositionRequest>()
        private val jobs = MutableStateFlow<List<VideoCompositionJob>>(emptyList())

        override fun observeJobs(): Flow<List<VideoCompositionJob>> = jobs

        override suspend fun submitComposition(request: VideoCompositionRequest): Result<String> {
            submittedRequests += request
            return Result.success(request.jobId)
        }

        override suspend fun cancelJob(jobId: String): Boolean = true

        override suspend fun deleteJob(jobId: String): Boolean = true
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AfrinaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    private suspend fun createEngine(
        videoRepo: VideoCompositionRepository? = null,
        authenticateFounder: Boolean = true,
    ): Pair<AfrinaContentFactoryEngine, Pair<UniversalAuthoritySystem, EmergencyControlCenter>> {
        val vault = InMemoryVault()
        val gateway = FounderExecutionGateway(
            vaultCryptoManager = vault,
            vaultSecretProvider = vault,
            auditLogDao = db.auditLogDao(),
            approvalDao = db.approvalDao(),
        )
        if (authenticateFounder) {
            gateway.configureFounderPasscode("Founder#1234")
            gateway.authenticateWithFounderPasscode("Founder#1234").getOrThrow()
        }
        val uaps = UniversalAuthoritySystem(
            gateway = gateway,
            grantDao = db.uapsClientGrantDao(),
            uapsAuditDao = db.uapsAuditDao(),
            legacyAuditDao = db.auditLogDao(),
        )
        val emergency = EmergencyControlCenter(uaps = uaps)
        val socialHub = AfrinaSocialHubEngine(
            uaps = uaps,
            vaultCryptoManager = vault,
            transport = RealSocialPlatformTransport(vault),
            accountDao = db.socialAccountDao(),
            contentDao = db.socialContentItemDao(),
        )
        val engine = AfrinaContentFactoryEngine(
            uaps = uaps,
            emergencyControl = emergency,
            discoveryClient = LicensedMediaDiscoveryClient(vault),
            socialHubEngine = socialHub,
            videoCompositionRepository = videoRepo,
            assetDao = db.factoryMediaAssetDao(),
            jobDao = db.contentFactoryJobDao(),
            context = context,
        )
        engine.registerEmergencyHooks()
        return engine to (uaps to emergency)
    }

    @Test
    fun `voice and text parser routes 60 second sales prompts to SALES_REEL_60S`() {
        val faCmd = VoiceTextContentCommandParser.parse("یک ریلز فروش ۶۰ ثانیه‌ای برای پک قهوه تخصصی بساز")
        assertEquals(ContentDeliverableType.SALES_REEL_60S, faCmd.deliverableType)
        assertEquals(60, faCmd.targetDurationSeconds)
        assertEquals(SocialPlatform.INSTAGRAM, faCmd.targetPlatform)
        assertTrue(faCmd.toneDial >= 0.8f)

        val enCmd = VoiceTextContentCommandParser.parse("Create a 60s sales reel for wireless earbuds promo")
        assertEquals(ContentDeliverableType.SALES_REEL_60S, enCmd.deliverableType)
        assertEquals(60, enCmd.targetDurationSeconds)
    }

    @Test
    fun `createSalesReel60s produces exact 60s 5-scene sales funnel with timed SRT subtitles and 1440-frame portrait MP4 request`() = runTest {
        val videoRepo = RecordingVideoRepository()
        val (engine, authorities) = createEngine(videoRepo)
        val uaps = authorities.first

        val res = engine.createSalesReel60s(
            actor = uaps.currentFounderActor(),
            targetTenantId = "founder-primary",
            productOrServiceName = "ست مراقبت پوست گیاهی آفرینا",
            offerHighlight = "۳۰٪ تخفیف ویژه + ارسال رایگان امروز",
            callToAction = "کلمه «پوست» را دایرکت بفرست!",
            publishingMode = PublishingMode.APPROVAL,
        )

        assertTrue(res.isSuccess)
        val job = res.getOrThrow()
        assertEquals(ContentDeliverableType.SALES_REEL_60S, job.deliverableType)
        assertEquals(FactoryJobStatus.AWAITING_APPROVAL, job.status)

        val script = job.scriptPlan
        assertNotNull(script)
        assertEquals(5, script!!.scenes.size)
        assertEquals(60_000L, script.scenes.sumOf { it.durationMs })
        assertTrue(script.scenes.all { it.durationMs == 12_000L })
        assertTrue(script.scenes[3].narrationLineFa.contains("۳۰٪ تخفیف ویژه"))
        assertTrue(script.scenes[4].narrationLineFa.contains("کلمه «پوست» را دایرکت بفرست"))

        val loc = job.localization
        assertNotNull(loc)
        assertEquals(5, loc!!.subtitleCues.size)
        assertTrue(loc.subtitleSrt.contains("00:00:48,000 -->"))
        assertTrue(loc.subtitleWebVtt.startsWith("WEBVTT"))

        // Verify submitted VideoCompositionRequest covers the exact 60s (1,440 frames @ 24fps)
        assertEquals(1, videoRepo.submittedRequests.size)
        val vidReq = videoRepo.submittedRequests.first()
        assertEquals(VideoOrientation.PORTRAIT_720P, vidReq.orientation)
        assertEquals(5, vidReq.images.size)
        assertEquals(12_000L, vidReq.perImageDurationMs)
        val totalMs = FrameRenderMath.computeTotalDurationMs(vidReq.images.size, vidReq.perImageDurationMs)
        val totalFrames = FrameRenderMath.computeTotalFrames(totalMs, vidReq.fps)
        assertEquals(60_000L, totalMs)
        assertEquals(1440, totalFrames)
        assertTrue(vidReq.subtitleStyle.kineticCaptionsEnabled)
        assertEquals(5, vidReq.subtitleCues.size)

        // Verify storyboard PNGs were actually generated on disk
        val firstFile = File(vidReq.images.first().uriString.removePrefix("file://"))
        assertTrue(firstFile.exists() && firstFile.length() > 0L)
    }

    @Test
    fun `room persistence hydration preserves full 60s duration on restored SALES_REEL_60S jobs`() = runTest {
        val (engine, authorities) = createEngine(null)
        val uaps = authorities.first

        val created = engine.createSalesReel60s(
            actor = uaps.currentFounderActor(),
            targetTenantId = "founder-primary",
            productOrServiceName = "دوره آموزش برنامه‌نویسی اندروید",
            renderLocalMp4IfImagesPresent = false,
        ).getOrThrow()

        engine.hydrateFromDatabase()
        val restored = engine.getJob(created.jobId)
        assertNotNull(restored)
        assertEquals(ContentDeliverableType.SALES_REEL_60S, restored!!.deliverableType)
        assertEquals(5, restored.scriptPlan?.scenes?.size)
        assertEquals(60_000L, restored.scriptPlan?.scenes?.sumOf { it.durationMs })
    }
}
