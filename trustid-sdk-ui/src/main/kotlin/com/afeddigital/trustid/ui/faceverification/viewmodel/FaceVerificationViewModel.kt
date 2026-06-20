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

import com.afeddigital.trustid.ml.face.LivenessDetector
import com.afeddigital.trustid.ml.face.LivenessState
import com.afeddigital.trustid.ml.face.LivenessChallenge
import kotlinx.coroutines.flow.collectLatest

class FaceVerificationViewModel : ViewModel() {
    
    val livenessDetector = LivenessDetector()

    private var _livenessState = mutableStateOf<LivenessState>(LivenessState.Idle)
    val livenessState: State<LivenessState> = _livenessState

    private var _isProcessing = mutableStateOf(false)
    val isProcessing: State<Boolean> = _isProcessing

    private var _capturedImages = mutableStateListOf<ByteArray>()
    val capturedImages: List<ByteArray> = _capturedImages

    private var _instructionText = mutableStateOf("Position your face in the center")
    val instructionText: State<String> = _instructionText

    private var _progress = mutableFloatStateOf(0f)
    val progress: State<Float> = _progress

    private var imageCapture: ImageCapture? = null
    private var context: android.content.Context? = null

    init {
        // Start verification with a random sequence of 2 challenges
        livenessDetector.startVerification()

        viewModelScope.launch {
            livenessDetector.state.collectLatest { state ->
                _livenessState.value = state
                updateInstructions(state)

                when (state) {
                    is LivenessState.ChallengePassed -> {
                        // Capture image when a challenge is passed
                        captureImageFromCamera { imageBytes ->
                            if (imageBytes.isNotEmpty()) {
                                _capturedImages.add(imageBytes)
                            }
                        }
                    }
                    is LivenessState.Success -> {
                        // Verification complete
                    }
                    is LivenessState.Failed -> {
                        // Restart on failure after delay
                        delay(2000)
                        livenessDetector.startVerification()
                    }
                    else -> {}
                }
            }
        }
    }

    fun setImageCapture(capture: ImageCapture, ctx: android.content.Context) {
        imageCapture = capture
        context = ctx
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

    private fun updateInstructions(state: LivenessState) {
        _instructionText.value = when (state) {
            is LivenessState.Idle -> "Initializing..."
            is LivenessState.SearchingForFace -> "Position your face in the center"
            is LivenessState.ActiveChallenge -> state.challenge.instruction
            is LivenessState.ChallengePassed -> "Great!"
            is LivenessState.Success -> "Verification completed!"
            is LivenessState.Failed -> state.reason
            else -> ""
        }

        _progress.floatValue = when (state) {
            is LivenessState.ActiveChallenge -> {
                // Approximate progress based on challenge index
                state.challengeIndex.toFloat() / state.totalChallenges.toFloat()
            }
            is LivenessState.ChallengePassed -> 1f
            is LivenessState.Success -> 1f
            else -> 0f
        }
    }

    override fun onCleared() {
        super.onCleared()
        // ML Kit FaceDetector does not require manual cleanup in latest versions, 
        // but ImageAnalysis is managed by CameraX lifecycle.
    }
}

