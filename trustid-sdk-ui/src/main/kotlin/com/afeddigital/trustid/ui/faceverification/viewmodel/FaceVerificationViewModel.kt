package com.afeddigital.trustid.ui.faceverification.viewmodel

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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.afeddigital.trustid.camera.FaceDetectionAnalyzer
import com.afeddigital.trustid.core.FacePosition
import com.afeddigital.trustid.core.FaceVerificationStep
import com.afeddigital.trustid.ui.faceverification.ImageSaver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import kotlin.math.*

// FIXED: Use mutableFloatStateOf for Float values
class FaceVerificationViewModel : ViewModel() {
    private var _currentStep = mutableStateOf(FaceVerificationStep.CENTER)
    val currentStep: State<FaceVerificationStep> = _currentStep

    private var _facePosition = mutableStateOf(FacePosition())
    val facePosition: State<FacePosition> = _facePosition

    private var _isProcessing = mutableStateOf(false)
    val isProcessing: State<Boolean> = _isProcessing

    private var _capturedImages = mutableStateListOf<ByteArray>()
    val capturedImages: List<ByteArray> = _capturedImages

    private var _instructionText = mutableStateOf("Position your face in the center")
    val instructionText: State<String> = _instructionText

    // FIXED: Use mutableFloatStateOf instead of mutableStateOf for Float
    private var _progress = mutableFloatStateOf(0f)
    val progress: State<Float> = _progress

    private var stableFrameCount = 0
    private val requiredStableFrames = 10

    private var imageCapture: ImageCapture? = null
    private var context: android.content.Context? = null

    fun setImageCapture(capture: ImageCapture, ctx: android.content.Context) {
        imageCapture = capture
        context = ctx
    }

    fun updateFacePosition(position: FacePosition) {
        _facePosition.value = position
        checkAutoCapture(position)
    }

    private fun checkAutoCapture(position: FacePosition) {
        if (_isProcessing.value) return

        val isWellPositioned = when (_currentStep.value) {
            FaceVerificationStep.CENTER -> {
                position.confidence > 0.8f &&
                        abs(position.yaw) < 10f &&
                        abs(position.pitch) < 10f &&
                        isFaceInOval(position)
            }
            FaceVerificationStep.LEFT_TURN -> {
                position.confidence > 0.7f &&
                        position.yaw > 15f && position.yaw < 35f &&
                        abs(position.pitch) < 15f &&
                        isFaceInOval(position)
            }
            FaceVerificationStep.RIGHT_TURN -> {
                position.confidence > 0.7f &&
                        position.yaw < -15f && position.yaw > -35f &&
                        abs(position.pitch) < 15f &&
                        isFaceInOval(position)
            }
            FaceVerificationStep.COMPLETED -> false
        }

        if (isWellPositioned) {
            stableFrameCount++
            _progress.floatValue = minOf(1f, stableFrameCount / requiredStableFrames.toFloat())

            if (stableFrameCount >= requiredStableFrames) {
                performAutoCapture()
            }
        } else {
            stableFrameCount = 0
            _progress.floatValue = 0f
        }

        updateInstructions()
    }

    private fun isFaceInOval(position: FacePosition): Boolean {
        val ovalCenterX = 0.5f
        val ovalCenterY = 0.45f
        val ovalRadiusX = 0.25f
        val ovalRadiusY = 0.35f

        val faceCenterX = position.x + position.width / 2
        val faceCenterY = position.y + position.height / 2

        val normalizedX = (faceCenterX - ovalCenterX) / ovalRadiusX
        val normalizedY = (faceCenterY - ovalCenterY) / ovalRadiusY

        return (normalizedX * normalizedX + normalizedY * normalizedY) <= 1f
    }

    private fun performAutoCapture() {
        viewModelScope.launch {
            _isProcessing.value = true
            stableFrameCount = 0
            _progress.floatValue = 0f

            captureImageFromCamera { imageBytes ->
                _capturedImages.add(imageBytes)

                _currentStep.value = when (_currentStep.value) {
                    FaceVerificationStep.CENTER -> FaceVerificationStep.LEFT_TURN
                    FaceVerificationStep.LEFT_TURN -> FaceVerificationStep.RIGHT_TURN
                    FaceVerificationStep.RIGHT_TURN -> FaceVerificationStep.COMPLETED
                    FaceVerificationStep.COMPLETED -> FaceVerificationStep.COMPLETED
                }

                viewModelScope.launch {
                    delay(500)
                    _isProcessing.value = false
                }
            }
        }
    }

    private fun captureImageFromCamera(onImageCaptured: (ByteArray) -> Unit) {
        context?.let { ctx ->
            imageCapture?.let { capture ->
                val outputStream = ByteArrayOutputStream()
                val outputFileOptions = ImageCapture.OutputFileOptions.Builder(outputStream).build()

                capture.takePicture(
                    outputFileOptions,
                    ContextCompat.getMainExecutor(ctx),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            val imageBytes = outputStream.toByteArray()
                            onImageCaptured(imageBytes)
                        }

                        override fun onError(exception: ImageCaptureException) {
                            onImageCaptured(ByteArray(0))
                        }
                    }
                )
            } ?: run {
                onImageCaptured(ByteArray(0))
            }
        } ?: run {
            onImageCaptured(ByteArray(0))
        }
    }

    private fun updateInstructions() {
        _instructionText.value = when (_currentStep.value) {
            FaceVerificationStep.CENTER -> {
                if (_progress.floatValue > 0f) "Hold still..." else "Position your face in the center"
            }
            FaceVerificationStep.LEFT_TURN -> {
                if (_progress.floatValue > 0f) "Hold still..." else "Turn your head slowly to the left"
            }
            FaceVerificationStep.RIGHT_TURN -> {
                if (_progress.floatValue > 0f) "Hold still..." else "Turn your head slowly to the right"
            }
            FaceVerificationStep.COMPLETED -> "Verification completed!"
        }
    }
}

