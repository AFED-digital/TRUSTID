package com.afeddigital.trustid.ml

import android.graphics.Bitmap
import android.graphics.Rect
import com.afeddigital.trustid.core.SDKLogger
import com.afeddigital.trustid.core.sdkTag
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * OCR Engine using Google ML Kit for text recognition
 *
 * Extracts text from document images for MyKad and Passport processing
 */
class OCREngine(
    options: TextRecognizerOptions = TextRecognizerOptions.DEFAULT_OPTIONS
) {
    private val tag = sdkTag()
    private val recognizer: TextRecognizer = TextRecognition.getClient(options)

    /**
     * Extract all text from an image
     *
     * @param bitmap Image to process
     * @return Extracted text as string, or empty if failed
     */
    suspend fun extractText(bitmap: Bitmap): String {
        return try {
            SDKLogger.d(tag, "Starting OCR on ${bitmap.width}x${bitmap.height} image")

            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(inputImage).await()

            val extractedText = result.text
            SDKLogger.d(tag, "📝 OCR extracted ${extractedText.length} characters")
            
            extractedText
        } catch (e: Exception) {
            SDKLogger.e(tag, "OCR failed", e)
            ""
        }
    }

    /**
     * Returns a [Rect] that tightly bounds all detected text in the bitmap, or null if no text found.
     */
    suspend fun extractTextBoundingBox(bitmap: Bitmap): Rect? {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(inputImage).await()
            if (result.textBlocks.isEmpty()) return null

            var left   = Int.MAX_VALUE
            var top    = Int.MAX_VALUE
            var right  = Int.MIN_VALUE
            var bottom = Int.MIN_VALUE

            for (block in result.textBlocks) {
                val box = block.boundingBox ?: continue
                if (box.left   < left)   left   = box.left
                if (box.top    < top)    top    = box.top
                if (box.right  > right)  right  = box.right
                if (box.bottom > bottom) bottom = box.bottom
            }

            if (left == Int.MAX_VALUE) null
            else Rect(left, top, right, bottom).also {
                SDKLogger.d(tag, "📐 OCR text bounding box: $it (bitmap ${bitmap.width}x${bitmap.height})")
            }
        } catch (e: Exception) {
            SDKLogger.e(tag, "OCR bounding box failed", e)
            null
        }
    }

    /**
     * Extract text with block-level details including spatial coordinates.
     * Essential for Spatial Parsing in MyKad/Passport logic.
     */
    suspend fun extractTextBlocks(bitmap: Bitmap): List<TextBlock> {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(inputImage).await()

            result.textBlocks.map { block ->
                TextBlock(
                    text = block.text,
                    lines = block.lines.map { it.text },
                    boundingBox = block.boundingBox ?: Rect(),
                    confidence = 1.0f 
                )
            }
        } catch (e: Exception) {
            SDKLogger.e(tag, "OCR blocks extraction failed", e)
            emptyList()
        }
    }

    /**
     * Clean up resources
     */
    fun close() {
        recognizer.close()
        SDKLogger.d(tag, "OCREngine closed")
    }

    /**
     * Spatial Text Block data
     */
    data class TextBlock(
        val text: String,
        val lines: List<String>,
        val boundingBox: Rect,
        val confidence: Float
    )
}