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
    val isGeneratingNotes: Boolean = false,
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

    // ---------- TRANSCRIPCIÓN ----------
    fun transcribe() {
        val recording = _uiState.value.recording ?: return
        if (!app.hasApiKey) {
            _uiState.value = _uiState.value.copy(error = "API Key no configurada")
            return
        }
        
        // Encolamos la tarea en WorkManager en lugar de procesarla en línea
        taskQueueManager.enqueueTranscription(recording.id)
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
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isGeneratingNotes = true, error = null)
                repository.updateStatus(recording.id, RecordingEntity.STATUS_GENERATING_NOTES)
                val notes = notesService.generateNotes(transcription)
                repository.updateNotes(recording.id, notes, RecordingEntity.STATUS_NOTES_GENERATED)
                val updated = repository.getById(recording.id)
                _uiState.value = _uiState.value.copy(recording = updated, isGeneratingNotes = false)
            } catch (e: Exception) {
                repository.updateStatus(recording.id, RecordingEntity.STATUS_ERROR)
                val updated = repository.getById(recording.id)
                _uiState.value = _uiState.value.copy(recording = updated, isGeneratingNotes = false, error = "Error al generar apuntes: ${e.message}")
            }
        }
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
