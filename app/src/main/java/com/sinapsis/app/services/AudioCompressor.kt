package com.sinapsis.app.services

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ExportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.io.File
import java.nio.ByteBuffer

class AudioCompressor {

    companion object {
        private const val TAG = "AudioCompressor"
        private const val TARGET_BITRATE = 32000       // 32 kbps
        private const val TARGET_SAMPLE_RATE = 16000   // 16 kHz
        private const val TARGET_CHANNELS = 1          // mono
        private const val CODEC_TIMEOUT_US = 10_000L   // 10ms
    }

    private var startTimeRef = 0L

    private fun logTime(msg: String) {
        val elapsed = System.currentTimeMillis() - startTimeRef
        Log.d(TAG, "[+${elapsed}ms] $msg")
    }

    private fun logTimeOnce(key: String, msg: String) {
        val elapsed = System.currentTimeMillis() - startTimeRef
        Log.d(TAG, "[+${elapsed}ms] $msg")
    }

    /**
     * Compresses an audio file to mono, 16kHz, 32kbps AAC.
     * Uses Android's native MediaCodec for hardware-accelerated encoding.
     */
    suspend fun compress(
        inputFile: File,
        outputFile: File,
        onProgress: (Int) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        startTimeRef = System.currentTimeMillis()
        logTime("=== INICIO COMPRESION ===")
        logTime("Input: ${inputFile.name} (${inputFile.length()} bytes)")
        logTime("Output: ${outputFile.name}")
        if (!inputFile.exists()) throw IllegalArgumentException("Input file not found")
        if (outputFile.exists()) outputFile.delete()

        logTime("Creando extractor...")
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(inputFile.absolutePath)

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || inputFormat == null) {
                throw IllegalStateException("No audio track found")
            }

            extractor.selectTrack(audioTrackIndex)
            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val inputSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val inputChannels = try {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } catch (_: Exception) { 1 }

            val totalDurationUs = try { inputFormat.getLong(MediaFormat.KEY_DURATION) } catch (_: Exception) { 1L }

            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val encoderFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                TARGET_SAMPLE_RATE,
                TARGET_CHANNELS
            ).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, TARGET_BITRATE)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var muxerTrackIndex = -1
            var muxerStarted = false
            var inputDone = false
            var decoderDone = false
            var encoderDone = false
            
            var processedFrames = 0
            while (!encoderDone) {
                if (!inputDone) {
                    val inputBufIndex = decoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inputBufIndex >= 0) {
                        val inputBuf = decoder.getInputBuffer(inputBufIndex)!!
                        val sampleSize = extractor.readSampleData(inputBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            decoder.queueInputBuffer(inputBufIndex, 0, sampleSize, pts, 0)
                            extractor.advance()
                            
                            if (totalDurationUs > 0) {
                                val progress = ((pts.toDouble() / totalDurationUs) * 100).toInt()
                                onProgress(progress.coerceIn(0, 99))
                            }
                        }
                    }
                }

                if (!decoderDone) {
                    val bufferInfo = MediaCodec.BufferInfo()
                    val outputBufIndex = decoder.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    if (outputBufIndex >= 0) {
                        val pcmBuffer = decoder.getOutputBuffer(outputBufIndex)!!

                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            decoderDone = true
                            decoder.releaseOutputBuffer(outputBufIndex, false)
                            val encInBufIndex = encoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                            if (encInBufIndex >= 0) {
                                encoder.queueInputBuffer(encInBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        } else if (bufferInfo.size > 0) {
                            val resampled = resamplePcm(
                                pcmBuffer, bufferInfo.size,
                                inputSampleRate, TARGET_SAMPLE_RATE,
                                inputChannels, TARGET_CHANNELS
                            )
                            decoder.releaseOutputBuffer(outputBufIndex, false)
                            val encInBufIndex = encoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                            if (encInBufIndex >= 0) {
                                val encInputBuf = encoder.getInputBuffer(encInBufIndex)!!
                                encInputBuf.clear()
                                encInputBuf.put(resampled)
                                encoder.queueInputBuffer(encInBufIndex, 0, resampled.size, bufferInfo.presentationTimeUs, 0)
                            }
                        } else {
                            decoder.releaseOutputBuffer(outputBufIndex, false)
                        }
                    }
                }

                val encBufferInfo = MediaCodec.BufferInfo()
                val encOutputBufIndex = encoder.dequeueOutputBuffer(encBufferInfo, CODEC_TIMEOUT_US)
                when {
                    encOutputBufIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            muxerTrackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    encOutputBufIndex >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(encOutputBufIndex)!!
                        if (encBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                            encBufferInfo.size = 0
                        }
                        if (encBufferInfo.size > 0 && muxerStarted) {
                            encodedData.position(encBufferInfo.offset)
                            encodedData.limit(encBufferInfo.offset + encBufferInfo.size)
                            muxer.writeSampleData(muxerTrackIndex, encodedData, encBufferInfo)
                            processedFrames++
                        }
                        encoder.releaseOutputBuffer(encOutputBufIndex, false)
                        if (encBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            encoderDone = true
                        }
                    }
                }
            }
            logTime("=== FIN COMPRESION ===")
            onProgress(100)
        } catch (e: Exception) {
            throw e
        } finally {
            try { extractor.release() } catch (_: Exception) {}
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop(); encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop(); muxer?.release() } catch (_: Exception) {}
        }

        if (!outputFile.exists() || outputFile.length() == 0L) {
            throw IllegalStateException("La compresión no produjo un archivo válido")
        }

        outputFile
    }

    /**
     * Compresses without resampling for faster processing (Phase 1).
     */
    suspend fun compressFast(
        inputFile: File,
        outputFile: File,
        onProgress: (Int) -> Unit = {}
    ): File = withContext(Dispatchers.IO) {
        startTimeRef = System.currentTimeMillis()
        logTime("=== INICIO COMPRESION FAST ===")
        if (!inputFile.exists()) throw IllegalArgumentException("Input file not found")
        if (outputFile.exists()) outputFile.delete()

        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(inputFile.absolutePath)
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || inputFormat == null) throw IllegalStateException("No audio track found")

            extractor.selectTrack(audioTrackIndex)
            val inputMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            val inputSampleRate = try { inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) } catch (_: Exception) { 44100 }
            val inputChannels = try { inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) } catch (_: Exception) { 1 }
            val totalDurationUs = try { inputFormat.getLong(MediaFormat.KEY_DURATION) } catch (_: Exception) { 1L }

            decoder = MediaCodec.createDecoderByType(inputMime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            val encoderFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, inputSampleRate, inputChannels).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, TARGET_BITRATE)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(encoderFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var muxerTrackIndex = -1
            var muxerStarted = false
            var inputDone = false
            var decoderDone = false
            var encoderDone = false

            while (!encoderDone) {
                if (!inputDone) {
                    val inputBufIndex = decoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                    if (inputBufIndex >= 0) {
                        val inputBuf = decoder.getInputBuffer(inputBufIndex)!!
                        val sampleSize = extractor.readSampleData(inputBuf, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val pts = extractor.sampleTime
                            decoder.queueInputBuffer(inputBufIndex, 0, sampleSize, pts, 0)
                            extractor.advance()
                            if (totalDurationUs > 0) {
                                val progress = ((pts.toDouble() / totalDurationUs) * 100).toInt()
                                onProgress(progress.coerceIn(0, 99))
                            }
                        }
                    }
                }

                if (!decoderDone) {
                    val bufferInfo = MediaCodec.BufferInfo()
                    val outputBufIndex = decoder.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    if (outputBufIndex >= 0) {
                        val pcmBuffer = decoder.getOutputBuffer(outputBufIndex)!!
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            decoderDone = true
                            decoder.releaseOutputBuffer(outputBufIndex, false)
                            val encInBufIndex = encoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                            if (encInBufIndex >= 0) {
                                encoder.queueInputBuffer(encInBufIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        } else if (bufferInfo.size > 0) {
                            // Forward PCM block without resampling
                            val encInBufIndex = encoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                            if (encInBufIndex >= 0) {
                                val encInputBuf = encoder.getInputBuffer(encInBufIndex)!!
                                encInputBuf.clear()
                                encInputBuf.put(pcmBuffer)
                                encoder.queueInputBuffer(encInBufIndex, 0, bufferInfo.size, bufferInfo.presentationTimeUs, 0)
                                decoder.releaseOutputBuffer(outputBufIndex, false)
                            } else {
                                // Must not release, will try next loop
                            }
                        } else {
                            decoder.releaseOutputBuffer(outputBufIndex, false)
                        }
                    }
                }

                val encBufferInfo = MediaCodec.BufferInfo()
                val encOutputBufIndex = encoder.dequeueOutputBuffer(encBufferInfo, CODEC_TIMEOUT_US)
                when {
                    encOutputBufIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            muxerTrackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    encOutputBufIndex >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(encOutputBufIndex)!!
                        if (encBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) encBufferInfo.size = 0
                        if (encBufferInfo.size > 0 && muxerStarted) {
                            encodedData.position(encBufferInfo.offset)
                            encodedData.limit(encBufferInfo.offset + encBufferInfo.size)
                            muxer.writeSampleData(muxerTrackIndex, encodedData, encBufferInfo)
                        }
                        encoder.releaseOutputBuffer(encOutputBufIndex, false)
                        if (encBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) encoderDone = true
                    }
                }
            }
            logTime("=== FIN COMPRESION FAST ===")
            onProgress(100)
        } catch (e: Exception) {
            throw e
        } finally {
            try { extractor.release() } catch (_: Exception) {}
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop(); encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop(); muxer?.release() } catch (_: Exception) {}
        }
        if (!outputFile.exists() || outputFile.length() == 0L) throw IllegalStateException("Failed")
        outputFile
    }

    /**
     * Compresses using Media3 Transformer native APIs with Transcoding forced via SonicAudioProcessor
     */
    suspend fun compressWithTransformer(
        context: Context,
        inputFile: File,
        outputFile: File,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.Main) {
        logTime("=== INICIO COMPRESION TRANSFORMER ===")
        withContext(Dispatchers.IO) {
            if (outputFile.exists()) outputFile.delete()
        }

        val sonicProcessor = SonicAudioProcessor().apply {
            setOutputSampleRateHz(16000)
        }
        
        val mediaItem = MediaItem.fromUri(inputFile.toURI().toString())
        val editedMediaItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveVideo(true)
            .setEffects(
                Effects(
                    listOf(sonicProcessor), // Forces pure Transcoding
                    listOf()
                )
            ).build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedAudioEncoderSettings(
                AudioEncoderSettings.Builder()
                    .setBitrate(32000)
                    .build()
            ).build()

        return@withContext suspendCancellableCoroutine { continuation ->
            var isContinuationResumed = false
            
            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (!isContinuationResumed) {
                        isContinuationResumed = true
                        logTime("=== FIN COMPRESION TRANSFORMER ===")
                        onProgress(100)
                        continuation.resume(outputFile)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    if (!isContinuationResumed) {
                        isContinuationResumed = true
                        logTime("=== ERROR TRANSFORMER: ${exportException.message} ===")
                        continuation.resumeWithException(exportException)
                    }
                }
            }

            val transformer = Transformer.Builder(context)
                .setEncoderFactory(encoderFactory)
                .addListener(listener)
                .build()

            val progressScope = CoroutineScope(Dispatchers.Main)
            val progressJob = progressScope.launch {
                val progressHolder = ProgressHolder()
                while (isActive && !isContinuationResumed) {
                    val progressState = transformer.getProgress(progressHolder)
                    if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress(progressHolder.progress)
                    }
                    delay(200)
                }
            }

            transformer.start(editedMediaItem, outputFile.absolutePath)

            continuation.invokeOnCancellation {
                if (!isContinuationResumed) {
                    isContinuationResumed = true
                    transformer.cancel()
                    progressJob.cancel()
                }
            }
        }
    }

    /**
     * Splits an audio file into segments by time.
     * Uses MediaExtractor + MediaMuxer to copy data without re-encoding.
     */
    suspend fun split(
        inputFile: File,
        outputDir: File,
        segmentDurationSeconds: Int = 600
    ): List<File> = withContext(Dispatchers.IO) {
        Log.d(TAG, "Iniciando división de audio en segmentos de ${segmentDurationSeconds}s")
        if (!inputFile.exists()) throw IllegalArgumentException("Input file not found")
        if (!outputDir.exists()) outputDir.mkdirs()

        val segmentDurationUs = segmentDurationSeconds * 1_000_000L
        val segments = mutableListOf<File>()

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(inputFile.absolutePath)

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (audioTrackIndex == -1 || audioFormat == null) {
                throw IllegalStateException("No audio track found")
            }

            extractor.selectTrack(audioTrackIndex)
            val totalDurationUs = audioFormat.getLong(MediaFormat.KEY_DURATION)
            Log.d(TAG, "Duración total: ${totalDurationUs / 1_000_000}s")

            var segmentIndex = 0
            var segmentStartUs = 0L

            while (segmentStartUs < totalDurationUs) {
                val segmentFile = File(outputDir, "segment_%03d.m4a".format(segmentIndex))
                val segmentEndUs = minOf(segmentStartUs + segmentDurationUs, totalDurationUs)
                
                Log.d(TAG, "Creando segmento $segmentIndex: de ${segmentStartUs / 1_000_000}s a ${segmentEndUs / 1_000_000}s")

                val muxer = MediaMuxer(segmentFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val muxerTrackIndex = muxer.addTrack(audioFormat)
                muxer.start()

                extractor.seekTo(segmentStartUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                val buffer = ByteBuffer.allocate(1024 * 1024) // 1MB buffer
                val bufferInfo = MediaCodec.BufferInfo()
                var reachedFileEnd = false

                while (true) {
                    buffer.clear()
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) {
                        reachedFileEnd = true
                        break
                    }

                    val sampleTime = extractor.sampleTime
                    if (sampleTime >= segmentEndUs) {
                        break
                    }

                    // Map flags to avoid IntDef error
                    val extractorFlags = extractor.sampleFlags
                    var codecFlags = 0
                    if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }

                    bufferInfo.set(0, sampleSize, sampleTime - segmentStartUs, codecFlags)
                    muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                    extractor.advance()
                }

                muxer.stop()
                muxer.release()

                if (segmentFile.exists() && segmentFile.length() > 0) {
                    segments.add(segmentFile)
                    Log.d(TAG, "Segmento $segmentIndex finalizado (${segmentFile.length()} bytes)")
                }

                if (reachedFileEnd) break

                segmentStartUs = segmentEndUs
                segmentIndex++
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error durante la división: ${e.message}", e)
            throw e
        } finally {
            extractor.release()
        }

        if (segments.isEmpty()) {
            throw IllegalStateException("No se generaron segmentos")
        }

        Log.d(TAG, "División completada: ${segments.size} segmentos generados")
        segments
    }

    /**
     * Resamples PCM audio data: changes sample rate and mixes down to mono.
     * Uses simple linear interpolation for resampling.
     */
    private fun resamplePcm(
        inputBuffer: ByteBuffer,
        inputSize: Int,
        inputSampleRate: Int,
        outputSampleRate: Int,
        inputChannels: Int,
        outputChannels: Int
    ): ByteArray {
        // Read input samples (16-bit PCM)
        val inputSamples = inputSize / 2 // 2 bytes per sample
        val samples = ShortArray(inputSamples)
        inputBuffer.position(0)
        for (i in 0 until inputSamples) {
            samples[i] = inputBuffer.short
        }

        // Downmix to mono if needed
        val monoSamples: ShortArray
        if (inputChannels > 1 && outputChannels == 1) {
            val framesCount = inputSamples / inputChannels
            monoSamples = ShortArray(framesCount)
            for (i in 0 until framesCount) {
                var sum = 0L
                for (ch in 0 until inputChannels) {
                    sum += samples[i * inputChannels + ch]
                }
                monoSamples[i] = (sum / inputChannels).toInt().toShort()
            }
        } else {
            monoSamples = samples
        }

        // Resample using linear interpolation
        val resampledSamples: ShortArray
        if (inputSampleRate != outputSampleRate) {
            val ratio = inputSampleRate.toDouble() / outputSampleRate
            val outputLength = (monoSamples.size / ratio).toInt()
            resampledSamples = ShortArray(outputLength)
            for (i in 0 until outputLength) {
                val srcIndex = i * ratio
                val srcIndexInt = srcIndex.toInt()
                val frac = srcIndex - srcIndexInt
                val s1 = monoSamples[srcIndexInt.coerceIn(0, monoSamples.size - 1)]
                val s2 = monoSamples[(srcIndexInt + 1).coerceIn(0, monoSamples.size - 1)]
                resampledSamples[i] = (s1 + (s2 - s1) * frac).toInt().toShort()
            }
        } else {
            resampledSamples = monoSamples
        }

        // Convert back to bytes
        val outputBytes = ByteArray(resampledSamples.size * 2)
        val outBuffer = ByteBuffer.wrap(outputBytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (sample in resampledSamples) {
            outBuffer.putShort(sample)
        }

        return outputBytes
    }
}
