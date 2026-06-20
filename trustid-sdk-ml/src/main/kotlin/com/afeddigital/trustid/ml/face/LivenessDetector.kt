package com.afeddigital.trustid.ml.face

import com.afeddigital.trustid.core.SDKLogger
import com.afeddigital.trustid.core.sdkTag
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native Active Liveness Detector utilizing Google ML Kit Face Detection.
 */
class LivenessDetector {
    private val tag = sdkTag()

    private val _state = MutableStateFlow<LivenessState>(LivenessState.Idle)
    val state: StateFlow<LivenessState> = _state.asStateFlow()

    private val isProcessing = AtomicBoolean(false)

    // ML Kit Face Detector
    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL) // Enables smile/eyes tracking
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .build()
    )

    // Challenge flow tracking
    private var challengeSequence: List<LivenessChallenge> = emptyList()
    private var currentChallengeIndex = 0

    // Blink detection state tracking
    private var hasClosedEyes = false

    fun startVerification(challenges: List<LivenessChallenge> = LivenessChallenge.getRandomSequence(2)) {
        SDKLogger.d(tag, "Starting Liveness Verification with challenges: \$challenges")
        challengeSequence = challenges
        currentChallengeIndex = 0
        hasClosedEyes = false
        _state.value = LivenessState.SearchingForFace
    }

    fun reset() {
        challengeSequence = emptyList()
        currentChallengeIndex = 0
        hasClosedEyes = false
        _state.value = LivenessState.Idle
    }

    fun processImage(inputImage: InputImage, onComplete: () -> Unit = {}) {
        if (_state.value is LivenessState.Idle || _state.value is LivenessState.Success || _state.value is LivenessState.Failed) {
            onComplete()
            return
        }

        if (!isProcessing.compareAndSet(false, true)) {
            onComplete()
            return // Skip frame if already processing
        }

        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                handleFaces(faces)
            }
            .addOnFailureListener { e ->
                SDKLogger.e(tag, "Face detection failed", e)
                _state.value = LivenessState.Failed("Detection error: \${e.message}")
            }
            .addOnCompleteListener {
                onComplete()
                isProcessing.set(false)
            }
    }

    private fun handleFaces(faces: List<Face>) {
        if (faces.isEmpty()) {
            if (_state.value !is LivenessState.SearchingForFace) {
                // Face lost during challenge
                _state.value = LivenessState.Failed("Face lost from frame.")
            }
            return
        }

        if (faces.size > 1) {
            _state.value = LivenessState.Failed("Multiple faces detected. Please ensure only one person is in the frame.")
            return
        }

        val face = faces.first()

        // Centrality check (could add bounds checking here based on frame size)
        
        when (val currentState = _state.value) {
            is LivenessState.SearchingForFace -> {
                // Face found, start first challenge
                startNextChallenge()
            }
            is LivenessState.ActiveChallenge -> {
                evaluateChallenge(face, currentState.challenge)
            }
            is LivenessState.ChallengePassed -> {
                // Optional: add a slight delay here if we want to show a "Good job!" intermediate state
                startNextChallenge()
            }
            else -> {}
        }
    }

    private fun startNextChallenge() {
        if (currentChallengeIndex < challengeSequence.size) {
            hasClosedEyes = false // Reset blink tracker
            val nextChallenge = challengeSequence[currentChallengeIndex]
            _state.value = LivenessState.ActiveChallenge(
                challenge = nextChallenge,
                challengeIndex = currentChallengeIndex,
                totalChallenges = challengeSequence.size
            )
        } else {
            _state.value = LivenessState.Success
        }
    }

    private fun evaluateChallenge(face: Face, challenge: LivenessChallenge) {
        val passed = when (challenge) {
            LivenessChallenge.BLINK -> evaluateBlink(face)
            LivenessChallenge.SMILE -> evaluateSmile(face)
            LivenessChallenge.TURN_HEAD_LEFT -> evaluateHeadLeft(face)
            LivenessChallenge.TURN_HEAD_RIGHT -> evaluateHeadRight(face)
        }

        if (passed) {
            SDKLogger.d(tag, "Challenge passed: $challenge")
            _state.value = LivenessState.ChallengePassed(challenge)
            currentChallengeIndex++
            startNextChallenge()
        }
    }

    private fun evaluateBlink(face: Face): Boolean {
        val leftEye = face.leftEyeOpenProbability
        val rightEye = face.rightEyeOpenProbability

        if (leftEye == null || rightEye == null) return false

        // State machine for blinking: First detect eyes closed, then eyes open
        if (!hasClosedEyes) {
            if (leftEye < 0.3f && rightEye < 0.3f) {
                hasClosedEyes = true
                SDKLogger.d(tag, "Blink detected: Eyes Closed")
            }
        } else {
            if (leftEye > 0.7f && rightEye > 0.7f) {
                SDKLogger.d(tag, "Blink detected: Eyes Opened")
                return true
            }
        }
        return false
    }

    private fun evaluateSmile(face: Face): Boolean {
        val smileProb = face.smilingProbability ?: return false
        return smileProb > 0.7f
    }

    private fun evaluateHeadLeft(face: Face): Boolean {
        // eulerY is positive when looking to the right (from user's perspective it's turning head left)
        // Let's use > 30 for looking left. (Note: eulerY is positive when facing left of camera, negative when facing right)
        return face.headEulerAngleY > 30f
    }

    private fun evaluateHeadRight(face: Face): Boolean {
        return face.headEulerAngleY < -30f
    }
}
