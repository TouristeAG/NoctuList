package com.eventmanager.app.ui.screens.photobooth.admin

import com.eventmanager.app.resources.photobooth_appearance_unsaved_title
import com.eventmanager.app.ui.screens.cloakroom.CloakroomConfirmDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.photobooth.FilmLook
import com.eventmanager.app.photobooth.camera.photoBoothCameraPermissionGranted
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.photobooth.AppearanceDraft
import com.eventmanager.app.photobooth.LookRenderer
import com.eventmanager.app.photobooth.PhotoBoothAppearance
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoBoothBlankFrame
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.photobooth.ResolvedLook
import com.eventmanager.app.photobooth.VintageCameras
import com.eventmanager.app.photobooth.camera.CameraStatus
import com.eventmanager.app.photobooth.camera.rememberPhotoBoothCamera
import com.eventmanager.app.photobooth.cameraYearLabel
import com.eventmanager.app.photobooth.resolve
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.photobooth_appearance_caption
import com.eventmanager.app.resources.photobooth_appearance_caption_hint
import com.eventmanager.app.resources.photobooth_appearance_leave
import com.eventmanager.app.resources.photobooth_appearance_live_camera
import com.eventmanager.app.resources.photobooth_appearance_logo
import com.eventmanager.app.resources.photobooth_appearance_logo_missing
import com.eventmanager.app.resources.photobooth_appearance_none_text
import com.eventmanager.app.resources.photobooth_appearance_prints
import com.eventmanager.app.resources.photobooth_appearance_public_cameras
import com.eventmanager.app.resources.photobooth_appearance_public_choice
import com.eventmanager.app.resources.photobooth_appearance_sample
import com.eventmanager.app.resources.photobooth_appearance_tab_manual
import com.eventmanager.app.resources.photobooth_appearance_tab_museum
import com.eventmanager.app.resources.photobooth_appearance_tab_none
import com.eventmanager.app.resources.photobooth_appearance_title
import com.eventmanager.app.resources.photobooth_appearance_unsaved
import com.eventmanager.app.resources.save
import com.eventmanager.app.resources.sync_read_only_notice
import com.eventmanager.app.ui.components.settings.SettingsBlock
import com.eventmanager.app.ui.components.settings.SettingsDivider
import com.eventmanager.app.ui.components.settings.SettingsKitDefaults
import com.eventmanager.app.ui.components.settings.SettingsSwitchRow
import com.eventmanager.app.ui.screens.photobooth.labelRes
import com.eventmanager.app.ui.screens.photobooth.photoOverlaysFor
import com.eventmanager.app.ui.utils.getResponsivePadding
import com.eventmanager.app.ui.utils.getResponsiveSpacing
import com.eventmanager.app.ui.utils.getResponsiveTypography
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** A live camera for the preview: reports its frames and its state while it is in the composition. */
internal typealias AppearanceLiveCamera = @Composable (onFrame: (PhotoFrame?) -> Unit, onStatus: (CameraStatus) -> Unit) -> Unit

/** Long edge of the source picture the preview starts from. */
private const val PREVIEW_SOURCE_EDGE = 640

/** Long edge of the preview print, enough for a sharp picture on a large window. */
private const val PREVIEW_PRINT_EDGE = 1100

/** At most thirty camera frames a second reach the preview; while one print is made only the newest frame waits. */
private const val LIVE_FRAME_INTERVAL_NANOS = 33_000_000L

/** How often the museum's cards take a new picture from the live camera. */
private const val MUSEUM_REFRESH_MS = 700L

private const val PREVIEW_LOG_TAG = "PhotoBooth"

/** Below this width, or on a window taller than wide, the preview sits above the settings. */
private val SideBySideMinWidth = 840.dp

/**
 * The look of the prints, for an administrator: a period camera from the museum, a manual look or no filter, the
 * association's logo, the caption, and whether guests may pick the camera. The preview shows the print as the booth
 * would make it. Opened as the content of a full-screen dialog; [onClose] closes it. Without [canEdit] everything is
 * shown and nothing can be changed.
 */
@Composable
fun PhotoBoothAppearanceScreen(
    viewModel: EventManagerViewModel,
    platformContext: PlatformContext,
    canEdit: Boolean,
    onClose: () -> Unit,
) {
    val initial = remember { viewModel.photoBoothConfig.value }
    val logo by viewModel.institutionLogoPng.collectAsState()
    val cameraId = remember(platformContext) { settingsManagerFor(platformContext).getPhotoBoothCameraId() }
    PhotoBoothAppearanceContent(
        initial = initial,
        logoBase64 = logo,
        canEdit = canEdit,
        liveCamera = { onFrame, onStatus -> LiveCamera(platformContext, cameraId, onFrame, onStatus) },
        // Without the permission the screen opens on the sample: the request comes only when the admin turns the
        // camera on.
        cameraAllowedAtStart = { photoBoothCameraPermissionGranted(platformContext) },
        onSave = { draft ->
            // Over the settings as they are now: a timer or a mode changed elsewhere meanwhile stays.
            viewModel.setPhotoBoothConfig(draft.applyTo(viewModel.photoBoothConfig.value))
            onClose()
        },
        onClose = onClose,
    )
}

/**
 * Opens the booth's camera while composed and hands its frames on. The frames stay in memory: never written, never
 * logged. Leaving the composition releases the camera.
 */
@Composable
private fun LiveCamera(platformContext: PlatformContext, cameraId: String, onFrame: (PhotoFrame?) -> Unit, onStatus: (CameraStatus) -> Unit) {
    val camera = rememberPhotoBoothCamera(platformContext, cameraId)
    val status by camera.status.collectAsState()
    val currentOnFrame by rememberUpdatedState(onFrame)
    LaunchedEffect(status) { onStatus(status) }
    LaunchedEffect(camera) { camera.preview.collect { currentOnFrame(it) } }
    DisposableEffect(camera) { onDispose { currentOnFrame(null) } }
}

/** The screen without its data sources, so that every state can be drawn. */
@Composable
internal fun PhotoBoothAppearanceContent(
    initial: PhotoBoothConfig,
    logoBase64: String,
    canEdit: Boolean,
    liveCamera: AppearanceLiveCamera?,
    /** Whether the camera may open without asking; read once, off the main thread. Until it answers, the sample. */
    cameraAllowedAtStart: () -> Boolean,
    onSave: (AppearanceDraft) -> Unit,
    onClose: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
    now: () -> Long = System::currentTimeMillis,
    initialMode: PhotoBoothMode = PhotoBoothMode.GRID,
) {
    val draft = remember { AppearanceDraft(initial) }
    var askLeave by remember { mutableStateOf(false) }
    val requestClose = { if (canEdit && draft.changed) askLeave = true else onClose() }
    PlatformBackHandler(onBack = requestClose)

    // ---- Preview sources ----
    var cameraOn by remember { mutableStateOf(false) }
    var cameraTouched by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val allowed = withContext(Dispatchers.IO) { runCatching(cameraAllowedAtStart).getOrDefault(false) }
        // A choice the admin already made by hand stays.
        if (allowed && !cameraTouched) cameraOn = true
    }
    var cameraStatus by remember { mutableStateOf<CameraStatus?>(null) }
    var liveFrame by remember { mutableStateOf<PhotoFrame?>(null) }
    val lastLiveAt = remember { longArrayOf(Long.MIN_VALUE / 2) }
    if (liveCamera != null && cameraOn) {
        liveCamera(
            { frame ->
                val t = System.nanoTime()
                if (frame == null || t - lastLiveAt[0] >= LIVE_FRAME_INTERVAL_NANOS) {
                    lastLiveAt[0] = t
                    liveFrame = frame
                }
            },
            { cameraStatus = it },
        )
    }
    // Without a camera the print is shown unexposed: its paper, frame, logo, caption and date, and no picture.
    val blank = remember { PhotoBoothBlankFrame.frame() }
    // Read by the print's own loop, not by the composition: the camera's frames redraw nothing else.
    val sourceOf: () -> PhotoFrame? = remember {
        { liveFrame?.takeIf { cameraOn && cameraStatus == CameraStatus.READY } ?: blank }
    }
    val showingLive by remember { derivedStateOf { cameraOn && cameraStatus == CameraStatus.READY && liveFrame != null } }
    // The switch is offered only for a camera that opens; one that is absent or refused leaves the sample, quietly.
    val cameraUsable = liveCamera != null && cameraStatus != CameraStatus.DENIED && cameraStatus != CameraStatus.UNAVAILABLE

    // The museum's cards show the live camera through each period camera, renewed a little more than once a second.
    val museumSamples by produceState(emptyMap<String, ImageBitmap>()) {
        snapshotFlow { showingLive }.collectLatest { live ->
            if (!live) {
                value = renderMuseumSamples(blank, VintageCameras.ALL)
            } else {
                while (true) {
                    liveFrame?.let { value = renderMuseumSamples(it, VintageCameras.ALL) }
                    delay(MUSEUM_REFRESH_MS)
                }
            }
        }
    }

    // ---- The print ----
    val appearance = draft.appearance
    val look = remember(appearance) { appearance.resolve() }
    val modes = remember(look) { PhotoComposer.availableModes(look, initial.modes).ifEmpty { listOf(PhotoBoothMode.SINGLE) } }
    var chosenMode by remember { mutableStateOf(initialMode) }
    val mode = if (chosenMode in modes) chosenMode else modes.first()
    val overlays = rememberPreviewOverlays(draft.config, logoBase64, mode, look.darkStrip)
    val preview = rememberPreviewPrint(sourceOf, mode, look, overlays, zone, now)

    // Esc goes through the same question as the back arrow, so the dialog around this screen never closes by itself.
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
    Surface(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    requestClose()
                    true
                } else {
                    false
                }
            }
            // A click on empty space would leave nothing focused, and Esc nowhere to go: the screen takes it back.
            .pointerInput(Unit) { detectTapGestures(onTap = { runCatching { rootFocus.requestFocus() } }) }
            .focusRequester(rootFocus)
            .focusable(),
        color = MaterialTheme.colorScheme.background,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 600.dp
            Column(Modifier.fillMaxSize().padding(getResponsivePadding())) {
                Header(compact = compact, canEdit = canEdit, changed = draft.changed, onBack = requestClose, onSave = { onSave(draft) })
                Spacer(Modifier.height(getResponsiveSpacing()))
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val sideBySide = maxWidth >= SideBySideMinWidth && maxWidth > maxHeight
                    val stackedPreviewHeight = maxHeight * 0.45f
                    val preview: @Composable (Modifier) -> Unit = { m ->
                        PreviewPanel(
                            print = preview.print,
                            failed = preview.failed,
                            footerOnStage = !sideBySide,
                            modes = modes,
                            mode = mode,
                            onMode = { chosenMode = it },
                            usingSample = !showingLive,
                            showCameraSwitch = cameraUsable,
                            cameraOn = cameraOn,
                            onCameraOn = {
                                cameraTouched = true
                                cameraOn = it
                            },
                            modifier = m,
                        )
                    }
                    val settings: @Composable (Modifier) -> Unit = { m ->
                        Column(m.verticalScroll(rememberScrollState())) {
                            Settings(draft, canEdit, logoBase64.isNotBlank(), museumSamples, mode)
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                    if (sideBySide) {
                        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            preview(Modifier.weight(0.46f).fillMaxHeight())
                            settings(Modifier.weight(0.54f).fillMaxHeight())
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            preview(Modifier.fillMaxWidth().height(stackedPreviewHeight))
                            Spacer(Modifier.height(16.dp))
                            settings(Modifier.fillMaxWidth().weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (askLeave) {
        CloakroomConfirmDialog(
            title = stringResource(Res.string.photobooth_appearance_unsaved_title),
            message = stringResource(Res.string.photobooth_appearance_unsaved),
            confirmLabel = stringResource(Res.string.photobooth_appearance_leave),
            onConfirm = {
                askLeave = false
                onClose()
            },
            onDismiss = { askLeave = false },
            destructive = true,
        )
    }
}

@Composable
private fun Header(compact: Boolean, canEdit: Boolean, changed: Boolean, onBack: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        com.eventmanager.app.ui.screens.cloakroom.CloakroomRoundButton(
            Icons.AutoMirrored.Filled.ArrowBack,
            stringResource(Res.string.back),
            onBack,
            size = if (compact) 40.dp else 44.dp,
        )
        Text(
            text = stringResource(Res.string.photobooth_appearance_title),
            // A phone has the save button beside the title: a smaller title that may take two lines.
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (canEdit) {
            com.eventmanager.app.ui.components.admin.AdminDialogButton(
                text = stringResource(Res.string.save),
                onClick = onSave,
                enabled = changed,
                kind = com.eventmanager.app.ui.components.admin.AdminButtonKind.Primary,
            )
        }
    }
}

// ---- Preview ----

/**
 * The logo and caption pictures for [mode], built by the booth's own functions and rebuilt off the main thread when
 * they change. A logo or caption that cannot be drawn gives a print without overlays, never a crash.
 */
@Composable
private fun rememberPreviewOverlays(config: PhotoBoothConfig, logoBase64: String, mode: PhotoBoothMode, darkStrip: Boolean): PhotoOverlays {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val lastCaption = remember { arrayOf(config.caption) }
    val overlays by produceState(PhotoOverlays(), config.logo, config.logoPlacements, config.caption, logoBase64, mode, darkStrip) {
        // While the caption is typed, one picture for a pause in the typing rather than one per letter.
        if (config.caption != lastCaption[0]) delay(150)
        lastCaption[0] = config.caption
        value = try {
            withContext(Dispatchers.Default) { photoOverlaysFor(config, logoBase64, mode, darkStrip, measurer, style) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            PhotoOverlays()
        }
    }
    return overlays
}

/** What the preview shows: the latest print, and whether the first one could not be made. */
private class PreviewState {
    var print: ImageBitmap? by mutableStateOf(null)
    var failed: Boolean by mutableStateOf(false)
}

/** One preview to make: everything it depends on, read together. */
private class PreviewInput(val source: PhotoFrame, val look: ResolvedLook, val mode: PhotoBoothMode, val overlays: PhotoOverlays)

/**
 * The picture of [sourceOf] printed as the booth prints [mode] with [look] and [overlays], the same picture for every
 * shot. A single loop lives as long as the screen: it makes one print at a time off the main thread, and while one is
 * made only the newest input is kept, whatever changed (a slider, the mode, the caption, a camera frame). A print that
 * cannot be made is logged once, by the kind of failure only: the picture may be the live camera.
 */
@Composable
private fun rememberPreviewPrint(
    sourceOf: () -> PhotoFrame?,
    mode: PhotoBoothMode,
    look: ResolvedLook,
    overlays: PhotoOverlays,
    zone: ZoneId,
    now: () -> Long,
): PreviewState {
    val state = remember { PreviewState() }
    val currentSource by rememberUpdatedState(sourceOf)
    val currentMode by rememberUpdatedState(mode)
    val currentLook by rememberUpdatedState(look)
    val currentOverlays by rememberUpdatedState(overlays)
    LaunchedEffect(Unit) {
        var renderer: Pair<FilmLook, LookRenderer>? = null
        var smallOverlays: Pair<PhotoOverlays, PhotoOverlays>? = null
        var loggedFailure = false
        snapshotFlow { currentSource()?.let { PreviewInput(it, currentLook, currentMode, currentOverlays) } }
            .filterNotNull()
            .conflate()
            .collect { input ->
                val made = withContext(Dispatchers.Default) {
                    try {
                        val r = renderer?.takeIf { it.first == input.look.look }?.second
                            ?: LookRenderer(input.look.look).also { renderer = input.look.look to it }
                        // The logo and the caption are brought to the preview's size once, not at every frame.
                        val o = smallOverlays?.takeIf { it.first === input.overlays }?.second
                            ?: previewOverlays(input.overlays).also { smallOverlays = input.overlays to it }
                        PhotoFrameCodec.toImageBitmap(previewPrint(input.source, input.mode, input.look, r, o, now(), zone))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        if (!loggedFailure) {
                            loggedFailure = true
                            AppLogger.w(PREVIEW_LOG_TAG, "Appearance preview could not be rendered (${e::class.simpleName})")
                        }
                        null
                    }
                }
                if (made != null) {
                    state.print = made
                    state.failed = false
                } else if (state.print == null) {
                    state.failed = true
                }
            }
    }
    return state
}

/**
 * The print of [raw] for the preview, laid out directly at a long edge of about [PREVIEW_PRINT_EDGE]: the same
 * drawing as a photo, at a fraction of its cost. [overlays] are those of [previewOverlays].
 */
internal fun previewPrint(
    raw: PhotoFrame,
    mode: PhotoBoothMode,
    look: ResolvedLook,
    renderer: LookRenderer,
    overlays: PhotoOverlays,
    takenAtMillis: Long,
    zone: ZoneId,
): PhotoFrame {
    val small = PhotoFrameOps.scaleToMaxEdge(raw, PREVIEW_SOURCE_EDGE)
    val scale = previewScale(mode)
    val shot = PhotoComposer.prepareShot(small, mode, look, renderer, 1, scale)
    val print = PhotoComposer.compose(mode, List(mode.shots) { shot }, look, overlays, takenAtMillis, zone, shotsAreHandedOver = true, scale = scale)
    return PhotoFrameOps.scaleToMaxEdge(print, PREVIEW_PRINT_EDGE)
}

/** How much smaller than a photo the preview lays out a strip, a grid or a Polaroid card. A single follows its shot. */
private fun previewScale(mode: PhotoBoothMode): Float = when (mode) {
    PhotoBoothMode.SINGLE -> 1f
    PhotoBoothMode.STRIP -> PREVIEW_PRINT_EDGE.toFloat() / PhotoComposer.STRIP_HEIGHT
    PhotoBoothMode.GRID -> PREVIEW_PRINT_EDGE.toFloat() / PhotoComposer.GRID_WIDTH
    // The picture area of the card keeps about the size of the camera's frame: nothing is enlarged pixel by pixel.
    PhotoBoothMode.POLAROID -> PREVIEW_SOURCE_EDGE.toFloat() / 1760
}

/**
 * [overlays] at about the size the preview prints them, so that a logo keeps the place it has on a photo and no large
 * picture is resized at every frame.
 */
internal fun previewOverlays(overlays: PhotoOverlays): PhotoOverlays {
    fun small(frame: PhotoFrame?): PhotoFrame? = frame?.let {
        val w = maxOf(1, Math.round(it.width * PREVIEW_OVERLAY_SCALE))
        val h = maxOf(1, Math.round(it.height * PREVIEW_OVERLAY_SCALE))
        PhotoFrameOps.scaleWithAlpha(it, w, h)
    }
    return PhotoOverlays(small(overlays.logo), small(overlays.caption), overlays.logoPlacement)
}

/** The preview's size against a photo's, both by their long edge. */
private const val PREVIEW_OVERLAY_SCALE = PREVIEW_PRINT_EDGE.toFloat() / PhotoComposer.MAX_EDGE

@Composable
private fun PreviewPanel(
    print: ImageBitmap?,
    failed: Boolean,
    footerOnStage: Boolean,
    modes: List<PhotoBoothMode>,
    mode: PhotoBoothMode,
    onMode: (PhotoBoothMode) -> Unit,
    usingSample: Boolean,
    showCameraSwitch: Boolean,
    cameraOn: Boolean,
    onCameraOn: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val hasFooter = usingSample || showCameraSwitch
    // On a phone the label and the switch sit on the stage's bottom edge, so that the print gets the room.
    val footer: @Composable (onStage: Boolean) -> Unit = { onStage ->
        val muted = if (onStage) Color.White.copy(alpha = 0.78f) else colors.onSurfaceVariant
        val strong = if (onStage) Color.White else colors.onSurface
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (usingSample) stringResource(Res.string.photobooth_appearance_sample) else "",
                style = MaterialTheme.typography.labelLarge,
                color = muted,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (showCameraSwitch) {
                Text(stringResource(Res.string.photobooth_appearance_live_camera), style = MaterialTheme.typography.labelLarge, color = strong)
                Spacer(Modifier.width(10.dp))
                Switch(checked = cameraOn, onCheckedChange = onCameraOn)
            }
        }
    }
    Surface(modifier, shape = com.eventmanager.app.ui.components.admin.AdminShapes.panel, color = com.eventmanager.app.ui.components.admin.adminCardColor(), border = androidx.compose.foundation.BorderStroke(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor())) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (modes.size > 1) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, m ->
                        SegmentedButton(
                            selected = m == mode,
                            onClick = { onMode(m) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            icon = {},
                        ) { Text(stringResource(m.labelRes()), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
            PrintStage(
                print = print,
                failed = failed,
                footer = if (hasFooter && footerOnStage) ({ footer(true) }) else null,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            if (hasFooter && !footerOnStage) footer(false)
        }
    }
}

/**
 * The print on a dark ground, as large as it fits, with a soft shadow like a print on a table. [footer] sits in a thin
 * band along the bottom edge of the stage, under the print and never over it. A first print that failed leaves the
 * stage empty rather than spinning for ever.
 */
@Composable
private fun PrintStage(print: ImageBitmap?, failed: Boolean, footer: (@Composable () -> Unit)?, modifier: Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(if (dark) StageColorDark else StageColor)) {
        val inset = if (footer != null) PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = StageFooterHeight) else PaddingValues(18.dp)
        BoxWithConstraints(Modifier.fillMaxSize().padding(inset), contentAlignment = Alignment.Center) {
            when {
                print != null -> {
                    val ratio = print.width.toFloat() / print.height
                    val (w, h) = fit(ratio, maxWidth, maxHeight)
                    Image(
                        bitmap = print,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.size(w, h).shadow(12.dp, RoundedCornerShape(2.dp)).clip(RoundedCornerShape(2.dp)),
                    )
                }
                !failed -> CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(32.dp))
            }
        }
        if (footer != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(StageFooterHeight)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { footer() }
        }
    }
}

private val StageFooterHeight = 40.dp
private val StageColor = Color(0xFF23201E)
private val StageColorDark = Color(0xFF0E0D0C)

private fun fit(ratio: Float, maxW: Dp, maxH: Dp): Pair<Dp, Dp> =
    if (maxW / maxH > ratio) (maxH * ratio) to maxH else maxW to (maxW / ratio)

// ---- Settings ----

private enum class LookTab { MUSEUM, MANUAL, NONE }

@Composable
private fun Settings(draft: AppearanceDraft, canEdit: Boolean, hasLogo: Boolean, museumSamples: Map<String, ImageBitmap>, mode: PhotoBoothMode) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(SettingsKitDefaults.BlockSpacing)) {
        if (!canEdit) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = colors.secondaryContainer.copy(alpha = 0.55f),
                contentColor = colors.onSecondaryContainer,
            ) {
                Text(
                    stringResource(Res.string.sync_read_only_notice),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }

        val tab = when (draft.appearance) {
            is PhotoBoothAppearance.Camera -> LookTab.MUSEUM
            is PhotoBoothAppearance.Manual -> LookTab.MANUAL
            PhotoBoothAppearance.None -> LookTab.NONE
        }
        Column {
            TabRow(selectedTabIndex = tab.ordinal, containerColor = Color.Transparent) {
                LookTabLabel(stringResource(Res.string.photobooth_appearance_tab_museum), tab == LookTab.MUSEUM, canEdit) {
                    draft.selectCamera(draft.lastCameraId)
                }
                LookTabLabel(stringResource(Res.string.photobooth_appearance_tab_manual), tab == LookTab.MANUAL, canEdit) {
                    draft.selectManual()
                }
                LookTabLabel(stringResource(Res.string.photobooth_appearance_tab_none), tab == LookTab.NONE, canEdit) {
                    draft.selectNone()
                }
            }
            Spacer(Modifier.height(16.dp))
            // Every tab takes the height of the tallest, so the settings under them never jump.
            SameHeightPages(
                selected = tab.ordinal,
                pages = listOf(
                    {
                        PhotoBoothMuseumCarousel(
                            cameras = VintageCameras.ALL,
                            samples = museumSamples,
                            selectedId = (draft.appearance as? PhotoBoothAppearance.Camera)?.id ?: draft.lastCameraId,
                            onSelect = { if (canEdit) draft.selectCamera(it) },
                        )
                    },
                    {
                        BlockSurface {
                            PhotoBoothManualLookEditor(
                                look = draft.manual,
                                enabled = canEdit,
                                onChange = draft::setManual,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    },
                    { BlockSurface { NoFilterPage() } },
                ),
            )
        }

        SettingsBlock(title = stringResource(Res.string.photobooth_appearance_prints)) {
            SettingsSwitchRow(
                title = stringResource(Res.string.photobooth_appearance_logo),
                subtitle = if (hasLogo) null else stringResource(Res.string.photobooth_appearance_logo_missing),
                checked = draft.logo && hasLogo,
                enabled = canEdit && hasLogo,
                onCheckedChange = draft::setLogo,
                // For the format the preview shows: each format has its own place and size.
                expanded = {
                    PhotoBoothLogoPlacementEditor(
                        formatName = stringResource(mode.labelRes()),
                        placement = draft.logoPlacement(mode),
                        enabled = canEdit,
                        onChange = { draft.setLogoPlacement(mode, it) },
                    )
                },
            )
            SettingsDivider()
            OutlinedTextField(
                value = draft.captionInput,
                onValueChange = draft::setCaption,
                enabled = canEdit,
                singleLine = true,
                label = { Text(stringResource(Res.string.photobooth_appearance_caption)) },
                supportingText = {
                    Row {
                        Text(stringResource(Res.string.photobooth_appearance_caption_hint), modifier = Modifier.weight(1f))
                        Text("${draft.captionInput.length}/${PhotoBoothConfig.CAPTION_MAX}")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 12.dp),
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = stringResource(Res.string.photobooth_appearance_public_choice),
                subtitle = null,
                checked = draft.publicChoice,
                enabled = canEdit,
                onCheckedChange = draft::setPublicChoice,
                expanded = { PublicCameras(draft, canEdit) },
            )
        }
    }
}

@Composable
private fun NoFilterPage() {
    val colors = MaterialTheme.colorScheme
    // A little above the middle: on a phone the page is tall and the sentence should be seen first.
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = BiasAlignment(0f, -0.4f)) {
        Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(colors.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.HideImage, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(Res.string.photobooth_appearance_none_text),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LookTabLabel(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Tab(
        selected = selected,
        onClick = onClick,
        enabled = enabled || selected,
        // Read-only: the other tabs read as disabled text.
        unselectedContentColor = if (enabled) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            // Material's disabled text.
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        },
        text = { Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1) },
    )
}

@Composable
private fun BlockSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = SettingsKitDefaults.BlockShape,
        color = com.eventmanager.app.ui.components.admin.adminCardColor(),
        border = androidx.compose.foundation.BorderStroke(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor()),
        content = content,
    )
}

/**
 * Measures every page, takes the height of the tallest and shows only [selected], filled to that height. The pages
 * are measured from copies that are never placed: they are not drawn and take no input.
 */
@Composable
private fun SameHeightPages(selected: Int, pages: List<@Composable () -> Unit>) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val height = pages.indices.maxOf { i ->
            subcompose("measure-$i", pages[i]).maxOfOrNull { it.measure(loose).height } ?: 0
        }
        val shown = subcompose("shown", pages[selected.coerceIn(pages.indices)])
            .map { it.measure(constraints.copy(minHeight = height, maxHeight = height)) }
        layout(constraints.maxWidth, height) { shown.forEach { it.place(0, 0) } }
    }
}

/** The twelve cameras as checkboxes, in the museum's order, two columns when there is room. */
@Composable
private fun PublicCameras(draft: AppearanceDraft, canEdit: Boolean) {
    Column(Modifier.padding(end = SettingsKitDefaults.RowHorizontalPadding)) {
        Text(
            stringResource(Res.string.photobooth_appearance_public_cameras),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 440.dp) 2 else 1
            val rows = VintageCameras.ALL.chunked((VintageCameras.ALL.size + columns - 1) / columns)
            Row(Modifier.fillMaxWidth()) {
                rows.forEach { column ->
                    Column(Modifier.weight(1f)) {
                        column.forEach { camera ->
                            val checked = camera.id in draft.publicCameras
                            val enabled = canEdit && draft.canUncheck(camera.id)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .toggleable(checked, enabled = enabled, role = Role.Checkbox) { draft.togglePublicCamera(camera.id) }
                                    .heightIn(min = 44.dp)
                                    .alpha(if (enabled || checked) 1f else SettingsKitDefaults.DisabledAlpha),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    stringResource(camera.nameRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    cameraYearLabel(camera),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
