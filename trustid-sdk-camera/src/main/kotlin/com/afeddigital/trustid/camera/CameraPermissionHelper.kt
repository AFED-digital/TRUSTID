package com.afeddigital.trustid.camera



import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * Helper for camera permissions
 */
object CameraPermissionHelper {

    const val CAMERA_PERMISSION = Manifest.permission.CAMERA

    /**
     * Check if camera permission is granted
     */
    fun hasPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            CAMERA_PERMISSION
        ) == PackageManager.PERMISSION_GRANTED
    }
}