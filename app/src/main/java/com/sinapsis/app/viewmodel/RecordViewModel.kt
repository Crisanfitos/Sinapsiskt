package com.sinapsis.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sinapsis.app.SinapsisApp
import com.sinapsis.app.data.db.RecordingEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

data class RecordUiState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val durationSeconds: Long = 0,
    val title: String = "",
    val savedRecordingId: Long? = null,
    val error: String? = null
)

class RecordViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SinapsisApp
    private val recorder = app.audioRecorder
    private val repository = app.repository

    private val _uiState = MutableStateFlow(RecordUiState())
    val uiState: StateFlow<RecordUiState> = _uiState

    private var recordingFile: File? = null
    private var timerJob: kotlinx.coroutines.Job? = null
    private var startTime: Long = 0
    private var pausedDuration: Long = 0
    private var pauseStartTime: Long = 0

    fun updateTitle(title: String) {
        _uiState.value = _uiState.value.copy(title = title)
    }

    fun startRecording() {
        try {
            val title = _uiState.value.title.ifEmpty { "Grabación sin título" }
            recordingFile = recorder.startRecording(title)
            startTime = System.currentTimeMillis()
            pausedDuration = 0

            _uiState.value = _uiState.value.copy(
                isRecording = true,
                isPaused = false,
                durationSeconds = 0,
                error = null
            )

            startTimer()
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(error = "Error al iniciar grabación: ${e.message}")
        }
    }

    fun pauseRecording() {
        recorder.pauseRecording()
        pauseStartTime = System.currentTimeMillis()
        _uiState.value = _uiState.value.copy(isPaused = true)
    }

    fun resumeRecording() {
        if (pauseStartTime > 0) {
            pausedDuration += System.currentTimeMillis() - pauseStartTime
            pauseStartTime = 0
        }
        recorder.resumeRecording()
        _uiState.value = _uiState.value.copy(isPaused = false)
    }

    fun stopRecording() {
        timerJob?.cancel()
        val file = recorder.stopRecording()

        if (file != null && file.exists()) {
            val duration = _uiState.value.durationSeconds
            val title = _uiState.value.title.ifEmpty { "Grabación sin título" }

            viewModelScope.launch {
                val recording = RecordingEntity(
                    title = title,
                    audioUri = file.absolutePath,
                    duration = duration
                )
                val id = repository.insert(recording)
                _uiState.value = RecordUiState(savedRecordingId = id)
            }
        } else {
            _uiState.value = RecordUiState(error = "Error al guardar la grabación")
        }
    }

    fun saveUploadedFile(file: File, title: String, duration: Long) {
        viewModelScope.launch {
            val recording = RecordingEntity(
                title = title.ifEmpty { "Audio importado" },
                audioUri = file.absolutePath,
                duration = duration
            )
            val id = repository.insert(recording)
            _uiState.value = _uiState.value.copy(savedRecordingId = id)
        }
    }

    fun resetSavedState() {
        _uiState.value = RecordUiState()
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    private fun startTimer() {
        timerJob = viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(1000)
                if (!_uiState.value.isPaused) {
                    val elapsed = System.currentTimeMillis() - startTime - pausedDuration
                    _uiState.value = _uiState.value.copy(durationSeconds = elapsed / 1000)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (recorder.isRecording) {
            recorder.stopRecording()
        }
        timerJob?.cancel()
    }
}
