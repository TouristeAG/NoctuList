package com.eventmanager.app.ui.screens.photobooth.admin

import com.eventmanager.app.ui.screens.photobooth.linkEndParts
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.eventmanager.app.photobooth.admin.AdminCloseProblem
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
import com.eventmanager.app.ui.utils.getResponsiveCardPadding
import com.eventmanager.app.ui.utils.isCompactScreen
import java.time.ZoneId
import org.jetbrains.compose.resources.stringResource

/** The link waiting for the admin's confirmation; the running closing lives in the view model's runner. */
@Stable
internal class PhotoBoothLinksState(closing: PhotoBoothLinkRecord? = null) {
    var closing by mutableStateOf(closing)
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
    val run by (actions?.runner?.state ?: IdleAdminRunState).collectAsState()
    // One closing at a time, and none while a link is being created over possibly the same photos.
    val busy = run.closingId != null || run.creating
    val at = now()
    val (open, ended) = remember(links, at / 60_000) {
        links.sortedByDescending { it.createdAtMillis }.partition { it.isOpen(at) }
    }

    fun close(link: PhotoBoothLinkRecord) {
        state.closing = null
        // Refused while another closing runs; the buttons are disabled then anyway.
        actions?.runner?.close(link, links)
    }

    if (links.isEmpty() && run.closeProblem == null) {
        EmptyState(Icons.Outlined.LinkOff, stringResource(Res.string.photobooth_admin_no_link))
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 920.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            run.closeProblem?.let { problem ->
                item(key = "problem") {
                    when (problem) {
                        AdminCloseProblem.LinkNotClosed -> ProblemBanner(
                            text = stringResource(Res.string.photobooth_admin_close_failed),
                            onDismiss = { actions?.runner?.dismissCloseProblem() },
                        )
                        is AdminCloseProblem.PhotosLeftOpen -> ProblemBanner(
                            text = if (problem.count == 1) stringResource(Res.string.photobooth_admin_close_left_one)
                            else stringResource(Res.string.photobooth_admin_close_left_other, problem.count),
                            onDismiss = { actions?.runner?.dismissCloseProblem() },
                            action = {
                                TextButton(
                                    onClick = { close(problem.link) },
                                    enabled = !busy,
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
                    LinkCard(link, open = true, closing = run.closingId == link.id, enabled = !busy, thumbnails, zone, onClose = { state.closing = link })
                }
            }
            if (ended.isNotEmpty()) {
                item(key = "ended") { SectionTitle(stringResource(Res.string.photobooth_admin_section_ended), ended.size, first = open.isEmpty()) }
                items(ended, key = { it.id }) { link ->
                    LinkCard(link, open = false, closing = false, enabled = false, thumbnails, zone, onClose = {})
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
    closing: Boolean,
    enabled: Boolean,
    thumbnails: ThumbnailCache,
    zone: ZoneId,
    onClose: () -> Unit,
) {
    val compact = isCompactScreen()
    val locale = appLocale()
    val colors = MaterialTheme.colorScheme
    val (endDay, endTime) = linkEndParts(link.closedAtMillis?.takeIf { !open } ?: link.expiresAtMillis, locale, zone)
    val (createdDay, createdTime) = linkEndParts(link.createdAtMillis, locale, zone)
    val statusLine = when {
        open -> stringResource(Res.string.photobooth_shared_until, endDay, endTime)
        link.closedAtMillis != null || link.status == PhotoBoothShare.STATUS_CLOSED ->
            stringResource(Res.string.photobooth_admin_link_closed_on, endDay, endTime)
        else -> stringResource(Res.string.photobooth_admin_link_expired_on, endDay, endTime)
    }
    val button: @Composable (Modifier) -> Unit = { m ->
        OutlinedButton(
            onClick = onClose,
            enabled = enabled,
            modifier = m,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
            border = BorderStroke(1.dp, colors.error.copy(alpha = if (enabled) 0.6f else 0.25f)),
        ) {
            if (closing) {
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
        // Flat, in the admin cards' colour, like the rest of the PhotoBooth's admin screens.
        shape = com.eventmanager.app.ui.components.admin.AdminShapes.row,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = com.eventmanager.app.ui.components.admin.adminCardColor()),
        border = androidx.compose.foundation.BorderStroke(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor()),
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
