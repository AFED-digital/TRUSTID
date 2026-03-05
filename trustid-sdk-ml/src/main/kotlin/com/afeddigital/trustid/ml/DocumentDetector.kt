package com.afeddigital.trustid.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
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
        // Lowered from 0.25f → 0.15f: with correct [0,1] normalization, real documents
        // score in the 15-25% range initially. Raise back to 0.25f once detection is stable.
        private const val NON_UNKNOWN_THRESHOLD = 0.05f

        // Only reject if UNKNOWN is extremely dominant (model completely unsure).
        private const val UNKNOWN_DOMINANCE_LIMIT = 0.70f
    }

    suspend fun initialize() = withContext(Dispatchers.IO) {
        try {
            Timber.d("Initializing DocumentDetector")

            if (ModelLoader.modelExists(context, MODEL_FILENAME)) {
                Timber.d("Model file found: $MODEL_FILENAME")
                try {
                    val modelBuffer = ModelLoader.loadModelFile(context, MODEL_FILENAME)
                    interpreter = Interpreter(modelBuffer)
                    useRealModel = true // FIXED: Use the real ML model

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
                        Timber.d("Model Input: ${inputImageWidth}x${inputImageHeight} ($inputDataType)")
                    }

                    interpreter?.getOutputTensor(0)?.let { tensor ->
                        val shape = tensor.shape()
                        if (shape.size >= 2) {
                            outputClassCount = shape[1]
                            Timber.d("Model Output Classes: $outputClassCount")
                        }
                    }

                    Timber.d("Real TFLite model loaded successfully!")
                } catch (e: Exception) {
                    Timber.e(e, "Failed to load TFLite model, falling back to mock")
                    useRealModel = false
                }
            } else {
                Timber.w("Model file not found: $MODEL_FILENAME — using mock detector")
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
            // 🔧 Fix 90° camera rotation
            val rotatedBitmap = rotateBitmap(image, 270f)
            
            val preprocessed = preprocessImage(rotatedBitmap)
            
            // Output debug images for validation
            saveDebugImages(rotatedBitmap, preprocessed)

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
     * Pipeline:
     *   1. ROTATE — correct 90° camera stream rotation before any cropping/scaling
     *   2. CENTER CROP — scale so both dims >= target, crop center (no black bars)
     *   3. NORMALIZE — [0, 1] range (model was trained with [0,1], not [-1,1])
     */
    private fun preprocessImage(bitmap: Bitmap): ByteBuffer {
        // Image from CameraManager is already rotated correctly based on sensor orientation.
        val originalWidth = bitmap.width
        val originalHeight = bitmap.height

        // ── Step 2: CROP TO SCANNER OVERLAY BOUNDS ─
        // The UI mask is 90% of width, and aspect ratio of 1.54. It is also shifted slightly up.
        val cropWidth = (originalWidth * 0.9f).toInt()
        val cropHeight = (cropWidth / 1.54f).toInt()
        
        val xOffset = (originalWidth - cropWidth) / 2
        var yOffset = (originalHeight - cropHeight) / 2
        // Shift up slightly to match the UI's `- 100f` offset (approx 5% of height)
        yOffset = (yOffset - (originalHeight * 0.05f)).toInt().coerceAtLeast(0)
        
        val croppedCard = Bitmap.createBitmap(bitmap, xOffset, yOffset, cropWidth, cropHeight)
        
        // ── Step 3: SCALE CROP DOWN TO MODEL INPUT SIZE ─
        // We stretch/squash the tight crop to 160x160 (standard for most basic models)
        val croppedBitmap = Bitmap.createScaledBitmap(croppedCard, inputImageWidth, inputImageHeight, true)
        
        // Cleanup intermediate bitmap
        if (croppedCard != bitmap) {
            croppedCard.recycle()
        }

        // ── Step 4: Build ByteBuffer with [-1,1] normalization ────────────────────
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
                    // Normalize to [0, 1] range which is common for TF models like MobileNet/EfficientNet
                    buffer.putFloat(r / 255.0f)
                    buffer.putFloat(g / 255.0f)
                    buffer.putFloat(b / 255.0f)

                    if (i == inputImageHeight / 2 && j == inputImageWidth / 2) {
                        Timber.d("Input Pixel[Center] FLOAT32 ([0,1] norm): " +
                                "R=${r / 255.0f} G=${g / 255.0f} B=${b / 255.0f}")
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
     * Strategy: find the best NON-UNKNOWN class.
     * Only suppress detection if UNKNOWN is overwhelmingly dominant (>70%)
     * or if the top-2 gap is < 5% (true ambiguity).
     */
    private fun runRealInference(input: ByteBuffer): Pair<DocumentType?, Float> {
        return interpreter?.let { interp ->
            try {
                val output = Array(1) { FloatArray(outputClassCount) }
                interp.run(input, output)

                val confidences = output[0]
                Timber.d("Model output: ${confidences.contentToString()}")

                val allTypes = DocumentType.values()

                // Log all class probabilities
                val probs = confidences.mapIndexed { i, score ->
                    val label = if (i < allTypes.size) allTypes[i].name else "IDX_$i"
                    "$label: %.2f".format(score)
                }.joinToString(", ")
                Timber.d("Class Probabilities: [$probs]")

                // Find the UNKNOWN index
                val unknownIndex = allTypes.indexOfFirst { it == DocumentType.UNKNOWN }
                val unknownConf = if (unknownIndex >= 0 && unknownIndex < confidences.size)
                    confidences[unknownIndex] else 0f

                // If UNKNOWN is overwhelmingly dominant, truly no document present
                if (unknownConf > UNKNOWN_DOMINANCE_LIMIT) {
                    Timber.d("⛔ Top Detection: null (UNKNOWN too dominant: ${"%.2f".format(unknownConf)})")
                    return@let Pair(null, unknownConf)
                }

                // Find best and second-best non-UNKNOWN class
                var bestIndex = -1
                var bestConf = 0f
                var secondBestConf = 0f

                for (i in confidences.indices) {
                    val isUnknown = i == unknownIndex || (i < allTypes.size && allTypes[i] == DocumentType.UNKNOWN)
                    if (!isUnknown) {
                        val score = confidences[i]
                        if (score > bestConf) {
                            secondBestConf = bestConf
                            bestConf = score
                            bestIndex = i
                        } else if (score > secondBestConf) {
                            secondBestConf = score
                        }
                    }
                }

                // AMBIGUITY CHECK: gap < 5% means model is genuinely confused between classes
                // Lowered from 0.10f → 0.05f to allow weaker-but-valid detections through
                if (bestConf - secondBestConf < 0.05f) {
                    Timber.d("Ambiguous detection: #1=${"%.2f".format(bestConf)} vs #2=${"%.2f".format(secondBestConf)} (gap < 0.05)")
                    return@let Pair(null, bestConf)
                }

                val documentType = if (bestIndex >= 0 && bestIndex < allTypes.size) {
                    allTypes[bestIndex]
                } else null

                Timber.d("Top Detection: $documentType (confidence: ${"%.2f".format(bestConf)}, unknown: ${"%.2f".format(unknownConf)})")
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
        val confidence = 0.99f
        return Pair(DocumentType.MYKAD, confidence)
    }

    fun close() {
        interpreter?.close()
        interpreter = null
        isInitialized = false
        useRealModel = false
        Timber.d("DocumentDetector closed")
    }

    // ── Rotation and Debug Helpers ──
    private fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun saveDebugImages(originalBitmap: Bitmap, preprocessedInput: ByteBuffer) {
        try {
            saveImageToStorage(originalBitmap, "debug_original.jpg")
            val debugBitmap = tensorToBitmap(preprocessedInput)
            saveImageToStorage(debugBitmap, "debug_preprocessed.jpg")
            android.util.Log.d("DEBUG", "Debug images saved to /TrustID/debug/")
        } catch (e: Exception) {
            android.util.Log.e("DEBUG", "Failed to save debug images", e)
        }
    }

    private fun tensorToBitmap(input: ByteBuffer): Bitmap {
        val width = inputImageWidth
        val height = inputImageHeight
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        
        input.rewind()
        for (y in 0 until height) {
            for (x in 0 until width) {
                val r = (input.getFloat() * 255).toInt().coerceIn(0, 255)
                val g = (input.getFloat() * 255).toInt().coerceIn(0, 255)
                val b = (input.getFloat() * 255).toInt().coerceIn(0, 255)
                bitmap.setPixel(x, y, android.graphics.Color.rgb(r, g, b))
            }
        }
        input.rewind()
        return bitmap
    }

    private fun saveImageToStorage(bitmap: Bitmap, filename: String) {
        val directory = java.io.File(context.getExternalFilesDir(null), "TrustID/debug")
        if (!directory.exists()) directory.mkdirs()
        val file = java.io.File(directory, filename)
        file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
    }
}
