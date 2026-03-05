package com.afeddigital.trustid.ui


import androidx.camera.view.PreviewView
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.afeddigital.trustid.camera.CameraManager
import com.afeddigital.trustid.core.Document
import com.afeddigital.trustid.core.ScanState

/**
 * Document scanning screen with camera preview
 */
@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    onScanComplete: (Document) -> Unit,
    onCancel: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val cameraManager = remember { CameraManager(context, lifecycleOwner) }

    // Start camera when preview view is ready
    LaunchedEffect(previewView) {
        previewView?.let { view ->
            try {
                // Bind camera manager to VM so it can capture photos
                viewModel.bindCameraManager(cameraManager)
                viewModel.startDetection() // Signal VM to reset state

                cameraManager.startCamera(view) { bitmap ->
                    // Pass converted bitmap to VM
                    viewModel.processFrame(bitmap)
                }
            } catch (e: Exception) {
                // Handle error
            }
        }
    }

    val toastMessage by viewModel.toastMessage.collectAsState()

    // Handle toast messages
    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            com.afeddigital.trustid.ui.ToastHelper.show(context, msg)
            viewModel.clearToast()
        }
    }

    // Handle scan completion
    LaunchedEffect(state) {
        if (state is ScanState.Captured) {
            onScanComplete((state as ScanState.Captured).document)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraManager.stopCamera()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Camera preview
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).also { previewView = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Overlay UI
        ScanOverlay(
            state = state,
            onRetry = { viewModel.reset() },
            onCancel = onCancel
        )
    }
}

@Composable
fun ScanOverlay(
    state: ScanState,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onCancel) {
                Text("Cancel", color = Color.White)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Center content based on state
        when (state) {
            is ScanState.Initializing -> {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Initializing camera...",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            is ScanState.Searching -> {
                DocumentFrame()
                Spacer(modifier = Modifier.height(24.dp))
                InstructionCard("Position MyKad within frame")
            }

            is ScanState.Detected -> {
                DocumentFrame(detected = true)
                Spacer(modifier = Modifier.height(24.dp))
                InstructionCard(
                    text = "Hold steady... ${String.format("%.0f%%", state.confidence * 100)}",
                    color = Color(0xFF4CAF50)
                )
            }

            is ScanState.QualityWarning -> {
                DocumentFrame()
                Spacer(modifier = Modifier.height(24.dp))
                InstructionCard(
                    text = state.problem.userMessage,
                    color = Color(0xFFFFA726)
                )
            }

            is ScanState.Capturing -> {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Capturing...",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            is ScanState.Processing -> {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Processing...",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            is ScanState.Failed -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Text(
                        "Scan Failed",
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        state.message,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    if (state.canRetry) {
                        Button(onClick = onRetry) {
                            Text("Try Again")
                        }
                    }
                }
            }

            else -> {
                // Other states (Idle, Captured)
            }
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
fun DocumentFrame(detected: Boolean = false) {
    Box(
        modifier = Modifier
            .size(340.dp, 220.dp)
            .border(
                width = 3.dp,
                color = if (detected) Color(0xFF4CAF50) else Color.White,
                shape = RoundedCornerShape(16.dp)
            )
    )
}

@Composable
fun InstructionCard(
    text: String,
    color: Color = Color(0xFF2196F3)
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.9f)
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium
        )
    }
}