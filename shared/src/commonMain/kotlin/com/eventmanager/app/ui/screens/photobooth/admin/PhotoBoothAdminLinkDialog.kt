package com.eventmanager.app.ui.screens.photobooth.admin

import com.eventmanager.app.ui.platform.NoPersonalizedKeyboardLearning
import com.eventmanager.app.photobooth.share.LinkMailResult
import com.eventmanager.app.ui.screens.photobooth.linkEndParts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.admin.AdminLinkOutcome
import com.eventmanager.app.photobooth.admin.PhotoBoothAdmin
import com.eventmanager.app.photobooth.share.ShareFailure
import com.eventmanager.app.photobooth.share.isPlausibleEmail
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.guest_form_copy_link
import com.eventmanager.app.resources.guest_form_link_copied
import com.eventmanager.app.resources.photobooth_admin_create_link
import com.eventmanager.app.resources.photobooth_admin_link_denied
import com.eventmanager.app.resources.photobooth_admin_link_failed
import com.eventmanager.app.resources.photobooth_admin_link_lifetime
import com.eventmanager.app.resources.photobooth_mail_failed
import com.eventmanager.app.resources.photobooth_mail_retry
import com.eventmanager.app.resources.photobooth_mail_device_limit
import com.eventmanager.app.resources.photobooth_mail_invalid
import com.eventmanager.app.resources.photobooth_mail_label
import com.eventmanager.app.resources.photobooth_mail_send
import com.eventmanager.app.resources.photobooth_mail_sending
import com.eventmanager.app.resources.photobooth_mail_sent
import com.eventmanager.app.resources.photobooth_retry
import com.eventmanager.app.resources.photobooth_shared_until
import com.eventmanager.app.resources.photobooth_sharing_link
import com.eventmanager.app.ui.screens.cloakroom.CloakroomDialogShell
import com.eventmanager.app.ui.screens.photobooth.QR_PRINT_RATIO
import com.eventmanager.app.ui.screens.photobooth.QrPrint
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Where the dialog is: choosing the lifetime, writing the link, showing it, or telling why it failed. */
internal sealed interface LinkPhase {
    data object Choose : LinkPhase
    data object Creating : LinkPhase
    data class Ready(val url: String, val expiresAtMillis: Long) : LinkPhase
    data class Failed(val reason: ShareFailure) : LinkPhase
}

/** The line under the e-mail field. */
private enum class SendLine { IDLE, SENDING, SENT, INVALID, REJECTED, FAILED, LIMIT }

/** The lifetime offered first: [hours] when it is one of the choices, otherwise the nearest longer one. */
internal fun initialLinkHours(hours: Int): Int {
    val choices = PhotoBoothAdmin.LINK_HOUR_CHOICES
    return choices.firstOrNull { it >= hours } ?: choices.last()
}

/**
 * A new link over stored photos: the lifetime, then the QR code, the address with a copy button, the end, and the
 * e-mail field when the mail is set up. The creation runs in the view model's runner, so it ends even when the
 * dialog is gone; [creating] and [outcome] come from its state. [onDismiss] tells whether a link was made. The
 * typed address lives in this dialog only.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhotoBoothAdminLinkDialog(
    photoCount: Int,
    defaultLinkHours: Int,
    creating: Boolean,
    outcome: AdminLinkOutcome?,
    onCreate: (hours: Int) -> Unit,
    mailAvailable: Boolean,
    onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> LinkMailResult)?,
    zone: ZoneId,
    onDismiss: (created: Boolean) -> Unit,
) {
    var hours by remember { mutableIntStateOf(initialLinkHours(defaultLinkHours)) }
    val phase = when {
        creating -> LinkPhase.Creating
        outcome is AdminLinkOutcome.Ready -> LinkPhase.Ready(outcome.url, outcome.expiresAtMillis)
        outcome is AdminLinkOutcome.Failed -> LinkPhase.Failed(outcome.reason)
        else -> LinkPhase.Choose
    }
    val created = phase is LinkPhase.Ready

    fun create() = onCreate(hours)

    CloakroomDialogShell(
        title = stringResource(Res.string.photobooth_admin_create_link),
        onDismiss = { if (phase != LinkPhase.Creating) onDismiss(created) },
        confirmLabel = when (phase) {
            LinkPhase.Choose, LinkPhase.Creating -> stringResource(Res.string.photobooth_admin_create_link)
            is LinkPhase.Failed -> stringResource(Res.string.photobooth_retry)
            is LinkPhase.Ready -> null
        },
        onConfirm = { create() },
        confirmEnabled = phase != LinkPhase.Creating,
        confirmIcon = Icons.Outlined.Link.takeIf { phase != LinkPhase.Creating },
        desktopMaxWidth = 520.dp,
    ) {
        when (val p = phase) {
            LinkPhase.Choose, LinkPhase.Creating -> {
                IconText(Icons.Outlined.PhotoLibrary, photoCountText(photoCount), strong = true)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(Res.string.photobooth_admin_link_lifetime),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PhotoBoothAdmin.LINK_HOUR_CHOICES.forEach { choice ->
                            FilterChip(
                                selected = choice == hours,
                                onClick = { hours = choice },
                                enabled = p == LinkPhase.Choose,
                                label = { Text(linkHoursText(choice)) },
                                leadingIcon = if (choice == hours) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
                if (p == LinkPhase.Creating) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(Res.string.photobooth_sharing_link), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is LinkPhase.Failed -> {
                IconText(
                    Icons.Outlined.ErrorOutline,
                    if (p.reason == ShareFailure.DENIED) stringResource(Res.string.photobooth_admin_link_denied)
                    else stringResource(Res.string.photobooth_admin_link_failed),
                    strong = false,
                    error = true,
                )
            }
            is LinkPhase.Ready -> ReadyContent(p, zone, mailAvailable, onSendLink)
        }
    }
}

@Composable
private fun ReadyContent(
    ready: LinkPhase.Ready,
    zone: ZoneId,
    mailAvailable: Boolean,
    onSendLink: (suspend (address: String, url: String, expiresAtMillis: Long) -> LinkMailResult)?,
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var copied by remember(ready.url) { mutableStateOf(false) }
    val (day, time) = linkEndParts(ready.expiresAtMillis, appLocale(), zone)

    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
        QrPrint(ready.url, Modifier.width(210.dp).aspectRatio(1f / QR_PRINT_RATIO))
    }
    IconText(Icons.Outlined.Schedule, stringResource(Res.string.photobooth_shared_until, day, time), strong = true)
    Surface(shape = RoundedCornerShape(12.dp), color = colors.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                ready.url,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(ready.url))
                copied = true
            }) {
                Icon(if (copied) Icons.Default.Check else Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (copied) stringResource(Res.string.guest_form_link_copied) else stringResource(Res.string.guest_form_copy_link),
                    maxLines = 1,
                )
            }
        }
    }
    if (mailAvailable && onSendLink != null) {
        HorizontalDivider()
        MailField(ready, onSendLink)
    }
}

/** The address goes to [send] and nowhere else; it is forgotten once the dialog closes. */
@Composable
private fun MailField(ready: LinkPhase.Ready, send: suspend (address: String, url: String, expiresAtMillis: Long) -> LinkMailResult) {
    var address by remember(ready.url) { mutableStateOf("") }
    var line by remember(ready.url) { mutableStateOf(SendLine.IDLE) }
    val scope = rememberCoroutineScope()
    val submit: () -> Unit = submit@{
        if (line == SendLine.SENDING || address.isBlank()) return@submit
        val to = address.trim()
        if (!isPlausibleEmail(to)) {
            line = SendLine.INVALID
            return@submit
        }
        line = SendLine.SENDING
        scope.launch {
            val result = try {
                withContext(Dispatchers.Default) { send(to, ready.url, ready.expiresAtMillis) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                LinkMailResult.FAILED
            }
            // The booth's sentences: only a refused address asks to check it, any other failure to try again.
            line = when (result) {
                LinkMailResult.SENT -> SendLine.SENT
                LinkMailResult.INVALID_ADDRESS -> SendLine.INVALID
                LinkMailResult.REJECTED_ADDRESS -> SendLine.REJECTED
                LinkMailResult.LIMIT_REACHED -> SendLine.LIMIT
                LinkMailResult.FAILED, LinkMailResult.UNAVAILABLE -> SendLine.FAILED
            }
            if (result == LinkMailResult.SENT) address = ""
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // A guest's address typed here is not learned by the keyboard, as at the booth.
            NoPersonalizedKeyboardLearning { OutlinedTextField(
                value = address,
                onValueChange = {
                    address = it
                    if (line != SendLine.SENDING) line = SendLine.IDLE
                },
                modifier = Modifier.weight(1f),
                enabled = line != SendLine.SENDING,
                singleLine = true,
                isError = line == SendLine.INVALID || line == SendLine.REJECTED,
                label = { Text(stringResource(Res.string.photobooth_mail_label)) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { submit() }),
            ) }
            Button(
                onClick = submit,
                enabled = line != SendLine.SENDING && address.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp).padding(top = 6.dp),
            ) {
                Text(stringResource(Res.string.photobooth_mail_send), maxLines = 1)
            }
        }
        when (line) {
            SendLine.IDLE -> Unit
            SendLine.SENDING -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.photobooth_mail_sending), style = MaterialTheme.typography.bodyMedium)
            }
            SendLine.SENT -> IconText(Icons.Outlined.CheckCircle, stringResource(Res.string.photobooth_mail_sent), strong = false, accent = true)
            SendLine.INVALID -> IconText(Icons.Outlined.ErrorOutline, stringResource(Res.string.photobooth_mail_invalid), strong = false, error = true)
            SendLine.REJECTED -> IconText(Icons.Outlined.ErrorOutline, stringResource(Res.string.photobooth_mail_failed), strong = false, error = true)
            SendLine.FAILED -> IconText(Icons.Outlined.ErrorOutline, stringResource(Res.string.photobooth_mail_retry), strong = false, error = true)
            SendLine.LIMIT -> IconText(Icons.Outlined.Info, stringResource(Res.string.photobooth_mail_device_limit), strong = false)
        }
    }
}

@Composable
private fun IconText(icon: ImageVector, text: String, strong: Boolean, error: Boolean = false, accent: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val color = when {
        error -> colors.error
        accent -> colors.primary
        else -> colors.onSurface
    }
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 1.dp).size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
        )
    }
}

