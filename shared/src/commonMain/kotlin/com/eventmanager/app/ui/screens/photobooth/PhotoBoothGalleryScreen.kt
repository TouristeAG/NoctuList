package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.grid.itemsIndexed
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminTween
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.photobooth.share.ShareReadiness
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.photobooth_discard
import com.eventmanager.app.resources.photobooth_finish
import com.eventmanager.app.resources.photobooth_gallery_title
import com.eventmanager.app.resources.photobooth_open_photo
import com.eventmanager.app.resources.photobooth_recover_none
import com.eventmanager.app.resources.photobooth_recover_one
import com.eventmanager.app.resources.photobooth_recover_other
import com.eventmanager.app.resources.photobooth_recover_too_many
import com.eventmanager.app.resources.photobooth_share_not_published
import com.eventmanager.app.resources.photobooth_share_not_signed_in
import com.eventmanager.app.resources.photobooth_selected_count
import com.eventmanager.app.resources.photobooth_take_more
import org.jetbrains.compose.resources.stringResource

/**
 * Screen 5: the photos of this session. A tap selects a photo; the corner button opens it large, where it can be
 * discarded. The count and the actions stay at the bottom while the grid scrolls. [shareReadiness] is null when the
 * booth cannot share at all: the bar is then the stage 1 one.
 */
@Composable
internal fun PhotoBoothGalleryScreen(
    photos: List<SessionPhoto>,
    selectedIds: Set<String>,
    openedId: String?,
    onOpenedChange: (String?) -> Unit,
    onToggleSelected: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onTakeMore: () -> Unit,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    shareReadiness: ShareReadiness? = null,
    onRecover: () -> Unit = {},
) {
    // Decoded thumbnails, kept while the gallery is open and released with it.
    val cache = remember { mutableMapOf<String, ImageBitmap>() }
    DisposableEffect(Unit) { onDispose { cache.clear() } }
    LaunchedEffect(photos) {
        val ids = photos.map { it.id }.toSet()
        cache.keys.retainAll { key -> key.removeSuffix("_t") in ids }
    }
    val opened = photos.firstOrNull { it.id == openedId }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp
        val wideBar = maxWidth >= 900.dp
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
            val entrance = rememberAdminEntrance(Unit)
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
                itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
                    GalleryTile(
                        photo = photo,
                        selected = photo.id in selectedIds,
                        cache = cache,
                        onToggle = { onToggleSelected(photo.id) },
                        onOpen = { onOpenedChange(photo.id) },
                        // The prints come in one after the other when the gallery opens; a discarded one slides out.
                        modifier = Modifier.adminEntrance(index, entrance = entrance).then(if (adminMotionOn()) Modifier.animateItem() else Modifier),
                    )
                }
            }
            GalleryBottomBar(selectedIds.size, onTakeMore, onFinish, onRecover, shareReadiness, wideBar = wideBar, compact = compact)
        }
        AnimatedVisibility(visible = opened != null, enter = fadeIn(adminTween(180)), exit = fadeOut(adminTween(180))) {
            rememberLastNonNull(opened)?.let { photo ->
                PhotoViewer(
                    photo = photo,
                    onClose = { onOpenedChange(null) },
                    onDiscard = {
                        onOpenedChange(null)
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
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bitmap = rememberSessionPhotoBitmap(photo, thumbnail = true, cache = cache)
    val scale by animateFloatAsState(
        if (selected) 0.95f else 1f,
        if (adminMotionOn()) spring(dampingRatio = 0.45f, stiffness = 500f) else snap(),
        label = "tile_scale",
    )
    val container by animateColorAsState(
        if (selected) colors.primaryContainer else adminCardColor(), adminTween(160), label = "tile_bg",
    )
    val cardShape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(0.82f)
            .scale(scale)
            .clip(cardShape)
            .background(container)
            .border(
                if (selected) 3.dp else 1.dp,
                if (selected) colors.primary else adminBorderColor(),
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
            color = adminFieldColor(),
            contentColor = colors.onSurface,
            border = BorderStroke(1.dp, adminBorderColor()),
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
    val fill by animateColorAsState(if (selected) colors.primary else colors.surface, adminTween(160), label = "badge_fill")
    val motion = adminMotionOn()
    Box(
        modifier
            .size(36.dp)
            .selectPop(selected)
            .shadow(if (selected) 4.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(fill)
            .border(2.dp, if (selected) colors.primary else colors.outline.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // The check draws in with a bounce when the photo is picked.
        AnimatedVisibility(
            visible = selected,
            enter = if (motion) scaleIn(spring(dampingRatio = 0.4f, stiffness = 600f), initialScale = 0.3f) + fadeIn(tween(120)) else EnterTransition.None,
            exit = if (motion) scaleOut(tween(120), targetScale = 0.5f) + fadeOut(tween(120)) else ExitTransition.None,
        ) {
            Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * The count and the actions. With sharing in service (or not known yet) "Get N photos" is the main action; when it
 * is known to be out of service, one sentence says why and the bar is the stage 1 one.
 */
@Composable
private fun GalleryBottomBar(
    selectedCount: Int,
    onTakeMore: () -> Unit,
    onFinish: () -> Unit,
    onRecover: () -> Unit,
    shareReadiness: ShareReadiness?,
    wideBar: Boolean,
    compact: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val unavailable = when (shareReadiness) {
        ShareReadiness.NOT_PUBLISHED -> stringResource(Res.string.photobooth_share_not_published)
        ShareReadiness.NOT_SIGNED_IN -> stringResource(Res.string.photobooth_share_not_signed_in)
        else -> null
    }
    val canOffer = shareReadiness != null && unavailable == null
    val tooMany = canOffer && selectedCount > PhotoBoothShare.MAX_PHOTOS_PER_LINK
    val notice = unavailable
        ?: if (tooMany) stringResource(Res.string.photobooth_recover_too_many, PhotoBoothShare.MAX_PHOTOS_PER_LINK) else null
    val recoverLabel = when (selectedCount) {
        0 -> stringResource(Res.string.photobooth_recover_none)
        1 -> stringResource(Res.string.photobooth_recover_one)
        else -> stringResource(Res.string.photobooth_recover_other, selectedCount)
    }
    val recoverEnabled = selectedCount in 1..PhotoBoothShare.MAX_PHOTOS_PER_LINK
    Surface(
        color = adminCardColor(),
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, adminBorderColor()),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val count = stringResource(Res.string.photobooth_selected_count, selectedCount)
        val side = if (compact) 16.dp else 28.dp
        Column(Modifier.padding(horizontal = side, vertical = if (compact) 16.dp else 18.dp)) {
            if (notice != null) {
                GalleryNotice(notice, warning = tooMany)
                Spacer(Modifier.height(if (compact) 12.dp else 14.dp))
            }
            when {
                wideBar -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SelectedCount(count, Modifier.weight(1f))
                    BoothButton(stringResource(Res.string.photobooth_take_more), onTakeMore, icon = Icons.Default.PhotoCamera)
                    if (canOffer) {
                        BoothButton(stringResource(Res.string.photobooth_finish), onFinish, Modifier.widthIn(min = 160.dp))
                        BoothButton(
                            recoverLabel, onRecover, Modifier.widthIn(min = 280.dp), primary = true,
                            icon = Icons.Outlined.QrCode2, enabled = recoverEnabled,
                        )
                    } else {
                        BoothButton(stringResource(Res.string.photobooth_finish), onFinish, Modifier.width(220.dp), primary = true)
                    }
                }
                canOffer -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SelectedCount(count)
                    BoothButton(
                        recoverLabel, onRecover, Modifier.fillMaxWidth(), primary = true,
                        icon = Icons.Outlined.QrCode2, height = 60.dp, enabled = recoverEnabled,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BoothButton(stringResource(Res.string.photobooth_take_more), onTakeMore, Modifier.weight(1f), height = 60.dp)
                        BoothButton(stringResource(Res.string.photobooth_finish), onFinish, Modifier.weight(1f), height = 60.dp)
                    }
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SelectedCount(count)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BoothButton(stringResource(Res.string.photobooth_take_more), onTakeMore, Modifier.weight(1f), height = 60.dp)
                        BoothButton(stringResource(Res.string.photobooth_finish), onFinish, Modifier.weight(1f), primary = true, height = 60.dp)
                    }
                }
            }
        }
    }
}

/** One line above the actions: why the photos cannot be retrieved, or that the selection is too large. */
@Composable
private fun GalleryNotice(text: String, warning: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (warning) colors.tertiaryContainer else colors.surfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (warning) colors.onTertiaryContainer else colors.onSurfaceVariant
        Icon(Icons.Outlined.Info, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun SelectedCount(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).popOn(text).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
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
            PhotoPrint(photo, Modifier.weight(1f, fill = false).fillMaxWidth(), tilt = 0f, developing = false)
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
