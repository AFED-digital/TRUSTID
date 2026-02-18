package com.afeddigital.trustid.ml

/**
 * Dictionary of all Malaysian states and federal territories
 * Used for validating and correcting OCR results in address fields
 */
object StatesDictionary {

    val STATES = setOf(
        "JOHOR", "KEDAH", "KELANTAN", "MELAKA", "NEGERI SEMBILAN",
        "PAHANG", "PENANG", "PERAK", "PERLIS", "SABAH", "SARAWAK",
        "SELANGOR", "TERENGGANU", "KUALA LUMPUR", "LABUAN", "PUTRAJAYA",
        "W.P. KUALA LUMPUR", "W.P. LABUAN", "W.P. PUTRAJAYA"
    )

    val COMMON_MISTAKES = mapOf(
        "J0H0R" to "JOHOR", "JOH0R" to "JOHOR",
        "SELAN60R" to "SELANGOR", "SELANG0R" to "SELANGOR",
        "PENAN6" to "PENANG", "PULAU PINANG" to "PENANG",
        "MELAK4" to "MELAKA", "MALACCA" to "MELAKA",
        "TEREN66ANU" to "TERENGGANU", "TRENGGANU" to "TERENGGANU"
    )

    fun extractState(text: String): String? {
        val upper = text.uppercase()
        STATES.forEach { if (upper.contains(it)) return it }
        COMMON_MISTAKES.forEach { (mistake, correct) ->
            if (upper.contains(mistake)) return correct
        }
        return null
    }
}