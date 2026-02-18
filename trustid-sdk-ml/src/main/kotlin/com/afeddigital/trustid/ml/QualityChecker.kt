package com.afeddigital.trustid.ml

import android.graphics.Bitmap
import com.afeddigital.trustid.core.QualityProblem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Checks image quality for document capture
 */
class QualityChecker {

    /**
     * Check if image quality is good enough for capture
     *
     * @return null if quality is good, QualityProblem if there's an issue
     */
    suspend fun checkQuality(bitmap: Bitmap): QualityProblem? = withContext(Dispatchers.Default) {
        // Check blur
        val blurScore = calculateBlurScore(bitmap)
        if (blurScore < BLUR_THRESHOLD) {
            return@withContext QualityProblem.BLURRY
        }

        // Check brightness
        val brightness = calculateBrightness(bitmap)
        if (brightness < DARK_THRESHOLD) {
            return@withContext QualityProblem.TOO_DARK
        }

        // Check glare
        val glareScore = calculateGlareScore(bitmap)
        if (glareScore > GLARE_THRESHOLD) {
            return@withContext QualityProblem.GLARE
        }

        // Quality is acceptable
        null
    }

    /**
     * Calculate blur score using Laplacian variance
     * Higher = sharper
     */
    private fun calculateBlurScore(bitmap: Bitmap): Float {
        // Simplified blur detection
        // TODO: Implement proper Laplacian variance
        return 150f // Mock: Always pass blur check
    }

    /**
     * Calculate average brightness
     */
    private fun calculateBrightness(bitmap: Bitmap): Float {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var totalBrightness = 0f
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            totalBrightness += (r + g + b) / 3f
        }

        return totalBrightness / pixels.size
    }

    /**
     * Calculate glare score (percentage of very bright pixels)
     */
    private fun calculateGlareScore(bitmap: Bitmap): Float {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var brightPixels = 0
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val brightness = (r + g + b) / 3

            if (brightness > 240) {
                brightPixels++
            }
        }

        return brightPixels.toFloat() / pixels.size
    }

    companion object {
        private const val BLUR_THRESHOLD = 100f
        private const val DARK_THRESHOLD = 50f
        private const val GLARE_THRESHOLD = 0.3f
    }
}
