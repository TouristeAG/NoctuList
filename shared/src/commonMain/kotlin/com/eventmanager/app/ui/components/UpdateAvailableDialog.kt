package com.eventmanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.update.ChangelogEntry
import com.eventmanager.app.data.update.UpdateManifest
import com.eventmanager.app.platform.AppBuildInfo
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.isDarkScheme
import org.jetbrains.compose.resources.stringResource

/**
 * Body of the "new update" window: the installed version, the required notice, then every version
 * released since the installed one, newest first. Falls back to `changelogShort` for manifests
 * without a history.
 */
@Composable
internal fun UpdateChangesContent(
    manifest: UpdateManifest,
    isRequired: Boolean,
    installedVersionCode: Int = AppBuildInfo.VERSION_CODE,
    installedVersionName: String = AppBuildInfo.VERSION_NAME,
) {
    val scheme = MaterialTheme.colorScheme
    val changes = manifest.changesSince(installedVersionCode)

    if (installedVersionName.isNotBlank()) {
        Text(
            text = stringResource(Res.string.update_dialog_installed_version, installedVersionName),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
    if (isRequired) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(AdminShapes.tile)
                .background(scheme.errorContainer)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = stringResource(Res.string.update_dialog_required_notice),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onErrorContainer,
            )
        }
    }

    if (changes.isEmpty()) {
        Text(
            text = manifest.changelogShort?.takeIf { it.isNotBlank() }
                ?: stringResource(if (isRequired) Res.string.update_required_message else Res.string.update_available_message),
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(AdminShapes.tile)
            .background(scheme.onSurface.copy(alpha = if (isDarkScheme()) 0.06f else 0.035f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        changes.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider(color = adminBorderColor())
            ChangelogVersionSection(entry)
        }
    }
}

@Composable
private fun ChangelogVersionSection(entry: ChangelogEntry) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(Res.string.update_dialog_version, entry.versionName),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            if (entry.mandatory) {
                Box(
                    Modifier
                        .clip(AdminShapes.pill)
                        .background(scheme.secondaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.update_dialog_mandatory),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSecondaryContainer,
                    )
                }
            }
        }

        entry.items.orEmpty()
            .filter { !it.title.isNullOrBlank() || !it.text.isNullOrBlank() }
            .forEach { item ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .padding(top = 7.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(scheme.primary),
                    )
                    Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        item.title?.takeIf { it.isNotBlank() }?.let {
                            Text(text = it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        item.text?.takeIf { it.isNotBlank() }?.let {
                            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
    }
}
