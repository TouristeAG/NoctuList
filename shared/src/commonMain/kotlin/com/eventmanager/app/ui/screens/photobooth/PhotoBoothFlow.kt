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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.NanoIdGenerator
import com.eventmanager.app.photobooth.BoothScreen
import com.eventmanager.app.photobooth.LookRenderer
import com.eventmanager.app.photobooth.PhotoBoothAppearance
import com.eventmanager.app.photobooth.PhotoBoothController
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.photobooth.SampleFrameGate
import com.eventmanager.app.photobooth.camera.CameraStatus
import kotlinx.coroutines.flow.combine
import com.eventmanager.app.photobooth.activeAppearance
import com.eventmanager.app.photobooth.camerasOffered
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.photobooth.SessionPhotoStore
import com.eventmanager.app.photobooth.camera.rememberPhotoBoothCamera
import com.eventmanager.app.photobooth.share.LinkMailStrings
import com.eventmanager.app.photobooth.share.PhotoBoothLinkMail
import com.eventmanager.app.photobooth.share.ShareReadiness
import com.eventmanager.app.photobooth.share.buildLinkMailTexts
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_finish
import com.eventmanager.app.resources.photobooth_finish_confirm_body
import com.eventmanager.app.resources.photobooth_finish_confirm_title
import com.eventmanager.app.resources.photobooth_mail_intro
import com.eventmanager.app.resources.photobooth_mail_kept
import com.eventmanager.app.resources.photobooth_mail_subject
import com.eventmanager.app.resources.photobooth_shared_until
import com.eventmanager.app.ui.platform.LocalAppLocale
import org.jetbrains.compose.resources.stringResource
import java.util.Locale
import com.eventmanager.app.photobooth.resolve
import com.eventmanager.app.platform.PhotoBoothSoundKind
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.playPhotoBoothSound
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.screens.cloakroom.CloakroomConfirmDialog
import com.eventmanager.app.ui.components.KeepScreenAwakeForSpace
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The PhotoBooth space: capture, countdown, developing, result, gallery and the retrieval of the selection. The session lives in the view model's
 * [PhotoBoothSessionHolder] and survives this composable leaving the composition. It ends on "Finish", on
 * inactivity, when the group leaves the booth ([onExit]) and when the space is turned off; each deletes its photos.
 */
@Composable
fun PhotoBoothFlow(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    onExit: () -> Unit,
    onOpenSettings: () -> Unit,
    onAdminCheck: (PhotoBoothAuthTarget) -> Unit,
) {
    val holder = viewModel.photoBoothSessionHolder
    // Before anything of the session is drawn: a session that ran out while the booth was away (asleep, in the
    // background, behind the settings) ends here instead of showing its photos; otherwise the 3 minutes restart.
    remember(holder) { holder.arrive() }
    // Back in the foreground: the same check, without counting as a touch.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { holder.checkInactivity() }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) { if (windowFocused) holder.checkInactivity() }
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    // The organisation's settings, live: a change reaches the preview, the next photo, the modes, the sounds, the
    // white screen and the next share without leaving the booth. The look is read here and nowhere else.
    val config by viewModel.photoBoothConfig.collectAsState()
    val currentConfig by rememberUpdatedState(config)
    // The group's own camera when the organisation lets the guests choose; a new session starts without one.
    val chosenCameraId by holder.session.chosenCamera.collectAsState()
    val appearance = activeAppearance(config, chosenCameraId)
    val offeredCameras = remember(config) { camerasOffered(config) }
    var cameraSheetOpen by remember { mutableStateOf(false) }
    // The option switched off while the cards were open: nothing left open to swallow the next Back or come back.
    LaunchedEffect(offeredCameras.isEmpty()) { if (offeredCameras.isEmpty()) cameraSheetOpen = false }
    val look = remember(appearance) { appearance.resolve() }
    val currentAppearance by rememberUpdatedState(appearance)
    val logoPng by viewModel.institutionLogoPng.collectAsState()
    val currentOverlays = rememberPhotoOverlays(config, logoPng, look.darkStrip)
    val modes = remember(look, config.modes) { PhotoComposer.availableModes(look, config.modes).ifEmpty { listOf(PhotoBoothMode.SINGLE) } }
    val cameraId = remember(settingsManager) { settingsManager.getPhotoBoothCameraId() }
    val camera = rememberPhotoBoothCamera(platformContext, cameraId)
    val currentCamera by rememberUpdatedState(camera)
    // The camera cards only draw from a frame of this session taken while the camera is ready: the camera keeps
    // its last frame, which may show the group before.
    val sampleFrames = remember(holder, camera) { SampleFrameGate() }
    var sampleFrameUsable by remember(holder, camera) { mutableStateOf(false) }
    LaunchedEffect(holder, camera) {
        combine(camera.preview, camera.status) { frame, status -> frame to status }.collect { (frame, status) ->
            val epoch = holder.session.epoch
            sampleFrames.onFrame(frame, status == CameraStatus.READY, epoch)
            sampleFrameUsable = sampleFrames.usable(epoch) != null
        }
    }

    // The white screen lights the faces: it is on before the frame is grabbed and fades once the camera returns.
    val fillLight = remember { BoothFillLight() }

    // The scope and the controller are created together, so a controller never holds a cancelled scope. Never the
    // main thread: the controller's sequence and the processing run here, for as long as the booth is composed.
    val (scope, controller) = remember(holder) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope to PhotoBoothController(
            scope = scope,
            session = holder.session,
            capture = { if (currentConfig.fillLight) fillLight.during { currentCamera.capture() } else currentCamera.capture() },
            process = { mode, shots -> composeSessionPhoto(mode, shots, currentAppearance, currentOverlays.value[mode] ?: PhotoOverlays(), holder.store) },
            onTick = { left ->
                if (currentConfig.sound) {
                    playPhotoBoothSound(platformContext, if (left == 1) PhotoBoothSoundKind.LAST_TICK else PhotoBoothSoundKind.TICK)
                }
            },
            onShutter = { if (currentConfig.sound) playPhotoBoothSound(platformContext, PhotoBoothSoundKind.SHUTTER) },
            share = if (viewModel.canSharePhotoBoothPhotos) {
                { epoch, onProgress -> viewModel.sharePhotoBoothSelection(epoch, onProgress) }
            } else {
                null
            },
            // The same look at the clock as on wake: a session that slept or ran out ends before its link shows.
            checkSessionBeforeLink = holder::checkInactivity,
            defaultTimer = { currentConfig.timerSeconds },
        )
    }
    // Leaving the composition (settings, admin check, configuration change) keeps the session and its photos: only
    // what belongs to this composable stops here.
    // A new default timer reaches a booth whose group has not picked one yet.
    LaunchedEffect(controller, config.timerSeconds) { controller.applyDefaultTimer() }
    // "Finish" asked first: the group has photos it never retrieved.
    var confirmFinish by remember { mutableStateOf(false) }
    // Every end of a group, whatever ends it: nothing of theirs stays open or ready for the next one.
    val endGroup: () -> Unit = remember(controller) {
        { cameraSheetOpen = false; sampleFrameUsable = false; confirmFinish = false; controller.endSession() }
    }
    val finish: () -> Unit = { if (controller.finishNeedsConfirmation()) confirmFinish = true else endGroup() }
    DisposableEffect(controller) {
        val endThroughFlow = endGroup
        holder.attachFlow(endThroughFlow)
        onDispose {
            holder.detachFlow(endThroughFlow)
            // A countdown is cancelled without leaving a photo. A photo already developing is finished and joins
            // the session, so the scope outlives it.
            controller.cancelCountdown()
            if (controller.screen.value == BoothScreen.Developing) {
                scope.launch { controller.awaitIdle(); scope.cancel() }
            } else {
                scope.cancel()
            }
        }
    }

    // The real exit: the group presses back on the capture screen. Ends the session.
    val leave: () -> Unit = {
        endGroup()
        onExit()
    }
    val exitLockOn = remember(settingsManager) { settingsManager.isPhotoBoothExitLockEnabled() }
    // With the exit lock on, the admin check is shown by the space, with this booth and its camera gone.
    val requestExit: () -> Unit = { if (exitLockOn) onAdminCheck(PhotoBoothAuthTarget.Exit) else leave() }
    val requestSettings: () -> Unit = { if (exitLockOn) onAdminCheck(PhotoBoothAuthTarget.Settings) else onOpenSettings() }

    KeepScreenAwakeForSpace(KeepAwakeSpace.PhotoBooth)

    val screen by controller.screen.collectAsState()
    val selectedMode by controller.mode.collectAsState()
    // A mode the organisation no longer offers gives way to the first one offered.
    val mode = if (selectedMode in modes) selectedMode else modes.first()
    LaunchedEffect(mode, selectedMode) { if (mode != selectedMode) controller.selectMode(mode) }
    val timerSeconds by controller.timerSeconds.collectAsState()
    val error by controller.error.collectAsState()
    val photos by holder.session.photos.collectAsState()
    val selectedIds by holder.session.selectedIds.collectAsState()
    val cameraStatus by camera.status.collectAsState()
    val shareReadiness by controller.shareReadiness.collectAsState()
    val canShare = viewModel.canSharePhotoBoothPhotos

    // Countdown, developing and an upload stand the inactivity timer still.
    LaunchedEffect(screen) { holder.setBusyFor(screen) }
    LaunchedEffect(screen) { if (screen != BoothScreen.Capture) cameraSheetOpen = false }
    LaunchedEffect(screen) { if (screen != BoothScreen.Gallery) confirmFinish = false }

    // Is sharing in service? Checked when the booth opens, and again when the gallery opens if it was not ready.
    // One check at a time; a failed check leaves the button, and the share then says what is wrong.
    val readinessCheck = remember(controller) { Mutex() }
    suspend fun checkReadiness(onlyIfNotReady: Boolean) = readinessCheck.withLock {
        if (onlyIfNotReady && controller.shareReadiness.value == ShareReadiness.READY) return@withLock
        val result = try {
            viewModel.checkPhotoBoothShareReadiness()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ShareReadiness.UNKNOWN
        }
        controller.setShareReadiness(result)
    }
    if (canShare) {
        LaunchedEffect(controller) { checkReadiness(onlyIfNotReady = false) }
        val inGallery = screen == BoothScreen.Gallery
        LaunchedEffect(controller, inGallery) { if (inGallery) checkReadiness(onlyIfNotReady = true) }
    }

    // The photo shown large in the gallery; back closes it before leaving the gallery.
    var galleryOpenedId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(screen) { if (screen != BoothScreen.Gallery) galleryOpenedId = null }

    PlatformBackHandler {
        when (screen) {
            BoothScreen.Gallery -> if (galleryOpenedId != null) galleryOpenedId = null else controller.backToCapture()
            is BoothScreen.Result -> controller.backToCapture()
            is BoothScreen.Countdown -> controller.cancelCountdown()
            BoothScreen.Developing -> Unit
            BoothScreen.Capture -> if (cameraSheetOpen) cameraSheetOpen = false else requestExit()
            is BoothScreen.Sharing, is BoothScreen.Shared, is BoothScreen.ShareFailed -> controller.backToGallery()
        }
    }

    val bannerSecondsLeft by holder.bannerSecondsLeft.collectAsState()

    // One preview moved between the screens, so its last rendered frame survives a change of screen.
    val preview = remember(camera, look) {
        movableContentOf { modifier: Modifier, previewMode: PhotoBoothMode, frozen: Boolean ->
            val live by camera.preview.collectAsState()
            val group by holder.session.epochs.collectAsState()
            // The frame shown when the shots were taken, kept still while the photo develops.
            val still = remember { LastValue<PhotoFrame>() }
            if (!frozen && live != null) still.value = live
            PhotoBoothPreview(if (frozen) still.value ?: live else live, look, previewMode, modifier, group)
        }
    }
    val flash = rememberFillLightAlpha(fillLight)

    val captureScreen: @Composable () -> Unit = {
        PhotoBoothCaptureScreen(
            look = look,
            cameraStatus = cameraStatus,
            modes = modes,
            mode = mode,
            timerSeconds = timerSeconds,
            onSelectMode = controller::selectMode,
            onSelectTimer = controller::selectTimer,
            onShoot = controller::shoot,
            onBack = requestExit,
            onOpenSettings = requestSettings,
            photoCount = photos.size,
            onOpenGallery = controller::showGallery,
            preview = { preview(it, mode, false) },
            sharingNotPublished = canShare && shareReadiness == ShareReadiness.NOT_PUBLISHED,
            cameraChoice = if (offeredCameras.isEmpty()) null else PhotoBoothCameraChoice(
                cameras = offeredCameras,
                house = config.appearance,
                chosenId = chosenCameraId,
                sheetOpen = cameraSheetOpen,
                onOpenSheet = { cameraSheetOpen = true },
                onCloseSheet = { cameraSheetOpen = false },
                onChoose = holder.session::chooseCamera,
                frameUsable = sampleFrameUsable,
                latestFrame = { sampleFrames.usable(holder.session.epoch) },
            ),
        )
    }
    val galleryScreen: @Composable () -> Unit = {
        PhotoBoothGalleryScreen(
            photos = photos,
            selectedIds = selectedIds,
            openedId = galleryOpenedId,
            onOpenedChange = { galleryOpenedId = it },
            onToggleSelected = holder.session::toggleSelected,
            onDiscard = controller::discard,
            onTakeMore = controller::backToCapture,
            onFinish = finish,
            onBack = controller::backToCapture,
            shareReadiness = if (canShare) shareReadiness else null,
            onRecover = controller::recover,
        )
    }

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
                    holder.touch()
                }
            }
        },
    ) {
        when (val s = screen) {
            BoothScreen.Capture -> captureScreen()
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
                // The session's current list, not only the collected one: the photo is added before the screen
                // changes, so in the normal case it is always there.
                val photo = photos.firstOrNull { it.id == s.photoId }
                    ?: holder.session.photos.value.firstOrNull { it.id == s.photoId }
                if (photo != null) {
                    PhotoBoothResultScreen(
                        photo = photo,
                        onTakeAnother = controller::takeAnother,
                        onSeePhotos = controller::showGallery,
                        onDiscard = { controller.discard(photo.id) },
                    )
                } else {
                    // Discarded or gone: never a blank screen.
                    val hasPhotos = holder.session.photos.value.isNotEmpty()
                    LaunchedEffect(s.photoId) { controller.leaveMissingResult(s.photoId) }
                    if (hasPhotos) galleryScreen() else captureScreen()
                }
            }
            BoothScreen.Gallery -> galleryScreen()
            is BoothScreen.Sharing, is BoothScreen.Shared, is BoothScreen.ShareFailed -> {
                val linkMail = (s as? BoothScreen.Shared)?.let { rememberBoothLinkMail(viewModel, it) }
                PhotoBoothShareScreen(
                    state = s,
                    onAddPhotos = controller::backToGallery,
                    onFinish = endGroup,
                    onRetry = controller::retryShare,
                    onBack = controller::backToGallery,
                    sending = if (s is BoothScreen.Sharing) photos.filter { it.id in selectedIds } else emptyList(),
                    mail = if (s is BoothScreen.Shared && linkMail != null) {
                        { compact ->
                            LinkMailSection(
                                url = s.url,
                                expiresAtMillis = s.expiresAtMillis,
                                linkMail = linkMail,
                                session = holder.session,
                                compact = compact,
                                // Typing is activity too: the session must not run out under the keyboard.
                                onActivity = holder::touch,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }

    if (confirmFinish) {
        CloakroomConfirmDialog(
            title = stringResource(Res.string.photobooth_finish_confirm_title),
            message = stringResource(Res.string.photobooth_finish_confirm_body),
            confirmLabel = stringResource(Res.string.photobooth_finish),
            onConfirm = endGroup,
            onDismiss = { confirmFinish = false },
            destructive = true,
        )
    }
}

/**
 * The e-mail of the link for one [BoothScreen.Shared] screen, with its message in the app's language and the end
 * time written as the screen writes it. Null when this device cannot send at all.
 */
@Composable
private fun rememberBoothLinkMail(viewModel: EventManagerViewModel, shared: BoothScreen.Shared): PhotoBoothLinkMail? {
    val locale = Locale.forLanguageTag(LocalAppLocale.current)
    val zone = remember { ZoneId.systemDefault() }
    val (day, time) = remember(shared.expiresAtMillis, locale, zone) { linkEndParts(shared.expiresAtMillis, locale, zone) }
    val strings = LinkMailStrings(
        subject = stringResource(Res.string.photobooth_mail_subject),
        intro = stringResource(Res.string.photobooth_mail_intro),
        until = stringResource(Res.string.photobooth_shared_until, day, time),
        kept = stringResource(Res.string.photobooth_mail_kept),
    )
    return remember(viewModel, shared.url, strings) {
        viewModel.photoBoothLinkMail { url, _ -> buildLinkMailTexts(strings, url) }
    }
}

private const val PHOTOBOOTH_LOG_TAG = "PhotoBooth"

/** Where the admin check leads when the exit lock is on. */
enum class PhotoBoothAuthTarget { Exit, Settings }

/**
 * The controller's `process`: prepares each shot with the look, composes the print, encodes it and its thumbnail
 * and saves both in the session folder. Null on any failure, logged without path, name or id; throws only
 * [CancellationException].
 */
internal suspend fun composeSessionPhoto(
    mode: PhotoBoothMode,
    shots: List<PhotoFrame>,
    appearance: PhotoBoothAppearance,
    overlays: PhotoOverlays,
    store: SessionPhotoStore,
    zone: ZoneId = ZoneId.systemDefault(),
): SessionPhoto? = withContext(Dispatchers.Default) {
    try {
        val look = appearance.resolve()
        val renderer = LookRenderer(look.look)
        val seed = Random.nextInt()
        val prepared = shots.mapIndexed { i, shot -> PhotoComposer.prepareShot(shot, mode, look, renderer, seed + i) }
        // One instant for the file and for the date stamp printed on it.
        val takenAt = System.currentTimeMillis()
        // The prepared shots are this step's own: nothing else reads them.
        val print = PhotoComposer.compose(mode, prepared, look, overlays, takenAt, zone, shotsAreHandedOver = true)
        val jpeg = PhotoFrameCodec.encodeJpeg(print)
        val thumb = PhotoFrameCodec.encodeJpeg(PhotoFrameOps.scaleToMaxEdge(print, PhotoComposer.THUMB_EDGE))
        val id = NanoIdGenerator.generatePhotoBoothPhotoId()
        val saved = store.save(id, jpeg, thumb)
        if (saved == null) {
            AppLogger.w(PHOTOBOOTH_LOG_TAG, "Session photo could not be saved")
            return@withContext null
        }
        SessionPhoto(id, mode, saved.first, saved.second, print.width, print.height, takenAt, appearance.encode())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        // The kind of failure only: an exception message may carry a path.
        AppLogger.w(PHOTOBOOTH_LOG_TAG, "Session photo could not be composed (${e::class.simpleName})")
        null
    }
}
