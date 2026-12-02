package com.eventmanager.app.ui.components.guestlistpdf

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.guest_list_pdf_colour_accent
import com.eventmanager.app.resources.guest_list_pdf_colour_background
import com.eventmanager.app.resources.guest_list_pdf_colour_invalid
import com.eventmanager.app.resources.guest_list_pdf_colour_lines
import com.eventmanager.app.resources.guest_list_pdf_colour_text
import com.eventmanager.app.resources.guest_list_pdf_colour_title
import com.eventmanager.app.resources.guest_list_pdf_colour_topo
import com.eventmanager.app.resources.guest_list_pdf_dark_help
import com.eventmanager.app.resources.guest_list_pdf_theme_dark
import com.eventmanager.app.resources.guest_list_pdf_theme_default_name
import com.eventmanager.app.resources.guest_list_pdf_theme_delete
import com.eventmanager.app.resources.guest_list_pdf_theme_light
import com.eventmanager.app.resources.guest_list_pdf_theme_name
import com.eventmanager.app.resources.guest_list_pdf_theme_new
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfTheme
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfThemes
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Suggested colours: the light and dark theme colours, a warm paper white and a deep blue. */
private val SUGGESTED_COLOURS = listOf(
    "#FFFFFF", "#F4F1EA", "#DCE7F3", "#BECBD8",
    "#334353", "#151B23", "#0A1018", "#E84A2A",
    "#FFB59F", "#4F7FA8", "#A8D2F3", "#1E658F",
)

private class ColourField(
    val label: StringResource,
    val get: (GuestListPdfTheme) -> String,
    val set: (GuestListPdfTheme, String) -> GuestListPdfTheme,
)

private val COLOUR_FIELDS = listOf(
    ColourField(Res.string.guest_list_pdf_colour_background, { it.background }, { t, v -> t.copy(background = v) }),
    ColourField(Res.string.guest_list_pdf_colour_title, { it.title }, { t, v -> t.copy(title = v) }),
    ColourField(Res.string.guest_list_pdf_colour_text, { it.text }, { t, v -> t.copy(text = v) }),
    ColourField(Res.string.guest_list_pdf_colour_accent, { it.accent }, { t, v -> t.copy(accent = v) }),
    ColourField(Res.string.guest_list_pdf_colour_lines, { it.lines }, { t, v -> t.copy(lines = v) }),
    ColourField(Res.string.guest_list_pdf_colour_topo, { it.topo }, { t, v -> t.copy(topo = v) }),
)

/**
 * Theme chips (Light, Dark, then the custom themes) and "New theme". A selected custom theme
 * shows its name and six colours, each typed as a hex code or picked from the suggestions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuestListPdfThemeSection(
    selected: GuestListPdfTheme,
    customThemes: List<GuestListPdfTheme>,
    onSelect: (themeId: String) -> Unit,
    /** Copies the selected theme under the given name and selects the copy. */
    onNewTheme: (name: String) -> Unit,
    onThemeChange: (GuestListPdfTheme) -> Unit,
    onDeleteTheme: (themeId: String) -> Unit,
) {
    val defaultName = stringResource(Res.string.guest_list_pdf_theme_default_name)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeChip(stringResource(Res.string.guest_list_pdf_theme_light), selected.id == GuestListPdfThemes.LIGHT_ID) {
                onSelect(GuestListPdfThemes.LIGHT_ID)
            }
            ThemeChip(stringResource(Res.string.guest_list_pdf_theme_dark), selected.id == GuestListPdfThemes.DARK_ID) {
                onSelect(GuestListPdfThemes.DARK_ID)
            }
            customThemes.forEach { theme ->
                ThemeChip(theme.name, selected.id == theme.id) { onSelect(theme.id) }
            }
        }
        if (customThemes.size < GuestListPdfThemes.MAX_CUSTOM_THEMES) {
            OutlinedButton(onClick = { onNewTheme(defaultName) }) {
                Text(stringResource(Res.string.guest_list_pdf_theme_new))
            }
        }
        val background = GuestListPdfThemes.parseHex(selected.background)
        if (background != null && GuestListPdfThemes.isDark(background)) {
            Text(
                stringResource(Res.string.guest_list_pdf_dark_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!GuestListPdfThemes.isBuiltIn(selected.id)) {
            ThemeEditor(selected, onThemeChange, onDeleteTheme)
        }
    }
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label, maxLines = 1) })
}

@Composable
private fun ThemeEditor(
    theme: GuestListPdfTheme,
    onThemeChange: (GuestListPdfTheme) -> Unit,
    onDeleteTheme: (themeId: String) -> Unit,
) {
    var name by remember(theme.id) { mutableStateOf(theme.name) }
    OutlinedTextField(
        value = name,
        onValueChange = { typed ->
            name = typed.take(GuestListPdfThemes.MAX_NAME_LENGTH)
            val clean = GuestListPdfThemes.cleanName(typed)
            // An empty name is not saved: the last one stays.
            if (clean.isNotEmpty() && clean != theme.name) onThemeChange(theme.copy(name = clean))
        },
        label = { Text(stringResource(Res.string.guest_list_pdf_theme_name)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    COLOUR_FIELDS.forEach { field ->
        ColourRow(
            themeId = theme.id,
            label = stringResource(field.label),
            value = field.get(theme),
            onChange = { hex -> onThemeChange(field.set(theme, hex)) },
        )
    }
    TextButton(onClick = { onDeleteTheme(theme.id) }) {
        Text(stringResource(Res.string.guest_list_pdf_theme_delete), color = MaterialTheme.colorScheme.error)
    }
}

/** Label, swatch and hex field on one line, then the suggested colours. An invalid code is not saved. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColourRow(themeId: String, label: String, value: String, onChange: (hex: String) -> Unit) {
    var text by remember(themeId) { mutableStateOf(value) }
    // A colour changed from outside the field (a suggestion tapped) replaces what is typed.
    LaunchedEffect(value) {
        if (GuestListPdfThemes.parseHex(text) != GuestListPdfThemes.parseHex(value)) text = value
    }
    val parsed = GuestListPdfThemes.parseHex(text)
    val shown = parsed ?: GuestListPdfThemes.parseHex(value)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(110.dp))
            Swatch(shown, size = 32)
            OutlinedTextField(
                value = text,
                onValueChange = { typed ->
                    text = typed
                    val colour = GuestListPdfThemes.parseHex(typed)
                    if (colour != null) onChange(GuestListPdfThemes.toHex(colour))
                },
                isError = parsed == null,
                supportingText = if (parsed == null) {
                    { Text(stringResource(Res.string.guest_list_pdf_colour_invalid)) }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.weight(1f).semantics { contentDescription = label },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SUGGESTED_COLOURS.forEach { hex ->
                val colour = GuestListPdfThemes.parseHex(hex)
                Swatch(
                    colour,
                    size = 28,
                    circle = true,
                    selected = colour == shown,
                    modifier = Modifier.clickable {
                        text = hex
                        onChange(hex)
                    }.semantics { contentDescription = hex },
                )
            }
        }
    }
}

@Composable
private fun Swatch(
    argb: Int?,
    size: Int,
    modifier: Modifier = Modifier,
    circle: Boolean = false,
    selected: Boolean = false,
) {
    val shape = if (circle) CircleShape else RoundedCornerShape(6.dp)
    val outline = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        modifier
            .size(size.dp)
            .border(if (selected) 3.dp else 1.dp, outline, shape)
            .background(argb?.let { Color(it) } ?: Color.Transparent, shape),
    )
}
