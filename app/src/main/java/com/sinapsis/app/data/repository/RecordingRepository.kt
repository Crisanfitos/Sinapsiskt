package com.sinapsis.app.data.repository

import com.sinapsis.app.data.db.RecordingDao
import com.sinapsis.app.data.db.RecordingEntity
import com.sinapsis.app.data.db.DailyUsageDao
import com.sinapsis.app.data.db.DailyUsageEntity
import kotlinx.coroutines.flow.Flow

class RecordingRepository(private val dao: RecordingDao, private val dailyUsageDao: DailyUsageDao) {

    suspend fun getDailyTranscriptionCount(date: String): Int {
        return dailyUsageDao.getUsageByDate(date)?.transcriptionsCount ?: 0
    }

    suspend fun incrementDailyTranscriptionCount(date: String) {
        val usage = dailyUsageDao.getUsageByDate(date)
        if (usage == null) {
            dailyUsageDao.insertUsage(DailyUsageEntity(date, 1))
        } else {
            dailyUsageDao.incrementUsage(date)
        }
    }

    val allRecordings: Flow<List<RecordingEntity>> = dao.getAllRecordings()

    suspend fun getById(id: Long): RecordingEntity? = dao.getRecordingById(id)
    
    fun getByIdFlow(id: Long): Flow<RecordingEntity?> = dao.getRecordingByIdFlow(id)

    suspend fun insert(recording: RecordingEntity): Long = dao.insertRecording(recording)

    suspend fun updateTranscription(id: Long, transcription: String, status: String) {
        dao.updateTranscription(id, transcription, status)
    }

    suspend fun updateTitle(id: Long, title: String) {
        dao.updateTitle(id, title)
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
