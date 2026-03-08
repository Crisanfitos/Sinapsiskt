package com.sinapsis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {

    @Query("SELECT * FROM recordings ORDER BY created_at DESC")
    fun getAllRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun getRecordingById(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE id = :id")
    fun getRecordingByIdFlow(id: Long): Flow<RecordingEntity?>

    @Insert
    suspend fun insertRecording(recording: RecordingEntity): Long

    @Query("UPDATE recordings SET title = :title, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE recordings SET transcription = :transcription, status = :status, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateTranscription(id: Long, transcription: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE recordings SET notes = :notes, status = :status, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateNotes(id: Long, notes: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE recordings SET status = :status, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE recordings SET compressed_uri = :compressedUri, status = :status, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateCompressedUri(id: Long, compressedUri: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE recordings SET compression_progress = :progress, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateCompressionProgress(id: Long, progress: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE recordings SET transcription_progress = :progress, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateTranscriptionProgress(id: Long, progress: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM recordings WHERE status IN ('queued', 'compressing', 'transcribing', 'generating_notes') ORDER BY updated_at DESC")
    fun getActiveJobs(): Flow<List<RecordingEntity>>

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteRecording(id: Long)
}
