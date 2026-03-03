package com.sinapsis.app.ui.components

import android.media.MediaPlayer
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sinapsis.app.ui.theme.SinapsisColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun AudioPlayer(audioUri: String, durationSeconds: Long) {
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableIntStateOf(0) }
    var totalDuration by remember { mutableIntStateOf((durationSeconds * 1000).toInt()) }
    
    val mediaPlayer = remember {
        MediaPlayer().apply {
            try {
                setDataSource(audioUri)
                prepare()
                totalDuration = duration
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    DisposableEffect(Unit) {
        mediaPlayer.setOnCompletionListener {
            isPlaying = false
            currentPosition = 0
            mediaPlayer.seekTo(0)
        }
        onDispose {
            mediaPlayer.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying && isActive) {
            currentPosition = mediaPlayer.currentPosition
            delay(100)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        IconButton(
            onClick = {
                if (isPlaying) {
                    mediaPlayer.pause()
                } else {
                    mediaPlayer.start()
                }
                isPlaying = !isPlaying
            },
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                tint = SinapsisColors.Primary,
                modifier = Modifier.size(32.dp)
            )
        }

        Slider(
            value = currentPosition.toFloat(),
            onValueChange = { value ->
                currentPosition = value.toInt()
                mediaPlayer.seekTo(currentPosition)
            },
            valueRange = 0f..(totalDuration.toFloat().takeIf { it > 0 } ?: 100f),
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = SinapsisColors.Primary,
                activeTrackColor = SinapsisColors.Primary,
                inactiveTrackColor = SinapsisColors.SurfaceLight
            )
        )

        val formatTime = { ms: Int ->
            val totalSecs = ms / 1000
            val m = totalSecs / 60
            val s = totalSecs % 60
            String.format("%02d:%02d", m, s)
        }

        Text(
            text = "${formatTime(currentPosition)} / ${formatTime(totalDuration)}",
            color = SinapsisColors.TextSecondary,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
