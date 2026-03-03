package com.sinapsis.app.services

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AudioRecorderService(private val context: Context) {

    private var recorder: MediaRecorder? = null
    var isRecording = false
        private set

    private var currentOutputFile: File? = null

    fun startRecording(titlePrefix: String = "Grabacion"): File {
        val storageDir = context.getExternalFilesDir(null)
            ?: throw IllegalStateException("Almacenamiento no disponible")
            
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }

        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "${titlePrefix.replace(" ", "_").take(20)}_$timeStamp.m4a"
        val outputFile = File(storageDir, fileName)

        recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setOutputFile(outputFile.absolutePath)
            prepare()
            start()
        }

        isRecording = true
        currentOutputFile = outputFile
        return outputFile
    }

    fun pauseRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            recorder?.pause()
        }
    }

    fun resumeRecording() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            recorder?.resume()
        }
    }

    fun stopRecording(): File? {
        try {
            recorder?.apply {
                stop()
                release()
            }
        } catch (e: Exception) {
            // Ignorar errores al detener prematuramente
        }
        recorder = null
        isRecording = false
        return currentOutputFile
    }
}
