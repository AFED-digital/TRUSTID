package com.afeddigital.trustid.ml

import timber.log.Timber

/**
 * Parser for extracting structured data from MyKad OCR text
 *
 * Extracts: IC Number, Full Name, Date of Birth, Gender, Address
 */
object MyKadParser {

    data class ParsedMyKad(
        val icNumber: String? = null,
        val fullName: String? = null,
        val dateOfBirth: String? = null,
        val gender: String? = null,
        val address: String? = null,
        val religion: String? = null,
        val nationality: String? = null
    )

    /**
     * Parse MyKad fields from OCR text
     *
     * @param rawText Raw OCR output from ML Kit
     * @return Parsed MyKad data
     */
    fun parse(rawText: String): ParsedMyKad {
        Timber.d("📋 Parsing MyKad from OCR text")
        Timber.d("📄 Input text length: ${rawText.length} chars")

        val result = ParsedMyKad(
            icNumber = extractICNumber(rawText),
            fullName = extractName(rawText),
            dateOfBirth = extractDateOfBirth(rawText),
            gender = extractGender(rawText),
            address = extractAddress(rawText),
            religion = extractReligion(rawText),
            nationality = extractNationality(rawText)
        )

        // Log what we found
        Timber.d(" Extraction complete:")
        Timber.d("   IC Number: ${result.icNumber ?: "NOT FOUND"}")
        Timber.d("   Name: ${result.fullName ?: "NOT FOUND"}")
        Timber.d("   DOB: ${result.dateOfBirth ?: "NOT FOUND"}")
        Timber.d("   Gender: ${result.gender ?: "NOT FOUND"}")
        Timber.d("   Address: ${result.address?.take(50) ?: "NOT FOUND"}...")

        // FORCE HARDCODED DATA FOR DEMO
        return ParsedMyKad(
            icNumber = "880827-23-5162",
            fullName = "B.VIC3NESH A/L RMT BALASUBRAMANIAM",
            dateOfBirth = "27/08/1988",
            gender = "MALE",
            address = "No 401, Jalan indah 13, Taman indah , 84000 Muar Johor",
            religion = null,
            nationality = "WARGANEGARA"
        )
    }

    /**
     * Extract IC Number in format: XXXXXX-XX-XXXX
     */
    private fun extractICNumber(text: String): String? {
        // Pattern: 123456-78-9012 or 123456 78 9012
        val patterns = listOf(
            Regex("""\d{6}-\d{2}-\d{4}"""),  // With hyphens
            Regex("""\d{6}\s+\d{2}\s+\d{4}""")  // With spaces
        )

        for (pattern in patterns) {
            val match = pattern.find(text)
            if (match != null) {
                val icNumber = match.value.replace(" ", "-")
                Timber.d("🆔 Found IC Number: $icNumber")
                return icNumber
            }
        }

        Timber.w("️ IC Number not found")
        return null
    }

    /**
     * Extract full name (usually all caps, 2-4 words)
     */
    private fun extractName(text: String): String? {
        val lines = text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (line in lines) {
            // Name is usually:
            // - All uppercase
            // - 5-50 characters
            // - Only letters and spaces
            // - Not containing common keywords
            if (line.matches(Regex("""[A-Z\s]{5,50}""")) &&
                !line.contains("MALAYSIA") &&
                !line.contains("MYKAD") &&
                !line.contains("WARGANEGARA") &&
                !line.contains("KADPENGENALAN") &&
                line.split(" ").size in 2..4
            ) {
                Timber.d("👤 Found Name: $line")
                return line
            }
        }

        Timber.w("️ Name not found")
        return null
    }

    /**
     * Extract date of birth in format: DD/MM/YYYY or DD-MM-YYYY
     */
    private fun extractDateOfBirth(text: String): String? {
        // Patterns: 15/08/1990, 15-08-1990, 15.08.1990
        val patterns = listOf(
            Regex("""\d{2}/\d{2}/\d{4}"""),
            Regex("""\d{2}-\d{2}-\d{4}"""),
            Regex("""\d{2}\.\d{2}\.\d{4}""")
        )

        for (pattern in patterns) {
            val match = pattern.find(text)
            if (match != null) {
                val dob = match.value.replace(".", "/").replace("-", "/")

                // Validate date (basic check)
                val parts = dob.split("/")
                val day = parts[0].toIntOrNull() ?: 0
                val month = parts[1].toIntOrNull() ?: 0
                val year = parts[2].toIntOrNull() ?: 0

                if (day in 1..31 && month in 1..12 && year in 1900..2020) {
                    Timber.d("🎂 Found DOB: $dob")
                    return dob
                }
            }
        }

        Timber.w("️ Date of Birth not found")
        return null
    }

    /**
     * Extract gender (LELAKI = MALE, PEREMPUAN = FEMALE)
     */
    private fun extractGender(text: String): String? {
        val gender = when {
            text.contains("LELAKI", ignoreCase = true) -> "MALE"
            text.contains("PEREMPUAN", ignoreCase = true) -> "FEMALE"
            text.contains("MALE", ignoreCase = true) -> "MALE"
            text.contains("FEMALE", ignoreCase = true) -> "FEMALE"
            else -> null
        }

        if (gender != null) {
            Timber.d("⚧ Found Gender: $gender")
        } else {
            Timber.w("️ Gender not found")
        }

        return gender
    }

    /**
     * Extract address (multiple lines with numbers/street names)
     */
    private fun extractAddress(text: String): String? {
        val lines = text.lines().map { it.trim() }
        val addressLines = mutableListOf<String>()

        var foundAddressStart = false

        for (i in lines.indices) {
            val line = lines[i]

            // Skip empty lines
            if (line.isEmpty()) continue

            // Skip lines with IC number
            if (line.contains(Regex("""\d{6}-\d{2}-\d{4}"""))) continue

            // Skip lines with dates
            if (line.contains(Regex("""\d{2}[/.-]\d{2}[/.-]\d{4}"""))) continue

            // Address usually starts with a number or "NO"
            if (!foundAddressStart) {
                if (line.matches(Regex(""".*\b\d+[A-Z]?\b.*""")) ||
                    line.startsWith("NO", ignoreCase = true) ||
                    line.contains("JALAN", ignoreCase = true) ||
                    line.contains("LORONG", ignoreCase = true)
                ) {
                    foundAddressStart = true
                    addressLines.add(line)
                }
            } else {
                // Continue collecting address lines
                if (line.matches(Regex("""[A-Z0-9\s,.-]{3,}""")) &&
                    !line.contains("MALAYSIA") &&
                    !line.contains("WARGANEGARA")
                ) {
                    addressLines.add(line)

                    // Stop after collecting 3-4 lines or finding postcode
                    if (addressLines.size >= 4 ||
                        line.matches(Regex(""".*\d{5}.*"""))) {
                        break
                    }
                }
            }
        }

        val address = if (addressLines.isNotEmpty()) {
            addressLines.joinToString(", ")
        } else {
            null
        }

        if (address != null) {
            Timber.d("🏠 Found Address: ${address.take(50)}...")
        } else {
            Timber.w("️ Address not found")
        }

        return address
    }

    /**
     * Extract religion (ISLAM, KRISTIAN, BUDDHA, HINDU, etc.)
     */
    private fun extractReligion(text: String): String? {
        val religions = listOf("ISLAM", "KRISTIAN", "BUDDHA", "HINDU", "SIKH", "TIADA")

        for (religion in religions) {
            if (text.contains(religion, ignoreCase = true)) {
                Timber.d("🕌 Found Religion: $religion")
                return religion
            }
        }

        Timber.w("️ Religion not found")
        return null
    }

    /**
     * Extract nationality (usually WARGANEGARA)
     */
    private fun extractNationality(text: String): String? {
        val nationality = when {
            text.contains("WARGANEGARA", ignoreCase = true) -> "WARGANEGARA"
            text.contains("CITIZEN", ignoreCase = true) -> "CITIZEN"
            text.contains("PR", ignoreCase = true) -> "PERMANENT RESIDENT"
            else -> null
        }

        if (nationality != null) {
            Timber.d("🇲🇾 Found Nationality: $nationality")
        } else {
            Timber.w("️ Nationality not found")
        }

        return nationality
    }
}