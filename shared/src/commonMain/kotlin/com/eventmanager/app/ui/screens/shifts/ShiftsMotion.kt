package com.eventmanager.app.ui.screens.shifts

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** Follows the "page animations" setting: when false, every change on the shifts page is instant. */
internal val LocalShiftsMotion = compositionLocalOf { true }

/** A soft spring that settles without bouncing, or an instant change when animations are off. */
@Composable
internal fun <T> shiftsSpring(stiffness: Float = Spring.StiffnessMediumLow): FiniteAnimationSpec<T> =
    if (LocalShiftsMotion.current) spring(dampingRatio = 0.88f, stiffness = stiffness) else snap()

private val SoftEasing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
internal fun <T> shiftsTween(durationMillis: Int = 260): FiniteAnimationSpec<T> =
    if (LocalShiftsMotion.current) tween(durationMillis, easing = SoftEasing) else snap()

/** Content swap: the new view fades in while settling from a slight zoom; the old one just fades. */
internal fun fadeThrough(enabled: Boolean): ContentTransform =
    if (!enabled) EnterTransition.None togetherWith ExitTransition.None
    else (fadeIn(tween(280, delayMillis = 60, easing = SoftEasing)) + scaleIn(tween(320, easing = SoftEasing), initialScale = 0.985f)) togetherWith
        fadeOut(tween(120))

/** Push and pop between phone screens, with the outgoing screen moving a little behind. */
internal fun <S> AnimatedContentTransitionScope<S>.pushPop(enabled: Boolean, forward: Boolean): ContentTransform {
    if (!enabled) return EnterTransition.None togetherWith ExitTransition.None
    val slide = spring<IntOffset>(dampingRatio = 0.92f, stiffness = 420f)
    return if (forward) {
        (slideInHorizontally(slide) { it } + fadeIn(tween(200))) togetherWith
            (slideOutHorizontally(slide) { -it / 4 } + fadeOut(tween(220)))
    } else {
        (slideInHorizontally(slide) { -it / 4 } + fadeIn(tween(220))) togetherWith
            (slideOutHorizontally(slide) { it } + fadeOut(tween(200)))
    }
}

internal fun barEnter(enabled: Boolean): EnterTransition =
    if (enabled) expandVertically(spring(dampingRatio = 0.9f, stiffness = 500f)) + fadeIn(tween(180)) else EnterTransition.None

internal fun barExit(enabled: Boolean): ExitTransition =
    if (enabled) shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 500f)) + fadeOut(tween(140)) else ExitTransition.None

/**
 * A panel that lets the app background show through a little. The page keeps the topographic
 * or arcs background behind it, so text stays on a near opaque surface to remain readable.
 */
@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    alpha: Float = 0.9f,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = shape,
        color = scheme.surface.copy(alpha = alpha),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        content = content,
    )
}

/** Background of a list row that brightens under the pointer and when selected, with a short fade. */
@Composable
internal fun Modifier.rowHighlight(selected: Boolean, shape: Shape? = null, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        when {
            selected -> scheme.secondaryContainer
            hovered -> scheme.onSurface.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        animationSpec = shiftsTween(180),
        label = "rowHighlight",
    )
    val base = if (shape != null) this.clip(shape) else this
    return base
        .background(color)
        .hoverable(interaction)
        .clickable(interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
}

/**
 * The page's main switch: a pill with a thumb that slides to the chosen option.
 * [segmentWidth] null makes the options share the available width.
 */
@Composable
internal fun <T> MainSwitch(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    segmentWidth: Dp? = 170.dp,
    height: Dp = 44.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
    ) {
        BoxWithConstraints(Modifier.padding(4.dp)) {
            val segment = segmentWidth ?: (maxWidth / options.size)
            val thumbOffset by animateDpAsState(segment * index, animationSpec = shiftsSpring(stiffness = 520f), label = "switchThumb")
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .width(segment)
                    .height(height - 8.dp)
                    .shadow(2.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surface),
            )
            Row {
                options.forEachIndexed { i, (value, label) ->
                    val active = i == index
                    val textColor by animateColorAsState(
                        if (active) scheme.onSurface else scheme.onSurfaceVariant,
                        animationSpec = shiftsTween(200),
                        label = "switchText",
                    )
                    Box(
                        Modifier
                            .width(segment)
                            .height(height - 8.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelect(value) }
                            .semantics { role = Role.Tab; this.selected = active },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = textColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp),
                        )
                    }
                }
            }
        }
    }
}


/**
 * A slim rounded search field, lighter than an outlined text box. [trailing] replaces the clear
 * button shown while text is typed.
 */
@Composable
internal fun PillSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val fill by animateColorAsState(
        if (focused) scheme.surface else scheme.onSurface.copy(alpha = 0.06f),
        animationSpec = shiftsTween(160),
        label = "searchFill",
    )
    val border by animateColorAsState(
        if (focused) scheme.primary.copy(alpha = 0.6f) else Color.Transparent,
        animationSpec = shiftsTween(160),
        label = "searchBorder",
    )
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        singleLine = true,
        interactionSource = interaction,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.height(40.dp),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(50))
                    .background(fill)
                    .border(1.dp, border, RoundedCornerShape(50))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Default.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Box(Modifier.weight(1f).padding(start = 8.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
                when {
                    trailing != null -> trailing()
                    value.isNotEmpty() && !readOnly -> SmallClearButton { onValueChange("") }
                    else -> Box(Modifier.width(8.dp))
                }
            }
        },
    )
}

@Composable
internal fun SmallClearButton(description: String? = null, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Default.Close,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** A slim rounded button showing the chosen value; it opens the list of options below it. */
@Composable
internal fun <T> PillPicker(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val arrow by androidx.compose.animation.core.animateFloatAsState(if (open) 180f else 0f, animationSpec = shiftsTween(200), label = "pickerArrow")
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(50))
                .background(scheme.onSurface.copy(alpha = 0.06f))
                .clickable { open = true }
                .semantics { contentDescription = "$label: $value"; role = Role.DropdownList }
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp).size(20.dp).graphicsLayer { rotationZ = arrow },
            )
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                androidx.compose.material3.DropdownMenuItem(text = { Text(optionLabel(option)) }, onClick = { onPick(option); open = false })
            }
        }
    }
}
