package com.afeddigital.trustid.camera

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import android.graphics.*
import android.media.Image
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import com.afeddigital.trustid.core.FacePosition
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class FaceDetectionAnalyzer(
    private val onFaceDetected: (FacePosition) -> Unit,
    private val onImageCaptured: ((ByteArray) -> Unit)? = null
) : ImageAnalysis.Analyzer {

    private var lastAnalyzedTimestamp = 0L
    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.1f)
            .enableTracking()
            .build()
    )

    @OptIn(ExperimentalGetImage::class) override fun analyze(imageProxy: ImageProxy) {
        val currentTimestamp = System.currentTimeMillis()
        if (currentTimestamp - lastAnalyzedTimestamp >= 100) { // Analyze every 100ms
            lastAnalyzedTimestamp = currentTimestamp

            val mediaImage = imageProxy.image
            if (mediaImage != null) {
                val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

                faceDetector.process(image)
                    .addOnSuccessListener { faces ->
                        processFaces(faces, imageProxy)
                    }
                    .addOnFailureListener { exception ->
                        // Handle face detection error
                        onFaceDetected(FacePosition()) // Empty position indicates no face
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }
            } else {
                imageProxy.close()
            }
        } else {
            imageProxy.close()
        }
    }

    private fun processFaces(faces: List<Face>, imageProxy: ImageProxy) {
        if (faces.isEmpty()) {
            onFaceDetected(FacePosition())
            return
        }

        // Use the largest/most confident face
        val primaryFace = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }

        primaryFace?.let { face ->
            val imageWidth = imageProxy.width.toFloat()
            val imageHeight = imageProxy.height.toFloat()

            val boundingBox = face.boundingBox

            // Normalize coordinates to 0-1 range
            val normalizedX = boundingBox.left / imageWidth
            val normalizedY = boundingBox.top / imageHeight
            val normalizedWidth = boundingBox.width() / imageWidth
            val normalizedHeight = boundingBox.height() / imageHeight

            // Calculate confidence based on face size and position
            val faceArea = normalizedWidth * normalizedHeight
            
            // Much looser area check: anything between 5% and 40% of the screen is fine.
            // If it's within that range, give it perfect area score.
            val areaConfidence = if (faceArea in 0.05f..0.40f) {
                1.0f
            } else {
                // Decay confidence outside the ideal range, but remain somewhat forgiving
                val idealArea = 0.15f
                max(0f, 1f - abs(faceArea - idealArea) * 2f)
            }

            // Center bias: check if center of the face is roughly in the center of the frame
            val faceCenterX = normalizedX + normalizedWidth / 2
            val faceCenterY = normalizedY + normalizedHeight / 2
            
            // X center is 0.5, Y center is shifted slightly up to 0.45 
            val distanceX = abs(faceCenterX - 0.5f)
            val distanceY = abs(faceCenterY - 0.45f)
            
            // Perfect score if within central 30% of the screen, drop off slowly
            val centerConfidence = if (distanceX < 0.15f && distanceY < 0.15f) {
                1.0f
            } else {
                val distance = kotlin.math.sqrt((distanceX * distanceX + distanceY * distanceY).toDouble()).toFloat()
                max(0f, 1f - (distance * 1.5f))
            }

            // Weight area and center equally. 
            val overallConfidence = (areaConfidence * 0.5f + centerConfidence * 0.5f).coerceIn(0f, 1f)

            // Debug logging to help troubleshoot positioning issues
            android.util.Log.d("FaceDetection", "Area: ${"%.2f".format(faceArea)} (Conf: ${"%.2f".format(areaConfidence)}) | CenterDist: ${"%.2f".format(distanceX)},${"%.2f".format(distanceY)} (Conf: ${"%.2f".format(centerConfidence)}) -> TOTAL: ${"%.2f".format(overallConfidence)}")

            val facePosition = FacePosition(
                x = normalizedX,
                y = normalizedY,
                width = normalizedWidth,
                height = normalizedHeight,
                confidence = overallConfidence,
                yaw = face.headEulerAngleY, // Left/right rotation
                pitch = face.headEulerAngleX, // Up/down rotation
                roll = face.headEulerAngleZ  // Tilt rotation
            )

            onFaceDetected(facePosition)
        } ?: onFaceDetected(FacePosition())
    }

    fun captureImage(imageProxy: ImageProxy): ByteArray {
        return when (imageProxy.format) {
            ImageFormat.YUV_420_888 -> yuvToJpeg(imageProxy)
            else -> {
                // Fallback: convert to bitmap and then to JPEG
                val bitmap = imageProxyToBitmap(imageProxy)
                bitmapToJpeg(bitmap)
            }
        }
    }

    private fun yuvToJpeg(imageProxy: ImageProxy): ByteArray {
        val yBuffer = imageProxy.planes[0].buffer
        val uBuffer = imageProxy.planes[1].buffer
        val vBuffer = imageProxy.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)

        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, imageProxy.width, imageProxy.height, null)
        val outputStream = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, imageProxy.width, imageProxy.height), 90, outputStream)

        return outputStream.toByteArray()
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap {
        val buffer = imageProxy.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    private fun bitmapToJpeg(bitmap: Bitmap): ByteArray {
        val outputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, outputStream)
        return outputStream.toByteArray()
    }
}