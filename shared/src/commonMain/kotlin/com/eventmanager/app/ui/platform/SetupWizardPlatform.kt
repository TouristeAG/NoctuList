package com.eventmanager.app.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.eventmanager.app.platform.PlatformContext

/**
 * The join QR scanner drawn inside the setup page: the same camera view as the app's scanner
 * dialog. [onUnavailable] is called once when there is no camera or no permission.
 */
@Composable
expect fun SetupQrCamera(
    onPayload: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
)

/** True where the setup can read a QR from an image file (desktop). */
expect fun supportsQrImageImport(): Boolean

/** Result of reading a QR from a picked image file. */
sealed interface QrImageImport {
    data class Found(val payload: String) : QrImageImport
    data object NotFound : QrImageImport
    data object Cancelled : QrImageImport
    data class Failed(val message: String) : QrImageImport
}

/** Opens a file picker and decodes the first QR code in the image. */
expect suspend fun importQrFromImage(): QrImageImport

/** True where the setup offers "Try a demo" (desktop only, never Android). */
expect fun supportsSetupDemo(): Boolean

/**
 * Switches this installation to the demo profile (its own data folder and settings, made-up
 * data) and restarts the app. Returns an error message if it could not start.
 */
expect suspend fun startSetupDemo(platformContext: PlatformContext): String?
