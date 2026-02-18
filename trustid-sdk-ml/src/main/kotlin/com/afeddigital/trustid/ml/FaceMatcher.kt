package com.afeddigital.trustid.ml

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.delay
import kotlin.random.Random

data class FaceMatchResult(
    val isMatch: Boolean,
    val similarity: Float,
    val message: String
)

class FaceMatcher(private val context: Context) {

    /**
     * Matches a face from an ID card against a live selfie.
     * 
     * NOTE: This is a placeholder implementation as the original FaceMatcher was missing.
     * It simulates processing delay and returns a random result (biased towards success).
     */
    suspend fun matchFaces(idPhoto: Bitmap, selfie: Bitmap): FaceMatchResult {
        // Simulate processing time
        delay(1500)

        // Mock logic: 80% chance of match
        val isSuccess = Random.nextFloat() > 0.2f
        val similarity = if (isSuccess) {
            0.85f + (Random.nextFloat() * 0.14f) // 0.85 - 0.99
        } else {
            0.3f + (Random.nextFloat() * 0.3f)   // 0.30 - 0.60
        }

        return FaceMatchResult(
            isMatch = isSuccess,
            similarity = similarity,
            message = if (isSuccess) "Face matched successfully" else "Face mismatch detected"
        )
    }
}
