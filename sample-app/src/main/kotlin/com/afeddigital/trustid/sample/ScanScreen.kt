package com.afeddigital.trustid.sample

import android.widget.Toast
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.afeddigital.trustid.camera.CameraManager
import com.afeddigital.trustid.core.Document
import com.afeddigital.trustid.core.DocumentType
import com.afeddigital.trustid.core.QualityProblem
import com.afeddigital.trustid.core.ScanState

@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    onScanComplete: (Document) -> Unit,
    onCancel: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Toast handling
    val toastMessage by viewModel.toastMessage.collectAsState()
    LaunchedEffect(toastMessage) {
        toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Validation progress (0.0 → 1.0) for the progress bar
    val validationProgress by viewModel.validationProgress.collectAsState()
    val animatedProgress by animateFloatAsState(
        targetValue = validationProgress,
        animationSpec = tween(durationMillis = 300),
        label = "validationProgress"
    )

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val cameraManager = remember { CameraManager(context, lifecycleOwner) }

    LaunchedEffect(previewView) {
        previewView?.let { view ->
            try {
                cameraManager.startCamera(view) { bitmap ->
                    viewModel.processFrame(bitmap)
                }
            } catch (_: Exception) { }
        }
    }

    LaunchedEffect(state) {
        if (state is ScanState.Captured) {
            onScanComplete((state as ScanState.Captured).document)
        }
    }

    DisposableEffect(Unit) {
        onDispose { cameraManager.stopCamera() }
    }

    val accentBlue = Color(0xFF2196F3)
    val warningYellow = Color(0xFFFFC107)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
    ) {
        // 1. Camera Preview
        AndroidView(
            factory = { ctx -> PreviewView(ctx).also { previewView = it } },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Scanner Overlay (dark mask + blue corners)
        ScannerOverlay()

        // 3. UI Layer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // ── Top Bar ──────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
                Text(
                    "Verify Identity",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { /* Help */ }) {
                    Icon(Icons.Default.Info, contentDescription = "Help", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ── Detected Document Pill ────────────────────────────────
            AnimatedVisibility(
                visible = state is ScanState.Detected || state is ScanState.Captured,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val docType = when (state) {
                    is ScanState.Detected -> (state as ScanState.Detected).documentType
                    is ScanState.Captured -> (state as ScanState.Captured).document.type
                    else -> DocumentType.UNKNOWN
                }
                Surface(
                    color = Color(0xFF1E2A38),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = accentBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Document Classified: ${docType.name}",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // ── Quality Warning Card ──────────────────────────────────
            AnimatedVisibility(
                visible = state is ScanState.QualityWarning,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                if (state is ScanState.QualityWarning) {
                    val problem = (state as ScanState.QualityWarning).problem
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF2C2C2C).copy(alpha = 0.9f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = warningYellow,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    problem.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    problem.userMessage,
                                    color = Color.White.copy(alpha = 0.7f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.reset() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentBlue.copy(alpha = 0.2f)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Retry", color = accentBlue, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Validation Score Card ─────────────────────────────────
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1215)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF2A2A2A)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = accentBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "VALIDATION SCORE",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        // Show validation progress % (not raw model confidence)
                        Text(
                            "${(animatedProgress * 100).toInt()}%",
                            color = accentBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Validation progress bar — fills as consecutive detections accumulate
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            animatedProgress >= 1f -> Color(0xFF00C853)
                            animatedProgress > 0f  -> accentBlue
                            else                   -> accentBlue.copy(alpha = 0.3f)
                        },
                        trackColor = Color(0xFF2C2C2C),
                        strokeCap = StrokeCap.Round,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "ML Model: TrustID SDK v1.0",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (animatedProgress >= 1f) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF00C853))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "READY",
                                    color = Color(0xFF00C853),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // ── Bottom Controls ───────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { /* Gallery */ },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFF2C2C2C), CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Logs", tint = Color.White)
                }

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(80.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(color = accentBlue.copy(alpha = 0.3f))
                    }
                    Button(
                        onClick = { /* Manual capture */ },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accentBlue),
                        modifier = Modifier.size(64.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(
                            Icons.Default.Face,
                            contentDescription = "Capture",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { /* Flash */ },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFF2C2C2C), CircleShape)
                ) {
                    Icon(Icons.Default.Star, contentDescription = "Flash", tint = Color.White)
                }
            }
        }
    }
}

@Composable
fun ScannerOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height

        val frameWidth = width * 0.9f
        val frameHeight = frameWidth / 1.54f
        val left = (width - frameWidth) / 2f
        val top = (height - frameHeight) / 2f - 100f

        val frameRect = Rect(offset = Offset(left, top), size = Size(frameWidth, frameHeight))

        // Semi-transparent dark overlay with cutout
        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(0f, 0f, width, height))
            addRoundRect(RoundRect(rect = frameRect, cornerRadius = CornerRadius(40f, 40f)))
        }
        drawPath(path = path, color = Color.Black.copy(alpha = 0.7f))

        // Blue corner brackets
        val cornerLength = 60.dp.toPx()
        val strokeWidth = 6.dp.toPx()
        val r = 40f

        drawPath(
            path = Path().apply {
                // Top-left
                moveTo(left, top + cornerLength)
                lineTo(left, top + r)
                quadraticBezierTo(left, top, left + r, top)
                lineTo(left + cornerLength, top)
                // Top-right
                moveTo(left + frameWidth - cornerLength, top)
                lineTo(left + frameWidth - r, top)
                quadraticBezierTo(left + frameWidth, top, left + frameWidth, top + r)
                lineTo(left + frameWidth, top + cornerLength)
                // Bottom-right
                moveTo(left + frameWidth, top + frameHeight - cornerLength)
                lineTo(left + frameWidth, top + frameHeight - r)
                quadraticBezierTo(left + frameWidth, top + frameHeight, left + frameWidth - r, top + frameHeight)
                lineTo(left + frameWidth - cornerLength, top + frameHeight)
                // Bottom-left
                moveTo(left + cornerLength, top + frameHeight)
                lineTo(left + r, top + frameHeight)
                quadraticBezierTo(left, top + frameHeight, left, top + frameHeight - r)
                lineTo(left, top + frameHeight - cornerLength)
            },
            color = Color(0xFF2196F3),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}

val QualityProblem.title: String
    get() = when (this) {
        QualityProblem.BLURRY -> "Blur detected"
        QualityProblem.GLARE -> "Glare detected"
        QualityProblem.TOO_DARK -> "Too dark"
        QualityProblem.EDGES_NOT_VISIBLE -> "Edges not visible"
        QualityProblem.WRONG_ANGLE -> "Wrong angle"
        QualityProblem.TOO_FAR -> "Too far"
        QualityProblem.TOO_CLOSE -> "Too close"
    }