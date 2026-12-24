package com.eventmanager.app.ui.components.richdoc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.resources.*
import com.mohamedrejeb.richeditor.model.RichTextState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Which tools a document offers. */
data class RichToolbarConfig(
    val styles: Boolean,
    /** Sizes of the size menu, or null when the caller brings its own ([RichToolbar]'s sizeMenu). */
    val sizes: List<Int>?,
    val strike: Boolean,
    val colors: Boolean,
    val numbered: Boolean,
    val links: Boolean,
    val tables: Boolean,
) {
    companion object {
        val BENEFITS = RichToolbarConfig(
            styles = true, sizes = RichPaste.SIZE_GRID, strike = true, colors = true, numbered = true, links = true, tables = true,
        )

        /** What the certificate PDF can print: no strike, colour, numbering, link or table. */
        val CERTIFICATE = RichToolbarConfig(
            styles = false, sizes = null, strike = false, colors = false, numbered = false, links = false, tables = false,
        )
    }
}

private fun styleLabel(style: InfoStyle): StringResource = when (style) {
    InfoStyle.TITLE -> Res.string.richdoc_style_title
    InfoStyle.SUBTITLE -> Res.string.richdoc_style_subtitle
    InfoStyle.BODY -> Res.string.richdoc_style_body
    InfoStyle.SMALL -> Res.string.richdoc_style_small
}

/**
 * One toolbar for a whole document; it acts on [state], the editor that has the focus.
 * [onAction] runs before and after each change so each one is its own undo step.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RichToolbar(
    state: RichTextState?,
    config: RichToolbarConfig,
    wrap: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    sizeMenu: @Composable () -> Unit = {},
    tableMenu: @Composable () -> Unit = {},
    extra: @Composable () -> Unit = {},
) {
    val enabled = state != null
    // Read so the buttons follow the caret.
    state?.selection
    state?.annotatedString
    fun act(block: (RichTextState) -> Unit) {
        val target = state ?: return
        onAction()
        block(target)
        onAction()
    }

    Surface(modifier = modifier.fillMaxWidth(), tonalElevation = 2.dp, shape = RoundedCornerShape(12.dp)) {
        // Wraps on wide screens; scrolls sideways on a phone, where several rows would hide the text.
        FlowRow(
            modifier = (if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState()))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ToolButton(Icons.AutoMirrored.Filled.Undo, Res.string.richdoc_undo, canUndo, onUndo)
            ToolButton(Icons.AutoMirrored.Filled.Redo, Res.string.richdoc_redo, canRedo, onRedo)
            ToolDivider()
            if (config.styles) StyleMenu(state) { style -> act { RichTextActions.setStyle(it, style) } }
            if (config.sizes != null) {
                SizeMenu(state, config.sizes) { px -> act { RichTextActions.setSize(it, px) } }
            } else {
                sizeMenu()
            }
            ToolDivider()
            ToolToggle(Icons.Default.FormatBold, Res.string.certificate_bold, enabled, state != null && RichTextActions.isBold(state)) {
                act(RichTextActions::toggleBold)
            }
            ToolToggle(Icons.Default.FormatItalic, Res.string.certificate_italic, enabled, state != null && RichTextActions.isItalic(state)) {
                act(RichTextActions::toggleItalic)
            }
            ToolToggle(Icons.Default.FormatUnderlined, Res.string.certificate_underline, enabled, state != null && RichTextActions.isUnderline(state)) {
                act(RichTextActions::toggleUnderline)
            }
            if (config.strike) {
                ToolToggle(Icons.Default.FormatStrikethrough, Res.string.richdoc_strike, enabled, state != null && RichTextActions.isStrike(state)) {
                    act(RichTextActions::toggleStrike)
                }
            }
            if (config.colors) ColorMenu(state) { hex -> act { RichTextActions.setColor(it, hex) } }
            ToolDivider()
            val align = state?.let(RichTextActions::align)
            for ((value, icon, label) in listOf(
                Triple(InfoAlign.L, Icons.AutoMirrored.Filled.FormatAlignLeft, Res.string.certificate_align_left),
                Triple(InfoAlign.C, Icons.Default.FormatAlignCenter, Res.string.certificate_align_center),
                Triple(InfoAlign.R, Icons.AutoMirrored.Filled.FormatAlignRight, Res.string.certificate_align_right),
                Triple(InfoAlign.J, Icons.Default.FormatAlignJustify, Res.string.certificate_align_justify),
            )) {
                ToolToggle(icon, label, enabled, align == value) { act { RichTextActions.setAlign(it, value) } }
            }
            ToolDivider()
            ToolToggle(Icons.AutoMirrored.Filled.FormatListBulleted, Res.string.certificate_bullets, enabled, state?.isUnorderedList == true) {
                act(RichTextActions::toggleBullets)
            }
            if (config.numbered) {
                ToolToggle(Icons.Default.FormatListNumbered, Res.string.richdoc_numbered, enabled, state?.isOrderedList == true) {
                    act(RichTextActions::toggleNumbered)
                }
            }
            if (config.links) LinkButton(state, onAction)
            if (config.tables) tableMenu()
            extra()
        }
    }
}

@Composable
internal fun RichTooltip(text: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberTooltipState(),
    ) { content() }
}

@Composable
internal fun ToolToggle(icon: ImageVector, label: StringResource, enabled: Boolean, checked: Boolean, onClick: () -> Unit) {
    val text = stringResource(label)
    RichTooltip(text) {
        IconToggleButton(
            checked = checked,
            onCheckedChange = { onClick() },
            enabled = enabled,
            colors = IconButtonDefaults.iconToggleButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.size(40.dp).focusProperties { canFocus = false },
        ) { Icon(icon, contentDescription = text, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
internal fun ToolButton(icon: ImageVector, label: StringResource, enabled: Boolean, onClick: () -> Unit) {
    val text = stringResource(label)
    RichTooltip(text) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(40.dp).focusProperties { canFocus = false },
        ) { Icon(icon, contentDescription = text, modifier = Modifier.size(20.dp)) }
    }
}

@Composable
internal fun ToolDivider() {
    VerticalDivider(Modifier.height(40.dp).padding(horizontal = 4.dp, vertical = 8.dp))
}

/** A text button that opens a menu, used by the style and size menus. */
@Composable
internal fun ToolMenuButton(text: String, enabled: Boolean, width: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.width(width.dp).height(40.dp).focusProperties { canFocus = false },
    ) {
        Text(text, modifier = Modifier.weight(1f), maxLines = 1)
        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
    }
}

@Composable
private fun StyleMenu(state: RichTextState?, onPick: (InfoStyle) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = state?.let(RichTextActions::style)
    val label = stringResource(current?.let(::styleLabel) ?: Res.string.richdoc_style)
    Box {
        RichTooltip(stringResource(Res.string.richdoc_style)) {
            ToolMenuButton(label, state != null, 128) { open = true }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (style in InfoStyle.entries) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(styleLabel(style)),
                            fontSize = style.px.sp,
                            fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        open = false
                        onPick(style)
                    },
                )
            }
        }
    }
}

@Composable
private fun SizeMenu(state: RichTextState?, sizes: List<Int>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = state?.let(RichTextActions::size) ?: RichPaste.BODY_PX
    Box {
        RichTooltip(stringResource(Res.string.richdoc_size)) {
            ToolMenuButton(current.toString(), state != null, 72) { open = true }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (px in sizes) {
                DropdownMenuItem(
                    text = { Text(px.toString(), fontWeight = if (px == current) FontWeight.Bold else FontWeight.Normal) },
                    onClick = {
                        open = false
                        onPick(px)
                    },
                )
            }
        }
    }
}

@Composable
private fun ColorMenu(state: RichTextState?, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = state?.let(RichTextActions::color)
    val colors = MaterialTheme.colorScheme
    Box {
        val label = stringResource(Res.string.richdoc_color)
        RichTooltip(label) {
            IconButton(
                onClick = { open = true },
                enabled = state != null,
                modifier = Modifier.size(40.dp).focusProperties { canFocus = false },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.FormatColorText, contentDescription = label, modifier = Modifier.size(20.dp))
                    Box(
                        Modifier.padding(top = 1.dp).width(18.dp).height(3.dp)
                            .background(current?.let(RichTextActions::parse) ?: colors.onSurface, RoundedCornerShape(2.dp)),
                    )
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.richdoc_color_default)) },
                leadingIcon = {
                    Box(Modifier.size(20.dp).background(colors.onSurface, CircleShape)) {
                        if (current == null) Icon(Icons.Default.Check, null, tint = colors.surface, modifier = Modifier.size(16.dp).align(Alignment.Center))
                    }
                },
                onClick = {
                    open = false
                    onPick(null)
                },
            )
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (hex in RichTextActions.PALETTE) {
                    val color = RichTextActions.parse(hex) ?: continue
                    Box(
                        Modifier.size(28.dp).background(color, CircleShape)
                            .border(if (hex == current) 2.dp else 0.dp, colors.onSurface, CircleShape),
                    ) {
                        IconButton(
                            onClick = {
                                open = false
                                onPick(hex)
                            },
                            modifier = Modifier.size(28.dp).focusProperties { canFocus = false },
                        ) {
                            if (hex == current) Icon(Icons.Default.Check, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkButton(state: RichTextState?, onAction: () -> Unit) {
    var editing by remember { mutableStateOf<TextRange?>(null) }
    ToolToggle(Icons.Default.Link, Res.string.richdoc_link, state != null, state?.isLink == true) {
        editing = state?.selection
    }
    val selection = editing
    if (selection != null && state != null) {
        LinkDialog(
            initialUrl = state.selectedLinkUrl.orEmpty(),
            askText = !state.isLink && selection.collapsed,
            canRemove = state.isLink,
            onDismiss = { editing = null },
            onRemove = {
                editing = null
                state.selection = selection
                onAction()
                RichTextActions.removeLink(state)
                onAction()
            },
            onApply = { text, url ->
                editing = null
                state.selection = selection
                onAction()
                RichTextActions.setLink(state, text, url)
                onAction()
            },
        )
    }
}

@Composable
private fun LinkDialog(
    initialUrl: String,
    askText: Boolean,
    canRemove: Boolean,
    onDismiss: () -> Unit,
    onRemove: () -> Unit,
    onApply: (text: String, url: String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(initialUrl) }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.richdoc_link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (askText) {
                    OutlinedTextField(text, { text = it }, label = { Text(stringResource(Res.string.richdoc_link_text)) }, singleLine = true)
                }
                OutlinedTextField(
                    url,
                    {
                        url = it
                        invalid = false
                    },
                    label = { Text(stringResource(Res.string.richdoc_link_url)) },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(stringResource(Res.string.richdoc_link_invalid)) }) else null,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val safe = RichTextActions.normalizeUrl(url)
                    if (safe == null) invalid = true else onApply(text.trim(), safe)
                },
                enabled = url.isNotBlank(),
            ) { Text(stringResource(Res.string.certificate_apply)) }
        },
        dismissButton = {
            Row {
                if (canRemove) TextButton(onClick = onRemove) { Text(stringResource(Res.string.richdoc_link_remove)) }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            }
        },
    )
}
