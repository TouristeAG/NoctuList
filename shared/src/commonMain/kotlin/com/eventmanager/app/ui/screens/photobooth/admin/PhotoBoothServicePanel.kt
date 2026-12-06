package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseAuthBridge
import com.eventmanager.app.data.remote.FirebaseOrgAdminAccess
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.photobooth.admin.ServiceItem
import com.eventmanager.app.photobooth.admin.ServiceState
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_service_checking
import com.eventmanager.app.resources.photobooth_service_item_firestore_rules
import com.eventmanager.app.resources.photobooth_service_item_mail
import com.eventmanager.app.resources.photobooth_service_item_server
import com.eventmanager.app.resources.photobooth_service_item_site
import com.eventmanager.app.resources.photobooth_service_item_storage_rules
import com.eventmanager.app.resources.photobooth_service_mail_not_installed
import com.eventmanager.app.resources.photobooth_service_mail_unknown
import com.eventmanager.app.resources.photobooth_service_no_answer
import com.eventmanager.app.resources.photobooth_service_refresh
import com.eventmanager.app.resources.photobooth_service_rules_to_publish
import com.eventmanager.app.resources.photobooth_service_server_late
import com.eventmanager.app.resources.photobooth_service_server_not_installed
import com.eventmanager.app.resources.photobooth_service_server_to_publish
import com.eventmanager.app.resources.photobooth_service_site_to_publish
import com.eventmanager.app.resources.photobooth_service_state_late
import com.eventmanager.app.resources.photobooth_service_state_not_installed
import com.eventmanager.app.resources.photobooth_service_state_ok
import com.eventmanager.app.resources.photobooth_service_state_to_publish
import com.eventmanager.app.resources.photobooth_service_state_unknown
import com.eventmanager.app.resources.photobooth_service_step
import com.eventmanager.app.resources.photobooth_service_storage_admin_only
import com.eventmanager.app.resources.photobooth_service_storage_after_photo
import com.eventmanager.app.resources.photobooth_service_storage_to_publish
import com.eventmanager.app.resources.photobooth_service_mail_needs_server
import com.eventmanager.app.resources.photobooth_service_server_closing
import com.eventmanager.app.resources.photobooth_service_signed_out
import com.eventmanager.app.resources.photobooth_service_step_photos
import com.eventmanager.app.resources.photobooth_service_title
import com.eventmanager.app.resources.setup_step_photos_title
import com.eventmanager.app.resources.setup_step_rules_title
import com.eventmanager.app.resources.setup_step_server_title
import com.eventmanager.app.resources.setup_step_site_title
import com.eventmanager.app.resources.setup_title
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.SettingsBlock
import com.eventmanager.app.ui.components.settings.SettingsDivider
import com.eventmanager.app.ui.components.settings.SettingsKitDefaults
import com.eventmanager.app.ui.components.settings.StatusPill
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The "Mise en service" block of the PhotoBooth admin page, with its checks: run when the page opens and on
 * "Vérifier à nouveau". Shows nothing off Firebase. The storage probe only runs for an organisation admin.
 */
@Composable
fun PhotoBoothServiceSection(viewModel: EventManagerViewModel) {
    val platformContext = LocalPlatformContext.current
    var round by remember { mutableIntStateOf(0) }
    var states by remember { mutableStateOf<Map<ServiceItem, ServiceState>?>(null) }
    var checking by remember { mutableStateOf(true) }
    var account by remember { mutableStateOf(ServiceAccount(signedIn = true, isOrgAdmin = true)) }
    var available by remember { mutableStateOf(true) }
    LaunchedEffect(viewModel, round) {
        checking = true
        val current = withContext(Dispatchers.Default) {
            val settings = settingsManagerFor(platformContext)
            val firebase = settings.getBackendType() == BackendType.FIREBASE
            ServiceAccount(
                signedIn = firebase && !FirebaseAuthBridge.currentUserId().isNullOrBlank() &&
                    settings.resolveWritableFirebaseOrgId().isNotBlank(),
                isOrgAdmin = firebase && FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings),
            )
        }
        val check = viewModel.photoBoothServiceCheck(isOrgAdmin = current.isOrgAdmin)
        available = check != null
        if (check != null) {
            account = current
            states = withContext(Dispatchers.IO) { check.run() }
        }
        checking = false
    }
    if (!available) return
    PhotoBoothServicePanel(
        states = states,
        onRefresh = { if (!checking) round++ },
        checking = checking,
        account = account,
    )
}

/**
 * Each part the booth relies on, with its state and, when it is not OK, why and which step of the computer's
 * Firebase setup publishes it. [states] null: the first check is running. [account] tells why a line could not be
 * checked: a device that is not signed in, or an account that is not an organisation admin.
 */
@Composable
fun PhotoBoothServicePanel(
    states: Map<ServiceItem, ServiceState>?,
    onRefresh: () -> Unit,
    checking: Boolean = states == null,
    account: ServiceAccount = ServiceAccount(signedIn = true, isOrgAdmin = true),
) {
    SettingsBlock(
        title = stringResource(Res.string.photobooth_service_title),
        headerAction = {
            TextButton(onClick = onRefresh, enabled = !checking) {
                if (checking) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    stringResource(if (checking) Res.string.photobooth_service_checking else Res.string.photobooth_service_refresh),
                    maxLines = 1,
                )
            }
        },
    ) {
        val server = states?.get(ServiceItem.SERVER)
        // Signed out, one sentence at the top says why; the lines then keep only their pill.
        serviceNotice(account)?.let { notice ->
            Text(
                stringResource(notice),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(
                    horizontal = SettingsKitDefaults.RowHorizontalPadding,
                    vertical = SettingsKitDefaults.RowVerticalPadding,
                ),
            )
            SettingsDivider()
        }
        ServiceItem.entries.forEachIndexed { index, item ->
            if (index > 0) SettingsDivider()
            ServiceRow(item, states?.get(item), server, account)
        }
    }
}

/** The title and the state on one line; why and where to republish under them, across the whole row. */
@Composable
private fun ServiceRow(item: ServiceItem, state: ServiceState?, server: ServiceState?, account: ServiceAccount) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = SettingsKitDefaults.RowVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(itemName(item)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(16.dp))
            // While the first check runs the header says so; the rows stay quiet.
            if (state != null) StatusPill(stringResource(stateName(state)), tone(item, state))
        }
        if (state == null) return@Column
        listOfNotNull(serviceReason(item, state, server, account), serviceNote(item, state)).forEach { reason ->
            Text(
                stringResource(reason),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        serviceStep(item, state, server, account)?.let { step ->
            Text(
                stringResource(step.sentence, stringResource(Res.string.setup_title), stringResource(step.name)),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** What the device can check: signed in to the organisation, and with the organisation's admin role. */
data class ServiceAccount(val signedIn: Boolean, val isOrgAdmin: Boolean)

/** [sentence] takes the assistant's title and the step's [name]. */
internal data class ServiceStep(val sentence: StringResource, val name: StringResource)

private fun itemName(item: ServiceItem): StringResource = when (item) {
    ServiceItem.SITE -> Res.string.photobooth_service_item_site
    ServiceItem.FIRESTORE_RULES -> Res.string.photobooth_service_item_firestore_rules
    ServiceItem.STORAGE_RULES -> Res.string.photobooth_service_item_storage_rules
    ServiceItem.SERVER -> Res.string.photobooth_service_item_server
    ServiceItem.MAIL -> Res.string.photobooth_service_item_mail
}

private fun stateName(state: ServiceState): StringResource = when (state) {
    ServiceState.OK -> Res.string.photobooth_service_state_ok
    ServiceState.TO_PUBLISH -> Res.string.photobooth_service_state_to_publish
    ServiceState.LATE -> Res.string.photobooth_service_state_late
    ServiceState.NOT_INSTALLED -> Res.string.photobooth_service_state_not_installed
    ServiceState.UNKNOWN -> Res.string.photobooth_service_state_unknown
}

/** The server and its e-mail are optional: their absence is information, not a fault. */
private fun tone(item: ServiceItem, state: ServiceState): PillTone = when (state) {
    ServiceState.OK -> PillTone.OK
    ServiceState.TO_PUBLISH, ServiceState.LATE -> PillTone.ATTENTION
    ServiceState.NOT_INSTALLED -> if (item == ServiceItem.SERVER || item == ServiceItem.MAIL) PillTone.NEUTRAL else PillTone.ATTENTION
    ServiceState.UNKNOWN -> PillTone.NEUTRAL
}

/** The lines that need a signed-in team account; the site page is public. */
private val NEEDS_ACCOUNT = setOf(ServiceItem.FIRESTORE_RULES, ServiceItem.STORAGE_RULES, ServiceItem.SERVER, ServiceItem.MAIL)

/** The sentence above every line, or null: a signed-out device cannot check four of them, said once. */
internal fun serviceNotice(account: ServiceAccount): StringResource? =
    if (account.signedIn) null else Res.string.photobooth_service_signed_out

/**
 * What a server line not in service also means: without its hourly run, a closed or expired link is not entirely
 * closed. Null on the other lines and states.
 */
internal fun serviceNote(item: ServiceItem, state: ServiceState): StringResource? =
    if (item == ServiceItem.SERVER && state in NOT_RUNNING) Res.string.photobooth_service_server_closing else null

private val NOT_RUNNING = setOf(ServiceState.NOT_INSTALLED, ServiceState.TO_PUBLISH, ServiceState.LATE)

/** Why [item] is in [state], or null when it is OK. [server] is the server line's state. */
internal fun serviceReason(item: ServiceItem, state: ServiceState, server: ServiceState?, account: ServiceAccount): StringResource? =
    when {
        state == ServiceState.OK -> null
        // Said once above the lines (see [serviceNotice]).
        state == ServiceState.UNKNOWN && item in NEEDS_ACCOUNT && !account.signedIn -> null
        state == ServiceState.UNKNOWN && item == ServiceItem.STORAGE_RULES && !account.isOrgAdmin ->
            Res.string.photobooth_service_storage_admin_only
        // The server answered, so the connection works: the photos' bucket is not known until the gallery read one.
        state == ServiceState.UNKNOWN && item == ServiceItem.STORAGE_RULES && server != null && server != ServiceState.UNKNOWN ->
            Res.string.photobooth_service_storage_after_photo
        item == ServiceItem.MAIL && state == ServiceState.NOT_INSTALLED && server == ServiceState.NOT_INSTALLED ->
            Res.string.photobooth_service_mail_needs_server
        item == ServiceItem.MAIL && state == ServiceState.NOT_INSTALLED -> Res.string.photobooth_service_mail_not_installed
        // The server answered without saying anything about e-mail.
        item == ServiceItem.MAIL && server != null && server != ServiceState.UNKNOWN -> Res.string.photobooth_service_mail_unknown
        state == ServiceState.UNKNOWN -> Res.string.photobooth_service_no_answer
        item == ServiceItem.SITE -> Res.string.photobooth_service_site_to_publish
        item == ServiceItem.FIRESTORE_RULES -> Res.string.photobooth_service_rules_to_publish
        item == ServiceItem.STORAGE_RULES -> Res.string.photobooth_service_storage_to_publish
        state == ServiceState.NOT_INSTALLED -> Res.string.photobooth_service_server_not_installed
        state == ServiceState.LATE -> Res.string.photobooth_service_server_late
        else -> Res.string.photobooth_service_server_to_publish
    }

/**
 * The step of the computer's setup assistant that fixes [item], or null. An unknown line names none: the cause is
 * the connection or the account, not what is published. The e-mail goes with the server: while the server line is
 * not OK it names the step, and the e-mail line does not repeat it.
 */
internal fun serviceStep(item: ServiceItem, state: ServiceState, server: ServiceState?, account: ServiceAccount): ServiceStep? {
    if (state == ServiceState.OK || state == ServiceState.UNKNOWN) return null
    if (item == ServiceItem.MAIL && server != ServiceState.OK) return null
    return when (item) {
        ServiceItem.SITE -> ServiceStep(Res.string.photobooth_service_step, Res.string.setup_step_site_title)
        ServiceItem.FIRESTORE_RULES -> ServiceStep(Res.string.photobooth_service_step, Res.string.setup_step_rules_title)
        // The storage rules go out with the profile photos step: the sentence says so.
        ServiceItem.STORAGE_RULES -> ServiceStep(Res.string.photobooth_service_step_photos, Res.string.setup_step_photos_title)
        ServiceItem.SERVER, ServiceItem.MAIL -> ServiceStep(Res.string.photobooth_service_step, Res.string.setup_step_server_title)
    }
}
