package com.eventmanager.app.ui.components.announcements

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.ann_bell_unread_many_cd
import com.eventmanager.app.resources.ann_bell_unread_one_cd
import com.eventmanager.app.resources.ann_panel_title
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminSpring
import org.jetbrains.compose.resources.stringResource

/** Red of the unread badge, the same in both themes so it reads as "new" everywhere. */
private val BadgeRed = Color(0xFFB3261E)

/**
 * The bell of every space header. It opens the Annonces panel; the red badge counts what was
 * received and not read yet. [active] while the panel is open.
 */
@Composable
fun AnnouncementBell(
    unread: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    container: Color = adminFieldColor(),
    content: Color = MaterialTheme.colorScheme.onSurface,
    border: Color? = adminBorderColor(),
    active: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val description = when {
        unread <= 0 -> stringResource(Res.string.ann_panel_title)
        unread == 1 -> stringResource(Res.string.ann_bell_unread_one_cd)
        else -> stringResource(Res.string.ann_bell_unread_many_cd, unread)
    }
    Box(modifier.size(size)) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .adminPress(interaction, pressedScale = 0.92f, hoverScale = 1.06f)
                .semantics {
                    contentDescription = description
                    role = Role.Button
                },
            shape = CircleShape,
            color = if (active) scheme.primaryContainer else container,
            contentColor = if (active) scheme.onPrimaryContainer else content,
            border = border?.let { BorderStroke(1.dp, if (active) scheme.primaryContainer else it) },
            interactionSource = interaction,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Notifications, contentDescription = null, modifier = Modifier.size(size * 0.5f))
            }
        }
        AnnouncementBadge(unread, Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp))
    }
}

/** "2", "9+": pops in when something new arrives, leaves when all is read. */
@Composable
fun AnnouncementBadge(count: Int, modifier: Modifier = Modifier) {
    val motion = adminMotionOn()
    var shown by remember { mutableIntStateOf(count) }
    if (count > 0) shown = count
    val pop = remember { Animatable(1f) }
    LaunchedEffect(count) {
        if (motion && count > 0) {
            pop.snapTo(0.7f)
            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f))
        }
    }
    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = if (motion) scaleIn(adminSpring()) + fadeIn() else EnterTransition.None,
        exit = if (motion) scaleOut() + fadeOut() else ExitTransition.None,
    ) {
        Box(
            Modifier
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .heightIn(min = 18.dp)
                .widthIn(min = 18.dp)
                .background(BadgeRed, CircleShape)
                .padding(horizontal = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (shown > 9) "9+" else shown.toString(),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
