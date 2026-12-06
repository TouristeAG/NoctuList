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
import com.eventmanager.app.resources.photobooth_service_storage_to_publish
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
    var isOrgAdmin by remember { mutableStateOf(true) }
    var available by remember { mutableStateOf(true) }
    LaunchedEffect(viewModel, round) {
        checking = true
        val admin = withContext(Dispatchers.Default) {
            val settings = settingsManagerFor(platformContext)
            settings.getBackendType() == BackendType.FIREBASE &&
                FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings)
        }
        val check = viewModel.photoBoothServiceCheck(isOrgAdmin = admin)
        available = check != null
        if (check != null) {
            isOrgAdmin = admin
            states = withContext(Dispatchers.IO) { check.run() }
        }
        checking = false
    }
    if (!available) return
    PhotoBoothServicePanel(
        states = states,
        onRefresh = { if (!checking) round++ },
        checking = checking,
        storageNeedsAdmin = !isOrgAdmin,
    )
}

/**
 * Each part the booth relies on, with its state and, when it is not OK, why and which step of the computer's
 * Firebase setup publishes it. [states] null: the first check is running. [storageNeedsAdmin]: the storage line
 * could not be checked because this account is not an organisation admin.
 */
@Composable
fun PhotoBoothServicePanel(
    states: Map<ServiceItem, ServiceState>?,
    onRefresh: () -> Unit,
    checking: Boolean = states == null,
    storageNeedsAdmin: Boolean = false,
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
        ServiceItem.entries.forEachIndexed { index, item ->
            if (index > 0) SettingsDivider()
            ServiceRow(
                item = item,
                state = states?.get(item),
                serverOk = states?.get(ServiceItem.SERVER) == ServiceState.OK,
                serverAnswered = states?.get(ServiceItem.SERVER) != ServiceState.UNKNOWN,
                adminOnly = item == ServiceItem.STORAGE_RULES && storageNeedsAdmin,
            )
        }
    }
}

/** The title and the state on one line; why and where to republish under them, across the whole row. */
@Composable
private fun ServiceRow(item: ServiceItem, state: ServiceState?, serverOk: Boolean, serverAnswered: Boolean, adminOnly: Boolean) {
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
        if (state != null && state != ServiceState.OK) {
            val reason = if (adminOnly) Res.string.photobooth_service_storage_admin_only else reason(item, state, serverAnswered)
            Text(
                stringResource(reason),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // An unknown line has no step to name: the cause is the connection or the account, not what is published.
            // The e-mail goes with the server: while the server line names the step, it is not repeated here.
            val showStep = state != ServiceState.UNKNOWN && !adminOnly && (item != ServiceItem.MAIL || serverOk)
            if (showStep) {
                Text(
                    stringResource(
                        Res.string.photobooth_service_step,
                        stringResource(Res.string.setup_title),
                        stringResource(setupStep(item)),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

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

/** The step of the setup assistant that publishes [item]: the photos step publishes the storage rules. */
private fun setupStep(item: ServiceItem): StringResource = when (item) {
    ServiceItem.SITE -> Res.string.setup_step_site_title
    ServiceItem.FIRESTORE_RULES -> Res.string.setup_step_rules_title
    ServiceItem.STORAGE_RULES -> Res.string.setup_step_photos_title
    ServiceItem.SERVER, ServiceItem.MAIL -> Res.string.setup_step_server_title
}

/** [serverAnswered] false: the server's status could not be read, so the e-mail line is unknown for that reason. */
private fun reason(item: ServiceItem, state: ServiceState, serverAnswered: Boolean): StringResource = when {
    item == ServiceItem.MAIL && state == ServiceState.NOT_INSTALLED -> Res.string.photobooth_service_mail_not_installed
    item == ServiceItem.MAIL && serverAnswered -> Res.string.photobooth_service_mail_unknown
    state == ServiceState.UNKNOWN -> Res.string.photobooth_service_no_answer
    item == ServiceItem.SITE -> Res.string.photobooth_service_site_to_publish
    item == ServiceItem.FIRESTORE_RULES -> Res.string.photobooth_service_rules_to_publish
    item == ServiceItem.STORAGE_RULES -> Res.string.photobooth_service_storage_to_publish
    state == ServiceState.NOT_INSTALLED -> Res.string.photobooth_service_server_not_installed
    state == ServiceState.LATE -> Res.string.photobooth_service_server_late
    else -> Res.string.photobooth_service_server_to_publish
}
