package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.NanoIdGenerator
import com.eventmanager.app.photobooth.BoothScreen
import com.eventmanager.app.photobooth.InactivityTimer
import com.eventmanager.app.photobooth.LookRenderer
import com.eventmanager.app.photobooth.PhotoBoothAppearance
import com.eventmanager.app.photobooth.PhotoBoothController
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.photobooth.ResolvedLook
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.photobooth.SessionPhotoStore
import com.eventmanager.app.photobooth.VintageCameras
import com.eventmanager.app.photobooth.camera.rememberPhotoBoothCamera
import com.eventmanager.app.photobooth.resolve
import com.eventmanager.app.platform.PhotoBoothSoundKind
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.playPhotoBoothSound
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeForSpace
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * The look the booth uses. Stage 1 has no admin setting yet: the default period camera. Stage 3 reads the
 * organisation's appearance here and nowhere else.
 */
fun currentPhotoBoothLook(): ResolvedLook = PhotoBoothAppearance.Camera(VintageCameras.DEFAULT_ID).resolve()

private const val INACTIVITY_CHECK_MS = 250L

/**
 * The PhotoBooth space: capture, countdown, developing, result and gallery. The session lives in the view model's
 * [PhotoBoothSessionHolder]; leaving the booth in any way ends it, which deletes its photos from the device.
 */
@Composable
fun PhotoBoothFlow(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    onExit: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val holder = viewModel.photoBoothSessionHolder
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    val look = remember { currentPhotoBoothLook() }
    val modes = remember(look) { PhotoComposer.availableModes(look, PhotoBoothMode.entries.toSet()) }
    val cameraId = remember(settingsManager) { settingsManager.getPhotoBoothCameraId() }
    val camera = rememberPhotoBoothCamera(platformContext, cameraId)
    val currentCamera by rememberUpdatedState(camera)

    // Never the main thread: the controller's sequence and the processing run here, for as long as the booth is open.
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val controller = remember(holder) {
        PhotoBoothController(
            scope = scope,
            session = holder.session,
            capture = { currentCamera.capture() },
            process = { mode, shots -> composeSessionPhoto(mode, shots, look, holder.store) },
            onTick = { left ->
                playPhotoBoothSound(platformContext, if (left == 1) PhotoBoothSoundKind.LAST_TICK else PhotoBoothSoundKind.TICK)
            },
            onShutter = { playPhotoBoothSound(platformContext, PhotoBoothSoundKind.SHUTTER) },
        )
    }
    DisposableEffect(controller) {
        holder.inactivity.touch()
        onDispose {
            controller.endSession()
            scope.cancel()
        }
    }
    val exit: () -> Unit = {
        controller.endSession()
        onExit()
    }

    // The space was turned off, here or on another device.
    val spaces by viewModel.enabledSpaces.collectAsState()
    LaunchedEffect(spaces.photobooth) { if (!spaces.photobooth) exit() }

    KeepScreenAwakeForSpace(KeepAwakeSpace.PhotoBooth)

    val screen by controller.screen.collectAsState()
    val mode by controller.mode.collectAsState()
    val timerSeconds by controller.timerSeconds.collectAsState()
    val error by controller.error.collectAsState()
    val shutterCount by controller.shutterCount.collectAsState()
    val photos by holder.session.photos.collectAsState()
    val selectedIds by holder.session.selectedIds.collectAsState()
    val cameraStatus by camera.status.collectAsState()

    PlatformBackHandler {
        when (screen) {
            BoothScreen.Gallery, is BoothScreen.Result -> controller.backToCapture()
            is BoothScreen.Countdown -> controller.cancelCountdown()
            BoothScreen.Developing -> Unit
            BoothScreen.Capture -> exit()
        }
    }

    val bannerSecondsLeft = rememberInactivityBanner(holder.inactivity, controller)

    // One preview moved between the screens, so its last rendered frame survives a change of screen.
    val preview = remember(camera, look) {
        movableContentOf { modifier: Modifier, previewMode: PhotoBoothMode, frozen: Boolean ->
            val live by camera.preview.collectAsState()
            // The frame shown when the shots were taken, kept still while the photo develops.
            val still = remember { LastValue<PhotoFrame>() }
            if (!frozen && live != null) still.value = live
            PhotoBoothPreview(if (frozen) still.value ?: live else live, look, previewMode, modifier)
        }
    }
    val flash = rememberFlashAlpha(shutterCount)

    PhotoBoothChrome(
        settingsManager = settingsManager,
        bannerSecondsLeft = bannerSecondsLeft,
        error = error,
        onDismissError = controller::clearError,
        flashAlpha = { flash.value },
        modifier = Modifier.pointerInput(holder) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    holder.inactivity.touch()
                }
            }
        },
    ) {
        when (val s = screen) {
            BoothScreen.Capture -> PhotoBoothCaptureScreen(
                look = look,
                cameraStatus = cameraStatus,
                modes = modes,
                mode = mode,
                timerSeconds = timerSeconds,
                onSelectMode = controller::selectMode,
                onSelectTimer = controller::selectTimer,
                onShoot = controller::shoot,
                onBack = exit,
                onOpenSettings = onOpenSettings,
                preview = { preview(it, mode, false) },
            )
            is BoothScreen.Countdown -> PhotoBoothCountdownOverlay(
                countdown = s,
                look = look,
                mode = mode,
                onCancel = controller::cancelCountdown,
                preview = { preview(it, mode, false) },
            )
            BoothScreen.Developing -> PhotoBoothDevelopingScreen(
                look = look,
                mode = mode,
                preview = { preview(it, mode, true) },
            )
            is BoothScreen.Result -> {
                val photo = photos.firstOrNull { it.id == s.photoId }
                if (photo != null) {
                    PhotoBoothResultScreen(
                        photo = photo,
                        onTakeAnother = controller::takeAnother,
                        onSeePhotos = controller::showGallery,
                        onDiscard = { controller.discard(photo.id) },
                    )
                }
            }
            BoothScreen.Gallery -> PhotoBoothGalleryScreen(
                photos = photos,
                selectedIds = selectedIds,
                onToggleSelected = holder.session::toggleSelected,
                onDiscard = controller::discard,
                onTakeMore = controller::backToCapture,
                onFinish = controller::endSession,
                onBack = controller::backToCapture,
            )
        }
    }
}

/**
 * Runs the inactivity timer: it only counts while the session holds a photo and no countdown or developing is
 * under way, ends the session when it runs out, and returns the seconds to show in the last minute (else null).
 */
@Composable
private fun rememberInactivityBanner(timer: InactivityTimer, controller: PhotoBoothController): Int? {
    var secondsLeft by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(timer, controller) {
        while (isActive) {
            val screen = controller.screen.value
            val running = controller.session.photos.value.isNotEmpty() &&
                screen !is BoothScreen.Countdown && screen != BoothScreen.Developing
            if (running) timer.resume() else timer.pause()
            if (running && timer.expired()) {
                controller.endSession()
                secondsLeft = null
            } else {
                val remaining = timer.remainingMs().coerceAtLeast(0)
                secondsLeft = if (running && remaining <= timer.warningMs) ((remaining + 999) / 1000).toInt() else null
            }
            delay(INACTIVITY_CHECK_MS)
        }
    }
    return secondsLeft
}

/**
 * The controller's `process`: prepares each shot with the look, composes the print, encodes it and its thumbnail
 * and saves both in the session folder. Null on any failure; never throws.
 */
internal suspend fun composeSessionPhoto(
    mode: PhotoBoothMode,
    shots: List<PhotoFrame>,
    look: ResolvedLook,
    store: SessionPhotoStore,
    zone: ZoneId = ZoneId.systemDefault(),
): SessionPhoto? = withContext(Dispatchers.Default) {
    try {
        val renderer = LookRenderer(look.look)
        val seed = Random.nextInt()
        val prepared = shots.mapIndexed { i, shot -> PhotoComposer.prepareShot(shot, mode, look, renderer, seed + i) }
        // One instant for the file and for the date stamp printed on it.
        val takenAt = System.currentTimeMillis()
        val print = PhotoComposer.compose(mode, prepared, look, PhotoOverlays(), takenAt, zone)
        val jpeg = PhotoFrameCodec.encodeJpeg(print)
        val thumb = PhotoFrameCodec.encodeJpeg(PhotoFrameOps.scaleToMaxEdge(print, PhotoComposer.THUMB_EDGE))
        val id = NanoIdGenerator.generatePhotoBoothPhotoId()
        val (file, thumbFile) = store.save(id, jpeg, thumb) ?: return@withContext null
        SessionPhoto(id, mode, file, thumbFile, print.width, print.height, takenAt)
    } catch (_: Throwable) {
        null
    }
}
