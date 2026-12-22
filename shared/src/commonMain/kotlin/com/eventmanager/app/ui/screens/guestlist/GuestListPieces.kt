package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.countText
import com.eventmanager.app.ui.screens.shifts.shiftsTween
import java.time.LocalDate
import java.time.format.TextStyle as JTextStyle

/** Two letters for the round avatar. */
internal fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2)
        else -> "${parts[0].first()}${parts[1].first()}"
    }.uppercase()
}

/** A soft round avatar whose tint follows the name, so the same person keeps the same colour. */
@Composable
internal fun NameAvatar(name: String, size: Int = 34, checked: Boolean = false, selectLabel: String = "", onSelect: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val tints = listOf(scheme.primaryContainer, scheme.secondaryContainer, scheme.tertiaryContainer, scheme.surfaceVariant)
    val tint = tints[(name.hashCode() and 0x7fffffff) % tints.size]
    val bg by animateColorAsState(if (checked) scheme.primary else tint, shiftsTween(200), label = "avatarBg")
    val flip by animateFloatAsState(if (checked) 1f else 0f, if (motionOn()) spring(dampingRatio = 0.6f, stiffness = 420f) else spring(stiffness = 100_000f), label = "avatarFlip")
    Box(
        Modifier.size(size.dp).graphicsLayer { rotationY = flip * 180f; cameraDistance = 12f * density }.clip(CircleShape).background(bg)
            .then(
                if (onSelect == null) Modifier
                else Modifier.hoverable(interaction)
                    .toggleable(value = checked, interactionSource = interaction, indication = LocalIndication.current, role = Role.Checkbox, onValueChange = { onSelect() })
                    .semantics { contentDescription = selectLabel },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (flip < 0.5f && hovered && onSelect != null) {
            Icon(androidx.compose.material.icons.Icons.Default.Check, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size((size * 0.55f).dp))
        } else if (flip < 0.5f) {
            Text(initialsOf(name), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        } else {
            Icon(
                androidx.compose.material.icons.Icons.Default.Check,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier.size((size * 0.55f).dp).graphicsLayer { rotationY = 180f },
            )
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

/** The list filters, as pills with a count. */
@Composable
internal fun FilterPill(label: String, count: Int?, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.primary else scheme.surface.copy(alpha = 0.85f), shiftsTween(200), label = "pillBg")
    val fg by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurface, shiftsTween(200), label = "pillFg")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && motionOn()) 0.94f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "pillPress")
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        contentColor = fg,
        border = if (selected) null else BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .semantics { role = Role.Tab; this.selected = selected },
    ) {
        Row(Modifier.height(36.dp).padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            if (count != null) {
                Spacer(Modifier.width(8.dp))
                Text(count.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = fg.copy(alpha = 0.7f), modifier = Modifier.popOn(count))
            }
        }
    }
}

private val LocalIndication = androidx.compose.foundation.LocalIndication

internal fun weekDayShort(day: LocalDate): String =
    day.dayOfWeek.getDisplayName(JTextStyle.SHORT, ShiftsLocale.current).replaceFirstChar { it.titlecase(ShiftsLocale.current) }

/**
 * One day of the week strip: weekday, date and how many temporary guests come. The chosen day
 * fills with the accent colour and pops; the count bounces when it changes.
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
    val bg by animateColorAsState(if (selected) scheme.primary else scheme.surface.copy(alpha = 0.88f), shiftsTween(220), label = "dayBg")
    val fg by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurface, shiftsTween(220), label = "dayFg")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        when {
            pressed && motionOn() -> 0.95f
            selected && motionOn() -> 1.02f
            else -> 1f
        },
        spring(dampingRatio = 0.5f, stiffness = 600f),
        label = "dayScale",
    )
    val isToday = day == today
    val spoken = weekDayShort(day) + " " + day.dayOfMonth +
        if (temporaries > 0) ", " + countText(temporaries, Res.string.gl_day_temporaries_one, Res.string.gl_day_temporaries_other) else ""
    Surface(
        shape = RoundedCornerShape(if (compact) 12.dp else 14.dp),
        color = bg,
        contentColor = fg,
        border = if (selected) null else BorderStroke(1.dp, if (isToday) scheme.primary.copy(alpha = 0.6f) else scheme.outlineVariant.copy(alpha = 0.6f)),
        shadowElevation = if (selected) 3.dp else 0.dp,
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(if (compact) 12.dp else 14.dp))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .semantics { role = Role.Tab; this.selected = selected; contentDescription = spoken },
    ) {
        val weekday = weekDayShort(day).removeSuffix(".")
        if (compact) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(weekday.take(3), style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.8f), maxLines = 1)
                Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                Box(Modifier.size(4.dp).clip(CircleShape).background(if (temporaries == 0) Color.Transparent else if (selected) fg else scheme.primary))
            }
        } else {
            // One short line: weekday, date, and how many temporaries come.
            Row(
                Modifier.fillMaxWidth().height(38.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            ) {
                Text(weekday, style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                if (temporaries > 0) {
                    val tint = if (selected) fg else scheme.primary
                    Row(Modifier.popOn(temporaries), verticalAlignment = Alignment.CenterVertically) {
                        Icon(androidx.compose.material.icons.Icons.Default.Person, null, Modifier.size(13.dp), tint = tint)
                        Text(temporaries.toString(), style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}
