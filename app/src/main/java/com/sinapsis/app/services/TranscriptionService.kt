package com.sinapsis.app.services

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Handles the raw HTTP upload of an audio file to the OpenAI Whisper API.
 * This function assumes the file is already in a valid format and under 25MB.
 */
class TranscriptionService(private val apiKey: String) {

    companion object {
        private const val TAG = "TranscriptionService"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(120, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val models = listOf("whisper-1", "gpt-4o-transcribe", "gpt-4o-mini-transcribe")

    /**
     * Transcribes a single audio file that must be <= 25MB and in a supported format.
     * Tries multiple models in order, falling back on failure.
     *
     * @param file Audio file to transcribe (must be <= 25MB)
     * @return The transcription text
     * @throws Exception if all models fail
     */
    suspend fun transcribe(file: File): String = withContext(Dispatchers.IO) {
        Log.d(TAG, "Iniciando transcripción de: ${file.name} (${file.length()} bytes)")
        if (!file.exists()) throw IllegalArgumentException("Audio file not found: ${file.absolutePath}")
        if (file.length() > 25 * 1024 * 1024) {
            throw IllegalArgumentException("File exceeds 25MB limit (${file.length()} bytes). Compress or split first.")
        }

        val mimeType = getMimeType(file)
        var lastError: Exception? = null

        for (model in models) {
            try {
                Log.d(TAG, "Intentando con modelo: $model")
                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "file",
                        file.name,
                        file.asRequestBody(mimeType.toMediaType())
                    )
                    .addFormDataPart("model", model)
                    .addFormDataPart("language", "es")
                    .addFormDataPart("response_format", "text")
                    .build()

                val request = Request.Builder()
                    .url("https://api.openai.com/v1/audio/transcriptions")
                    .header("Authorization", "Bearer $apiKey")
                    .post(requestBody)
                    .build()

                val response = client.newCall(request).execute()
                val body = response.body?.string()?.trim() ?: ""

                if (response.isSuccessful && body.isNotEmpty()) {
                    Log.d(TAG, "Transcripción exitosa con modelo $model. Longitud del texto: ${body.length}")
                    return@withContext body
                } else {
                    val errorMsg = "API error ${response.code} con modelo $model: $body"
                    Log.w(TAG, errorMsg)
                    lastError = Exception(errorMsg)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error durante la llamada a la API con modelo $model: ${e.message}")
                lastError = e
            }
        }

        Log.e(TAG, "La transcripción falló con todos los modelos")
        throw lastError ?: Exception("La transcripción falló con todos los modelos")
    }

    private fun getMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "mp3", "mpga", "mpeg" -> "audio/mpeg"
            "mp4", "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            "webm" -> "audio/webm"
            "flac" -> "audio/flac"
            else -> "audio/mpeg"
        }
    }
}
