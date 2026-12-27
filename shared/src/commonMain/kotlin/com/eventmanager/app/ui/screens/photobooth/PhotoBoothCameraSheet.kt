package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminBorderColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.AppLogger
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
import com.eventmanager.app.resources.photobooth_camera_house_custom
import com.eventmanager.app.resources.photobooth_camera_house_none
import com.eventmanager.app.resources.photobooth_camera_sheet_title
import com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothMuseumCardShell
import com.eventmanager.app.ui.screens.photobooth.admin.PhotoBoothMuseumCarousel
import com.eventmanager.app.ui.screens.photobooth.admin.renderMuseumSamples
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * What the capture screen needs to let the guests pick the camera: the offered [cameras] (never empty), the
 * organisation's look ([house]), the group's current choice, whether the panel is open, and the live frame for the
 * samples: [latestFrame] gives only a frame of this session taken while the camera is ready, and [frameUsable] says
 * whether there is one.
 */
internal class PhotoBoothCameraChoice(
    val cameras: List<VintageCamera>,
    val house: PhotoBoothAppearance,
    val chosenId: String?,
    val sheetOpen: Boolean,
    val onOpenSheet: () -> Unit,
    val onCloseSheet: () -> Unit,
    val onChoose: (String?) -> Unit,
    val frameUsable: Boolean,
    val latestFrame: () -> PhotoFrame?,
)

/**
 * The guests pick the period camera of their photos: a panel rising from the bottom of the capture screen, over a
 * scrim, with the offered [cameras] as museum cards. When the organisation's own look ([house]) is not one of them,
 * it comes first as "the event's look"; choosing it clears the choice (null). [chosenId] is the group's current
 * choice. The samples are drawn once per opening, as soon as [frameUsable], from [latestFrame], small and in memory
 * only: they go when the camera stops being usable and when the panel leaves the composition. Until then the cards
 * show their empty picture area. Once [open] turns false (the panel is closing) the cards no longer react.
 */
@Composable
internal fun PhotoBoothCameraSheet(
    open: Boolean,
    frameUsable: Boolean,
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
    // The group's choice when it is still offered, else the organisation's camera if offered, else (null) the
    // leading card of the organisation's look.
    val selectedId = chosenId?.takeIf { id -> cameras.any { it.id == id } } ?: houseCameraId?.takeIf { houseIsOffered }
    val samples by produceState(SheetSamples(), frameUsable) {
        if (!frameUsable) {
            value = SheetSamples()
            return@produceState
        }
        if (value.rendered) return@produceState
        val frame = latestFrame() ?: return@produceState
        val houseSample = if (houseIsOffered) null else renderHouseSample(frame, house)
        // Today's date on the cards that print one, as on the photo the group is about to take.
        val samples = renderMuseumSamples(frame, cameras, takenAtMillis = System.currentTimeMillis(), zone = ZoneId.systemDefault())
        value = SheetSamples(samples, houseSample, rendered = true)
    }
    val isOpen by rememberUpdatedState(open)
    // Reset at each opening: the panel may be opened again while the last one is still fading away.
    var chosen by remember(open) { mutableStateOf(false) }
    val choose: (String?) -> Unit = { id ->
        // One choice per opening, and none while the panel goes away.
        if (isOpen && !chosen) {
            chosen = true
            onChoose(if (id == houseCameraId) null else id)
            onClose()
        }
    }
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize()) {
        // The scrim keeps the controls out of reach (no countdown can start) and closes the panel.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (isOpen) onClose() },
        )
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = adminCardColor(),
            border = BorderStroke(1.dp, adminBorderColor()),
            shadowElevation = 8.dp,
            modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 1240.dp).fillMaxWidth(),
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
                        IconButton(onClick = { if (isOpen) onClose() }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close), tint = colors.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                    PhotoBoothMuseumCarousel(
                        cameras = cameras,
                        samples = samples.cameras,
                        selectedId = selectedId,
                        onSelect = choose,
                        modifier = Modifier.padding(horizontal = side - 2.dp),
                        leading = if (houseIsOffered) {
                            null
                        } else {
                            { cardModifier ->
                                HouseLookCard(house, samples.house, selected = selectedId == null, onClick = { choose(null) }, cardModifier)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** The pictures of one opening of the panel. */
private class SheetSamples(
    val cameras: Map<String, ImageBitmap> = emptyMap(),
    val house: ImageBitmap? = null,
    val rendered: Boolean = false,
)

/**
 * The organisation's own look in the museum card's shell: "the event's look", then what it is: its camera and year,
 * a custom look, or no filter.
 */
@Composable
private fun HouseLookCard(
    house: PhotoBoothAppearance,
    sample: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    PhotoBoothMuseumCardShell(sample, selected, onClick, modifier) {
        val colors = MaterialTheme.colorScheme
        Text(
            stringResource(Res.string.photobooth_camera_house),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
        val camera = (house as? PhotoBoothAppearance.Camera)?.let { VintageCameras.byId(it.id) }
        Text(
            when {
                camera != null -> "${stringResource(camera.nameRes)} · ${cameraYearLabel(camera)}"
                house is PhotoBoothAppearance.Manual -> stringResource(Res.string.photobooth_camera_house_custom)
                else -> stringResource(Res.string.photobooth_camera_house_none)
            },
            style = MaterialTheme.typography.labelLarge,
            color = colors.primary,
        )
        // A camera the guests are not offered still has its museum text, as beside it on the other cards.
        if (camera != null) {
            Text(stringResource(camera.textRes), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

/**
 * [source] as the organisation's look prints it, long edge at [edge] pixels, off the main thread. Null when it
 * fails, logged like the museum's samples: the kind of failure only.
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
        } catch (e: Throwable) {
            AppLogger.w("PhotoBooth", "House look sample could not be rendered (${e::class.simpleName})")
            null
        }
    }
