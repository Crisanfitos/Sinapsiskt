package com.sinapsis.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sinapsis.app.SinapsisApp
import com.sinapsis.app.data.db.RecordingEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TaskQueueViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as SinapsisApp).repository
    private val taskQueueManager = (application as SinapsisApp).taskQueueManager

    val activeTasks: StateFlow<List<RecordingEntity>> = repository.getActiveJobs()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun cancelTask(recordingId: Long) {
        viewModelScope.launch {
            val recording = repository.getById(recordingId) ?: return@launch
            
            if (recording.status == RecordingEntity.STATUS_GENERATING_NOTES) {
                taskQueueManager.cancelNotesGeneration(recordingId)
                repository.updateStatus(recordingId, RecordingEntity.STATUS_TRANSCRIBED)
            } else if (recording.status == RecordingEntity.STATUS_QUEUED ||
                recording.status == RecordingEntity.STATUS_COMPRESSING ||
                recording.status == RecordingEntity.STATUS_TRANSCRIBING
            ) {
                taskQueueManager.cancelTranscription(recordingId)
                repository.updateStatus(recordingId, RecordingEntity.STATUS_RECORDED)
            }
        }
    }
}
