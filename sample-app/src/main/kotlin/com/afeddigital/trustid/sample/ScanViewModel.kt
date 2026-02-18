package com.afeddigital.trustid.sample

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afeddigital.trustid.core.DocumentType
import com.afeddigital.trustid.core.Gender
import com.afeddigital.trustid.core.IMM13
import com.afeddigital.trustid.core.MyKAS
import com.afeddigital.trustid.core.MyKad
import com.afeddigital.trustid.core.MyPR
import com.afeddigital.trustid.core.MyTentera
import com.afeddigital.trustid.core.Passport
import com.afeddigital.trustid.core.ScanResult
import com.afeddigital.trustid.core.ScanState
import com.afeddigital.trustid.core.UnknownDocument
import com.afeddigital.trustid.ml.DocumentDetector
import com.afeddigital.trustid.ml.MyKadParser
import com.afeddigital.trustid.ml.OCREngine
import com.afeddigital.trustid.ml.QualityChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

class ScanViewModel(
    private val detector: DocumentDetector,
    private val qualityChecker: QualityChecker,
    private val ocrEngine: OCREngine
) : ViewModel() {

    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    private val _debugBitmap = MutableStateFlow<Bitmap?>(null)
    val debugBitmap: StateFlow<Bitmap?> = _debugBitmap.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Progress: 0.0 to 1.0 — ONLY shows for valid documents, NOT for UNKNOWN
    private val _validationProgress = MutableStateFlow(0f)
    val validationProgress: StateFlow<Float> = _validationProgress.asStateFlow()

    private var consecutiveDetections = 0
    private var consecutiveGoodQuality = 0
    private var isProcessing = false

    init {
        initialize()
    }

    private fun initialize() {
        _state.value = ScanState.Initializing
        viewModelScope.launch {
            try {
                showToast("Initializing...")
                detector.initialize()
                _state.value = ScanState.Searching
                _validationProgress.value = 0f
                showToast("Ready to scan!")
                Timber.d("Initialization complete, ready to scan")
            } catch (e: Exception) {
                Timber.e(e, "Failed to initialize detector")
                _state.value = ScanState.Failed("Failed to initialize: ${e.message}")
                showToast("Init failed: ${e.message}")
            }
        }
    }

    fun processFrame(bitmap: Bitmap) {
        if (isProcessing || _state.value is ScanState.Capturing || _state.value is ScanState.Captured) {
            return
        }

        isProcessing = true

        viewModelScope.launch {
            try {
                val croppedBitmap = cropToCardAspectRatio(bitmap)
                _debugBitmap.value = croppedBitmap

                when (val result = detector.detect(croppedBitmap)) {
                    is ScanResult.DocumentDetected -> {

                        // ── KEY FIX: Only process valid document types ──────────
                        if (result.documentType == DocumentType.UNKNOWN) {
                            // Reset everything for UNKNOWN - no progress, no counting
                            consecutiveDetections = 0
                            consecutiveGoodQuality = 0
                            _validationProgress.value = 0f
                            _state.value = ScanState.Searching
                            return@launch
                        }

                        // ── STRICTER: Higher confidence needed for valid documents ─
                        if (result.confidence < MIN_VALID_CONFIDENCE) {
                            // Still UNKNOWN territory - reset progress
                            consecutiveDetections = 0
                            consecutiveGoodQuality = 0
                            _validationProgress.value = 0f
                            _state.value = ScanState.Searching
                            Timber.d("Valid document but confidence too low: ${result.confidence} for ${result.documentType}")
                            return@launch
                        }

                        // ── VALID DOCUMENT DETECTED ─────────────────────────────
                        consecutiveDetections++
                        consecutiveGoodQuality = 0

                        val qualityProblem = qualityChecker.checkQuality(croppedBitmap)
                        if (qualityProblem != null) {
                            _state.value = ScanState.QualityWarning(qualityProblem)
                            showToast("${qualityProblem.userMessage}")
                        } else {
                            consecutiveGoodQuality++

                            // ── VALIDATION PROGRESS: Only for good quality valid docs ─
                            val progress = (consecutiveDetections.toFloat() / CONSECUTIVE_DETECTIONS_REQUIRED.toFloat()).coerceIn(0f, 1f)
                            _validationProgress.value = progress

                            if (consecutiveDetections == 1) {
                                showToast("${result.documentType.name} detected!")
                            } else if (consecutiveDetections == 2) {
                                showToast("Hold steady...")
                            }

                            _state.value = ScanState.Detected(
                                documentType = result.documentType,
                                confidence = result.confidence
                            )

                            if (consecutiveDetections >= CONSECUTIVE_DETECTIONS_REQUIRED &&
                                consecutiveGoodQuality >= CONSECUTIVE_QUALITY_REQUIRED) {
                                _validationProgress.value = 1f
                                showToast("Capturing...")
                                capture(croppedBitmap, result.documentType, result.confidence)
                            }
                        }
                    }

                    is ScanResult.NoDocument -> {
                        if (_state.value !is ScanState.QualityWarning) {
                            _state.value = ScanState.Searching
                        }
                        // Decay smoothly instead of instant reset
                        consecutiveDetections = (consecutiveDetections - 1).coerceAtLeast(0)
                        consecutiveGoodQuality = 0
                        val progress = (consecutiveDetections.toFloat() / CONSECUTIVE_DETECTIONS_REQUIRED.toFloat()).coerceIn(0f, 1f)
                        _validationProgress.value = progress
                    }

                    is ScanResult.QualityIssue -> {
                        _state.value = ScanState.QualityWarning(result.issue)
                        showToast("${result.issue.userMessage}")
                        consecutiveDetections = 0
                        consecutiveGoodQuality = 0
                        _validationProgress.value = 0f
                    }

                    is ScanResult.Error -> {
                        Timber.e("Detection error: ${result.message}")
                        _state.value = ScanState.Failed(result.message)
                        showToast("Error: ${result.message}")
                        _validationProgress.value = 0f
                    }

                    else -> {}
                }
            } catch (e: Exception) {
                Timber.e(e, "Error processing frame")
            } finally {
                isProcessing = false
            }
        }
    }

    /**
     * Captures document and runs OCR text extraction
     */
    private fun capture(bitmap: Bitmap, documentType: DocumentType, confidence: Float) {

        if (documentType == DocumentType.UNKNOWN) {
            Timber.w("capture() called with UNKNOWN — should never happen")
            reset()
            showToast("No valid document detected")
            return
        }

        _state.value = ScanState.Capturing
        showToast("Processing document...")

        viewModelScope.launch {
            try {
                Timber.d("Capturing document: $documentType (confidence: $confidence)")
                kotlinx.coroutines.delay(500)

                _state.value = ScanState.Processing
                showToast("Extracting text...")

                // ── PHASE 2: OCR TEXT EXTRACTION ───────────────────────────────
                val extractedText = ocrEngine.extractText(bitmap)
                Timber.d("OCR extracted ${extractedText.length} characters")

                // ── Build correct Document subclass with OCR data ──────────────
                val document = when (documentType) {
                    DocumentType.MYKAD -> {
                        val parsed = MyKadParser.parse(extractedText)
                        MyKad(
                            frontImage = bitmap,
                            confidence = confidence,
                            fullName = parsed.fullName,
                            icNumber = parsed.icNumber,
                            dateOfBirth = parsed.dateOfBirth,
                            gender = parsed.gender?.let { Gender.fromString(it) },  // Convert String to Gender enum
                            address = parsed.address,
                            religion = parsed.religion,
                            nationality = parsed.nationality,
                            ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                        )
                    }
                    DocumentType.MYKAS -> {
                        // ── CORRECTED: MyKAS has icNumber, fullName, dateOfBirth, expiryDate ──
                        val parsedFields = parseMYKASText(extractedText)
                        MyKAS(
                            frontImage = bitmap,
                            confidence = confidence,
                            icNumber = parsedFields["icNumber"],
                            fullName = parsedFields["fullName"],
                            dateOfBirth = parsedFields["dateOfBirth"],
                            expiryDate = parsedFields["expiryDate"],
                            ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                        )
                    }
                    DocumentType.MYPR -> {
                        // ── CORRECTED: MyPR has prNumber, fullName, dateOfBirth, nationality ──
                        val parsedFields = parseMyPRText(extractedText)
                        MyPR(
                            frontImage = bitmap,
                            confidence = confidence,
                            prNumber = parsedFields["prNumber"],
                            fullName = parsedFields["fullName"],
                            dateOfBirth = parsedFields["dateOfBirth"],
                            nationality = parsedFields["nationality"],
                            ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                        )
                    }
                    DocumentType.MYTENTERA -> {
                        // ── CORRECTED: MyTentera has militaryNumber, fullName, dateOfBirth ──
                        val parsedFields = parseMyTenteraText(extractedText)
                        MyTentera(
                            frontImage = bitmap,
                            confidence = confidence,
                            militaryNumber = parsedFields["militaryNumber"],
                            fullName = parsedFields["fullName"],
                            dateOfBirth = parsedFields["dateOfBirth"],
                            ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                        )
                    }
                    DocumentType.PASSPORT -> {
                        val parsedFields = parsePassportText(extractedText)
                        Passport(
                            frontImage = bitmap,
                            confidence = confidence,
                            passportNumber = parsedFields["passportNumber"],
                            fullName = parsedFields["fullName"],
                            surname = parsedFields["surname"],
                            givenNames = parsedFields["givenNames"],
                            dateOfBirth = parsedFields["dateOfBirth"],
                            gender = parsedFields["gender"]?.let { Gender.fromString(it) },  // Convert to Gender enum
                            nationality = parsedFields["nationality"],
                            expiryDate = parsedFields["expiryDate"],
                            mrzLine1 = parsedFields["mrzLine1"],
                            mrzLine2 = parsedFields["mrzLine2"],
                            mrzValid = parsedFields["mrzValid"]?.toBoolean() ?: false,
                            ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                        )
                    }
                    DocumentType.IMM13 -> {
                        // ── CORRECTED: IMM13 has immigrationNumber, fullName, dateOfBirth, nationality, expiryDate ──
                        val parsedFields = parseIMM13Text(extractedText)
                        IMM13(
                            frontImage = bitmap,
                            confidence = confidence,
                            immigrationNumber = parsedFields["immigrationNumber"],
                            fullName = parsedFields["fullName"],
                            dateOfBirth = parsedFields["dateOfBirth"],
                            nationality = parsedFields["nationality"],
                            expiryDate = parsedFields["expiryDate"],
                            ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                        )
                    }
                    DocumentType.UNKNOWN -> UnknownDocument()
                }

                Timber.d("Document captured with OCR: ${document.type}")
                showToast("Extraction complete!")
                _state.value = ScanState.Captured(document)

            } catch (e: Exception) {
                Timber.e(e, "Failed to capture or extract text")
                _state.value = ScanState.Failed("Capture failed: ${e.message}", canRetry = true)
                showToast("Capture failed!")
                _validationProgress.value = 0f
            }
        }
    }

    // ── Document-specific text parsers ────────────────────────────────────────

    private fun parseMYKASText(text: String): Map<String, String?> {
        Timber.d("Parsing MYKAS text")
        val fields = mutableMapOf<String, String?>()

        // IC Number pattern for MYKAS
        val icPatterns = listOf(
            Regex("""(\d{6}-\d{2}-\d{4})"""),   // Standard format
            Regex("""(\d{12})""")                // Digits only
        )

        for (pattern in icPatterns) {
            pattern.find(text)?.let { match ->
                fields["icNumber"] = match.groupValues[1]
                Timber.d("Found IC: ${match.groupValues[1]}")

            }
        }

        // Name patterns
        val namePatterns = listOf(
            Regex("""([A-Z]{2,}\s+[A-Z\s]{2,30})"""),
            Regex("""NAMA[:\s]*([A-Z\s]{3,30})""", RegexOption.IGNORE_CASE)
        )

        for (pattern in namePatterns) {
            pattern.find(text)?.let { match ->
                val name = match.groupValues[1].trim()
                if (name.length >= 3 && !name.contains("MALAYSIA") && !name.contains("MYKAS")) {
                    fields["fullName"] = name
                    Timber.d("Found name: $name")

                }
            }
        }

        // Date of birth
        extractDateFromText(text)?.let {
            fields["dateOfBirth"] = it
            Timber.d("Found DOB: $it")
        }

        // Expiry date
        extractExpiryDateFromText(text)?.let {
            fields["expiryDate"] = it
            Timber.d("Found expiry: $it")
        }

        return fields
    }

    private fun parseMyPRText(text: String): Map<String, String?> {
        val fields = mutableMapOf<String, String?>()

        fields["fullName"] = extractNameFromText(text)
        fields["prNumber"] = extractPRNumber(text)
        fields["dateOfBirth"] = extractDateFromText(text)
        fields["nationality"] = extractNationalityFromText(text)

        return fields
    }

    private fun parseMyTenteraText(text: String): Map<String, String?> {
        val fields = mutableMapOf<String, String?>()

        fields["fullName"] = extractNameFromText(text)
        fields["militaryNumber"] = extractMilitaryNumber(text)
        fields["dateOfBirth"] = extractDateFromText(text)

        return fields
    }

    private fun parsePassportText(text: String): Map<String, String?> {
        val fields = mutableMapOf<String, String?>()

        fields["passportNumber"] = extractPassportNumber(text)
        fields["fullName"] = extractNameFromText(text)
        fields["surname"] = extractSurnameFromText(text)
        fields["givenNames"] = extractGivenNamesFromText(text)
        fields["dateOfBirth"] = extractDateFromText(text)
        fields["gender"] = extractGenderFromText(text)
        fields["nationality"] = extractNationalityFromText(text)
        fields["expiryDate"] = extractExpiryDateFromText(text)
        fields["mrzLine1"] = extractMRZLine1(text)
        fields["mrzLine2"] = extractMRZLine2(text)
        fields["mrzValid"] = validateMRZ(text).toString()

        return fields
    }

    private fun parseIMM13Text(text: String): Map<String, String?> {
        val fields = mutableMapOf<String, String?>()

        fields["immigrationNumber"] = extractImmigrationNumber(text)
        fields["fullName"] = extractNameFromText(text)
        fields["dateOfBirth"] = extractDateFromText(text)
        fields["nationality"] = extractNationalityFromText(text)
        fields["expiryDate"] = extractExpiryDateFromText(text)

        return fields
    }

    // ── Helper extraction functions ───────────────────────────────────────────

    private fun extractNameFromText(text: String): String? {
        val namePattern = Regex("""([A-Z]{2,}\s+[A-Z\s]{2,30})""")
        return namePattern.find(text)?.groupValues?.get(1)?.trim()
    }

    private fun extractPRNumber(text: String): String? {
        val prPattern = Regex("""PR[:\s]*([A-Z0-9]{5,12})""", RegexOption.IGNORE_CASE)
        return prPattern.find(text)?.groupValues?.get(1)
    }

    private fun extractMilitaryNumber(text: String): String? {
        val militaryPatterns = listOf(
            Regex("""TENTERA[:\s]*([A-Z0-9]{5,12})""", RegexOption.IGNORE_CASE),
            Regex("""([A-Z]{1,3}\d{5,8})"""),
            Regex("""(\d{5,8})""")
        )

        for (pattern in militaryPatterns) {
            pattern.find(text)?.let { match ->
                return match.groupValues[1]
            }
        }
        return null
    }

    private fun extractPassportNumber(text: String): String? {
        val passportPattern = Regex("""([A-Z]\d{8})""")  // A12345678 format
        return passportPattern.find(text)?.groupValues?.get(1)
    }

    private fun extractImmigrationNumber(text: String): String? {
        val immPattern = Regex("""IMM[:\s]*([A-Z0-9]{5,12})""", RegexOption.IGNORE_CASE)
        return immPattern.find(text)?.groupValues?.get(1)
    }

    private fun extractSurnameFromText(text: String): String? {
        // Extract surname from passport text - implementation depends on format
        return null // Placeholder
    }

    private fun extractGivenNamesFromText(text: String): String? {
        // Extract given names from passport text - implementation depends on format
        return null // Placeholder
    }

    private fun extractMRZLine1(text: String): String? {
        // Extract MRZ line 1 - implementation depends on format
        return null // Placeholder
    }

    private fun extractMRZLine2(text: String): String? {
        // Extract MRZ line 2 - implementation depends on format
        return null // Placeholder
    }

    private fun validateMRZ(text: String): Boolean {
        // Validate MRZ checksum - implementation depends on format
        return false // Placeholder
    }

    private fun extractDateFromText(text: String): String? {
        val datePatterns = listOf(
            Regex("""(\d{1,2}[/-]\d{1,2}[/-]\d{4})"""),
            Regex("""(\d{1,2}\s+(JAN|FEB|MAC|APR|MEI|JUN|JUL|OGO|SEP|OKT|NOV|DIS)\s+\d{4})""", RegexOption.IGNORE_CASE)
        )

        for (pattern in datePatterns) {
            pattern.find(text)?.let { match ->
                return match.groupValues[1]
            }
        }
        return null
    }

    private fun extractGenderFromText(text: String): String? {
        return when {
            text.contains("LELAKI", ignoreCase = true) || text.contains("MALE", ignoreCase = true) -> "MALE"
            text.contains("PEREMPUAN", ignoreCase = true) || text.contains("FEMALE", ignoreCase = true) -> "FEMALE"
            else -> null
        }
    }

    private fun extractNationalityFromText(text: String): String? {
        return when {
            text.contains("WARGANEGARA", ignoreCase = true) -> "WARGANEGARA"
            text.contains("MALAYSIA", ignoreCase = true) -> "MALAYSIA"
            else -> null
        }
    }

    private fun extractExpiryDateFromText(text: String): String? {
        val expiryPattern = Regex("""(?:EXPIRE|TAMAT|EXPIRED)[:\s]*(\d{1,2}[/-]\d{1,2}[/-]\d{4})""", RegexOption.IGNORE_CASE)
        return expiryPattern.find(text)?.groupValues?.get(1)
    }

    // ── Standard functions ─────────────────────────────────────────────────────

    fun reset() {
        consecutiveDetections = 0
        consecutiveGoodQuality = 0
        isProcessing = false
        _validationProgress.value = 0f
        _state.value = ScanState.Searching
        showToast("Ready to scan again")
        Timber.d("Scan reset, ready for retry")
    }

    private fun showToast(message: String) {
        _toastMessage.value = message
        Timber.d("Toast: $message")
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        detector.close()
        ocrEngine.close()
        Timber.d("ViewModel cleared")
    }

    companion object {
        private const val CONSECUTIVE_DETECTIONS_REQUIRED = 3
        private const val CONSECUTIVE_QUALITY_REQUIRED    = 1

        // ── STRICTER: Higher confidence for valid documents ────────────────────
        // Background typically scores 40-60% UNKNOWN + low valid class scores
        // Real documents should have at least 15% confidence in their true class
        private const val MIN_VALID_CONFIDENCE = 0.15f   // 15% minimum for valid documents
    }

    private fun cropToCardAspectRatio(bitmap: Bitmap): Bitmap {
        val targetRatio = 85.6f / 54f

        val srcWidth  = bitmap.width.toFloat()
        val srcHeight = bitmap.height.toFloat()
        val srcRatio  = srcWidth / srcHeight

        return if (srcRatio > targetRatio) {
            val targetWidth = (srcHeight * targetRatio).toInt()
            val xOffset = ((srcWidth - targetWidth) / 2).toInt()
            Bitmap.createBitmap(bitmap, xOffset, 0, targetWidth, bitmap.height)
        } else {
            val targetHeight = (srcWidth / targetRatio).toInt()
            val yOffset = ((srcHeight - targetHeight) / 2).toInt()
            Bitmap.createBitmap(bitmap, 0, yOffset, bitmap.width, targetHeight)
        }
    }
}