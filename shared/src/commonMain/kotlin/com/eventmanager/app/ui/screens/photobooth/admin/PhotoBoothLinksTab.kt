package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.admin.PhotoBoothLinkRecord
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_admin_close_failed
import com.eventmanager.app.resources.photobooth_admin_close_left_one
import com.eventmanager.app.resources.photobooth_admin_close_left_other
import com.eventmanager.app.resources.photobooth_admin_close_link
import com.eventmanager.app.resources.photobooth_admin_close_link_confirm
import com.eventmanager.app.resources.photobooth_admin_link_closed_on
import com.eventmanager.app.resources.photobooth_admin_link_created
import com.eventmanager.app.resources.photobooth_admin_link_expired_on
import com.eventmanager.app.resources.photobooth_admin_no_link
import com.eventmanager.app.resources.photobooth_admin_section_ended
import com.eventmanager.app.resources.photobooth_admin_section_open
import com.eventmanager.app.resources.photobooth_retry
import com.eventmanager.app.resources.photobooth_shared_until
import com.eventmanager.app.ui.screens.cloakroom.CloakroomConfirmDialog
import com.eventmanager.app.ui.utils.getResponsiveCardElevation
import com.eventmanager.app.ui.utils.getResponsiveCardPadding
import com.eventmanager.app.ui.utils.isCompactScreen
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** What went wrong with the last "close the link". */
internal sealed interface CloseProblem {
    data object LinkNotClosed : CloseProblem
    data class PhotosLeftOpen(val link: PhotoBoothLinkRecord, val count: Int) : CloseProblem
}

@Stable
internal class PhotoBoothLinksState(closing: PhotoBoothLinkRecord? = null, problem: CloseProblem? = null) {
    var closing by mutableStateOf(closing)
    var busyId by mutableStateOf<String?>(null)
    var problem by mutableStateOf(problem)
}

/** Open links first, newest first; below, the closed and expired ones, greyed, until the server removes them. */
@Composable
internal fun PhotoBoothLinksTab(
    links: List<PhotoBoothLinkRecord>,
    state: PhotoBoothLinksState,
    thumbnails: ThumbnailCache,
    actions: PhotoBoothAdminActions?,
    zone: ZoneId,
    now: () -> Long,
) {
    val scope = rememberCoroutineScope()
    val at = now()
    val (open, ended) = remember(links, at / 60_000) {
        links.sortedByDescending { it.createdAtMillis }.partition { it.isOpen(at) }
    }

    fun close(link: PhotoBoothLinkRecord) {
        val run = actions ?: return
        state.closing = null
        state.problem = null
        state.busyId = link.id
        scope.launch {
            val outcome = withContext(Dispatchers.Default) { run.closeLink(link) }
            state.busyId = null
            state.problem = when {
                !outcome.linkClosed -> CloseProblem.LinkNotClosed
                outcome.photosLeftOpen > 0 -> CloseProblem.PhotosLeftOpen(link, outcome.photosLeftOpen)
                else -> null
            }
        }
    }

    if (links.isEmpty() && state.problem == null) {
        EmptyState(Icons.Outlined.LinkOff, stringResource(Res.string.photobooth_admin_no_link))
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            state.problem?.let { problem ->
                item(key = "problem") {
                    when (problem) {
                        CloseProblem.LinkNotClosed -> ProblemBanner(
                            text = stringResource(Res.string.photobooth_admin_close_failed),
                            onDismiss = { state.problem = null },
                        )
                        is CloseProblem.PhotosLeftOpen -> ProblemBanner(
                            text = if (problem.count == 1) stringResource(Res.string.photobooth_admin_close_left_one)
                            else stringResource(Res.string.photobooth_admin_close_left_other, problem.count),
                            onDismiss = { state.problem = null },
                            action = {
                                TextButton(
                                    onClick = { close(problem.link) },
                                    enabled = state.busyId == null,
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
                                ) {
                                    Text(stringResource(Res.string.photobooth_retry), fontWeight = FontWeight.Bold)
                                }
                            },
                        )
                    }
                }
            }
            if (open.isNotEmpty()) {
                item(key = "open") { SectionTitle(stringResource(Res.string.photobooth_admin_section_open), open.size, first = true) }
                items(open, key = { it.id }) { link ->
                    LinkCard(link, open = true, busy = state.busyId == link.id, thumbnails, zone, onClose = { state.closing = link })
                }
            }
            if (ended.isNotEmpty()) {
                item(key = "ended") { SectionTitle(stringResource(Res.string.photobooth_admin_section_ended), ended.size, first = open.isEmpty()) }
                items(ended, key = { it.id }) { link ->
                    LinkCard(link, open = false, busy = false, thumbnails, zone, onClose = {})
                }
            }
        }
    }

    state.closing?.let { link ->
        CloakroomConfirmDialog(
            title = stringResource(Res.string.photobooth_admin_close_link),
            message = stringResource(Res.string.photobooth_admin_close_link_confirm),
            confirmLabel = stringResource(Res.string.photobooth_admin_close_link),
            confirmIcon = Icons.Outlined.LinkOff,
            destructive = true,
            onConfirm = { close(link) },
            onDismiss = { state.closing = null },
        )
    }
}

@Composable
private fun SectionTitle(text: String, count: Int, first: Boolean) {
    Row(Modifier.padding(top = if (first) 0.dp else 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "  ·  $count",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LinkCard(
    link: PhotoBoothLinkRecord,
    open: Boolean,
    busy: Boolean,
    thumbnails: ThumbnailCache,
    zone: ZoneId,
    onClose: () -> Unit,
) {
    val compact = isCompactScreen()
    val locale = appLocale()
    val colors = MaterialTheme.colorScheme
    val (endDay, endTime) = dateAndTime(link.closedAtMillis?.takeIf { !open } ?: link.expiresAtMillis, locale, zone)
    val (createdDay, createdTime) = dateAndTime(link.createdAtMillis, locale, zone)
    val statusLine = when {
        open -> stringResource(Res.string.photobooth_shared_until, endDay, endTime)
        link.closedAtMillis != null || link.status == PhotoBoothShare.STATUS_CLOSED ->
            stringResource(Res.string.photobooth_admin_link_closed_on, endDay, endTime)
        else -> stringResource(Res.string.photobooth_admin_link_expired_on, endDay, endTime)
    }
    val button: @Composable (Modifier) -> Unit = { m ->
        OutlinedButton(
            onClick = onClose,
            enabled = !busy,
            modifier = m,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
            border = BorderStroke(1.dp, colors.error.copy(alpha = if (busy) 0.25f else 0.6f)),
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.error)
            } else {
                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.photobooth_admin_close_link), maxLines = 1)
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (open) minOf(getResponsiveCardElevation(), 2.dp) else 0.dp),
        colors = if (open) CardDefaults.cardColors() else CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Column(Modifier.padding(getResponsiveCardPadding())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.alpha(if (open) 1f else 0.5f)) {
                    PrintFan(link.photos.map { it.id }, thumbnails)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f).alpha(if (open) 1f else 0.7f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(photoCountText(link.photos.size), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconLine(if (open) Icons.Outlined.Schedule else Icons.Outlined.History, statusLine, strong = open)
                    Text(
                        stringResource(Res.string.photobooth_admin_link_created, createdDay, createdTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp),
                    )
                }
                if (open && !compact) {
                    Spacer(Modifier.width(12.dp))
                    button(Modifier)
                }
            }
            if (open && compact) {
                Spacer(Modifier.height(12.dp))
                button(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun IconLine(icon: ImageVector, text: String, strong: Boolean) {
    val color = if (strong) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 2.dp).size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) FontWeight.Medium else FontWeight.Normal,
            color = color,
        )
    }
}

/** Up to three of the link's photos, fanned like the prints on the booth's table. */
@Composable
private fun PrintFan(ids: List<String>, thumbnails: ThumbnailCache) {
    val shown = ids.take(3)
    val tilts = listOf(-8f, 6f, 0f)
    val offsets = listOf(-10, 10, 0)
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(width = 76.dp, height = 64.dp), contentAlignment = Alignment.Center) {
        shown.forEachIndexed { i, id ->
            val slot = if (shown.size == 1) 2 else i
            val thumb = rememberThumb(id, thumbnails)
            Box(
                Modifier
                    .offset(x = offsets[slot].dp)
                    .rotate(tilts[slot])
                    .size(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceContainerHighest)
                    .border(2.dp, colors.surface, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                when (thumb) {
                    is Thumb.Ready -> Image(thumb.bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(2.dp).clip(RoundedCornerShape(4.dp)))
                    Thumb.Failed -> Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
                    Thumb.Loading -> Unit
                }
            }
        }
    }
}
