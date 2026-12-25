package com.eventmanager.app.ui.screens.photobooth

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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.photobooth.camera.CameraDevice
import com.eventmanager.app.photobooth.camera.listPhotoBoothCameras
import com.eventmanager.app.photobooth.camera.selectedPhotoBoothCamera
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_camera_back
import com.eventmanager.app.resources.photobooth_camera_front
import com.eventmanager.app.resources.photobooth_settings_camera
import com.eventmanager.app.resources.photobooth_settings_exit_lock
import com.eventmanager.app.resources.photobooth_settings_exit_lock_description
import com.eventmanager.app.ui.components.KeepAwakeSpace
import com.eventmanager.app.ui.components.KeepScreenAwakeSettingRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The PhotoBooth's own device settings: the camera, the exit lock and, on phones, keeping the screen on. */
@Composable
fun PhotoBoothSettingsContent(
    settingsManager: SettingsManager,
    platformContext: PlatformContext,
    modifier: Modifier = Modifier,
) {
    var cameras by remember { mutableStateOf<List<CameraDevice>>(emptyList()) }
    // Listing cameras blocks on desktop (driver enumeration): never during composition or on the main thread.
    LaunchedEffect(platformContext) {
        cameras = withContext(Dispatchers.IO) { runCatching { listPhotoBoothCameras(platformContext) }.getOrDefault(emptyList()) }
    }
    var cameraId by remember { mutableStateOf(settingsManager.getPhotoBoothCameraId()) }
    var exitLock by remember { mutableStateOf(settingsManager.isPhotoBoothExitLockEnabled()) }
    val selected = selectedPhotoBoothCamera(cameras, cameraId)
    var menuOpen by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        KeepScreenAwakeSettingRow(KeepAwakeSpace.PhotoBooth)
        if (selected != null) {
            PhotoBoothSettingsRow(
                icon = Icons.Default.PhotoCamera,
                title = stringResource(Res.string.photobooth_settings_camera),
                description = cameraLabel(selected),
                onClick = { menuOpen = true },
            ) {
                com.eventmanager.app.ui.components.admin.AdminMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    cameras.forEach { camera ->
                        DropdownMenuItem(
                            text = { Text(cameraLabel(camera)) },
                            onClick = {
                                cameraId = camera.id
                                settingsManager.setPhotoBoothCameraId(camera.id)
                                menuOpen = false
                            },
                        )
                    }
                }
            }
        }
        PhotoBoothSettingsRow(
            icon = Icons.Default.Lock,
            title = stringResource(Res.string.photobooth_settings_exit_lock),
            description = stringResource(Res.string.photobooth_settings_exit_lock_description),
            checked = exitLock,
            onCheckedChange = {
                exitLock = it
                settingsManager.setPhotoBoothExitLockEnabled(it)
            },
        )
    }
}

/** Android names its two cameras by id; desktop cameras show their device label as it is. */
@Composable
private fun cameraLabel(camera: CameraDevice): String = when (camera.id) {
    "front" -> stringResource(Res.string.photobooth_camera_front)
    "back" -> stringResource(Res.string.photobooth_camera_back)
    else -> camera.label
}

/** One settings row with the look of the shared toggle rows: a switch at the end, or the whole row opens [menu]. */
@Composable
private fun PhotoBoothSettingsRow(
    icon: ImageVector,
    title: String,
    description: String? = null,
    checked: Boolean = false,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    menu: @Composable () -> Unit = {},
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                if (!description.isNullOrBlank()) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            if (onCheckedChange != null) Switch(checked = checked, onCheckedChange = onCheckedChange)
            menu()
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
