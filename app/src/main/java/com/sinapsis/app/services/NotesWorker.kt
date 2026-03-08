package com.sinapsis.app.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sinapsis.app.R
import com.sinapsis.app.SinapsisApp
import com.sinapsis.app.data.db.RecordingEntity
import kotlinx.coroutines.CancellationException

class NotesWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_RECORDING_ID = "recording_id"
        const val NOTIFICATION_ID = 2001
        const val CHANNEL_ID = "notes_channel"
        private const val TAG = "NotesWorker"
    }

    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        createNotificationChannel()
    }

    override suspend fun doWork(): Result {
        val recordingId = inputData.getLong(KEY_RECORDING_ID, -1)
        if (recordingId == -1L) return Result.failure()

        val app = applicationContext as SinapsisApp
        val repository = app.repository
        val notesService = app.notesService

        val recording = repository.getById(recordingId) ?: return Result.failure()
        val transcription = recording.transcription

        if (transcription.isNullOrEmpty()) {
            return Result.failure(workDataOf("error" to "No transcription available"))
        }

        if (!app.hasApiKey) {
            return Result.failure(workDataOf("error" to "No API key configured"))
        }

        Log.i(TAG, "Starting background notes generation for recording $recordingId")

        // Update DB status to generating notes
        repository.updateStatus(recordingId, RecordingEntity.STATUS_GENERATING_NOTES)
        
        // Show initial foreground notification
        setForeground(createForegroundInfo(recording.title, "Conectando modelo de Inteligencia Artificial..."))

        try {
            val notes = notesService.generateNotes(transcription)

            // Success
            repository.updateNotes(recordingId, notes, RecordingEntity.STATUS_NOTES_GENERATED)
            Log.i(TAG, "Notes generation completed for recording $recordingId")

            return Result.success(workDataOf("notes" to notes))

        } catch (e: CancellationException) {
            Log.w(TAG, "Notes generation cancelled for $recordingId")
            repository.updateStatus(recordingId, RecordingEntity.STATUS_TRANSCRIBED)
            return Result.failure()
        } catch (e: Exception) {
            Log.e(TAG, "Error in notes worker: ${e.message}", e)
            repository.updateStatus(recordingId, RecordingEntity.STATUS_ERROR)
            return Result.failure(workDataOf("error" to (e.message ?: "Unknown error")))
        }
    }

    private fun createForegroundInfo(title: String, content: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("Generando Apuntes: $title")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_menu_edit) // Fallback icon
            .setOngoing(true)
            .setProgress(0, 0, true) // Indeterminate progress spinner
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Generador de Apuntes"
            val descriptionText = "Muestra el estado de la generación de apuntes"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
}
