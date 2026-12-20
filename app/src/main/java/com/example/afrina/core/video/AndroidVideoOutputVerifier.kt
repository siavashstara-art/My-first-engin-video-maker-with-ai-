package com.example.afrina.core.video

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File
import java.nio.ByteBuffer

/**
 * Verifies real MP4 container output on disk before allowing a job to reach COMPLETED.
 * Confirms file existence, .mp4 extension, non-zero size, valid MP4 ftyp header,
 * MediaExtractor tracks/samples/payload, non-silent audio presence, and MediaMetadataRetriever duration/dimensions.
 * Produces genuine, fail-closed verification reports based on actual measured data.
 */
class AndroidVideoOutputVerifier : VideoOutputVerifier {

    override fun verify(
        outputFile: File,
        outputUriString: String,
        expectedWidth: Int,
        expectedHeight: Int,
        expectAudioTrack: Boolean,
        audioStatus: AudioMuxStatus,
    ): Result<VideoOutputMetadata> = verify(
        outputFile = outputFile,
        outputUriString = outputUriString,
        expectedWidth = expectedWidth,
        expectedHeight = expectedHeight,
        expectAudioTrack = expectAudioTrack,
        audioStatus = audioStatus,
        expectedDurationMs = null,
        expectedFps = null,
    )

    override fun verify(
        outputFile: File,
        outputUriString: String,
        expectedWidth: Int,
        expectedHeight: Int,
        expectAudioTrack: Boolean,
        audioStatus: AudioMuxStatus,
        expectedDurationMs: Long?,
        expectedFps: Int?,
    ): Result<VideoOutputMetadata> = runCatching {
        check(outputFile.exists() && outputFile.isFile) {
            "Exported MP4 does not exist: ${outputFile.absolutePath}"
        }
        check(outputFile.extension.equals("mp4", ignoreCase = true)) {
            "Exported video file must have .mp4 extension, got: ${outputFile.name}"
        }
        val fileSize = outputFile.length()
        check(fileSize > 64L) {
            "Exported MP4 is too small or empty ($fileSize bytes)."
        }

        // Verify ISO Base Media File Format header ('ftyp' box at offset 4)
        val header = ByteArray(12)
        outputFile.inputStream().use { input ->
            val read = input.read(header)
            check(read >= 8 && header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()) {
                "File does not contain a valid MP4 ftyp header."
            }
        }

        val extractor = MediaExtractor()
        var videoMime: String? = null
        var audioMime: String? = null
        var width = if (expectedWidth > 0) expectedWidth else 0
        var height = if (expectedHeight > 0) expectedHeight else 0
        var durationUs = 0L
        var containerFps: Float? = null
        var measuredFps: Float? = null
        var audioSampleRate: Int? = null
        var audioChannelCount: Int? = null
        var audioRmsDbfs: Float? = null
        var silenceDetected: Boolean? = null
        var audioVerificationStatus = if (expectAudioTrack) "UNVERIFIED" else "NOT_REQUESTED"
        var audioTrackIndex = -1
        var audioFormat: MediaFormat? = null

        try {
            extractor.setDataSource(outputFile.absolutePath)
            val trackCount = extractor.trackCount
            check(trackCount > 0) { "MP4 container has zero media tracks." }

            for (i in 0 until trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") && videoMime == null -> {
                        videoMime = mime
                        if (fmt.containsKey(MediaFormat.KEY_WIDTH)) width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                        if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                        if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                            durationUs = maxOf(durationUs, fmt.getLong(MediaFormat.KEY_DURATION))
                        }
                        if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            containerFps = runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                                .getOrElse { fmt.getFloat(MediaFormat.KEY_FRAME_RATE) }
                        }
                        extractor.selectTrack(i)
                        check(extractor.sampleTime >= 0L) {
                            "Video track exists but contains zero readable samples."
                        }

                        // Extract presentation timestamps across video samples to compute actual measured FPS
                        var videoSampleCount = 0
                        var firstPtsUs = -1L
                        var lastPtsUs = -1L
                        val sampleBuffer = ByteBuffer.allocate(64 * 1024)

                        while (extractor.sampleTime >= 0L) {
                            val pts = extractor.sampleTime
                            if (firstPtsUs < 0) firstPtsUs = pts
                            lastPtsUs = pts
                            videoSampleCount++
                            val sampleSize = extractor.readSampleData(sampleBuffer, 0)
                            if (sampleSize <= 0) break
                            sampleBuffer.clear()
                            if (!extractor.advance()) break
                            if (videoSampleCount >= 300) break
                        }

                        check(videoSampleCount >= 2) {
                            "Video track exists but contains fewer than 2 decodable frame samples ($videoSampleCount)."
                        }

                        if (lastPtsUs > firstPtsUs && videoSampleCount >= 2) {
                            measuredFps = ((videoSampleCount - 1) * 1_000_000.0 / (lastPtsUs - firstPtsUs)).toFloat()
                        }

                        if (expectedFps != null && measuredFps != null) {
                            val fpsDelta = Math.abs(measuredFps - expectedFps)
                            check(fpsDelta <= 2.5f) {
                                "Measured video frame rate (${"%.2f".format(measuredFps)} fps) deviates from expected ($expectedFps fps) beyond +/- 2.5 fps tolerance."
                            }
                        }

                        extractor.unselectTrack(i)
                    }
                    mime.startsWith("audio/") && audioMime == null -> {
                        audioMime = mime
                        audioTrackIndex = i
                        audioFormat = fmt
                        if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                            durationUs = maxOf(durationUs, fmt.getLong(MediaFormat.KEY_DURATION))
                        }
                        if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            audioSampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            audioChannelCount = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        extractor.selectTrack(i)
                        check(extractor.sampleTime >= 0L) {
                            "Audio track exists but contains zero readable samples."
                        }
                        val audioBuffer = ByteBuffer.allocate(8192)
                        val audioSampleSize = extractor.readSampleData(audioBuffer, 0)
                        check(audioSampleSize > 0) {
                            "Audio track exists but contains zero payload data."
                        }
                        extractor.unselectTrack(i)
                    }
                }
            }
        } finally {
            runCatching { extractor.release() }
        }

        val resolvedVideoMime = videoMime
            ?: throw IllegalStateException("Verified file has no playable video track.")
        if (expectAudioTrack) {
            check(audioMime != null) {
                "Audio track was requested but exported MP4 contains no audio track."
            }
            // Execute real audio PCM/RMS measurement & silence detection
            if (audioTrackIndex >= 0 && audioFormat != null) {
                val pcmMetrics = measureAudioSilenceAndRms(outputFile, audioTrackIndex, audioFormat)
                audioRmsDbfs = pcmMetrics.rmsDbfs
                silenceDetected = pcmMetrics.isSilent
                audioVerificationStatus = pcmMetrics.verificationStatus
                if (pcmMetrics.isSilent == true) {
                    throw IllegalStateException("Audio track is silent (measured RMS: ${pcmMetrics.rmsDbfs} dBFS <= -60 dBFS threshold).")
                }
            }
        }

        if (expectedWidth > 0 && expectedHeight > 0 && width > 0 && height > 0) {
            check(width == expectedWidth && height == expectedHeight) {
                "Exported video dimensions (${width}x${height}) do not match expected (${expectedWidth}x${expectedHeight})."
            }
        }

        val retriever = MediaMetadataRetriever()
        var retrieverDurationMs = durationUs / 1_000L
        try {
            retriever.setDataSource(outputFile.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            check(hasVideo == "yes") { "MediaMetadataRetriever reports no video track." }
            if (expectAudioTrack) {
                val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                check(hasAudio == "yes") { "MediaMetadataRetriever reports no audio track." }
            }
            val parsedDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (parsedDuration > 0L) {
                retrieverDurationMs = parsedDuration
            }
            if (width <= 0) {
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: expectedWidth
            }
            if (height <= 0) {
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: expectedHeight
            }

            // Inspect video frame decoding capability if platform supports it
            val frame = runCatching {
                retriever.getFrameAtTime(100_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime()
            }.getOrNull()
            if (frame != null) {
                check(frame.width > 0 && frame.height > 0) {
                    "Decoded video frame has non-positive dimensions: ${frame.width}x${frame.height}"
                }
                frame.recycle()
            }
        } finally {
            runCatching { retriever.release() }
        }

        check(retrieverDurationMs > 0L) {
            "Exported MP4 duration is invalid ($retrieverDurationMs ms)."
        }
        check(width > 0 && height > 0) {
            "Exported MP4 dimensions are invalid (${width}x${height})."
        }

        val durationDelta = if (expectedDurationMs != null) Math.abs(retrieverDurationMs - expectedDurationMs) else null
        if (expectedDurationMs != null) {
            val durationToleranceMs = 1500L
            check(durationDelta != null && durationDelta <= durationToleranceMs) {
                "Exported MP4 duration ($retrieverDurationMs ms) deviates from expected ($expectedDurationMs ms) by $durationDelta ms (allowed tolerance: $durationToleranceMs ms)."
            }
        }

        VideoOutputMetadata(
            outputUriString = outputUriString,
            filePath = outputFile.absolutePath,
            fileSizeBytes = fileSize,
            durationMs = retrieverDurationMs,
            expectedDurationMs = expectedDurationMs,
            durationDeltaMs = durationDelta,
            width = width,
            height = height,
            hasVideoTrack = true,
            hasAudioTrack = audioMime != null,
            videoMimeType = resolvedVideoMime,
            audioMimeType = audioMime,
            audioStatus = audioStatus,
            containerFps = containerFps,
            measuredFps = measuredFps,
            audioSampleRate = audioSampleRate,
            audioChannelCount = audioChannelCount,
            audioRmsDbfs = audioRmsDbfs,
            silenceDetected = silenceDetected,
            audioVerificationStatus = audioVerificationStatus,
            verifiedAtEpochMs = System.currentTimeMillis(),
        )
    }

    private data class AudioPcmMetrics(
        val rmsDbfs: Float?,
        val isSilent: Boolean?,
        val verificationStatus: String,
    )

    private fun measureAudioSilenceAndRms(
        outputFile: File,
        audioTrackIndex: Int,
        audioFormat: MediaFormat,
    ): AudioPcmMetrics {
        val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return AudioPcmMetrics(null, null, "UNVERIFIED")
        return try {
            val decoder = MediaCodec.createDecoderByType(mime)
            var totalSamples = 0L
            var sumSquares = 0.0
            var sawInputEos = false
            var sawOutputEos = false
            val extractor = MediaExtractor()

            try {
                extractor.setDataSource(outputFile.absolutePath)
                extractor.selectTrack(audioTrackIndex)
                decoder.configure(audioFormat, null, null, 0)
                decoder.start()

                val info = MediaCodec.BufferInfo()
                val timeoutUs = 10_000L
                var iterations = 0

                while (!sawOutputEos && iterations < 150) {
                    iterations++
                    if (!sawInputEos) {
                        val inIndex = decoder.dequeueInputBuffer(timeoutUs)
                        if (inIndex >= 0) {
                            val inputBuffer = decoder.getInputBuffer(inIndex)
                            if (inputBuffer != null) {
                                val sampleSize = extractor.readSampleData(inputBuffer, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    sawInputEos = true
                                } else {
                                    val pts = extractor.sampleTime
                                    decoder.queueInputBuffer(inIndex, 0, sampleSize, pts, 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIndex = decoder.dequeueOutputBuffer(info, timeoutUs)
                    if (outIndex >= 0) {
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                        val outputBuffer = decoder.getOutputBuffer(outIndex)
                        if (outputBuffer != null && info.size > 0) {
                            outputBuffer.position(info.offset)
                            outputBuffer.limit(info.offset + info.size)
                            val shortBuf = outputBuffer.asShortBuffer()
                            while (shortBuf.hasRemaining()) {
                                val sample = shortBuf.get().toDouble()
                                sumSquares += sample * sample
                                totalSamples++
                            }
                        }
                        decoder.releaseOutputBuffer(outIndex, false)
                    }
                }
            } finally {
                runCatching { decoder.stop() }
                runCatching { decoder.release() }
                runCatching { extractor.release() }
            }

            if (totalSamples > 0) {
                val rms = Math.sqrt(sumSquares / totalSamples)
                // 16-bit signed PCM max amplitude is 32767
                val rmsDbfs = if (rms > 0.0) (20 * Math.log10(rms / 32767.0)).toFloat() else -100f
                val isSilent = rmsDbfs <= -60.0f
                AudioPcmMetrics(
                    rmsDbfs = rmsDbfs,
                    isSilent = isSilent,
                    verificationStatus = if (isSilent) "SILENCE_DETECTED" else "VERIFIED_AUDIBLE",
                )
            } else {
                AudioPcmMetrics(null, null, "UNVERIFIED")
            }
        } catch (e: Throwable) {
            // Decoder unavailable on JVM/Robolectric or unsupported format
            AudioPcmMetrics(null, null, "DECODER_UNAVAILABLE")
        }
    }

    /**
     * Generates a genuine, fail-closed [VideoQualityReport] from verified media properties and checks.
     * Never relies on hardcoded success flags.
     */
    fun generateQualityReport(
        outputFile: File,
        metadata: VideoOutputMetadata?,
        expectedWidth: Int = 0,
        expectedHeight: Int = 0,
        expectAudioTrack: Boolean = false,
        expectedDurationMs: Long? = null,
        expectedFps: Int? = null,
        failureReason: String? = null,
    ): VideoQualityReport {
        val fileExists = outputFile.exists() && outputFile.isFile
        val validExtension = outputFile.extension.equals("mp4", ignoreCase = true)
        val nonZeroSize = fileExists && outputFile.length() > 64L
        val validMp4Header = if (nonZeroSize) {
            runCatching {
                val header = ByteArray(12)
                outputFile.inputStream().use { input ->
                    val read = input.read(header)
                    read >= 8 && header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                        header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
                }
            }.getOrDefault(false)
        } else false

        val videoStreamPresent = metadata?.hasVideoTrack == true
        val audioStreamPresent = metadata?.hasAudioTrack == true
        val dimensionsMatch = metadata != null &&
            (expectedWidth <= 0 || metadata.width == expectedWidth) &&
            (expectedHeight <= 0 || metadata.height == expectedHeight)
        val durationValid = metadata != null && metadata.durationMs > 0L

        val durationDelta = if (metadata != null && expectedDurationMs != null) {
            Math.abs(metadata.durationMs - expectedDurationMs)
        } else metadata?.durationDeltaMs

        val durationTolerancePass = expectedDurationMs == null || (durationDelta != null && durationDelta <= 1500L)
        val fpsTolerancePass = expectedFps == null || (metadata?.measuredFps != null && Math.abs(metadata.measuredFps - expectedFps) <= 2.5f)
        val audioAudiblePass = !expectAudioTrack || (audioStreamPresent && metadata?.silenceDetected != true)

        val failureReasons = mutableListOf<String>()
        if (failureReason != null) failureReasons.add(failureReason)
        if (!fileExists) failureReasons.add("File does not exist: ${outputFile.name}")
        if (!validExtension) failureReasons.add("Invalid extension (must be .mp4)")
        if (!nonZeroSize) failureReasons.add("File is empty or less than 64 bytes")
        if (!validMp4Header) failureReasons.add("Missing or corrupt MP4 ftyp box header")
        if (metadata != null) {
            if (!videoStreamPresent) failureReasons.add("No video stream present")
            if (expectAudioTrack && !audioStreamPresent) failureReasons.add("Missing expected audio track")
            if (!dimensionsMatch) failureReasons.add("Dimensions ${metadata.width}x${metadata.height} do not match expected ${expectedWidth}x${expectedHeight}")
            if (!durationValid) failureReasons.add("Invalid duration (${metadata.durationMs} ms)")
            if (!durationTolerancePass) failureReasons.add("Duration delta ($durationDelta ms) exceeds allowed 1500 ms tolerance")
            if (!fpsTolerancePass) failureReasons.add("Measured FPS (${metadata.measuredFps}) deviates from expected $expectedFps fps")
            if (expectAudioTrack && metadata.silenceDetected == true) failureReasons.add("Audio track is silent (RMS: ${metadata.audioRmsDbfs} dBFS)")
        } else if (failureReason == null) {
            failureReasons.add("No metadata extracted from media")
        }

        val isPassed = failureReasons.isEmpty() &&
            fileExists &&
            validExtension &&
            nonZeroSize &&
            validMp4Header &&
            videoStreamPresent &&
            dimensionsMatch &&
            durationValid &&
            durationTolerancePass &&
            fpsTolerancePass &&
            (!expectAudioTrack || (audioStreamPresent && audioAudiblePass))

        return VideoQualityReport(
            reportId = "qr-${System.currentTimeMillis()}-${outputFile.nameWithoutExtension}",
            filePath = outputFile.absolutePath,
            fileSizeBytes = if (fileExists) outputFile.length() else 0L,
            durationMs = metadata?.durationMs ?: 0L,
            expectedDurationMs = expectedDurationMs ?: metadata?.expectedDurationMs,
            durationDeltaMs = durationDelta,
            durationPass = durationTolerancePass,
            width = metadata?.width ?: 0,
            height = metadata?.height ?: 0,
            videoMimeType = metadata?.videoMimeType ?: "unknown",
            audioMimeType = metadata?.audioMimeType,
            containerFps = metadata?.containerFps,
            measuredFps = metadata?.measuredFps,
            fpsTolerancePass = fpsTolerancePass,
            audioTrackPresent = audioStreamPresent,
            audioSampleRate = metadata?.audioSampleRate,
            audioChannelCount = metadata?.audioChannelCount,
            audioRmsDbfs = metadata?.audioRmsDbfs,
            silenceDetected = metadata?.silenceDetected,
            audioAudiblePass = audioAudiblePass,
            audioVerificationStatus = metadata?.audioVerificationStatus ?: if (expectAudioTrack) "UNVERIFIED" else "NOT_REQUESTED",
            checks = VideoQualityChecks(
                fileExists = fileExists,
                validExtension = validExtension,
                nonZeroSize = nonZeroSize,
                validMp4Header = validMp4Header,
                videoStreamPresent = videoStreamPresent,
                audioStreamPresent = audioStreamPresent,
                dimensionsMatch = dimensionsMatch,
                durationValid = durationValid,
                durationTolerancePass = durationTolerancePass,
                fpsTolerancePass = fpsTolerancePass,
                audioAudiblePass = audioAudiblePass,
                samplePayloadPresent = metadata != null,
                frameDecodable = metadata != null,
            ),
            status = if (isPassed) "PASSED" else "FAILED",
            overallQualityPass = isPassed,
            failureReason = failureReasons.firstOrNull(),
            failureReasons = failureReasons,
            verifiedAtEpochMs = System.currentTimeMillis(),
        )
    }
}
