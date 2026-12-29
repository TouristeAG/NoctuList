package com.eventmanager.app.ui.components.settings.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Public
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.graphics.vector.ImageVector
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

fun settingsGroupTitleRes(id: SettingsGroupId): StringResource = when (id) {
    SettingsGroupId.Association -> Res.string.settings_group_association
    SettingsGroupId.Data -> Res.string.settings_group_data
    SettingsGroupId.Device -> Res.string.settings_group_device
}

fun settingsPageTitleRes(id: SettingsPageId): StringResource = when (id) {
    SettingsPageId.Association -> Res.string.settings_category_association
    SettingsPageId.Spaces -> Res.string.settings_category_spaces
    SettingsPageId.Catalog -> Res.string.settings_nav_catalog
    SettingsPageId.Email -> Res.string.settings_nav_email
    SettingsPageId.PhotoBoothAdmin -> Res.string.photobooth_mode
    SettingsPageId.Onboarding -> Res.string.onboarding_title
    SettingsPageId.Sync -> Res.string.settings_nav_sync
    SettingsPageId.Online -> Res.string.settings_nav_online
    SettingsPageId.Maintenance -> Res.string.settings_category_maintenance
    SettingsPageId.Appearance -> Res.string.settings_nav_appearance
    SettingsPageId.Localization -> Res.string.settings_nav_localization
    SettingsPageId.ExternalReader -> Res.string.settings_category_external_reader
    SettingsPageId.Announcements -> Res.string.settings_category_announcements
    SettingsPageId.About -> Res.string.settings_nav_about
    SettingsPageId.Developer -> Res.string.settings_nav_developer
    SettingsPageId.Cloakroom -> Res.string.cloakroom_mode
    SettingsPageId.PhotoBooth -> Res.string.photobooth_mode
}

fun settingsChildTitleRes(id: SettingsChildId): StringResource = when (id) {
    SettingsChildId.AssociationLogo -> Res.string.settings_child_logo
    SettingsChildId.AssociationRanks -> Res.string.rank_names_title
    SettingsChildId.AssociationCurrency -> Res.string.settings_child_currency
    SettingsChildId.CatalogShiftTypes -> Res.string.settings_child_shift_types
    SettingsChildId.CatalogSalesItems -> Res.string.settings_child_sales_items
    SettingsChildId.CatalogVenues -> Res.string.settings_child_venues
    SettingsChildId.CatalogCloakroom -> Res.string.cloakroom_management_title
    SettingsChildId.CatalogGuestForms -> Res.string.settings_child_guest_forms
    SettingsChildId.SyncConnection -> Res.string.sync_connection_page_title
    SettingsChildId.SyncTeam -> Res.string.sync_team_page_title
    SettingsChildId.SyncBackup -> Res.string.sync_backup_page_title
    SettingsChildId.SyncSheets -> Res.string.sync_sheets_page_title
    SettingsChildId.OnlineSite -> Res.string.settings_child_site
    SettingsChildId.OnlineGuests -> Res.string.settings_child_online_guests
    SettingsChildId.OnlinePortal -> Res.string.settings_child_online_portal
    SettingsChildId.OnlineGoogle -> Res.string.settings_child_online_google
    SettingsChildId.OnlineDocuments -> Res.string.settings_child_online_documents
    SettingsChildId.OnlineMedia -> Res.string.settings_child_online_media
    SettingsChildId.MaintenanceVolunteers -> Res.string.settings_child_volunteers
    SettingsChildId.MaintenanceEntries -> Res.string.settings_child_entries
    SettingsChildId.MaintenanceUpdates -> Res.string.settings_child_updates
    SettingsChildId.MaintenanceReset -> Res.string.settings_child_reset
    SettingsChildId.AppearanceTheme -> Res.string.settings_child_theme
    SettingsChildId.AppearanceAnimations -> Res.string.settings_child_animations
    SettingsChildId.AppearanceDisplay -> Res.string.settings_child_display
    SettingsChildId.NfcSetup -> Res.string.desktop_nfc_setup_title
    SettingsChildId.NfcAdvanced -> Res.string.settings_child_nfc_troubleshooting
}

fun settingsPageIcon(id: SettingsPageId): ImageVector = when (id) {
    SettingsPageId.Association -> Icons.Default.Business
    SettingsPageId.Spaces -> Icons.Default.Apps
    SettingsPageId.Catalog -> Icons.Default.Category
    SettingsPageId.Email -> Icons.Default.Email
    SettingsPageId.PhotoBoothAdmin -> Icons.Default.PhotoCamera
    SettingsPageId.Onboarding -> Icons.Default.HowToReg
    SettingsPageId.Sync -> Icons.Default.CloudSync
    SettingsPageId.Online -> Icons.Default.Public
    SettingsPageId.Maintenance -> Icons.Default.Build
    SettingsPageId.Appearance -> Icons.Default.Palette
    SettingsPageId.Localization -> Icons.Default.Language
    SettingsPageId.ExternalReader -> Icons.Default.Nfc
    SettingsPageId.Announcements -> Icons.Default.Campaign
    SettingsPageId.About -> Icons.Default.Info
    SettingsPageId.Developer -> Icons.Default.BugReport
    SettingsPageId.Cloakroom -> Icons.Default.Checkroom
    SettingsPageId.PhotoBooth -> Icons.Default.PhotoCamera
}

@Composable
fun settingsGroupTitle(id: SettingsGroupId): String = stringResource(settingsGroupTitleRes(id))

@Composable
fun settingsPageTitle(id: SettingsPageId): String = stringResource(settingsPageTitleRes(id))

@Composable
fun settingsChildTitle(id: SettingsChildId): String = stringResource(settingsChildTitleRes(id))

/** Title of a page or of one of its children, as the search and the headers show it. */
@Composable
fun settingsTargetTitle(target: SettingsNavTarget): String =
    target.child?.let { settingsChildTitle(it) } ?: settingsPageTitle(target.page)

val SettingsNavTargetSaver: Saver<SettingsNavTarget, String> = Saver(
    save = { it.encode() },
    restore = { SettingsNavTarget.decode(it) },
)

/** The page open on a phone, where "no page" is the settings home. */
val SettingsOpenPageSaver: Saver<SettingsNavTarget?, String> = Saver(
    save = { it?.encode() ?: "" },
    restore = { SettingsNavTarget.decode(it) },
)
