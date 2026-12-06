package com.eventmanager.app.photobooth.camera

import androidx.compose.runtime.Composable
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.platform.PlatformContext
import kotlinx.coroutines.flow.StateFlow

enum class CameraStatus { OPENING, READY, DENIED, UNAVAILABLE }

data class CameraDevice(val id: String, val label: String)

/** Long edge of the live preview frames. */
const val PHOTOBOOTH_PREVIEW_MAX_EDGE = 640

/**
 * A live camera for the booth. Frames are upright and never mirrored (mirroring the preview is the
 * screen's job; the saved photo is never mirrored).
 */
interface PhotoBoothCameraController {
    val status: StateFlow<CameraStatus>

    /** Latest preview frame, long edge [PHOTOBOOTH_PREVIEW_MAX_EDGE] at most. Null until the first frame. */
    val preview: StateFlow<PhotoFrame?>

    /**
     * Grabs a frame taken after this call, long edge 2400 at most, or null when the camera is not
     * delivering frames. Safe to call from any coroutine.
     */
    suspend fun capture(): PhotoFrame?
}

/** Opens the camera while the composable is in the composition. An empty [cameraId] means the default camera. */
@Composable
expect fun rememberPhotoBoothCamera(platformContext: PlatformContext, cameraId: String): PhotoBoothCameraController

expect fun listPhotoBoothCameras(platformContext: PlatformContext): List<CameraDevice>

/**
 * The camera shown as selected in the settings, or null when there is nothing to choose (one camera or none).
 * An empty or unknown [storedId] means the default camera, which is the first one.
 */
fun selectedPhotoBoothCamera(cameras: List<CameraDevice>, storedId: String): CameraDevice? =
    if (cameras.size < 2) null else cameras.firstOrNull { it.id == storedId } ?: cameras.first()

/**
 * True when opening the camera will not ask the person for the permission first. Never asks itself: Android checks
 * the camera permission, macOS reads the camera authorisation, other desktops have none. May load a native helper
 * the first time: call it off the main thread.
 */
expect fun photoBoothCameraPermissionGranted(platformContext: PlatformContext): Boolean
