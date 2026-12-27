package com.eventmanager.app.ui.screens.photobooth.admin

import com.eventmanager.app.photobooth.share.LinkMailResult
import androidx.compose.material3.SelectableDates
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.eventmanager.app.resources.photobooth_admin_use_unanswered
import com.eventmanager.app.resources.photobooth_admin_use_personal
import com.eventmanager.app.resources.photobooth_admin_use_allowed
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.admin.PhotoBoothAdmin
import com.eventmanager.app.photobooth.admin.PhotoBoothAdminStorage
import com.eventmanager.app.photobooth.admin.PhotoBoothGalleryModel
import com.eventmanager.app.photobooth.admin.PhotoBoothPhotoRecord
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.delete
import com.eventmanager.app.resources.ok
import com.eventmanager.app.resources.photobooth_admin_create_link
import com.eventmanager.app.resources.photobooth_admin_delete_before
import com.eventmanager.app.resources.photobooth_admin_delete_failed_one
import com.eventmanager.app.resources.photobooth_admin_delete_failed_other
import com.eventmanager.app.resources.photobooth_admin_delete_one
import com.eventmanager.app.resources.photobooth_admin_delete_other
import com.eventmanager.app.resources.photobooth_admin_deleting
import com.eventmanager.app.resources.photobooth_admin_no_photo
import com.eventmanager.app.resources.photobooth_admin_photo_failed
import com.eventmanager.app.resources.photobooth_admin_purge_none
import com.eventmanager.app.resources.photobooth_admin_purge_one
import com.eventmanager.app.resources.photobooth_admin_purge_other
import com.eventmanager.app.resources.photobooth_admin_purge_title
import com.eventmanager.app.resources.photobooth_admin_select
import com.eventmanager.app.resources.photobooth_admin_too_many
import com.eventmanager.app.resources.photobooth_admin_whole_day
import com.eventmanager.app.resources.photobooth_selected_count
import com.eventmanager.app.resources.close
import com.eventmanager.app.ui.components.EventDatePickerDialog
import com.eventmanager.app.ui.screens.cloakroom.CloakroomConfirmDialog
import com.eventmanager.app.ui.screens.cloakroom.CloakroomDialogShell
import com.eventmanager.app.ui.utils.isCompactScreen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/** Everything the gallery tab remembers between two recompositions; kept outside so every state can be drawn. */
@Stable
internal class PhotoBoothGalleryState(
    model: PhotoBoothGalleryModel = PhotoBoothGalleryModel(),
    selecting: Boolean = false,
    purgeDate: LocalDate? = null,
    openedId: String? = null,
    confirmDelete: List<String>? = null,
) {
    var model by mutableStateOf(model)
    var selecting by mutableStateOf(selecting)
    var openedId by mutableStateOf(openedId)
    var confirmDelete by mutableStateOf(confirmDelete)
    var pickingPurgeDate by mutableStateOf(false)
    var purgeDate by mutableStateOf(purgeDate)
    var linkPhotos by mutableStateOf<List<PhotoBoothPhotoRecord>?>(null)
}

/** A thumbnail as the gallery shows it: still loading, there, or unreadable (a neutral tile). */
internal sealed interface Thumb {
    data object Loading : Thumb
    data class Ready(val bitmap: ImageBitmap) : Thumb
    data object Failed : Thumb
}

/**
 * The thumbnails read so far, at most [MAX] in memory (the least recently shown leave first), and no more than
 * four reads at a time. A failed read is not remembered: the tile tries again the next time it is shown.
 */
internal class ThumbnailCache(private val storage: PhotoBoothAdminStorage?) {
    private val map = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > MAX
    }
    private val reads = Semaphore(4)

    fun cached(id: String): ImageBitmap? = synchronized(map) { map[id] }

    suspend fun load(id: String): ImageBitmap? {
        cached(id)?.let { return it }
        val source = storage ?: return null
        val bitmap = reads.withPermit {
            cached(id) ?: withContext(Dispatchers.Default) { decodeJpeg(source.thumbBytes(id)) }
        } ?: return null
        synchronized(map) { map[id] = bitmap }
        return bitmap
    }

    companion object {
        const val MAX = 200
    }
}

@OptIn(ExperimentalResourceApi::class)
internal fun decodeJpeg(bytes: ByteArray?): ImageBitmap? = try {
    bytes?.decodeToImageBitmap()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

@Composable
internal fun rememberThumb(id: String, cache: ThumbnailCache): Thumb {
    val state by produceState<Thumb>(cache.cached(id)?.let { Thumb.Ready(it) } ?: Thumb.Loading, id, cache) {
        if (value is Thumb.Ready) return@produceState
        value = cache.load(id)?.let { Thumb.Ready(it) } ?: Thumb.Failed
    }
    return state
}

@Composable
internal fun PhotoBoothGalleryTab(
    photos: List<PhotoBoothPhotoRecord>,
    state: PhotoBoothGalleryState,
    thumbnails: ThumbnailCache,
    storage: PhotoBoothAdminStorage?,
    actions: PhotoBoothAdminActions?,
    defaultLinkHours: Int,
    mailAvailable: Boolean,
    onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> LinkMailResult)?,
    zone: ZoneId,
) {
    val compact = isCompactScreen()
    val run by (actions?.runner?.state ?: IdleAdminRunState).collectAsState()
    val download = rememberGalleryDownload(actions?.runner?.downloads, zone)
    val days = remember(photos, zone) { state.model.days(photos, zone) }
    val byId = remember(photos) { photos.associateBy { it.id } }
    // A photo deleted elsewhere leaves the selection, and the large view if it was open.
    LaunchedEffect(byId) {
        state.model = state.model.keepOnly(byId.keys)
        state.openedId?.let { if (it !in byId) state.openedId = null }
    }

    fun delete(ids: List<String>) {
        val runner = actions?.runner ?: return
        state.confirmDelete = null
        // Refused while another deletion runs; the buttons are disabled then anyway.
        runner.delete(ids)
    }

    // A deletion that ended without failure leaves the selection mode; seen on the main thread, from the state.
    var deletesSeen by remember { mutableIntStateOf(run.deletesDone) }
    LaunchedEffect(run.deletesDone) {
        if (run.deletesDone != deletesSeen) {
            deletesSeen = run.deletesDone
            if (run.lastDeleteFailed == 0) {
                state.model = state.model.clear()
                state.selecting = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (state.selecting) {
            SelectionBar(
                count = state.model.selected.size,
                // A closing changes the end time of the same photos: a new link waits for it.
                canLink = state.model.canCreateLink && run.closingId == null,
                tooMany = state.model.tooManyForLink,
                enabled = !run.deleting,
                compact = compact,
                download = {
                    SelectionDownloadButton(download, { photos.filter { it.id in state.model.selected } }, state.model.selected.size, compact)
                },
                onDelete = { state.confirmDelete = state.model.selected.toList() },
                onLink = { state.linkPhotos = photos.filter { it.id in state.model.selected } },
                onDone = {
                    state.model = state.model.clear()
                    state.selecting = false
                },
            )
        } else if (photos.isNotEmpty()) {
            // On a phone the second button takes the rest of the row, so its label stays on one line.
            val padding = if (compact) PaddingValues(horizontal = 12.dp, vertical = 8.dp) else ButtonDefaults.ContentPadding
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
                OutlinedButton(onClick = { state.selecting = true }, enabled = !run.deleting, contentPadding = padding) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.photobooth_admin_select))
                }
                OutlinedButton(
                    onClick = { state.pickingPurgeDate = true },
                    enabled = !run.deleting,
                    contentPadding = padding,
                    modifier = if (compact) Modifier.weight(1f) else Modifier,
                ) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.photobooth_admin_delete_before), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (run.deleting) {
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(Res.string.photobooth_admin_deleting),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (run.failedDeletes > 0) {
            Spacer(Modifier.height(12.dp))
            ProblemBanner(
                text = if (run.failedDeletes == 1) stringResource(Res.string.photobooth_admin_delete_failed_one)
                else stringResource(Res.string.photobooth_admin_delete_failed_other, run.failedDeletes),
                onDismiss = { actions?.runner?.dismissDeleteFailures() },
            )
        }
        GalleryDownloadStatus(download)
        Spacer(Modifier.height(16.dp))

        if (photos.isEmpty()) {
            EmptyState(Icons.Outlined.PhotoLibrary, stringResource(Res.string.photobooth_admin_no_photo))
        } else {
            val locale = appLocale()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (compact) 104.dp else 148.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                days.forEachIndexed { index, day ->
                    item(key = "day-${day.date}", span = { GridItemSpan(maxLineSpan) }) {
                        DayHeader(
                            title = dayTitle(day.date, locale),
                            count = day.photos.size,
                            first = index == 0,
                            selecting = state.selecting,
                            allSelected = state.model.isDaySelected(day),
                            onToggleDay = { state.model = state.model.selectDay(day) },
                        )
                    }
                    items(day.photos, key = { it.id }) { photo ->
                        PhotoTile(
                            thumb = rememberThumb(photo.id, thumbnails),
                            time = timeOf(photo.takenAtMillis, locale, zone),
                            selecting = state.selecting,
                            selected = photo.id in state.model.selected,
                            useAllowed = photo.useAllowed,
                            onClick = {
                                if (state.selecting) state.model = state.model.toggle(photo.id) else state.openedId = photo.id
                            },
                        )
                    }
                }
            }
        }
    }

    state.openedId?.let { byId[it] }?.let { photo ->
        PhotoViewerDialog(
            photo = photo,
            storage = storage,
            zone = zone,
            deleteEnabled = !run.deleting,
            linkEnabled = run.closingId == null,
            download = download,
            onDelete = { state.confirmDelete = listOf(photo.id) },
            onLink = { state.linkPhotos = listOf(photo) },
            onDismiss = { state.openedId = null },
        )
    }

    state.confirmDelete?.let { ids ->
        CloakroomConfirmDialog(
            title = stringResource(Res.string.delete),
            message = if (ids.size == 1) stringResource(Res.string.photobooth_admin_delete_one)
            else stringResource(Res.string.photobooth_admin_delete_other, ids.size),
            confirmLabel = stringResource(Res.string.delete),
            confirmIcon = Icons.Outlined.Delete,
            destructive = true,
            onConfirm = {
                state.openedId?.let { if (it in ids) state.openedId = null }
                delete(ids)
            },
            onDismiss = { state.confirmDelete = null },
        )
    }

    if (state.pickingPurgeDate) {
        PurgeDatePicker(
            zone = zone,
            onPicked = {
                state.pickingPurgeDate = false
                state.purgeDate = it
            },
            onDismiss = { state.pickingPurgeDate = false },
        )
    }

    state.purgeDate?.let { date ->
        val cutoff = PhotoBoothGalleryModel.startOfDay(date, zone)
        // The photos counted are the very ones deleted.
        val concerned = remember(photos, cutoff) { PhotoBoothAdmin.olderThan(photos, cutoff).map { it.id } }
        val count = concerned.size
        val dateText = shortDate(date, appLocale())
        val title = stringResource(Res.string.photobooth_admin_purge_title, dateText)
        if (count == 0) {
            CloakroomDialogShell(title = title, onDismiss = { state.purgeDate = null }, desktopMaxWidth = 420.dp) {
                Text(stringResource(Res.string.photobooth_admin_purge_none, dateText), style = MaterialTheme.typography.bodyLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(onClick = { state.purgeDate = null }, shape = RoundedCornerShape(12.dp)) {
                        Text(stringResource(Res.string.ok))
                    }
                }
            }
        } else {
            CloakroomConfirmDialog(
                title = title,
                message = if (count == 1) stringResource(Res.string.photobooth_admin_purge_one, dateText)
                else stringResource(Res.string.photobooth_admin_purge_other, count, dateText),
                confirmLabel = stringResource(Res.string.delete),
                confirmIcon = Icons.Outlined.DeleteSweep,
                destructive = true,
                onConfirm = {
                    state.purgeDate = null
                    delete(concerned)
                },
                onDismiss = { state.purgeDate = null },
            )
        }
    }

    // A creation still running or finished while the page was away comes back with its dialog.
    val pending = run.creating || run.createOutcome != null
    val linkChosen = if (pending) run.createPhotos else state.linkPhotos
    if (linkChosen != null && (pending || state.linkPhotos != null)) {
        PhotoBoothAdminLinkDialog(
            photoCount = linkChosen.size,
            defaultLinkHours = defaultLinkHours,
            creating = run.creating,
            outcome = run.createOutcome,
            onCreate = { hours -> actions?.let { it.runner.create(linkChosen, hours, it.siteKnown) } },
            mailAvailable = mailAvailable,
            onSendLink = onSendLink,
            zone = zone,
            onDismiss = { created ->
                state.linkPhotos = null
                actions?.runner?.dismissCreation()
                if (created) {
                    state.openedId = null
                    state.model = state.model.clear()
                    state.selecting = false
                }
            },
        )
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    canLink: Boolean,
    tooMany: Boolean,
    enabled: Boolean,
    compact: Boolean,
    download: @Composable () -> Unit,
    onDelete: () -> Unit,
    onLink: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val delete: @Composable (Modifier) -> Unit = { m ->
        OutlinedButton(
            onClick = onDelete,
            enabled = enabled && count > 0,
            modifier = m,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
            border = BorderStroke(1.dp, if (enabled && count > 0) colors.error.copy(alpha = 0.6f) else colors.outline.copy(alpha = 0.3f)),
        ) {
            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.delete), maxLines = 1)
        }
    }
    val link: @Composable (Modifier) -> Unit = { m ->
        Button(onClick = onLink, enabled = enabled && canLink, modifier = m) {
            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.photobooth_admin_create_link), maxLines = 1)
        }
    }
    Surface(shape = com.eventmanager.app.ui.components.admin.AdminShapes.row, color = colors.secondaryContainer, contentColor = colors.onSecondaryContainer, shadowElevation = com.eventmanager.app.ui.components.admin.adminLift()) {
        Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = if (compact || tooMany) 12.dp else 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDone) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                }
                Text(
                    stringResource(Res.string.photobooth_selected_count, count),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                download()
                if (!compact) {
                    Spacer(Modifier.width(10.dp))
                    delete(Modifier)
                    Spacer(Modifier.width(10.dp))
                    link(Modifier)
                }
            }
            if (compact) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    delete(Modifier.weight(1f))
                    link(Modifier.weight(1f))
                }
            }
            if (tooMany) {
                Text(
                    stringResource(Res.string.photobooth_admin_too_many, PhotoBoothShare.MAX_PHOTOS_PER_LINK),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                    textAlign = if (compact) TextAlign.Start else TextAlign.End,
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = if (compact) 8.dp else 0.dp),
                )
            }
        }
    }
}

@Composable
private fun DayHeader(
    title: String,
    count: Int,
    first: Boolean,
    selecting: Boolean,
    allSelected: Boolean,
    onToggleDay: () -> Unit,
) {
    val countText = photoCountText(count)
    val countStyle = MaterialTheme.typography.bodyMedium.toSpanStyle().copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(top = if (first) 0.dp else 16.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isCompactScreen()) {
            // On a phone the date takes the width: the count goes on its own line, without the dot.
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(countText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Text(
                buildAnnotatedString {
                    append(title)
                    withStyle(countStyle) { append("  ·  $countText") }
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
        if (selecting) {
            Spacer(Modifier.width(8.dp))
            FilterChip(
                selected = allSelected,
                onClick = onToggleDay,
                label = { Text(stringResource(Res.string.photobooth_admin_whole_day), maxLines = 1) },
                leadingIcon = if (allSelected) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun PhotoTile(thumb: Thumb, time: String, selecting: Boolean, selected: Boolean, useAllowed: Boolean?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .then(if (selected) Modifier.border(3.dp, colors.primary, shape) else Modifier),
    ) {
        when (thumb) {
            is Thumb.Ready -> Image(
                thumb.bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (selected) Modifier.padding(3.dp).clip(RoundedCornerShape(9.dp)) else Modifier),
            )
            Thumb.Failed -> Icon(
                Icons.Outlined.BrokenImage,
                contentDescription = null,
                tint = colors.outline,
                modifier = Modifier.align(Alignment.Center).size(28.dp),
            )
            Thumb.Loading -> Unit
        }
        Text(
            time,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
        // What the group answered about the use of the photo; nothing when it was never asked.
        if (useAllowed != null) {
            val label = stringResource(if (useAllowed) Res.string.photobooth_admin_use_allowed else Res.string.photobooth_admin_use_personal)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (useAllowed) UseAllowedGreen else Color.Black.copy(alpha = 0.6f))
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (useAllowed) Icons.Default.Check else Icons.Default.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (selecting) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.primary else Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, if (selected) colors.primary else Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private val UseAllowedGreen = Color(0xFF2E7D32)

/** One line saying what the group answered about the use of the photo, or that nobody answered. */
@Composable
private fun UseAnswerLine(useAllowed: Boolean?) {
    val colors = MaterialTheme.colorScheme
    val (icon, tint, text) = when (useAllowed) {
        true -> Triple(Icons.Default.Check, UseAllowedGreen, Res.string.photobooth_admin_use_allowed)
        false -> Triple(Icons.Default.Lock, colors.onSurface, Res.string.photobooth_admin_use_personal)
        null -> Triple(null, colors.onSurfaceVariant, Res.string.photobooth_admin_use_unanswered)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            stringResource(text),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (useAllowed == null) FontWeight.Normal else FontWeight.SemiBold,
            color = tint,
        )
    }
}

/** The photo in large, with what can be done with it. */
@Composable
private fun PhotoViewerDialog(
    photo: PhotoBoothPhotoRecord,
    storage: PhotoBoothAdminStorage?,
    zone: ZoneId,
    deleteEnabled: Boolean,
    linkEnabled: Boolean,
    download: GalleryDownload,
    onDelete: () -> Unit,
    onLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = appLocale()
    val taken = Instant.ofEpochMilli(photo.takenAtMillis).atZone(zone)
    val title = dayTitle(taken.toLocalDate(), locale) + " · " + timeOf(photo.takenAtMillis, locale, zone)
    val image by produceState<Thumb>(Thumb.Loading, photo.id, storage) {
        value = withContext(Dispatchers.Default) { decodeJpeg(storage?.photoBytes(photo.id)) }?.let { Thumb.Ready(it) } ?: Thumb.Failed
    }
    val ratio = if (photo.width > 0 && photo.height > 0) photo.width.toFloat() / photo.height else 0.75f
    CloakroomDialogShell(title = title, onDismiss = onDismiss, desktopMaxWidth = 720.dp) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .heightIn(max = 460.dp)
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                when (val shown = image) {
                    is Thumb.Ready -> Image(shown.bitmap, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    Thumb.Loading -> CircularProgressIndicator()
                    Thumb.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                        Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(Res.string.photobooth_admin_photo_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        UseAnswerLine(photo.useAllowed)
        // Three buttons do not fit side by side on a phone: there the download takes its own line.
        val compact = isCompactScreen()
        ViewerDownloadProblem(download)
        if (compact) ViewerDownloadButton(download, photo, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!compact) ViewerDownloadButton(download, photo, Modifier.weight(1.2f))
            OutlinedButton(
                onClick = onDelete,
                enabled = deleteEnabled,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = if (deleteEnabled) 0.6f else 0.25f)),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.delete), maxLines = 1)
            }
            Button(onClick = onLink, enabled = linkEnabled, modifier = Modifier.weight(1.4f), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.photobooth_admin_create_link), maxLines = 1)
            }
        }
    }
}

/** Days up to [last] included, in the picker's UTC days. */
@OptIn(ExperimentalMaterial3Api::class)
private class UpToDay(private val last: LocalDate) : SelectableDates {
    private val lastMillis = last.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= lastMillis
    override fun isSelectableYear(year: Int): Boolean = year <= last.year
}

/** The calendar of "delete before…"; the day picked is a local day of [zone]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PurgeDatePicker(zone: ZoneId, onPicked: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val today = remember(zone) { LocalDate.now(zone) }
    val pickerState = rememberDatePickerState(
        // The Material picker works in UTC days.
        initialSelectedDateMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = IntRange(today.year - 5, today.year),
        // A later day would mean "every photo" under a title that does not say so: the calendar stops at today.
        selectableDates = remember(today) { UpToDay(today) },
    )
    EventDatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { onPicked(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    ?: onDismiss()
            }) { Text(stringResource(Res.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
internal fun ProblemBanner(text: String, onDismiss: () -> Unit, action: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(14.dp), color = colors.errorContainer, contentColor = colors.onErrorContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
            action?.invoke()
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close), modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 420.dp).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(colors.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
