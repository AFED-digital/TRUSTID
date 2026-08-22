package com.afeddigital.trustid.sample

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afeddigital.trustid.core.Document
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
import com.afeddigital.trustid.ml.PassportMRZParser
import com.afeddigital.trustid.ml.QualityChecker
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

class ScanViewModel(
    private val detector: DocumentDetector,
    private val qualityChecker: QualityChecker,
    private val ocrEngine: OCREngine,
    private val context: Context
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

    // Atome-style Scan Properties
    enum class ScanSide { FRONT, BACK }
    private val _activeScanSide = MutableStateFlow(ScanSide.FRONT)
    val activeScanSide: StateFlow<ScanSide> = _activeScanSide.asStateFlow()

    private val _frontImage = MutableStateFlow<Bitmap?>(null)
    val frontImage: StateFlow<Bitmap?> = _frontImage.asStateFlow()

    private val _backImage = MutableStateFlow<Bitmap?>(null)
    val backImage: StateFlow<Bitmap?> = _backImage.asStateFlow()

    private val _selectedDocType = MutableStateFlow(DocumentType.MYKAD)
    val selectedDocType: StateFlow<DocumentType> = _selectedDocType.asStateFlow()

    private var parsedDocument: Document? = null

    private var consecutiveDetections = 0
    private var consecutiveGoodQuality = 0
    private var consecutiveQualityFailures = 0
    private val isProcessing = AtomicBoolean(false)
    private var lastDetectedType: DocumentType? = null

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

    fun selectDocType(docType: DocumentType) {
        _selectedDocType.value = docType
        reset()
    }

    fun isDoubleSided(type: DocumentType): Boolean {
        return type != DocumentType.PASSPORT && type != DocumentType.IMM13
    }

    fun setScanSide(side: ScanSide) {
        _activeScanSide.value = side
        if (side == ScanSide.FRONT) {
            _frontImage.value = null
            _backImage.value = null
            parsedDocument = null
        } else {
            _backImage.value = null
        }
        consecutiveDetections = 0
        consecutiveGoodQuality = 0
        consecutiveQualityFailures = 0
        lastDetectedType = null
        _validationProgress.value = 0f
        _state.value = ScanState.Searching
    }

    fun processFrame(bitmap: Bitmap) {
        if (!isProcessing.compareAndSet(false, true)) {
            return
        }
        if (_state.value is ScanState.Capturing || _state.value is ScanState.Captured) {
            isProcessing.set(false)
            return
        }

        viewModelScope.launch {
            try {
                val croppedBitmap = cropToCardAspectRatio(bitmap)
                _debugBitmap.value = croppedBitmap

                val isBackScan = _activeScanSide.value == ScanSide.BACK

                when (val result = detector.detect(croppedBitmap)) {
                    is ScanResult.DocumentDetected -> {

                        // ── KEY FIX: Only process valid document types (except if scanning back, where we are more lenient) ──
                        if (!isBackScan && result.documentType == DocumentType.UNKNOWN) {
                            // Reset everything for UNKNOWN - no progress, no counting
                            consecutiveDetections = 0
                            consecutiveGoodQuality = 0
                            _validationProgress.value = 0f
                            _state.value = ScanState.Searching
                            return@launch
                        }

                        // ── STRICTER: Higher confidence needed for valid documents ─
                        if (!isBackScan && result.confidence < MIN_VALID_CONFIDENCE) {
                            // Still UNKNOWN territory - reset progress
                            consecutiveDetections = 0
                            consecutiveGoodQuality = 0
                            _validationProgress.value = 0f
                            _state.value = ScanState.Searching
                            Timber.d("Valid document but confidence too low: ${result.confidence} for ${result.documentType}")
                            return@launch
                        }

                        // ── VALID DOCUMENT DETECTED ─────────────────────────────
                        // Reset streak if the detected type changes between frames (only on FRONT scan)
                        if (!isBackScan && lastDetectedType != null && lastDetectedType != result.documentType) {
                            Timber.d("Document type changed ${lastDetectedType} → ${result.documentType}, resetting streak")
                            consecutiveDetections = 0
                            consecutiveGoodQuality = 0
                            _validationProgress.value = 0f
                        }
                        if (!isBackScan) {
                            lastDetectedType = result.documentType
                        }
                        consecutiveDetections++
                        consecutiveGoodQuality = 0

                        val qualityProblem = qualityChecker.checkQuality(croppedBitmap)
                        if (qualityProblem != null) {
                            consecutiveQualityFailures++
                            // Only show warning after multiple consecutive failures (debounce)
                            if (consecutiveQualityFailures >= CONSECUTIVE_QUALITY_FAILURES_BEFORE_WARNING) {
                                _state.value = ScanState.QualityWarning(qualityProblem)
                                showToast("${qualityProblem.userMessage}")
                            }
                            // Don't reset consecutiveDetections — card is still there,
                            // just the image quality is temporarily bad
                        } else {
                            consecutiveQualityFailures = 0
                            consecutiveGoodQuality++

                            // ── VALIDATION PROGRESS: Only for good quality valid docs ─
                            val progress = (consecutiveDetections.toFloat() / CONSECUTIVE_DETECTIONS_REQUIRED.toFloat()).coerceIn(0f, 1f)
                            _validationProgress.value = progress

                            if (consecutiveDetections == 1) {
                                if (isBackScan) showToast("Back of card detected!")
                                else showToast("${result.documentType.name} detected!")
                            } else if (consecutiveDetections == 2) {
                                showToast("Hold steady...")
                            }

                            _state.value = ScanState.Detected(
                                documentType = if (isBackScan) (parsedDocument?.type ?: _selectedDocType.value) else result.documentType,
                                confidence = result.confidence
                            )

                            if (consecutiveDetections >= CONSECUTIVE_DETECTIONS_REQUIRED &&
                                consecutiveGoodQuality >= CONSECUTIVE_QUALITY_REQUIRED) {
                                _validationProgress.value = 1f
                                // Reset immediately so no subsequent frame can re-trigger capture
                                // before ScanState.Capturing propagates back to processFrame().
                                consecutiveDetections = 0
                                consecutiveGoodQuality = 0
                                consecutiveQualityFailures = 0
                                lastDetectedType = null
                                showToast("Capturing...")
                                capture(croppedBitmap, if (isBackScan) (parsedDocument?.type ?: _selectedDocType.value) else result.documentType, result.confidence)
                            }
                        }
                    }

                    is ScanResult.NoDocument -> {
                        if (_state.value !is ScanState.QualityWarning) {
                            _state.value = ScanState.Searching
                        }
                        // Hard reset on NoDocument — UNKNOWN dominated this frame, no card visible
                        consecutiveDetections = 0
                        consecutiveGoodQuality = 0
                        lastDetectedType = null
                        _validationProgress.value = 0f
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
                isProcessing.set(false)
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

        val isBackScan = _activeScanSide.value == ScanSide.BACK

        _state.value = ScanState.Capturing
        showToast("Processing document...")

        viewModelScope.launch {
            try {
                Timber.d("Capturing document: $documentType (confidence: $confidence), isBackScan=$isBackScan")
                kotlinx.coroutines.delay(50) // Reduced delay for speed

                if (isBackScan) {
                    _state.value = ScanState.Processing
                    val cardBitmap = applyWatermark(cropToOverlayRegion(bitmap))
                    _backImage.value = cardBitmap

                    val finalDoc = when (val doc = parsedDocument) {
                        is MyKad -> doc.copy(frontImage = _frontImage.value, backImage = cardBitmap)
                        is MyKAS -> doc.copy(frontImage = _frontImage.value, backImage = cardBitmap)
                        is MyPR -> doc.copy(frontImage = _frontImage.value, backImage = cardBitmap)
                        is MyTentera -> doc.copy(frontImage = _frontImage.value, backImage = cardBitmap)
                        is Passport -> doc.copy(frontImage = _frontImage.value, backImage = cardBitmap)
                        is IMM13 -> doc.copy(frontImage = _frontImage.value, backImage = cardBitmap)
                        else -> UnknownDocument(frontImage = _frontImage.value, backImage = cardBitmap)
                    }

                    Timber.d("Double-sided scan complete! Front and back captured.")
                    showToast("Back captured successfully!")
                    _state.value = ScanState.Captured(finalDoc)

                } else {
                    // FRONT SCAN STATE
                    _state.value = ScanState.Processing
                    showToast("Extracting text...")

                    // ── PHASE 2: OCR TEXT EXTRACTION ───────────────────────────────
                    val extractedText = ocrEngine.extractText(bitmap)
                    Timber.d("OCR extracted ${extractedText.length} characters")

                    // ── OCR GATE: Reject capture if no text was extracted ─────────
                    if (extractedText.isBlank()) {
                        Timber.w("OCR gate: 0 characters extracted — no real document, resetting scan")
                        showToast("No document detected — please hold card steady")
                        reset()
                        return@launch
                    }

                    // ── Post-OCR reclassification: correct ML misclassification ───
                    val effectiveDocumentType = reclassifyByOCRText(documentType, extractedText)
                    if (effectiveDocumentType != documentType) {
                        Timber.d("OCR reclassified $documentType → $effectiveDocumentType based on text content")
                        showToast("Detected ${effectiveDocumentType.name}")
                    }

                    // ── Unsupported document gate ─────────────────────────────────
                    if (effectiveDocumentType == DocumentType.UNKNOWN) {
                        Timber.w("Unsupported document — not a recognised Malaysian ID")
                        _state.value = ScanState.UnsupportedDocument
                        return@launch
                    }

                    // ── Prepare bitmaps ────────────────
                    val faceMatchBitmap = cropToOverlayRegion(bitmap)
                    val cardBitmap = applyWatermark(cropToCardByText(bitmap, extractedText))

                    // ── Build correct Document subclass with OCR data ──────────────
                    val document = when (effectiveDocumentType) {
                        DocumentType.MYKAD -> {
                            Timber.d("📋 Parsing MyKad fields...")
                            showToast("📋 Reading MyKad...")

                            val parsed = MyKadParser.parse(extractedText)
                            val ocrConf = calculateOCRConfidence(parsed)

                            MyKad(
                                type = DocumentType.MYKAD,
                                frontImage = cardBitmap,
                                faceImage = faceMatchBitmap,
                                icNumber = parsed.icNumber,
                                fullName = parsed.fullName,
                                dateOfBirth = parsed.dateOfBirth,
                                gender = parsed.gender?.let { Gender.fromString(it) },
                                address = parsed.address,
                                religion = null,
                                nationality = "WARGANEGARA",
                                ocrConfidence = ocrConf,
                                confidence = 0.99f,
                                scanTimestamp = System.currentTimeMillis()
                            )
                        }
                        DocumentType.MYKAS -> {
                            val parsedFields = parseMYKASText(extractedText)
                            MyKAS(
                                frontImage = cardBitmap,
                                faceImage = faceMatchBitmap,
                                confidence = confidence,
                                icNumber = parsedFields["icNumber"],
                                fullName = parsedFields["fullName"],
                                dateOfBirth = parsedFields["dateOfBirth"],
                                expiryDate = parsedFields["expiryDate"],
                                ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                            )
                        }
                        DocumentType.MYPR -> {
                            val parsedFields = parseMyPRText(extractedText)
                            MyPR(
                                frontImage = cardBitmap,
                                faceImage = faceMatchBitmap,
                                confidence = confidence,
                                prNumber = parsedFields["prNumber"],
                                fullName = parsedFields["fullName"],
                                dateOfBirth = parsedFields["dateOfBirth"],
                                nationality = parsedFields["nationality"],
                                ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                            )
                        }
                        DocumentType.MYTENTERA -> {
                            val parsedFields = parseMyTenteraText(extractedText)
                            MyTentera(
                                frontImage = cardBitmap,
                                faceImage = faceMatchBitmap,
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
                                frontImage = cardBitmap,
                                faceImage = faceMatchBitmap,
                                confidence = confidence,
                                passportNumber = parsedFields["passportNumber"],
                                fullName = parsedFields["fullName"],
                                surname = parsedFields["surname"],
                                givenNames = parsedFields["givenNames"],
                                dateOfBirth = parsedFields["dateOfBirth"],
                                gender = parsedFields["gender"]?.let { Gender.fromString(it) },
                                nationality = parsedFields["nationality"],
                                expiryDate = parsedFields["expiryDate"],
                                placeOfBirth = parsedFields["placeOfBirth"],
                                dateOfIssue = parsedFields["dateOfIssue"],
                                mrzLine1 = parsedFields["mrzLine1"],
                                mrzLine2 = parsedFields["mrzLine2"],
                                mrzValid = parsedFields["mrzValid"]?.toBoolean() ?: false,
                                ocrConfidence = if (extractedText.isNotBlank()) 0.8f else 0f
                            )
                        }
                        DocumentType.IMM13 -> {
                            val parsedFields = parseIMM13Text(extractedText)
                            IMM13(
                                frontImage = cardBitmap,
                                faceImage = faceMatchBitmap,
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

                    if (isDoubleSided(effectiveDocumentType)) {
                        parsedDocument = document
                        _frontImage.value = cardBitmap
                        
                        // Reset streaks to scan the back
                        consecutiveDetections = 0
                        consecutiveGoodQuality = 0
                        lastDetectedType = null
                        _validationProgress.value = 0f
                        _activeScanSide.value = ScanSide.BACK
                        _state.value = ScanState.Searching
                        showToast("Front captured! Flip card to scan back.")
                        Timber.d("Front side captured. Swapping scanSide to BACK.")
                    } else {
                        // Single sided capture complete
                        _frontImage.value = cardBitmap
                        Timber.d("Single-sided Document captured with OCR: ${document.type}")
                        showToast("Extraction complete!")
                        _state.value = ScanState.Captured(document)
                    }
                }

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

        // MyKAS has the same layout as MyKad: IC number → name → address
        // Reuse the MyKadParser which handles this layout correctly.
        val parsed = com.afeddigital.trustid.ml.MyKadParser.parse(text)
        fields["icNumber"]  = parsed.icNumber
        fields["fullName"]  = parsed.fullName
        fields["dateOfBirth"] = parsed.dateOfBirth

        // Expiry date: "Tarikh Luput: 18 Apr 2015" or "Luput DD/MM/YYYY"
        val expiryPatterns = listOf(
            Regex("""(?:Tarikh\s+Luput|Luput)[:\s]+(\d{1,2}\s+\w+\s+\d{4})""", RegexOption.IGNORE_CASE),
            Regex("""(?:Tarikh\s+Luput|Luput)[:\s]+(\d{1,2}[/-]\d{1,2}[/-]\d{4})""", RegexOption.IGNORE_CASE),
            // Fallback: any date after "Luput" keyword
            Regex("""Luput\D{0,5}(\d{1,2}\s+[A-Za-z]{3}\s+\d{4})""", RegexOption.IGNORE_CASE)
        )
        for (pattern in expiryPatterns) {
            val match = pattern.find(text)
            if (match != null) {
                fields["expiryDate"] = match.groupValues[1].trim()
                Timber.d("Found MyKAS expiry: ${fields["expiryDate"]}")
                break
            }
        }
        // Fallback: use generic expiry extraction
        if (fields["expiryDate"] == null) {
            fields["expiryDate"] = extractExpiryDateFromText(text)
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
        // Use the fully-implemented PassportMRZParser which handles MRZ format,
        // checksum validation, name parsing, and date conversion.
        val parsed = PassportMRZParser.parse(text)
        return mapOf(
            "passportNumber" to parsed.passportNumber,
            "fullName"       to parsed.fullName,
            "surname"        to parsed.surname,
            "givenNames"     to parsed.givenNames,
            "dateOfBirth"    to parsed.dateOfBirth,
            "gender"         to parsed.gender,
            "nationality"    to parsed.nationality,
            "expiryDate"     to parsed.expiryDate,
            "placeOfBirth"   to parsed.placeOfBirth,
            "dateOfIssue"    to parsed.dateOfIssue,
            "mrzLine1"       to parsed.mrzLine1,
            "mrzLine2"       to parsed.mrzLine2,
            "mrzValid"       to parsed.isValid.toString()
        )
    }

    private fun parseIMM13Text(text: String): Map<String, String?> {
        Timber.d("Parsing IMM13 text")
        val fields = mutableMapOf<String, String?>()
        val upper = text.uppercase()

        // Passport number: top-right area on the sticker (e.g. "PD7881336" or "A12345678")
        val passportPattern = Regex("""(?:Passport\s*No\.?[:\s]*)?([A-Z]{1,2}\d{6,8})""", RegexOption.IGNORE_CASE)
        passportPattern.find(text)?.let { fields["immigrationNumber"] = it.groupValues[1] }

        // Name: printed in large text at the bottom of the sticker, before the MRZ strip
        // Typically all-caps, may include "@" (used in Malaysian names as alias separator)
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // Find the MRZ line (long alphanumeric string ≥ 30 chars with digits)
        val mrzLineIdx = lines.indexOfFirst { line ->
            line.length >= 30 && line.count { it.isLetterOrDigit() } > 25
        }
        // Name is the last all-caps line BEFORE the MRZ strip
        val searchRange = if (mrzLineIdx > 0) lines.subList(0, mrzLineIdx) else lines
        for (line in searchRange.reversed()) {
            if (line.matches(Regex("""[A-Z][A-Z\s'@/.-]{3,59}""")) &&
                !line.contains(Regex("""\d""")) &&
                !line.contains("MALAYSIA") && !line.contains("IMMIGRATION") &&
                !line.contains("VISIT") && !line.contains("PASS")) {
                fields["fullName"] = line
                Timber.d("IMM13 name: $line")
                break
            }
        }

        // Dates: "Date of Issue" / "Tarikh" / "Expiry" on the sticker
        val datePattern = Regex("""(\d{2}[/-]\d{2}[/-]\d{4}|\d{1,2}\s+\w{3}\s+\d{4})""")
        val allDates = datePattern.findAll(text).map { it.value }.toList()
        // First date = issue date, last date = expiry date (typical sticker layout)
        if (allDates.size >= 2) {
            fields["expiryDate"] = allDates.last()
        } else if (allDates.size == 1) {
            fields["expiryDate"] = allDates.first()
        }

        // Nationality from MRZ strip (e.g. "A33680895SI810210..." — chars 9-11 = country code)
        // Or from text like "Indonesia", "Philippines" etc.
        val nationalityPattern = Regex("""(?:Nationality|Kebangsaan)[:\s]+([A-Z]+)""", RegexOption.IGNORE_CASE)
        nationalityPattern.find(text)?.let { fields["nationality"] = it.groupValues[1] }

        // DOB: often embedded in the MRZ strip (chars 13-18 = YYMMDD)
        if (mrzLineIdx != -1) {
            val mrzLine = lines[mrzLineIdx].filter { it.isLetterOrDigit() }
            if (mrzLine.length >= 19) {
                val dobStr = mrzLine.substring(13, 19) // YYMMDD
                val yy = dobStr.substring(0, 2).toIntOrNull()
                val mm = dobStr.substring(2, 4).toIntOrNull()
                val dd = dobStr.substring(4, 6).toIntOrNull()
                if (yy != null && mm != null && dd != null && mm in 1..12 && dd in 1..31) {
                    val currentYY = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) % 100
                    val year = if (yy <= currentYY) 2000 + yy else 1900 + yy
                    fields["dateOfBirth"] = "%02d/%02d/%04d".format(dd, mm, year)
                    Timber.d("IMM13 DOB from MRZ: ${fields["dateOfBirth"]}")
                }
            }
        }
        if (fields["dateOfBirth"] == null) {
            fields["dateOfBirth"] = extractDateFromText(text)
        }

        return fields
    }

    /**
     * Corrects ML model misclassification using unambiguous OCR text markers.
     * The TFLite model produces very close scores for non-UNKNOWN classes, so
     * the top class can be wrong. OCR text is definitive — use it to override.
     *
     * ORDER MATTERS: Check more-specific markers before less-specific ones.
     * e.g. MyKAS has "KAD PENGENALAN SEMENTARA" — must check MYKAS before MYKAD,
     * otherwise "KAD PENGENALAN" match would incorrectly override it.
     */
    private fun reclassifyByOCRText(mlType: DocumentType, text: String): DocumentType {
        val upper = text.uppercase()

        // MyKAS: "KAD PENGENALAN SEMENTARA" or "MYKAS" logo text
        // MUST check before MYKAD — MyKAS also contains "KAD PENGENALAN"
        if (upper.contains("SEMENTARA") || upper.contains("MYKAS") ||
            upper.contains("BUKAN WARGANEGARA")) {
            Timber.d("OCR reclassify → MYKAS (sementara/mykas/bukan warganegara)")
            return DocumentType.MYKAS
        }

        // IMM13: Malaysia Immigration Visit Pass sticker
        if (upper.contains("MALAYSIA IMMIGRATION") || upper.contains("VISIT PASS") ||
            upper.contains("IMMIGRATION REGULATIONS")) {
            Timber.d("OCR reclassify → IMM13 (immigration markers)")
            return DocumentType.IMM13
        }

        // MyKad: "KAD PENGENALAN" header or Malaysian IC number format (YYMMDD-SS-NNNN)
        val hasKadPengenalan = upper.contains("KAD PENGENALAN")
        val hasMyKadIC = Regex("""\d{6}[-\s]\d{2}[-\s]\d{4}""").containsMatchIn(text)
        if (hasKadPengenalan || hasMyKadIC) {
            Timber.d("OCR reclassify → MYKAD (kad_pengenalan=$hasKadPengenalan, ic=$hasMyKadIC)")
            return DocumentType.MYKAD
        }

        // Passport: MRZ line starts with P< (ICAO TD3)
        if (upper.contains("P<MYS") || Regex("""^P<[A-Z]{3}""", RegexOption.MULTILINE).containsMatchIn(upper)) {
            Timber.d("OCR reclassify → PASSPORT (MRZ detected)")
            return DocumentType.PASSPORT
        }

        return mlType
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

    private fun extractGenderFromText(text: String): String? = when {
        text.contains("LELAKI", ignoreCase = true) ||
        text.contains("MALE", ignoreCase = true)      -> "MALE"
        text.contains("PEREMPUAN", ignoreCase = true) ||
        text.contains("FEMALE", ignoreCase = true)    -> "FEMALE"
        else                                          -> null
    }

    private fun extractNationalityFromText(text: String): String? = when {
        text.contains("WARGANEGARA", ignoreCase = true) -> "WARGANEGARA"
        text.contains("MALAYSIA", ignoreCase = true)    -> "MALAYSIA"
        else                                            -> null
    }

    private fun extractExpiryDateFromText(text: String): String? {
        val expiryPattern = Regex("""(?:EXPIRE|TAMAT|EXPIRED)[:\s]*(\d{1,2}[/-]\d{1,2}[/-]\d{4})""", RegexOption.IGNORE_CASE)
        return expiryPattern.find(text)?.groupValues?.get(1)
    }

    // ── Standard functions ─────────────────────────────────────────────────────

    fun reset() {
        _activeScanSide.value = ScanSide.FRONT
        _frontImage.value = null
        _backImage.value = null
        parsedDocument = null
        consecutiveDetections = 0
        consecutiveGoodQuality = 0
        consecutiveQualityFailures = 0
        isProcessing.set(false)
        lastDetectedType = null
        _validationProgress.value = 0f
        _state.value = ScanState.Searching
        showToast("Ready to scan again")
        Timber.d("Scan reset, ready for retry")
    }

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

        // Only show quality warning after this many consecutive bad frames (prevents flicker)
        private const val CONSECUTIVE_QUALITY_FAILURES_BEFORE_WARNING = 3

        // Minimum confidence for a non-UNKNOWN class — must clear DocumentDetector's
        // NON_UNKNOWN_THRESHOLD (0.10f) AND this check to count as a valid detection.
        private const val MIN_VALID_CONFIDENCE = 0.10f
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

    /**
     * Crop the bitmap to just the card area using OCR text bounding boxes.
     * Runs a second OCR pass to get block bounding boxes, unions them, adds 8% padding
     * on all sides to ensure no text is clipped, then clamps to bitmap bounds.
     * Falls back to the fixed overlay crop if OCR finds no text regions.
     */
    private suspend fun cropToCardByText(bitmap: Bitmap, extractedText: String): Bitmap {
        // Only bother if we already know there's text in this image
        if (extractedText.isBlank()) return cropToOverlayRegion(bitmap)

        val box = ocrEngine.extractTextBoundingBox(bitmap)
        if (box == null || box.isEmpty) {
            Timber.w("No OCR bounding box — falling back to overlay crop")
            return cropToOverlayRegion(bitmap)
        }

        val w = bitmap.width
        val h = bitmap.height

        // Add 8% padding around the text region so we don't clip the card edges
        val padX = (box.width()  * 0.08f).toInt()
        val padY = (box.height() * 0.08f).toInt()

        val left   = (box.left   - padX).coerceAtLeast(0)
        val top    = (box.top    - padY).coerceAtLeast(0)
        val right  = (box.right  + padX).coerceAtMost(w)
        val bottom = (box.bottom + padY).coerceAtMost(h)

        val cropW = right  - left
        val cropH = bottom - top
        if (cropW <= 0 || cropH <= 0) return cropToOverlayRegion(bitmap)

        Timber.d("📐 Card crop via OCR bounds: left=$left top=$top ${cropW}x${cropH}")
        return Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
    }

    /**
     * Stamps the AFED Digital logo as a semi-transparent watermark in the
     * bottom-right corner of the captured card image.
     * Logo is scaled to 30% of card width; alpha = 180/255 (~70% opacity).
     */
    private fun applyWatermark(cardBitmap: Bitmap): Bitmap {
        val logo = try {
            val resId = context.resources.getIdentifier("afed_digital_logo", "drawable", context.packageName)
            if (resId == 0) return cardBitmap
            BitmapFactory.decodeResource(context.resources, resId) ?: return cardBitmap
        } catch (e: Exception) {
            Timber.w("Watermark load failed: ${e.message}")
            return cardBitmap
        }

        val output = cardBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)

        // Scale logo to 30% of card width, maintaining aspect ratio
        val targetW = (output.width * 0.30f).toInt()
        val scale   = targetW.toFloat() / logo.width
        val targetH = (logo.height * scale).toInt()
        val scaledLogo = Bitmap.createScaledBitmap(logo, targetW, targetH, true)

        // Position: bottom-right with 12px margin
        val margin = 12f
        val x = output.width  - scaledLogo.width  - margin
        val y = output.height - scaledLogo.height - margin

        val paint = Paint().apply { alpha = 180 }
        canvas.drawBitmap(scaledLogo, x, y, paint)

        logo.recycle()
        scaledLogo.recycle()

        Timber.d("Watermark applied to card image")
        return output
    }

    /**
     * Fixed fallback crop — 90% width / 1.54 aspect ratio, horizontally centered.
     * Matches the DocumentDetector preprocessing and the scan overlay frame.
     */
    private fun cropToOverlayRegion(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val cropWidth  = (w * 0.9f).toInt()
        val cropHeight = (cropWidth / 1.54f).toInt().coerceAtMost(h)
        val xOffset    = (w - cropWidth) / 2
        val yOffset    = ((h - cropHeight) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(bitmap, xOffset, yOffset, cropWidth, cropHeight)
    }
}