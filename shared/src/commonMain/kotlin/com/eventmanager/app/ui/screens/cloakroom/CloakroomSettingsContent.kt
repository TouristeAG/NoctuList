package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cloakroom_inventory
import com.eventmanager.app.resources.cloakroom_inventory_description
import com.eventmanager.app.resources.cloakroom_setting_sound
import com.eventmanager.app.resources.cloakroom_setting_venue
import com.eventmanager.app.resources.cloakroom_setting_vibration
import org.jetbrains.compose.resources.stringResource

/** What the cloakroom adds to the shared settings screen: its venue and the way to the inventory. */
class CloakroomSettingsEntry(
    /** Name of the venue this device checks cards for, null while none is chosen. */
    val venueLabel: String?,
    val onChooseVenue: () -> Unit,
    val onOpenInventory: () -> Unit,
)

/** The cloakroom's own settings, in the row style of the shared settings screen. */
@Composable
fun CloakroomSettingsContent(
    settingsManager: SettingsManager,
    entry: CloakroomSettingsEntry,
    showVibration: Boolean,
    modifier: Modifier = Modifier,
) {
    var soundEnabled by remember { mutableStateOf(settingsManager.isCloakroomSoundEnabled()) }
    var vibrationEnabled by remember { mutableStateOf(settingsManager.isCloakroomVibrationEnabled()) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CloakroomSettingsRow(
            icon = Icons.Default.Place,
            title = stringResource(Res.string.cloakroom_setting_venue),
            description = entry.venueLabel,
            onClick = entry.onChooseVenue,
        )
        CloakroomSettingsRow(
            icon = Icons.Default.VolumeUp,
            title = stringResource(Res.string.cloakroom_setting_sound),
            checked = soundEnabled,
            onCheckedChange = {
                soundEnabled = it
                settingsManager.setCloakroomSoundEnabled(it)
            },
        )
        if (showVibration) {
            CloakroomSettingsRow(
                icon = Icons.Default.Vibration,
                title = stringResource(Res.string.cloakroom_setting_vibration),
                checked = vibrationEnabled,
                onCheckedChange = {
                    vibrationEnabled = it
                    settingsManager.setCloakroomVibrationEnabled(it)
                },
            )
        }
        CloakroomSettingsRow(
            icon = Icons.Default.Checklist,
            title = stringResource(Res.string.cloakroom_inventory),
            description = stringResource(Res.string.cloakroom_inventory_description),
            onClick = entry.onOpenInventory,
        )
    }
}

/**
 * One settings row with the look of the shared toggle rows. With [onCheckedChange] it ends with
 * a switch, with [onClick] the whole row opens something and ends with a chevron.
 */
@Composable
private fun CloakroomSettingsRow(
    icon: ImageVector,
    title: String,
    description: String? = null,
    checked: Boolean = false,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                if (!description.isNullOrBlank()) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            if (onCheckedChange != null) {
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val shape = RoundedCornerShape(14.dp)
    val color = MaterialTheme.colorScheme.surfaceContainerLow
    if (onClick != null) {
        Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = shape, color = color, content = content)
    } else {
        Surface(modifier = Modifier.fillMaxWidth(), shape = shape, color = color, content = content)
    }
}
