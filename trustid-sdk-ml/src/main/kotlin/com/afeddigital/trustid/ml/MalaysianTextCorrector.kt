package com.afeddigital.trustid.ml

import com.afeddigital.trustid.core.SDKLogger
import com.afeddigital.trustid.core.sdkTag

/**
 * Corrects common OCR mistakes in Malaysian documents
 * Based on BlinkID's confusion patterns
 */
class MalaysianTextCorrector {
    private val tag = sdkTag()

    fun correctText(text: String, isAlphabetic: Boolean): String {
        if (text.isEmpty()) return text

        var corrected = text.uppercase()

        if (isAlphabetic) {
            // For names, addresses
            corrected = corrected
                .replace("0", "O")
                .replace("1", "I")
                .replace("5", "S")
                .replace("6", "G")
                .replace("8", "B")
        } else {
            // For IC numbers, dates
            corrected = corrected
                .replace("O", "0")
                .replace("I", "1")
                .replace("S", "5")
                .replace("G", "6")
        }

        return corrected
    }

    fun correctICNumber(raw: String): String {
        var cleaned = raw.replace("-", "").replace(" ", "")
        cleaned = correctText(cleaned, isAlphabetic = false)
        cleaned = cleaned.filter { it.isDigit() }

        if (cleaned.length != 12) return raw

        return "${cleaned.substring(0, 6)}-${cleaned.substring(6, 8)}-${cleaned.substring(8, 12)}"
    }

    fun correctName(raw: String): String {
        var corrected = correctText(raw, isAlphabetic = true)
        corrected = corrected.filter { it.isLetter() || it.isWhitespace() }

        return corrected.split(" ")
            .joinToString(" ") { word ->
                if (word.isNotEmpty()) word[0] + word.substring(1).lowercase()
                else word
            }
    }

    fun correctAddress(raw: String): String {
        var corrected = correctText(raw, isAlphabetic = true)

        // Fix state names
        StatesDictionary.COMMON_MISTAKES.forEach { (mistake, correct) ->
            if (corrected.contains(mistake)) {
                corrected = corrected.replace(mistake, correct)
            }
        }

        return corrected
    }

    fun correctMyKadFields(fields: Map<String, String>): Map<String, String> {
        val corrected = mutableMapOf<String, String>()

        fields.forEach { (key, value) ->
            corrected[key] = when {
                key.contains("IC", ignoreCase = true) -> correctICNumber(value)
                key.contains("NAME", ignoreCase = true) -> correctName(value)
                key.contains("ADDRESS", ignoreCase = true) -> correctAddress(value)
                else -> correctText(value, isAlphabetic = true)
            }
        }

        SDKLogger.d(tag, "Corrected ${fields.size} fields")
        return corrected
    }
}