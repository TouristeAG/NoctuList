package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.cloakroom.cloakroomVenueOptions
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.cloakroom_inventory
import com.eventmanager.app.resources.cloakroom_setting_sound
import com.eventmanager.app.resources.cloakroom_setting_venue
import com.eventmanager.app.resources.cloakroom_setting_vibration
import com.eventmanager.app.resources.cloakroom_settings_title
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeSettingRow
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * Settings of the cloakroom mode: venue, scan feedback, screen and inventory.
 * The venue choice is only reported through [onVenueChange]; the caller stores it.
 */
@Composable
fun CloakroomSettingsScreen(
    viewModel: EventManagerViewModel,
    venue: CloakroomVenueRef?,
    onVenueChange: (CloakroomVenueRef) -> Unit,
    onOpenInventory: () -> Unit,
    onBack: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { SettingsManager(platformContext) }
    val venues by viewModel.venues.collectAsState()
    val cards by viewModel.cloakroomCards.collectAsState()
    val showOrg = viewModel.cloakroomOrgIds().size > 1
    var pickingVenue by remember { mutableStateOf(false) }
    var soundEnabled by remember { mutableStateOf(settingsManager.isCloakroomSoundEnabled()) }
    var vibrationEnabled by remember { mutableStateOf(settingsManager.isCloakroomVibrationEnabled()) }

    // Composed after the caller's handler, so system back closes the venue step first.
    PlatformBackHandler(enabled = pickingVenue) { pickingVenue = false }

    if (pickingVenue) {
        Column(Modifier.fillMaxSize()) {
            IconButton(onClick = { pickingVenue = false }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
            }
            CloakroomVenuePicker(
                options = cloakroomVenueOptions(venues, cards, viewModel.cloakroomOrgIds()),
                showOrg = showOrg,
                onPick = {
                    onVenueChange(it)
                    pickingVenue = false
                },
                orgLabel = viewModel::cloakroomOrgLabel,
            )
        }
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                }
                Text(
                    stringResource(Res.string.cloakroom_settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CloakroomSettingsRow(
                    title = stringResource(Res.string.cloakroom_setting_venue),
                    value = venue?.let {
                        if (showOrg && it.orgId.isNotBlank()) "${it.venueName} · ${viewModel.cloakroomOrgLabel(it.orgId)}"
                        else it.venueName
                    },
                    onClick = { pickingVenue = true },
                )
                CloakroomSwitchRow(
                    title = stringResource(Res.string.cloakroom_setting_sound),
                    checked = soundEnabled,
                    onChange = {
                        soundEnabled = it
                        settingsManager.setCloakroomSoundEnabled(it)
                    },
                )
                if (!platformContext.isDesktop) {
                    CloakroomSwitchRow(
                        title = stringResource(Res.string.cloakroom_setting_vibration),
                        checked = vibrationEnabled,
                        onChange = {
                            vibrationEnabled = it
                            settingsManager.setCloakroomVibrationEnabled(it)
                        },
                    )
                }
                KeepScreenAwakeSettingRow(KeepAwakeSpace.Cloakroom)
                CloakroomSettingsRow(
                    title = stringResource(Res.string.cloakroom_inventory),
                    value = null,
                    onClick = onOpenInventory,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CloakroomSettingsRow(title: String, value: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun CloakroomSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
