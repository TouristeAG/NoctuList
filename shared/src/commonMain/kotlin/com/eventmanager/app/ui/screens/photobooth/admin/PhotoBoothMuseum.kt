package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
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
}

/**
 * The museum as a row of cards the admin scrolls sideways, in the order of [cameras]. Every card has the height of
 * the tallest one. When first shown, the row scrolls to the selected card.
 */
@Composable
fun PhotoBoothMuseumCarousel(
    cameras: List<VintageCamera>,
    samples: Map<String, ImageBitmap>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val viewport = with(density) { maxWidth.toPx() }
        LaunchedEffect(Unit) {
            val index = cameras.indexOfFirst { it.id == selectedId }
            if (index < 0) return@LaunchedEffect
            // The scroll range is only known after the first measure.
            withTimeoutOrNull(1_000) { snapshotFlow { scroll.maxValue }.first { it > 0 } }
            val card = with(density) { CardWidth.toPx() }
            val gap = with(density) { CardGap.toPx() }
            scroll.scrollTo((index * (card + gap) + card / 2 - viewport / 2).toInt().coerceAtLeast(0))
        }
        Row(
            Modifier.horizontalScroll(scroll).height(IntrinsicSize.Max).padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) {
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
    }
}

/**
 * [source] as each camera would print it: colour, grain, vignette, its print shape cropped and its frame and date
 * stamp, with the long edge of the picture at [edge] pixels. Runs off the main thread; a camera whose sample fails
 * is left out of the result.
 */
suspend fun renderMuseumSamples(source: PhotoFrame, cameras: List<VintageCamera>, edge: Int = 320): Map<String, ImageBitmap> =
    withContext(Dispatchers.Default) {
        val small = PhotoFrameOps.scaleToMaxEdge(source, edge)
        val result = LinkedHashMap<String, ImageBitmap>()
        cameras.forEachIndexed { index, camera ->
            currentCoroutineContext().ensureActive()
            runCatching {
                val look = ResolvedLook(camera.look, camera.format, camera.frame, camera.dateStamp, camera.darkStrip, camera.id)
                val shot = PhotoComposer.prepareShot(small, PhotoBoothMode.SINGLE, look, LookRenderer(camera.look), index + 1)
                val print = PhotoComposer.compose(
                    PhotoBoothMode.SINGLE, listOf(shot), look, PhotoOverlays(), SAMPLE_TAKEN_AT_MILLIS, ZoneOffset.UTC,
                    shotsAreHandedOver = true,
                )
                PhotoFrameCodec.toImageBitmap(print)
            }.getOrNull()?.let { result[camera.id] = it }
        }
        result
    }
