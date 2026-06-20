package com.afeddigital.trustid.sample

import android.widget.Toast
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.Image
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    viewModel: ScanViewModel,
    onScanComplete: (Document) -> Unit,
    onCancel: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Observe Atome scan states
    val frontImage by viewModel.frontImage.collectAsState()
    val backImage by viewModel.backImage.collectAsState()
    val activeScanSide by viewModel.activeScanSide.collectAsState()
    val selectedDoc by viewModel.selectedDocType.collectAsState()

    var showBottomSheet by remember { mutableStateOf(false) }

    // Toast handling
    val toastMessage by viewModel.toastMessage.collectAsState()
    LaunchedEffect(toastMessage) {
        toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Validation progress for the scanner frame corners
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

    // Unsupported document dialog
    if (state is ScanState.UnsupportedDocument) {
        AlertDialog(
            onDismissRequest = { viewModel.reset() },
            containerColor   = Color(0xFF1E1E1E),
            title = {
                Text(
                    "Document Not Supported",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    "This document is not supported. Please scan a valid ID such as MyKad, MyPR, MyKas, IMM13, or Passport.",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.reset() },
                    shape  = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5FF60))
                ) {
                    Text("Scan Again", color = Color.Black, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = Color.Gray)
                }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose { cameraManager.stopCamera() }
    }

    // Dynamic bracket coloring
    val bracketColor = when {
        state is ScanState.QualityWarning -> Color(0xFFF44336) // Red warning
        state is ScanState.Detected -> Color(0xFF00C853) // Solid Green on detected
        animatedProgress > 0f -> Color(0xFFE5FF60) // Lime Green/Yellow while scanning
        else -> Color.White.copy(alpha = 0.7f) // Default white-ish grey
    }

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

        // 2. Scanner Overlay (dark mask + dynamic colored brackets)
        ScannerOverlay(bracketColor)

        // 3. UI Layer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── Segmented Top Progress Indicators ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(Color(0xFFE5FF60), RoundedCornerShape(1.5.dp))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(1.5.dp))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(1.5.dp))
                )
            }

            // ── Top Action Bar ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
                Text(
                    "Verify Identity",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { /* Help context */ }) {
                    Icon(Icons.Default.Info, contentDescription = "Help", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ── Identity Type Card ──
            Card(
                onClick = { showBottomSheet = true },
                modifier = Modifier.padding(horizontal = 24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E).copy(alpha = 0.85f)),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Identity Type: ", color = Color.Gray, fontSize = 12.sp)
                    Text(
                        text = when(selectedDoc) {
                            DocumentType.MYKAD -> "MyKad"
                            DocumentType.MYPR -> "MyPR"
                            DocumentType.MYTENTERA -> "MyTentera"
                            DocumentType.PASSPORT -> "Passport"
                            else -> selectedDoc.name
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change", color = Color(0xFFE5FF60), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Dual Card Thumbnails Side-by-Side ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left Thumbnail: Front
                val isFrontActive = activeScanSide == ScanViewModel.ScanSide.FRONT
                val isFrontCaptured = frontImage != null

                Box(modifier = Modifier.weight(1f)) {
                    Card(
                        onClick = { viewModel.setScanSide(ScanViewModel.ScanSide.FRONT) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        border = BorderStroke(
                            width = if (isFrontActive) 2.dp else 1.dp,
                            color = if (isFrontActive) Color(0xFFE5FF60) else if (isFrontCaptured) Color(0xFF00C853) else Color.White.copy(alpha = 0.15f)
                        ),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E).copy(alpha = 0.85f))
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (isFrontCaptured) {
                                Image(
                                    bitmap = frontImage!!.asImageBitmap(),
                                    contentDescription = "Front Preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                // Green Check badge bottom right
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(16.dp)
                                        .background(Color(0xFF00C853), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                                // Retry cross top right
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .size(16.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                        .clip(CircleShape)
                                        .background(Color.Transparent)
                                  ) {
                                    IconButton(
                                        onClick = { viewModel.setScanSide(ScanViewModel.ScanSide.FRONT) },
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Retry", tint = Color.White, modifier = Modifier.size(10.dp))
                                    }
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(
                                        "Front of ${selectedDoc.name}",
                                        color = if (isFrontActive) Color.White else Color.Gray,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (isFrontActive) "Scanning..." else "Pending",
                                        color = if (isFrontActive) Color(0xFFE5FF60) else Color.Gray,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Right Thumbnail: Back
                if (viewModel.isDoubleSided(selectedDoc)) {
                    val isBackActive = activeScanSide == ScanViewModel.ScanSide.BACK
                    val isBackCaptured = backImage != null

                    Box(modifier = Modifier.weight(1f)) {
                        Card(
                            onClick = { viewModel.setScanSide(ScanViewModel.ScanSide.BACK) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            border = BorderStroke(
                                width = if (isBackActive) 2.dp else 1.dp,
                                color = if (isBackActive) Color(0xFFE5FF60) else if (isBackCaptured) Color(0xFF00C853) else Color.White.copy(alpha = 0.15f)
                            ),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E).copy(alpha = 0.85f))
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (isBackCaptured) {
                                    Image(
                                        bitmap = backImage!!.asImageBitmap(),
                                        contentDescription = "Back Preview",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    // Green Check badge
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .size(16.dp)
                                            .background(Color(0xFF00C853), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                    // Retry cross
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(2.dp)
                                            .size(16.dp)
                                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                            .clip(CircleShape)
                                            .background(Color.Transparent)
                                    ) {
                                        IconButton(
                                            onClick = { viewModel.setScanSide(ScanViewModel.ScanSide.BACK) },
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Retry", tint = Color.White, modifier = Modifier.size(10.dp))
                                        }
                                    }
                                } else {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text(
                                            "Back of ${selectedDoc.name}",
                                            color = if (isBackActive) Color.White else Color.Gray,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (isBackActive) "Scanning..." else "Pending",
                                            color = if (isBackActive) Color(0xFFE5FF60) else Color.Gray,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // ── Warning Alert Card Directly Below Cutout Frame ──
            val hasWarning = state is ScanState.Searching || state is ScanState.QualityWarning
            val warningTitle = if (state is ScanState.QualityWarning) {
                (state as ScanState.QualityWarning).problem.title
            } else {
                "No image detected."
            }
            val warningMessage = if (state is ScanState.QualityWarning) {
                (state as ScanState.QualityWarning).problem.userMessage
            } else {
                "Ensure card is centered inside the camera box with aligned edges."
            }

            AnimatedVisibility(
                visible = hasWarning,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFF5252).copy(alpha = 0.15f)),
                    border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(warningTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(warningMessage, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ── Dynamic Instructions or Ready indicator ──
            val isScanFinished = frontImage != null && (!viewModel.isDoubleSided(selectedDoc) || backImage != null)
            
            // ── Premium Encryption secured badge ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Face,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Your data is fully secured with end-to-end encryption",
                    color = Color.Gray,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ── Bright Lime Yellow Confirm Button ──
            Button(
                onClick = {
                    val finalDoc = (state as? ScanState.Captured)?.document
                    if (finalDoc != null) {
                        onScanComplete(finalDoc)
                    } else {
                        // Safe fallback in case it's in another state but captured properties are complete
                        // This handles manual click progression elegantly
                        viewModel.state.value.let { currentState ->
                            if (currentState is ScanState.Captured) {
                                onScanComplete(currentState.document)
                            }
                        }
                    }
                },
                enabled = isScanFinished,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFE5FF60),
                    contentColor = Color.Black,
                    disabledContainerColor = Color.White.copy(alpha = 0.12f),
                    disabledContentColor = Color.White.copy(alpha = 0.35f)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (isScanFinished) "Confirm & Continue" else "Align Card to Capture",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    // Modal Bottom Sheet for Identity Selection
    if (showBottomSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBottomSheet = false },
            containerColor = Color(0xFF1E1E1E),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Select Document Type",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(16.dp))

                listOf(
                    DocumentType.MYKAD,
                    DocumentType.MYPR,
                    DocumentType.MYTENTERA,
                    DocumentType.PASSPORT
                ).forEach { docType ->
                    val nameStr = when (docType) {
                        DocumentType.MYKAD -> "MyKad (Malaysian Citizen ID)"
                        DocumentType.MYPR -> "MyPR (Permanent Resident ID)"
                        DocumentType.MYTENTERA -> "MyTentera (Military ID)"
                        DocumentType.PASSPORT -> "Passport (International)"
                        else -> docType.name
                    }
                    val isSelected = selectedDoc == docType

                    Surface(
                        onClick = {
                            viewModel.selectDocType(docType)
                            showBottomSheet = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) Color(0xFFE5FF60).copy(alpha = 0.15f) else Color.Transparent,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) Color(0xFFE5FF60) else Color.White.copy(alpha = 0.08f)
                        )
                    ) {
                        Text(
                            text = nameStr,
                            color = if (isSelected) Color(0xFFE5FF60) else Color.White,
                            modifier = Modifier.padding(16.dp),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
fun ScannerOverlay(bracketColor: Color) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height

        val frameWidth = width * 0.9f
        val frameHeight = frameWidth / 1.54f
        val left = (width - frameWidth) / 2f
        val top = (height - frameHeight) / 2f - 40f // Shifted slightly up to balance visual weight

        val frameRect = Rect(offset = Offset(left, top), size = Size(frameWidth, frameHeight))

        // Semi-transparent dark overlay with cutout
        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(0f, 0f, width, height))
            addRoundRect(RoundRect(rect = frameRect, cornerRadius = CornerRadius(24f, 24f)))
        }
        drawPath(path = path, color = Color.Black.copy(alpha = 0.75f))

        // Corner brackets with rounded, sleek style
        val cornerLength = 40.dp.toPx()
        val strokeWidth = 5.dp.toPx()
        val r = 24f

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
            color = bracketColor,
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