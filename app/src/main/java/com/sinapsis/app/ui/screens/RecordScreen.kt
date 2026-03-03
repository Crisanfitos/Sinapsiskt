package com.sinapsis.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sinapsis.app.ui.theme.SinapsisColors
import com.sinapsis.app.viewmodel.RecordViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    onRecordingSaved: (Long) -> Unit,
    viewModel: RecordViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val inputStream = context.contentResolver.openInputStream(it)
            val dir = File(context.filesDir, "recordings")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "upload_${System.currentTimeMillis()}.m4a")
            inputStream?.use { input ->
                file.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            viewModel.saveUploadedFile(file, viewModel.uiState.value.title, 0)
        }
    }

    // Navigate when recording saved
    LaunchedEffect(uiState.savedRecordingId) {
        uiState.savedRecordingId?.let { id ->
            onRecordingSaved(id)
            viewModel.resetSavedState()
        }
    }

    // Snackbar for errors
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.error) {
        uiState.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    // Animations
    val infiniteTransition = rememberInfiniteTransition(label = "recording")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = EaseOut),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring"
    )
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = EaseOut),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringAlpha"
    )

    Scaffold(
        containerColor = SinapsisColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Grabar",
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SinapsisColors.Background,
                    titleContentColor = SinapsisColors.TextPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            // Title input
            OutlinedTextField(
                value = uiState.title,
                onValueChange = { viewModel.updateTitle(it) },
                label = { Text("Nombre de la clase") },
                placeholder = { Text("Ej: Anatomía - Clase 5") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SinapsisColors.Primary,
                    unfocusedBorderColor = SinapsisColors.Border,
                    focusedLabelColor = SinapsisColors.Primary,
                    unfocusedLabelColor = SinapsisColors.TextSecondary,
                    cursorColor = SinapsisColors.Primary,
                    focusedTextColor = SinapsisColors.TextPrimary,
                    unfocusedTextColor = SinapsisColors.TextPrimary,
                    focusedPlaceholderColor = SinapsisColors.TextTertiary,
                    unfocusedPlaceholderColor = SinapsisColors.TextTertiary
                ),
                shape = RoundedCornerShape(12.dp),
                enabled = !uiState.isRecording
            )

            Spacer(modifier = Modifier.weight(1f))

            // Duration display
            if (uiState.isRecording) {
                Text(
                    text = formatRecordingTime(uiState.durationSeconds),
                    color = SinapsisColors.TextPrimary,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (uiState.isPaused) "En pausa" else "Grabando...",
                    color = if (uiState.isPaused) SinapsisColors.Warning else SinapsisColors.Error,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(40.dp))

                // Wave animation
                if (!uiState.isPaused) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(40.dp)
                    ) {
                        repeat(7) { index ->
                            val barHeight by infiniteTransition.animateFloat(
                                initialValue = 8f,
                                targetValue = 32f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(
                                        durationMillis = 400 + index * 100,
                                        easing = EaseInOut
                                    ),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "bar$index"
                            )
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(barHeight.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(SinapsisColors.Primary)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(40.dp))
                }
            }

            // Record button
            Box(contentAlignment = Alignment.Center) {
                if (uiState.isRecording && !uiState.isPaused) {
                    // Ring animation
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .scale(ringScale)
                            .border(
                                width = 2.dp,
                                color = SinapsisColors.Error.copy(alpha = ringAlpha),
                                shape = CircleShape
                            )
                    )
                }

                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .scale(if (uiState.isRecording && !uiState.isPaused) pulseScale else 1f)
                        .clip(CircleShape)
                        .background(if (uiState.isRecording) SinapsisColors.Error else SinapsisColors.Primary)
                        .clickable {
                            if (!hasPermission) {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                return@clickable
                            }
                            if (uiState.isRecording) {
                                viewModel.stopRecording()
                            } else {
                                viewModel.startRecording()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.isRecording) {
                        // Stop icon (square)
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(SinapsisColors.TextPrimary)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Grabar",
                            tint = SinapsisColors.TextPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }

            // Pause/Resume button
            if (uiState.isRecording) {
                Spacer(modifier = Modifier.height(24.dp))
                TextButton(
                    onClick = {
                        if (uiState.isPaused) viewModel.resumeRecording()
                        else viewModel.pauseRecording()
                    }
                ) {
                    Icon(
                        imageVector = if (uiState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        tint = SinapsisColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (uiState.isPaused) "Reanudar" else "Pausar",
                        color = SinapsisColors.TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Upload button
            if (!uiState.isRecording) {
                OutlinedButton(
                    onClick = { filePickerLauncher.launch("audio/*") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = SinapsisColors.Accent
                    ),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(
                        brush = androidx.compose.ui.graphics.SolidColor(SinapsisColors.Border)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Subir audio existente")
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private fun formatRecordingTime(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs)
    else "%02d:%02d".format(mins, secs)
}
