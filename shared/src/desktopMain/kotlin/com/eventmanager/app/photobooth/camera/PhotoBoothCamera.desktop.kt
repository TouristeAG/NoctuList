package com.eventmanager.app.photobooth.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.hardware.DesktopWebcamSupport
import com.eventmanager.app.platform.hardware.GRAB_TIMEOUT_MS
import com.eventmanager.app.platform.hardware.MacAvfFrameGrabber
import com.eventmanager.app.platform.hardware.MacCameraAccessResult
import com.eventmanager.app.platform.hardware.MacCameraAuthorization
import com.eventmanager.app.platform.hardware.WebcamFrameGrabber
import com.github.sarxos.webcam.Webcam
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension
import java.awt.image.BufferedImage
import java.util.concurrent.atomic.AtomicLong

private const val CAPTURE_MAX_EDGE = 2400
private const val CAPTURE_TIMEOUT_MS = 2_000L
private const val NO_FRAME_TIMEOUT_MS = 5_000L
private const val PREVIEW_MIN_INTERVAL_MS = 33L

/**
 * Largest advertised mode up to Full HD (1920x1080). Nothing advertised means 720p, which the driver
 * is then asked for as a custom size. A camera whose modes are all smaller keeps its largest mode.
 */
internal fun choosePhotoResolution(advertised: List<Dimension>): Dimension {
    if (advertised.isEmpty()) return Dimension(1280, 720)
    fun area(d: Dimension) = d.width.toLong() * d.height
    val upToFullHd = advertised.filter { it.width <= 1920 && it.height <= 1080 }
    return (upToFullHd.ifEmpty { advertised.sortedBy { area(it) }.take(1) }).maxBy { area(it) }
}

/** Copies the pixels of a camera image into an opaque [PhotoFrame]. */
internal fun BufferedImage.toPhotoFrame(): PhotoFrame {
    val pixels = IntArray(width * height)
    getRGB(0, 0, width, height, pixels, 0, width)
    for (i in pixels.indices) pixels[i] = pixels[i] or (0xFF shl 24)
    return PhotoFrame(width, height, pixels)
}

internal fun previewCopyOf(frame: PhotoFrame): PhotoFrame =
    PhotoFrameOps.scaleToMaxEdge(frame, PHOTOBOOTH_PREVIEW_MAX_EDGE)

internal fun captureCopyOf(frame: PhotoFrame): PhotoFrame =
    PhotoFrameOps.scaleToMaxEdge(frame, CAPTURE_MAX_EDGE)

/** One webcam may be open at a time, and the QR scanner opens the same device: a new loop waits for the old one to close. */
private val deviceOwner = Mutex()

private class CaptureWaiter(val afterGrab: Long, val result: CompletableDeferred<PhotoFrame?> = CompletableDeferred())

internal class DesktopPhotoBoothCamera(private val cameraId: String) : PhotoBoothCameraController {
    private val _status = MutableStateFlow(CameraStatus.OPENING)
    private val _preview = MutableStateFlow<PhotoFrame?>(null)
    override val status: StateFlow<CameraStatus> = _status
    override val preview: StateFlow<PhotoFrame?> = _preview

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val grabsStarted = AtomicLong(0)
    private val waiters = ArrayList<CaptureWaiter>()

    fun start() {
        if (job != null) return
        job = scope.launch { run() }
    }

    /** Stops the loop and closes the device in the background. Returns at once. */
    fun release() {
        job?.cancel()
        synchronized(waiters) { waiters.toList().also { waiters.clear() } }.forEach { it.result.complete(null) }
    }

    override suspend fun capture(): PhotoFrame? {
        val waiter = CaptureWaiter(afterGrab = grabsStarted.get())
        synchronized(waiters) { waiters.add(waiter) }
        val frame = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) { waiter.result.await() }
        synchronized(waiters) { waiters.remove(waiter) }
        return frame
    }

    private suspend fun run() {
        deviceOwner.withLock {
            var webcam: Webcam? = null
            var avf: MacAvfFrameGrabber? = null
            var grabber: WebcamFrameGrabber? = null
            try {
                val readFrame = openDevice(
                    onWebcam = { webcam = it },
                    onAvf = { avf = it },
                ) ?: return@withLock
                val session = WebcamFrameGrabber(readFrame)
                grabber = session
                grabLoop(session)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _status.value = CameraStatus.UNAVAILABLE
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { grabber?.close() }
                    runCatching { webcam?.takeIf { it.isOpen }?.close() }
                    runCatching { avf?.close() }
                }
            }
        }
    }

    /** The opening sequence of the QR scanner, with the photo resolution. Returns null after setting the status. */
    private fun openDevice(onWebcam: (Webcam) -> Unit, onAvf: (MacAvfFrameGrabber) -> Unit): (() -> BufferedImage?)? {
        DesktopWebcamSupport.ensureInitialized()
        val access = MacCameraAuthorization.ensureAccess()
        if (access == MacCameraAccessResult.Denied) {
            _status.value = CameraStatus.DENIED
            return null
        }
        val webcams = runCatching { Webcam.getWebcams() }.getOrDefault(emptyList())
        val cam = webcams.firstOrNull { cameraId.isNotEmpty() && it.name == cameraId } ?: webcams.firstOrNull()
        val nativeOpened = cam != null && runCatching {
            openWebcamForPhoto(cam)
            cam.isOpen
        }.getOrDefault(false)
        if (cam != null && nativeOpened) {
            onWebcam(cam)
            return { cam.image }
        }
        runCatching { cam?.takeIf { it.isOpen }?.close() }
        if (access == MacCameraAccessResult.Authorized) {
            val grabber = MacAvfFrameGrabber()
            if (grabber.start(1920, 1080)) {
                onAvf(grabber)
                return { grabber.grab() }
            }
            grabber.close()
        }
        _status.value = CameraStatus.UNAVAILABLE
        return null
    }

    private suspend fun grabLoop(session: WebcamFrameGrabber) {
        var lastFrameAtMs = System.currentTimeMillis()
        var lastPreviewAtMs = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val grabSeq = grabsStarted.incrementAndGet()
            val image = runInterruptible { session.grab(GRAB_TIMEOUT_MS) }
            currentCoroutineContext().ensureActive()
            val now = System.currentTimeMillis()
            if (image == null) {
                if (now - lastFrameAtMs >= NO_FRAME_TIMEOUT_MS) _status.value = CameraStatus.UNAVAILABLE
                delay(8)
                continue
            }
            lastFrameAtMs = now
            val full by lazy(LazyThreadSafetyMode.NONE) { image.toPhotoFrame() }
            val due = synchronized(waiters) {
                val ready = waiters.filter { it.afterGrab < grabSeq }
                waiters.removeAll(ready.toSet())
                ready
            }
            if (due.isNotEmpty()) {
                val shot = captureCopyOf(full)
                due.forEach { it.result.complete(shot) }
            }
            if (now - lastPreviewAtMs >= PREVIEW_MIN_INTERVAL_MS) {
                lastPreviewAtMs = now
                _preview.value = previewCopyOf(full)
            }
            _status.value = CameraStatus.READY
        }
    }
}

private fun openWebcamForPhoto(cam: Webcam) {
    try {
        applyPhotoResolution(cam, choosePhotoResolution(cam.viewSizes?.toList().orEmpty()))
        if (!cam.isOpen) cam.open()
    } catch (_: Exception) {
        runCatching { if (cam.isOpen) cam.close() }
        val advertised = cam.viewSizes?.toList().orEmpty()
        cam.viewSize = advertised.firstOrNull { it.width == 640 && it.height == 480 }
            ?: advertised.minByOrNull { it.width.toLong() * it.height }
            ?: Dimension(640, 480)
        if (!cam.isOpen) cam.open()
    }
}

private fun applyPhotoResolution(cam: Webcam, size: Dimension) {
    val advertised = cam.viewSizes?.toList().orEmpty()
    if (advertised.any { it.width == size.width && it.height == size.height }) {
        cam.viewSize = size
    } else {
        cam.setCustomViewSizes(size, Dimension(640, 480))
        cam.viewSize = size
    }
}

@Composable
actual fun rememberPhotoBoothCamera(platformContext: PlatformContext, cameraId: String): PhotoBoothCameraController {
    val camera = remember(cameraId) { DesktopPhotoBoothCamera(cameraId) }
    DisposableEffect(camera) {
        camera.start()
        onDispose { camera.release() }
    }
    return camera
}

/** Webcams the driver already knows. Never asks for the macOS authorisation: before it is granted the list may be empty. */
actual fun listPhotoBoothCameras(platformContext: PlatformContext): List<CameraDevice> =
    runCatching {
        DesktopWebcamSupport.ensureInitialized()
        Webcam.getWebcams().map { CameraDevice(id = it.name, label = it.name) }
    }.getOrDefault(emptyList())
