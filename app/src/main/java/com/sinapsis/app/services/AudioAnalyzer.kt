package com.sinapsis.app.services

import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AudioInfo(
    val durationSeconds: Double,
    val bitrate: Long,
    val sampleRate: Int,
    val channels: Int,
    val codec: String,
    val fileSizeBytes: Long,
    val needsCompression: Boolean,
    val needsSplitting: Boolean
) {
    val formattedDuration: String
        get() {
            val totalSecs = durationSeconds.toLong()
            val hrs = totalSecs / 3600
            val mins = (totalSecs % 3600) / 60
            val secs = totalSecs % 60
            return if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs)
            else "%02d:%02d".format(mins, secs)
        }

    val formattedSize: String
        get() = when {
            fileSizeBytes < 1024 -> "$fileSizeBytes B"
            fileSizeBytes < 1024 * 1024 -> "%.1f KB".format(fileSizeBytes / 1024.0)
            else -> "%.1f MB".format(fileSizeBytes / (1024.0 * 1024.0))
        }
}

class AudioAnalyzer {

    companion object {
        private const val TAG = "AudioAnalyzer"
        const val MAX_API_SIZE_BYTES = 25 * 1024 * 1024L // 25 MB - OpenAI hard limit
        const val TARGET_BITRATE = 32000 // 32 kbps
        const val TARGET_SAMPLE_RATE = 16000 // 16 kHz
    }

    /**
     * Analyzes an audio file and returns metadata including whether it needs
     * compression and/or splitting for the Whisper API.
     */
    suspend fun analyze(file: File): AudioInfo = withContext(Dispatchers.IO) {
        Log.d(TAG, "Iniciando análisis de archivo: ${file.name} (${file.length()} bytes)")
        if (!file.exists()) throw IllegalArgumentException("El archivo no existe: ${file.absolutePath}")
        if (file.length() == 0L) throw IllegalArgumentException("El archivo está vacío")

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)

            // Find audio track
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
                throw IllegalStateException("No se encontró pista de audio en el archivo")
            }

            val durationUs = audioFormat.getLong(MediaFormat.KEY_DURATION)
            val durationSeconds = durationUs / 1_000_000.0
            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = audioFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1)
            val bitrate = audioFormat.getIntegerOrDefault(MediaFormat.KEY_BIT_RATE, 0).toLong()
            val codec = audioFormat.getString(MediaFormat.KEY_MIME) ?: "unknown"
            val fileSize = file.length()

            // Estimate compressed size at target bitrate
            val estimatedCompressedSize = (durationSeconds * TARGET_BITRATE / 8 * 1.1).toLong()

            val needsCompression = fileSize > MAX_API_SIZE_BYTES ||
                    sampleRate > TARGET_SAMPLE_RATE * 2 ||
                    (bitrate > 0 && bitrate > TARGET_BITRATE * 2) ||
                    channels > 1

            val needsSplitting = estimatedCompressedSize > MAX_API_SIZE_BYTES

            val info = AudioInfo(
                durationSeconds = durationSeconds,
                bitrate = if (bitrate > 0) bitrate else (fileSize * 8 / durationSeconds).toLong(),
                sampleRate = sampleRate,
                channels = channels,
                codec = codec,
                fileSizeBytes = fileSize,
                needsCompression = needsCompression,
                needsSplitting = needsSplitting
            )
            
            Log.d(TAG, "Análisis completado: ${info.formattedDuration}, ${info.codec}, needsCompression=$needsCompression, needsSplitting=$needsSplitting")
            info
        } catch (e: Exception) {
            Log.e(TAG, "Error durante el análisis: ${e.message}", e)
            throw e
        } finally {
            extractor.release()
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int {
        return try {
            getInteger(key)
        } catch (_: Exception) {
            default
        }
    }
}
