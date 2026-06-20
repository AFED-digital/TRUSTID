package com.afeddigital.trustid.core

import android.graphics.Bitmap

/**
 * Base interface for all document types
 */
sealed interface Document {
    val type: DocumentType
    val frontImage: Bitmap?
    val backImage: Bitmap?
    val faceImage: Bitmap?
    val extractedFields: Map<String, String>
    val confidence: Float // Model detection confidence
    val scanTimestamp: Long
}

data class MyKad(
    override val type: DocumentType = DocumentType.MYKAD,
    override val frontImage: Bitmap? = null,
    override val backImage: Bitmap? = null,
    override val faceImage: Bitmap? = null,
    override val extractedFields: Map<String, String> = emptyMap(),
    override val confidence: Float = 0f,
    override val scanTimestamp: Long = System.currentTimeMillis(),

    // MyKad-specific fields
    val icNumber: String? = null,
    val fullName: String? = null,
    val dateOfBirth: String? = null,
    val gender: Gender? = null,
    val address: String? = null,
    val religion: String? = null,
    val nationality: String? = null,
    val ocrConfidence: Float = 0f
) : Document

data class Passport(
    override val type: DocumentType = DocumentType.PASSPORT,
    override val frontImage: Bitmap? = null,
    override val backImage: Bitmap? = null,
    override val faceImage: Bitmap? = null,
    override val extractedFields: Map<String, String> = emptyMap(),
    override val confidence: Float = 0f,
    override val scanTimestamp: Long = System.currentTimeMillis(),

    // Passport-specific fields
    val passportNumber: String? = null,
    val fullName: String? = null,
    val surname: String? = null,
    val givenNames: String? = null,
    val dateOfBirth: String? = null,
    val gender: Gender? = null,
    val nationality: String? = null,
    val expiryDate: String? = null,
    // VIZ-only fields (not encoded in MRZ)
    val placeOfBirth: String? = null,
    val dateOfIssue: String? = null,
    val mrzLine1: String? = null,
    val mrzLine2: String? = null,
    val mrzValid: Boolean = false,
    val ocrConfidence: Float = 0f
) : Document

data class MyKAS(
    override val type: DocumentType = DocumentType.MYKAS,
    override val frontImage: Bitmap? = null,
    override val backImage: Bitmap? = null,
    override val faceImage: Bitmap? = null,
    override val extractedFields: Map<String, String> = emptyMap(),
    override val confidence: Float = 0f,
    override val scanTimestamp: Long = System.currentTimeMillis(),

    // MyKAS-specific fields
    val icNumber: String? = null,
    val fullName: String? = null,
    val dateOfBirth: String? = null,
    val expiryDate: String? = null,
    val ocrConfidence: Float = 0f
) : Document

data class MyPR(
    override val type: DocumentType = DocumentType.MYPR,
    override val frontImage: Bitmap? = null,
    override val backImage: Bitmap? = null,
    override val faceImage: Bitmap? = null,
    override val extractedFields: Map<String, String> = emptyMap(),
    override val confidence: Float = 0f,
    override val scanTimestamp: Long = System.currentTimeMillis(),

    // MyPR-specific fields
    val prNumber: String? = null,
    val fullName: String? = null,
    val dateOfBirth: String? = null,
    val nationality: String? = null,
    val ocrConfidence: Float = 0f
) : Document

data class MyTentera(
    override val type: DocumentType = DocumentType.MYTENTERA,
    override val frontImage: Bitmap? = null,
    override val backImage: Bitmap? = null,
    override val faceImage: Bitmap? = null,
    override val extractedFields: Map<String, String> = emptyMap(),
    override val confidence: Float = 0f,
    override val scanTimestamp: Long = System.currentTimeMillis(),

    // MyTentera-specific fields
    val militaryNumber: String? = null,
    val fullName: String? = null,
    val dateOfBirth: String? = null,
    val ocrConfidence: Float = 0f
) : Document

data class IMM13(
    override val type: DocumentType = DocumentType.IMM13,
    override val frontImage: Bitmap? = null,
    override val backImage: Bitmap? = null,
    override val faceImage: Bitmap? = null,
    override val extractedFields: Map<String, String> = emptyMap(),
    override val confidence: Float = 0f,
    override val scanTimestamp: Long = System.currentTimeMillis(),

    // IMM13-specific fields
    val immigrationNumber: String? = null,
    val fullName: String? = null,
    val dateOfBirth: String? = null,
    val nationality: String? = null,
    val expiryDate: String? = null,
    val ocrConfidence: Float = 0f
) : Document

data class UnknownDocument(
    override val type: DocumentType = DocumentType.UNKNOWN,
    override val frontImage: Bitmap? = null,
    override val backImage: Bitmap? = null,
    override val faceImage: Bitmap? = null,
    override val extractedFields: Map<String, String> = emptyMap(),
    override val confidence: Float = 0f,
    override val scanTimestamp: Long = System.currentTimeMillis()
) : Document

/**
 * Gender enum
 */
enum class Gender {
    MALE, FEMALE;

    companion object {
        fun fromString(value: String): Gender? {
            return when (value.uppercase()) {
                "M", "MALE", "LELAKI" -> MALE
                "F", "FEMALE", "PEREMPUAN" -> FEMALE
                else -> null
            }
        }
    }
}