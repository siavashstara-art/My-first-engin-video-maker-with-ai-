package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.video.AndroidVideoOutputVerifier
import com.example.afrina.core.video.AudioMuxStatus
import com.example.afrina.core.video.VideoOutputMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Mission002VideoExportTest {

    private val verifier = AndroidVideoOutputVerifier()

    @Test
    fun `verifier strictly rejects non existent files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val missingFile = File(context.cacheDir, "nafas_missing_${System.currentTimeMillis()}.mp4")
        val res = verifier.verify(
            outputFile = missingFile,
            outputUriString = "file://${missingFile.absolutePath}",
            expectedWidth = 1920,
            expectedHeight = 1080,
            expectAudioTrack = true,
            audioStatus = AudioMuxStatus.AUDIO_MUXED_AAC,
        )
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("does not exist") == true)
    }

    @Test
    fun `verifier strictly rejects non mp4 extensions such as apk or txt`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeApk = File(context.cacheDir, "app-debug.apk").apply {
            writeBytes(ByteArray(128))
        }
        try {
            val res = verifier.verify(
                outputFile = fakeApk,
                outputUriString = "file://${fakeApk.absolutePath}",
                expectedWidth = 1920,
                expectedHeight = 1080,
                expectAudioTrack = false,
                audioStatus = AudioMuxStatus.NO_AUDIO_REQUESTED,
            )
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull()?.message?.contains(".mp4 extension") == true)
        } finally {
            fakeApk.delete()
        }
    }

    @Test
    fun `verifier rejects files with corrupt or missing ftyp header`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val corruptMp4 = File(context.cacheDir, "corrupt_video.mp4").apply {
            writeBytes("RANDOM_BYTES_WITHOUT_FTYP_BOX_HEADER_PAYLOAD_1234567890_LONGER_THAN_64_BYTES".toByteArray())
        }
        try {
            val res = verifier.verify(
                outputFile = corruptMp4,
                outputUriString = "file://${corruptMp4.absolutePath}",
                expectedWidth = 1920,
                expectedHeight = 1080,
                expectAudioTrack = false,
                audioStatus = AudioMuxStatus.NO_AUDIO_REQUESTED,
            )
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull()?.message?.contains("valid MP4 ftyp header") == true)
        } finally {
            corruptMp4.delete()
        }
    }

    @Test
    fun `generateQualityReport generates truthful report json from verified media metadata`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleMp4 = File(context.cacheDir, "nafas_aparat_promo_1920x1080.mp4").apply {
            writeBytes(byteArrayOf(0, 0, 0, 32, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(256))
        }

        try {
            val validMetadata = VideoOutputMetadata(
                outputUriString = "file://${sampleMp4.absolutePath}",
                filePath = sampleMp4.absolutePath,
                fileSizeBytes = sampleMp4.length(),
                durationMs = 60_000L,
                width = 1920,
                height = 1080,
                hasVideoTrack = true,
                hasAudioTrack = true,
                videoMimeType = "video/avc",
                audioMimeType = "audio/mp4a-latm",
                audioStatus = AudioMuxStatus.AUDIO_MUXED_AAC,
                verifiedAtEpochMs = System.currentTimeMillis(),
            )

            val passReport = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = validMetadata,
                expectedWidth = 1920,
                expectedHeight = 1080,
                expectAudioTrack = true,
            )

            assertEquals("PASSED", passReport.status)
            assertTrue(passReport.overallQualityPass)
            assertTrue(passReport.checks.fileExists)
            assertTrue(passReport.checks.validExtension)
            assertTrue(passReport.checks.nonZeroSize)
            assertTrue(passReport.checks.validMp4Header)
            assertTrue(passReport.checks.videoStreamPresent)
            assertTrue(passReport.checks.audioStreamPresent)
            assertTrue(passReport.checks.dimensionsMatch)
            assertEquals(1920, passReport.width)
            assertEquals(1080, passReport.height)
            assertEquals(60_000L, passReport.durationMs)

            val json = passReport.toJson()
            assertTrue(json.contains("\"status\": \"PASSED\""))
            assertTrue(json.contains("\"overallQualityPass\": true"))
            assertTrue(json.contains("\"videoMimeType\": \"video/avc\""))
            assertTrue(json.contains("\"audioMimeType\": \"audio/mp4a-latm\""))
            assertTrue(json.contains("\"actualDurationMs\": 60000"))

            // Verify failure report when error occurs
            val failReport = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = null,
                failureReason = "MediaExtractor zero readable samples",
            )
            assertEquals("FAILED", failReport.status)
            assertFalse(failReport.overallQualityPass)
            assertEquals("MediaExtractor zero readable samples", failReport.failureReason)
            assertFalse(failReport.checks.videoStreamPresent)
        } finally {
            sampleMp4.delete()
        }
    }

    @Test
    fun `generateQualityReport enforces exact duration profile tolerance for 60s sales reel`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleMp4 = File(context.cacheDir, "reel_60s_test.mp4").apply {
            writeBytes(byteArrayOf(0, 0, 0, 32, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(256))
        }

        try {
            // Case 1: Within tolerance (60,400 ms vs expected 60,000 ms, delta = 400 ms <= 1500 ms)
            val passMetadata = VideoOutputMetadata(
                outputUriString = "file://${sampleMp4.absolutePath}",
                filePath = sampleMp4.absolutePath,
                fileSizeBytes = sampleMp4.length(),
                durationMs = 60_400L,
                expectedDurationMs = 60_000L,
                durationDeltaMs = 400L,
                width = 1080,
                height = 1920,
                hasVideoTrack = true,
                hasAudioTrack = true,
                videoMimeType = "video/avc",
                audioMimeType = "audio/mp4a-latm",
                audioStatus = AudioMuxStatus.AUDIO_MUXED_AAC,
                verifiedAtEpochMs = System.currentTimeMillis(),
            )

            val reportPass = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = passMetadata,
                expectedWidth = 1080,
                expectedHeight = 1920,
                expectAudioTrack = true,
                expectedDurationMs = 60_000L,
            )
            assertTrue(reportPass.durationPass)
            assertTrue(reportPass.overallQualityPass)
            assertEquals(400L, reportPass.durationDeltaMs)

            // Case 2: Outside tolerance (57,000 ms vs expected 60,000 ms, delta = 3000 ms > 1500 ms)
            val failMetadata = passMetadata.copy(
                durationMs = 57_000L,
                durationDeltaMs = 3_000L,
            )
            val reportFail = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = failMetadata,
                expectedWidth = 1080,
                expectedHeight = 1920,
                expectAudioTrack = true,
                expectedDurationMs = 60_000L,
            )
            assertFalse(reportFail.durationPass)
            assertFalse(reportFail.overallQualityPass)
            assertEquals("FAILED", reportFail.status)
            assertTrue(reportFail.failureReasons.any { it.contains("exceeds allowed") })
        } finally {
            sampleMp4.delete()
        }
    }

    @Test
    fun `generateQualityReport enforces measured FPS tolerance against expected FPS`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleMp4 = File(context.cacheDir, "fps_test.mp4").apply {
            writeBytes(byteArrayOf(0, 0, 0, 32, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(256))
        }

        try {
            // Case 1: Measured FPS 29.8 fps vs expected 30 fps (delta = 0.2 <= 2.5 fps) -> PASS
            val passFpsMetadata = VideoOutputMetadata(
                outputUriString = "file://${sampleMp4.absolutePath}",
                filePath = sampleMp4.absolutePath,
                fileSizeBytes = sampleMp4.length(),
                durationMs = 60_000L,
                width = 1920,
                height = 1080,
                hasVideoTrack = true,
                hasAudioTrack = false,
                videoMimeType = "video/avc",
                audioMimeType = null,
                audioStatus = AudioMuxStatus.NO_AUDIO_REQUESTED,
                measuredFps = 29.8f,
                verifiedAtEpochMs = System.currentTimeMillis(),
            )
            val reportPass = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = passFpsMetadata,
                expectedWidth = 1920,
                expectedHeight = 1080,
                expectedFps = 30,
            )
            assertTrue(reportPass.fpsTolerancePass)
            assertTrue(reportPass.overallQualityPass)

            // Case 2: Measured FPS 24.0 fps vs expected 30 fps (delta = 6.0 > 2.5 fps) -> FAIL
            val failFpsMetadata = passFpsMetadata.copy(measuredFps = 24.0f)
            val reportFail = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = failFpsMetadata,
                expectedWidth = 1920,
                expectedHeight = 1080,
                expectedFps = 30,
            )
            assertFalse(reportFail.fpsTolerancePass)
            assertFalse(reportFail.overallQualityPass)
            assertEquals("FAILED", reportFail.status)
            assertTrue(reportFail.failureReasons.any { it.contains("deviates from expected 30 fps") })
        } finally {
            sampleMp4.delete()
        }
    }

    @Test
    fun `generateQualityReport fails closed when silence is detected in requested audio`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleMp4 = File(context.cacheDir, "silent_audio_test.mp4").apply {
            writeBytes(byteArrayOf(0, 0, 0, 32, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(256))
        }

        try {
            // Silent audio (-72.0 dBFS <= -60.0 dBFS threshold)
            val silentMetadata = VideoOutputMetadata(
                outputUriString = "file://${sampleMp4.absolutePath}",
                filePath = sampleMp4.absolutePath,
                fileSizeBytes = sampleMp4.length(),
                durationMs = 60_000L,
                width = 1920,
                height = 1080,
                hasVideoTrack = true,
                hasAudioTrack = true,
                videoMimeType = "video/avc",
                audioMimeType = "audio/mp4a-latm",
                audioStatus = AudioMuxStatus.AUDIO_MUXED_AAC,
                audioSampleRate = 44100,
                audioChannelCount = 2,
                audioRmsDbfs = -72.0f,
                silenceDetected = true,
                audioVerificationStatus = "SILENCE_DETECTED",
                verifiedAtEpochMs = System.currentTimeMillis(),
            )

            val report = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = silentMetadata,
                expectedWidth = 1920,
                expectedHeight = 1080,
                expectAudioTrack = true,
            )

            assertFalse(report.audioAudiblePass)
            assertFalse(report.overallQualityPass)
            assertEquals("FAILED", report.status)
            assertTrue(report.failureReasons.any { it.contains("Audio track is silent") })
        } finally {
            sampleMp4.delete()
        }
    }

    @Test
    fun `generateQualityReport reports honest status when audio decoder is unavailable`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleMp4 = File(context.cacheDir, "decoder_unavail_test.mp4").apply {
            writeBytes(byteArrayOf(0, 0, 0, 32, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(256))
        }

        try {
            val unavailMetadata = VideoOutputMetadata(
                outputUriString = "file://${sampleMp4.absolutePath}",
                filePath = sampleMp4.absolutePath,
                fileSizeBytes = sampleMp4.length(),
                durationMs = 60_000L,
                width = 1920,
                height = 1080,
                hasVideoTrack = true,
                hasAudioTrack = true,
                videoMimeType = "video/avc",
                audioMimeType = "audio/mp4a-latm",
                audioStatus = AudioMuxStatus.AUDIO_MUXED_AAC,
                audioSampleRate = 44100,
                audioChannelCount = 2,
                audioRmsDbfs = null,
                silenceDetected = null,
                audioVerificationStatus = "DECODER_UNAVAILABLE",
                verifiedAtEpochMs = System.currentTimeMillis(),
            )

            val report = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = unavailMetadata,
                expectedWidth = 1920,
                expectedHeight = 1080,
                expectAudioTrack = true,
            )

            assertEquals("DECODER_UNAVAILABLE", report.audioVerificationStatus)
            assertNull(report.silenceDetected)
            assertNull(report.audioRmsDbfs)
            // Truthful: Did not claim silence was detected or audio was verified
            assertFalse(report.failureReasons.any { it.contains("Audio track is silent") })
        } finally {
            sampleMp4.delete()
        }
    }
}
