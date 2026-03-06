package com.sinapsis.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val title: String,

    @ColumnInfo(name = "audio_uri")
    val audioUri: String,

    val duration: Long = 0,

    val transcription: String? = null,

    val notes: String? = null,

    val status: String = "recorded",

    @ColumnInfo(name = "compressed_uri")
    val compressedUri: String? = null,

    @ColumnInfo(name = "compression_progress")
    val compressionProgress: Int = 0,

    @ColumnInfo(name = "transcription_progress")
    val transcriptionProgress: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_RECORDED = "recorded"
        const val STATUS_QUEUED = "queued"
        const val STATUS_COMPRESSING = "compressing"
        const val STATUS_TRANSCRIBING = "transcribing"
        const val STATUS_TRANSCRIBED = "transcribed"
        const val STATUS_GENERATING_NOTES = "generating_notes"
        const val STATUS_NOTES_GENERATED = "notes_generated"
        const val STATUS_ERROR = "error"
    }
}
