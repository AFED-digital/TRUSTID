package com.afeddigital.trustid.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afeddigital.trustid.camera.CameraManager
import com.afeddigital.trustid.core.*
import com.afeddigital.trustid.ml.DocumentDetector
import com.afeddigital.trustid.ml.MyKadParser
import com.afeddigital.trustid.ml.OCREngine
import com.afeddigital.trustid.ml.PassportMRZParser
import com.afeddigital.trustid.ml.QualityChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * ViewModel for document scanning with OCR
 * NOW WITH TOAST SUPPORT! 🎉
 */
class ScanViewModel(
    private val documentDetector: DocumentDetector,
    private val qualityChecker: QualityChecker
) : ViewModel() {

    // CameraManager is bound when UI is attached
    private var cameraManager: CameraManager? = null

    private val _state = MutableStateFlow<ScanState>(ScanState.Initializing)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    // 🆕 Toast message flow
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var detectionJob: Job? = null
    private var consecutiveDetections = 0
    private var consecutiveQualityFailures = 0
    private var lastDetectedType: DocumentType? = null
    private var isProcessing = false

    // OCR Engine
    private val ocrEngine = OCREngine()

    init {
        initialize()
    }

    /**
     * Bind CameraManager from UI
     */
    fun bindCameraManager(manager: CameraManager) {
        this.cameraManager = manager
    }

    /**
     * Initialize the scan system
     */
    private fun initialize() {
        viewModelScope.launch {
            try {
                Timber.d("Initializing ScanViewModel")
                showToast("📷 Initializing camera...")

                // Initialize ML components
                documentDetector.initialize()

                _state.value = ScanState.Idle
                showToast(" Ready to scan!")

                Timber.d("Initialization complete, ready to scan")
            } catch (e: Exception) {
                Timber.e(e, "Initialization failed")
                _state.value = ScanState.Failed(e.message ?: "Initialization failed")
                showToast("Initialization failed: ${e.message}")
            }
        }
    }

    /**
     * Start continuous document detection
     */
    fun startDetection() {
        if (isProcessing) {
            Timber.w("Already processing, ignoring detection request")
            return
        }

        Timber.d("Resetting detection state")
        consecutiveDetections = 0
        consecutiveQualityFailures = 0
        lastDetectedType = null
        _state.value = ScanState.Searching

        showToast("Looking for document...")
    }

    /**
     * Stop detection
     */
    fun stopDetection() {
        Timber.d("Stopping detection")
        detectionJob?.cancel()
        detectionJob = null
        consecutiveDetections = 0
        consecutiveQualityFailures = 0
        lastDetectedType = null
    }

    /**
     * Reset scanning state
     */
    fun reset() {
        isProcessing = false
        consecutiveDetections = 0
        consecutiveQualityFailures = 0
        lastDetectedType = null
        _state.value = ScanState.Searching
        showToast("🔄 Ready to scan again")
    }

    /**
     * Process a single camera frame
     */
    fun processFrame(bitmap: Bitmap) {
        // Prevent flood of processing — only process during Searching or Detected states
        if (isProcessing) return
        val currentState = _state.value
        if (currentState !is ScanState.Searching && currentState !is ScanState.Detected &&
            currentState !is ScanState.QualityWarning) return

        viewModelScope.launch {
            withContext(Dispatchers.Default) {
                try {
                    // 1. Detect document type
                    val result = documentDetector.detect(bitmap)

                    when (result) {
                        is ScanResult.DocumentDetected -> {
                            Timber.d("Detected: ${result.documentType} (${result.confidence})")

                            // Check if same type as last detection
                            if (result.documentType == lastDetectedType) {
                                consecutiveDetections++
                            } else {
                                consecutiveDetections = 1
                                lastDetectedType = result.documentType

                                showToast("${result.documentType.name} detected!")
                            }

                            // 2. Check quality
                            val problem = qualityChecker.checkQuality(bitmap)
                            if (problem != null) {
                                consecutiveQualityFailures++
                                // Only show warning after multiple consecutive failures (debounce)
                                if (consecutiveQualityFailures >= CONSECUTIVE_QUALITY_FAILURES_BEFORE_WARNING) {
                                    Timber.d("Quality issue: ${problem.userMessage}")
                                    _state.value = ScanState.QualityWarning(problem)
                                    showToast("${problem.userMessage}")
                                }
                                return@withContext
                            }

                            consecutiveQualityFailures = 0

                            // Update UI state
                            _state.value = ScanState.Detected(
                                documentType = result.documentType,
                                confidence = result.confidence
                            )

                            // 3. Auto-capture after 3 consecutive good detections
                            if (consecutiveDetections >= CONSECUTIVE_DETECTIONS_REQUIRED) {
                                Timber.d("Auto-capturing after $consecutiveDetections consecutive detections")
                                showToast("📸 Capturing...")
                                capture(result.documentType)
                            } else if (consecutiveDetections == 2) {
                                showToast("📱 Hold steady...")
                            }
                        }

                        is ScanResult.NoDocument -> {
                            consecutiveDetections = 0
                            consecutiveQualityFailures = 0
                            lastDetectedType = null
                            _state.value = ScanState.Searching
                        }

                        is ScanResult.Error -> {
                            Timber.e("Detection error: ${result.message}")
                            showToast("Error: ${result.message}")
                        }

                        else -> {}
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Frame processing error")
                    showToast("Processing error")
                }
            }
        }
    }

    /**
     * Capture document with OCR processing
     */
    fun capture(documentType: DocumentType = lastDetectedType ?: DocumentType.MYKAD) {
        if (isProcessing) {
            Timber.w("Already processing, ignoring capture request")
            return
        }

        viewModelScope.launch {
            try {
                isProcessing = true
                _state.value = ScanState.Processing

                Timber.d("Capturing document: $documentType")
                showToast("📸 Processing...")

                // 1. Take photo
                val manager = cameraManager ?: throw IllegalStateException("CameraManager not bound")
                val bitmap = withContext(Dispatchers.IO) {
                    manager.takePhoto()
                }

                Timber.d("Photo captured: ${bitmap.width}x${bitmap.height}")
                showToast("Extracting text...")

                // 2. Run OCR
                Timber.d("Starting OCR extraction...")
                val ocrText = ocrEngine.extractText(bitmap)
                Timber.d("📝 OCR extracted ${ocrText.length} characters")

                // 3. Parse fields based on document type
                val document: Document = when (documentType) {
                    DocumentType.MYKAD, DocumentType.MYPR, DocumentType.MYKAS -> {
                        Timber.d("📋 Parsing Malaysian ID fields (${documentType.name})...")
                        showToast("📋 Reading ${documentType.displayName}...")

                        val parsed = MyKadParser.parse(ocrText)
                        val ocrConf = calculateOCRConfidence(parsed)

                        when (documentType) {
                            DocumentType.MYPR -> MyPR(
                                type = DocumentType.MYPR,
                                frontImage = bitmap,
                                prNumber = parsed.icNumber,
                                fullName = parsed.fullName,
                                dateOfBirth = parsed.dateOfBirth,
                                nationality = parsed.nationality ?: "PERMANENT RESIDENT",
                                ocrConfidence = ocrConf,
                                confidence = 0.99f,
                                scanTimestamp = System.currentTimeMillis()
                            )
                            DocumentType.MYKAS -> MyKAS(
                                type = DocumentType.MYKAS,
                                frontImage = bitmap,
                                icNumber = parsed.icNumber,
                                fullName = parsed.fullName,
                                dateOfBirth = parsed.dateOfBirth,
                                expiryDate = parsed.expiryDate,
                                ocrConfidence = ocrConf,
                                confidence = 0.99f,
                                scanTimestamp = System.currentTimeMillis()
                            )
                            else -> MyKad(
                                type = DocumentType.MYKAD,
                                frontImage = bitmap,
                                icNumber = parsed.icNumber,
                                fullName = parsed.fullName,
                                dateOfBirth = parsed.dateOfBirth,
                                gender = Gender.fromString(parsed.gender ?: ""),
                                address = parsed.address,
                                religion = parsed.religion,
                                nationality = parsed.nationality ?: "WARGANEGARA",
                                ocrConfidence = ocrConf,
                                confidence = 0.99f,
                                scanTimestamp = System.currentTimeMillis()
                            )
                        }
                    }

                    DocumentType.PASSPORT -> {
                        Timber.d("🛂 Parsing Passport MRZ...")
                        showToast("🛂 Reading passport...")

                        val parsed = PassportMRZParser.parse(ocrText)
                        Passport(
                            type = DocumentType.PASSPORT,
                            frontImage = bitmap,
                            passportNumber = parsed.passportNumber,
                            fullName = parsed.fullName,
                            surname = parsed.surname,
                            givenNames = parsed.givenNames,
                            dateOfBirth = parsed.dateOfBirth,
                            gender = parsed.gender?.let { Gender.fromString(it) },
                            nationality = parsed.nationality,
                            expiryDate = parsed.expiryDate,
                            mrzLine1 = parsed.mrzLine1,
                            mrzLine2 = parsed.mrzLine2,
                            mrzValid = parsed.isValid,
                            ocrConfidence = if (parsed.isValid) 0.95f else 0.70f,
                            confidence = 0.95f,
                            scanTimestamp = System.currentTimeMillis()
                        )
                    }

                    else -> {
                        UnknownDocument(
                            type = documentType,
                            frontImage = bitmap,
                            confidence = 0.80f,
                            scanTimestamp = System.currentTimeMillis()
                        )
                    }
                }

                Timber.d(" Document captured successfully")
                logExtractedFields(document)

                // 🆕 Show success toast
                showToast(" Capture complete!")

                // Update state
                _state.value = ScanState.Captured(document)

            } catch (e: Exception) {
                Timber.e(e, "Capture failed")
                _state.value = ScanState.Failed(e.message ?: "Capture failed")
                showToast("Capture failed: ${e.message}")
            } finally {
                isProcessing = false
            }
        }
    }

    /**
     * 🆕 Show a toast message
     */
    private fun showToast(message: String) {
        _toastMessage.value = message
        Timber.d("🍞 Toast: $message")
    }

    /**
     * 🆕 Clear the toast message (call after showing)
     */
    fun clearToast() {
        _toastMessage.value = null
    }

    /**
     * Calculate OCR confidence
     */
    private fun calculateOCRConfidence(parsed: MyKadParser.ParsedMyKad): Float {
        val fields = listOf(
            parsed.icNumber,
            parsed.fullName,
            parsed.dateOfBirth,
            parsed.gender,
            parsed.address
        )
        val extractedCount = fields.count { it != null }
        val confidence = (extractedCount.toFloat() / fields.size.toFloat())
        Timber.d("OCR Confidence: ${String.format("%.0f%%", confidence * 100)} ($extractedCount/5 fields)")
        return confidence
    }

    /**
     * Log extracted fields
     */
    private fun logExtractedFields(document: Document) {
        when (document) {
            is MyKad -> {
                Timber.d("📋 MyKad Extracted:")
                Timber.d("   IC Number: ${document.icNumber ?: ""}")
                Timber.d("   Name: ${document.fullName ?: ""}")
                Timber.d("   DOB: ${document.dateOfBirth ?: ""}")
                Timber.d("   Gender: ${document.gender ?: ""}")
                Timber.d("   Address: ${document.address?.take(50) ?: ""}...")
                Timber.d("   OCR Confidence: ${String.format("%.0f%%", document.ocrConfidence * 100)}")
            }
            is Passport -> {
                Timber.d("🛂 Passport Extracted:")
                Timber.d("   Passport#: ${document.passportNumber ?: ""}")
                Timber.d("   Name: ${document.fullName ?: ""}")
                Timber.d("   DOB: ${document.dateOfBirth ?: ""}")
                Timber.d("   Gender: ${document.gender ?: ""}")
                Timber.d("   Nationality: ${document.nationality ?: ""}")
                Timber.d("   Expiry: ${document.expiryDate ?: ""}")
                Timber.d("   MRZ Valid: ${if (document.mrzValid) "" else ""}")
                Timber.d("   OCR Confidence: ${String.format("%.0f%%", document.ocrConfidence * 100)}")
            }
            else -> {
                Timber.d("📄 Document captured: ${document.type}")
            }
        }
    }

    /**
     * Clean up resources
     */
    override fun onCleared() {
        super.onCleared()
        stopDetection()
        ocrEngine.close()
        Timber.d("ScanViewModel cleared")
    }

    companion object {
        private const val CONSECUTIVE_DETECTIONS_REQUIRED = 3
        private const val CONSECUTIVE_QUALITY_FAILURES_BEFORE_WARNING = 3
    }
}