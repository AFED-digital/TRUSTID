package com.afeddigital.trustid.ml.face

/**
 * Types of liveness challenges that can be presented to the user.
 */
enum class LivenessChallenge(val instruction: String) {
    BLINK("Please blink your eyes"),
    SMILE("Please smile naturally"),
    TURN_HEAD_LEFT("Turn your head to the left"),
    TURN_HEAD_RIGHT("Turn your head to the right");
    
    companion object {
        fun getRandomSequence(length: Int = 2): List<LivenessChallenge> {
            val available = listOf(BLINK, SMILE, TURN_HEAD_LEFT, TURN_HEAD_RIGHT)
            return available.shuffled().take(length)
        }
    }
}
