package com.afeddigital.trustid.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Helper to show toast messages
 * Usage: showToast(context, "Message")
 */
object ToastHelper {
    private var currentToast: Toast? = null

    /**
     * Show a toast message
     * Cancels previous toast to avoid queuing
     */
    fun show(context: Context, message: String, duration: Int = Toast.LENGTH_SHORT) {
        // Cancel previous toast to show new one immediately
        currentToast?.cancel()

        currentToast = Toast.makeText(context, message, duration).apply {
            show()
        }
    }

    /**
     * Show a long toast message
     */
    fun showLong(context: Context, message: String) {
        show(context, message, Toast.LENGTH_LONG)
    }
}

/**
 * Composable to show toast on state change
 * Usage:
 *
 * ShowToastOnStateChange(
 *     state = scanState,
 *     onState = { state ->
 *         when (state) {
 *             is ScanState.Detected -> "Document detected!"
 *             is ScanState.Captured -> "Captured successfully!"
 *             else -> null
 *         }
 *     }
 * )
 */
@Composable
fun ShowToastOnStateChange(
    state: Any?,
    onState: (Any?) -> String?
) {
    val context = LocalContext.current

    LaunchedEffect(state) {
        val message = onState(state)
        if (message != null) {
            ToastHelper.show(context, message)
        }
    }
}