package com.eventmanager.app.ui.components.announcements

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.LocalBar
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.announcements.Announcement
import com.eventmanager.app.data.announcements.AnnouncementSpace
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.ann_names_and
import com.eventmanager.app.resources.ann_space_admin
import com.eventmanager.app.resources.ann_space_cloakroom
import com.eventmanager.app.resources.ann_space_pos
import com.eventmanager.app.resources.ann_space_ticketing
import com.eventmanager.app.resources.ann_to
import com.eventmanager.app.resources.ann_to_all
import com.eventmanager.app.resources.ann_quick_default_1
import com.eventmanager.app.resources.ann_quick_default_2
import com.eventmanager.app.resources.ann_quick_default_3
import com.eventmanager.app.resources.ann_quick_default_4
import com.eventmanager.app.resources.ann_quick_default_5
import com.eventmanager.app.resources.ann_quick_default_6
import com.eventmanager.app.resources.ann_quick_default_7
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.format.DateTimeFormatter

/** "Admin", "Billetterie", "Bar", "Vestiaire"; null when an old version sent it. */
@Composable
fun announcementSpaceLabel(space: AnnouncementSpace?): String? = when (space) {
    AnnouncementSpace.ADMIN -> stringResource(Res.string.ann_space_admin)
    AnnouncementSpace.TICKETING -> stringResource(Res.string.ann_space_ticketing)
    AnnouncementSpace.POS -> stringResource(Res.string.ann_space_pos)
    AnnouncementSpace.CLOAKROOM -> stringResource(Res.string.ann_space_cloakroom)
    null -> null
}

fun announcementSpaceIcon(space: AnnouncementSpace?): ImageVector = when (space) {
    AnnouncementSpace.ADMIN -> Icons.Outlined.Shield
    AnnouncementSpace.TICKETING -> Icons.Outlined.ConfirmationNumber
    AnnouncementSpace.POS -> Icons.Outlined.LocalBar
    AnnouncementSpace.CLOAKROOM -> Icons.Outlined.Checkroom
    null -> Icons.Outlined.Campaign
}

/** "Grande salle", "Grande salle et Club", "Grande salle, Club et Terrasse". */
@Composable
fun announcementNames(names: List<String>): String = when (names.size) {
    0 -> ""
    1 -> names.single()
    else -> stringResource(Res.string.ann_names_and, names.dropLast(1).joinToString(", "), names.last())
}

/** "Pour tous les lieux" or "Pour Grande salle et Club". */
@Composable
fun announcementTargetLabel(a: Announcement): String =
    if (a.allVenues || a.venueNames.isEmpty()) {
        stringResource(Res.string.ann_to_all)
    } else {
        stringResource(Res.string.ann_to, announcementNames(a.venueNames))
    }

/** Hours and minutes in the device time format, without seconds. */
fun announcementTime(sentAt: Long, pattern: String): String {
    val clean = pattern.replace(":ss", "").replace(".ss", "").ifBlank { "HH:mm" }
    return runCatching {
        DateTimeFormatter.ofPattern(clean).withZone(GuestListDefaultZoneId).format(Instant.ofEpochMilli(sentAt))
    }.getOrElse {
        DateTimeFormatter.ofPattern("HH:mm").withZone(GuestListDefaultZoneId).format(Instant.ofEpochMilli(sentAt))
    }
}

/** Rounded square with the sender space icon, tinted with the accent. */
@Composable
fun AnnouncementSpaceTile(space: AnnouncementSpace?, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .size(size)
            .background(scheme.primaryContainer, RoundedCornerShape(size * 0.32f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            announcementSpaceIcon(space),
            contentDescription = null,
            tint = scheme.onPrimaryContainer,
            modifier = Modifier.size(size * 0.55f),
        )
    }
}

/** The quick messages shown until an admin edits the list, in the device language. */
@Composable
fun defaultAnnouncementQuickMessages(): List<String> = listOf(
    stringResource(Res.string.ann_quick_default_1),
    stringResource(Res.string.ann_quick_default_2),
    stringResource(Res.string.ann_quick_default_3),
    stringResource(Res.string.ann_quick_default_4),
    stringResource(Res.string.ann_quick_default_5),
    stringResource(Res.string.ann_quick_default_6),
    stringResource(Res.string.ann_quick_default_7),
)
