package com.eventmanager.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseSyncStatus
import com.eventmanager.app.data.remote.FirebaseSyncTransport
import com.eventmanager.app.data.sync.DateFormatUtils
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.firebase_pill_failed_pending
import com.eventmanager.app.resources.firebase_pill_line
import com.eventmanager.app.resources.firebase_pill_live
import com.eventmanager.app.resources.firebase_pill_not_setup
import com.eventmanager.app.resources.firebase_pill_offline
import com.eventmanager.app.resources.firebase_pill_pending
import com.eventmanager.app.resources.firebase_pill_pull
import com.eventmanager.app.resources.firebase_pill_refresh_cd
import com.eventmanager.app.resources.last_update_line
import com.eventmanager.app.resources.last_update_none_line
import com.eventmanager.app.resources.manual_sync_now
import com.eventmanager.app.resources.syncing
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@Composable
fun SyncStatusPill(
    viewModel: EventManagerViewModel,
    modifier: Modifier = Modifier,
    onSync: (() -> Unit)? = null,
) {
    if (viewModel.getActiveBackendType() == BackendType.FIREBASE) {
        FirebaseSyncStatusPill(
            viewModel = viewModel,
            modifier = modifier,
            onSync = onSync,
        )
    } else {
        SheetsSyncStatusPill(
            viewModel = viewModel,
            modifier = modifier,
            onSync = onSync,
        )
    }
}

@Composable
private fun SheetsSyncStatusPill(
    viewModel: EventManagerViewModel,
    modifier: Modifier = Modifier,
    onSync: (() -> Unit)? = null,
) {
    val platformContext = LocalPlatformContext.current
    val isSyncing by viewModel.isSyncing.collectAsState()
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    var syncPillTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(lastSyncTime) {
        if (lastSyncTime <= 0L) return@LaunchedEffect
        while (true) {
            delay(30_000L)
            syncPillTick++
        }
    }

    val timeAgoLabel = remember(lastSyncTime, syncPillTick) {
        if (lastSyncTime <= 0L) {
            null
        } else {
            DateFormatUtils.formatSyncPillTimeAgo(platformContext, lastSyncTime)
        }
    }

    val label = if (lastSyncTime <= 0L) {
        stringResource(Res.string.last_update_none_line)
    } else {
        stringResource(Res.string.last_update_line, timeAgoLabel.orEmpty())
    }
    val isHealthy = lastSyncTime > 0L

    SyncStatusPillCard(
        modifier = modifier,
        isSyncing = isSyncing,
        onClick = {
            if (onSync != null) {
                onSync()
            } else {
                viewModel.performDifferentialFullSync()
            }
        },
        description = stringResource(Res.string.manual_sync_now),
        dot = if (isHealthy) positiveColor() else MaterialTheme.colorScheme.outline,
        label = label,
    )
}

@Composable
private fun FirebaseSyncStatusPill(
    viewModel: EventManagerViewModel,
    modifier: Modifier = Modifier,
    onSync: (() -> Unit)? = null,
) {
    val platformContext = LocalPlatformContext.current
    val isSyncing by viewModel.isSyncing.collectAsState()
    val firebaseStatus by viewModel.firebaseSyncStatus.collectAsState()
    var syncPillTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(firebaseStatus.lastActivityAt, firebaseStatus.mode) {
        if (firebaseStatus.lastActivityAt <= 0L) return@LaunchedEffect
        while (true) {
            delay(30_000L)
            syncPillTick++
        }
    }

    val timeAgoLabel = remember(firebaseStatus.lastActivityAt, syncPillTick) {
        if (firebaseStatus.lastActivityAt <= 0L) {
            null
        } else {
            DateFormatUtils.formatSyncPillTimeAgo(platformContext, firebaseStatus.lastActivityAt)
        }
    }

    val label = firebasePillLabel(firebaseStatus, timeAgoLabel)
    val hasPending = firebaseStatus.pendingWriteCount > 0
    val hasFailedPending = firebaseStatus.failedPendingWriteCount > 0
    val isLiveHealthy = firebaseStatus.mode == FirebaseSyncTransport.LIVE &&
        !hasPending &&
        !hasFailedPending

    val alert = hasPending || hasFailedPending
    val dot = when {
        alert -> MaterialTheme.colorScheme.error
        firebaseStatus.mode == FirebaseSyncTransport.OFFLINE -> MaterialTheme.colorScheme.outline
        else -> positiveColor()
    }

    SyncStatusPillCard(
        modifier = modifier,
        isSyncing = isSyncing,
        onClick = {
            if (onSync != null) {
                onSync()
            } else {
                viewModel.performDifferentialFullSync()
            }
        },
        description = stringResource(Res.string.firebase_pill_refresh_cd),
        dot = dot,
        label = label,
        alert = alert,
        live = isLiveHealthy,
    )
}

@Composable
private fun firebasePillLabel(
    status: FirebaseSyncStatus,
    timeAgoLabel: String?,
): String {
    if (status.failedPendingWriteCount > 0) {
        return stringResource(Res.string.firebase_pill_failed_pending, status.failedPendingWriteCount)
    }
    if (status.pendingWriteCount > 0) {
        return stringResource(Res.string.firebase_pill_pending, status.pendingWriteCount)
    }
    return when (status.mode) {
        FirebaseSyncTransport.OFFLINE -> {
            if (!status.orgConfigured) {
                stringResource(Res.string.firebase_pill_not_setup)
            } else {
                stringResource(Res.string.firebase_pill_offline)
            }
        }
        FirebaseSyncTransport.PULL -> {
            if (status.lastActivityAt > 0L && timeAgoLabel != null) {
                stringResource(Res.string.firebase_pill_line, timeAgoLabel)
            } else {
                stringResource(Res.string.firebase_pill_pull)
            }
        }
        FirebaseSyncTransport.LIVE -> stringResource(Res.string.firebase_pill_live)
    }
}

/**
 * The connection pill, drawn like the Vestiaire status pills: a coloured dot and a short word,
 * on the card colour, red tinted when something did not reach the server. The dot breathes while
 * the live connection is up. A click syncs now.
 */
@Composable
private fun SyncStatusPillCard(
    modifier: Modifier = Modifier,
    isSyncing: Boolean,
    onClick: () -> Unit,
    description: String,
    dot: Color,
    label: String,
    alert: Boolean = false,
    live: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .adminPress(interaction)
            .clip(AdminShapes.pill)
            .clickable(
                enabled = !isSyncing,
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClickLabel = description,
                onClick = onClick,
            ),
        shape = AdminShapes.pill,
        color = if (alert) scheme.errorContainer.copy(alpha = 0.55f) else adminCardColor(),
        contentColor = if (alert) scheme.onErrorContainer else scheme.onSurface,
        border = BorderStroke(1.dp, if (alert) scheme.errorContainer else adminBorderColor()),
    ) {
        Row(
            modifier = Modifier.height(40.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isSyncing) {
                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = scheme.primary)
            } else {
                StatusDot(dot, breathe = live && adminMotionOn())
            }
            Text(
                text = if (isSyncing) stringResource(Res.string.syncing) else label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** An 8 dp dot; when [breathe], a soft halo grows and fades around it. */
@Composable
private fun StatusDot(color: Color, breathe: Boolean) {
    Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
        if (breathe) {
            val transition = rememberInfiniteTransition(label = "sync_dot")
            val progress by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
                label = "sync_dot_progress",
            )
            Box(
                Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        val scale = 0.6f + 0.9f * progress
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.45f * (1f - progress)
                    }
                    .clip(CircleShape)
                    .background(color),
            )
        }
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
    }
}
