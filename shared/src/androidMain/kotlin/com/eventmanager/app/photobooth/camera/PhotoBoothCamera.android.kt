package com.eventmanager.app.photobooth.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.decodedSize
import com.eventmanager.app.platform.PlatformContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

private const val CAPTURE_MAX_EDGE = 2400
private const val CAPTURE_TIMEOUT_MS = 5_000L
private const val NO_FRAME_TIMEOUT_MS = 5_000L
private const val WATCHDOG_PERIOD_MS = 1_000L
private const val FRAME_CAPTURE_WIDTH = 1920
private const val FRAME_CAPTURE_HEIGHT = 1440
private const val FRONT = "front"
private const val BACK = "back"

/**
 * Lenses whose still capture failed while their frames kept coming. On some devices (a Shield Tablet on Android 8.1,
 * a USB webcam on a TV box) asking for a still does worse than fail: it leaves the system's camera service blocked
 * until a restart, for every app. So the failure is written down on the device and the still is never asked again:
 * the photos of that lens are taken from the frames.
 */
private const val FRAME_CAPTURE_PREFS = "photobooth_camera"
private const val FRAME_CAPTURE_KEY = "frames_"

private fun framesOnly(context: Context, lens: String): Boolean =
    runCatching { context.getSharedPreferences(FRAME_CAPTURE_PREFS, Context.MODE_PRIVATE).getBoolean(FRAME_CAPTURE_KEY + lens, false) }
        .getOrDefault(false)

// Written at once (commit): the app may be closed right after a camera that stopped answering.
private fun rememberFramesOnly(context: Context, lens: String) {
    runCatching { context.getSharedPreferences(FRAME_CAPTURE_PREFS, Context.MODE_PRIVATE).edit().putBoolean(FRAME_CAPTURE_KEY + lens, true).commit() }
}

private fun forgetFramesOnly(context: Context, lens: String) {
    runCatching { context.getSharedPreferences(FRAME_CAPTURE_PREFS, Context.MODE_PRIVATE).edit().remove(FRAME_CAPTURE_KEY + lens).apply() }
}

/** Before Android 9 the camera drivers of tablets are too often broken on stills: there, photos come from the frames. */
private val oldCameraStack: Boolean = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P

/**
 * Preview frame from one RGBA_8888 plane: rows may be padded ([rowStride]) and pixels spaced
 * ([pixelStride]). Rotates clockwise by [rotationDegrees] (0, 90, 180 or 270) and shrinks so the long
 * edge is [maxEdge] at most, sampling the nearest source pixel, in a single pass
 * into the returned frame. Alpha is forced to 0xFF.
 */
internal fun previewFrameFromRgba(
    buffer: ByteBuffer,
    rowStride: Int,
    pixelStride: Int,
    left: Int,
    top: Int,
    width: Int,
    height: Int,
    rotationDegrees: Int,
    maxEdge: Int = PHOTOBOOTH_PREVIEW_MAX_EDGE,
): PhotoFrame {
    val quarterTurn = rotationDegrees == 90 || rotationDegrees == 270
    val rotatedW = if (quarterTurn) height else width
    val rotatedH = if (quarterTurn) width else height
    val (outW, outH) = decodedSize(rotatedW, rotatedH, maxEdge)
    val out = IntArray(outW * outH)
    var k = 0
    for (oy in 0 until outH) {
        val ry = ((oy * 2L + 1) * rotatedH / (2L * outH)).toInt()
        for (ox in 0 until outW) {
            val rx = ((ox * 2L + 1) * rotatedW / (2L * outW)).toInt()
            val sx: Int
            val sy: Int
            when (rotationDegrees) {
                90 -> { sx = ry; sy = height - 1 - rx }
                180 -> { sx = width - 1 - rx; sy = height - 1 - ry }
                270 -> { sx = width - 1 - ry; sy = rx }
                else -> { sx = rx; sy = ry }
            }
            val i = (top + sy) * rowStride + (left + sx) * pixelStride
            val r = buffer.get(i).toInt() and 0xFF
            val g = buffer.get(i + 1).toInt() and 0xFF
            val b = buffer.get(i + 2).toInt() and 0xFF
            out[k++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    return PhotoFrame(outW, outH, out)
}

private fun ImageProxy.toPreviewFrame(maxEdge: Int = PHOTOBOOTH_PREVIEW_MAX_EDGE): PhotoFrame {
    val plane = planes[0]
    val crop = cropRect
    return previewFrameFromRgba(
        buffer = plane.buffer,
        rowStride = plane.rowStride,
        pixelStride = plane.pixelStride,
        left = crop.left,
        top = crop.top,
        width = crop.width(),
        height = crop.height(),
        rotationDegrees = imageInfo.rotationDegrees,
        maxEdge = maxEdge,
    )
}

/** The bytes of an in-memory JPEG capture, or null for any other format. Does not close the image. */
private fun ImageProxy.jpegBytes(): ByteArray? {
    if (format != ImageFormat.JPEG) return null
    val buffer = planes[0].buffer
    buffer.rewind()
    return ByteArray(buffer.remaining()).also { buffer.get(it) }
}

private fun displayRotation(context: Context): Int =
    runCatching {
        val displays = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        displays.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
    }.getOrNull() ?: Surface.ROTATION_0

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * CameraX camera of the booth. [start], [markDenied] and [release] run on the main thread; frames are
 * converted on a single background thread owned by this controller.
 */
internal class AndroidPhotoBoothCamera(
    context: Context,
    private val cameraId: String,
) : PhotoBoothCameraController {
    private val appContext = context.applicationContext
    private val _status = MutableStateFlow(CameraStatus.OPENING)
    private val _preview = MutableStateFlow<PhotoFrame?>(null)
    override val status: StateFlow<CameraStatus> = _status
    override val preview: StateFlow<PhotoFrame?> = _preview

    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val pending = HashSet<CompletableDeferred<ByteArray?>>()

    // Photos taken from the frames instead of a still capture: see [framesOnly].
    @Volatile private var frameCapture = false
    private val frameRequest = AtomicReference<CompletableDeferred<PhotoFrame?>?>(null)
    private var boundOwner: LifecycleOwner? = null
    private var boundSelector: CameraSelector? = null

    @Volatile private var released = false
    private var started = false
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    @Volatile private var imageCapture: ImageCapture? = null
    @Volatile private var lastFrameAtMs = 0L
    private var lifecycle: Lifecycle? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // Like the desktop camera: no frame for 5 s while the booth is in the foreground means the camera stalled, and
    // the shutter must not stay enabled over a frozen preview. Frames coming back make it READY again.
    private val watchdog = object : Runnable {
        override fun run() {
            if (released) return
            val inForeground = lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true
            if (inForeground && _status.value == CameraStatus.READY &&
                SystemClock.elapsedRealtime() - lastFrameAtMs >= NO_FRAME_TIMEOUT_MS
            ) {
                // A stalled camera keeps no picture of whoever stood in front of it last.
                _preview.value = null
                _status.value = CameraStatus.UNAVAILABLE
            }
            mainHandler.postDelayed(this, WATCHDOG_PERIOD_MS)
        }
    }

    // Frames stop while the app is in the background: back in the foreground, the camera gets its 5 s again. The
    // last frame goes when the app stops (screen off, another app): after a wake it would show whoever stood there.
    private val foregroundObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> lastFrameAtMs = SystemClock.elapsedRealtime()
            Lifecycle.Event.ON_STOP -> _preview.value = null
            else -> Unit
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY || released) return
            val rotation = displayRotation(appContext)
            analysis?.targetRotation = rotation
            imageCapture?.targetRotation = rotation
        }
    }

    fun markDenied() {
        if (!started && !released) _status.value = CameraStatus.DENIED
    }

    fun start(lifecycleOwner: LifecycleOwner) {
        if (started || released) return
        started = true
        _status.value = CameraStatus.OPENING
        val future = runCatching { ProcessCameraProvider.getInstance(appContext) }.getOrNull()
        if (future == null) {
            _status.value = CameraStatus.UNAVAILABLE
            return
        }
        future.addListener({
            val cameraProvider = runCatching { future.get() }.getOrNull()
            if (cameraProvider == null) {
                if (!released) _status.value = CameraStatus.UNAVAILABLE
            } else {
                bind(cameraProvider, lifecycleOwner)
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun bind(cameraProvider: ProcessCameraProvider, lifecycleOwner: LifecycleOwner) {
        if (released) return
        val selector = chooseLens(cameraProvider)
        if (selector == null) {
            _status.value = CameraStatus.UNAVAILABLE
            return
        }
        boundOwner = lifecycleOwner
        boundSelector = selector
        frameCapture = oldCameraStack || framesOnly(appContext, cameraId) || isExternalCamera(cameraProvider, selector)
        if (!bindUseCases(cameraProvider, lifecycleOwner, selector)) {
            _status.value = CameraStatus.UNAVAILABLE
            return
        }
        provider = cameraProvider
        lastFrameAtMs = SystemClock.elapsedRealtime()
        lifecycle = lifecycleOwner.lifecycle.also { it.addObserver(foregroundObserver) }
        mainHandler.postDelayed(watchdog, WATCHDOG_PERIOD_MS)
        val displays = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        displays?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
    }

    /**
     * Binds the frames and, unless photos are taken from the frames, the still capture. Then the frames are asked
     * large enough to be photos. False when the camera refuses.
     */
    private fun bindUseCases(cameraProvider: ProcessCameraProvider, lifecycleOwner: LifecycleOwner, selector: CameraSelector): Boolean {
        val rotation = displayRotation(appContext)
        val frameSize = if (frameCapture) Size(FRAME_CAPTURE_WIDTH, FRAME_CAPTURE_HEIGHT) else Size(640, 480)
        val analysisUseCase = ImageAnalysis.Builder()
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(frameSize, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build()
            )
            .setTargetRotation(rotation)
            .build()
        // In-memory captures are never mirrored by CameraX, front lens included.
        // About the size the photo is made at (2400 px long edge), 4:3: the decode never has to bring a 12 MP
        // JPEG down, which a tablet's heap may not afford with four shots in memory.
        val captureUseCase = if (frameCapture) null else ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(2400, 1800), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    )
                    .build()
            )
            .setTargetRotation(rotation)
            .build()
        analysisUseCase.setAnalyzer(analysisExecutor, ::analyze)
        try {
            if (captureUseCase == null) {
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, analysisUseCase)
            } else {
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, analysisUseCase, captureUseCase)
            }
        } catch (_: Exception) {
            analysisUseCase.clearAnalyzer()
            return false
        }
        analysis = analysisUseCase
        imageCapture = captureUseCase
        return true
    }

    /** A USB camera: its still capture is often broken while its frames are fine, so photos come from the frames. */
    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
    private fun isExternalCamera(cameraProvider: ProcessCameraProvider, selector: CameraSelector): Boolean =
        runCatching {
            val info = selector.filter(cameraProvider.availableCameraInfos).firstOrNull() ?: return false
            Camera2CameraInfo.from(info).getCameraCharacteristic(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL) ==
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL
        }.getOrDefault(false)

    /**
     * After a still capture that failed while frames kept coming: from now on photos are taken from the frames, asked
     * larger. Main thread. False when the camera could not be bound again.
     */
    private fun switchToFrameCapture(): Boolean {
        if (released) return false
        if (frameCapture) return true
        val cameraProvider = provider ?: return false
        val owner = boundOwner ?: return false
        val selector = boundSelector ?: return false
        analysis?.clearAnalyzer()
        val useCases = listOfNotNull(analysis, imageCapture)
        if (useCases.isNotEmpty()) runCatching { cameraProvider.unbind(*useCases.toTypedArray()) }
        analysis = null
        imageCapture = null
        frameCapture = true
        lastFrameAtMs = SystemClock.elapsedRealtime()
        if (!bindUseCases(cameraProvider, owner, selector)) {
            _preview.value = null
            _status.value = CameraStatus.UNAVAILABLE
            return false
        }
        return true
    }

    /** The requested lens, else the other one. Empty or unknown ids ask for the front lens. */
    private fun chooseLens(cameraProvider: ProcessCameraProvider): CameraSelector? {
        val preferred = if (cameraId == BACK) {
            listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
        } else {
            listOf(CameraSelector.DEFAULT_FRONT_CAMERA, CameraSelector.DEFAULT_BACK_CAMERA)
        }
        return preferred.firstOrNull { runCatching { cameraProvider.hasCamera(it) }.getOrDefault(false) }
    }

    private fun analyze(image: ImageProxy) {
        try {
            if (released) return
            frameRequest.getAndSet(null)?.let { request ->
                val full = try {
                    image.toPreviewFrame(CAPTURE_MAX_EDGE)
                } catch (_: Exception) {
                    null
                } catch (_: OutOfMemoryError) {
                    null
                }
                request.complete(full)
            }
            val frame = image.toPreviewFrame()
            if (released) return
            lastFrameAtMs = SystemClock.elapsedRealtime()
            _preview.value = frame
            _status.value = CameraStatus.READY
        } catch (_: Exception) {
            // A malformed frame is skipped; the next one replaces it.
        } catch (_: OutOfMemoryError) {
            // A tight heap (a photo developing) drops a preview frame instead of ending the app.
        } finally {
            image.close()
        }
    }

    override suspend fun capture(): PhotoFrame? {
        if (!frameCapture) {
            // Written down before the still is asked and erased when it comes: a still that blocks the camera for good
            // (the app is then closed or the device restarted) is not asked a second time.
            withContext(Dispatchers.IO) { rememberFramesOnly(appContext, cameraId) }
            val bytes = captureStill()
            if (bytes != null) {
                withContext(Dispatchers.IO) { forgetFramesOnly(appContext, cameraId) }
                // The JPEG's EXIF orientation, applied by the codec, makes the photo upright.
                return withContext(Dispatchers.Default) { PhotoFrameCodec.decode(bytes, CAPTURE_MAX_EDGE) }
            }
            // No still although the preview runs (some USB cameras): the photo is taken from the frames, this time
            // and the next ones. A camera whose frames stopped too is simply not available.
            val framesRun = SystemClock.elapsedRealtime() - lastFrameAtMs < NO_FRAME_TIMEOUT_MS
            if (released || !framesRun) return null
            if (!withContext(Dispatchers.Main) { switchToFrameCapture() }) return null
        }
        return captureFrame()
    }

    private suspend fun captureStill(): ByteArray? {
        val request = CompletableDeferred<ByteArray?>()
        synchronized(pending) {
            if (released) return null
            pending.add(request)
        }
        try {
            return withTimeoutOrNull(CAPTURE_TIMEOUT_MS) {
                withContext(Dispatchers.Main) {
                    val useCase = imageCapture
                    if (useCase == null || released) {
                        request.complete(null)
                    } else {
                        takePicture(useCase, request)
                    }
                }
                request.await()
            }
        } finally {
            synchronized(pending) { pending.remove(request) }
        }
    }

    /** The next frame of the camera, at the size it arrives (2400 px at most), upright like the preview. */
    private suspend fun captureFrame(): PhotoFrame? {
        if (released) return null
        val request = CompletableDeferred<PhotoFrame?>()
        frameRequest.getAndSet(request)?.complete(null)
        try {
            return withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { request.await() }
        } finally {
            frameRequest.compareAndSet(request, null)
        }
    }

    private fun takePicture(useCase: ImageCapture, request: CompletableDeferred<ByteArray?>) {
        try {
            // Direct executor: the callback always runs, so every image is closed even after release.
            useCase.takePicture(Executor(Runnable::run), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bytes = try {
                        image.jpegBytes()
                    } catch (_: Exception) {
                        null
                    } catch (_: OutOfMemoryError) {
                        null
                    } finally {
                        image.close()
                    }
                    request.complete(bytes)
                }

                override fun onError(exception: ImageCaptureException) {
                    request.complete(null)
                }
            })
        } catch (_: Exception) {
            request.complete(null)
        }
    }

    /** Stops the camera and resolves pending captures to null. Unbinds only this controller's use cases. */
    fun release() {
        if (released) return
        released = true
        synchronized(pending) { pending.toList().also { pending.clear() } }.forEach { it.complete(null) }
        frameRequest.getAndSet(null)?.complete(null)
        boundOwner = null
        boundSelector = null
        (appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
            ?.unregisterDisplayListener(displayListener)
        mainHandler.removeCallbacks(watchdog)
        lifecycle?.removeObserver(foregroundObserver)
        lifecycle = null
        analysis?.clearAnalyzer()
        _preview.value = null
        val useCases = listOfNotNull(analysis, imageCapture)
        if (useCases.isNotEmpty()) runCatching { provider?.unbind(*useCases.toTypedArray()) }
        analysis = null
        imageCapture = null
        provider = null
        analysisExecutor.shutdown()
    }
}

@Composable
actual fun rememberPhotoBoothCamera(platformContext: PlatformContext, cameraId: String): PhotoBoothCameraController {
    val context = platformContext.androidContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val camera = remember(cameraId, lifecycleOwner) { AndroidPhotoBoothCamera(context, cameraId) }
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        granted = isGranted
        if (!isGranted) camera.markDenied()
    }

    DisposableEffect(camera) {
        onDispose { camera.release() }
    }
    LaunchedEffect(camera, granted) {
        if (granted) camera.start(lifecycleOwner) else permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    // Permission granted later (from the system settings) while the booth stays open.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !granted && hasCameraPermission(context)) granted = true
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return camera
}

/**
 * Front and back lenses, read from the camera2 service (quick, no permission needed, never opens a
 * camera). Only lenses CameraX can use (backward compatible) are listed.
 */
actual fun listPhotoBoothCameras(platformContext: PlatformContext): List<CameraDevice> =
    runCatching {
        val manager = platformContext.androidContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val facings = manager.cameraIdList.mapNotNull { id ->
            val characteristics = manager.getCameraCharacteristics(id)
            val capabilities = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            val usable = capabilities?.contains(
                CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE
            ) ?: false
            if (usable) characteristics.get(CameraCharacteristics.LENS_FACING) else null
        }.toSet()
        buildList {
            if (CameraMetadata.LENS_FACING_FRONT in facings) add(CameraDevice(FRONT, "Front camera"))
            if (CameraMetadata.LENS_FACING_BACK in facings) add(CameraDevice(BACK, "Back camera"))
        }
    }.getOrDefault(emptyList())

actual fun photoBoothCameraPermissionGranted(platformContext: PlatformContext): Boolean =
    hasCameraPermission(platformContext.androidContext)
