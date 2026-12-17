package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.afrina.core.video.AndroidVideoOutputVerifier
import com.example.afrina.core.video.AudioMuxStatus
import com.example.afrina.core.video.VideoOutputMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
            assertTrue(json.contains("\"videoMimeType\": \"video/avc\""))
            assertTrue(json.contains("\"audioMimeType\": \"audio/mp4a-latm\""))
            assertTrue(json.contains("\"durationMs\": 60000"))

            // Verify failure report when error occurs
            val failReport = verifier.generateQualityReport(
                outputFile = sampleMp4,
                metadata = null,
                failureReason = "MediaExtractor zero readable samples",
            )
            assertEquals("FAILED", failReport.status)
            assertEquals("MediaExtractor zero readable samples", failReport.failureReason)
            assertFalse(failReport.checks.videoStreamPresent)
        } finally {
            sampleMp4.delete()
        }
    }
}
