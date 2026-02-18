package com.afeddigital.trustid.core

/**
 * Result from document detection processing
 */
sealed class ScanResult {
    /**
     * No document detected in frame
     */
    object NoDocument : ScanResult()

    /**
     * Document detected with confidence score
     */
    data class DocumentDetected(
        val documentType: DocumentType,
        val confidence: Float,
        val boundingBox: BoundingBox? = null
    ) : ScanResult()

    /**
     * Quality issues preventing capture
     */
    data class QualityIssue(
        val issue: QualityProblem
    ) : ScanResult()

    /**
     * Document captured successfully
     */
    data class Captured(
        val documentType: DocumentType,
        val imageData: ByteArray
    ) : ScanResult() {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as Captured

            if (documentType != other.documentType) return false
            if (!imageData.contentEquals(other.imageData)) return false

            return true
        }

        override fun hashCode(): Int {
            var result = documentType.hashCode()
            result = 31 * result + imageData.contentHashCode()
            return result
        }
    }

    /**
     * Error occurred during processing
     */
    data class Error(
        val message: String,
        val throwable: Throwable? = null
    ) : ScanResult()
}

/**
 * Bounding box for detected document
 */
data class BoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Quality problems that prevent capture
 */
enum class QualityProblem {
    BLURRY,
    GLARE,
    TOO_DARK,
    EDGES_NOT_VISIBLE,
    WRONG_ANGLE,
    TOO_FAR,
    TOO_CLOSE;

    val userMessage: String
        get() = when (this) {
            BLURRY -> "Hold steady - image is blurry"
            GLARE -> "Reduce glare on document"
            TOO_DARK -> "More light needed"
            EDGES_NOT_VISIBLE -> "Show entire document"
            WRONG_ANGLE -> "Hold document flat"
            TOO_FAR -> "Move closer to document"
            TOO_CLOSE -> "Move back from document"
        }
}
