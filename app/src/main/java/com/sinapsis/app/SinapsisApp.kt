package com.sinapsis.app

import android.app.Application
import com.sinapsis.app.data.db.AppDatabase
import com.sinapsis.app.data.repository.RecordingRepository
import com.sinapsis.app.services.AudioAnalyzer
import com.sinapsis.app.services.AudioCompressor
import com.sinapsis.app.services.AudioRecorderService
import com.sinapsis.app.services.NotesService
import com.sinapsis.app.services.TranscriptionPipeline
import com.sinapsis.app.services.TranscriptionService
import com.sinapsis.app.services.WordExportService
import com.sinapsis.app.services.TaskQueueManager

class SinapsisApp : Application() {

    val database by lazy { AppDatabase.getDatabase(this) }
    val repository by lazy { RecordingRepository(database.recordingDao(), database.dailyUsageDao()) }
    val audioRecorder by lazy { AudioRecorderService(this) }

    val audioAnalyzer by lazy { AudioAnalyzer() }
    val audioCompressor by lazy { AudioCompressor() }
    val transcriptionService by lazy { TranscriptionService(apiKey) }
    val transcriptionPipeline by lazy {
        TranscriptionPipeline(this, audioAnalyzer, audioCompressor, transcriptionService)
    }
    
    val taskQueueManager by lazy { TaskQueueManager(this) }

    val notesService by lazy { NotesService(apiKey) }
    val wordExportService by lazy { WordExportService(this) }

    val apiKey: String
        get() = BuildConfig.OPENAI_API_KEY.ifEmpty {
            ""
        }

    val hasApiKey: Boolean
        get() = apiKey.isNotEmpty()
}
