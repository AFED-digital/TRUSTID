package com.afeddigital.trustid.core

/**
 * Supported Malaysian document types
 */

enum class DocumentType {
    MYKAD,
    PASSPORT,
    MYKAS,
    MYPR,
    MYTENTERA,
    IMM13,
    UNKNOWN;

    val displayName: String
        get() = when (this) {
            MYKAD -> "MyKad"
            PASSPORT -> "Passport"
            MYKAS -> "MyKas"
            MYPR -> "MyPR"
            MYTENTERA -> "MyTentera"
            IMM13 -> "IMM13"
            UNKNOWN -> "Unknown"
        }

    val description: String
        get() = when(this) {
            MYKAD -> "Malaysian Identity Card"
            PASSPORT -> "Malaysian Passport"
            MYKAS -> "Temporary Identity Card"
            MYPR -> "Permanent Resident Card"
            MYTENTERA -> "Military Identity Card"
            IMM13 -> "Immigration Document"
            UNKNOWN -> "Unknown Document"
        }
}