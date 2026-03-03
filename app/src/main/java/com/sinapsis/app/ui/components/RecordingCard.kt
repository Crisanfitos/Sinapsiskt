package com.sinapsis.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sinapsis.app.data.db.RecordingEntity
import com.sinapsis.app.ui.theme.SinapsisColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun RecordingCard(
    recording: RecordingEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        label = "scale"
    )

    val statusInfo = getStatusInfo(recording.status)
    val fileSize = remember(recording.audioUri) {
        try {
            val file = File(recording.audioUri)
            if (file.exists()) formatFileSize(file.length()) else ""
        } catch (_: Exception) { "" }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .clickable(interactionSource = interactionSource, indication = null) { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SinapsisColors.Surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mic icon
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SinapsisColors.Primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = SinapsisColors.Primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recording.title,
                    color = SinapsisColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = formatDate(recording.createdAt),
                        color = SinapsisColors.TextTertiary,
                        fontSize = 12.sp
                    )
                    if (recording.duration > 0) {
                        Text(
                            text = formatDuration(recording.duration),
                            color = SinapsisColors.TextTertiary,
                            fontSize = 12.sp
                        )
                    }
                    if (fileSize.isNotEmpty()) {
                        Text(
                            text = fileSize,
                            color = SinapsisColors.TextTertiary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Status badge
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusInfo.color.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = statusInfo.icon,
                        contentDescription = null,
                        tint = statusInfo.color,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = statusInfo.label,
                        color = statusInfo.color,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = SinapsisColors.TextTertiary
            )
        }
    }
}

data class StatusInfo(
    val label: String,
    val color: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

fun getStatusInfo(status: String): StatusInfo = when (status) {
    RecordingEntity.STATUS_RECORDED -> StatusInfo("Grabado", SinapsisColors.Warning, Icons.Default.FiberManualRecord)
    RecordingEntity.STATUS_TRANSCRIBING -> StatusInfo("Transcribiendo...", SinapsisColors.Accent, Icons.Default.Sync)
    RecordingEntity.STATUS_TRANSCRIBED -> StatusInfo("Transcrito", SinapsisColors.PrimaryLight, Icons.Default.Check)
    RecordingEntity.STATUS_GENERATING_NOTES -> StatusInfo("Generando apuntes...", SinapsisColors.Accent, Icons.Default.Sync)
    RecordingEntity.STATUS_NOTES_GENERATED -> StatusInfo("Apuntes listos", SinapsisColors.Success, Icons.Default.CheckCircle)
    RecordingEntity.STATUS_ERROR -> StatusInfo("Error", SinapsisColors.Error, Icons.Default.Error)
    else -> StatusInfo(status, SinapsisColors.TextSecondary, Icons.Default.Info)
}

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    return sdf.format(Date(timestamp))
}

private fun formatDuration(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "%d:%02d".format(mins, secs)
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    }
}
