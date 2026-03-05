package com.afeddigital.trustid.ml

import android.content.Context
import timber.log.Timber

object ExtractMetadata {
    fun printMetadata(context: Context, filename: String = "optimized_document_classification_model.tflite") {
        try {
            val buffer = ModelLoader.loadModelFile(context, filename)
            
            // Search for TFLite metadata strings directly since the library is giving us trouble
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            val fileContent = String(bytes, Charsets.UTF_8)
            
            Timber.d("===== TFLITE RAW METADATA SCAN =====")
            
            // Just look for the words Min, Max, Mean, Std, Normalization in the raw binary
            val keywords = listOf("min", "max", "mean", "std", "norm", "scale", "zero_point")
            val windowSize = 60
            
            for (keyword in keywords) {
                var index = fileContent.indexOf(keyword, ignoreCase = true)
                while (index >= 0) {
                    val start = kotlin.math.max(0, index - windowSize)
                    val end = kotlin.math.min(fileContent.length, index + windowSize)
                    
                    val snippet = fileContent.substring(start, end).replace(Regex("[^\\x20-\\x7E]"), ".")
                    Timber.d("Found '$keyword': ... $snippet ...")
                    
                    index = fileContent.indexOf(keyword, index + 1, ignoreCase = true)
                }
            }
            Timber.d("===== END METADATA SCAN =====")
        } catch (e: Exception) {
            Timber.e(e, "Error extracting metadata")
        }
    }
}
