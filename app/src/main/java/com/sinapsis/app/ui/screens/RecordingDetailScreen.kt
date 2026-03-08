package com.sinapsis.app.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import com.sinapsis.app.data.db.RecordingEntity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinapsis.app.services.TranscriptionPipeline
import com.sinapsis.app.ui.components.AudioPlayer
import com.sinapsis.app.ui.components.getStatusInfo
import com.sinapsis.app.ui.theme.SinapsisColors
import com.sinapsis.app.viewmodel.RecordingDetailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingDetailScreen(
    recordingId: Long,
    onNavigateBack: () -> Unit,
    viewModel: RecordingDetailViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showRetranscribeDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(recordingId) {
        viewModel.loadRecording(recordingId)
    }

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) onNavigateBack()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    var showEditTitleDialog by remember { mutableStateOf(false) }
    var editTitleText by remember { mutableStateOf("") }

    // Diálogo de confirmación para eliminar
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Eliminar grabación") },
            text = { Text("¿Estás seguro de que deseas eliminar esta grabación? Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteRecording()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = SinapsisColors.Error)
                ) { Text("Eliminar") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancelar") }
            },
            containerColor = SinapsisColors.Surface,
            titleContentColor = SinapsisColors.TextPrimary,
            textContentColor = SinapsisColors.TextSecondary
        )
    }

    // Diálogo para editar el título
    if (showEditTitleDialog) {
        AlertDialog(
            onDismissRequest = { showEditTitleDialog = false },
            title = { Text("Renombrar grabación") },
            text = {
                OutlinedTextField(
                    value = editTitleText,
                    onValueChange = { editTitleText = it },
                    label = { Text("Nuevo nombre") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SinapsisColors.Primary,
                        unfocusedBorderColor = SinapsisColors.TextTertiary,
                        focusedLabelColor = SinapsisColors.Primary,
                        cursorColor = SinapsisColors.Primary,
                        focusedTextColor = SinapsisColors.TextPrimary,
                        unfocusedTextColor = SinapsisColors.TextPrimary
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (editTitleText.isNotBlank()) {
                            viewModel.updateTitle(editTitleText.trim())
                        }
                        showEditTitleDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = SinapsisColors.Primary)
                ) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditTitleDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = SinapsisColors.TextSecondary)
                ) { Text("Cancelar") }
            },
            containerColor = SinapsisColors.Surface,
            titleContentColor = SinapsisColors.TextPrimary,
            textContentColor = SinapsisColors.TextPrimary

        )
    }

    // Diálogo de confirmación para re-transcribir
    if (showRetranscribeDialog) {
        AlertDialog(
            onDismissRequest = { showRetranscribeDialog = false },
            title = { Text("Re-transcribir audio") },
            text = { Text("¿Deseas volver a empezar el proceso de transcripción? Se borrará la transcripción actual y los apuntes generados.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRetranscribeDialog = false
                        viewModel.transcribe()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = SinapsisColors.Accent)
                ) { Text("Confirmar") }
            },
            dismissButton = {
                TextButton(onClick = { showRetranscribeDialog = false }) { Text("Cancelar") }
            },
            containerColor = SinapsisColors.Surface,
            titleContentColor = SinapsisColors.TextPrimary,
            textContentColor = SinapsisColors.TextSecondary
        )
    }

    Scaffold(
        containerColor = SinapsisColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { 
                            editTitleText = uiState.recording?.title ?: ""
                            showEditTitleDialog = true 
                        }
                    ) {
                        Text(
                            text = uiState.recording?.title ?: "Detalle",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Editar título",
                            tint = SinapsisColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = SinapsisColors.TextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showDeleteDialog = true }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Eliminar",
                            tint = SinapsisColors.Error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SinapsisColors.Background,
                    titleContentColor = SinapsisColors.TextPrimary
                )
            )
        }
    ) { padding ->
        val recording = uiState.recording

        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = SinapsisColors.Primary)
            }
        } else if (recording == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Grabación no encontrada", color = SinapsisColors.TextSecondary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status badge
                val statusInfo = getStatusInfo(recording.status)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusInfo.color.copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = statusInfo.icon,
                        contentDescription = null,
                        tint = statusInfo.color,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = statusInfo.label,
                        color = statusInfo.color,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Audio player
                SectionCard(title = "Audio") {
                    AudioPlayer(
                        audioUri = recording.audioUri,
                        durationSeconds = recording.duration
                    )
                }

                // Transcription section
                SectionCard(
                    title = "Transcripción",
                    action = {
                        if (!recording.transcription.isNullOrEmpty()) {
                            IconButton(
                                onClick = {
                                    val formatted = formatTranscriptionForClipboard(recording.transcription)
                                    clipboardManager.setText(AnnotatedString(formatted))
                                    Toast.makeText(context, "Transcripción copiada", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copiar",
                                    tint = SinapsisColors.Accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                ) {
                    val isActiveTask = recording.status == RecordingEntity.STATUS_QUEUED || 
                                       recording.status == RecordingEntity.STATUS_COMPRESSING || 
                                       recording.status == RecordingEntity.STATUS_TRANSCRIBING
                    if (recording.transcription.isNullOrEmpty()) {
                        if (isActiveTask) {
                            val progressText = when (recording.status) {
                                RecordingEntity.STATUS_QUEUED -> "En cola..."
                                RecordingEntity.STATUS_COMPRESSING -> "Comprimiendo (${recording.compressionProgress}%)"
                                RecordingEntity.STATUS_TRANSCRIBING -> "Transcribiendo (${recording.transcriptionProgress}%)"
                                else -> "Procesando..."
                            }
                            val progressValue = when (recording.status) {
                                RecordingEntity.STATUS_COMPRESSING -> recording.compressionProgress / 100f
                                RecordingEntity.STATUS_TRANSCRIBING -> recording.transcriptionProgress / 100f
                                else -> 0f
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(
                                    color = SinapsisColors.Accent,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    progressText,
                                    color = SinapsisColors.TextSecondary,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { progressValue.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = SinapsisColors.Accent,
                                    trackColor = SinapsisColors.SurfaceLight
                                )
                            }
                        } else {
                            Button(
                                onClick = { viewModel.transcribe() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SinapsisColors.Accent
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Transcribir con Whisper")
                            }
                        }
                    } else {
                        // Cuadro de texto con scroll y tamaño máximo
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 250.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = recording.transcription,
                                color = SinapsisColors.TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 22.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedButton(
                            onClick = { showRetranscribeDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            enabled = !isActiveTask,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SinapsisColors.TextSecondary
                            )
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Re-transcribir", fontSize = 13.sp)
                        }
                    }
                }

                // Notes section
                SectionCard(title = "Apuntes Finales Estructurados") {
                    if (recording.notes.isNullOrEmpty()) {
                        if (recording.status == RecordingEntity.STATUS_GENERATING_NOTES) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CircularProgressIndicator(
                                    color = SinapsisColors.Accent,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    "Generando apuntes médicos (3 fases)...",
                                    color = SinapsisColors.TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        } else {
                            Button(
                                onClick = { viewModel.generateNotes() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SinapsisColors.Primary
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                enabled = !recording.transcription.isNullOrEmpty()
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generar apuntes (Proceso Médico IA)")
                            }

                            if (recording.transcription.isNullOrEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Primero debes transcribir el audio",
                                    color = SinapsisColors.TextTertiary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    } else {
                        // Cuadro de texto con scroll y tamaño máximo para apuntes
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 400.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = recording.notes,
                                color = SinapsisColors.TextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 22.sp
                            )
                        }
                    }
                }

                // Export button
                if (!recording.notes.isNullOrEmpty()) {
                    Button(
                        onClick = { viewModel.exportToWord() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SinapsisColors.Success
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Exportar Documento Médico a Word")
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private fun formatTranscriptionForClipboard(text: String): String {
    return """
        # Transcripción de Clase Médica
        
        ${text.replace("\n", "\n\n")}
        
        ---
        *Generado automáticamente por SinapsisKt*
    """.trimIndent()
}



@Composable
private fun SectionCard(
    title: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SinapsisColors.Surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = SinapsisColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                action?.invoke()
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
