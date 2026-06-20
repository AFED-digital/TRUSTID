package com.afeddigital.trustid.ml.face

/**
 * Represents the current status of the Liveness Detection process.
 */
sealed class LivenessState {
    object Idle : LivenessState()
    object Initializing : LivenessState()
    
    /**
     * Waiting to find a valid face in the frame before starting challenges.
     */
    object SearchingForFace : LivenessState()

    /**
     * Actively performing a liveness challenge.
     */
    data class ActiveChallenge(
        val challenge: LivenessChallenge,
        val challengeIndex: Int,
        val totalChallenges: Int
    ) : LivenessState()

    /**
     * Transition state when one challenge succeeds, before the next starts.
     */
    data class ChallengePassed(
        val challenge: LivenessChallenge
    ) : LivenessState()

    /**
     * All challenges completed successfully.
     */
    object Success : LivenessState()

    /**
     * The liveness verification failed (e.g., timeout, spoof detected, lost face).
     */
    data class Failed(val reason: String) : LivenessState()
}
