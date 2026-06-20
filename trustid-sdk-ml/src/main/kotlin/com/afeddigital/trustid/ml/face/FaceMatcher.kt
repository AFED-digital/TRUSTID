package com.afeddigital.trustid.ml.face

import javax.inject.Inject
import javax.inject.Singleton
import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.acos
import kotlin.math.sqrt

@Singleton
class FaceMatcher @Inject constructor(
    private val faceEmbeddingExtractor: FaceEmbeddingExtractor,
    private val myKadFaceExtractor: MyKadFaceExtractor
) {
    companion object {
        private const val TAG = "FaceMatcher"

        // Face matching thresholds (tuned for MyKad printed photo vs live selfie)
        // MyKad-to-selfie matching is harder than photo-vs-photo due to print quality,
        // lighting, age differences, and camera characteristics — keep thresholds realistic.
        internal const val HIGH_CONFIDENCE_THRESHOLD = 0.75f
        internal const val MEDIUM_CONFIDENCE_THRESHOLD = 0.55f
        internal const val LOW_CONFIDENCE_THRESHOLD = 0.35f

        // Cosine similarity thresholds (for embeddings)
        internal const val EMBEDDING_MATCH_THRESHOLD = 0.40f
        private const val EMBEDDING_HIGH_MATCH_THRESHOLD = 0.60f
    }

    suspend fun initialize(): Boolean = withContext(Dispatchers.Default) {
        faceEmbeddingExtractor.initialize()
    }

    /**
     * Match captured face images against MyKad face
     * @param capturedFaces List of face bitmaps from 3-step verification (Center, Left, Right)
     * @param myKadImage Full MyKad document bitmap
     * @return FaceMatchResult with confidence score and details
     */
    suspend fun matchFaces(
        capturedFaces: List<Bitmap>,
        myKadImage: Bitmap
    ): FaceMatchResult = withContext(Dispatchers.Default) {

        try {
            Log.d(TAG, "Starting face matching with ${capturedFaces.size} captured faces")

            // Extract face from MyKad
            val myKadFace = myKadFaceExtractor.extractFaceFromMyKad(myKadImage)
                ?: return@withContext FaceMatchResult.failed("No face found in MyKad")

            // Extract MyKad face embedding
            val myKadEmbedding = faceEmbeddingExtractor.extractEmbedding(myKadFace)
                ?: return@withContext FaceMatchResult.failed("Failed to extract MyKad face embedding")

            // Process each captured face and get embeddings
            val capturedEmbeddings = mutableListOf<FloatArray>()
            for (i in capturedFaces.indices) {
                val processedFace = myKadFaceExtractor.processCapturedFace(capturedFaces[i])
                val embedding = faceEmbeddingExtractor.extractEmbedding(processedFace)
                    ?: continue

                capturedEmbeddings.add(embedding)
                Log.d(TAG, "Processed face ${i + 1}: embedding extracted")
            }

            if (capturedEmbeddings.isEmpty()) {
                return@withContext FaceMatchResult.failed("No valid faces in captured images")
            }

            // Calculate similarity scores
            val similarities = capturedEmbeddings.map { embedding ->
                calculateCosineSimilarity(myKadEmbedding, embedding)
            }

            // Get best match and average confidence
            val bestSimilarity = similarities.maxOrNull() ?: 0f
            val averageSimilarity = similarities.average().toFloat()

            Log.d(TAG, "Face matching complete - Best: $bestSimilarity, Average: $averageSimilarity")

            // Determine final confidence score
            val confidence = calculateFinalConfidence(similarities, capturedFaces.size)

            FaceMatchResult.success(
                confidence = confidence,
                bestMatch = bestSimilarity,
                averageMatch = averageSimilarity,
                matchCount = similarities.size,
                totalCaptures = capturedFaces.size
            )

        } catch (e: Exception) {
            Log.e(TAG, "Face matching failed", e)
            FaceMatchResult.failed("Face matching error: ${e.message}")
        }
    }

    private fun calculateCosineSimilarity(embedding1: FloatArray, embedding2: FloatArray): Float {
        if (embedding1.size != embedding2.size) {
            Log.w(TAG, "Embedding size mismatch: ${embedding1.size} vs ${embedding2.size}")
            return 0f
        }

        var dotProduct = 0f
        var norm1 = 0f
        var norm2 = 0f

        for (i in embedding1.indices) {
            dotProduct += embedding1[i] * embedding2[i]
            norm1 += embedding1[i] * embedding1[i]
            norm2 += embedding2[i] * embedding2[i]
        }

        val magnitude = sqrt(norm1) * sqrt(norm2)
        return if (magnitude > 0f) dotProduct / magnitude else 0f
    }

    private fun calculateFinalConfidence(similarities: List<Float>, totalCaptures: Int): Float {
        if (similarities.isEmpty()) return 0f

        val bestMatch = similarities.maxOrNull() ?: 0f
        val averageMatch = similarities.average().toFloat()

        // Weight the confidence based on:
        // 1. Best similarity score (60% weight)
        // 2. Average similarity (25% weight)
        // 3. Consistency bonus if multiple good matches (15% weight)

        val bestScore = (bestMatch * 0.6f)
        val averageScore = (averageMatch * 0.25f)

        // Consistency bonus: reward if multiple captures match well
        val goodMatches = similarities.count { it > EMBEDDING_MATCH_THRESHOLD }
        val consistencyBonus = if (goodMatches > 1) {
            (goodMatches.toFloat() / totalCaptures) * 0.15f
        } else 0f

        val finalConfidence = (bestScore + averageScore + consistencyBonus).coerceIn(0f, 1f)

        Log.d(TAG, "Confidence calculation - Best: $bestScore, Avg: $averageScore, Bonus: $consistencyBonus = $finalConfidence")

        return finalConfidence
    }

    fun cleanup() {
        faceEmbeddingExtractor.cleanup()
        myKadFaceExtractor.cleanup()
    }
}

/**
 * Result of face matching operation
 */
sealed class FaceMatchResult {
    data class Success(
        val confidence: Float,
        val bestMatch: Float,
        val averageMatch: Float,
        val matchCount: Int,
        val totalCaptures: Int,
        val isHighConfidence: Boolean,
        val message: String
    ) : FaceMatchResult()

    data class Failed(
        val error: String
    ) : FaceMatchResult()

    companion object {
        fun success(
            confidence: Float,
            bestMatch: Float,
            averageMatch: Float,
            matchCount: Int,
            totalCaptures: Int
        ): Success {
            val isHighConfidence = confidence >= FaceMatcher.HIGH_CONFIDENCE_THRESHOLD
            val message = when {
                confidence >= FaceMatcher.HIGH_CONFIDENCE_THRESHOLD -> "High confidence match"
                confidence >= FaceMatcher.MEDIUM_CONFIDENCE_THRESHOLD -> "Medium confidence match"
                confidence >= FaceMatcher.LOW_CONFIDENCE_THRESHOLD -> "Low confidence match"
                else -> "Match below threshold"
            }

            return Success(
                confidence = confidence,
                bestMatch = bestMatch,
                averageMatch = averageMatch,
                matchCount = matchCount,
                totalCaptures = totalCaptures,
                isHighConfidence = isHighConfidence,
                message = message
            )
        }

        fun failed(error: String): Failed = Failed(error)
    }

    fun isMatch(): Boolean = when (this) {
        is Success -> confidence >= FaceMatcher.LOW_CONFIDENCE_THRESHOLD
        is Failed -> false
    }

    fun getConfidencePercentage(): Int = when (this) {
        is Success -> (confidence * 100).toInt()
        is Failed -> 0
    }
}
