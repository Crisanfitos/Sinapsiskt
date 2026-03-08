package com.sinapsis.app.services

import android.app.Notification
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
import kotlinx.coroutines.launch
import java.io.File

class TranscriptionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_RECORDING_ID = "recording_id"
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "transcription_channel"
        private const val TAG = "TranscriptionWorker"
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
        val pipeline = app.transcriptionPipeline

        val recording = repository.getById(recordingId) ?: return Result.failure()

        Log.i(TAG, "Starting background transcription for recording $recordingId")

        // Update DB status to queued/starting
        repository.updateStatus(recordingId, RecordingEntity.STATUS_COMPRESSING)
        
        // Show initial foreground notification
        setForeground(createForegroundInfo(recording.title, 0))

        try {
            val audioFile = File(recording.audioUri)
            if (!audioFile.exists()) {
                Log.e(TAG, "Audio file not found: ${recording.audioUri}")
                repository.updateStatus(recordingId, RecordingEntity.STATUS_ERROR)
                return Result.failure()
            }

            val existingCompressedFile = recording.compressedUri?.let { File(it) }?.takeIf { it.exists() }

            val resultPair = pipeline.execute(
                audioFile = audioFile,
                existingCompressedFile = existingCompressedFile,
                isStopped = { isStopped }
            ) { progress ->
                // Update Foreground Notification periodically
                val title = "Procesando: ${recording.title}"
                val content = progress.detail
                setForegroundAsync(createForegroundInfo(title, progress.globalProgress, content))
                
                // Emit LiveData progress
                setProgressAsync(workDataOf(
                    "progress" to progress.globalProgress,
                    "phase" to progress.phase.name,
                    "detail" to progress.detail
                ))

                // Asynchronously update Room DB so we don't block the Pipeline thread
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    if (progress.phase == TranscriptionPipeline.Phase.COMPRESSING) {
                        repository.updateCompressionProgress(recordingId, progress.globalProgress)
                        repository.updateStatus(recordingId, RecordingEntity.STATUS_COMPRESSING)
                    } else if (progress.phase == TranscriptionPipeline.Phase.TRANSCRIBING || progress.phase == TranscriptionPipeline.Phase.SPLITTING) {
                        repository.updateTranscriptionProgress(recordingId, progress.globalProgress)
                        repository.updateStatus(recordingId, RecordingEntity.STATUS_TRANSCRIBING)
                    }
                }
            }

            val transcription = resultPair.first
            val newCompressedFile = resultPair.second

            // Ensure we save the newly created compressed file for future runs
            if (newCompressedFile != null && newCompressedFile.exists()) {
                repository.updateCompressedUri(recordingId, newCompressedFile.absolutePath, RecordingEntity.STATUS_TRANSCRIBING)
            }

            // Success
            repository.updateTranscriptionProgress(recordingId, 100)
            repository.updateCompressionProgress(recordingId, 100)
            repository.updateTranscription(recordingId, transcription, RecordingEntity.STATUS_TRANSCRIBED)
            
            // Increment daily transcription count
            val today = java.time.LocalDate.now().toString()
            repository.incrementDailyTranscriptionCount(today)
            
            Log.i(TAG, "Transcription completed for recording $recordingId")

            return Result.success(workDataOf("transcription" to transcription))

        } catch (e: CancellationException) {
            Log.w(TAG, "Transcription cancelled for $recordingId")
            repository.updateStatus(recordingId, RecordingEntity.STATUS_RECORDED)
            return Result.failure()
        } catch (e: Exception) {
            Log.e(TAG, "Error in transcription worker: ${e.message}", e)
            repository.updateStatus(recordingId, RecordingEntity.STATUS_ERROR)
            return Result.failure(workDataOf("error" to (e.message ?: "Unknown error")))
        }
    }

    private fun createForegroundInfo(title: String, progress: Int, content: String? = null): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content ?: "Progreso: $progress%")
            .setSmallIcon(android.R.drawable.ic_menu_upload) // Fallback icon
            .setOngoing(true)
            .setProgress(100, progress, false)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Transcripciones en segundo plano"
            val descriptionText = "Muestra el progreso de compresión y transcripción"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
}
