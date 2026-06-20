package com.afeddigital.trustid.core
/**
 * UI state for document scanning flow
 */
sealed class ScanState {
    /**
     * Initial state
     */
    object Idle : ScanState()

    /**
     * Initializing camera and ML models
     */
    object Initializing : ScanState()

    /**
     * Ready to scan, searching for document
     */
    object Searching : ScanState()

    /**
     * Document detected in frame
     */
    data class Detected(
        val documentType: DocumentType,
        val confidence: Float
    ) : ScanState()

    /**
     * Quality issue preventing capture
     */
    data class QualityWarning(
        val problem: QualityProblem
    ) : ScanState()

    /**
     * Capturing document image
     */
    object Capturing : ScanState()

    /**
     * Processing captured image
     */
    object Processing : ScanState()

    /**
     * Document captured successfully
     */
    data class Captured(
        val document: Document
    ) : ScanState()

    /**
     * Scanned object is not a supported ID document
     */
    object UnsupportedDocument : ScanState()

    /**
     * Error occurred
     */
    data class Failed(
        val message: String,
        val canRetry: Boolean = true
    ) : ScanState()
}
