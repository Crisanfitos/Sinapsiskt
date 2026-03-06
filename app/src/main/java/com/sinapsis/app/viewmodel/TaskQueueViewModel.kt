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
        // Cancel WorkManager job
        taskQueueManager.cancelTranscription(recordingId)
        
        // Ensure DB is updated to avoid zombie queued tasks
        viewModelScope.launch {
            val recording = repository.getById(recordingId)
            if (recording != null && (recording.status == RecordingEntity.STATUS_QUEUED ||
                recording.status == RecordingEntity.STATUS_COMPRESSING ||
                recording.status == RecordingEntity.STATUS_TRANSCRIBING)) {
                repository.updateStatus(recordingId, RecordingEntity.STATUS_RECORDED)
            }
        }
    }
}
