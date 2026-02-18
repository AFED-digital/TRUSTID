package com.afeddigital.trustid.ml

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * OCR Engine using Google ML Kit for text recognition
 *
 * Extracts text from document images for MyKad and Passport processing
 */
class OCREngine {
    private val recognizer = TextRecognition.getClient(
        TextRecognizerOptions.DEFAULT_OPTIONS
    )

    /**
     * Extract all text from an image
     *
     * @param bitmap Image to process
     * @return Extracted text as string, or empty if failed
     */
    suspend fun extractText(bitmap: Bitmap): String {
        return try {
            Timber.d("🔍 Starting OCR on ${bitmap.width}x${bitmap.height} image")

            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(inputImage).await()

            val extractedText = result.text
            Timber.d("📝 OCR extracted ${extractedText.length} characters")
            Timber.d("📄 Text preview: ${extractedText.take(100)}...")

            extractedText
        } catch (e: Exception) {
            Timber.e(e, "❌ OCR failed")
            ""
        }
    }

    /**
     * Extract text with block-level details
     * Useful for structured document parsing
     */
    suspend fun extractTextWithBlocks(bitmap: Bitmap): List<TextBlock> {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(inputImage).await()

            result.textBlocks.map { block ->
                TextBlock(
                    text = block.text,
                    lines = block.lines.map { it.text },
                    confidence = 1.0f // MLKit text doesn't always provide confidence per block easily, default to 1.0
                )
            }
        } catch (e: Exception) {
            Timber.e(e, "❌ OCR with blocks failed")
            emptyList()
        }
    }

    /**
     * Clean up resources
     */
    fun close() {
        recognizer.close()
        Timber.d("OCREngine closed")
    }

    data class TextBlock(
        val text: String,
        val lines: List<String>,
        val confidence: Float
    )
}