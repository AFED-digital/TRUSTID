package com.afeddigital.trustid.ui.faceverification

import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.afeddigital.trustid.camera.FaceDetectionAnalyzer
import com.afeddigital.trustid.core.FacePosition
import com.afeddigital.trustid.core.FaceVerificationStep
import com.afeddigital.trustid.ui.faceverification.viewmodel.FaceVerificationViewModel
import kotlinx.coroutines.delay
import kotlin.math.*

// Main Screen
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaceVerificationScreen(
    onComplete: (List<ByteArray>) -> Unit = {},
    onBack: () -> Unit = {},
    viewModel: FaceVerificationViewModel = viewModel()
) {
    val livenessState by viewModel.livenessState
    val isProcessing by viewModel.isProcessing
    val instructionText by viewModel.instructionText
    val progress by viewModel.progress
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageSaver = remember { ImageSaver(context) }


    LaunchedEffect(livenessState) {
        if (livenessState is com.afeddigital.trustid.ml.face.LivenessState.Success) {
            delay(1000)
            val savedPaths = imageSaver.saveFaceVerificationImages(viewModel.capturedImages)
            savedPaths.forEach { path ->
                println("Saved face verification image: $path")
            }
            onComplete(viewModel.capturedImages)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {

        AndroidView(
            factory = { context ->
                PreviewView(context).apply {
                    setupCameraWithFaceDetection(this, lifecycleOwner, context, viewModel)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Bar
        TopAppBar(
            title = {
                Text(
                    "Face Verification",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent
            ),
            modifier = Modifier.statusBarsPadding()
        )


        StepIndicator(
            livenessState = livenessState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 120.dp)
        )

        // Face Guide Overlay Component
        FaceGuideOverlay(
            livenessState = livenessState,
            progress = progress,
            isProcessing = isProcessing,
            modifier = Modifier.fillMaxSize()
        )

        InstructionText(
            text = instructionText,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 150.dp)
        )


        if (progress > 0f && !isProcessing) {
            ProgressIndicator(
                progress = progress,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 80.dp)
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun setupCameraWithFaceDetection(
    previewView: PreviewView,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    context: android.content.Context,
    viewModel: FaceVerificationViewModel
) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

    cameraProviderFuture.addListener({
        val cameraProvider = cameraProviderFuture.get()

        val preview = Preview.Builder().build()
        preview.setSurfaceProvider(previewView.surfaceProvider)

        val imageCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()

        // Connect imageCapture to ViewModel so it can take real JPEG photos
        viewModel.setImageCapture(imageCapture, context)

        val imageAnalysis = ImageAnalysis.Builder()
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()

        imageAnalysis.setAnalyzer(
            ContextCompat.getMainExecutor(context),
            androidx.camera.core.ImageAnalysis.Analyzer { imageProxy ->
                val mediaImage = imageProxy.image
                if (mediaImage != null) {
                    val inputImage = com.google.mlkit.vision.common.InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                    viewModel.livenessDetector.processImage(inputImage) {
                        imageProxy.close()
                    }
                } else {
                    imageProxy.close()
                }
            }
        )

        val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

        try {
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                imageCapture,
                imageAnalysis
            )
        } catch (exc: Exception) {
            // Handle camera binding error
            exc.printStackTrace()
        }
    }, ContextCompat.getMainExecutor(context))
}

// StepIndicator Component
@Composable
private fun StepIndicator(
    livenessState: com.afeddigital.trustid.ml.face.LivenessState,
    modifier: Modifier = Modifier
) {
    val stepInfo = getStepInfo(livenessState)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = "STEP ${stepInfo.first} OF ${stepInfo.second}",
            color = Color(0xFF00BCD4),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(stepInfo.second) { index ->
                StepDot(
                    isCompleted = index < stepInfo.first - 1,
                    isCurrent = index == stepInfo.first - 1
                )
            }
        }
    }
}

@Composable
private fun StepDot(
    isCompleted: Boolean,
    isCurrent: Boolean
) {
    val color = when {
        isCompleted -> Color(0xFF00BCD4)
        isCurrent -> Color(0xFF00BCD4)
        else -> Color.White.copy(alpha = 0.3f)
    }

    val size by animateDpAsState(
        targetValue = if (isCurrent) 12.dp else 8.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "step_dot_size"
    )

    Box(
        modifier = Modifier
            .size(size)
            .background(color, CircleShape)
    )
}

// FaceGuideOverlay Component
@Composable
private fun FaceGuideOverlay(
    livenessState: com.afeddigital.trustid.ml.face.LivenessState,
    progress: Float,
    isProcessing: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val center = size.center
        val ovalWidth = size.width * 0.5f
        val ovalHeight = size.height * 0.7f

        // Semi-transparent overlay
        drawRect(
            color = Color.Black.copy(alpha = 0.5f),
            size = size
        )

        // Clear oval area
        drawOval(
            color = Color.Transparent,
            topLeft = Offset(
                center.x - ovalWidth / 2,
                center.y - ovalHeight / 2
            ),
            size = Size(ovalWidth, ovalHeight),
            blendMode = BlendMode.Clear
        )

        // Oval guide ring
        val ringColor = when {
            isProcessing -> Color(0xFF4CAF50)
            progress > 0f -> Color(0xFF00BCD4)
            else -> Color.White.copy(alpha = 0.8f)
        }

        drawOval(
            color = ringColor,
            topLeft = Offset(
                center.x - ovalWidth / 2,
                center.y - ovalHeight / 2
            ),
            size = Size(ovalWidth, ovalHeight),
            style = Stroke(width = 4.dp.toPx())
        )

        // Progress arc
        if (progress > 0f && !isProcessing) {
            drawArc(
                color = Color(0xFF00BCD4),
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(
                    center.x - ovalWidth / 2 - 8.dp.toPx(),
                    center.y - ovalHeight / 2 - 8.dp.toPx()
                ),
                size = Size(
                    ovalWidth + 16.dp.toPx(),
                    ovalHeight + 16.dp.toPx()
                ),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Direction indicators
        drawDirectionIndicators(livenessState, center, ovalWidth, ovalHeight)
    }
}

private fun DrawScope.drawDirectionIndicators(
    livenessState: com.afeddigital.trustid.ml.face.LivenessState,
    center: Offset,
    ovalWidth: Float,
    ovalHeight: Float
) {
    val arrowSize = 40.dp.toPx()
    val arrowDistance = ovalWidth / 2 + 60.dp.toPx()

    if (livenessState is com.afeddigital.trustid.ml.face.LivenessState.ActiveChallenge) {
        when (livenessState.challenge) {
            com.afeddigital.trustid.ml.face.LivenessChallenge.TURN_HEAD_LEFT -> {
                drawArrow(
                    center = Offset(center.x - arrowDistance, center.y),
                    size = arrowSize,
                    direction = -90f,
                    color = Color(0xFF00BCD4)
                )
            }
            com.afeddigital.trustid.ml.face.LivenessChallenge.TURN_HEAD_RIGHT -> {
                drawArrow(
                    center = Offset(center.x + arrowDistance, center.y),
                    size = arrowSize,
                    direction = 90f,
                    color = Color(0xFF00BCD4)
                )
            }
            else -> {}
        }
    }
}

private fun DrawScope.drawArrow(
    center: Offset,
    size: Float,
    direction: Float,
    color: Color
) {
    translate(center.x, center.y) {
        rotate(direction) {
            val path = Path().apply {
                moveTo(0f, -size / 2)
                lineTo(-size / 3, size / 6)
                lineTo(-size / 6, size / 6)
                lineTo(-size / 6, size / 2)
                lineTo(size / 6, size / 2)
                lineTo(size / 6, size / 6)
                lineTo(size / 3, size / 6)
                close()
            }
            drawPath(path, color)
        }
    }
}

// InstructionText Component
@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun InstructionText(
    text: String,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            fadeIn() + slideInVertically { it / 2 } with
                    fadeOut() + slideOutVertically { -it / 2 }
        },
        modifier = modifier,
        label = "instruction_text"
    ) { instruction ->
        Text(
            text = instruction,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}


@Composable
private fun ProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(60.dp)
            .background(
                Color.Black.copy(alpha = 0.3f),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = progress,
            color = Color(0xFF00BCD4),
            strokeWidth = 4.dp,
            modifier = Modifier.size(40.dp)
        )

        if (progress >= 1f) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = Color(0xFF4CAF50),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

// Helper functions
private fun getStepInfo(state: com.afeddigital.trustid.ml.face.LivenessState): Pair<Int, Int> {
    return when (state) {
        is com.afeddigital.trustid.ml.face.LivenessState.ActiveChallenge -> Pair(state.challengeIndex + 1, state.totalChallenges)
        is com.afeddigital.trustid.ml.face.LivenessState.ChallengePassed -> Pair(1, 1) // Temporary transition
        is com.afeddigital.trustid.ml.face.LivenessState.Success -> Pair(3, 3) // Fully complete
        else -> Pair(1, 2) // Default/Idle
    }
}