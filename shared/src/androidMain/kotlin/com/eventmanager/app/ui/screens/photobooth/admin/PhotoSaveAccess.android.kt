package com.eventmanager.app.ui.screens.photobooth.admin

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * From Android 10 an app writes its own pictures through MediaStore without a permission. On Android 8 and 9 the
 * storage permission is asked the first time a photo is saved.
 */
@Composable
internal actual fun rememberPhotoSaveAccess(): PhotoSaveAccess {
    val context = LocalContext.current
    val waiting = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val onResult = waiting[0]
        waiting[0] = null
        onResult?.invoke(granted)
    }
    return remember(context, launcher) {
        PhotoSaveAccess { onResult ->
            val granted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                onResult(true)
            } else {
                waiting[0] = onResult
                launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }
}
