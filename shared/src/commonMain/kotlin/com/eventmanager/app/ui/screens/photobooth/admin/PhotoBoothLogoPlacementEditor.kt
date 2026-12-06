package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.LogoPlacement
import com.eventmanager.app.photobooth.LogoPosition
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_appearance_logo_bottom_center
import com.eventmanager.app.resources.photobooth_appearance_logo_bottom_left
import com.eventmanager.app.resources.photobooth_appearance_logo_bottom_right
import com.eventmanager.app.resources.photobooth_appearance_logo_format
import com.eventmanager.app.resources.photobooth_appearance_logo_size
import com.eventmanager.app.resources.photobooth_appearance_logo_top_center
import com.eventmanager.app.resources.photobooth_appearance_logo_top_left
import com.eventmanager.app.resources.photobooth_appearance_logo_top_right
import com.eventmanager.app.ui.components.settings.SettingsKitDefaults
import java.text.NumberFormat
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The logo's place and size on the format the preview shows, named [formatName]: six places on a small print, and a
 * size slider. Each format keeps its own.
 */
@Composable
internal fun PhotoBoothLogoPlacementEditor(
    formatName: String,
    placement: LogoPlacement,
    enabled: Boolean,
    onChange: (LogoPlacement) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(
            end = SettingsKitDefaults.RowHorizontalPadding,
            bottom = 14.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(Res.string.photobooth_appearance_logo_format, formatName),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            PositionPicker(placement.position, enabled) { onChange(placement.copy(position = it)) }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.photobooth_appearance_logo_size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        NumberFormat.getPercentInstance(appLocale()).format(placement.sizePercent / 100.0),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
                Slider(
                    value = placement.sizePercent.toFloat(),
                    onValueChange = { onChange(placement.copy(sizePercent = LogoPlacement.cleanSize(it.roundToInt()))) },
                    valueRange = LogoPlacement.SIZE_MIN.toFloat()..LogoPlacement.SIZE_MAX.toFloat(),
                    steps = (LogoPlacement.SIZE_MAX - LogoPlacement.SIZE_MIN) / LogoPlacement.SIZE_STEP - 1,
                    enabled = enabled,
                )
            }
        }
    }
}

/** A small print with six places to tap; the chosen one is filled. */
@Composable
private fun PositionPicker(selected: LogoPosition, enabled: Boolean, onSelect: (LogoPosition) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(width = 148.dp, height = 104.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerHighest)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(14.dp))
            .selectableGroup(),
    ) {
        LogoPosition.entries.forEach { position ->
            val on = position == selected
            val label = stringResource(position.labelRes())
            Box(
                Modifier
                    .align(position.alignment())
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(selected = on, enabled = enabled, role = Role.RadioButton) { onSelect(position) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                val dot = Modifier.size(if (on) 22.dp else 12.dp)
                Box(
                    if (on) dot.background(colors.primary.copy(alpha = if (enabled) 1f else 0.5f), RoundedCornerShape(6.dp))
                    else dot.background(colors.onSurfaceVariant.copy(alpha = 0.35f), CircleShape),
                )
            }
        }
    }
}

private fun LogoPosition.alignment(): Alignment = when (this) {
    LogoPosition.TOP_LEFT -> Alignment.TopStart
    LogoPosition.TOP_CENTER -> Alignment.TopCenter
    LogoPosition.TOP_RIGHT -> Alignment.TopEnd
    LogoPosition.BOTTOM_LEFT -> Alignment.BottomStart
    LogoPosition.BOTTOM_CENTER -> Alignment.BottomCenter
    LogoPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
}

private fun LogoPosition.labelRes(): StringResource = when (this) {
    LogoPosition.TOP_LEFT -> Res.string.photobooth_appearance_logo_top_left
    LogoPosition.TOP_CENTER -> Res.string.photobooth_appearance_logo_top_center
    LogoPosition.TOP_RIGHT -> Res.string.photobooth_appearance_logo_top_right
    LogoPosition.BOTTOM_LEFT -> Res.string.photobooth_appearance_logo_bottom_left
    LogoPosition.BOTTOM_CENTER -> Res.string.photobooth_appearance_logo_bottom_center
    LogoPosition.BOTTOM_RIGHT -> Res.string.photobooth_appearance_logo_bottom_right
}
