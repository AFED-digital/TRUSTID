package com.afeddigital.trustid.ui.viewmodel

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afeddigital.trustid.ui.faceverification.FaceVerificationStep
import com.trustid.core.verification.FacePosition
import com.trustid.core.verification.FaceVerificationStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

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

    private var _progress = mutableStateOf(0f)
    val progress: State<Float> = _progress

    // Auto-capture timing
    private var stableFrameCount = 0
    private val requiredStableFrames = 10 // ~333ms at 30fps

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
            _progress.value = minOf(1f, stableFrameCount / requiredStableFrames.toFloat())

            if (stableFrameCount >= requiredStableFrames) {
                performAutoCapture()
            }
        } else {
            stableFrameCount = 0
            _progress.value = 0f
        }

        updateInstructions()
    }

    private fun isFaceInOval(position: FacePosition): Boolean {
        // Check if face center is within the oval guide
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
            _progress.value = 0f

            // Simulate image capture
            delay(200)

            // Add captured image (placeholder)
            _capturedImages.add(ByteArray(0))

            // Move to next step
            _currentStep.value = when (_currentStep.value) {
                FaceVerificationStep.CENTER -> FaceVerificationStep.LEFT_TURN
                FaceVerificationStep.LEFT_TURN -> FaceVerificationStep.RIGHT_TURN
                FaceVerificationStep.RIGHT_TURN -> FaceVerificationStep.COMPLETED
                FaceVerificationStep.COMPLETED -> FaceVerificationStep.COMPLETED
            }

            delay(500)
            _isProcessing.value = false
        }
    }

    private fun updateInstructions() {
        _instructionText.value = when (_currentStep.value) {
            FaceVerificationStep.CENTER -> {
                if (_progress.value > 0f) "Hold still..." else "Position your face in the center"
            }
            FaceVerificationStep.LEFT_TURN -> {
                if (_progress.value > 0f) "Hold still..." else "Turn your head slowly to the left"
            }
            FaceVerificationStep.RIGHT_TURN -> {
                if (_progress.value > 0f) "Hold still..." else "Turn your head slowly to the right"
            }
            FaceVerificationStep.COMPLETED -> "Verification completed!"
        }
    }

    fun reset() {
        _currentStep.value = FaceVerificationStep.CENTER
        _facePosition.value = FacePosition()
        _isProcessing.value = false
        _capturedImages.clear()
        _instructionText.value = "Position your face in the center"
        _progress.value = 0f
        stableFrameCount = 0
    }
}