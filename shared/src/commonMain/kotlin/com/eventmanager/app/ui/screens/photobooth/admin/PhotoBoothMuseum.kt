package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_museum_next
import com.eventmanager.app.resources.photobooth_museum_previous
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.LookRenderer
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoComposer
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameCodec
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.photobooth.ResolvedLook
import com.eventmanager.app.photobooth.VintageCamera
import com.eventmanager.app.photobooth.cameraYearLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import java.time.ZoneId
import java.time.ZoneOffset

private val CardWidth = 260.dp
private val CardGap = 12.dp
private val SampleAreaHeight = 150.dp

/** A fixed moment for the date stamp of the samples, so that a card always looks the same. */
private const val SAMPLE_TAKEN_AT_MILLIS = 1_767_225_600_000L

/**
 * One camera of the museum: its sample picture, its name, its year and its card text. The sample keeps the print
 * proportions of the camera inside a fixed area. The card is as tall as its text needs; in a row, give the cards
 * [fillMaxHeight] (as [PhotoBoothMuseumCarousel] does) so that they match.
 */
@Composable
fun PhotoBoothMuseumCard(
    camera: VintageCamera,
    sample: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PhotoBoothMuseumCardShell(sample, selected, onClick, modifier) {
        val colors = MaterialTheme.colorScheme
        Text(
            stringResource(camera.nameRes),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
        Text(cameraYearLabel(camera), style = MaterialTheme.typography.labelLarge, color = colors.primary)
        Text(stringResource(camera.textRes), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** The museum card's frame, sample area and selection mark, with [text] under the sample. */
@Composable
internal fun PhotoBoothMuseumCardShell(
    sample: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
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
                    Image(
                        bitmap = sample,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (selected) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            text()
        }
    }
}

/**
 * The museum as a row of cards the admin scrolls sideways, in the order of [cameras]. Every card has the height of
 * the tallest one. When first shown, and whenever [selectedId] changes, the row scrolls so that the selected card is
 * in view. On a window of 600 dp or more, arrows at the two ends move the row by about one screen, and a vertical
 * mouse wheel over the row scrolls it sideways. A [leading] item, a card of the same size, comes before the cameras
 * and counts as selected when [selectedId] names none of them.
 */
@Composable
fun PhotoBoothMuseumCarousel(
    cameras: List<VintageCamera>,
    samples: Map<String, ImageBitmap>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable (Modifier) -> Unit)? = null,
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val viewport = with(density) { maxWidth.toPx() }
        val currentViewport by rememberUpdatedState(viewport)
        val card = with(density) { CardWidth.toPx() }
        val gap = with(density) { CardGap.toPx() }
        var placed by remember { mutableStateOf(false) }
        LaunchedEffect(selectedId) {
            val found = cameras.indexOfFirst { it.id == selectedId }
            val index = if (leading == null) found else found + 1
            if (index < 0) return@LaunchedEffect
            // The scroll range is only known after the first measure.
            withTimeoutOrNull(1_000) { snapshotFlow { scroll.maxValue }.first { it > 0 } }
            val left = index * (card + gap)
            val view = currentViewport
            if (!placed) {
                placed = true
                scroll.scrollTo((left + card / 2 - view / 2).toInt().coerceAtLeast(0))
            } else if (left < scroll.value || left + card > scroll.value + view) {
                scroll.animateScrollTo((left + card / 2 - view / 2).toInt().coerceIn(0, scroll.maxValue))
            }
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
                            val canMove = if (delta.y > 0f) scroll.value < scroll.maxValue else scroll.value > 0
                            if (delta.x == 0f && delta.y != 0f && canMove) {
                                event.changes.forEach { it.consume() }
                                scope.launch { scroll.scrollBy(delta.y * wheelStep) }
                            }
                        }
                    }
                }
                .horizontalScroll(scroll)
                .selectableGroup()
                .height(IntrinsicSize.Max)
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            leading?.invoke(Modifier.fillMaxHeight())
            cameras.forEach { camera ->
                PhotoBoothMuseumCard(
                    camera = camera,
                    sample = samples[camera.id],
                    selected = camera.id == selectedId,
                    onClick = { onSelect(camera.id) },
                    modifier = Modifier.fillMaxHeight(),
                )
            }
        }
        if (maxWidth >= 600.dp) {
            val shift = (viewport - card - gap).coerceAtLeast(card)
            // Vertically centred on the pictures: 2 dp padding, 12 dp card padding, half of the picture area.
            val arrowTop = 2.dp + 12.dp + SampleAreaHeight / 2 - 20.dp
            if (scroll.value > 0) {
                CarouselArrow(
                    forward = false,
                    onClick = { scope.launch { scroll.animateScrollTo((scroll.value - shift).toInt().coerceAtLeast(0)) } },
                    modifier = Modifier.align(Alignment.TopStart).padding(top = arrowTop, start = 6.dp),
                )
            }
            if (scroll.value < scroll.maxValue) {
                CarouselArrow(
                    forward = true,
                    onClick = { scope.launch { scroll.animateScrollTo((scroll.value + shift).toInt().coerceAtMost(scroll.maxValue)) } },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = arrowTop, end = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun CarouselArrow(forward: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 4.dp,
        modifier = modifier.size(40.dp),
    ) {
        IconButton(onClick = onClick) {
            Icon(
                if (forward) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(if (forward) Res.string.photobooth_museum_next else Res.string.photobooth_museum_previous),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * [source] as each camera would print it: colour, grain, vignette, its print shape cropped and its frame and date
 * stamp, with the long edge of the picture at [edge] pixels. The stamp reads [takenAtMillis] in [zone]: a fixed day
 * by default, so the editor's cards always look the same. Runs off the main thread; a camera whose sample fails is
 * left out of the result.
 */
suspend fun renderMuseumSamples(
    source: PhotoFrame,
    cameras: List<VintageCamera>,
    edge: Int = 320,
    takenAtMillis: Long = SAMPLE_TAKEN_AT_MILLIS,
    zone: ZoneId = ZoneOffset.UTC,
): Map<String, ImageBitmap> =
    withContext(Dispatchers.Default) {
        val small = PhotoFrameOps.scaleToMaxEdge(source, edge)
        val result = LinkedHashMap<String, ImageBitmap>()
        var failed = 0
        var failure: String? = null
        cameras.forEachIndexed { index, camera ->
            currentCoroutineContext().ensureActive()
            runCatching {
                val look = ResolvedLook(camera.look, camera.format, camera.frame, camera.dateStamp, camera.darkStrip, camera.id)
                val shot = PhotoComposer.prepareShot(small, PhotoBoothMode.SINGLE, look, LookRenderer(camera.look), index + 1)
                val print = PhotoComposer.compose(
                    PhotoBoothMode.SINGLE, listOf(shot), look, PhotoOverlays(), takenAtMillis, zone,
                    shotsAreHandedOver = true,
                )
                PhotoFrameCodec.toImageBitmap(print)
            }.onFailure {
                // A panel closed during the render stops here instead of finishing the other cameras.
                if (it is CancellationException) throw it
                failed++
                if (failure == null) failure = it::class.simpleName
            }
                .getOrNull()?.let { result[camera.id] = it }
        }
        if (failed > 0) AppLogger.w("PhotoBooth", "Museum samples: $failed camera(s) could not be rendered ($failure)")
        result
    }
