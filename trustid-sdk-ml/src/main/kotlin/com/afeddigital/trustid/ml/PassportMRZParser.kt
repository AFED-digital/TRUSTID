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
        Timber.d("🛂 Parsing Passport MRZ from OCR text")
        Timber.d("📄 Input text length: ${rawText.length} chars")

        // Find MRZ lines (last 2 lines, each ~44 characters)
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { it.length >= 40 } // Allow some OCR error

        if (lines.size < 2) {
            Timber.w("️ Not enough MRZ lines found (need 2, found ${lines.size})")
            return ParsedPassport()
        }

        // Take last 2 lines (MRZ is always at bottom)
        val mrzLine1 = lines[lines.size - 2]
            .take(44)
            .padEnd(44, '<')  // Pad if shorter

        val mrzLine2 = lines[lines.size - 1]
            .take(44)
            .padEnd(44, '<')

        Timber.d("📝 MRZ Line 1: $mrzLine1")
        Timber.d("📝 MRZ Line 2: $mrzLine2")

        // Validate MRZ format
        if (!isValidMRZFormat(mrzLine1, mrzLine2)) {
            Timber.w("️ Invalid MRZ format")
            return ParsedPassport(
                mrzLine1 = mrzLine1,
                mrzLine2 = mrzLine2,
                isValid = false
            )
        }

        try {
            // Parse Line 1 (Names)
            val (surname, givenNames) = parseNames(mrzLine1)
            val fullName = if (givenNames.isNotEmpty()) {
                "$givenNames $surname"
            } else {
                surname
            }.trim()

            // Parse Line 2 (Details)
            val passportNumber = mrzLine2.substring(0, 9)
                .replace('<', ' ')
                .trim()

            val nationality = mrzLine2.substring(10, 13)

            val dateOfBirth = parseMRZDate(mrzLine2.substring(13, 19))

            val gender = parseGender(mrzLine2.substring(20, 21))

            val expiryDate = parseMRZDate(mrzLine2.substring(21, 27))

            // Validate checksums
            val isValid = validateChecksums(mrzLine2)

            val result = ParsedPassport(
                passportNumber = passportNumber,
                surname = surname,
                givenNames = givenNames,
                fullName = fullName,
                nationality = nationality,
                dateOfBirth = dateOfBirth,
                gender = gender,
                expiryDate = expiryDate,
                mrzLine1 = mrzLine1,
                mrzLine2 = mrzLine2,
                isValid = isValid
            )

            // Log extraction results
            Timber.d(" Extraction complete:")
            Timber.d("   Passport#: ${result.passportNumber}")
            Timber.d("   Name: ${result.fullName}")
            Timber.d("   Nationality: ${result.nationality}")
            Timber.d("   DOB: ${result.dateOfBirth}")
            Timber.d("   Gender: ${result.gender}")
            Timber.d("   Expiry: ${result.expiryDate}")
            Timber.d("   Valid: ${result.isValid}")

            return result

        } catch (e: Exception) {
            Timber.e(e, "❌ MRZ parsing failed")
            return ParsedPassport(
                mrzLine1 = mrzLine1,
                mrzLine2 = mrzLine2,
                isValid = false
            )
        }
    }

    /**
     * Validate MRZ format
     */
    private fun isValidMRZFormat(line1: String, line2: String): Boolean {
        // Line 1 should start with "P<" (passport)
        if (!line1.startsWith("P<")) {
            Timber.w("❌ Line 1 doesn't start with 'P<'")
            return false
        }

        // Both lines should be 44 characters (allow ±2 for OCR error)
        if (line1.length !in 42..46) {
            Timber.w("❌ Line 1 length ${line1.length} not in range 42-46")
            return false
        }

        if (line2.length !in 42..46) {
            Timber.w("❌ Line 2 length ${line2.length} not in range 42-46")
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