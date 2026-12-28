package com.eventmanager.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.update.DownloadState
import com.eventmanager.app.data.update.UpdateCheckResult
import com.eventmanager.app.data.update.UpdateManifest
import com.eventmanager.app.platform.AppBuildInfo
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.platform.openUrl
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.isDarkScheme
import org.jetbrains.compose.resources.stringResource

internal fun resolveUpdateFallbackUrl(
    storeUrl: String?,
    settingsStoreUrl: String,
    forDesktop: Boolean,
): String {
    storeUrl?.takeIf { it.isNotBlank() }?.let { return it }
    if (forDesktop && settingsStoreUrl.contains("play.google.com", ignoreCase = true)) {
        return AppBuildInfo.DESKTOP_UPDATE_FALLBACK_URL
    }
    return settingsStoreUrl.ifBlank {
        if (forDesktop) AppBuildInfo.DESKTOP_UPDATE_FALLBACK_URL else AppBuildInfo.UPDATE_FALLBACK_STORE_URL
    }
}

/** Where the update flow stands; one window follows it from the check to the install. */
private sealed interface UpdateStage {
    data object Checking : UpdateStage
    data object UpToDate : UpdateStage
    data class CheckFailed(val message: String) : UpdateStage
    data class Available(val manifest: UpdateManifest, val required: Boolean) : UpdateStage
    data class Downloading(val progress: Int, val required: Boolean) : UpdateStage
    data class Downloaded(val filePath: String, val required: Boolean) : UpdateStage
    data class DownloadFailed(val message: String, val required: Boolean) : UpdateStage
}

private fun stageOf(result: UpdateCheckResult?, download: DownloadState): UpdateStage = when (result) {
    null -> UpdateStage.Checking
    is UpdateCheckResult.NoUpdate -> UpdateStage.UpToDate
    is UpdateCheckResult.Error -> UpdateStage.CheckFailed(result.message)
    is UpdateCheckResult.UpdateAvailable -> when (download) {
        is DownloadState.Downloading -> UpdateStage.Downloading(download.progress, result.isRequired)
        is DownloadState.Downloaded -> UpdateStage.Downloaded(download.filePath, result.isRequired)
        is DownloadState.Error -> UpdateStage.DownloadFailed(download.message, result.isRequired)
        else -> UpdateStage.Available(result.manifest, result.isRequired)
    }
}

/** Same kind of stage: the content cross-fades only when the kind changes, not on every percent. */
private fun UpdateStage.kind(): Int = when (this) {
    UpdateStage.Checking -> 0
    UpdateStage.UpToDate -> 1
    is UpdateStage.CheckFailed -> 2
    is UpdateStage.Available -> 3
    is UpdateStage.Downloading -> 4
    is UpdateStage.Downloaded -> 5
    is UpdateStage.DownloadFailed -> 6
}

/**
 * The update window of every platform: checking, up to date, the new version and its changes,
 * the download and the install, in one admin window whose content changes in place.
 * A required update cannot be dismissed.
 */
@Composable
fun AppUpdateFlowDialog(
    visible: Boolean,
    updateResult: UpdateCheckResult?,
    downloadState: DownloadState,
    fallbackStoreUrl: String,
    onDismiss: () -> Unit,
    onDownload: (String) -> Unit,
    onInstall: (String) -> Unit,
    /** Desktop: true when this file is installed in place and the app reopens by itself. */
    restartsToInstall: (String) -> Boolean = { false },
    /** Runs the check again from the error screen; no retry button when null. */
    onRetry: (() -> Unit)? = null,
) {
    if (!visible) return

    val forDesktop = LocalPlatformContext.current.isDesktop
    val stage = stageOf(updateResult, downloadState)

    // Desktop installs as soon as the file is there (the installer opens, or the app restarts).
    if (forDesktop && stage is UpdateStage.Downloaded) {
        LaunchedEffect(stage.filePath) { onInstall(stage.filePath) }
    }

    val required = when (stage) {
        is UpdateStage.Available -> stage.required
        is UpdateStage.Downloaded -> stage.required
        is UpdateStage.DownloadFailed -> stage.required
        else -> false
    }
    val dismissible = !required && stage !is UpdateStage.Downloading

    val head = stageHead(stage, forDesktop)
    val motion = adminMotionOn()
    val ok = stringResource(Res.string.ok)

    AdminDialog(
        onDismissRequest = onDismiss,
        title = head.title,
        subtitle = head.subtitle,
        icon = head.icon,
        iconTone = head.tone,
        maxWidth = if (stage is UpdateStage.Available) 540.dp else 440.dp,
        dismissible = dismissible,
        actions = {
            when (stage) {
                UpdateStage.Checking -> CancelAction()
                UpdateStage.UpToDate -> Action(text = ok, onClick = { close() })
                is UpdateStage.CheckFailed -> {
                    if (onRetry != null) {
                        Action(text = stringResource(Res.string.close), onClick = { close() }, kind = AdminButtonKind.Secondary)
                        Action(text = stringResource(Res.string.update_retry), onClick = onRetry)
                    } else {
                        Action(text = ok, onClick = { close() })
                    }
                }
                is UpdateStage.Available -> {
                    if (!stage.required) {
                        Action(text = stringResource(Res.string.later), onClick = { close() }, kind = AdminButtonKind.Secondary)
                    }
                    Action(
                        text = stringResource(Res.string.update_now),
                        icon = Icons.Default.Download,
                        onClick = {
                            val downloadUrl = stage.manifest.resolveDownloadUrl(forDesktop)
                            if (downloadUrl != null) {
                                onDownload(downloadUrl)
                            } else {
                                openUrl(
                                    resolveUpdateFallbackUrl(
                                        storeUrl = stage.manifest.storeUrl,
                                        settingsStoreUrl = fallbackStoreUrl,
                                        forDesktop = forDesktop,
                                    ),
                                )
                                close()
                            }
                        },
                    )
                }
                is UpdateStage.Downloading -> Unit
                is UpdateStage.Downloaded -> {
                    if (forDesktop) {
                        Action(text = ok, onClick = { close() })
                    } else {
                        if (!stage.required) {
                            Action(text = stringResource(Res.string.later), onClick = { close() }, kind = AdminButtonKind.Secondary)
                        }
                        Action(
                            text = stringResource(Res.string.install_update),
                            onClick = { close { onInstall(stage.filePath); onDismiss() } },
                        )
                    }
                }
                is UpdateStage.DownloadFailed -> Action(text = ok, onClick = { close() })
            }
        },
    ) {
        AnimatedContent(
            targetState = stage,
            contentKey = { it.kind() },
            transitionSpec = {
                if (motion) fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            },
            label = "updateStage",
        ) { shown ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StageBody(shown, forDesktop, restartsToInstall)
            }
        }
    }
}

private data class StageHead(val title: String, val subtitle: String?, val icon: ImageVector, val tone: AdminTone)

@Composable
private fun stageHead(stage: UpdateStage, forDesktop: Boolean): StageHead = when (stage) {
    UpdateStage.Checking -> StageHead(stringResource(Res.string.checking_for_updates_title), null, Icons.Default.SystemUpdate, AdminTone.Primary)
    UpdateStage.UpToDate -> StageHead(stringResource(Res.string.up_to_date_title), null, Icons.Default.CheckCircle, AdminTone.Positive)
    is UpdateStage.CheckFailed -> StageHead(stringResource(Res.string.update_error_title), null, Icons.Default.CloudOff, AdminTone.Danger)
    is UpdateStage.Available -> StageHead(
        stringResource(Res.string.update_dialog_title),
        stage.manifest.latestVersionName.takeIf { it.isNotBlank() }?.let { "NoctuList $it" },
        Icons.Default.SystemUpdate,
        AdminTone.Primary,
    )
    is UpdateStage.Downloading -> StageHead(stringResource(Res.string.downloading_update), null, Icons.Default.Download, AdminTone.Primary)
    is UpdateStage.Downloaded -> StageHead(stringResource(Res.string.download_complete), null, Icons.Default.CheckCircle, AdminTone.Positive)
    is UpdateStage.DownloadFailed -> StageHead(stringResource(Res.string.download_error_title), null, Icons.Default.ErrorOutline, AdminTone.Danger)
}

@Composable
private fun StageBody(stage: UpdateStage, forDesktop: Boolean, restartsToInstall: (String) -> Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (stage) {
        UpdateStage.Checking -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(Res.string.checking_for_updates_message), style = MaterialTheme.typography.bodyMedium, color = muted)
        }
        UpdateStage.UpToDate -> {
            Text(stringResource(Res.string.up_to_date_message), style = MaterialTheme.typography.bodyMedium, color = muted)
            VersionTag(AppBuildInfo.VERSION_NAME)
        }
        is UpdateStage.CheckFailed -> Text(
            stringResource(Res.string.update_error_message, stage.message),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        is UpdateStage.Available -> UpdateChangesContent(stage.manifest, stage.required)
        is UpdateStage.Downloading -> {
            val progress by animateFloatAsState((stage.progress / 100f).coerceIn(0f, 1f), tween(250), label = "download")
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(AdminShapes.pill),
            )
            Text(
                stringResource(Res.string.download_progress, stage.progress),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
        }
        is UpdateStage.Downloaded -> Text(
            when {
                forDesktop && restartsToInstall(stage.filePath) -> stringResource(Res.string.download_complete_restarting)
                forDesktop -> stringResource(Res.string.download_complete_opening_installer)
                else -> stringResource(Res.string.update_available_message)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        is UpdateStage.DownloadFailed -> Text(
            stringResource(Res.string.download_error_message, stage.message),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
    }
}

/** "NoctuList 3.6.0" in a soft pill. */
@Composable
internal fun VersionTag(versionName: String) {
    if (versionName.isBlank()) return
    Box(
        Modifier
            .clip(AdminShapes.pill)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDarkScheme()) 0.08f else 0.05f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            Text("NoctuList $versionName", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
