package com.sinapsis.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.widget.Toast
import com.sinapsis.app.SinapsisApp
import com.sinapsis.app.data.db.RecordingEntity
import com.sinapsis.app.services.AudioCompressor
import com.sinapsis.app.services.TranscriptionPipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

// Estado UI para la pantalla de detalle de grabación
data class DetailUiState(
    val recording: RecordingEntity? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
    val isDeleted: Boolean = false
)

class RecordingDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SinapsisApp
    private val repository = app.repository
    private val taskQueueManager = app.taskQueueManager
    private val notesService = app.notesService
    private val wordExportService = app.wordExportService

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState

    fun loadRecording(id: Long) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            repository.getByIdFlow(id).collect { recording ->
                _uiState.value = _uiState.value.copy(
                    recording = recording,
                    isLoading = false
                )
            }
        }
    }

    fun updateTitle(newTitle: String) {
        val recording = _uiState.value.recording ?: return
        viewModelScope.launch {
            repository.updateTitle(recording.id, newTitle)
        }
    }

    // ---------- TRANSCRIPCIÓN ----------
    fun transcribe() {
        val recording = _uiState.value.recording ?: return
        if (!app.hasApiKey) {
            _uiState.value = _uiState.value.copy(error = "API Key no configurada")
            return
        }

        viewModelScope.launch {
            val today = java.time.LocalDate.now().toString()
            val count = repository.getDailyTranscriptionCount(today)
            if (count >= 3) {
                _uiState.value = _uiState.value.copy(error = "Has alcanzado el límite de 3 transcripciones por hoy")
                return@launch
            }
            
            // Encolamos la tarea en WorkManager en lugar de procesarla en línea
            taskQueueManager.enqueueTranscription(recording.id)
        }
    }

    // ---------- GENERAR APUNTES ----------
    fun generateNotes() {
        val recording = _uiState.value.recording ?: return
        val transcription = recording.transcription
        if (transcription.isNullOrEmpty()) {
            _uiState.value = _uiState.value.copy(error = "Primero debes transcribir el audio")
            return
        }
        if (!app.hasApiKey) {
            _uiState.value = _uiState.value.copy(error = "API Key no configurada")
            return
        }
        
        // Encolamos la tarea en WorkManager
        taskQueueManager.enqueueNotesGeneration(recording.id)
    }

    // ---------- EXPORTAR A WORD ----------
    fun exportToWord() {
        val recording = _uiState.value.recording ?: return
        val notes = recording.notes ?: return
        viewModelScope.launch {
            try {
                val file = wordExportService.exportToWord(recording.title, notes)
                wordExportService.shareFile(file)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = "Error al exportar: ${e.message}")
            }
        }
    }

    // ---------- ELIMINAR ----------
    fun deleteRecording() {
        val recording = _uiState.value.recording ?: return
        viewModelScope.launch {
            try {
                File(recording.audioUri).delete()
            } catch (_: Exception) {}
            repository.delete(recording.id)
            _uiState.value = _uiState.value.copy(isDeleted = true)
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
}
