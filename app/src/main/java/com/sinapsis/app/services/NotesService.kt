package com.sinapsis.app.services

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class NotesService(private val apiKey: String) {

    companion object {
        private const val TAG = "NotesService"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(120, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun generateNotes(transcription: String): String = withContext(Dispatchers.IO) {
        Log.i(TAG, "Iniciando proceso de generación de apuntes médicos en 3 fases.")

        // Fase 1: Análisis y Anotaciones del Revisor
        val phase1Result = runPhase1(transcription)
        Log.i(TAG, "Fase 1 (Anotaciones del Revisor) completada.")

        // Fase 2: Transcripción Mejorada (Explicativa)
        val phase2Result = runPhase2(transcription, phase1Result)
        Log.i(TAG, "Fase 2 (Transcripción Mejorada) completada.")

        // Fase 3: Documento Estructurado Final
        val finalResult = runPhase3(phase2Result)
        Log.i(TAG, "Fase 3 (Documento Final) completada. Proceso finalizado.")

        finalResult
    }

    private suspend fun runPhase1(transcription: String): String {
        val systemPrompt = """Eres un experto médico y revisor académico. Tu tarea es realizar la FASE 1 de procesamiento de una transcripción médica.

INSTRUCCIONES:
1.  Lee la transcripción y genera un documento de "Anotaciones del Revisor".
2.  Identifica términos técnicos, siglas, fármacos o frases incompletas y rellena los huecos contextuales basados en el conocimiento médico estándar.
3.  Explica qué significa cada concepto mencionado y añade notas sobre a qué se puede estar refiriendo el ponente.
4.  NUNCA dejes información de lado. Si algo es dudoso, pon entre paréntesis la parte original y cíitala para revisión humana: `(Transcripción original: '...') [Requiere revisión]`.
5.  El documento resultante debe ser detallado y extenso, actuando como una "guía de lectura" de la transcripción.
6.  Sé concienzudo y no te dejes ningún aspecto de la transcripción detrás.

OBJETIVO: Convertir el texto crudo en un borrador enriquecido con contexto médico profesional."""
        return callOpenAI(systemPrompt, "Realiza la FASE 1 para la siguiente transcripción:\n\n$transcription")
    }

    private suspend fun runPhase2(transcription: String, reviewNotes: String): String {
        val systemPrompt = """Eres un docente de medicina experto. Tu tarea es realizar la FASE 2: Generar una "Transcripción Mejorada".

INSTRUCCIONES:
1.  Utiliza la Transcripción Original y las Anotaciones del Revisor de la Fase 1.
2.  Redacta un texto que fusione ambos documentos en un formato de EXPLICACIÓN DISTENDIDA Y DETALLADA. No debe ser una lista de puntos, sino un discurso fluido, profesional y educativo.
3.  Asegúrate de que este documento sea igual o MÁS LARGO que la transcripción original. NO RESUMAS. El objetivo es una explicación detallada.
4.  Mantén la fidelidad absoluta a lo dicho, pero exprésalo de forma clara, corrigiendo posibles errores de dicción y estructurando las ideas lógicamente.

OBJETIVO: Un texto que se lea como un capítulo de un libro de texto o una clase magistral, basado en la transcripción y las notas."""
        val content = """# Transcripción Original:
$transcription

# Anotaciones del Revisor (Fase 1):
$reviewNotes

Ahora, genera la "Transcripción Mejorada" (Fase 2) basándote en ambos documentos."""
        return callOpenAI(systemPrompt, content)
    }

    private suspend fun runPhase3(enhancedTranscription: String): String {
        val systemPrompt = """Eres un especialista en metodología de estudio médico. Tu tarea es realizar la FASE 3: Generar el "Documento Final Estructurado".

INSTRUCCIONES:
1.  Analiza la Transcripción Mejorada de la Fase 2.
2.  Detecta el EJE CENTRAL del contexto (el tema médico principal).
3.  Estructura el documento final basándote en ese eje central, organizando temas y conceptos de forma jerárquica.
4.  FORMATO REQUERIDO (Usa Markdown estricto):
    -   `# Título Principal (Eje Central)`
    -   `## Introducción y Contexto Clínico`
    -   `## Desarrollo Estructurado` (Usa tablas para comparativas, dosis, clasificaciones, etc., si aplica)
    -   `## Conceptos Clave Detallados` (Explicación profunda, no un simple listado)
    -   `## Glosario y Observaciones` (Incluye un glosario de términos y cualquier anotación que requiera revisión humana citada en fases previas).
5.  REGLA DE ORO: Fidelidad total al contenido. Sé siempre fiel a lo que se dice. El documento final debe ser más largo y detallado que el original, no un resumen.

OBJETIVO: Un documento médico impecable, estructurado y extremadamente detallado para estudio."""
        return callOpenAI(systemPrompt, "Crea el Documento Final Estructurado (Fase 3) a partir de esta transcripción mejorada:\n\n$enhancedTranscription")
    }

    private suspend fun callOpenAI(systemPrompt: String, userContent: String): String {
        Log.d(TAG, "Llamando a OpenAI con modelo gpt-4o. System prompt: ${systemPrompt.substring(0, 80)}...")
        val messagesArray = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userContent)
            })
        }

        val jsonBody = JSONObject().apply {
            put("model", "gpt-4o") // Usamos el modelo más reciente
            put("messages", messagesArray)
            put("temperature", 0.3) // Temperatura baja para mantener la fidelidad
            put("max_tokens", 4096)
        }

        /*
        val jsonBody = JSONObject().apply {
    put("model", "gpt-4o-mini") // Más rápido y mucho más barato para textos largos
    put("messages", messagesArray)
    put("temperature", 0.4) // Un balance perfecto entre fidelidad y buena redacción
    put("max_tokens", 4096)
    // Opcional: añadir penalización de presencia si ves que repite mucho las mismas frases
    // put("presence_penalty", 0.2)
}

         */

        val requestBody = jsonBody.toString().toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            val errorBody = response.body?.string()
            Log.e(TAG, "Error en la API de OpenAI ($systemPrompt): ${response.code} - $errorBody")
            throw Exception("Error en la API (${response.code}): $errorBody")
        }

        val responseBody = response.body?.string() ?: throw Exception("Respuesta vacía de la API")
        val jsonResponse = JSONObject(responseBody)
        val choices = jsonResponse.getJSONArray("choices")
        val message = choices.getJSONObject(0).getJSONObject("message")
        return message.getString("content").trim()
    }
}
