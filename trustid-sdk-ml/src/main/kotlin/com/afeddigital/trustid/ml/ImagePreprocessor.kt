package com.afeddigital.trustid.ml

import android.graphics.Bitmap
import android.graphics.Matrix
import com.afeddigital.trustid.core.SDKLogger
import com.afeddigital.trustid.core.sdkTag
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Image preprocessing utilities for ML models
 *
 * Handles:
 * - Resizing to model input size
 * - Normalization ([-1, 1] or [0, 1])
 * - Rotation correction
 * - Cropping
 * - ByteBuffer conversion
 */
class ImagePreprocessor {
    private val tag = sdkTag()

    /**
     * Preprocess image for TFLite model
     *
     * @param bitmap Input image
     * @param inputSize Target size (e.g., 224 for 224x224)
     * @param normalization Normalization range (MINUS_ONE_TO_ONE or ZERO_TO_ONE)
     * @return ByteBuffer ready for model input
     */
    fun preprocessForModel(
        bitmap: Bitmap,
        inputSize: Int = DEFAULT_INPUT_SIZE,
        normalization: Normalization = Normalization.MINUS_ONE_TO_ONE
    ): ByteBuffer {
        SDKLogger.d(tag, "Preprocessing image: ${bitmap.width}x${bitmap.height} -> ${inputSize}x${inputSize}")

        // Resize to model input size
        val resized = resizeImage(bitmap, inputSize, inputSize)

        // Convert to ByteBuffer with normalization
        return bitmapToByteBuffer(resized, normalization)
    }

    /**
     * Resize image to target dimensions
     *
     * @param bitmap Source image
     * @param width Target width
     * @param height Target height
     * @return Resized bitmap
     */
    fun resizeImage(bitmap: Bitmap, width: Int, height: Int): Bitmap {
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    /**
     * Crop image to specific region
     *
     * @param bitmap Source image
     * @param x Left coordinate
     * @param y Top coordinate
     * @param width Crop width
     * @param height Crop height
     * @return Cropped bitmap
     */
    fun cropImage(bitmap: Bitmap, x: Int, y: Int, width: Int, height: Int): Bitmap {
        return Bitmap.createBitmap(bitmap, x, y, width, height)
    }

    /**
     * Rotate image by degrees
     *
     * @param bitmap Source image
     * @param degrees Rotation angle (90, 180, 270)
     * @return Rotated bitmap
     */
    fun rotateImage(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix()
        matrix.postRotate(degrees)
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Convert bitmap to ByteBuffer with normalization
     *
     * @param bitmap Input image
     * @param normalization Normalization type
     * @return ByteBuffer for model input
     */
    fun bitmapToByteBuffer(
        bitmap: Bitmap,
        normalization: Normalization = Normalization.MINUS_ONE_TO_ONE
    ): ByteBuffer {
        val width = bitmap.width
        val height = bitmap.height

        // Allocate buffer: 4 bytes per float * width * height * 3 channels (RGB)
        val buffer = ByteBuffer.allocateDirect(4 * width * height * 3)
        buffer.order(ByteOrder.nativeOrder())

        // Extract pixel values
        val intValues = IntArray(width * height)
        bitmap.getPixels(intValues, 0, width, 0, 0, width, height)

        // Convert pixels to normalized floats
        var pixel = 0
        for (i in 0 until height) {
            for (j in 0 until width) {
                val value = intValues[pixel++]

                // Extract RGB channels
                val r = (value shr 16 and 0xFF)
                val g = (value shr 8 and 0xFF)
                val b = (value and 0xFF)

                // Normalize and add to buffer
                when (normalization) {
                    Normalization.MINUS_ONE_TO_ONE -> {
                        // Normalize to [-1, 1]
                        buffer.putFloat((r - 128f) / 128f)
                        buffer.putFloat((g - 128f) / 128f)
                        buffer.putFloat((b - 128f) / 128f)
                    }
                    Normalization.ZERO_TO_ONE -> {
                        // Normalize to [0, 1]
                        buffer.putFloat(r / 255f)
                        buffer.putFloat(g / 255f)
                        buffer.putFloat(b / 255f)
                    }
                }
            }
        }

        return buffer
    }

    /**
     * Convert grayscale bitmap to ByteBuffer
     *
     * @param bitmap Input grayscale image
     * @return ByteBuffer with single channel
     */
    fun grayscaleToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val width = bitmap.width
        val height = bitmap.height

        val buffer = ByteBuffer.allocateDirect(4 * width * height)
        buffer.order(ByteOrder.nativeOrder())

        val intValues = IntArray(width * height)
        bitmap.getPixels(intValues, 0, width, 0, 0, width, height)

        for (pixel in intValues) {
            val gray = (pixel and 0xFF) // Get grayscale value
            buffer.putFloat(gray / 255f)
        }

        return buffer
    }

    /**
     * Crop document region from image
     * Assumes document takes up central 80% of frame
     *
     * @param bitmap Source camera frame
     * @return Cropped document region
     */
    fun cropDocumentRegion(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height

        // Calculate central 80% region
        val cropWidth = (width * 0.8).toInt()
        val cropHeight = (height * 0.8).toInt()
        val x = (width - cropWidth) / 2
        val y = (height - cropHeight) / 2

        return cropImage(bitmap, x, y, cropWidth, cropHeight)
    }

    /**
     * Specialized enhancement for OCR processing.
     * Combines grayscale conversion and histogram stretching for maximum text contrast.
     */
    fun enhanceForOCR(bitmap: Bitmap): Bitmap {
        SDKLogger.d(tag, "Enhancing image for OCR: ${bitmap.width}x${bitmap.height}")
        val grayscale = toGrayscale(bitmap)
        return enhanceContrast(grayscale)
    }

    /**
     * Enhance image contrast
     * Simple histogram stretching
     *
     * @param bitmap Input image
     * @return Enhanced bitmap
     */
    fun enhanceContrast(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)

        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        // Find min and max intensity
        var min = 255
        var max = 0

        for (pixel in pixels) {
            val r = (pixel shr 16 and 0xFF)
            val g = (pixel shr 8 and 0xFF)
            val b = (pixel and 0xFF)
            val intensity = (r + g + b) / 3

            if (intensity < min) min = intensity
            if (intensity > max) max = intensity
        }

        // Stretch histogram
        val range = max - min
        if (range <= 10) {
            SDKLogger.w(tag, "Low contrast image detected (range: $range). Skipping enhancement.")
            return bitmap
        }

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = ((pixel shr 16 and 0xFF) - min) * 255 / range
            val g = ((pixel shr 8 and 0xFF) - min) * 255 / range
            val b = ((pixel and 0xFF) - min) * 255 / range

            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        // FIX: Use null-safe config with default fallback
        val config = bitmap.config ?: Bitmap.Config.ARGB_8888
        val enhanced = Bitmap.createBitmap(width, height, config)
        enhanced.setPixels(pixels, 0, width, 0, 0, width, height)

        return enhanced
    }

    /**
     * Convert to grayscale
     *
     * @param bitmap Color input image
     * @return Grayscale bitmap
     */
    fun toGrayscale(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)

        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = (pixel shr 16 and 0xFF)
            val g = (pixel shr 8 and 0xFF)
            val b = (pixel and 0xFF)

            // Standard grayscale conversion
            val gray = (0.299 * r + 0.587 * g + 0.114 * b).toInt()

            pixels[i] = (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
        }

        // FIX: Use null-safe config with default fallback
        val config = bitmap.config ?: Bitmap.Config.ARGB_8888
        val grayscale = Bitmap.createBitmap(width, height, config)
        grayscale.setPixels(pixels, 0, width, 0, 0, width, height)

        return grayscale
    }

    /**
     * Normalization types
     */
    enum class Normalization {
        /** Normalize to [-1, 1] range */
        MINUS_ONE_TO_ONE,

        /** Normalize to [0, 1] range */
        ZERO_TO_ONE
    }

    companion object {
        private const val DEFAULT_INPUT_SIZE = 224
    }
}