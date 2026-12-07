package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.DateStampStyle
import com.eventmanager.app.photobooth.FilmStock
import com.eventmanager.app.photobooth.ManualLook
import com.eventmanager.app.photobooth.PrintFrame
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_appearance_film
import com.eventmanager.app.resources.photobooth_appearance_frame
import com.eventmanager.app.resources.photobooth_appearance_frame_instant_mini
import com.eventmanager.app.resources.photobooth_appearance_frame_instant_square
import com.eventmanager.app.resources.photobooth_appearance_frame_none
import com.eventmanager.app.resources.photobooth_appearance_frame_thin_white
import com.eventmanager.app.resources.photobooth_appearance_grain
import com.eventmanager.app.resources.photobooth_appearance_stamp
import com.eventmanager.app.resources.photobooth_appearance_stamp_none
import com.eventmanager.app.resources.photobooth_appearance_stamp_orange
import com.eventmanager.app.resources.photobooth_appearance_stamp_yellow
import com.eventmanager.app.resources.photobooth_appearance_vignette
import com.eventmanager.app.resources.photobooth_film_cinestill_800t
import com.eventmanager.app.resources.photobooth_film_faded_instant
import com.eventmanager.app.resources.photobooth_film_gold_200
import com.eventmanager.app.resources.photobooth_film_kodachrome_64
import com.eventmanager.app.resources.photobooth_film_monochrom
import com.eventmanager.app.resources.photobooth_film_none
import com.eventmanager.app.resources.photobooth_film_portra_400
import com.eventmanager.app.resources.photobooth_film_superia_400
import com.eventmanager.app.resources.photobooth_film_tri_x_400
import com.eventmanager.app.resources.photobooth_film_velvia_50
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.text.NumberFormat
import kotlin.math.roundToInt

private fun filmName(film: FilmStock?): StringResource = when (film) {
    null -> Res.string.photobooth_film_none
    FilmStock.PORTRA_400 -> Res.string.photobooth_film_portra_400
    FilmStock.GOLD_200 -> Res.string.photobooth_film_gold_200
    FilmStock.SUPERIA_400 -> Res.string.photobooth_film_superia_400
    FilmStock.KODACHROME_64 -> Res.string.photobooth_film_kodachrome_64
    FilmStock.VELVIA_50 -> Res.string.photobooth_film_velvia_50
    FilmStock.CINESTILL_800T -> Res.string.photobooth_film_cinestill_800t
    FilmStock.TRI_X_400 -> Res.string.photobooth_film_tri_x_400
    FilmStock.MONOCHROM -> Res.string.photobooth_film_monochrom
    FilmStock.FADED_INSTANT -> Res.string.photobooth_film_faded_instant
}

private fun frameName(frame: PrintFrame): StringResource = when (frame) {
    PrintFrame.NONE -> Res.string.photobooth_appearance_frame_none
    PrintFrame.THIN_WHITE -> Res.string.photobooth_appearance_frame_thin_white
    PrintFrame.INSTANT_SQUARE -> Res.string.photobooth_appearance_frame_instant_square
    PrintFrame.INSTANT_MINI -> Res.string.photobooth_appearance_frame_instant_mini
}

private fun stampName(stamp: DateStampStyle): StringResource = when (stamp) {
    DateStampStyle.NONE -> Res.string.photobooth_appearance_stamp_none
    DateStampStyle.ORANGE_SEGMENTS -> Res.string.photobooth_appearance_stamp_orange
    DateStampStyle.YELLOW_DIGITAL -> Res.string.photobooth_appearance_stamp_yellow
}

/** The colours [com.eventmanager.app.photobooth.DateStampRenderer] prints the date in. */
private fun stampColor(stamp: DateStampStyle): Color? = when (stamp) {
    DateStampStyle.NONE -> null
    DateStampStyle.ORANGE_SEGMENTS -> Color(0xFFFF8A1E)
    DateStampStyle.YELLOW_DIGITAL -> Color(0xFFFFE23A)
}

/** The films in the order of the menu: no film first, then the stocks as the look system lists them. */
private val FILM_CHOICES: List<FilmStock?> = listOf<FilmStock?>(null) + FilmStock.entries

/**
 * The manual look: a film, grain and vignetting from 0 to 1, a frame and a date stamp. Every change is handed to
 * [onChange] at once, so the preview follows the sliders. With room, the frames and the stamps are chips; on a
 * phone they are menus, so the editor stays about as tall as a museum card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoBoothManualLookEditor(
    look: ManualLook,
    enabled: Boolean,
    onChange: (ManualLook) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val roomy = maxWidth >= 460.dp
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Field(stringResource(Res.string.photobooth_appearance_film)) {
                ChoiceMenu(FILM_CHOICES, look.film, { stringResource(filmName(it)) }, enabled) { onChange(look.copy(film = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(if (roomy) 24.dp else 16.dp)) {
                AmountSlider(stringResource(Res.string.photobooth_appearance_grain), look.grain, enabled, Modifier.weight(1f)) {
                    onChange(look.copy(grain = it))
                }
                AmountSlider(stringResource(Res.string.photobooth_appearance_vignette), look.vignette, enabled, Modifier.weight(1f)) {
                    onChange(look.copy(vignette = it))
                }
            }
            if (roomy) {
                Field(stringResource(Res.string.photobooth_appearance_frame)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PrintFrame.entries.forEach { frame ->
                            Choice(stringResource(frameName(frame)), look.frame == frame, enabled) { onChange(look.copy(frame = frame)) }
                        }
                    }
                }
                Field(stringResource(Res.string.photobooth_appearance_stamp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DateStampStyle.entries.forEach { stamp ->
                            Choice(stringResource(stampName(stamp)), look.dateStamp == stamp, enabled, dot = stampColor(stamp)) {
                                onChange(look.copy(dateStamp = stamp))
                            }
                        }
                    }
                }
            } else {
                Field(stringResource(Res.string.photobooth_appearance_frame)) {
                    ChoiceMenu(PrintFrame.entries, look.frame, { stringResource(frameName(it)) }, enabled) { onChange(look.copy(frame = it)) }
                }
                Field(stringResource(Res.string.photobooth_appearance_stamp)) {
                    ChoiceMenu(DateStampStyle.entries, look.dateStamp, { stringResource(stampName(it)) }, enabled, dot = ::stampColor) {
                        onChange(look.copy(dateStamp = it))
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        content()
    }
}

/** A field showing the chosen option; a tap opens the list, the chosen one checked. */
@Composable
private fun <T> ChoiceMenu(
    options: List<T>,
    selected: T,
    name: @Composable (T) -> String,
    enabled: Boolean,
    dot: (T) -> Color? = { null },
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        Surface(
            onClick = { open = true },
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.6f),
        ) {
            Row(
                Modifier.heightIn(min = 52.dp).padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dot(selected)?.let { StampDot(it); Spacer(Modifier.width(10.dp)) }
                Text(
                    name(selected),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = colors.onSurfaceVariant)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(name(option)) },
                    leadingIcon = dot(option)?.let { c -> { StampDot(c) } },
                    trailingIcon = if (option == selected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, tint = colors.primary) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun StampDot(color: Color) {
    Box(Modifier.size(10.dp).background(color, CircleShape))
}

@Composable
private fun AmountSlider(label: String, value: Float, enabled: Boolean, modifier: Modifier, onChange: (Float) -> Unit) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                NumberFormat.getPercentInstance(appLocale()).format((value * 100).roundToInt() / 100.0),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(value = value, onValueChange = onChange, valueRange = 0f..1f, enabled = enabled)
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean, dot: Color? = null, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        leadingIcon = when {
            selected -> {
                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            }
            dot != null -> {
                { StampDot(dot) }
            }
            else -> null
        },
    )
}
