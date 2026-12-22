package com.eventmanager.app.ui.screens.guestlist

import com.eventmanager.app.ui.components.admin.AdminHoverScale
import com.eventmanager.app.ui.components.admin.adminPress
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminSpring
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.countText
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle

/**
 * The round avatar of a row: the volunteer's photo, or the initials for guests (they have no
 * photo). When [checked], a tick covers it; with [onSelect] it is also the row's select box.
 */
@Composable
internal fun GuestAvatar(
    name: String,
    volunteer: Volunteer?,
    size: Dp,
    checked: Boolean = false,
    selectLabel: String = "",
    onSelect: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val tick by animateFloatAsState(if (checked) 1f else 0f, adminSpring(stiffness = 600f), label = "avatarTick")
    Box(
        Modifier.size(size).clip(CircleShape)
            .then(
                if (onSelect == null) Modifier
                else Modifier.hoverable(interaction)
                    .toggleable(value = checked, interactionSource = interaction, indication = LocalIndication.current, role = Role.Checkbox, onValueChange = { onSelect() })
                    .semantics { contentDescription = selectLabel },
            ),
        contentAlignment = Alignment.Center,
    ) {
        ProfilePhotoAvatar(
            name = name,
            photoUrl = volunteer?.profilePhotoUrl.orEmpty(),
            photoPath = volunteer?.profilePhotoPath.orEmpty(),
            size = size,
        )
        if (tick < 0.01f && hovered && onSelect != null) {
            Box(Modifier.matchParentSize().background(scheme.surface.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(size * 0.55f))
            }
        }
        if (tick > 0.01f) {
            Box(
                Modifier.matchParentSize().graphicsLayer { scaleX = tick; scaleY = tick; alpha = tick.coerceIn(0f, 1f) }.clip(CircleShape).background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(size * 0.55f))
            }
        }
    }
}

@Composable
internal fun SmallChip(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = content,
        maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(50)).background(container).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

internal fun weekDayShort(day: LocalDate): String =
    day.dayOfWeek.getDisplayName(JTextStyle.SHORT, ShiftsLocale.current).replaceFirstChar { it.titlecase(ShiftsLocale.current) }

/**
 * One day of the week strip: weekday, date and how many temporary guests come. The chosen day
 * fills with the accent colour; the count pops when it changes.
 */
@Composable
internal fun DayCard(
    day: LocalDate,
    today: LocalDate,
    temporaries: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    val bg by animateColorAsState(if (selected) scheme.primary else adminFieldColor(), adminTween(220), label = "dayBg")
    val fg by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurface, adminTween(220), label = "dayFg")
    val interaction = remember { MutableInteractionSource() }
    // The chosen day stands a touch taller; pressing uses the shared press feedback.
    val scale by animateFloatAsState(if (selected && motion) 1.02f else 1f, adminSpring(stiffness = 600f), label = "dayScale")
    val isToday = day == today
    val spoken = weekDayShort(day) + " " + day.dayOfMonth +
        if (temporaries > 0) ", " + countText(temporaries, Res.string.gl_day_temporaries_one, Res.string.gl_day_temporaries_other) else ""
    val shape = if (compact) AdminShapes.tile else RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = bg,
        contentColor = fg,
        border = if (selected) null else BorderStroke(1.dp, if (isToday) scheme.primary else adminBorderColor()),
        shadowElevation = if (selected) 3.dp else 0.dp,
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .adminPress(interaction, hoverScale = AdminHoverScale)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .semantics { role = Role.Tab; this.selected = selected; contentDescription = spoken },
    ) {
        val weekday = weekDayShort(day).removeSuffix(".")
        if (compact) {
            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(weekday.take(3), style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
                Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (temporaries == 0) Color.Transparent else if (selected) fg else scheme.primary))
            }
        } else {
            // One short line: weekday, date, and how many temporaries come.
            Row(
                Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            ) {
                Text(weekday, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                if (temporaries > 0) {
                    val tint = if (selected) fg else scheme.primary
                    Row(Modifier.popOn(temporaries), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, null, Modifier.size(15.dp), tint = tint)
                        Text(temporaries.toString(), style = MaterialTheme.typography.labelLarge, color = tint, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}
