package com.eventmanager.app.ui.platform

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.eventmanager.app.platform.PlatformContext
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView

@Composable
actual fun SetupQrCamera(
    onPayload: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val latestPayload by rememberUpdatedState(onPayload)
    val latestUnavailable by rememberUpdatedState(onUnavailable)
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var barcodeView by remember { mutableStateOf<DecoratedBarcodeView?>(null) }
    var lastText by remember { mutableStateOf<String?>(null) }
    var lastAt by remember { mutableStateOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) latestUnavailable()
    }
    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { barcodeView?.pause() }
            barcodeView = null
        }
    }
    Box(modifier) {
        if (hasPermission) {
            AndroidView(
                factory = { ctx ->
                    DecoratedBarcodeView(ctx).also { view ->
                        barcodeView = view
                        view.setStatusText("")
                        view.decodeContinuous(object : BarcodeCallback {
                            override fun barcodeResult(result: BarcodeResult?) {
                                val raw = result?.text?.trim().orEmpty()
                                if (raw.isBlank()) return
                                val now = SystemClock.elapsedRealtime()
                                if (raw == lastText && now - lastAt < 1500L) return
                                lastText = raw
                                lastAt = now
                                latestPayload(raw)
                            }

                            override fun possibleResultPoints(
                                resultPoints: MutableList<com.google.zxing.ResultPoint>?,
                            ) = Unit
                        })
                        view.resume()
                    }
                },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

actual fun supportsQrImageImport(): Boolean = false

actual suspend fun importQrFromImage(): QrImageImport = QrImageImport.Cancelled

actual fun supportsSetupDemo(): Boolean = false

actual suspend fun startSetupDemo(platformContext: PlatformContext): String? = "Not available on Android"
