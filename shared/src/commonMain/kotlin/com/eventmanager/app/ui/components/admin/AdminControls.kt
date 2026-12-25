package com.eventmanager.app.ui.components.admin

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Height of pills, chips and fields on the admin pages. Phones get a little more for the thumb. */
val AdminControlHeight = 40.dp
val AdminPhoneControlHeight = 44.dp

/**
 * The page's main switch: a pill with a thumb that slides to the chosen option.
 * [segmentWidth] null makes the options share the available width.
 */
@Composable
fun <T> MainSwitch(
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
        shape = AdminShapes.pill,
        // The track sits deeper than the page, the thumb above it, in both themes.
        color = if (isDarkScheme()) scheme.surfaceContainerLowest else scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, adminBorderColor()),
    ) {
        BoxWithConstraints(Modifier.padding(4.dp)) {
            val segment = segmentWidth ?: (maxWidth / options.size)
            val thumbOffset by animateDpAsState(segment * index, animationSpec = adminSpring(stiffness = 520f), label = "switchThumb")
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .width(segment)
                    .height(height - 8.dp)
                    .shadow(2.dp, AdminShapes.pill)
                    .clip(AdminShapes.pill)
                    .background(if (isDarkScheme()) scheme.surfaceContainerHighest else scheme.surfaceContainerLowest),
            )
            Row {
                options.forEachIndexed { i, (value, label) ->
                    val active = i == index
                    val textColor by animateColorAsState(
                        if (active) scheme.onSurface else scheme.onSurfaceVariant,
                        animationSpec = adminTween(200),
                        label = "switchText",
                    )
                    Box(
                        Modifier
                            .width(segment)
                            .height(height - 8.dp)
                            .clip(AdminShapes.pill)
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
 * A slim rounded search field. [trailing] replaces the clear button shown while text is typed.
 * Filled and outlined so it stays visible over the animated background.
 */
@Composable
fun PillSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    height: Dp = AdminControlHeight,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val idleBorder = adminBorderColor()
    val border by animateColorAsState(
        if (focused) scheme.primary else idleBorder,
        animationSpec = adminTween(160),
        label = "searchBorder",
    )
    val fill = adminFieldColor()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        singleLine = true,
        interactionSource = interaction,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier.height(height),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(AdminShapes.pill)
                    .background(fill)
                    .border(if (focused) 1.5.dp else 1.dp, border, AdminShapes.pill)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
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
fun SmallClearButton(description: String? = null, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Default.Close, contentDescription = description, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}

/** A slim rounded button showing the chosen value; it opens the list of options below it. */
@Composable
fun <T> PillPicker(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = AdminControlHeight,
    /** Optional muted words in front of the value, such as "Trier par". */
    prefix: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val arrow = adminChevronRotation(open)
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(AdminShapes.pill)
                .background(adminFieldColor())
                .border(1.dp, adminBorderColor(), AdminShapes.pill)
                .clickable { open = true }
                .semantics { contentDescription = "$label: $value"; role = Role.DropdownList }
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (prefix != null) {
                Text(prefix, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(end = 6.dp))
            }
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp).size(20.dp).graphicsLayer { rotationZ = arrow },
            )
        }
        AdminMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                val text = optionLabel(option)
                AdminMenuItem(text = text, onClick = { onPick(option); open = false }, selected = text == value)
            }
        }
    }
}

/**
 * The list filter of every admin page: a pill with an optional count. Selected = filled with the
 * accent colour; others are a near opaque surface with a border, readable on the background.
 */
@Composable
fun AdminFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    leading: (@Composable () -> Unit)? = null,
    height: Dp = AdminControlHeight,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.primary else adminFieldColor(), adminTween(200), label = "pillBg")
    val fg by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurface, adminTween(200), label = "pillFg")
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = AdminShapes.pill,
        color = bg,
        contentColor = fg,
        border = if (selected) null else BorderStroke(1.dp, adminBorderColor()),
        modifier = modifier
            .adminPress(interaction, hoverScale = AdminHoverScale)
            .clip(AdminShapes.pill)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .semantics { role = Role.Tab; this.selected = selected },
    ) {
        Row(Modifier.height(height).padding(start = if (leading != null) 10.dp else 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            if (count != null) {
                Spacer(Modifier.width(8.dp))
                RollingNumber(count, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = fg.copy(alpha = 0.85f))
            }
        }
    }
}

/**
 * "Ajouter" with, when [menu] is given, an arrow next to it opening more ways to add.
 * Same shape on every admin page.
 */
@Composable
fun AdminAddButton(
    label: String,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    moreDescription: String? = null,
    menu: (@Composable (close: () -> Unit) -> Unit)? = null,
) {
    if (menu == null) {
        Button(onClick = onAdd, modifier = modifier.height(44.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, maxLines = 1)
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row {
            Button(
                onClick = onAdd,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50, topEndPercent = 10, bottomEndPercent = 10),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, maxLines = 1)
            }
            Spacer(Modifier.width(2.dp))
            Button(
                onClick = { open = true },
                modifier = Modifier.height(44.dp).semantics { if (moreDescription != null) contentDescription = moreDescription },
                contentPadding = PaddingValues(horizontal = 10.dp),
                shape = RoundedCornerShape(topStartPercent = 10, bottomStartPercent = 10, topEndPercent = 50, bottomEndPercent = 50),
            ) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
            }
        }
        AdminMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
    }
}

/**
 * A round action of a phone header (add, history, view). [active] fills it with the accent
 * colour, for a view that is not the default one.
 */
@Composable
fun AdminHeaderAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    primary: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val filled = active || primary
    val interaction = remember { MutableInteractionSource() }
    FilledTonalIconButton(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier.adminPress(interaction, hoverScale = AdminHoverScale).size(AdminPhoneControlHeight),
        colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (filled) scheme.primary else scheme.secondaryContainer,
            contentColor = if (filled) scheme.onPrimary else scheme.onSecondaryContainer,
        ),
    ) {
        Icon(icon, contentDescription = description)
    }
}
