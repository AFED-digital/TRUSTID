package com.afeddigital.trustid.ml

import android.content.Context
import com.afeddigital.trustid.core.SDKLogger
import com.afeddigital.trustid.core.sdkTag
import java.io.FileInputStream
import java.io.IOException
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Utility for loading TensorFlow Lite models from assets
 */
object ModelLoader {
    private val tag = sdkTag()

    /**
     * Load a TFLite model from assets folder
     *
     * @param context Android context
     * @param filename Model filename (e.g., "document_classification.tflite")
     * @return Memory-mapped model buffer ready for TFLite Interpreter
     * @throws IOException if model file not found or cannot be loaded
     */
    @Throws(IOException::class)
    fun loadModelFile(context: Context, filename: String): MappedByteBuffer {
        SDKLogger.d(tag, "Loading model: $filename")

        try {
            val assetFileDescriptor = context.assets.openFd(filename)
            val fileInputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
            val fileChannel = fileInputStream.channel
            val startOffset = assetFileDescriptor.startOffset
            val declaredLength = assetFileDescriptor.declaredLength

            val buffer = fileChannel.map(
                FileChannel.MapMode.READ_ONLY,
                startOffset,
                declaredLength
            )

            SDKLogger.d(tag, "Model loaded successfully: $filename (${declaredLength} bytes)")
            return buffer
        } catch (e: IOException) {
            SDKLogger.e(tag, "Failed to load model: $filename", e)
            throw IOException("Model file not found: $filename. Make sure it's in assets/", e)
        }
    }

    /**
     * Check if a model file exists in assets
     *
     * @param context Android context
     * @param filename Model filename
     * @return true if file exists, false otherwise
     */
    fun modelExists(context: Context, filename: String): Boolean {
        return try {
            context.assets.open(filename).use { true }
        } catch (e: IOException) {
            false
        }
    }

    /**
     * List all .tflite files in assets
     *
     * @param context Android context
     * @return List of model filenames found
     */
    fun listAvailableModels(context: Context): List<String> {
        return try {
            context.assets.list("")
                ?.filter { it.endsWith(".tflite") }
                ?: emptyList()
        } catch (e: IOException) {
            SDKLogger.e(tag, "Failed to list models", e)
            emptyList()
        }
    }
}
