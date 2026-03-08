package com.sinapsis.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinapsis.app.data.db.RecordingEntity
import com.sinapsis.app.ui.theme.SinapsisColors
import com.sinapsis.app.viewmodel.TaskQueueViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskQueueScreen(
    viewModel: TaskQueueViewModel = viewModel()
) {
    val activeTasks by viewModel.activeTasks.collectAsState()

    Scaffold(
        containerColor = SinapsisColors.Background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Cola de Tareas",
                        color = SinapsisColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SinapsisColors.Surface
                )
            )
        }
    ) { padding ->
        if (activeTasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(SinapsisColors.Background),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No hay tareas activas o en cola",
                    color = SinapsisColors.TextTertiary,
                    fontSize = 16.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(SinapsisColors.Background)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(vertical = 16.dp)
            ) {
                items(activeTasks, key = { it.id }) { task ->
                    TaskQueueItem(
                        task = task,
                        onCancel = { viewModel.cancelTask(task.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun TaskQueueItem(
    task: RecordingEntity,
    onCancel: () -> Unit
) {
    val progress = when (task.status) {
        RecordingEntity.STATUS_QUEUED -> 0
        RecordingEntity.STATUS_COMPRESSING -> task.compressionProgress.coerceIn(0, 100)
        RecordingEntity.STATUS_TRANSCRIBING -> task.transcriptionProgress.coerceIn(0, 100)
        RecordingEntity.STATUS_GENERATING_NOTES -> 0
        else -> 0
    }

    val statusText = when (task.status) {
        RecordingEntity.STATUS_QUEUED -> "En cola transcribiendo..."
        RecordingEntity.STATUS_COMPRESSING -> "Comprimiendo ($progress%)"
        RecordingEntity.STATUS_TRANSCRIBING -> "Transcribiendo ($progress%)"
        RecordingEntity.STATUS_GENERATING_NOTES -> "Analizando contexto IA..."
        else -> "Procesando"
    }

    // Determine total progress approximation 
    // Compressing is ~30% of total time roughly
    val totalProgressApprox = when (task.status) {
        RecordingEntity.STATUS_QUEUED -> 0.01f // barely started
        RecordingEntity.STATUS_COMPRESSING -> (progress / 100f) * 0.3f
        RecordingEntity.STATUS_TRANSCRIBING -> 0.3f + ((progress / 100f) * 0.7f)
        RecordingEntity.STATUS_GENERATING_NOTES -> 0.0f // indeterminate represented differently or 0% for now
        else -> 0f
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SinapsisColors.Surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        color = SinapsisColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = statusText,
                        color = SinapsisColors.PrimaryLight,
                        fontSize = 14.sp
                    )
                }

                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = Icons.Outlined.Cancel,
                        contentDescription = "Cancelar",
                        tint = SinapsisColors.Error
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            
            // Progress Bar
            LinearProgressIndicator(
                progress = { totalProgressApprox },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = SinapsisColors.Primary,
                trackColor = SinapsisColors.SurfaceLight
            )
        }
    }
}
