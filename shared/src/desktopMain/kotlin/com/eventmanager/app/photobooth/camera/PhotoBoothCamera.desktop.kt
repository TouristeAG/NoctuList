package com.eventmanager.app.photobooth.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.hardware.DesktopWebcamSupport
import com.eventmanager.app.platform.hardware.GRAB_TIMEOUT_MS
import com.eventmanager.app.platform.hardware.MacAvfFrameGrabber
import com.eventmanager.app.platform.hardware.MacCameraAccessResult
import com.eventmanager.app.platform.hardware.MacCameraAuthorization
import com.eventmanager.app.platform.hardware.WebcamFrameGrabber
import com.eventmanager.app.platform.hardware.keepLinuxWebcamsAwake
import com.eventmanager.app.platform.hardware.nudgeStuckLinuxCamera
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
import java.awt.image.ComponentSampleModel
import java.awt.image.DataBufferByte
import java.awt.image.DataBufferInt
import java.awt.image.SinglePixelPackedSampleModel
import java.util.concurrent.atomic.AtomicLong

private const val CAPTURE_MAX_EDGE = 2400
private const val CAPTURE_TIMEOUT_MS = 2_000L
private const val NO_FRAME_TIMEOUT_MS = 5_000L
private const val LOG_TAG = "PhotoBooth"
private const val PREVIEW_MIN_INTERVAL_MS = 33L

/**
 * Largest advertised mode up to Full HD (1920x1080). Nothing advertised means 720p, which the driver
 * is then asked for as a custom size. A camera whose modes are all smaller keeps its largest mode.
 *
 * On Linux the native driver freezes on unlisted or oversized modes: only an advertised mode at or
 * below 1280x720 is used, else 640x480.
 */
internal fun choosePhotoResolution(advertised: List<Dimension>, osName: String = ""): Dimension {
    fun area(d: Dimension) = d.width.toLong() * d.height
    if (osName.contains("linux", ignoreCase = true)) {
        return advertised.filter { it.width <= 1280 && it.height <= 720 }.maxByOrNull { area(it) }
            ?: Dimension(640, 480)
    }
    if (advertised.isEmpty()) return Dimension(1280, 720)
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

/**
 * Preview frame (long edge 640 at most, never enlarged) built straight from the image raster by a
 * box average over up to 2x2 samples per output pixel, without a full-size copy. Alpha is forced to 0xFF.
 * Types other than 3-byte BGR and int RGB/ARGB take the slower, always correct `getRGB` path.
 */
internal fun previewFrameFrom(image: BufferedImage): PhotoFrame {
    val w = image.width
    val h = image.height
    val longEdge = maxOf(w, h)
    val outW: Int
    val outH: Int
    if (longEdge <= PHOTOBOOTH_PREVIEW_MAX_EDGE) {
        outW = w
        outH = h
    } else {
        outW = ((w.toLong() * PHOTOBOOTH_PREVIEW_MAX_EDGE * 2 + longEdge) / (2L * longEdge)).toInt().coerceAtLeast(1)
        outH = ((h.toLong() * PHOTOBOOTH_PREVIEW_MAX_EDGE * 2 + longEdge) / (2L * longEdge)).toInt().coerceAtLeast(1)
    }
    val raster = image.raster
    val direct = raster.sampleModelTranslateX == 0 && raster.sampleModelTranslateY == 0
    val data = raster.dataBuffer
    val model = raster.sampleModel
    val out = IntArray(outW * outH)
    val bandsOk = (model as? ComponentSampleModel)?.bandOffsets?.size == 3
    when {
        direct && image.type == BufferedImage.TYPE_3BYTE_BGR && data is DataBufferByte && bandsOk -> {
            val m = model as ComponentSampleModel
            val bands = m.bandOffsets
            val rOff = bands[0]
            val gOff = bands[1]
            val bOff = bands[2]
            val scan = m.scanlineStride
            val pixelStride = m.pixelStride
            val base = data.offset
            val src = data.data
            boxAverage(w, h, outW, outH, out) { x, y ->
                val i = base + y * scan + x * pixelStride
                ((src[i + rOff].toInt() and 0xFF) shl 16) or
                    ((src[i + gOff].toInt() and 0xFF) shl 8) or
                    (src[i + bOff].toInt() and 0xFF)
            }
        }
        direct && (image.type == BufferedImage.TYPE_INT_RGB || image.type == BufferedImage.TYPE_INT_ARGB) &&
            data is DataBufferInt && model is SinglePixelPackedSampleModel -> {
            val src = data.data
            val base = data.offset
            val stride = model.scanlineStride
            boxAverage(w, h, outW, outH, out) { x, y -> src[base + y * stride + x] and 0xFFFFFF }
        }
        else -> {
            val pixels = IntArray(w * h)
            image.getRGB(0, 0, w, h, pixels, 0, w)
            boxAverage(w, h, outW, outH, out) { x, y -> pixels[y * w + x] and 0xFFFFFF }
        }
    }
    return PhotoFrame(outW, outH, out)
}

/** Two sample positions per output pixel along one axis: the start and the middle of its source span. */
private fun samplePositions(sourceSize: Int, outSize: Int): Pair<IntArray, IntArray> {
    val first = IntArray(outSize)
    val second = IntArray(outSize)
    for (o in 0 until outSize) {
        val s0 = (o.toLong() * sourceSize / outSize).toInt()
        val s1 = maxOf(s0 + 1, ((o + 1).toLong() * sourceSize / outSize).toInt())
        first[o] = s0
        second[o] = if (s1 - s0 >= 2) s0 + (s1 - s0) / 2 else s0
    }
    return first to second
}

private inline fun boxAverage(w: Int, h: Int, outW: Int, outH: Int, out: IntArray, rgbAt: (Int, Int) -> Int) {
    val (xa, xb) = samplePositions(w, outW)
    val (ya, yb) = samplePositions(h, outH)
    var k = 0
    for (oy in 0 until outH) {
        val y0 = ya[oy]
        val y1 = yb[oy]
        for (ox in 0 until outW) {
            val x0 = xa[ox]
            val x1 = xb[ox]
            val c0 = rgbAt(x0, y0)
            val c1 = rgbAt(x1, y0)
            val c2 = rgbAt(x0, y1)
            val c3 = rgbAt(x1, y1)
            val r = ((c0 shr 16) and 0xFF) + ((c1 shr 16) and 0xFF) + ((c2 shr 16) and 0xFF) + ((c3 shr 16) and 0xFF)
            val g = ((c0 shr 8) and 0xFF) + ((c1 shr 8) and 0xFF) + ((c2 shr 8) and 0xFF) + ((c3 shr 8) and 0xFF)
            val b = (c0 and 0xFF) + (c1 and 0xFF) + (c2 and 0xFF) + (c3 and 0xFF)
            out[k++] = (0xFF shl 24) or ((r shr 2) shl 16) or ((g shr 2) shl 8) or (b shr 2)
        }
    }
}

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
        _preview.value = null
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
            } catch (e: Exception) {
                AppLogger.w(LOG_TAG, "Booth camera stopped (${e::class.simpleName})")
                _status.value = CameraStatus.UNAVAILABLE
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    webcam?.let { nudgeStuckLinuxCamera(it) }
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
        AppLogger.w(LOG_TAG, "Booth camera could not be opened (${webcams.size} camera(s) listed)")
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
                if (now - lastFrameAtMs >= NO_FRAME_TIMEOUT_MS) {
                    // A stalled camera keeps no picture of whoever stood in front of it last.
                    _preview.value = null
                    _status.value = CameraStatus.UNAVAILABLE
                }
                delay(8)
                continue
            }
            lastFrameAtMs = now
            val due = synchronized(waiters) {
                val ready = waiters.filter { it.afterGrab < grabSeq }
                waiters.removeAll(ready.toSet())
                ready
            }
            if (due.isNotEmpty()) {
                val shot = captureCopyOf(image.toPhotoFrame())
                due.forEach { it.result.complete(shot) }
            }
            if (now - lastPreviewAtMs >= PREVIEW_MIN_INTERVAL_MS) {
                lastPreviewAtMs = now
                _preview.value = previewFrameFrom(image)
            }
            _status.value = CameraStatus.READY
        }
    }
}

private fun openWebcamForPhoto(cam: Webcam) {
    try {
        val osName = System.getProperty("os.name").orEmpty()
        if (osName.contains("linux", ignoreCase = true)) keepLinuxWebcamsAwake()
        applyPhotoResolution(cam, choosePhotoResolution(cam.viewSizes?.toList().orEmpty(), osName), osName)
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

private fun applyPhotoResolution(cam: Webcam, size: Dimension, osName: String) {
    val advertised = cam.viewSizes?.toList().orEmpty()
    if (advertised.any { it.width == size.width && it.height == size.height }) {
        cam.viewSize = size
    } else if (!osName.contains("linux", ignoreCase = true)) {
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

/** On macOS, the camera authorisation as it stands, never asking for it; true on other systems. */
actual fun photoBoothCameraPermissionGranted(platformContext: PlatformContext): Boolean =
    MacCameraAuthorization.alreadyAuthorized()
