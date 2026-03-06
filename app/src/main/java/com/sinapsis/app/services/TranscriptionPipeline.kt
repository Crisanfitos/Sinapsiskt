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
        val globalProgress: Int = 0 // 0 to 100
    )

    /**
     * Processes an audio file through the full pipeline and returns the transcription.
     *
     * @param audioFile The original audio file (any supported format, any size)
     * @param existingCompressedFile Optional already compressed file to skip compression
     * @param isStopped Callback to check if the transcription was cancelled
     * @param onProgress Callback for global progress updates (0-100)
     * @return Pair containing the transcribed text and the generated compressed File (if any)
     */
    suspend fun execute(
        audioFile: File,
        existingCompressedFile: File? = null,
        isStopped: () -> Boolean = { false },
        onProgress: ((Progress) -> Unit)? = null
    ): Pair<String, File?> = withContext(Dispatchers.IO) {
    // Existing execute implementation
        Log.i(TAG, "Iniciando pipeline para: ${audioFile.absolutePath}")
        val tempFiles = mutableListOf<File>()
        var generatedCompressedFile: File? = null

        if (isStopped()) throw kotlinx.coroutines.CancellationException("Pipeline cancelled")

        try {
            // ─── Phase 1: ANALYZE ───
            Log.d(TAG, "Fase: ANALYZING")
            onProgress?.invoke(Progress(Phase.ANALYZING, "Analizando audio...", 0))
            val info = analyzer.analyze(audioFile)
            onProgress?.invoke(Progress(
                Phase.ANALYZING,
                "${info.formattedDuration} | ${info.formattedSize} | ${info.codec} ${info.sampleRate}Hz",
                5
            ))
            
            if (isStopped()) throw kotlinx.coroutines.CancellationException("Pipeline cancelled")

            // ─── Phase 2: COMPRESS (if needed) ───
            val fileToTranscribe: File
            if (existingCompressedFile != null && existingCompressedFile.exists()) {
                Log.d(TAG, "Fase: COMPRESSING (Skipped, file exists)")
                onProgress?.invoke(Progress(Phase.COMPRESSING, "Usando audio ya comprimido...", 30))
                fileToTranscribe = existingCompressedFile
            } else if (info.needsCompression) {
                Log.d(TAG, "Fase: COMPRESSING")
                onProgress?.invoke(Progress(Phase.COMPRESSING, "Comprimiendo audio...", 5))

                val compressedFile = File(getTempDir(), "compressed_${System.currentTimeMillis()}.m4a")
                tempFiles.add(compressedFile)

                try {
                    // Start with Transformer
                    compressor.compressWithTransformer(context, audioFile, compressedFile) { progress ->
                        if (isStopped()) throw kotlinx.coroutines.CancellationException("Pipeline cancelled")
                        // Progress from 5% to 30%
                        val globalProg = 5 + (progress * 0.25).toInt()
                        onProgress?.invoke(Progress(Phase.COMPRESSING, "Comprimiendo... ${progress}%", globalProg))
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.w(TAG, "Fallo en Transformer (${e.message}), usando fallback nativo...")
                    onProgress?.invoke(Progress(Phase.COMPRESSING, "Comprimiendo (método alternativo)...", 10))
                    if (compressedFile.exists()) compressedFile.delete()
                    compressor.compress(audioFile, compressedFile)
                }

                if (isStopped()) throw kotlinx.coroutines.CancellationException("Pipeline cancelled")
                
                val reduction = ((1.0 - compressedFile.length().toDouble() / audioFile.length()) * 100).toInt()
                onProgress?.invoke(Progress(
                    Phase.COMPRESSING,
                    "Comprimido: ${formatSize(compressedFile.length())} (-$reduction%)",
                    30
                ))

                fileToTranscribe = compressedFile
                generatedCompressedFile = compressedFile
            } else {
                Log.d(TAG, "Compresión no necesaria")
                onProgress?.invoke(Progress(Phase.COMPRESSING, "Compresión no necesaria", 30))
                fileToTranscribe = audioFile
            }

            // ─── Phase 3: SPLIT + TRANSCRIBE ───
            if (isStopped()) throw kotlinx.coroutines.CancellationException("Pipeline cancelled")
            
            // Base transcription starts at 30% and goes to 95%
            if (fileToTranscribe.length() > AudioAnalyzer.MAX_API_SIZE_BYTES) {
                // File still too large after compression -> split into segments
                Log.d(TAG, "Fase: SPLITTING (Tamaño: ${fileToTranscribe.length()} bytes)")
                onProgress?.invoke(Progress(Phase.SPLITTING, "Dividiendo audio en segmentos...", 30))

                val splitDir = File(getTempDir(), "segments_${System.currentTimeMillis()}")
                tempFiles.add(splitDir)

                // Calculate segment duration to keep each under 25MB
                // Use actual file bounds if info is from original uncompressed file
                val actualBytes = fileToTranscribe.length()
                val bytesPerSecond = actualBytes.toDouble() / info.durationSeconds
                val maxSegmentSeconds = ((AudioAnalyzer.MAX_API_SIZE_BYTES * 0.9) / bytesPerSecond).toInt()
                    .coerceIn(60, 900) // between 1 and 15 minutes

                val segments = compressor.split(fileToTranscribe, splitDir, maxSegmentSeconds)

                onProgress?.invoke(Progress(
                    Phase.SPLITTING,
                    "${segments.size} segmentos generados",
                    35
                ))

                if (isStopped()) throw kotlinx.coroutines.CancellationException("Pipeline cancelled")

                // Transcribe each segment
                Log.d(TAG, "Fase: TRANSCRIBING (${segments.size} segmentos)")
                val results = StringBuilder()
                segments.forEachIndexed { index, segment ->
                    if (isStopped()) throw kotlinx.coroutines.CancellationException("Pipeline cancelled")
                    
                    val segmentProg = 35 + ((index.toDouble() / segments.size) * 60.0).toInt()
                    onProgress?.invoke(Progress(
                        Phase.TRANSCRIBING,
                        "Transcribiendo parte ${index + 1}/${segments.size}...",
                        segmentProg
                    ))

                    val text = transcriptionService.transcribe(segment)
                    if (text.isNotBlank()) {
                        if (results.isNotEmpty()) results.append(" ")
                        results.append(text)
                    }
                }

                Log.i(TAG, "Pipeline finalizado con éxito (múltiples segmentos)")
                onProgress?.invoke(Progress(Phase.TRANSCRIBING, "¡Transcripción completada!", 100))
                
                generatedCompressedFile?.let { tempFiles.remove(it) }
                Pair(results.toString(), generatedCompressedFile)
            } else {
                // Single file upload
                Log.d(TAG, "Fase: TRANSCRIBING (archivo único)")
                onProgress?.invoke(Progress(
                    Phase.TRANSCRIBING,
                    "Transcribiendo audio (1/1)...",
                    50
                ))

                val result = transcriptionService.transcribe(fileToTranscribe)
                
                Log.i(TAG, "Pipeline finalizado con éxito (archivo único)")
                onProgress?.invoke(Progress(Phase.TRANSCRIBING, "¡Transcripción completada!", 100))
                
                generatedCompressedFile?.let { tempFiles.remove(it) }
                Pair(result, generatedCompressedFile)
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
