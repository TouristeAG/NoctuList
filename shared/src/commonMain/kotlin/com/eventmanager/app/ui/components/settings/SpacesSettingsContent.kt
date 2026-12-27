package com.eventmanager.app.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.AppSpace
import com.eventmanager.app.data.models.EnabledSpaces
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The org-wide switches for the Billetterie, POS, Vestiaire, PhotoBooth and Intégration spaces. The Vestiaire,
 * PhotoBooth and Intégration rows only show when the backend can run them ([cloakroomAvailable], Firebase).
 */
@Composable
fun SpacesSettingsContent(
    spaces: EnabledSpaces,
    cloakroomAvailable: Boolean,
    canEdit: Boolean,
    onChange: (AppSpace, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Sits on its own card: the page has no blocks, and the animated background must not show through.
    SettingsPageCard(
        modifier = modifier,
        spacing = 8.dp,
    ) {
        Text(
            text = stringResource(Res.string.spaces_settings_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding),
        )
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSwitchRow(
                title = stringResource(Res.string.ticket_check_mode),
                subtitle = stringResource(Res.string.welcome_ticketing_hint),
                checked = spaces.ticketing,
                enabled = canEdit,
                onCheckedChange = { onChange(AppSpace.TICKETING, it) },
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = stringResource(Res.string.pos_welcome_button),
                subtitle = stringResource(Res.string.welcome_pos_hint),
                checked = spaces.pos,
                enabled = canEdit,
                onCheckedChange = { onChange(AppSpace.POS, it) },
            )
            if (cloakroomAvailable) {
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(Res.string.cloakroom_mode),
                    subtitle = stringResource(Res.string.welcome_cloakroom_hint),
                    checked = spaces.cloakroom,
                    enabled = canEdit,
                    onCheckedChange = { onChange(AppSpace.CLOAKROOM, it) },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(Res.string.photobooth_mode),
                    subtitle = stringResource(Res.string.welcome_photobooth_hint),
                    checked = spaces.photobooth,
                    enabled = canEdit,
                    onCheckedChange = { onChange(AppSpace.PHOTOBOOTH, it) },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(Res.string.onboarding_title),
                    subtitle = stringResource(Res.string.onboarding_space_hint),
                    checked = spaces.onboarding,
                    enabled = canEdit,
                    onCheckedChange = { onChange(AppSpace.ONBOARDING, it) },
                )
            }
        }
        if (!canEdit) {
            Text(
                text = stringResource(Res.string.spaces_settings_admin_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding),
            )
        }
    }
}
