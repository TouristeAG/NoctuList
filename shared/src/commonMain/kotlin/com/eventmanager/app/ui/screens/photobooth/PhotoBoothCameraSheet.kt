package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.LookRenderer
import com.eventmanager.app.photobooth.PhotoBoothAppearance
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.photobooth.VintageCamera
import com.eventmanager.app.photobooth.VintageCameras
import com.eventmanager.app.photobooth.cameraYearLabel
import com.eventmanager.app.photobooth.resolve
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.photobooth_camera_house
import com.eventmanager.app.resources.photobooth_camera_sheet_title
import com.eventmanager.app.resources.photobooth_museum_next
import com.eventmanager.app.resources.photobooth_museum_previous
import com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothMuseumCard
import com.eventmanager.app.ui.screens.photobooth.admin.renderMuseumSamples
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource

/** The museum card's measures, so the organisation's own entry sits in the row as one of them. */
private val CardWidth = 260.dp
private val CardGap = 12.dp
private val SampleAreaHeight = 150.dp
private const val HOUSE_KEY = "\u0000house"

/**
 * What the capture screen needs to let the guests pick the camera: the offered [cameras] (never empty), the
 * organisation's look ([house]), the group's current choice, whether the panel is open, and the latest live frame
 * for the samples.
 */
internal class PhotoBoothCameraChoice(
    val cameras: List<VintageCamera>,
    val house: PhotoBoothAppearance,
    val chosenId: String?,
    val sheetOpen: Boolean,
    val onOpenSheet: () -> Unit,
    val onCloseSheet: () -> Unit,
    val onChoose: (String?) -> Unit,
    val latestFrame: () -> PhotoFrame?,
)

/**
 * The guests pick the period camera of their photos: a panel rising from the bottom of the capture screen, over a
 * scrim, with the offered [cameras] as museum cards. When the organisation's own look ([house]) is not one of them,
 * it comes first as "the event's look"; choosing it clears the choice (null). [chosenId] is the group's current
 * choice. The samples are drawn once, when the panel opens, from [latestFrame], small and in memory only: they go
 * when the panel leaves the composition.
 */
@Composable
internal fun PhotoBoothCameraSheet(
    cameras: List<VintageCamera>,
    house: PhotoBoothAppearance,
    chosenId: String?,
    latestFrame: () -> PhotoFrame?,
    onChoose: (String?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val houseCameraId = (house as? PhotoBoothAppearance.Camera)?.id
    val houseIsOffered = houseCameraId != null && cameras.any { it.id == houseCameraId }
    // The group's choice when it is still offered, else the organisation's look.
    val selectedKey = chosenId?.takeIf { id -> cameras.any { it.id == id } }
        ?: if (houseIsOffered) houseCameraId else HOUSE_KEY
    val samples by produceState<Map<String, ImageBitmap>>(emptyMap(), Unit) {
        val frame = latestFrame() ?: return@produceState
        val houseSample = if (houseIsOffered) null else renderHouseSample(frame, house)
        val cameraSamples = renderMuseumSamples(frame, cameras)
        value = if (houseSample != null) cameraSamples + (HOUSE_KEY to houseSample) else cameraSamples
    }
    val choose: (String) -> Unit = { key ->
        onChoose(if (key == HOUSE_KEY || key == houseCameraId) null else key)
        onClose()
    }
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize()) {
        // The scrim keeps the controls out of reach (no countdown can start) and closes the panel.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.22f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 1240.dp)
                .fillMaxWidth(),
        ) {
            BoxWithConstraints(Modifier.navigationBarsPadding()) {
                val compact = maxWidth < 600.dp
                val side = if (compact) 16.dp else 28.dp
                Column(Modifier.padding(top = if (compact) 12.dp else 18.dp, bottom = side)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = side, end = side - 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.photobooth_camera_sheet_title),
                            style = boothText(
                                if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                                FontWeight.ExtraBold,
                            ),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close), tint = colors.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                    CameraRow(
                        keys = buildList { if (!houseIsOffered) add(HOUSE_KEY); cameras.forEach { add(it.id) } },
                        selectedKey = selectedKey,
                        sidePadding = side,
                        showArrows = !compact,
                    ) { key, cardModifier ->
                        val camera = cameras.firstOrNull { it.id == key }
                        if (camera != null) {
                            PhotoBoothMuseumCard(
                                camera = camera,
                                sample = samples[key],
                                selected = key == selectedKey,
                                onClick = { choose(key) },
                                modifier = cardModifier,
                            )
                        } else {
                            HouseLookCard(
                                house = house,
                                sample = samples[HOUSE_KEY],
                                selected = key == selectedKey,
                                onClick = { choose(HOUSE_KEY) },
                                modifier = cardModifier,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The cards in a row the guests swipe sideways; it opens on the selected card. With a mouse, arrows at both ends
 * and the vertical wheel move it.
 */
@Composable
private fun CameraRow(
    keys: List<String>,
    selectedKey: String,
    sidePadding: Dp,
    showArrows: Boolean,
    card: @Composable (key: String, modifier: Modifier) -> Unit,
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val viewport = with(density) { maxWidth.toPx() }
        val cardPx = with(density) { CardWidth.toPx() }
        val gapPx = with(density) { CardGap.toPx() }
        val padPx = with(density) { sidePadding.toPx() }
        LaunchedEffect(Unit) {
            val index = keys.indexOf(selectedKey)
            if (index <= 0) return@LaunchedEffect
            withTimeoutOrNull(1_000) { snapshotFlow { scroll.maxValue }.first { it > 0 } }
            val left = padPx + index * (cardPx + gapPx)
            scroll.scrollTo((left + cardPx / 2 - viewport / 2).toInt().coerceIn(0, scroll.maxValue))
        }
        val wheelStep = with(density) { 72.dp.toPx() }
        Row(
            Modifier
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type != PointerEventType.Scroll) continue
                            val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                            if (delta.x == 0f && delta.y != 0f) {
                                event.changes.forEach { it.consume() }
                                scope.launch { scroll.scrollBy(delta.y * wheelStep) }
                            }
                        }
                    }
                }
                .horizontalScroll(scroll)
                .selectableGroup()
                .height(IntrinsicSize.Max)
                .padding(horizontal = sidePadding, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            keys.forEach { key -> card(key, Modifier.fillMaxHeight()) }
        }
        if (showArrows) {
            val shift = (viewport - cardPx - gapPx).coerceAtLeast(cardPx)
            val arrowTop = 2.dp + 12.dp + SampleAreaHeight / 2 - 22.dp
            if (scroll.value > 0) {
                RowArrow(
                    forward = false,
                    onClick = { scope.launch { scroll.animateScrollTo((scroll.value - shift).toInt().coerceAtLeast(0)) } },
                    modifier = Modifier.align(Alignment.TopStart).padding(top = arrowTop, start = 10.dp),
                )
            }
            if (scroll.value < scroll.maxValue) {
                RowArrow(
                    forward = true,
                    onClick = { scope.launch { scroll.animateScrollTo((scroll.value + shift).toInt().coerceAtMost(scroll.maxValue)) } },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = arrowTop, end = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun RowArrow(forward: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
        modifier = modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (forward) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(if (forward) Res.string.photobooth_museum_next else Res.string.photobooth_museum_previous),
            )
        }
    }
}

/** The organisation's own look, drawn like a museum card: its sample, "the event's look" and its camera if it has one. */
@Composable
private fun HouseLookCard(
    house: PhotoBoothAppearance,
    sample: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val camera = (house as? PhotoBoothAppearance.Camera)?.let { VintageCameras.byId(it.id) }
    Surface(
        shape = shape,
        color = if (selected) colors.primaryContainer.copy(alpha = 0.35f) else colors.surfaceContainer,
        border = if (selected) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier
            .width(CardWidth)
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.fillMaxWidth().height(SampleAreaHeight).clip(RoundedCornerShape(10.dp)).background(colors.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (sample != null) {
                    Image(bitmap = sample, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
                if (selected) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Text(
                stringResource(Res.string.photobooth_camera_house),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )
            if (camera != null) {
                Text(
                    "${stringResource(camera.nameRes)} · ${cameraYearLabel(camera)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
            }
        }
    }
}

/**
 * [source] as the organisation's look prints it, long edge at [edge] pixels, off the main thread. Null when it
 * fails: the card then shows no picture. Nothing is logged: the source shows the guests.
 */
private suspend fun renderHouseSample(source: PhotoFrame, house: PhotoBoothAppearance, edge: Int = 320): ImageBitmap? =
    withContext(Dispatchers.Default) {
        try {
            val look = house.resolve()
            val small = PhotoFrameOps.scaleToMaxEdge(source, edge)
            val shot = PhotoComposer.prepareShot(small, PhotoBoothMode.SINGLE, look, LookRenderer(look.look), 1)
            val print = PhotoComposer.compose(
                PhotoBoothMode.SINGLE, listOf(shot), look, PhotoOverlays(), System.currentTimeMillis(), ZoneId.systemDefault(),
                shotsAreHandedOver = true,
            )
            PhotoFrameCodec.toImageBitmap(print)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }
