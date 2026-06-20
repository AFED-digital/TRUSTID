package com.afeddigital.trustid.ml.face


import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min


@Singleton
class MyKadFaceExtractor @Inject constructor() {

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(0.1f) // Face must be at least 10% of image
            .build()
        FaceDetection.getClient(options)
    }

    companion object {
        private const val TAG = "MyKadFaceExtractor"

        // MyKad face region (approximate percentages of document)
        private const val FACE_REGION_LEFT = 0.05f    // 5% from left
        private const val FACE_REGION_TOP = 0.15f     // 15% from top
        private const val FACE_REGION_WIDTH = 0.35f   // 35% width
        private const val FACE_REGION_HEIGHT = 0.70f  // 70% height
    }

    /**
     * Extract face bitmap from MyKad document image
     * @param myKadBitmap Full MyKad document image
     * @return Cropped and aligned face bitmap, or null if no face found
     */
    suspend fun extractFaceFromMyKad(myKadBitmap: Bitmap): Bitmap? {
        return try {
            val faceRegionBitmap = cropMyKadFaceRegion(myKadBitmap)

            // Track which bitmap the face was detected from so we use the same one for extraction.
            // Mixing detection source (full image) with extraction source (cropped region) causes
            // bounding box coordinates to be out of range → IllegalArgumentException: width must be > 0.
            val faceInRegion = detectLargestFace(faceRegionBitmap)
            val (face, sourceBitmap) = if (faceInRegion != null) {
                faceInRegion to faceRegionBitmap
            } else {
                detectLargestFace(myKadBitmap) to myKadBitmap
            }

            face?.let { extractAndAlignFace(sourceBitmap, it) }

        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract face from MyKad", e)
            null
        }
    }

    private fun cropMyKadFaceRegion(myKadBitmap: Bitmap): Bitmap {
        val width = myKadBitmap.width
        val height = myKadBitmap.height

        val left = (width * FACE_REGION_LEFT).toInt()
        val top = (height * FACE_REGION_TOP).toInt()
        val regionWidth = (width * FACE_REGION_WIDTH).toInt()
        val regionHeight = (height * FACE_REGION_HEIGHT).toInt()

        return Bitmap.createBitmap(
            myKadBitmap,
            left,
            top,
            min(regionWidth, width - left),
            min(regionHeight, height - top)
        )
    }

    private suspend fun detectLargestFace(bitmap: Bitmap): Face? {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val task: Task<List<Face>> = faceDetector.process(inputImage)
            val faces = Tasks.await(task)

            Log.d(TAG, "Detected ${faces.size} faces in image")

            // Return the largest face (most likely to be the main face)
            faces.maxByOrNull { face ->
                val bounds = face.boundingBox
                bounds.width() * bounds.height()
            }

        } catch (e: Exception) {
            Log.e(TAG, "Face detection failed", e)
            null
        }
    }

    private fun extractAndAlignFace(sourceBitmap: Bitmap, face: Face): Bitmap? {
        return try {
            val bounds = face.boundingBox

            // Expand bounding box slightly for better face capture
            val expansion = 0.2f // 20% expansion
            val expandedBounds = expandBounds(bounds, sourceBitmap, expansion)

            // Extract face region
            val faceBitmap = Bitmap.createBitmap(
                sourceBitmap,
                expandedBounds.left,
                expandedBounds.top,
                expandedBounds.width(),
                expandedBounds.height()
            )

            // TODO: Add face alignment based on landmarks if needed
            // For now, return the cropped face
            Log.d(TAG, "Face extracted: ${faceBitmap.width}x${faceBitmap.height}")
            faceBitmap

        } catch (e: Exception) {
            Log.e(TAG, "Failed to extract face region", e)
            null
        }
    }

    private fun expandBounds(bounds: Rect, bitmap: Bitmap, expansion: Float): Rect {
        val expandX = (bounds.width() * expansion).toInt()
        val expandY = (bounds.height() * expansion).toInt()

        return Rect(
            max(0, bounds.left - expandX),
            max(0, bounds.top - expandY),
            min(bitmap.width, bounds.right + expandX),
            min(bitmap.height, bounds.bottom + expandY)
        )
    }

    /**
     * Extract face region from live camera selfie capture.
     * Full-resolution ImageCapture output (e.g. 3264×2448) must be face-cropped before
     * passing to FaceNet — otherwise the tiny scaled-down face produces a poor embedding
     * that won't match the tightly-cropped MyKad face.
     *
     * Strategy:
     * 1. Downscale to max 1024px on longest side (makes ML Kit detection reliable).
     * 2. Run ML Kit face detection on the scaled image.
     * 3. If a face is found, crop + expand 20% to match MyKad extraction style.
     * 4. Fallback: center-square crop of the top 70% of the image (face is usually there).
     *
     * @param capturedFaceBitmap Full selfie bitmap from ImageCapture
     * @return Cropped face bitmap ready for embedding extraction
     */
    suspend fun processCapturedFace(capturedFaceBitmap: Bitmap): Bitmap {
        Log.d(TAG, "Processing selfie for embedding (${capturedFaceBitmap.width}x${capturedFaceBitmap.height})")

        // Step 1: Downscale so ML Kit can reliably detect the face
        val scaledBitmap = scaleBitmapToMaxDimension(capturedFaceBitmap, 1024)
        Log.d(TAG, "Scaled selfie to ${scaledBitmap.width}x${scaledBitmap.height}")

        // Step 2: Attempt ML Kit face detection on the scaled image
        val face = detectLargestFace(scaledBitmap)
        if (face != null) {
            val cropped = extractAndAlignFace(scaledBitmap, face)
            if (cropped != null) {
                Log.d(TAG, "Selfie face cropped via ML Kit: ${cropped.width}x${cropped.height}")
                return cropped
            }
        }

        // Step 3: Fallback — center crop upper 70% of image (selfie face region heuristic)
        Log.w(TAG, "ML Kit face detection failed on selfie, using center-crop fallback")
        return centerCropSelfie(scaledBitmap)
    }

    private fun scaleBitmapToMaxDimension(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDimension && h <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / maxOf(w, h)
        return Bitmap.createScaledBitmap(bitmap, (w * scale).toInt(), (h * scale).toInt(), true)
    }

    /**
     * Center-crop the selfie to a square covering the upper 70% of the image,
     * which is where the face sits for a typical arm-length selfie.
     */
    private fun centerCropSelfie(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        // Use 70% of the image height so we skip chin/body at the bottom
        val cropH = (h * 0.70f).toInt()
        val cropSize = minOf(w, cropH)
        val left = (w - cropSize) / 2
        val top = 0
        val result = Bitmap.createBitmap(bitmap, left, top, cropSize, cropSize)
        Log.d(TAG, "Selfie center-crop fallback: ${result.width}x${result.height}")
        return result
    }

    fun cleanup() {
        // ML Kit automatically handles cleanup
    }
}
