package com.eventmanager.app.ui.components.announcements

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.announcements.AnnouncementItem
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.ann_all_read
import com.eventmanager.app.resources.ann_close
import com.eventmanager.app.resources.ann_empty
import com.eventmanager.app.resources.ann_make
import com.eventmanager.app.resources.ann_panel_title
import com.eventmanager.app.resources.ann_sent_here
import com.eventmanager.app.resources.ann_today
import com.eventmanager.app.resources.ann_unread_cd
import com.eventmanager.app.resources.ann_unread_many
import com.eventmanager.app.resources.ann_unread_one
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminDialogDrawsScrim
import com.eventmanager.app.ui.components.admin.adminDialogProperties
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.isDarkScheme
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The Annonces window: a 480 dp panel sliding in from the right on computers and tablets, a sheet
 * rising from the bottom on phones ([asPage]). [content] gets the close action, which lets the
 * panel slide out first.
 */
@Composable
fun AnnouncementsPanelWindow(
    onClose: () -> Unit,
    asPage: Boolean,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    if (asPage) {
        AnnouncementsSheet(onClose, content)
        return
    }
    val motion = adminMotionOn()
    val progress = remember { Animatable(if (motion) 0f else 1f) }
    val coroutines = rememberCoroutineScope()
    val latestClose by rememberUpdatedState(onClose)
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (motion) progress.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 480f))
    }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            coroutines.launch {
                if (motion) progress.animateTo(0f, tween(170, easing = AdminEasing))
                latestClose()
            }
        }
    }
    Dialog(onDismissRequest = close, properties = adminDialogProperties()) {
        run {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (adminDialogDrawsScrim) {
                            Modifier.drawBehind { drawRect(Color.Black.copy(alpha = 0.32f * progress.value.coerceIn(0f, 1f))) }
                        } else {
                            Modifier
                        },
                    )
                    .pointerInput(Unit) { detectTapGestures { close() } },
            ) {
                Surface(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(12.dp)
                        .width(480.dp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val p = progress.value
                            alpha = p.coerceIn(0f, 1f)
                            translationX = (1f - p) * 48.dp.toPx()
                        }
                        // Taps on the panel itself must not reach the scrim.
                        .pointerInput(Unit) { detectTapGestures { } },
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 2.dp,
                    shadowElevation = 16.dp,
                    border = if (isDarkScheme()) BorderStroke(1.dp, adminBorderColor()) else null,
                ) {
                    com.eventmanager.app.ui.components.admin.OpaquePopupSurfaces { content(close) }
                }
            }
        }
    }
}

/**
 * The phone sheet: as tall as the announcements need, up to the top of the screen. Closing slides
 * it down first, unless the animations are off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementsSheet(onClose: () -> Unit, content: @Composable (close: () -> Unit) -> Unit) {
    val motion = adminMotionOn()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutines = rememberCoroutineScope()
    val latestClose by rememberUpdatedState(onClose)
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            coroutines.launch {
                if (motion) runCatching { state.hide() }
                latestClose()
            }
        }
    }
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { latestClose() },
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surface,
        contentColor = scheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape),
            )
        },
    ) {
        com.eventmanager.app.ui.components.admin.OpaquePopupSurfaces { content(close) }
    }
}

/** Title, "Faire une annonce" when this space may send, then tonight's announcements. */
@Composable
fun AnnouncementsPanelContent(
    items: List<AnnouncementItem>,
    unreadCount: Int,
    canSend: Boolean,
    timePattern: String,
    onSend: () -> Unit,
    onRead: (String) -> Unit,
    onClose: () -> Unit,
    asPage: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    // asPage: the phone sheet, as tall as its content; otherwise the side panel's full height.
    val side = if (asPage) 20.dp else 24.dp
    Column(if (asPage) modifier.fillMaxWidth().padding(top = 6.dp) else modifier.fillMaxSize().padding(top = 22.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = side),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.ann_panel_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            PanelRoundButton(Icons.Default.Close, stringResource(Res.string.ann_close), onClose)
        }
        Spacer(Modifier.height(if (asPage) 14.dp else 18.dp))
        if (canSend) {
            MakeAnnouncementButton(onSend, Modifier.padding(horizontal = side).fillMaxWidth())
            Spacer(Modifier.height(20.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = side), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.ann_today),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (items.any { !it.mine }) {
                Text(
                    when (unreadCount) {
                        0 -> stringResource(Res.string.ann_all_read)
                        1 -> stringResource(Res.string.ann_unread_one)
                        else -> stringResource(Res.string.ann_unread_many, unreadCount)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (unreadCount > 0) scheme.primary else scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) {
            Box(
                if (asPage) Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 44.dp) else Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(Res.string.ann_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = !asPage),
                contentPadding = PaddingValues(start = side, end = side, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { "${it.announcement.orgId}/${it.announcement.id}" }) { item ->
                    AnnouncementRow(
                        item,
                        timePattern,
                        onRead,
                        if (motion) Modifier.animateItem() else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnouncementRow(item: AnnouncementItem, timePattern: String, onRead: (String) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val a = item.announcement
    val border by animateColorAsState(if (item.unread) scheme.primary else adminBorderColor(), adminTween(220), label = "rowBorder")
    val unreadText = stringResource(Res.string.ann_unread_cd)
    Surface(
        onClick = { onRead(a.id) },
        enabled = item.unread,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = adminCardColor(),
        contentColor = scheme.onSurface,
        border = BorderStroke(if (item.unread) 1.5.dp else 1.dp, border),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Sender, target and "Envoyée d'ici" share what the time leaves; only the target shortens.
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnnouncementSpaceTile(a.senderSpace, 30.dp)
                    announcementSpaceLabel(a.senderSpace)?.let {
                        Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Text(
                        announcementTargetLabel(a),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.mine) SentHereChip()
                }
                if (item.unread) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .background(scheme.primary, CircleShape)
                            .semantics { contentDescription = unreadText },
                    )
                }
                Text(
                    announcementTime(a.sentAt, timePattern),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(a.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (a.message.isNotBlank()) {
                Text(a.message, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SentHereChip() {
    val scheme = MaterialTheme.colorScheme
    Text(
        stringResource(Res.string.ann_sent_here),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = scheme.onSecondaryContainer,
        maxLines = 1,
        modifier = Modifier
            .background(scheme.secondaryContainer, AdminShapes.pill)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun MakeAnnouncementButton(onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier.height(52.dp).adminPress(interaction),
        shape = AdminShapes.pill,
        color = scheme.primary,
        contentColor = scheme.onPrimary,
        interactionSource = interaction,
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Campaign, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(Res.string.ann_make), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun PanelRoundButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = Modifier.size(40.dp).adminPress(interaction, pressedScale = 0.92f),
        shape = CircleShape,
        color = adminFieldColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        interactionSource = interaction,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
        }
    }
}
