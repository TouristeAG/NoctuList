package com.eventmanager.app.ui.screens.photobooth.admin

import com.eventmanager.app.ui.screens.photobooth.linkEndParts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.photobooth.share.LinkMailResult
import com.eventmanager.app.photobooth.share.LinkMailStrings
import com.eventmanager.app.photobooth.share.buildLinkMailTexts
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_mail_intro
import com.eventmanager.app.resources.photobooth_mail_kept
import com.eventmanager.app.resources.photobooth_mail_subject
import com.eventmanager.app.resources.photobooth_shared_until
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.ZoneId
import org.jetbrains.compose.resources.stringResource

/** The full-screen pages the PhotoBooth admin page opens from its rows. */
enum class PhotoBoothAdminDialog { GALLERY, APPEARANCE }

/**
 * Shows [dialog] over the settings, as the other full-screen settings dialogs do: the whole screen on a phone, a large
 * rounded window on a tablet or a computer. Nothing is shown for null. The gallery closes on Esc and Android back; the
 * appearance editor never closes by itself, because its own back arrow asks about unsaved changes first.
 * [canEdit] is the admin page's: without it the editor only shows the look.
 */
@Composable
fun PhotoBoothAdminDialogHost(
    dialog: PhotoBoothAdminDialog?,
    viewModel: EventManagerViewModel,
    canEdit: Boolean,
    onClose: () -> Unit,
) {
    if (dialog == null) return
    val closesItself = dialog == PhotoBoothAdminDialog.GALLERY
    Dialog(
        onDismissRequest = { if (closesItself) onClose() },
        properties = com.eventmanager.app.ui.components.admin.fullScreenPageDialogProperties(dismissOnBackPress = closesItself),
    ) {
        DialogWindowFollowsScreenSize()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val compact = maxWidth < 600.dp
            // A phone gets the page on the whole screen, under the status bar too, like any other page.
            if (compact) com.eventmanager.app.ui.components.admin.FullScreenPageSystemBars()
            Surface(
                modifier = if (compact) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .widthIn(max = 1600.dp)
                        .fillMaxWidth(0.96f)
                        .fillMaxHeight(0.94f)
                },
                shape = RoundedCornerShape(if (compact) 0.dp else 24.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(if (compact) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier) {
                when (dialog) {
                    PhotoBoothAdminDialog.GALLERY -> PhotoBoothGalleryDialog(viewModel, onClose)
                    PhotoBoothAdminDialog.APPEARANCE ->
                        PhotoBoothAppearanceScreen(viewModel, LocalPlatformContext.current, canEdit, onClose)
                }
                }
            }
        }
    }
}

@Composable
private fun PhotoBoothGalleryDialog(viewModel: EventManagerViewModel, onClose: () -> Unit) {
    val config by viewModel.photoBoothConfig.collectAsState()
    val server by viewModel.photoBoothServer.collectAsState()
    PhotoBoothManagementScreen(
        viewModel = viewModel,
        platformContext = LocalPlatformContext.current,
        defaultLinkHours = config.linkHours,
        mailAvailable = server.mailAvailable,
        onSendLink = rememberAdminLinkSender(viewModel),
        onBack = onClose,
    )
}

/**
 * Sends a link the admin created, through the booth's own mail sender, in the app's language. The address is passed
 * on to the sender and kept nowhere. Null when this device cannot send at all.
 */
@Composable
private fun rememberAdminLinkSender(
    viewModel: EventManagerViewModel,
): (suspend (address: String, url: String, expiresAtMillis: Long) -> LinkMailResult)? {
    val locale = appLocale()
    val zone = remember { ZoneId.systemDefault() }
    val subject = stringResource(Res.string.photobooth_mail_subject)
    val intro = stringResource(Res.string.photobooth_mail_intro)
    val kept = stringResource(Res.string.photobooth_mail_kept)
    // The end time is only known when a link is sent: two markers stand in for the day and the time.
    val untilPattern = stringResource(Res.string.photobooth_shared_until, DAY_MARK, TIME_MARK)
    val mail = remember(viewModel, locale, subject, intro, kept, untilPattern) {
        viewModel.photoBoothLinkMail { url, expiresAtMillis ->
            val (day, time) = linkEndParts(expiresAtMillis, locale, zone)
            val until = untilPattern.replace(DAY_MARK, day).replace(TIME_MARK, time)
            buildLinkMailTexts(LinkMailStrings(subject, intro, until, kept), url)
        }
    } ?: return null
    return remember(mail) {
        { address, url, expiresAtMillis -> mail.sendForAdmin(address, url, expiresAtMillis) }
    }
}

private const val DAY_MARK = "\u0001"
private const val TIME_MARK = "\u0002"
