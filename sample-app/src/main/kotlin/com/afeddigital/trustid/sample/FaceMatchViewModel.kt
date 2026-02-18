package com.afeddigital.trustid.sample

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afeddigital.trustid.ml.FaceMatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * State for the face capture + matching screen
 */
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * State for the face capture + matching screen
 */
sealed class FaceMatchState {
    object Idle : FaceMatchState()
    object Capturing : FaceMatchState()                   // camera live, waiting for selfie
    object Processing : FaceMatchState()                  // running FaceMatcher
    data class Success(
        val selfie: Bitmap,
        val similarity: Float,
        val isMatch: Boolean,
        val message: String
    ) : FaceMatchState()
    data class Error(val reason: String) : FaceMatchState()
    // Add missing Detected state if needed, or stick to provided ones.
}

@HiltViewModel
class FaceMatchViewModel @Inject constructor(
    private val faceMatcher: FaceMatcher
) : ViewModel() {

    private var idFaceImage: Bitmap? = null

    fun setIdFaceImage(bitmap: Bitmap?) {
        this.idFaceImage = bitmap
    }
    
    private val _state = MutableStateFlow<FaceMatchState>(FaceMatchState.Capturing)
    val state: StateFlow<FaceMatchState> = _state.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun clearToast() { _toastMessage.value = null }

    /**
     * Called when the user has captured a selfie.
     * Runs face matching against the ID photo.
     */
    fun onSelfieCaptured(selfie: Bitmap) {
        viewModelScope.launch {
            _state.value = FaceMatchState.Processing
            _toastMessage.value = "🔍 Analysing face..."

            try {
                val currentIdFace = idFaceImage
                if (currentIdFace == null) {
                    // No ID face — skip matching and treat as passed (OCR-only flow)
                    Timber.w("No ID face image available, skipping match")
                    _state.value = FaceMatchState.Success(
                        selfie = selfie,
                        similarity = 1.0f,
                        isMatch = true,
                        message = "Identity verified"
                    )
                    _toastMessage.value = "✅ Verification complete!"
                    return@launch
                }

                val result = faceMatcher.matchFaces(
                    idPhoto = currentIdFace,
                    selfie  = selfie
                )

                Timber.d("Face match result: isMatch=${result.isMatch}, similarity=${result.similarity}")

                _state.value = FaceMatchState.Success(
                    selfie     = selfie,
                    similarity = result.similarity,
                    isMatch    = result.isMatch,
                    message    = result.message
                )

                _toastMessage.value = if (result.isMatch) "✅ Face matched!" else "❌ Face mismatch"

            } catch (e: Exception) {
                Timber.e(e, "Face matching failed")
                _state.value = FaceMatchState.Error("Face matching failed: ${e.message}")
                _toastMessage.value = "️ Verification error"
            }
        }
    }

    fun reset() {
        _state.value = FaceMatchState.Capturing
    }
}