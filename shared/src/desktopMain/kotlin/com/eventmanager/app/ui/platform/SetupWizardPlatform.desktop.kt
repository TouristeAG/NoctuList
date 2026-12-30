package com.eventmanager.app.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.eventmanager.app.platform.DesktopDemoMode
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.hardware.DesktopQrScanResult
import com.eventmanager.app.platform.hardware.DesktopQrScanner
import com.eventmanager.app.platform.hardware.DesktopWebcamQrScanView

@Composable
actual fun SetupQrCamera(
    onPayload: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    DesktopWebcamQrScanView(
        onQrDetected = onPayload,
        onError = { onUnavailable() },
        onCancel = {},
        modifier = modifier,
        showControls = false,
        fill = true,
    )
}

actual fun supportsQrImageImport(): Boolean = true

actual suspend fun importQrFromImage(): QrImageImport =
    when (val result = DesktopQrScanner().scanFromImageFile()) {
        is DesktopQrScanResult.Success -> QrImageImport.Found(result.payload)
        is DesktopQrScanResult.Error -> QrImageImport.Failed(result.message)
        DesktopQrScanResult.NotFound -> QrImageImport.NotFound
        DesktopQrScanResult.Cancelled -> QrImageImport.Cancelled
    }

actual fun supportsSetupDemo(): Boolean = !DesktopDemoMode.active

actual suspend fun startSetupDemo(platformContext: PlatformContext): String? = DesktopDemoMode.start()
