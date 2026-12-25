package com.eventmanager.app.ui.components.announcements

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.eventmanager.app.data.announcements.AnnouncementSendState
import com.eventmanager.app.data.announcements.AnnouncementSpace
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.ann_sent_toast
import com.eventmanager.app.resources.ann_sent_toast_all
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Everything announcements put on screen, hosted once per app root: the Annonces panel, the send
 * window, the received cards at the top and the "sent" toast at the bottom. [compact]: phone
 * layout. [hidden]: the PhotoBooth is on screen, left alone with the public, so cards and toast wait.
 */
@Composable
fun AnnouncementsHost(viewModel: EventManagerViewModel, compact: Boolean, hidden: Boolean) {
    val platformContext = LocalPlatformContext.current
    val inbox by viewModel.announcementInbox.collectAsState()
    val panelSpace by viewModel.announcementsPanelSpace.collectAsState()
    val showSend by viewModel.showSendAnnouncementDialog.collectAsState()
    val sendState by viewModel.announcementSendState.collectAsState()
    val toast by viewModel.announcementToast.collectAsState()
    val quick by viewModel.announcementQuickMessages.collectAsState()
    val venues by viewModel.venues.collectAsState()
    val canSendAnywhere by viewModel.announcementsBilleterieSendEnabled.collectAsState()
    val timePattern = remember(platformContext) { SettingsManager(platformContext).getTimeFormat() }

    panelSpace?.let { space ->
        AnnouncementsPanelWindow(onClose = viewModel::closeAnnouncements, asPage = compact) { close ->
            AnnouncementsPanelContent(
                items = inbox.tonight,
                unreadCount = inbox.unreadCount,
                canSend = space == AnnouncementSpace.ADMIN || canSendAnywhere,
                timePattern = timePattern,
                onSend = viewModel::openSendAnnouncementDialog,
                onRead = viewModel::markAnnouncementRead,
                onClose = close,
                asPage = compact,
            )
        }
    }

    if (showSend) {
        val activeVenues = remember(venues) { venues.filter { it.isActive } }
        AnnouncementSendWindow(
            venues = activeVenues,
            quickMessages = quick ?: defaultAnnouncementQuickMessages(),
            state = sendState,
            onDismiss = viewModel::closeSendAnnouncementDialog,
            onSend = viewModel::sendAnnouncement,
            onFinished = viewModel::finishAnnouncementSend,
        )
    }

    // The panel already lists what is unread; the cards come back once it is closed.
    if (!hidden && panelSpace == null && !showSend && inbox.cards.isNotEmpty()) {
        Popup(
            alignment = Alignment.TopCenter,
            properties = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false),
        ) {
            AnnouncementCards(
                cards = inbox.cards,
                timePattern = timePattern,
                compact = compact,
                onAcknowledge = viewModel::acknowledgeAnnouncement,
            )
        }
    }

    val sent = toast
    if (sent != null && !hidden) {
        AnnouncementToast(sent, compact, onGone = viewModel::clearAnnouncementToast)
    }
}

@Composable
private fun AnnouncementToast(sent: AnnouncementSendState.Sent, compact: Boolean, onGone: () -> Unit) {
    val motion = adminMotionOn()
    var visible by remember(sent) { mutableStateOf(false) }
    LaunchedEffect(sent) {
        visible = true
        delay(2600)
        visible = false
        delay(if (motion) 260 else 0)
        onGone()
    }
    val text = if (sent.allVenues) {
        stringResource(Res.string.ann_sent_toast_all)
    } else {
        stringResource(Res.string.ann_sent_toast, announcementNames(sent.destination))
    }
    Popup(
        alignment = Alignment.BottomCenter,
        properties = PopupProperties(focusable = false, dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = if (motion) fadeIn() + slideInVertically { it / 2 } else fadeIn(initialAlpha = 1f),
            exit = if (motion) fadeOut() + slideOutVertically { it / 2 } else fadeOut(targetAlpha = 1f),
        ) {
            Surface(
                modifier = Modifier.padding(bottom = if (compact) 24.dp else 36.dp, start = 16.dp, end = 16.dp),
                shape = AdminShapes.pill,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 10.dp,
            ) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** The bell of a space: tonight's unread count, and the Annonces panel for [space]. */
@Composable
fun SpaceAnnouncementBell(
    viewModel: EventManagerViewModel,
    space: AnnouncementSpace,
    size: Dp = 40.dp,
    container: Color = adminFieldColor(),
    content: Color = MaterialTheme.colorScheme.onSurface,
    border: Color? = adminBorderColor(),
) {
    val inbox by viewModel.announcementInbox.collectAsState()
    val open by viewModel.announcementsPanelSpace.collectAsState()
    AnnouncementBell(
        unread = inbox.unreadCount,
        onClick = { viewModel.openAnnouncements(space) },
        size = size,
        container = container,
        content = content,
        border = border,
        active = open == space,
    )
}
