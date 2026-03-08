package com.sinapsis.app.services

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager

class TaskQueueManager(private val context: Context) {

    private val workManager = WorkManager.getInstance(context)

    /**
     * Enqueues a background transcription task for the given recording ID.
     */
    fun enqueueTranscription(recordingId: Long) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val inputData = Data.Builder()
            .putLong(TranscriptionWorker.KEY_RECORDING_ID, recordingId)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<TranscriptionWorker>()
            .setConstraints(constraints)
            .setInputData(inputData)
            .addTag("transcription")
            .addTag("recording_$recordingId")
            .build()

        // Keep it unique per recording to avoid duplicating tasks for the same audio
        workManager.enqueueUniqueWork(
            "transcription_work_$recordingId",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    /**
     * Enqueues a background notes generation task for the given recording ID.
     */
    fun enqueueNotesGeneration(recordingId: Long) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val inputData = Data.Builder()
            .putLong(NotesWorker.KEY_RECORDING_ID, recordingId)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<NotesWorker>()
            .setConstraints(constraints)
            .setInputData(inputData)
            .addTag("notes_generation")
            .addTag("recording_$recordingId")
            .build()

        // Keep it unique per recording
        workManager.enqueueUniqueWork(
            "notes_work_$recordingId",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    /**
     * Cancels an ongoing transcription task by recording ID.
     */
    fun cancelTranscription(recordingId: Long) {
        workManager.cancelUniqueWork("transcription_work_$recordingId")
    }

    /**
     * Cancels an ongoing notes generation task by recording ID.
     */
    fun cancelNotesGeneration(recordingId: Long) {
        workManager.cancelUniqueWork("notes_work_$recordingId")
    }

    /**
     * Exposes LiveData for a specific recording's work info.
     */
    fun getWorkInfoForRecording(recordingId: Long): LiveData<List<WorkInfo>> {
        return workManager.getWorkInfosForUniqueWorkLiveData("transcription_work_$recordingId")
    }

    /**
     * Exposes LiveData containing all ongoing transcription tasks.
     */
    fun getAllTranscriptionWorkInfos(): LiveData<List<WorkInfo>> {
        return workManager.getWorkInfosByTagLiveData("transcription")
    }
}
