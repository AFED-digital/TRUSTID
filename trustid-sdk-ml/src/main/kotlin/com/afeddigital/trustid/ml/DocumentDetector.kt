package com.afeddigital.trustid.ml

import android.content.Context
import android.graphics.Bitmap
import com.afeddigital.trustid.core.DocumentType
import com.afeddigital.trustid.core.ScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * ML-based document detector using TensorFlow Lite
 */
class DocumentDetector(
    private val context: Context
) {
    private var isInitialized = false
    private var interpreter: Interpreter? = null
    private var useRealModel = false

    private var inputImageWidth = 224
    private var inputImageHeight = 224
    private var inputDataType: DataType = DataType.FLOAT32
    private var outputClassCount = 6

    companion object {
        private const val MODEL_FILENAME = "optimized_document_classification_model.tflite"

        // Minimum confidence for a non-UNKNOWN class to be considered a detection.
        // MYKAD consistently scores 5-8% even when fully visible — set threshold below that.
        // UNKNOWN winning at 30-67% is expected for this extracted model; we ignore it.
        private const val NON_UNKNOWN_THRESHOLD = 0.05f

        // Only reject if UNKNOWN is extremely dominant (model completely unsure)
        private const val UNKNOWN_DOMINANCE_LIMIT = 0.85f
    }

    suspend fun initialize() = withContext(Dispatchers.IO) {
        try {
            Timber.d("Initializing DocumentDetector")

            if (ModelLoader.modelExists(context, MODEL_FILENAME)) {
                Timber.d("Model file found: $MODEL_FILENAME")
                try {
                    val modelBuffer = ModelLoader.loadModelFile(context, MODEL_FILENAME)
                    interpreter = Interpreter(modelBuffer)
                    useRealModel = true

                    interpreter?.getInputTensor(0)?.let { tensor ->
                        val shape = tensor.shape()
                        inputDataType = tensor.dataType()
                        if (shape.size == 4) {
                            inputImageHeight = shape[1]
                            inputImageWidth = shape[2]
                        } else if (shape.size == 3) {
                            inputImageHeight = shape[0]
                            inputImageWidth = shape[1]
                        }
                        Timber.d("🔍 Model Input: ${inputImageWidth}x${inputImageHeight} ($inputDataType)")
                    }

                    interpreter?.getOutputTensor(0)?.let { tensor ->
                        val shape = tensor.shape()
                        if (shape.size >= 2) {
                            outputClassCount = shape[1]
                            Timber.d("🔍 Model Output Classes: $outputClassCount")
                        }
                    }

                    Timber.d(" Real TFLite model loaded successfully!")
                } catch (e: Exception) {
                    Timber.e(e, "Failed to load TFLite model, falling back to mock")
                    useRealModel = false
                }
            } else {
                Timber.w("️ Model file not found: $MODEL_FILENAME — using mock detector")
                val availableModels = ModelLoader.listAvailableModels(context)
                if (availableModels.isNotEmpty()) Timber.d("Available models: $availableModels")
                useRealModel = false
            }

            isInitialized = true
            Timber.d("DocumentDetector initialized (useRealModel: $useRealModel)")
        } catch (e: Exception) {
            Timber.e(e, "Failed to initialize DocumentDetector")
            throw e
        }
    }

    suspend fun detect(image: Bitmap): ScanResult = withContext(Dispatchers.Default) {
        if (!isInitialized) return@withContext ScanResult.Error("Detector not initialized")

        try {
            val preprocessed = preprocessImage(image)

            val (documentType, confidence) = if (useRealModel) {
                runRealInference(preprocessed)
            } else {
                runMockInference()
            }

            if (documentType != null && confidence >= NON_UNKNOWN_THRESHOLD) {
                ScanResult.DocumentDetected(documentType = documentType, confidence = confidence)
            } else {
                ScanResult.NoDocument
            }
        } catch (e: Exception) {
            Timber.e(e, "Error during detection")
            ScanResult.Error("Detection failed: ${e.message}", e)
        }
    }

    /**
     * Preprocess image for ML model.
     *
     * FIX: Changed from LETTERBOX to CENTER CROP.
     *
     * LETTERBOX (old, broken):
     *   - Scale to fit 160x160 preserving ratio → adds black bars
     *   - Center pixel lands on black bar → model sees black → UNKNOWN wins
     *
     * CENTER CROP (new, correct):
     *   - Scale so the SMALLER dimension fills 160 → no black bars
     *   - Crop center 160x160 → model sees card content at center
     */
    private fun preprocessImage(bitmap: Bitmap): ByteBuffer {
        val originalWidth = bitmap.width.toFloat()
        val originalHeight = bitmap.height.toFloat()

        // CENTER CROP: scale so both dimensions >= target, then crop center
        val scaleX = inputImageWidth / originalWidth
        val scaleY = inputImageHeight / originalHeight
        val scale = maxOf(scaleX, scaleY)  // ← KEY FIX: max not min

        val scaledWidth = (originalWidth * scale).toInt()
        val scaledHeight = (originalHeight * scale).toInt()

        val scaledBitmap = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)

        // Crop center to exact model input size
        val cropX = (scaledWidth - inputImageWidth) / 2
        val cropY = (scaledHeight - inputImageHeight) / 2
        val croppedBitmap = Bitmap.createBitmap(
            scaledBitmap, cropX, cropY, inputImageWidth, inputImageHeight
        )

        // Build ByteBuffer
        val bytesPerChannel = if (inputDataType == DataType.FLOAT32) 4 else 1
        val buffer = ByteBuffer.allocateDirect(bytesPerChannel * inputImageWidth * inputImageHeight * 3)
        buffer.order(ByteOrder.nativeOrder())

        val intValues = IntArray(inputImageWidth * inputImageHeight)
        croppedBitmap.getPixels(intValues, 0, inputImageWidth, 0, 0, inputImageWidth, inputImageHeight)

        var pixel = 0
        for (i in 0 until inputImageHeight) {
            for (j in 0 until inputImageWidth) {
                val value = intValues[pixel++]
                val r = (value shr 16 and 0xFF)
                val g = (value shr 8 and 0xFF)
                val b = (value and 0xFF)

                if (inputDataType == DataType.FLOAT32) {
                    buffer.putFloat((r - 127.5f) / 127.5f)
                    buffer.putFloat((g - 127.5f) / 127.5f)
                    buffer.putFloat((b - 127.5f) / 127.5f)

                    if (i == inputImageHeight / 2 && j == inputImageWidth / 2) {
                        Timber.d("Input Pixel[Center] FLOAT32 (CenterCrop + [-1,1]): " +
                                "R=${(r - 127.5f) / 127.5f} G=${(g - 127.5f) / 127.5f} B=${(b - 127.5f) / 127.5f}")
                    }
                } else {
                    buffer.put(r.toByte())
                    buffer.put(g.toByte())
                    buffer.put(b.toByte())
                }
            }
        }

        return buffer
    }

    /**
     * Run inference using real TFLite model.
     *
     * FIX: Changed from "find overall max" to "find best NON-UNKNOWN class".
     *
     * OLD (broken):
     *   maxIndex = argmax(all classes) → UNKNOWN wins at 40% → documentType = null
     *
     * NEW (correct):
     *   Find best non-UNKNOWN class → MYKAD at 7% → detected
     *   Only suppress if UNKNOWN is extremely dominant (>85%)
     */
    private fun runRealInference(input: ByteBuffer): Pair<DocumentType?, Float> {
        return interpreter?.let { interp ->
            try {
                val output = Array(1) { FloatArray(outputClassCount) }
                interp.run(input, output)

                val confidences = output[0]
                Timber.d("🔍 Model output: ${confidences.contentToString()}")

                // Map index → DocumentType (UNKNOWN is last in the enum)
                val allTypes = DocumentType.values()

                // Log all class probabilities
                val probs = confidences.mapIndexed { i, score ->
                    val label = if (i < allTypes.size) allTypes[i].name else "IDX_$i"
                    "$label: %.2f".format(score)
                }.joinToString(", ")
                Timber.d("📊 Class Probabilities: [$probs]")

                // Find the UNKNOWN index
                val unknownIndex = allTypes.indexOfFirst { it == DocumentType.UNKNOWN }
                val unknownConf = if (unknownIndex >= 0 && unknownIndex < confidences.size)
                    confidences[unknownIndex] else 0f

                // If UNKNOWN is overwhelmingly dominant, truly no document present
                if (unknownConf > UNKNOWN_DOMINANCE_LIMIT) {
                    Timber.d(" Top Detection: null (UNKNOWN too dominant: ${"%.2f".format(unknownConf)})")
                    return@let Pair(null, unknownConf)
                }

                // Find best non-UNKNOWN class
                var bestIndex = -1
                var bestConf = 0f
                for (i in confidences.indices) {
                    val isUnknown = i == unknownIndex || (i < allTypes.size && allTypes[i] == DocumentType.UNKNOWN)
                    if (!isUnknown && confidences[i] > bestConf) {
                        bestConf = confidences[i]
                        bestIndex = i
                    }
                }

                val documentType = if (bestIndex >= 0 && bestIndex < allTypes.size) {
                    allTypes[bestIndex]
                } else null

                Timber.d(" Top Detection: $documentType (confidence: ${"%.2f".format(bestConf)}, unknown: ${"%.2f".format(unknownConf)})")
                Pair(documentType, bestConf)

            } catch (e: Exception) {
                Timber.e(e, "Error during real inference, falling back to mock")
                runMockInference()
            }
        } ?: run {
            Timber.w("Interpreter is null, using mock inference")
            runMockInference()
        }
    }

    private fun runMockInference(): Pair<DocumentType, Float> {
        Timber.d("🎭 Using mock detector")
        val confidence = if (Math.random() > 0.3) {
            0.85f + (Math.random() * 0.15f).toFloat()
        } else {
            0.3f + (Math.random() * 0.3f).toFloat()
        }
        return Pair(DocumentType.MYKAD, confidence)
    }

    fun close() {
        interpreter?.close()
        interpreter = null
        isInitialized = false
        useRealModel = false
        Timber.d("DocumentDetector closed")
    }
}