package com.afeddigital.trustid.ml.face

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import timber.log.Timber
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import javax.inject.Inject

class FaceEmbeddingExtractor @Inject constructor(
    private val context: Context
) {

    private var interpreter: Interpreter? = null
    private val modelInputSize = 160 // FaceNet input size
    private val embeddingSize = 512 // FaceNet embedding size

    companion object {
        private const val TAG = "FaceEmbeddingExtractor"
        private const val MODEL_FILENAME = "facenet_mobilenet_v1_160.tflite"
    }

    fun initialize(): Boolean {
        return try {
            val assetFileDescriptor = context.assets.openFd(MODEL_FILENAME)
            val inputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
            val fileChannel = inputStream.channel
            val model = fileChannel.map(
                FileChannel.MapMode.READ_ONLY,
                assetFileDescriptor.startOffset,
                assetFileDescriptor.declaredLength
            )
            interpreter = Interpreter(model)
            Timber.tag(TAG).d("FaceNet model initialized successfully")
            true
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to initialize FaceNet model")
            false
        }
    }

    /**
     * Extract 512-dimensional face embedding from cropped face image
     * @param faceBitmap Cropped and aligned face image
     * @return FloatArray of size 512 representing face embedding, or null if extraction fails
     */
    fun extractEmbedding(faceBitmap: Bitmap): FloatArray? {
        val interpreter = this.interpreter ?: return null

        return try {
            // Preprocess face image
            val inputBuffer = preprocessFace(faceBitmap)

            // Prepare output buffer for 512-dimensional embedding
            val outputArray = Array(1) { FloatArray(embeddingSize) }

            // Run inference
            interpreter.run(inputBuffer, outputArray)

            // Normalize embedding (L2 normalization)
            val embedding = outputArray[0]
            normalizeEmbedding(embedding)

            Log.d(TAG, "Face embedding extracted: ${embedding.size} dimensions")
            embedding

        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract face embedding", e)
            null
        }
    }

    private fun preprocessFace(faceBitmap: Bitmap): ByteBuffer {
        // Resize to model input size (160x160)
        val resizedBitmap = Bitmap.createScaledBitmap(
            faceBitmap, modelInputSize, modelInputSize, true
        )

        // Create input buffer
        val inputBuffer = ByteBuffer.allocateDirect(
            4 * modelInputSize * modelInputSize * 3
        ).apply { order(ByteOrder.nativeOrder()) }

        // Convert to normalized float values
        val pixels = IntArray(modelInputSize * modelInputSize)
        resizedBitmap.getPixels(pixels, 0, modelInputSize, 0, 0, modelInputSize, modelInputSize)

        for (pixel in pixels) {
            // FaceNet (MobileFaceNet) expects pixel values standardized to [-1, 1]:
            //   normalized = (pixel / 127.5) - 1.0
            // Using [0,1] range produces embeddings that compare poorly.
            val r = ((pixel shr 16) and 0xFF) / 127.5f - 1.0f
            val g = ((pixel shr 8) and 0xFF) / 127.5f - 1.0f
            val b = (pixel and 0xFF) / 127.5f - 1.0f

            inputBuffer.putFloat(r)
            inputBuffer.putFloat(g)
            inputBuffer.putFloat(b)
        }

        return inputBuffer
    }

    private fun normalizeEmbedding(embedding: FloatArray): FloatArray {
        // L2 normalization
        val norm = kotlin.math.sqrt(embedding.map { it * it }.sum())
        if (norm > 0) {
            for (i in embedding.indices) {
                embedding[i] = embedding[i] / norm
            }
        }
        return embedding
    }

    fun cleanup() {
        interpreter?.close()
        interpreter = null
    }

}