package com.eventmanager.app.ui.screens.photobooth.admin

import com.eventmanager.app.ui.screens.cloakroom.CloakroomConfirmDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.eventmanager.app.photobooth.PhotoBoothAppearance
import com.eventmanager.app.photobooth.PhotoBoothAutoDelete
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoBoothServerState
import com.eventmanager.app.photobooth.VintageCameras
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_admin_use_ask
import com.eventmanager.app.resources.photobooth_admin_use_ask_hint
import com.eventmanager.app.resources.photobooth_admin_use_block
import com.eventmanager.app.resources.photobooth_admin_use_text
import com.eventmanager.app.ui.screens.photobooth.PhotoBoothUseQuestionDialog
import com.eventmanager.app.ui.screens.photobooth.useQuestionTexts
import com.eventmanager.app.resources.photobooth_admin_appearance
import com.eventmanager.app.resources.photobooth_admin_auto_delete_confirm
import com.eventmanager.app.resources.photobooth_admin_auto_delete_confirm_body
import com.eventmanager.app.resources.photobooth_admin_auto_delete_confirm_title
import com.eventmanager.app.resources.photobooth_admin_booth
import com.eventmanager.app.resources.photobooth_admin_fill_light
import com.eventmanager.app.resources.photobooth_admin_fill_light_hint
import com.eventmanager.app.resources.photobooth_admin_gallery
import com.eventmanager.app.resources.photobooth_admin_gallery_open
import com.eventmanager.app.resources.photobooth_admin_look
import com.eventmanager.app.resources.photobooth_admin_look_manual
import com.eventmanager.app.resources.photobooth_admin_look_none
import com.eventmanager.app.resources.photobooth_admin_mode_grid_hint
import com.eventmanager.app.resources.photobooth_admin_mode_keep_one
import com.eventmanager.app.resources.photobooth_admin_mode_polaroid_hint
import com.eventmanager.app.resources.photobooth_admin_mode_strip_hint
import com.eventmanager.app.resources.photobooth_admin_modes
import com.eventmanager.app.resources.photobooth_admin_sound
import com.eventmanager.app.resources.photobooth_admin_sound_hint
import com.eventmanager.app.resources.photobooth_mode
import com.eventmanager.app.resources.photobooth_mode_grid
import com.eventmanager.app.resources.photobooth_mode_polaroid
import com.eventmanager.app.resources.photobooth_mode_single
import com.eventmanager.app.resources.photobooth_mode_strip
import com.eventmanager.app.resources.sync_read_only_notice
import com.eventmanager.app.ui.components.settings.SettingsBlock
import com.eventmanager.app.ui.components.settings.SettingsDivider
import com.eventmanager.app.ui.components.settings.SettingsPage
import com.eventmanager.app.ui.components.settings.SettingsRow
import com.eventmanager.app.ui.components.settings.SettingsSwitchRow
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The PhotoBooth page of the full settings: the look, the booth's settings, the gallery and, from [service], the
 * server's state. Every value is a setting of the whole organisation, so without [canEdit] the page only shows them.
 */
@Composable
fun PhotoBoothAdminContent(
    viewModel: EventManagerViewModel,
    canEdit: Boolean,
    onOpenAppearance: () -> Unit,
    onOpenGallery: () -> Unit,
    service: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val config by viewModel.photoBoothConfig.collectAsState()
    val autoDelete by viewModel.photoBoothAutoDelete.collectAsState()
    val server by viewModel.photoBoothServer.collectAsState()
    LaunchedEffect(viewModel) { viewModel.refreshPhotoBoothServer() }
    PhotoBoothAdminPage(
        config = config,
        autoDelete = autoDelete,
        server = server,
        canEdit = canEdit,
        orgName = viewModel.photoBoothOrgName,
        onConfigChange = viewModel::setPhotoBoothConfig,
        onAutoDeleteChange = viewModel::setPhotoBoothAutoDelete,
        onOpenAppearance = onOpenAppearance,
        onOpenGallery = onOpenGallery,
        service = service,
        modifier = modifier,
    )
}

/** The page without the view model, as the settings and the renders show it. */
@Composable
internal fun PhotoBoothAdminPage(
    config: PhotoBoothConfig,
    autoDelete: PhotoBoothAutoDelete?,
    server: PhotoBoothServerState,
    canEdit: Boolean,
    onConfigChange: (PhotoBoothConfig) -> Unit,
    onAutoDeleteChange: (PhotoBoothAutoDelete?) -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenGallery: () -> Unit,
    service: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    /** The organisation's name, written in the question about the use of the photos. */
    orgName: String = "",
) {
    var confirmAutoDelete by remember { mutableStateOf(false) }
    var editUseQuestion by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsPage(
            title = stringResource(Res.string.photobooth_mode),
            subtitle = "",
            readOnlyNotice = if (canEdit) null else stringResource(Res.string.sync_read_only_notice),
            // The host (desktop header, Android category card) already shows the space's name.
            showTitle = false,
        ) {
            SettingsBlock(title = stringResource(Res.string.photobooth_admin_appearance)) {
                SettingsRow(
                    title = stringResource(Res.string.photobooth_admin_look),
                    subtitle = appearanceName(config.appearance),
                    onClick = onOpenAppearance,
                    enabled = canEdit,
                )
            }
            SettingsBlock(title = stringResource(Res.string.photobooth_admin_modes)) {
                PhotoBoothMode.entries.forEachIndexed { index, mode ->
                    if (index > 0) SettingsDivider()
                    val on = mode in config.modes
                    // The booth always offers at least one format.
                    val last = on && config.modes.size == 1
                    SettingsSwitchRow(
                        title = stringResource(modeName(mode)),
                        subtitle = (if (last) Res.string.photobooth_admin_mode_keep_one else modeHint(mode))?.let { stringResource(it) },
                        checked = on,
                        enabled = canEdit && !last,
                        onCheckedChange = { checked ->
                            val modes = if (checked) config.modes + mode else config.modes - mode
                            if (modes.isNotEmpty()) onConfigChange(config.copy(modes = modes))
                        },
                    )
                }
            }
            SettingsBlock(title = stringResource(Res.string.photobooth_admin_booth)) {
                TimerRow(config.timerSeconds, canEdit) { onConfigChange(config.copy(timerSeconds = it)) }
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(Res.string.photobooth_admin_sound),
                    subtitle = stringResource(Res.string.photobooth_admin_sound_hint),
                    checked = config.sound,
                    enabled = canEdit,
                    onCheckedChange = { onConfigChange(config.copy(sound = it)) },
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(Res.string.photobooth_admin_fill_light),
                    subtitle = stringResource(Res.string.photobooth_admin_fill_light_hint),
                    checked = config.fillLight,
                    enabled = canEdit,
                    onCheckedChange = { onConfigChange(config.copy(fillLight = it)) },
                )
                SettingsDivider()
                LinkHoursRow(config.linkHours, canEdit) { onConfigChange(config.copy(linkHours = it)) }
                SettingsDivider()
                AutoDeleteRows(
                    value = autoDelete,
                    available = server.autoDeleteAvailable,
                    canEdit = canEdit,
                    onTurnOn = { confirmAutoDelete = true },
                    onChange = onAutoDeleteChange,
                )
            }
            SettingsBlock(title = stringResource(Res.string.photobooth_admin_use_block)) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.photobooth_admin_use_ask),
                    subtitle = stringResource(Res.string.photobooth_admin_use_ask_hint),
                    checked = config.useQuestion.enabled,
                    enabled = canEdit,
                    onCheckedChange = { onConfigChange(config.copy(useQuestion = config.useQuestion.copy(enabled = it))) },
                )
                if (config.useQuestion.enabled) {
                    SettingsDivider()
                    SettingsRow(
                        title = stringResource(Res.string.photobooth_admin_use_text),
                        subtitle = useQuestionTexts(config.useQuestion, orgName).question,
                        onClick = { editUseQuestion = true },
                        enabled = canEdit,
                    )
                }
            }
            SettingsBlock(title = stringResource(Res.string.photobooth_admin_gallery)) {
                SettingsRow(
                    title = stringResource(Res.string.photobooth_admin_gallery_open),
                    onClick = onOpenGallery,
                    enabled = canEdit,
                )
            }
            service()
        }
    }
    if (editUseQuestion) {
        PhotoBoothUseQuestionDialog(
            initial = config.useQuestion,
            orgName = orgName,
            onSave = {
                editUseQuestion = false
                onConfigChange(config.copy(useQuestion = it))
            },
            onDismiss = { editUseQuestion = false },
        )
    }
    if (confirmAutoDelete) {
        val proposed = AutoDeleteInput.PROPOSED
        AutoDeleteConfirmDialog(
            proposed = proposed,
            onConfirm = {
                confirmAutoDelete = false
                onAutoDeleteChange(proposed)
            },
            onDismiss = { confirmAutoDelete = false },
        )
    }
}

/** Says what the automatic deletion will delete before it is turned on: nothing deleted can come back. */
@Composable
internal fun AutoDeleteConfirmDialog(proposed: PhotoBoothAutoDelete, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    CloakroomConfirmDialog(
        title = stringResource(Res.string.photobooth_admin_auto_delete_confirm_title),
        message = stringResource(Res.string.photobooth_admin_auto_delete_confirm_body, autoDeleteAge(proposed)),
        confirmLabel = stringResource(Res.string.photobooth_admin_auto_delete_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true,
    )
}

@Composable
private fun appearanceName(appearance: PhotoBoothAppearance): String = when (appearance) {
    is PhotoBoothAppearance.Camera -> stringResource((VintageCameras.byId(appearance.id) ?: VintageCameras.DEFAULT).nameRes)
    is PhotoBoothAppearance.Manual -> stringResource(Res.string.photobooth_admin_look_manual)
    PhotoBoothAppearance.None -> stringResource(Res.string.photobooth_admin_look_none)
}

private fun modeName(mode: PhotoBoothMode): StringResource = when (mode) {
    PhotoBoothMode.SINGLE -> Res.string.photobooth_mode_single
    PhotoBoothMode.STRIP -> Res.string.photobooth_mode_strip
    PhotoBoothMode.GRID -> Res.string.photobooth_mode_grid
    PhotoBoothMode.POLAROID -> Res.string.photobooth_mode_polaroid
}

/** What a format holds; a single photo needs no words. */
private fun modeHint(mode: PhotoBoothMode): StringResource? = when (mode) {
    PhotoBoothMode.SINGLE -> null
    PhotoBoothMode.STRIP -> Res.string.photobooth_admin_mode_strip_hint
    PhotoBoothMode.GRID -> Res.string.photobooth_admin_mode_grid_hint
    PhotoBoothMode.POLAROID -> Res.string.photobooth_admin_mode_polaroid_hint
}
