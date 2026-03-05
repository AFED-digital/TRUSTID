package com.afeddigital.trustid.core

/**
 * Represents the position and properties of a detected face
 */
data class FacePosition(
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 0f,
    val height: Float = 0f,
    val confidence: Float = 0f,
    val yaw: Float = 0f, // Head rotation left/right
    val pitch: Float = 0f, // Head rotation up/down
    val roll: Float = 0f // Head tilt
)

/**
 * Enumeration of face verification steps
 */
enum class FaceVerificationStep {
    CENTER, LEFT_TURN, RIGHT_TURN, COMPLETED
}

/**
 * Result of face verification process
 */
data class VerificationResult(
    val isSuccess: Boolean,
    val capturedImages: List<ByteArray>,
    val error: VerificationError? = null
)

/**
 * Errors that can occur during face verification
 */
sealed class VerificationError(val message: String) {
    object CameraPermissionDenied : VerificationError("Camera permission is required")
    object CameraNotAvailable : VerificationError("Camera is not available")
    object FaceDetectionFailed : VerificationError("Face detection failed")
    object ImageCaptureError : VerificationError("Failed to capture image")
    object UserCancelled : VerificationError("User cancelled verification")
    data class UnknownError(val throwable: Throwable) : VerificationError(throwable.message ?: "Unknown error")
}

/**
 * Callback interface for face verification completion
 */
interface VerificationCallback {
    fun onSuccess(result: VerificationResult)
    fun onError(error: VerificationError)
    fun onProgress(step: FaceVerificationStep, progress: Float)
}