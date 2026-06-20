package com.afeddigital.trustid.sample

import android.graphics.Bitmap
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import com.afeddigital.trustid.camera.FaceDetectionAnalyzer
import com.afeddigital.trustid.core.FacePosition
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import timber.log.Timber
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.concurrent.Executor

@Composable
fun SelfieCaptureScreen(
    viewModel: FaceMatchViewModel,
    onMatchComplete: (isMatch: Boolean, similarity: Float, selfie: android.graphics.Bitmap) -> Unit,
    onCancel: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Toast
    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Navigate out once matching is done
    LaunchedEffect(state) {
        if (state is FaceMatchState.Success) {
            val s = state as FaceMatchState.Success
            onMatchComplete(s.isMatch, s.similarity, s.selfie)
        }
    }

    // Camera setup
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    val executor: Executor = remember { ContextCompat.getMainExecutor(context) }

    DisposableEffect(Unit) {
        onDispose {
            try { cameraProviderFuture.get()?.unbindAll() } catch (_: Exception) { }
        }
    }

    // Pulsing arc animation when idle
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val arcSweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "arcSweep"
    )

    val isProcessing = state is FaceMatchState.Processing
    var isCapturing by remember { mutableStateOf(false) }

    // Auto-capture debounce logic
    var consecutiveGoodDetectionFrames by remember { mutableStateOf(0) }
    var currentFacePosition by remember { mutableStateOf<FacePosition?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0A))
    ) {

        // ── Camera Preview ────────────────────────────────────────────────────
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }

                cameraProviderFuture.addListener({
                    try {
                        val cameraProvider = cameraProviderFuture.get()

                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }

                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        imageCapture = capture

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            
                        imageAnalysis.setAnalyzer(executor, FaceDetectionAnalyzer(
                            onFaceDetected = { face ->
                                currentFacePosition = face
                                val currentlyProcessing = viewModel.state.value is FaceMatchState.Processing
                                if (!currentlyProcessing && !isCapturing && face.confidence > 0.8f) {
                                    consecutiveGoodDetectionFrames++
                                    // Need 3 consecutive good frames
                                    if (consecutiveGoodDetectionFrames >= 3) {
                                        isCapturing = true
                                        captureAndMatch(context, executor, imageCapture, viewModel, onComplete = { isCapturing = false })
                                        consecutiveGoodDetectionFrames = 0
                                    }
                                } else {
                                    consecutiveGoodDetectionFrames = 0
                                }
                            }
                        ))

                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_FRONT_CAMERA,
                            preview,
                            imageAnalysis,
                            capture
                        )
                    } catch (e: Exception) {
                        Timber.e(e, "Camera bind failed")
                    }
                }, executor)

                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // ── Oval overlay with dark mask ───────────────────────────────────────
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ovalW = size.width * 0.72f
            val ovalH = ovalW * 1.35f           // portrait oval for a face
            val ovalLeft  = (size.width  - ovalW) / 2f
            val ovalTop   = (size.height - ovalH) / 2f - 40.dp.toPx()
            val ovalRect  = Rect(
                left   = ovalLeft,
                top    = ovalTop,
                right  = ovalLeft + ovalW,
                bottom = ovalTop  + ovalH
            )

            // Dark mask with oval cutout
            val mask = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addOval(ovalRect)
            }
            drawPath(mask, color = Color(0xCC000000))

            // Animated teal arc border
            drawArc(
                color    = Color(0xFF0D6E6E),
                startAngle = arcSweep,
                sweepAngle = 260f,
                useCenter  = false,
                topLeft    = Offset(ovalLeft, ovalTop),
                size       = Size(ovalW, ovalH),
                style      = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )

            // Static white base ring
            drawArc(
                color    = Color.White.copy(alpha = 0.15f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter  = false,
                topLeft    = Offset(ovalLeft, ovalTop),
                size       = Size(ovalW, ovalH),
                style      = Stroke(width = 2.dp.toPx())
            )
        }

        // ── Top bar ───────────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 48.dp, start = 8.dp, end = 8.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
            }
            Text(
                "Face Verification",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // ── Instructions ──────────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 130.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "STEP 3 OF 3",
                color = Color(0xFF0D6E6E),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            val isFaceGood = (currentFacePosition?.confidence ?: 0f) > 0.8f
            Text(
                if (isFaceGood && !isProcessing && !isCapturing) "Hold steady..." else "Position your face inside the oval",
                color = if (isFaceGood) Color(0xFF0D6E6E) else Color.White,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }

        // ── Processing overlay ────────────────────────────────────────────────
        AnimatedVisibility(
            visible = isProcessing,
            enter = fadeIn(),
            exit  = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF0D6E6E),
                        modifier = Modifier.size(56.dp),
                        strokeWidth = 3.dp
                    )
                    Text(
                        "Verifying identity…",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Comparing face with your MyKad",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp
                    )
                }
            }
        }

        // ── Bottom controls ───────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Ensure good lighting and look straight at the camera",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 40.dp)
            )

            // Auto capturing indication
            if (isCapturing || isProcessing) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(56.dp),
                    strokeWidth = 3.dp
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(80.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(color = Color.White.copy(alpha = 0.2f))
                    }
                    Button(
                        onClick = {
                            isCapturing = true
                            captureAndMatch(
                                context    = context,
                                executor   = executor,
                                capture    = imageCapture,
                                viewModel  = viewModel,
                                onComplete = { isCapturing = false }
                            )
                        },
                        enabled  = !isProcessing && !isCapturing,
                        shape    = CircleShape,
                        modifier = Modifier.size(66.dp),
                        colors   = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            disabledContainerColor = Color.White.copy(alpha = 0.4f)
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        Text(
                            "📸",
                            fontSize = 28.sp
                        )
                    }
                }
            }

            Text(
                "Auto capturing when face is detected",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp
            )
        }
    }
}

// ── Capture helper ────────────────────────────────────────────────────────────

private fun captureAndMatch(
    context: android.content.Context,
    executor: Executor,
    capture: ImageCapture?,
    viewModel: FaceMatchViewModel,
    onComplete: () -> Unit
) {
    if (capture == null) {
        Timber.w("ImageCapture not ready")
        Toast.makeText(context, "Camera not ready, try again", Toast.LENGTH_SHORT).show()
        onComplete()
        return
    }

    val outputFile = File.createTempFile("selfie_", ".jpg", context.cacheDir)
    val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()

    capture.takePicture(
        outputOptions,
        executor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                try {
                    val bitmap = android.graphics.BitmapFactory.decodeFile(outputFile.absolutePath)
                        ?: throw IllegalStateException("Failed to decode selfie bitmap")

                    // Read EXIF rotation — BitmapFactory.decodeFile ignores it,
                    // so we must apply it manually to get an upright face.
                    val exif = ExifInterface(outputFile.absolutePath)
                    val rotation = when (exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90  -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else                                 -> 0f
                    }

                    // Apply EXIF rotation + front-camera horizontal mirror in one pass
                    val matrix = android.graphics.Matrix().apply {
                        if (rotation != 0f) postRotate(rotation)
                        postScale(-1f, 1f) // front camera mirror correction
                    }
                    val corrected = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    Timber.d("Selfie EXIF rotation=${rotation}° applied, result: ${corrected.width}x${corrected.height}")

                    viewModel.onSelfieCaptured(corrected)
                } catch (e: Exception) {
                    Timber.e(e, "Failed to process selfie")
                    Toast.makeText(context, "️ Could not read selfie, try again", Toast.LENGTH_SHORT).show()
                } finally {
                    outputFile.delete()
                    onComplete()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                Timber.e(exception, "Selfie capture failed")
                Toast.makeText(context, "️ Capture failed, try again", Toast.LENGTH_SHORT).show()
                onComplete()
            }
        }
    )
}