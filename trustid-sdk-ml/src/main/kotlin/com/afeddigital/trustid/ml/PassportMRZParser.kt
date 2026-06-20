package com.afeddigital.trustid.ml

import timber.log.Timber

/**
 * Parser for extracting structured data from Passport MRZ (Machine Readable Zone)
 *
 * Extracts: Passport Number, Full Name, DOB, Gender, Expiry Date, Nationality
 */
object PassportMRZParser {

    data class ParsedPassport(
        val passportNumber: String? = null,
        val surname: String? = null,
        val givenNames: String? = null,
        val fullName: String? = null,
        val nationality: String? = null,
        val dateOfBirth: String? = null,
        val gender: String? = null,
        val expiryDate: String? = null,
        // VIZ-only fields (not in MRZ)
        val placeOfBirth: String? = null,
        val dateOfIssue: String? = null,
        val mrzLine1: String? = null,
        val mrzLine2: String? = null,
        val isValid: Boolean = false
    )

    /**
     * Parse passport MRZ from OCR text
     *
     * MRZ Format (2 lines, 44 characters each):
     * Line 1: P<COUNTRY<<SURNAME<<GIVENNAMES<<<<<<<<<<<<
     * Line 2: PASSPORTNUMCOUNTRYDOBGENDEREXPIRYCHECKSUM
     *
     * @param rawText Raw OCR output from ML Kit
     * @return Parsed passport data
     */
    fun parse(rawText: String): ParsedPassport {
        Timber.d("🛂 Parsing Passport from OCR text")
        Timber.d("📄 Input text length: ${rawText.length} chars")

        // Always attempt VIZ extraction — works regardless of MRZ quality
        val vizResult = parseVIZ(rawText)

        // Find MRZ lines (last 2 long lines, each ~44 characters)
        val longLines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { it.length >= 40 }

        if (longLines.size < 2) {
            Timber.w("Not enough MRZ lines found — returning VIZ-only result")
            return vizResult
        }

        val mrzLine1 = longLines[longLines.size - 2].take(44).padEnd(44, '<')
        val mrzLine2 = longLines[longLines.size - 1].take(44).padEnd(44, '<')

        Timber.d("📝 MRZ Line 1: $mrzLine1")
        Timber.d("📝 MRZ Line 2: $mrzLine2")

        if (!isValidMRZFormat(mrzLine1, mrzLine2)) {
            Timber.w("Invalid MRZ format — returning VIZ-only result")
            return vizResult.copy(mrzLine1 = mrzLine1, mrzLine2 = mrzLine2, isValid = false)
        }

        return try {
            val (surname, givenNames) = parseNames(mrzLine1)
            val mrzFullName = if (givenNames.isNotEmpty()) "$givenNames $surname" else surname

            val passportNumber = mrzLine2.substring(0, 9).replace('<', ' ').trim()
            val nationality    = mrzLine2.substring(10, 13)
            val dateOfBirth    = parseMRZDate(mrzLine2.substring(13, 19))
            val gender         = parseGender(mrzLine2.substring(20, 21))
            val expiryDate     = parseMRZDate(mrzLine2.substring(21, 27))
            val isValid        = validateChecksums(mrzLine2)

            // Merge: MRZ fields take priority; VIZ fills in any gaps
            val merged = ParsedPassport(
                passportNumber = passportNumber.ifBlank { vizResult.passportNumber },
                surname        = surname.ifBlank { vizResult.surname },
                givenNames     = givenNames.ifBlank { vizResult.givenNames },
                fullName       = mrzFullName.ifBlank { vizResult.fullName },
                nationality    = nationality.ifBlank { vizResult.nationality },
                dateOfBirth    = dateOfBirth.ifBlank { vizResult.dateOfBirth },
                gender         = gender.takeIf { it != "UNKNOWN" } ?: vizResult.gender,
                expiryDate     = expiryDate.ifBlank { vizResult.expiryDate },
                placeOfBirth   = vizResult.placeOfBirth,
                dateOfIssue    = vizResult.dateOfIssue,
                mrzLine1       = mrzLine1,
                mrzLine2       = mrzLine2,
                isValid        = isValid
            )

            Timber.d("Extraction complete (MRZ+VIZ merge):")
            Timber.d("  Passport#: ${merged.passportNumber}")
            Timber.d("  Name: ${merged.fullName}")
            Timber.d("  Nationality: ${merged.nationality}")
            Timber.d("  DOB: ${merged.dateOfBirth}")
            Timber.d("  Gender: ${merged.gender}")
            Timber.d("  Expiry: ${merged.expiryDate}")
            Timber.d("  PlaceOfBirth: ${merged.placeOfBirth}")
            Timber.d("  Issued: ${merged.dateOfIssue}")
            Timber.d("  MRZ valid: ${merged.isValid}")

            merged

        } catch (e: Exception) {
            Timber.e(e, "MRZ parsing failed — falling back to VIZ result")
            vizResult.copy(mrzLine1 = mrzLine1, mrzLine2 = mrzLine2, isValid = false)
        }
    }

    /**
     * Parse the VIZ (Visual Inspection Zone) — the human-readable printed fields
     * above the MRZ. Useful when MRZ lines are unreadable or partially occluded.
     *
     * Malaysian passport VIZ field order (ICAO 9303 layout):
     *   PASSPORT NO / SURNAME / GIVEN NAMES / NATIONALITY /
     *   DOB / PLACE OF BIRTH / DATE OF ISSUE / DATE OF EXPIRY / GENDER
     */
    private fun parseVIZ(text: String): ParsedPassport {
        Timber.d("👁 Parsing VIZ fields")
        val upper = text.uppercase()

        // Passport number: Malaysian format A12345678 (letter + 8 digits)
        val passportNumber = Regex("""[A-Z]\d{8}""").find(text)?.value

        // Names — look for labels first, then fall back to uppercase name blocks
        val surname = extractAfterLabel(text, listOf("SURNAME", "NOM DE FAMILLE", "NAMA KELUARGA"))
        val givenNames = extractAfterLabel(text, listOf("GIVEN NAME", "PRENOM", "NAMA PERTAMA"))
        val fullName = when {
            surname != null && givenNames != null -> "$givenNames $surname"
            surname != null -> surname
            givenNames != null -> givenNames
            else -> extractFallbackName(text)
        }?.trim()

        // Nationality
        val nationality = when {
            upper.contains("MALAYSIA") -> "MALAYSIA"
            upper.contains("MYS") -> "MYS"
            else -> extractAfterLabel(text, listOf("NATIONALITY", "NATIONALITE", "KEWARGANEGARAAN"))
        }

        // Dates — Malaysian passport prints dates as "DD MMM YYYY" (e.g., 12 JAN 1990)
        val datePattern = Regex(
            """\b(\d{1,2})\s+(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC)\s+(\d{4})\b""",
            RegexOption.IGNORE_CASE
        )
        val allDates = datePattern.findAll(text).map { m ->
            "${m.groupValues[1].padStart(2,'0')}/${monthToNum(m.groupValues[2])}/${m.groupValues[3]}"
        }.toList()
        Timber.d("VIZ dates found: $allDates")

        // DOB — labelled or earliest date heuristic
        val dateOfBirth = extractDateAfterLabel(text, listOf("DATE OF BIRTH", "DATE DE NAISSANCE", "TARIKH LAHIR"))
            ?: allDates.minOrNull()

        // Issue date
        val dateOfIssue = extractDateAfterLabel(text, listOf("DATE OF ISSUE", "DATE DE DELIVRANCE", "TARIKH KELUARAN"))

        // Expiry date — labelled or latest date heuristic
        val expiryDate = extractDateAfterLabel(text, listOf("DATE OF EXPIRY", "DATE D'EXPIRATION", "TARIKH LUPUT"))
            ?: allDates.maxOrNull()

        // Place of birth
        val placeOfBirth = extractAfterLabel(text, listOf("PLACE OF BIRTH", "LIEU DE NAISSANCE", "TEMPAT LAHIR"))

        // Gender — Malaysian passport prints LELAKI / PEREMPUAN
        val gender = when {
            upper.contains("LELAKI") -> "MALE"
            upper.contains("PEREMPUAN") -> "FEMALE"
            upper.contains(Regex("""\bM\b""")) -> "MALE"
            upper.contains(Regex("""\bF\b""")) -> "FEMALE"
            else -> null
        }

        Timber.d("VIZ result: passport=$passportNumber name=$fullName dob=$dateOfBirth expiry=$expiryDate")

        return ParsedPassport(
            passportNumber = passportNumber,
            surname        = surname,
            givenNames     = givenNames,
            fullName       = fullName,
            nationality    = nationality,
            dateOfBirth    = dateOfBirth,
            gender         = gender,
            expiryDate     = expiryDate,
            placeOfBirth   = placeOfBirth,
            dateOfIssue    = dateOfIssue,
            isValid        = false // VIZ alone has no checksum validation
        )
    }

    /** Extract the value on the line after a label keyword. */
    private fun extractAfterLabel(text: String, labels: List<String>): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (i in lines.indices) {
            val lineUpper = lines[i].uppercase()
            if (labels.any { lineUpper.contains(it) }) {
                // Value may be on same line after a colon/slash, or on the next line
                val colonSplit = lines[i].split(Regex("""[:/]"""), 2)
                if (colonSplit.size == 2 && colonSplit[1].trim().length >= 2) {
                    return colonSplit[1].trim().takeIf { it.isNotBlank() }
                }
                if (i + 1 < lines.size) {
                    val next = lines[i + 1].trim()
                    if (next.length >= 2 && next.all { it.isLetter() || it.isWhitespace() || it == '-' || it == '\'' }) {
                        return next
                    }
                }
            }
        }
        return null
    }

    /** Extract a DD/MM/YYYY date following a label. */
    private fun extractDateAfterLabel(text: String, labels: List<String>): String? {
        val datePattern = Regex(
            """\b(\d{1,2})\s+(JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC)\s+(\d{4})\b""",
            RegexOption.IGNORE_CASE
        )
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (i in lines.indices) {
            val lineUpper = lines[i].uppercase()
            if (labels.any { lineUpper.contains(it) }) {
                // Check same line and next 2 lines for a date
                for (j in i..minOf(i + 2, lines.size - 1)) {
                    datePattern.find(lines[j])?.let { m ->
                        return "${m.groupValues[1].padStart(2,'0')}/${monthToNum(m.groupValues[2])}/${m.groupValues[3]}"
                    }
                }
            }
        }
        return null
    }

    /** Last-resort name extraction: first long uppercase word sequence that isn't a keyword. */
    private fun extractFallbackName(text: String): String? {
        val skipWords = setOf("MALAYSIA", "PASSPORT", "NATIONALITY", "SURNAME", "GIVEN",
            "BIRTH", "ISSUE", "EXPIRY", "GENDER", "PLACE", "DATE", "WARGANEGARA")
        return text.lines()
            .map { it.trim() }
            .firstOrNull { line ->
                line.length in 4..50 &&
                line.all { it.isUpperCase() || it.isWhitespace() || it == '-' || it == '\'' } &&
                line.any { it.isLetter() } &&
                skipWords.none { line.contains(it) }
            }
    }

    private fun monthToNum(month: String): String = when (month.uppercase()) {
        "JAN" -> "01"; "FEB" -> "02"; "MAR" -> "03"; "APR" -> "04"
        "MAY" -> "05"; "JUN" -> "06"; "JUL" -> "07"; "AUG" -> "08"
        "SEP" -> "09"; "OCT" -> "10"; "NOV" -> "11"; "DEC" -> "12"
        else  -> "00"
    }

    /**
     * Validate MRZ format
     */
    private fun isValidMRZFormat(line1: String, line2: String): Boolean {
        // Line 1 should start with "P<" (passport)
        if (!line1.startsWith("P<")) {
            Timber.w("Line 1 doesn't start with 'P<'")
            return false
        }

        // Both lines should be 44 characters (allow ±2 for OCR error)
        if (line1.length !in 42..46) {
            Timber.w("Line 1 length ${line1.length} not in range 42-46")
            return false
        }

        if (line2.length !in 42..46) {
            Timber.w("Line 2 length ${line2.length} not in range 42-46")
            return false
        }

        return true
    }

    /**
     * Parse names from Line 1
     * Format: P<COUNTRY<<SURNAME<<GIVENNAMES<<<<<
     */
    private fun parseNames(line1: String): Pair<String, String> {
        try {
            // Remove "P<" and country code (positions 0-4)
            val namePart = line1.substring(5)

            // Split by "<<" (double chevron separates surname and given names)
            val parts = namePart.split("<<")

            val surname = parts.getOrNull(0)
                ?.replace('<', ' ')
                ?.trim() ?: ""

            val givenNames = parts.getOrNull(1)
                ?.replace('<', ' ')
                ?.trim() ?: ""

            Timber.d("👤 Parsed names - Surname: '$surname', Given: '$givenNames'")

            return Pair(surname, givenNames)

        } catch (e: Exception) {
            Timber.e(e, "Failed to parse names from: $line1")
            return Pair("", "")
        }
    }

    /**
     * Parse MRZ date format (YYMMDD) to DD/MM/YYYY
     */
    private fun parseMRZDate(mrzDate: String): String {
        if (mrzDate.length < 6) {
            Timber.w("️ Invalid MRZ date: $mrzDate")
            return ""
        }

        return try {
            val year = mrzDate.substring(0, 2).toInt()
            val month = mrzDate.substring(2, 4)
            val day = mrzDate.substring(4, 6)

            // Assume year < 50 is 20XX, else 19XX
            val fullYear = if (year < 50) "20$year" else "19$year"

            "$day/$month/$fullYear"

        } catch (e: Exception) {
            Timber.e(e, "Failed to parse MRZ date: $mrzDate")
            ""
        }
    }

    /**
     * Parse gender code (M/F/<)
     */
    private fun parseGender(genderCode: String): String {
        return when (genderCode.uppercase()) {
            "M" -> "MALE"
            "F" -> "FEMALE"
            else -> "UNKNOWN"
        }
    }

    /**
     * Validate MRZ checksums
     *
     * MRZ uses check digits to validate data integrity
     * This is a basic validation - full validation would check all checksums
     */
    private fun validateChecksums(line2: String): Boolean {
        return try {
            // Check passport number checksum (position 9)
            val passportNumber = line2.substring(0, 9)
            val passportCheckDigit = line2.getOrNull(9)?.digitToIntOrNull() ?: return false

            val calculatedCheckDigit = calculateCheckDigit(passportNumber)

            val isValid = calculatedCheckDigit == passportCheckDigit

            if (isValid) {
                Timber.d(" Passport checksum valid")
            } else {
                Timber.w("️ Passport checksum invalid (expected $calculatedCheckDigit, got $passportCheckDigit)")
            }

            return isValid

        } catch (e: Exception) {
            Timber.e(e, "Checksum validation failed")
            return false
        }
    }

    /**
     * Calculate MRZ check digit using the standard algorithm
     *
     * Weights: 7, 3, 1 (repeating)
     * Values: 0-9 for digits, 0 for '<', A=10, B=11, ..., Z=35
     */
    private fun calculateCheckDigit(data: String): Int {
        val weights = intArrayOf(7, 3, 1)
        var sum = 0

        data.forEachIndexed { index, char ->
            val value = when {
                char.isDigit() -> char.digitToInt()
                char == '<' -> 0
                char.isLetter() -> char.uppercaseChar() - 'A' + 10
                else -> 0
            }

            sum += value * weights[index % 3]
        }

        return sum % 10
    }
}