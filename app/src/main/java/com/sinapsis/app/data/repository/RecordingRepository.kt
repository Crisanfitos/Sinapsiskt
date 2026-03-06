package com.sinapsis.app.data.repository

import com.sinapsis.app.data.db.RecordingDao
import com.sinapsis.app.data.db.RecordingEntity
import kotlinx.coroutines.flow.Flow

class RecordingRepository(private val dao: RecordingDao) {

    val allRecordings: Flow<List<RecordingEntity>> = dao.getAllRecordings()

    suspend fun getById(id: Long): RecordingEntity? = dao.getRecordingById(id)
    
    fun getByIdFlow(id: Long): Flow<RecordingEntity?> = dao.getRecordingByIdFlow(id)

    suspend fun insert(recording: RecordingEntity): Long = dao.insertRecording(recording)

    suspend fun updateTranscription(id: Long, transcription: String, status: String) {
        dao.updateTranscription(id, transcription, status)
    }

    suspend fun updateNotes(id: Long, notes: String, status: String) {
        dao.updateNotes(id, notes, status)
    }

    suspend fun updateStatus(id: Long, status: String) {
        dao.updateStatus(id, status)
    }

    suspend fun updateCompressedUri(id: Long, compressedUri: String, status: String) {
        dao.updateCompressedUri(id, compressedUri, status)
    }

    suspend fun updateCompressionProgress(id: Long, progress: Int) {
        dao.updateCompressionProgress(id, progress)
    }

    suspend fun updateTranscriptionProgress(id: Long, progress: Int) {
        dao.updateTranscriptionProgress(id, progress)
    }

    fun getActiveJobs(): Flow<List<RecordingEntity>> = dao.getActiveJobs()

    suspend fun delete(id: Long) {
        dao.deleteRecording(id)
    }
}
