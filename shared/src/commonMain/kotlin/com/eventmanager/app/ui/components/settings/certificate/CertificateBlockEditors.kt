package com.eventmanager.app.ui.components.settings.certificate

import com.eventmanager.app.ui.components.settings.SettingsTextField
import com.eventmanager.app.ui.components.settings.SettingsAlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Wc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.portal.certificate.CertSize
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.richdoc.RichPasteScope
import com.eventmanager.app.ui.components.richdoc.RichSplice
import com.eventmanager.app.ui.components.richdoc.RichStatesHistory
import com.eventmanager.app.ui.components.richdoc.RichToolbar
import com.eventmanager.app.ui.components.richdoc.RichToolbarConfig
import com.eventmanager.app.ui.components.richdoc.RichTooltip
import com.eventmanager.app.ui.components.richdoc.ToolDivider
import com.eventmanager.app.ui.components.richdoc.richShortcuts
import com.eventmanager.app.ui.components.richdoc.rtfToBlocks
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.ui.BasicRichTextEditor
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun blockTitle(key: String): StringResource = when (key) {
    "header" -> Res.string.certificate_block_header
    "title" -> Res.string.certificate_block_title
    "intro" -> Res.string.certificate_block_intro
    "MANDATE" -> Res.string.certificate_block_mandate
    "SHIFT" -> Res.string.certificate_block_shift
    "PHOTO" -> Res.string.certificate_block_photo
    "GRAPHIC_EVENT" -> Res.string.certificate_block_graphic_event
    "GRAPHIC_ASSOCIATION" -> Res.string.certificate_block_graphic_association
    "OTHER" -> Res.string.certificate_block_other
    "MEETING" -> Res.string.certificate_block_meeting
    "closing" -> Res.string.certificate_block_closing
    "dateLine" -> Res.string.certificate_block_date_line
    else -> Res.string.certificate_block_footer
}

private fun variantLabel(variant: CertVariant): StringResource = when (variant) {
    CertVariant.ONE -> Res.string.certificate_variant_one
    CertVariant.MANY -> Res.string.certificate_variant_many
    CertVariant.MANY_ONE_ROLE -> Res.string.certificate_variant_many_one_role
    CertVariant.LINE -> Res.string.certificate_variant_line
}

internal fun variableLabel(key: String): StringResource = when (key) {
    "firstName" -> Res.string.certificate_var_firstName
    "lastName" -> Res.string.certificate_var_lastName
    "association" -> Res.string.certificate_var_association
    "period" -> Res.string.certificate_var_period
    "start" -> Res.string.certificate_var_start
    "end" -> Res.string.certificate_var_end
    "date" -> Res.string.certificate_var_date
    "count" -> Res.string.certificate_var_count
    "role" -> Res.string.certificate_var_role
    "description" -> Res.string.certificate_var_description
    "roles" -> Res.string.certificate_var_roles
    "place" -> Res.string.certificate_var_place
    else -> Res.string.certificate_var_today
}

private fun sizeLabel(size: CertSize): StringResource = when (size) {
    CertSize.SMALL -> Res.string.certificate_size_small
    CertSize.NORMAL -> Res.string.certificate_size_normal
    CertSize.LARGE -> Res.string.certificate_size_large
    CertSize.TITLE -> Res.string.certificate_size_title
}

/** One toolbar for all blocks; it acts on the editor that last had the focus. */
@Composable
internal fun CertificateToolbar(model: CertificateEditorModel, wrap: Boolean, modifier: Modifier = Modifier) {
    val state = model.active
    val key = model.activeKey
    var genderFor by remember { mutableStateOf<Pair<TextRange, String>?>(null) }

    CertificateTextToolbar(state, model.history, wrap, modifier) {
        ToolDivider()
        VariableMenu(state, labelOf = model.labelOf, variables = key?.let { (k, v) -> CertificateBlocks.all.first { it.key == k }.variables(v) }.orEmpty())
        val word = state?.let(CertificateTextActions::selectedWord)
        val genderLabel = stringResource(Res.string.certificate_gender)
        RichTooltip(if (word == null) stringResource(Res.string.certificate_gender_hint) else genderLabel) {
            TextButton(
                onClick = { if (state != null && word != null) genderFor = state.selection to word },
                enabled = word != null,
                modifier = Modifier.focusProperties { canFocus = false },
            ) {
                Icon(Icons.Default.Wc, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(genderLabel)
            }
        }
    }

    val pending = genderFor
    if (pending != null && state != null) {
        GenderDialog(
            word = pending.second,
            onDismiss = { genderFor = null },
            onApply = { forms ->
                CertificateTextActions.makeAgreement(state, pending.first, forms)
                genderFor = null
            },
        )
    }
}

/**
 * Text formatting only (bold, alignment, size, bullets) on [state]. The template editor adds its
 * variable and agreement tools in [extra]; a certificate being reviewed has none, its text is resolved.
 */
@Composable
internal fun CertificateTextToolbar(
    state: RichTextState?,
    history: RichStatesHistory,
    wrap: Boolean,
    modifier: Modifier = Modifier,
    extra: @Composable () -> Unit = {},
) {
    RichToolbar(
        state = state,
        config = RichToolbarConfig.CERTIFICATE,
        wrap = wrap,
        canUndo = history.canUndo,
        canRedo = history.canRedo,
        onUndo = history::undo,
        onRedo = history::redo,
        onAction = history::checkpoint,
        modifier = modifier,
        sizeMenu = { SizeMenu(state, history::checkpoint) },
        extra = extra,
    )
}

@Composable
private fun SizeMenu(state: RichTextState?, onAction: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = state?.let(CertificateTextActions::size) ?: CertSize.NORMAL
    Box {
        TextButton(
            onClick = { open = true },
            enabled = state != null,
            modifier = Modifier.width(112.dp).height(40.dp).focusProperties { canFocus = false },
        ) {
            Text(stringResource(sizeLabel(current)), modifier = Modifier.weight(1f))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        com.eventmanager.app.ui.components.admin.AdminMenu(expanded = open, onDismissRequest = { open = false }) {
            for (size in CertSize.entries) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(sizeLabel(size)),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = CertificateTextActions.sizeSp(size)),
                        )
                    },
                    onClick = {
                        open = false
                        state?.let {
                            onAction()
                            CertificateTextActions.setSize(it, size)
                            onAction()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun VariableMenu(state: RichTextState?, variables: List<String>, labelOf: (String) -> String) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { open = true },
            enabled = state != null && variables.isNotEmpty(),
            modifier = Modifier.focusProperties { canFocus = false },
        ) {
            Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.certificate_insert_variable))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        com.eventmanager.app.ui.components.admin.AdminMenu(expanded = open, onDismissRequest = { open = false }) {
            for (key in variables) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(variableLabel(key)), modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(16.dp))
                            Text(
                                labelOf(key),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        open = false
                        state?.let { CertificateTextActions.insertVariable(it, key, labelOf(key)) }
                    },
                )
            }
        }
    }
}

@Composable
private fun GenderDialog(word: String, onDismiss: () -> Unit, onApply: (List<String>) -> Unit) {
    var male by remember { mutableStateOf(word) }
    var female by remember { mutableStateOf(word + "e") }
    var other by remember { mutableStateOf(word + "x") }
    val valid = male.isNotBlank() && female.isNotBlank() && other.isNotBlank()
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.certificate_gender)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsTextField(male, { male = it }, label = { Text(stringResource(Res.string.certificate_gender_male)) }, singleLine = true)
                SettingsTextField(female, { female = it }, label = { Text(stringResource(Res.string.certificate_gender_female)) }, singleLine = true)
                SettingsTextField(other, { other = it }, label = { Text(stringResource(Res.string.certificate_gender_nonbinary)) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(listOf(male.trim(), female.trim(), other.trim())) }, enabled = valid) {
                Text(stringResource(Res.string.certificate_apply))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** A block of the document: its title, the variant tabs when it has several, and a page-like rich text area. */
@Composable
internal fun CertificateBlockCard(
    model: CertificateEditorModel,
    spec: CertBlockSpec,
    family: FontFamily,
    placeholder: String? = null,
    extra: @Composable (() -> Unit)? = null,
) {
    val variant = model.variantOf(spec.key)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(blockTitle(spec.key)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        }
        if (spec.variants.size > 1) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (v in spec.variants) {
                    FilterChip(
                        selected = v == variant,
                        onClick = { model.showVariant(spec.key, v) },
                        label = { Text(stringResource(variantLabel(v))) },
                    )
                }
            }
        }
        val key = spec.key to variant
        CertificateTextArea(
            state = model.editor(spec.key, variant),
            family = family,
            active = model.activeKey == key,
            placeholder = placeholder,
            history = model.history,
            labelOf = model.labelOf,
            onFocused = { model.activeKey = key },
        )
        extra?.invoke()
    }
}

@Composable
internal fun CertificateTextArea(
    state: RichTextState,
    family: FontFamily,
    active: Boolean,
    placeholder: String?,
    history: RichStatesHistory,
    labelOf: (String) -> String = CertificateDocHtml::keyLabel,
    onFocused: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val borderColor = when {
        focused -> colors.primary
        active -> colors.primary.copy(alpha = 0.5f)
        else -> colors.outlineVariant
    }
    RichPasteScope(
        onPaste = { clip ->
            val blocks = clip.toBlocks(rtfToBlocks())
            if (blocks.isEmpty()) {
                false
            } else {
                history.checkpoint()
                CertificatePaste.paste(state, blocks, labelOf)
                history.checkpoint()
                true
            }
        },
        onCopy = { RichSplice.selectionBlocks(state) },
    ) {
    BasicRichTextEditor(
        state = state,
        modifier = Modifier
            .richShortcuts({ state }, history::undo, history::redo, history::checkpoint)
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .background(colors.surface, RoundedCornerShape(8.dp))
            .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
            .onFocusChanged { if (it.isFocused) onFocused() },
        textStyle = TextStyle(
            fontFamily = family,
            fontSize = CertificateTextActions.sizeSp(CertSize.NORMAL),
            color = colors.onSurface,
        ),
        interactionSource = interaction,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { inner ->
            // Full width, so centered and right-aligned paragraphs show where they will be.
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), propagateMinConstraints = true) {
                if (placeholder != null && state.annotatedString.text.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                inner()
            }
        },
    )
    }
}
