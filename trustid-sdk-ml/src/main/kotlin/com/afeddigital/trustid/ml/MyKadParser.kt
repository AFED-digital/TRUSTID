package com.afeddigital.trustid.ml

import android.graphics.Rect
import com.afeddigital.trustid.core.SDKLogger
import com.afeddigital.trustid.core.sdkTag
import kotlin.math.abs

/**
 * Parser for extracting structured data from MyKad OCR text.
 * 
 * Supports both raw text parsing and professional Spatial Parsing using TextBlock coordinates.
 */
object MyKadParser {
    private val tag = sdkTag()

    data class ParsedMyKad(
        val icNumber: String? = null,
        val fullName: String? = null,
        val dateOfBirth: String? = null,
        val gender: String? = null,
        val address: String? = null,
        val religion: String? = null,
        val nationality: String? = null,
        val expiryDate: String? = null
    )

    /**
     * Advanced Spatial Parse: Uses layout information for higher accuracy.
     */
    fun parse(blocks: List<OCREngine.TextBlock>): ParsedMyKad {
        SDKLogger.d(tag, "📋 Spatial Parsing MyKad from ${blocks.size} blocks")
        
        // 1. Identify anchors and distinct patterns
        val icBlock = blocks.find { it.text.contains(Regex("""\d{6}[-\s]\d{2}[-\s]\d{4}""")) || it.text.contains(Regex("""\b\d{12}\b""")) }
        val icNumber = icBlock?.let { extractICNumber(it.text) }

        val namaAnchor = blocks.find { it.text.contains("NAMA", ignoreCase = true) }
        val alamatAnchor = blocks.find { it.text.contains("ALAMAT", ignoreCase = true) }

        // 2. Extract Name based on NAMA anchor proximity
        val fullName = if (namaAnchor != null) {
            extractNameSpatially(namaAnchor, blocks)
        } else {
            extractName(blocks.joinToString("\n") { it.text })
        }

        // 3. Extract Address based on ALAMAT anchor proximity
        val address = if (alamatAnchor != null) {
            extractAddressSpatially(alamatAnchor, blocks)
        } else {
            extractAddress(blocks.joinToString("\n") { it.text })
        }

        val rawText = blocks.joinToString("\n") { it.text }

        val result = ParsedMyKad(
            icNumber    = icNumber,
            fullName    = fullName,
            dateOfBirth = icNumber?.let { dobFromIC(it) } ?: extractDateOfBirth(rawText),
            gender      = icNumber?.let { genderFromIC(it) } ?: extractGender(rawText),
            address     = address,
            religion    = extractReligion(rawText),
            nationality = extractNationality(rawText),
            expiryDate  = extractExpiryDate(rawText)
        )

        logResult(result)
        return result
    }

    /**
     * Backward-compatible raw text parse.
     */
    fun parse(rawText: String): ParsedMyKad {
        SDKLogger.d(tag, "📋 Parsing MyKad from raw text")
        val icNumber = extractICNumber(rawText)

        val result = ParsedMyKad(
            icNumber    = icNumber,
            fullName    = extractName(rawText),
            dateOfBirth = icNumber?.let { dobFromIC(it) } ?: extractDateOfBirth(rawText),
            gender      = icNumber?.let { genderFromIC(it) } ?: extractGender(rawText),
            address     = extractAddress(rawText),
            religion    = extractReligion(rawText),
            nationality = extractNationality(rawText),
            expiryDate  = extractExpiryDate(rawText)
        )

        logResult(result)
        return result
    }

    private fun logResult(result: ParsedMyKad) {
        SDKLogger.d(tag, "Extraction complete: IC=${result.icNumber}, Name=${result.fullName}")
    }

    private fun extractNameSpatially(anchor: OCREngine.TextBlock, allBlocks: List<OCREngine.TextBlock>): String? {
        val anchorBox = anchor.boundingBox
        // Candidates are blocks to the right or immediately below
        val candidates = allBlocks.filter { block ->
            val box = block.boundingBox
            val isRight = box.left >= anchorBox.left && box.top >= anchorBox.top - 20 && box.bottom <= anchorBox.bottom + 50
            val isBelow = box.top > anchorBox.bottom && box.top < anchorBox.bottom + 100 && abs(box.left - anchorBox.left) < 100
            (isRight || isBelow) && block != anchor && !isSkippedLine(block.text) && !block.text.contains(Regex("""\d"""))
        }.sortedBy { it.boundingBox.top }

        return if (candidates.isNotEmpty()) {
            candidates.joinToString(" ") { it.text }.trim().takeIf { it.length > 2 }
        } else null
    }

    private fun extractAddressSpatially(anchor: OCREngine.TextBlock, allBlocks: List<OCREngine.TextBlock>): String? {
        val anchorBox = anchor.boundingBox
        // Candidates are blocks below the anchor within a reasonable width
        val addressBlocks = allBlocks.filter { block ->
            val box = block.boundingBox
            val isBelow = box.top > anchorBox.bottom && box.top < anchorBox.bottom + 400
            val isHorizontallyAligned = box.left >= anchorBox.left - 50 && box.left < anchorBox.right + 500
            isBelow && isHorizontallyAligned && !isSkippedLine(block.text) && !STOP_KEYWORDS.any { block.text.contains(it, ignoreCase = true) }
        }.sortedBy { it.boundingBox.top }

        return if (addressBlocks.isNotEmpty()) {
            addressBlocks.joinToString(", ") { it.text }.trim()
        } else null
    }

    private fun dobFromIC(ic: String): String? {
        val digits = ic.replace("-", "")
        if (digits.length < 6) return null
        return try {
            val yy = digits.substring(0, 2).toInt()
            val mm = digits.substring(2, 4).toInt()
            val dd = digits.substring(4, 6).toInt()
            if (mm !in 1..12 || dd !in 1..31) return null
            val currentYY = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) % 100
            val year = if (yy <= currentYY) 2000 + yy else 1900 + yy
            "%02d/%02d/%04d".format(dd, mm, year)
        } catch (e: Exception) { null }
    }

    private fun genderFromIC(ic: String): String? {
        val lastDigit = ic.replace("-", "").lastOrNull()?.digitToIntOrNull() ?: return null
        return if (lastDigit % 2 == 1) "MALE" else "FEMALE"
    }

    private fun extractICNumber(text: String): String? {
        val pattern = Regex("""\d{6}[-\s]?\d{2}[-\s]?\d{4}""")
        val match = pattern.find(text) ?: return null
        val digits = match.value.replace(Regex("""[^0-9]"""), "")
        return if (digits.length == 12) {
            "${digits.substring(0,6)}-${digits.substring(6,8)}-${digits.substring(8,12)}"
        } else null
    }

    private val SKIP_KEYWORDS = setOf(
        "MALAYSIA", "MYKAD", "WARGANEGARA", "KAD PENGENALAN", "KADPENGENALAN",
        "PEMASTAUTIN TETAP", "PEMASTAUTIN", "SEMENTARA", "BUKAN WARGANEGARA",
        "IDENTITY CARD", "LELAKI", "PEREMPUAN", "ISLAM", "KRISTIAN"
    )

    private fun isSkippedLine(line: String): Boolean {
        return SKIP_KEYWORDS.any { line.contains(it, ignoreCase = true) } || 
               line.contains("CARD", ignoreCase = true) || 
               line.contains("PENGENALAN", ignoreCase = true)
    }

    private fun extractName(text: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val namaIdx = lines.indexOfFirst { it.contains("NAMA", ignoreCase = true) }
        
        if (namaIdx != -1 && namaIdx + 1 < lines.size) {
            val candidate = lines[namaIdx + 1]
            if (!isSkippedLine(candidate) && !candidate.contains(Regex("""\d"""))) return candidate
        }

        // Fallback: look for all-caps line of reasonable length
        return lines.find { it.length in 5..50 && it.matches(Regex("""[A-Z\s'.]+""")) && !isSkippedLine(it) }
    }

    private fun extractDateOfBirth(text: String): String? {
        val pattern = Regex("""\d{2}/\d{2}/\d{4}""")
        return pattern.find(text)?.value
    }

    private fun extractExpiryDate(text: String): String? {
        if (!text.contains("TARIKH LUPUT", ignoreCase = true)) return null
        return Regex("""\d{2}\s[A-Z]{3}\s\d{4}""").find(text)?.value
    }

    private fun extractGender(text: String): String? {
        return when {
            text.contains("LELAKI", ignoreCase = true) -> "MALE"
            text.contains("PEREMPUAN", ignoreCase = true) -> "FEMALE"
            else -> null
        }
    }

    private val STOP_KEYWORDS = setOf(
        "WARGANEGARA", "MALAYSIA", "ISLAM", "KRISTIAN", "LELAKI", "PEREMPUAN"
    )

    private fun extractAddress(text: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val addrIdx = lines.indexOfFirst { it.contains("ALAMAT", ignoreCase = true) }
        val start = if (addrIdx != -1) addrIdx + 1 else 0
        
        val addressLines = mutableListOf<String>()
        for (i in start until lines.size) {
            val line = lines[i]
            if (STOP_KEYWORDS.any { line.contains(it, ignoreCase = true) }) break
            addressLines.add(line)
            if (line.contains(Regex("""\b\d{5}\b"""))) break // Postcode
        }
        return addressLines.joinToString(", ").takeIf { it.isNotEmpty() }
    }

    private fun extractReligion(text: String): String? {
        val religions = listOf("ISLAM", "KRISTIAN", "BUDDHA", "HINDU")
        return religions.find { text.contains(it, ignoreCase = true) }
    }

    private fun extractNationality(text: String): String? {
        return if (text.contains("WARGANEGARA", ignoreCase = true)) "WARGANEGARA" else null
    }
}
