package com.afeddigital.trustid.ui.faceverification

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream



class ImageSaver(private val context: Context) {
    suspend fun saveFaceVerificationImages(
        capturedImages: List<ByteArray>,
        userId: String = "user_${System.currentTimeMillis()}"
    ): List<String> = withContext(Dispatchers.IO) {
        val savedPaths = mutableListOf<String>()

        capturedImages.forEachIndexed { index, imageBytes ->
            if (imageBytes.isNotEmpty()) {
                val stepName = when (index) {
                    0 -> "center"
                    1 -> "left_turn"
                    2 -> "right_turn"
                    else -> "step_$index"
                }

                val fileName = "face_verification_${userId}_${stepName}_${System.currentTimeMillis()}.jpg"
                val savedPath = saveImageToStorage(imageBytes, fileName)
                savedPath?.let { savedPaths.add(it) }
            }
        }

        savedPaths
    }

    // Save debug/analysis frames (optional)
    suspend fun saveDebugFrame(
        imageBytes: ByteArray,
        frameId: String = "frame_${System.currentTimeMillis()}"
    ): String? = withContext(Dispatchers.IO) {
        if (imageBytes.isNotEmpty()) {
            val fileName = "debug_${frameId}.jpg"
            saveImageToStorage(imageBytes, fileName, isDebug = true)
        } else null
    }


    private fun saveImageToStorage(
        imageBytes: ByteArray,
        fileName: String,
        isDebug: Boolean = false
    ): String? {
        return try {
            // Create directory
            val directory = if (isDebug) {
                File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "TrustID/Debug")
            } else {
                File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "TrustID/Verification")
            }

            if (!directory.exists()) {
                directory.mkdirs()
            }

            // Save image file
            val imageFile = File(directory, fileName)
            FileOutputStream(imageFile).use { outputStream ->
                outputStream.write(imageBytes)
                outputStream.flush()
            }

            imageFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Convert bitmap to JPEG bytes (if needed)
    fun bitmapToJpegBytes(bitmap: Bitmap, quality: Int = 90): ByteArray {
        val outputStream = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
        return outputStream.toByteArray()
    }

    // Get readable file info
    fun getImageInfo(imagePath: String): ImageInfo? {
        return try {
            val file = File(imagePath)
            if (file.exists()) {
                val bitmap = BitmapFactory.decodeFile(imagePath)
                bitmap?.let {
                    ImageInfo(
                        path = imagePath,
                        sizeBytes = file.length(),
                        width = it.width,
                        height = it.height,
                        name = file.name
                    )
                }
            } else null
        } catch (e: Exception) {
            null
        }
    }
}

data class ImageInfo(
    val path: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val name: String
)


