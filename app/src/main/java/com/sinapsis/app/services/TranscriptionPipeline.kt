package com.sinapsis.app.services

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Orchestrates the full transcription workflow:
 *   Phase 1: ANALYZE - inspect audio metadata
 *   Phase 2: COMPRESS - reduce bitrate/sample rate for optimal API upload
 *   Phase 3: TRANSCRIBE - upload to OpenAI Whisper (splitting if needed)
 *
 * Uses AudioAnalyzer, AudioCompressor, and TranscriptionService as
 * independent, composable building blocks.
 */
class TranscriptionPipeline(
    private val context: Context,
    private val analyzer: AudioAnalyzer,
    private val compressor: AudioCompressor,
    private val transcriptionService: TranscriptionService
) {
    companion object {
        private const val TAG = "TranscriptionPipeline"
    }

    enum class Phase {
        ANALYZING,
        COMPRESSING,
        SPLITTING,
        TRANSCRIBING
    }

    data class Progress(
        val phase: Phase,
        val detail: String,
        val currentStep: Int = 0,
        val totalSteps: Int = 0
    )

    /**
     * Processes an audio file through the full pipeline and returns the transcription.
     *
     * @param audioFile The original audio file (any supported format, any size)
     * @param onProgress Callback for progress updates across all phases
     * @return Complete transcription text
     */
    suspend fun execute(
        audioFile: File,
        onProgress: ((Progress) -> Unit)? = null
    ): String = withContext(Dispatchers.IO) {
    // Existing execute implementation
        Log.i(TAG, "Iniciando pipeline para: ${audioFile.absolutePath}")
        val tempFiles = mutableListOf<File>()

        try {
            // ─── Phase 1: ANALYZE ───
            Log.d(TAG, "Fase: ANALYZING")
            onProgress?.invoke(Progress(Phase.ANALYZING, "Analizando audio..."))
            val info = analyzer.analyze(audioFile)
            onProgress?.invoke(Progress(
                Phase.ANALYZING,
                "${info.formattedDuration} | ${info.formattedSize} | ${info.codec} ${info.sampleRate}Hz"
            ))

            // ─── Phase 2: COMPRESS (if needed) ───
            val fileToTranscribe: File
            if (info.needsCompression) {
                Log.d(TAG, "Fase: COMPRESSING")
                onProgress?.invoke(Progress(Phase.COMPRESSING, "Comprimiendo audio..."))

                val compressedFile = File(getTempDir(), "compressed_${System.currentTimeMillis()}.m4a")
                tempFiles.add(compressedFile)

                compressor.compress(audioFile, compressedFile)

                val reduction = ((1.0 - compressedFile.length().toDouble() / audioFile.length()) * 100).toInt()
                onProgress?.invoke(Progress(
                    Phase.COMPRESSING,
                    "Comprimido: ${formatSize(compressedFile.length())} (-$reduction%)"
                ))

                fileToTranscribe = compressedFile
            } else {
                Log.d(TAG, "Compresión no necesaria")
                fileToTranscribe = audioFile
            }

            // ─── Phase 3: SPLIT + TRANSCRIBE ───
            if (fileToTranscribe.length() > AudioAnalyzer.MAX_API_SIZE_BYTES) {
                // File still too large after compression -> split into segments
                Log.d(TAG, "Fase: SPLITTING (Tamaño: ${fileToTranscribe.length()} bytes)")
                onProgress?.invoke(Progress(Phase.SPLITTING, "Dividiendo audio en segmentos..."))

                val splitDir = File(getTempDir(), "segments_${System.currentTimeMillis()}")
                tempFiles.add(splitDir)

                // Calculate segment duration to keep each under 25MB
                val bytesPerSecond = fileToTranscribe.length().toDouble() / info.durationSeconds
                val maxSegmentSeconds = ((AudioAnalyzer.MAX_API_SIZE_BYTES * 0.9) / bytesPerSecond).toInt()
                    .coerceIn(60, 900) // between 1 and 15 minutes

                val segments = compressor.split(fileToTranscribe, splitDir, maxSegmentSeconds)

                onProgress?.invoke(Progress(
                    Phase.SPLITTING,
                    "${segments.size} segmentos generados"
                ))

                // Transcribe each segment
                Log.d(TAG, "Fase: TRANSCRIBING (${segments.size} segmentos)")
                val results = StringBuilder()
                segments.forEachIndexed { index, segment ->
                    onProgress?.invoke(Progress(
                        Phase.TRANSCRIBING,
                        "Transcribiendo segmento ${index + 1} de ${segments.size}...",
                        currentStep = index + 1,
                        totalSteps = segments.size
                    ))

                    val text = transcriptionService.transcribe(segment)
                    if (text.isNotBlank()) {
                        if (results.isNotEmpty()) results.append(" ")
                        results.append(text)
                    }
                }

                Log.i(TAG, "Pipeline finalizado con éxito (múltiples segmentos)")
                results.toString()
            } else {
                // Single file upload
                Log.d(TAG, "Fase: TRANSCRIBING (archivo único)")
                onProgress?.invoke(Progress(
                    Phase.TRANSCRIBING,
                    "Transcribiendo audio...",
                    currentStep = 1,
                    totalSteps = 1
                ))

                val result = transcriptionService.transcribe(fileToTranscribe)
                Log.i(TAG, "Pipeline finalizado con éxito (archivo único)")
                result
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error en el pipeline: ${e.message}", e)
            throw e
        } finally {
            // Clean up all temp files
            Log.d(TAG, "Limpiando archivos temporales (${tempFiles.size})")
            tempFiles.forEach { file ->
                if (file.isDirectory) file.deleteRecursively()
                else file.delete()
            }
        }
    }

    private fun getTempDir(): File {
        val dir = File(context.cacheDir, "transcription_temp")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }
}
