package com.eventmanager.app.ui.components.announcements

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.announcements.AnnouncementItem
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.ann_ack
import com.eventmanager.app.resources.ann_ack_next
import com.eventmanager.app.resources.ann_count
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminPress
import org.jetbrains.compose.resources.stringResource

/**
 * The received announcement, at the top of the screen until "Compris". Others waiting show as a
 * card edge under it and in "1 sur 2". [compact]: phone width.
 */
@Composable
fun AnnouncementCards(
    cards: List<AnnouncementItem>,
    timePattern: String,
    compact: Boolean,
    onAcknowledge: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = cards.firstOrNull() ?: return
    val motion = adminMotionOn()
    val more = cards.size > 1
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 12.dp else 24.dp)
            .padding(top = if (compact) 12.dp else 84.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = 620.dp).fillMaxWidth()) {
            if (more) {
                // The edge of the next card, peeking under the current one.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp)
                        .offset(y = 12.dp)
                        .fillMaxWidth()
                        .height(40.dp)
                        .background(adminFieldColor(), RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                        .border(1.dp, adminBorderColor(), RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
                )
            }
            AnimatedContent(
                targetState = current,
                contentKey = { it.announcement.orgId + "/" + it.announcement.id },
                transitionSpec = {
                    if (motion) {
                        (slideInVertically { -it / 3 } + fadeIn()) togetherWith (slideOutVertically { it / 4 } + fadeOut())
                    } else {
                        fadeIn(initialAlpha = 1f) togetherWith fadeOut(targetAlpha = 1f)
                    }
                },
                label = "announcementCard",
            ) { item ->
                AnnouncementCard(
                    item = item,
                    timePattern = timePattern,
                    compact = compact,
                    position = cards.indexOf(item).coerceAtLeast(0) + 1,
                    total = cards.size,
                    onAcknowledge = { onAcknowledge(item.announcement.id) },
                )
            }
        }
    }
}

@Composable
private fun AnnouncementCard(
    item: AnnouncementItem,
    timePattern: String,
    compact: Boolean,
    position: Int,
    total: Int,
    onAcknowledge: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val a = item.announcement
    val motion = adminMotionOn()
    val drop = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { if (motion) drop.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = drop.value
                alpha = p.coerceIn(0f, 1f)
                translationY = (1f - p) * -24.dp.toPx()
            }
            .semantics { liveRegion = LiveRegionMode.Assertive },
        shape = RoundedCornerShape(28.dp),
        color = adminCardColor().copy(alpha = 1f),
        contentColor = scheme.onSurface,
        border = BorderStroke(2.dp, scheme.primary),
        shadowElevation = 18.dp,
    ) {
        Column(
            Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AnnouncementSpaceTile(a.senderSpace, 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    announcementSpaceLabel(a.senderSpace)?.let {
                        Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(announcementTargetLabel(a), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                Text(
                    announcementTime(a.sentAt, timePattern),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(
                a.title,
                style = MaterialTheme.typography.headlineSmall,
                fontSize = if (compact) 24.sp else 28.sp,
                lineHeight = if (compact) 28.sp else 32.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (a.message.isNotBlank()) {
                Text(a.message, style = MaterialTheme.typography.bodyLarge, fontSize = if (compact) 16.sp else 18.sp, lineHeight = if (compact) 22.sp else 26.sp)
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (total > 1) stringResource(Res.string.ann_count, position, total) else "",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                AcknowledgeButton(
                    if (compact && total > 1) stringResource(Res.string.ann_ack_next) else stringResource(Res.string.ann_ack),
                    onAcknowledge,
                )
            }
        }
    }
}

@Composable
private fun AcknowledgeButton(text: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = Modifier.height(52.dp).adminPress(interaction),
        shape = AdminShapes.pill,
        color = scheme.primary,
        contentColor = scheme.onPrimary,
        interactionSource = interaction,
    ) {
        Box(Modifier.padding(horizontal = 30.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        }
    }
}
