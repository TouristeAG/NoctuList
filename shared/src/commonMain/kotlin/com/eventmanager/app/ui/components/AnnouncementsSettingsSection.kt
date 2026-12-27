package com.eventmanager.app.ui.components

import com.eventmanager.app.ui.components.settings.SettingsTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.announcements.AnnouncementQuickMessages
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.ann_all_venues
import com.eventmanager.app.resources.ann_keep_120
import com.eventmanager.app.resources.ann_keep_15
import com.eventmanager.app.resources.ann_keep_240
import com.eventmanager.app.resources.ann_keep_30
import com.eventmanager.app.resources.ann_keep_60
import com.eventmanager.app.resources.ann_quick_label
import com.eventmanager.app.resources.ann_settings_admin_chip
import com.eventmanager.app.resources.ann_settings_keep
import com.eventmanager.app.resources.ann_settings_others_send
import com.eventmanager.app.resources.ann_settings_quick_add
import com.eventmanager.app.resources.ann_settings_quick_new
import com.eventmanager.app.resources.ann_settings_quick_remove_cd
import com.eventmanager.app.resources.ann_settings_receive
import com.eventmanager.app.resources.ann_settings_reception
import com.eventmanager.app.resources.ann_settings_send
import com.eventmanager.app.resources.ann_settings_sound
import com.eventmanager.app.resources.ann_settings_venues
import com.eventmanager.app.resources.institution_settings_firebase_admin_only
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.announcements.AnnouncementChoicePill
import com.eventmanager.app.ui.components.announcements.defaultAnnouncementQuickMessages
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.SettingsBlock
import com.eventmanager.app.ui.components.settings.SettingsDivider
import com.eventmanager.app.ui.components.settings.SettingsKitDefaults
import com.eventmanager.app.ui.components.settings.SettingsSwitchRow
import com.eventmanager.app.ui.components.settings.StatusPill
import org.jetbrains.compose.resources.stringResource

enum class AnnouncementsSettingsMode {
    /** Reception only. */
    Standard,
    /** Reception, then sending (who may send, quick messages): admin only. */
    Admin,
}

/**
 * Settings > Annonces. Réception is this device's own choice; Envoi is the organisation's, shown to
 * admins. [quickMessages] null: the default list. [onChanged] after any reception change, so the bell
 * and the cards follow at once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnouncementsSettingsContent(
    settingsManager: SettingsManager,
    activeVenues: List<VenueEntity>,
    mode: AnnouncementsSettingsMode,
    billeterieSendEnabled: Boolean = settingsManager.isAnnouncementsNonAdminSendEnabled(),
    canEditBilleterieSend: Boolean = false,
    onBilleterieSendEnabledChange: ((Boolean) -> Unit)? = null,
    /** False when every space is off: nothing outside Admin could send, so the switch is hidden. */
    showNonAdminSend: Boolean = true,
    quickMessages: List<String>? = null,
    onQuickMessagesChange: ((List<String>) -> Unit)? = null,
    onChanged: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var reception by remember { mutableStateOf(settingsManager.isAnnouncementsReceptionEnabled()) }
    var sound by remember { mutableStateOf(settingsManager.isAnnouncementsSoundEnabled()) }
    var tracked by remember { mutableStateOf(settingsManager.getAnnouncementsTrackedVenueIds()) }
    var keep by remember { mutableStateOf(settingsManager.getAnnouncementsValidityMinutes()) }
    val allTracked = tracked.isEmpty()

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SettingsKitDefaults.BlockSpacing)) {
        SettingsBlock(title = stringResource(Res.string.ann_settings_reception)) {
            SettingsSwitchRow(
                title = stringResource(Res.string.ann_settings_receive),
                subtitle = null,
                checked = reception,
                enabled = true,
                onCheckedChange = {
                    reception = it
                    settingsManager.setAnnouncementsReceptionEnabled(it)
                    onChanged()
                },
                expanded = {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.ann_settings_sound),
                        subtitle = null,
                        checked = sound,
                        enabled = true,
                        onCheckedChange = {
                            sound = it
                            settingsManager.setAnnouncementsSoundEnabled(it)
                        },
                    )
                    if (activeVenues.size > 1) {
                        Column(
                            Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RowTitle(stringResource(Res.string.ann_settings_venues))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AnnouncementChoicePill(stringResource(Res.string.ann_all_venues), allTracked, enabled = true) {
                                    tracked = emptySet()
                                    settingsManager.setAnnouncementsTrackedVenueIds(emptySet())
                                    onChanged()
                                }
                                activeVenues.forEach { venue ->
                                    val key = venue.id.toString()
                                    AnnouncementChoicePill(venue.name, !allTracked && key in tracked, enabled = true) {
                                        val next = when {
                                            allTracked -> setOf(key)
                                            key in tracked -> tracked - key
                                            else -> tracked + key
                                        }
                                        val final = if (next.isEmpty() || next.size == activeVenues.size) emptySet() else next
                                        tracked = final
                                        settingsManager.setAnnouncementsTrackedVenueIds(final)
                                        onChanged()
                                    }
                                }
                            }
                        }
                    }
                    Column(
                        Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RowTitle(stringResource(Res.string.ann_settings_keep))
                        MainSwitch(
                            options = listOf(
                                15 to stringResource(Res.string.ann_keep_15),
                                30 to stringResource(Res.string.ann_keep_30),
                                60 to stringResource(Res.string.ann_keep_60),
                                120 to stringResource(Res.string.ann_keep_120),
                                240 to stringResource(Res.string.ann_keep_240),
                            ),
                            selected = keep,
                            onSelect = {
                                keep = it
                                settingsManager.setAnnouncementsValidityMinutes(it)
                                onChanged()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            segmentWidth = null,
                        )
                    }
                },
            )
        }

        if (mode == AnnouncementsSettingsMode.Admin && (showNonAdminSend || onQuickMessagesChange != null)) {
            SettingsBlock(
                title = stringResource(Res.string.ann_settings_send),
                headerAction = { StatusPill(stringResource(Res.string.ann_settings_admin_chip), PillTone.NEUTRAL) },
            ) {
                if (showNonAdminSend) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.ann_settings_others_send),
                        subtitle = if (canEditBilleterieSend) null else stringResource(Res.string.institution_settings_firebase_admin_only),
                        checked = billeterieSendEnabled,
                        enabled = canEditBilleterieSend,
                        onCheckedChange = {
                            if (canEditBilleterieSend) {
                                onBilleterieSendEnabledChange?.invoke(it) ?: settingsManager.setAnnouncementsNonAdminSendEnabled(it)
                            }
                        },
                    )
                }
                if (onQuickMessagesChange != null) {
                    if (showNonAdminSend) SettingsDivider()
                    QuickMessagesEditor(
                        messages = quickMessages ?: defaultAnnouncementQuickMessages(),
                        enabled = canEditBilleterieSend,
                        onChange = onQuickMessagesChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowTitle(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickMessagesEditor(messages: List<String>, enabled: Boolean, onChange: (List<String>) -> Unit) {
    var draft by remember { mutableStateOf("") }
    val canAdd = enabled && draft.isNotBlank() && messages.size < AnnouncementQuickMessages.MAX_COUNT
    val add = {
        if (canAdd) {
            val next = AnnouncementQuickMessages.add(messages, draft)
            if (next != messages) onChange(next)
            draft = ""
        }
    }
    Column(
        Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowTitle(stringResource(Res.string.ann_quick_label))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            messages.forEach { message ->
                RemovableChip(message, enabled) { onChange(AnnouncementQuickMessages.remove(messages, message)) }
            }
        }
        if (enabled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingsTextField(
                    value = draft,
                    onValueChange = { draft = it.replace('\n', ' ').take(AnnouncementQuickMessages.MAX_LENGTH) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = messages.size < AnnouncementQuickMessages.MAX_COUNT,
                    placeholder = { Text(stringResource(Res.string.ann_settings_quick_new)) },
                    shape = AdminFieldShape,
                    colors = adminTextFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                )
                Box(Modifier.padding(start = 10.dp)) {
                    AdminDialogButton(
                        text = stringResource(Res.string.ann_settings_quick_add),
                        onClick = add,
                        kind = AdminButtonKind.Secondary,
                        enabled = canAdd,
                    )
                }
            }
        }
    }
}

@Composable
private fun RemovableChip(text: String, enabled: Boolean, onRemove: () -> Unit) {
    Surface(
        shape = AdminShapes.pill,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, adminBorderColor()),
    ) {
        Row(
            Modifier.height(36.dp).padding(start = 14.dp, end = if (enabled) 2.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (enabled) {
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(Res.string.ann_settings_quick_remove_cd, text),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
