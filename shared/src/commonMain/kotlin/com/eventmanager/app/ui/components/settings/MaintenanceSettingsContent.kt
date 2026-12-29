package com.eventmanager.app.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.platform.AppBuildInfo
import com.eventmanager.app.resources.update_check_button
import com.eventmanager.app.resources.update_installed_title
import com.eventmanager.app.resources.cleanup_inactive_volunteers
import com.eventmanager.app.resources.clear_app_cache
import com.eventmanager.app.resources.delete
import com.eventmanager.app.resources.factory_reset_description
import com.eventmanager.app.resources.factory_reset_title
import com.eventmanager.app.resources.maintenance_clear_action
import com.eventmanager.app.resources.maintenance_reset_action
import com.eventmanager.app.resources.uninstall_data_description
import com.eventmanager.app.resources.uninstall_data_title
import com.eventmanager.app.resources.view_active_volunteers
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.settings.nav.SettingsChildId
import com.eventmanager.app.ui.components.settings.nav.settingsAnchor
import com.eventmanager.app.ui.components.settings.nav.settingsChildTitle
import org.jetbrains.compose.resources.stringResource

/**
 * The Maintenance page, the same on every platform: volunteers, updates, then the reset actions.
 * [onUninstall] adds the "delete all the app's data" row (desktop only).
 */
@Composable
fun MaintenanceSettingsContent(
    onShowActivity: () -> Unit,
    onCleanup: () -> Unit,
    onCheckUpdates: () -> Unit,
    onClearCache: () -> Unit,
    onFactoryReset: () -> Unit,
    onUninstall: (() -> Unit)? = null,
    /** The "Données d'entrées" block (Firebase only), drawn after the volunteers. */
    entriesBlock: (@Composable () -> Unit)? = null,
) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
    Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.MaintenanceVolunteers)) {
        SettingsBlock(title = settingsChildTitle(SettingsChildId.MaintenanceVolunteers)) {
            SettingsRow(title = stringResource(Res.string.view_active_volunteers), onClick = onShowActivity)
            SettingsDivider()
            SettingsRow(title = stringResource(Res.string.cleanup_inactive_volunteers), onClick = onCleanup)
        }
    }
    entriesBlock?.invoke()
    Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.MaintenanceUpdates)) {
        SettingsBlock(title = settingsChildTitle(SettingsChildId.MaintenanceUpdates)) {
            SettingsRow(
                title = stringResource(Res.string.update_installed_title),
                subtitle = "NoctuList ${AppBuildInfo.VERSION_NAME}",
                trailing = {
                    AdminDialogButton(text = stringResource(Res.string.update_check_button), onClick = onCheckUpdates)
                },
            )
        }
    }
    Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.MaintenanceReset)) {
        SettingsBlock(title = settingsChildTitle(SettingsChildId.MaintenanceReset)) {
            SettingsRow(
                title = stringResource(Res.string.clear_app_cache),
                trailing = {
                    AdminDialogButton(text = stringResource(Res.string.maintenance_clear_action), onClick = onClearCache, kind = AdminButtonKind.Secondary)
                },
            )
            SettingsDivider()
            SettingsRow(
                title = stringResource(Res.string.factory_reset_title),
                subtitle = stringResource(Res.string.factory_reset_description),
                subtitleMaxLines = 3,
                trailing = {
                    AdminDialogButton(text = stringResource(Res.string.maintenance_reset_action), onClick = onFactoryReset, kind = AdminButtonKind.Secondary)
                },
            )
            if (onUninstall != null) {
                SettingsDivider()
                SettingsRow(
                    title = stringResource(Res.string.uninstall_data_title),
                    subtitle = stringResource(Res.string.uninstall_data_description),
                    subtitleMaxLines = 3,
                    trailing = {
                        AdminDialogButton(text = stringResource(Res.string.delete), onClick = onUninstall, kind = AdminButtonKind.Danger)
                    },
                )
            }
        }
    }
}
