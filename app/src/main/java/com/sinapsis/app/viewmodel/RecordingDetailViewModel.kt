package com.sinapsis.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sinapsis.app.SinapsisApp
import com.sinapsis.app.data.db.RecordingEntity
import com.sinapsis.app.services.TranscriptionPipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

data class DetailUiState(
    val recording: RecordingEntity? = null,
    val isLoading: Boolean = true,
    val isTranscribing: Boolean = false,
    val isGeneratingNotes: Boolean = false,
    val isCompressing: Boolean = false,
    val pipelinePhase: TranscriptionPipeline.Phase? = null,
    val pipelineDetail: String = "",
    val transcriptionStep: Int = 0,
    val transcriptionTotalSteps: Int = 0,
    val compressLog: String? = null,
    val error: String? = null,
    val isDeleted: Boolean = false
)

class RecordingDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SinapsisApp
    private val repository = app.repository
    private val pipeline = app.transcriptionPipeline
    private val compressor = com.sinapsis.app.services.AudioCompressor()
    private val notesService = app.notesService
    private val wordExportService = app.wordExportService

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState

    fun loadRecording(id: Long) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val recording = repository.getById(id)
            _uiState.value = _uiState.value.copy(
                recording = recording,
                isLoading = false
            )
        }
    }

        fun compressAudio() {
        val recording = _uiState.value.recording ?: return
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isCompressing = true, compressLog = null, error = null)
                val inputFile = java.io.File(recording.audioUri)
                if (!inputFile.exists()) throw java.lang.Exception("Archivo de audio no encontrado")
                val outputFile = java.io.File(inputFile.parentFile, "compressed_debug_${System.currentTimeMillis()}.m4a")
                // Ejecutar compresión
                compressor.compress(inputFile, outputFile)
                val reduction = ((1.0 - outputFile.length().toDouble() / inputFile.length()) * 100).toInt()
                val logMsg = "Compresión completa: ${outputFile.length()} bytes (reducción $reduction%)"
                _uiState.value = _uiState.value.copy(isCompressing = false, compressLog = logMsg)
                android.widget.Toast.makeText(app, logMsg, android.widget.Toast.LENGTH_LONG).show()
                android.util.Log.d("AudioCompressorDebug", logMsg)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isCompressing = false, error = "Error al comprimir: ${e.message}")
                android.util.Log.e("AudioCompressorDebug", "Error: ${e.message}", e)
            }
        }
    }
        val recording = _uiState.value.recording ?: return
        if (!app.hasApiKey) {
            _uiState.value = _uiState.value.copy(error = "API Key no configurada")
            return
        }

        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(
                    isTranscribing = true,
                    error = null,
                    pipelinePhase = null,
                    pipelineDetail = ""
                )
                repository.updateStatus(recording.id, RecordingEntity.STATUS_TRANSCRIBING)

                val audioFile = File(recording.audioUri)
                if (!audioFile.exists()) {
                    throw Exception("Archivo de audio no encontrado")
                }

                val transcription = pipeline.execute(audioFile) { progress ->
                    _uiState.value = _uiState.value.copy(
                        pipelinePhase = progress.phase,
                        pipelineDetail = progress.detail,
                        transcriptionStep = progress.currentStep,
                        transcriptionTotalSteps = progress.totalSteps
                    )
                }

                repository.updateTranscription(
                    recording.id,
                    transcription,
                    RecordingEntity.STATUS_TRANSCRIBED
                )

                val updated = repository.getById(recording.id)
                _uiState.value = _uiState.value.copy(
                    recording = updated,
                    isTranscribing = false,
                    pipelinePhase = null,
                    pipelineDetail = ""
                )
            } catch (e: Exception) {
                repository.updateStatus(recording.id, RecordingEntity.STATUS_ERROR)
                val updated = repository.getById(recording.id)
                _uiState.value = _uiState.value.copy(
                    recording = updated,
                    isTranscribing = false,
                    pipelinePhase = null,
                    pipelineDetail = "",
                    error = "Error al transcribir: ${e.message}"
                )
            }
        }
    }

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

                repository.updateNotes(
                    recording.id,
                    notes,
                    RecordingEntity.STATUS_NOTES_GENERATED
                )

                val updated = repository.getById(recording.id)
                _uiState.value = _uiState.value.copy(
                    recording = updated,
                    isGeneratingNotes = false
                )
            } catch (e: Exception) {
                repository.updateStatus(recording.id, RecordingEntity.STATUS_ERROR)
                val updated = repository.getById(recording.id)
                _uiState.value = _uiState.value.copy(
                    recording = updated,
                    isGeneratingNotes = false,
                    error = "Error al generar apuntes: ${e.message}"
                )
            }
        }
    }

    fun compressAudio() {
        val recording = _uiState.value.recording ?: return
        val inputFile = java.io.File(recording.audioUri)
        if (!inputFile.exists()) {
            _uiState.value = _uiState.value.copy(error = "Archivo de audio no encontrado")
            return
        }
        viewModelScope.launch {
            try {
                _uiState.value = _uiState.value.copy(isCompressing = true, error = null)
                val outputFile = java.io.File(inputFile.parentFile, "compressed_debug.m4a")
                if (outputFile.exists()) outputFile.delete()
                compressor.compress(inputFile, outputFile)
                android.util.Log.d("RecordingDetailViewModel", "Compresión completada: ${outputFile.length()} bytes")
                // Show a toast via a simple side‑effect (could be observed by UI)
                // We'll reuse the error field to pass a short message (or add a new one)
                _uiState.value = _uiState.value.copy(isCompressing = false, compressLog = "Compresión ok: ${outputFile.length()} bytes")
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isCompressing = false, error = "Error al comprimir: ${e.message}")
            }
        }
    }

        val recording = _uiState.value.recording ?: return
        val notes = recording.notes ?: return

        viewModelScope.launch {
            try {
                val file = wordExportService.exportToWord(recording.title, notes)
                wordExportService.shareFile(file)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = "Error al exportar: ${e.message}"
                )
            }
        }
    }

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
