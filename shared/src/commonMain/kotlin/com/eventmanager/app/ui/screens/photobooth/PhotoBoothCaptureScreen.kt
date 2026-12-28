package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminLift
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.brand.BrandLogo
import com.eventmanager.app.ui.brand.BrandMark
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.CaptureSequence
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.ResolvedLook
import com.eventmanager.app.photobooth.VintageCameras
import com.eventmanager.app.photobooth.cameraYearLabel
import com.eventmanager.app.photobooth.camera.CameraStatus
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_camera_change
import com.eventmanager.app.resources.photobooth_camera_change_short
import com.eventmanager.app.resources.photobooth_camera_denied
import com.eventmanager.app.resources.photobooth_camera_house
import com.eventmanager.app.resources.photobooth_capture_share_not_published
import com.eventmanager.app.resources.photobooth_camera_opening
import com.eventmanager.app.resources.photobooth_camera_unavailable
import com.eventmanager.app.resources.photobooth_gallery_title
import com.eventmanager.app.resources.photobooth_mode
import com.eventmanager.app.resources.photobooth_mode_grid
import com.eventmanager.app.resources.photobooth_mode_polaroid
import com.eventmanager.app.resources.photobooth_mode_single
import com.eventmanager.app.resources.photobooth_mode_strip
import com.eventmanager.app.resources.photobooth_shoot
import com.eventmanager.app.resources.photobooth_timer
import com.eventmanager.app.resources.photobooth_timer_seconds
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun PhotoBoothMode.labelRes(): StringResource = when (this) {
    PhotoBoothMode.SINGLE -> Res.string.photobooth_mode_single
    PhotoBoothMode.STRIP -> Res.string.photobooth_mode_strip
    PhotoBoothMode.GRID -> Res.string.photobooth_mode_grid
    PhotoBoothMode.POLAROID -> Res.string.photobooth_mode_polaroid
}

/**
 * Screen 1: the live preview with the camera's look, the modes, the timer and the shutter.
 * Landscape puts the controls in a column on the right; portrait and phones put them under the preview.
 */
@Composable
internal fun PhotoBoothCaptureScreen(
    look: ResolvedLook,
    cameraStatus: CameraStatus,
    modes: List<PhotoBoothMode>,
    mode: PhotoBoothMode,
    timerSeconds: Int,
    onSelectMode: (PhotoBoothMode) -> Unit,
    onSelectTimer: (Int) -> Unit,
    onShoot: () -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    photoCount: Int,
    onOpenGallery: () -> Unit,
    preview: @Composable (Modifier) -> Unit,
    sharingNotPublished: Boolean = false,
    cameraChoice: PhotoBoothCameraChoice? = null,
) {
    val canShoot = cameraStatus == CameraStatus.READY
    // No camera, no cards: without a live frame they would have nothing of this group to show.
    val changeCamera = cameraChoice?.onOpenSheet?.takeIf { canShoot }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight && maxWidth >= 720.dp
        val compact = maxWidth < 600.dp
        Column(Modifier.fillMaxSize()) {
            BoothTopBar(
                onBack = onBack,
                title = {
                    Box(Modifier.weight(1f)) {
                        BrandLogo(
                            mark = BrandMark.NoctuBooth,
                            modifier = Modifier.height(if (compact) 44.dp else 52.dp),
                            contentDescription = stringResource(Res.string.photobooth_mode),
                        )
                    }
                },
                actions = { BoothDeviceActions(onOpenSettings) },
            )
            if (sharingNotPublished) SharingNotPublishedLine(Modifier.align(Alignment.CenterHorizontally))
            if (wide) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, bottom = 28.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PreviewArea(look, mode, cameraStatus, preview, changeCamera, compact, labelOnPreview = true, Modifier.weight(1f).fillMaxHeight())
                    ControlsCard(
                        modes = modes, mode = mode, timerSeconds = timerSeconds, canShoot = canShoot,
                        onSelectMode = onSelectMode, onSelectTimer = onSelectTimer, onShoot = onShoot,
                        photoCount = photoCount, onOpenGallery = onOpenGallery,
                        layout = ControlsLayout.Column,
                        modifier = Modifier.width(340.dp),
                    )
                }
            } else {
                val side = if (compact) 16.dp else 28.dp
                Column(
                    modifier = Modifier.fillMaxSize().padding(start = side, end = side, bottom = side, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 20.dp else 32.dp, Alignment.CenterVertically),
                ) {
                    if (compact) {
                        // A phone has room above the preview and little inside it: the camera's name goes on top.
                        Column(
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CameraLabel(look, changeCamera, compact = true, onPreview = false, Modifier.fillMaxWidth())
                            PreviewArea(
                                look, mode, cameraStatus, preview, changeCamera, compact,
                                labelOnPreview = false, Modifier.weight(1f, fill = false).fillMaxWidth(),
                            )
                        }
                    } else {
                        PreviewArea(
                            look, mode, cameraStatus, preview, changeCamera, compact,
                            labelOnPreview = true, Modifier.weight(1f, fill = false).fillMaxWidth(),
                        )
                    }
                    ControlsCard(
                        modes = modes, mode = mode, timerSeconds = timerSeconds, canShoot = canShoot,
                        onSelectMode = onSelectMode, onSelectTimer = onSelectTimer, onShoot = onShoot,
                        photoCount = photoCount, onOpenGallery = onOpenGallery,
                        layout = if (compact) ControlsLayout.Compact else ControlsLayout.Row,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        if (cameraChoice != null) {
            AnimatedVisibility(
                visible = cameraChoice.sheetOpen,
                enter = if (adminMotionOn()) fadeIn(tween(180)) + slideInVertically(tween(260)) { it / 4 } else EnterTransition.None,
                exit = if (adminMotionOn()) fadeOut(tween(160)) else ExitTransition.None,
            ) {
                PhotoBoothCameraSheet(
                    open = cameraChoice.sheetOpen,
                    frameUsable = cameraChoice.frameUsable,
                    cameras = cameraChoice.cameras,
                    house = cameraChoice.house,
                    chosenId = cameraChoice.chosenId,
                    latestFrame = cameraChoice.latestFrame,
                    onChoose = cameraChoice.onChoose,
                    onClose = cameraChoice.onCloseSheet,
                )
            }
        }
    }
}

/** A discreet line under the top bar: shooting works, retrieving the photos does not yet. */
@Composable
private fun SharingNotPublishedLine(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(50))
            .background(colors.surfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(Res.string.photobooth_capture_share_not_published),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The preview at the exact shape of one shot, as large as the space allows. */
@Composable
private fun PreviewArea(
    look: ResolvedLook,
    mode: PhotoBoothMode,
    cameraStatus: CameraStatus,
    preview: @Composable (Modifier) -> Unit,
    onChangeCamera: (() -> Unit)?,
    compact: Boolean,
    labelOnPreview: Boolean,
    modifier: Modifier,
) {
    val (aw, ah) = PhotoComposer.shotAspect(mode, look)
    // A new format morphs the preview from the old shape into the new one.
    val aspect by animateFloatAsState(aw.toFloat() / ah, boothMorphSpec(), label = "preview_aspect")
    val shape = RoundedCornerShape(BoothPreviewCorner)
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .aspectRatio(aspect.coerceAtLeast(0.1f))
                .boothSharedPreview()
                .boothSoftShadow(BoothPreviewCorner, blur = 22.dp, offsetY = 10.dp, opacity = 0.3f)
                .clip(shape)
                .background(BoothStage)
                // Keeps the stage's edge visible on a dark theme.
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f), shape),
        ) {
            if (cameraStatus == CameraStatus.READY) {
                preview(Modifier.fillMaxSize())
            } else {
                CameraStatusMessage(cameraStatus, labelOnPreview, Modifier.fillMaxSize())
            }
            if (labelOnPreview) {
                CameraLabel(look, onChangeCamera, compact, onPreview = true, Modifier.align(Alignment.TopStart).padding(16.dp))
            }
        }
    }
}

/**
 * A discreet tag naming the look the preview shows: the period camera and its year, or, when the guests may choose,
 * "the event's look" for the organisation's own look. With [onChange] the whole tag is a button that opens the
 * choice, ending in a "change camera" part, shorter on a [compact] screen. [onPreview] is the dark tag laid over the
 * picture; without it the tag is a bar of the screen's own surface, as wide as its [modifier], for above the preview.
 */
@Composable
private fun CameraLabel(look: ResolvedLook, onChange: (() -> Unit)?, compact: Boolean, onPreview: Boolean, modifier: Modifier) {
    val camera = look.cameraId?.let { VintageCameras.byId(it) }
    if (camera == null && onChange == null) return
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val container = if (onPreview) Color.Black.copy(alpha = 0.48f) else adminCardColor()
    val ink = if (onPreview) Color.White else colors.onSurface
    val soft = if (onPreview) Color.White.copy(alpha = 0.75f) else colors.onSurfaceVariant
    val border = if (onPreview) null else BorderStroke(1.dp, adminBorderColor())
    val content: @Composable () -> Unit = {
        Row(
            modifier = if (onChange != null) {
                Modifier.heightIn(min = if (onPreview) 46.dp else 52.dp).padding(start = if (onPreview) 14.dp else 18.dp, end = if (onPreview) 5.dp else 7.dp)
            } else {
                Modifier.padding(horizontal = if (onPreview) 14.dp else 18.dp, vertical = if (onPreview) 8.dp else 12.dp)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.PhotoCamera, contentDescription = null,
                tint = if (onPreview) ink else colors.primary, modifier = Modifier.size(if (onPreview) 16.dp else 18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (camera != null) stringResource(camera.nameRes) else stringResource(Res.string.photobooth_camera_house),
                style = boothText(if (onPreview) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall, FontWeight.Bold, 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (camera != null) {
                Spacer(Modifier.width(8.dp))
                BoothDot(soft.copy(alpha = 0.6f))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = cameraYearLabel(camera),
                    style = boothText(if (onPreview) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall, FontWeight.Medium, 0.8f),
                    color = soft,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            // Above the preview the bar is as wide as the picture: the button sits at its far end.
            if (!onPreview) Spacer(Modifier.weight(1f)) else if (onChange != null) Spacer(Modifier.width(12.dp))
            if (onChange != null) {
                if (!onPreview) Spacer(Modifier.width(12.dp))
                Row(
                    modifier = Modifier.clip(shape).background(if (onPreview) Color.White else colors.primary)
                        .heightIn(min = if (onPreview) 36.dp else 38.dp)
                        .padding(start = 12.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val onButton = if (onPreview) Color.Black else colors.onPrimary
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = onButton, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(if (compact) Res.string.photobooth_camera_change_short else Res.string.photobooth_camera_change),
                        style = boothText(MaterialTheme.typography.labelLarge, FontWeight.ExtraBold, 0.3f),
                        color = onButton,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
    if (onChange != null) {
        Surface(onClick = onChange, shape = shape, color = container, contentColor = ink, border = border, shadowElevation = if (onPreview) 0.dp else 2.dp, modifier = modifier) {
            content()
        }
    } else {
        Surface(shape = shape, color = container, contentColor = ink, border = border, shadowElevation = if (onPreview) 0.dp else 2.dp, modifier = modifier) {
            content()
        }
    }
}

@Composable
private fun CameraStatusMessage(status: CameraStatus, underLabel: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        // On a narrow preview the block starts below the camera name chip and the sentence is set smaller.
        val narrow = maxWidth < 420.dp
        Column(
            modifier = Modifier.fillMaxSize().then(
                if (narrow) Modifier.padding(start = 20.dp, end = 20.dp, top = if (underLabel) 68.dp else 20.dp, bottom = 20.dp) else Modifier.padding(32.dp),
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val tint = Color.White.copy(alpha = 0.72f)
            when (status) {
                CameraStatus.OPENING -> CircularProgressIndicator(color = tint, strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
                CameraStatus.DENIED -> Icon(Icons.Default.NoPhotography, null, tint = tint, modifier = Modifier.size(56.dp))
                else -> Icon(Icons.Default.VideocamOff, null, tint = tint, modifier = Modifier.size(56.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(
                    when (status) {
                        CameraStatus.OPENING -> Res.string.photobooth_camera_opening
                        CameraStatus.DENIED -> Res.string.photobooth_camera_denied
                        else -> Res.string.photobooth_camera_unavailable
                    },
                ),
                style = boothText(
                    if (narrow) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    FontWeight.Bold,
                ),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }
    }
}

private enum class ControlsLayout { Column, Row, Compact }

@Composable
private fun ControlsCard(
    modes: List<PhotoBoothMode>,
    mode: PhotoBoothMode,
    timerSeconds: Int,
    canShoot: Boolean,
    onSelectMode: (PhotoBoothMode) -> Unit,
    onSelectTimer: (Int) -> Unit,
    onShoot: () -> Unit,
    photoCount: Int,
    onOpenGallery: () -> Unit,
    layout: ControlsLayout,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = BoothCardShape,
        color = adminCardColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = adminLift(),
        modifier = modifier,
    ) {
        when (layout) {
            ControlsLayout.Column -> Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                ModeGrid(modes, mode, onSelectMode, columns = 2, tileHeight = 96.dp)
                TimerChooser(timerSeconds, onSelectTimer)
                GalleryButtonSlot(photoCount, onOpenGallery)
                Spacer(Modifier.height(4.dp))
                ShutterWithLabel(canShoot, onShoot, size = 120.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            ControlsLayout.Row -> Row(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    ModeGrid(modes, mode, onSelectMode, columns = 4, tileHeight = 92.dp)
                    TimerChooser(timerSeconds, onSelectTimer)
                    GalleryButtonSlot(photoCount, onOpenGallery)
                }
                ShutterWithLabel(canShoot, onShoot, size = 120.dp)
            }
            ControlsLayout.Compact -> Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ModeGrid(modes, mode, onSelectMode, columns = 4, tileHeight = 80.dp, compact = true)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimerChooser(timerSeconds, onSelectTimer, Modifier.weight(1f))
                    ShutterButton(canShoot, onShoot, size = 96.dp)
                }
                GalleryButtonSlot(photoCount, onOpenGallery)
            }
        }
    }
}

@Composable
private fun ModeGrid(
    modes: List<PhotoBoothMode>,
    selected: PhotoBoothMode,
    onSelect: (PhotoBoothMode) -> Unit,
    columns: Int,
    tileHeight: Dp,
    compact: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        modes.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
                row.forEach { mode ->
                    ModeTile(mode, mode == selected, { onSelect(mode) }, tileHeight, compact, Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ModeTile(
    mode: PhotoBoothMode,
    selected: Boolean,
    onClick: () -> Unit,
    height: Dp,
    compact: Boolean,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (selected) colors.primaryContainer else adminFieldColor(), adminTween(180), label = "mode_bg",
    )
    val content by animateColorAsState(
        if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant, adminTween(180), label = "mode_fg",
    )
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        selected = selected,
        interactionSource = interaction,
        shape = shape,
        color = container,
        contentColor = content,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) colors.primary else adminBorderColor(),
        ),
        modifier = modifier.height(height).adminPress(interaction).selectPop(selected),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = if (compact) 8.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // The drawing of the chosen format jumps a little, with a small turn, as it is picked.
            ModeGlyph(mode, if (selected) colors.primary else content, Modifier.size(if (compact) 28.dp else 34.dp).selectPop(selected, wiggle = true))
            Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
            Text(
                text = stringResource(mode.labelRes()),
                style = boothText(
                    if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
                    if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun TimerChooser(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(Res.string.photobooth_timer),
                style = boothText(MaterialTheme.typography.labelLarge, FontWeight.Bold, 0.6f),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The chosen time sits on a pill that slides from one choice to the next.
        val choices = CaptureSequence.TIMER_CHOICES
        val index = choices.indexOf(selected).coerceAtLeast(0)
        val slide by animateFloatAsState(index.toFloat(), boothMorphSpec(), label = "timer_slide")
        BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp)) {
            val gap = 8.dp
            val chipWidth = (maxWidth - gap * (choices.size - 1)) / choices.size
            Box(
                Modifier
                    .graphicsLayer { translationX = slide * (chipWidth + gap).toPx() }
                    .width(chipWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.primary),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.fillMaxSize()) {
                choices.forEach { seconds ->
                    val isSelected = seconds == selected
                    val ink by animateColorAsState(
                        if (isSelected) colors.onPrimary else colors.onSurface, adminTween(200), label = "timer_fg",
                    )
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { onSelect(seconds) },
                        selected = isSelected,
                        interactionSource = interaction,
                        shape = RoundedCornerShape(16.dp),
                        // The sliding pill draws the chosen one; the others keep their own field.
                        color = if (isSelected) Color.Transparent else adminFieldColor(),
                        contentColor = ink,
                        border = if (isSelected) null else BorderStroke(1.dp, adminBorderColor()),
                        modifier = Modifier.weight(1f).fillMaxHeight().adminPress(interaction),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = stringResource(Res.string.photobooth_timer_seconds, seconds),
                                style = boothText(MaterialTheme.typography.titleMedium, FontWeight.ExtraBold),
                                maxLines = 1,
                                modifier = Modifier.selectPop(isSelected),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The gallery button, unfolding in under the controls once the first photo is taken. */
@Composable
private fun GalleryButtonSlot(count: Int, onClick: () -> Unit) {
    val motion = adminMotionOn()
    AnimatedVisibility(
        visible = count > 0,
        enter = if (motion) expandVertically(spring(dampingRatio = 0.8f, stiffness = 380f)) + fadeIn(tween(220, delayMillis = 80)) +
            scaleIn(spring(dampingRatio = 0.55f, stiffness = 420f), initialScale = 0.9f) else EnterTransition.None,
        exit = if (motion) fadeOut(tween(140)) + shrinkVertically(tween(200)) else ExitTransition.None,
    ) {
        GalleryButton(count.coerceAtLeast(1), onClick, Modifier.fillMaxWidth())
    }
}

/** Opens the photos of this session; only shown once there is at least one. */
@Composable
private fun GalleryButton(count: Int, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = adminFieldColor(),
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, adminBorderColor()),
        modifier = modifier.heightIn(min = 56.dp),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(Res.string.photobooth_gallery_title),
                style = boothText(MaterialTheme.typography.titleMedium, FontWeight.ExtraBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.popOn(count).heightIn(min = 30.dp).widthIn(min = 30.dp).clip(CircleShape).background(colors.primary)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                RollingNumber(
                    value = count,
                    style = boothText(MaterialTheme.typography.labelLarge, FontWeight.ExtraBold),
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun ShutterWithLabel(enabled: Boolean, onClick: () -> Unit, size: Dp, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        ShutterButton(enabled, onClick, size)
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(Res.string.photobooth_shoot),
            style = boothText(MaterialTheme.typography.titleMedium, FontWeight.ExtraBold, 0.3f),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 240.dp),
        )
    }
}

/** The big round shutter: a ring around a disc, like a camera's release button. */
@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit, size: Dp) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = adminMotionOn()
    val scale by animateFloatAsState(
        if (pressed && enabled) 0.88f else 1f,
        if (motion) spring(dampingRatio = 0.4f, stiffness = 600f) else snap(),
        label = "shutter_scale",
    )
    // While it waits, a soft ring breathes out of the shutter and invites a press.
    val halo = if (motion && enabled) {
        val breathing = rememberInfiniteTransition(label = "shutter_halo")
        breathing.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "shutter_halo_t")
    } else {
        null
    }
    val ring = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.18f)
    val disc = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.12f)
    val description = stringResource(Res.string.photobooth_shoot)
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier
            .size(size)
            .drawBehind {
                val t = halo?.value ?: return@drawBehind
                drawCircle(
                    color = ring.copy(alpha = 0.32f * (1f - t)),
                    radius = this.size.minDimension / 2f * (1f + 0.22f * t),
                    style = Stroke(width = 3.dp.toPx() * (1f - t) + 1f),
                )
            }
            .scale(scale)
            .semantics { contentDescription = description; role = Role.Button },
    ) {
        Box(
            Modifier.fillMaxSize().border(5.dp, ring, CircleShape).padding(11.dp).clip(CircleShape).background(disc),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.PhotoCamera,
                contentDescription = null,
                tint = if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f),
                modifier = Modifier.size(size * 0.3f),
            )
        }
    }
}
