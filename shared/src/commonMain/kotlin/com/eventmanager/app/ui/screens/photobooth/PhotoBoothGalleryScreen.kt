package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.SessionPhoto
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.photobooth_discard
import com.eventmanager.app.resources.photobooth_finish
import com.eventmanager.app.resources.photobooth_gallery_title
import com.eventmanager.app.resources.photobooth_open_photo
import com.eventmanager.app.resources.photobooth_selected_count
import com.eventmanager.app.resources.photobooth_take_more
import org.jetbrains.compose.resources.stringResource

/**
 * Screen 5: the photos of this session. A tap selects a photo; the corner button opens it large, where it can be
 * discarded. The count and the two actions stay at the bottom while the grid scrolls.
 */
@Composable
internal fun PhotoBoothGalleryScreen(
    photos: List<SessionPhoto>,
    selectedIds: Set<String>,
    onToggleSelected: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onTakeMore: () -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    initiallyOpenedId: String? = null,
) {
    // Decoded thumbnails, kept while the gallery is open and released with it.
    val cache = remember { mutableMapOf<String, ImageBitmap>() }
    DisposableEffect(Unit) { onDispose { cache.clear() } }
    LaunchedEffect(photos) {
        val ids = photos.map { it.id }.toSet()
        cache.keys.retainAll { key -> key.removeSuffix("_t") in ids }
    }
    var openedId by remember { mutableStateOf(initiallyOpenedId) }
    val opened = photos.firstOrNull { it.id == openedId }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp
        Column(Modifier.fillMaxSize()) {
            BoothTopBar(
                onBack = onBack,
                title = {
                    Text(
                        text = stringResource(Res.string.photobooth_gallery_title),
                        style = boothText(MaterialTheme.typography.headlineSmall, FontWeight.ExtraBold, 0.3f),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                },
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (compact) 160.dp else 220.dp),
                contentPadding = PaddingValues(
                    start = if (compact) 16.dp else 28.dp,
                    end = if (compact) 16.dp else 28.dp,
                    top = 8.dp,
                    bottom = 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 22.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 22.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                items(photos, key = { it.id }) { photo ->
                    GalleryTile(
                        photo = photo,
                        selected = photo.id in selectedIds,
                        cache = cache,
                        onToggle = { onToggleSelected(photo.id) },
                        onOpen = { openedId = photo.id },
                    )
                }
            }
            GalleryBottomBar(selectedIds.size, onTakeMore, onFinish, compact)
        }
        AnimatedVisibility(visible = opened != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
            rememberLastNonNull(opened)?.let { photo ->
                PhotoViewer(
                    photo = photo,
                    onClose = { openedId = null },
                    onDiscard = {
                        openedId = null
                        onDiscard(photo.id)
                    },
                )
            }
        }
    }
}

/**
 * One photo in a card of the welcome screen's family: every card has the same size and holds the print at its real
 * proportions, so a strip and a square sit side by side without cropping either.
 */
@Composable
private fun GalleryTile(
    photo: SessionPhoto,
    selected: Boolean,
    cache: MutableMap<String, ImageBitmap>,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val bitmap = rememberSessionPhotoBitmap(photo, thumbnail = true, cache = cache)
    val scale by animateFloatAsState(if (selected) 0.96f else 1f, tween(160), label = "tile_scale")
    val container by animateColorAsState(
        if (selected) colors.primaryContainer else colors.surface, tween(160), label = "tile_bg",
    )
    val cardShape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(0.82f)
            .scale(scale)
            .clip(cardShape)
            .background(container)
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) colors.primary else colors.outline.copy(alpha = 0.28f),
                cardShape,
            )
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onToggle),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 26.dp), contentAlignment = Alignment.Center) {
            val printShape = RoundedCornerShape(3.dp)
            Box(
                Modifier
                    .aspectRatio(photo.width.toFloat() / photo.height)
                    .boothSoftShadow(3.dp, blur = 10.dp, offsetY = 4.dp, opacity = 0.3f)
                    .clip(printShape)
                    .background(Color(0xFFF4F1EA)),
            ) {
                if (bitmap != null) {
                    Image(bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            }
        }
        SelectionBadge(selected, Modifier.align(Alignment.TopEnd).padding(10.dp))
        Surface(
            onClick = onOpen,
            shape = CircleShape,
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.25f)),
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.OpenInFull, contentDescription = stringResource(Res.string.photobooth_open_photo), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun SelectionBadge(selected: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .size(36.dp)
            .shadow(if (selected) 4.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(if (selected) colors.primary else colors.surface)
            .border(2.dp, if (selected) colors.primary else colors.outline.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun GalleryBottomBar(selectedCount: Int, onTakeMore: () -> Unit, onFinish: () -> Unit, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surface,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.18f)),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val count = stringResource(Res.string.photobooth_selected_count, selectedCount)
        if (compact) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SelectedCount(count)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BoothButton(stringResource(Res.string.photobooth_take_more), onTakeMore, Modifier.weight(1f), height = 60.dp)
                    BoothButton(stringResource(Res.string.photobooth_finish), onFinish, Modifier.weight(1f), primary = true, height = 60.dp)
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SelectedCount(count, Modifier.weight(1f))
                BoothButton(stringResource(Res.string.photobooth_take_more), onTakeMore, icon = Icons.Default.PhotoCamera)
                BoothButton(stringResource(Res.string.photobooth_finish), onFinish, Modifier.width(220.dp), primary = true)
            }
        }
    }
}

@Composable
private fun SelectedCount(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = boothText(MaterialTheme.typography.titleLarge, FontWeight.ExtraBold, 0.2f),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One photo large over a dark veil, with the way to discard it. */
@Composable
private fun PhotoViewer(photo: SessionPhoto, onClose: () -> Unit, onDiscard: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(BoothStage.copy(alpha = 0.94f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
    ) {
        Column(
            Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 72.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            PhotoPrint(photo, Modifier.weight(1f, fill = false).fillMaxWidth(), tilt = 0f)
            BoothButton(
                text = stringResource(Res.string.photobooth_discard),
                onClick = onDiscard,
                icon = Icons.Outlined.DeleteOutline,
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(56.dp)) {
            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close), tint = Color.White)
        }
    }
}
