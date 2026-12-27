package com.eventmanager.app.ui.screens.photobooth

import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminLift
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import com.eventmanager.app.ui.components.admin.adminMotionOn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.PhotoBoothSession
import com.eventmanager.app.ui.platform.NoPersonalizedKeyboardLearning
import com.eventmanager.app.photobooth.share.LinkMailResult
import com.eventmanager.app.photobooth.share.PhotoBoothLinkMail
import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_mail_failed
import com.eventmanager.app.resources.photobooth_mail_invalid
import com.eventmanager.app.resources.photobooth_mail_label
import com.eventmanager.app.resources.photobooth_mail_device_limit
import com.eventmanager.app.resources.photobooth_mail_limit
import com.eventmanager.app.resources.photobooth_mail_retry
import com.eventmanager.app.resources.photobooth_mail_send
import com.eventmanager.app.resources.photobooth_mail_sending
import com.eventmanager.app.resources.photobooth_mail_sent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** What the line under the field says. */
internal enum class MailLine { IDLE, SENDING, SENT, INVALID, REJECTED, FAILED, LIMIT, DEVICE_LIMIT }

/**
 * The optional "send me the link by e-mail" block of the [BoothScreen.Shared] screen. Nothing is shown (and
 * nothing reserved) until the server is known to be there. Everything typed lives in this composable's state: it is
 * not saved, not logged, and gone as soon as the Shared screen leaves the composition.
 */
@Composable
internal fun LinkMailSection(
    url: String,
    expiresAtMillis: Long,
    linkMail: PhotoBoothLinkMail,
    session: PhotoBoothSession,
    compact: Boolean,
    onActivity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Checked once for this link, away from the main thread; a failed check simply leaves the block hidden.
    val available by produceState(false, linkMail, url) {
        value = withContext(Dispatchers.Default) { linkMail.isAvailable() }
    }
    // The group this screen belongs to: a send that outlives it counts nothing and sends nothing.
    val epoch = remember(url) { session.epoch }
    var address by remember(url) { mutableStateOf("") }
    var line by remember(url) { mutableStateOf(MailLine.IDLE) }
    var limitReached by remember(url) { mutableStateOf(session.emailsSent >= PhotoBoothShare.MAX_EMAILS_PER_SESSION) }
    val scope = rememberCoroutineScope()

    val send: () -> Unit = send@{
        if (line == MailLine.SENDING || limitReached || address.isBlank()) return@send
        val to = address
        line = MailLine.SENDING
        scope.launch {
            val result = try {
                withContext(Dispatchers.Default) { linkMail.send(session, epoch, to, url, expiresAtMillis) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No message: it could carry the address.
                LinkMailResult.FAILED
            }
            limitReached = session.emailsSent >= PhotoBoothShare.MAX_EMAILS_PER_SESSION
            line = when (result) {
                LinkMailResult.SENT -> MailLine.SENT.also { address = "" }
                LinkMailResult.INVALID_ADDRESS -> MailLine.INVALID
                LinkMailResult.REJECTED_ADDRESS -> MailLine.REJECTED
                // Under the group's own limit, the refusal is the device's hourly cap: it says so, and a later try may work.
                LinkMailResult.LIMIT_REACHED -> if (limitReached) MailLine.LIMIT else MailLine.DEVICE_LIMIT
                LinkMailResult.FAILED, LinkMailResult.UNAVAILABLE -> MailLine.FAILED
            }
        }
    }

    AnimatedVisibility(
        visible = available,
        modifier = modifier,
        enter = if (adminMotionOn()) expandVertically(expandFrom = Alignment.Top) + fadeIn() else EnterTransition.None,
        exit = if (adminMotionOn()) shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut() else ExitTransition.None,
    ) {
        LinkMailBlock(
            address = address,
            onAddressChange = {
                address = it
                if (line != MailLine.SENDING && line != MailLine.LIMIT) line = MailLine.IDLE
                onActivity()
            },
            line = line,
            limitReached = limitReached,
            onSend = send,
            compact = compact,
        )
    }
}

/** The field, its button and the line of state. Stateless, so every state can be drawn. */
@Composable
internal fun LinkMailBlock(
    address: String,
    onAddressChange: (String) -> Unit,
    line: MailLine,
    limitReached: Boolean,
    onSend: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val sending = line == MailLine.SENDING
    val editable = !limitReached && !sending
    val field: @Composable (Modifier) -> Unit = { m ->
        NoPersonalizedKeyboardLearning { OutlinedTextField(
            value = address,
            onValueChange = onAddressChange,
            modifier = m,
            enabled = editable,
            singleLine = true,
            isError = line == MailLine.INVALID || line == MailLine.REJECTED,
            label = { Text(stringResource(Res.string.photobooth_mail_label)) },
            shape = RoundedCornerShape(16.dp),
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Send,
            ),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
        ) }
    }
    val button: @Composable (Modifier) -> Unit = { m ->
        BoothButton(
            text = stringResource(Res.string.photobooth_mail_send),
            onClick = onSend,
            modifier = m,
            height = 56.dp,
            enabled = editable && address.isNotBlank(),
        )
    }
    Surface(
        shape = BoothCardShape,
        color = adminCardColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = adminLift(),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth().padding(if (compact) 16.dp else 20.dp)) {
            if (compact) {
                field(Modifier.fillMaxWidth())
                Spacer(Modifier.size(12.dp))
                button(Modifier.fillMaxWidth())
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    field(Modifier.weight(1f))
                    button(Modifier)
                }
            }
            val lines = when {
                limitReached && line == MailLine.SENT -> listOf(MailLine.SENT, MailLine.LIMIT)
                limitReached && line != MailLine.SENDING -> listOf(MailLine.LIMIT)
                else -> listOf(line)
            }
            // One line's height is kept, so a message coming in never moves what is above or around it. On a phone
            // the line may sit below the fold: it is scrolled into view, so "Lien envoyé" is seen.
            val resultLine = remember { BringIntoViewRequester() }
            LaunchedEffect(lines) { if (lines != listOf(MailLine.IDLE)) resultLine.bringIntoView() }
            Column(Modifier.fillMaxWidth().heightIn(min = 30.dp).bringIntoViewRequester(resultLine)) { lines.forEach { MailLineText(it) } }
        }
    }
}

@Composable
private fun MailLineText(line: MailLine) {
    val colors = MaterialTheme.colorScheme
    val (text, color) = when (line) {
        MailLine.IDLE -> return
        MailLine.SENDING -> stringResource(Res.string.photobooth_mail_sending) to colors.onSurfaceVariant
        MailLine.SENT -> stringResource(Res.string.photobooth_mail_sent) to colors.primary
        MailLine.INVALID -> stringResource(Res.string.photobooth_mail_invalid) to colors.error
        MailLine.REJECTED -> stringResource(Res.string.photobooth_mail_failed) to colors.error
        MailLine.FAILED -> stringResource(Res.string.photobooth_mail_retry) to colors.error
        MailLine.LIMIT -> stringResource(Res.string.photobooth_mail_limit, PhotoBoothShare.MAX_EMAILS_PER_SESSION) to colors.onSurfaceVariant
        MailLine.DEVICE_LIMIT -> stringResource(Res.string.photobooth_mail_device_limit) to colors.onSurfaceVariant
    }
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
        when (line) {
            MailLine.SENDING -> CircularProgressIndicator(Modifier.padding(top = 2.dp).size(18.dp), strokeWidth = 2.dp, color = color)
            else -> Icon(
                when (line) {
                    MailLine.SENT -> Icons.Outlined.CheckCircle
                    MailLine.LIMIT, MailLine.DEVICE_LIMIT -> Icons.Outlined.Info
                    else -> Icons.Outlined.ErrorOutline
                },
                contentDescription = null,
                tint = color,
                modifier = Modifier.padding(top = 2.dp).size(18.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = color)
    }
}
