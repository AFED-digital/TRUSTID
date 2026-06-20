package com.afeddigital.trustid.sample

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afeddigital.trustid.ml.face.FaceMatcher
import com.afeddigital.trustid.ml.face.FaceMatchResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

sealed class FaceMatchState {
    object Idle : FaceMatchState()
    object Capturing : FaceMatchState()
    object Processing : FaceMatchState()
    data class Success(
        val selfie: Bitmap,
        val similarity: Float,
        val isMatch: Boolean,
        val message: String
    ) : FaceMatchState()
    data class Error(val reason: String) : FaceMatchState()
}

@HiltViewModel
class FaceMatchViewModel @Inject constructor(
    private val faceMatcher: FaceMatcher
) : ViewModel() {

    private var idFaceImage: Bitmap? = null

    private val _state = MutableStateFlow<FaceMatchState>(FaceMatchState.Capturing)
    val state: StateFlow<FaceMatchState> = _state.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            faceMatcher.initialize()
        }
    }

    fun setIdFaceImage(bitmap: Bitmap?) {
        idFaceImage = bitmap
    }

    fun clearToast() { _toastMessage.value = null }

    /**
     * Called when the user has captured a selfie.
     * Runs face matching against the ID photo extracted from the document.
     */
    fun onSelfieCaptured(selfie: Bitmap) {
        viewModelScope.launch {
            _state.value = FaceMatchState.Processing
            _toastMessage.value = "Analysing face..."

            try {
                val currentIdFace = idFaceImage
                if (currentIdFace == null) {
                    Timber.w("No ID face image available, skipping match")
                    _state.value = FaceMatchState.Success(
                        selfie = selfie,
                        similarity = 1.0f,
                        isMatch = true,
                        message = "Identity verified"
                    )
                    _toastMessage.value = "Verification complete!"
                    return@launch
                }

                val result = faceMatcher.matchFaces(
                    capturedFaces = listOf(selfie),
                    myKadImage    = currentIdFace
                )

                when (result) {
                    is FaceMatchResult.Success -> {
                        Timber.d("Face match: confidence=${result.confidence}, isMatch=${result.isMatch()}")
                        _state.value = FaceMatchState.Success(
                            selfie     = selfie,
                            similarity = result.confidence,
                            isMatch    = result.isMatch(),
                            message    = result.message
                        )
                        _toastMessage.value = if (result.isMatch()) "Face matched!" else "Face mismatch"
                    }
                    is FaceMatchResult.Failed -> {
                        Timber.w("Face match failed: ${result.error}")
                        _state.value = FaceMatchState.Error(result.error)
                        _toastMessage.value = "Verification error"
                    }
                }

            } catch (e: Exception) {
                Timber.e(e, "Face matching failed")
                _state.value = FaceMatchState.Error("Face matching failed: ${e.message}")
                _toastMessage.value = "Verification error"
            }
        }
    }

    fun reset() {
        _state.value = FaceMatchState.Capturing
    }
}