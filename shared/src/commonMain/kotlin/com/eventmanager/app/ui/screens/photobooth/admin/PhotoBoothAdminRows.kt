package com.eventmanager.app.ui.screens.photobooth.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.AutoDeleteUnit
import com.eventmanager.app.photobooth.CaptureSequence
import com.eventmanager.app.photobooth.PhotoBoothAutoDelete
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_admin_age
import com.eventmanager.app.resources.photobooth_admin_auto_delete
import com.eventmanager.app.resources.photobooth_admin_auto_delete_age
import com.eventmanager.app.resources.photobooth_admin_auto_delete_off_hint
import com.eventmanager.app.resources.photobooth_admin_auto_delete_on_hint
import com.eventmanager.app.resources.photobooth_admin_auto_delete_unavailable
import com.eventmanager.app.resources.photobooth_admin_days
import com.eventmanager.app.resources.photobooth_admin_hours
import com.eventmanager.app.resources.photobooth_admin_link_hours
import com.eventmanager.app.resources.photobooth_admin_link_hours_hint
import com.eventmanager.app.resources.photobooth_admin_timer
import com.eventmanager.app.resources.photobooth_admin_timer_hint
import com.eventmanager.app.resources.photobooth_admin_unit_days_one
import com.eventmanager.app.resources.photobooth_admin_unit_days_other
import com.eventmanager.app.resources.photobooth_admin_unit_months_one
import com.eventmanager.app.resources.photobooth_admin_unit_months_other
import com.eventmanager.app.resources.photobooth_admin_unit_years_one
import com.eventmanager.app.resources.photobooth_admin_unit_years_other
import com.eventmanager.app.resources.photobooth_timer_seconds
import com.eventmanager.app.ui.components.settings.SettingsRow
import com.eventmanager.app.ui.components.settings.SettingsSwitchRow
import org.jetbrains.compose.resources.stringResource

/** The booth's default timer, among its own choices. */
@Composable
internal fun TimerRow(seconds: Int, enabled: Boolean, onPick: (Int) -> Unit) {
    ChoiceRow(
        title = stringResource(Res.string.photobooth_admin_timer),
        subtitle = stringResource(Res.string.photobooth_admin_timer_hint),
        options = CaptureSequence.TIMER_CHOICES,
        selected = seconds,
        enabled = enabled,
        label = { stringResource(Res.string.photobooth_timer_seconds, it) },
        onPick = onPick,
    )
}

/** How long a share link lets a group get its photos. */
@Composable
internal fun LinkHoursRow(hours: Int, enabled: Boolean, onPick: (Int) -> Unit) {
    ChoiceRow(
        title = stringResource(Res.string.photobooth_admin_link_hours),
        subtitle = stringResource(Res.string.photobooth_admin_link_hours_hint),
        options = PhotoBoothConfig.LINK_HOUR_CHOICES,
        selected = hours,
        enabled = enabled,
        label = { linkHoursLabel(it) },
        onPick = onPick,
    )
}

/** Up to a day in hours, beyond in days. */
@Composable
private fun linkHoursLabel(hours: Int): String =
    if (hours <= 24) {
        stringResource(Res.string.photobooth_admin_hours, hours)
    } else {
        stringResource(Res.string.photobooth_admin_days, hours / 24)
    }

/**
 * The automatic deletion: a switch, then the age past which the server deletes the kept photos. Turning it on goes
 * through [onTurnOn] (a confirmation); turning it off and changing the age go straight to [onChange]. Without
 * [available] (a server published before the PhotoBooth's hourly task) nothing here can be changed.
 */
@Composable
internal fun AutoDeleteRows(
    value: PhotoBoothAutoDelete?,
    available: Boolean,
    canEdit: Boolean,
    onTurnOn: () -> Unit,
    onChange: (PhotoBoothAutoDelete?) -> Unit,
) {
    val enabled = canEdit && available
    // Read when a typed amount is saved: after the switch went off it is null and the amount is dropped.
    val latest by rememberUpdatedState(value)
    val latestEnabled by rememberUpdatedState(enabled)
    val saveAmount: (Int) -> Unit = { amount ->
        val now = latest
        if (latestEnabled && now != null && now.amount != amount) onChange(now.copy(amount = amount))
    }
    SettingsSwitchRow(
        title = stringResource(Res.string.photobooth_admin_auto_delete),
        subtitle = when {
            !available -> stringResource(Res.string.photobooth_admin_auto_delete_unavailable)
            value != null -> stringResource(Res.string.photobooth_admin_auto_delete_on_hint, autoDeleteAge(value))
            else -> stringResource(Res.string.photobooth_admin_auto_delete_off_hint)
        },
        checked = value != null,
        enabled = enabled,
        onCheckedChange = { on -> if (on) onTurnOn() else onChange(null) },
        expanded = {
            if (value != null) AgeRow(value, enabled, saveAmount, onChange)
        },
    )
}

/** "30 jours", "1 an": the age as the sentences write it. */
@Composable
internal fun autoDeleteAge(value: PhotoBoothAutoDelete): String =
    stringResource(Res.string.photobooth_admin_age, value.amount, unitName(value.unit, value.amount))

@Composable
private fun unitName(unit: AutoDeleteUnit, amount: Int): String {
    val one = amount == 1
    return stringResource(
        when (unit) {
            AutoDeleteUnit.DAYS -> if (one) Res.string.photobooth_admin_unit_days_one else Res.string.photobooth_admin_unit_days_other
            AutoDeleteUnit.MONTHS -> if (one) Res.string.photobooth_admin_unit_months_one else Res.string.photobooth_admin_unit_months_other
            AutoDeleteUnit.YEARS -> if (one) Res.string.photobooth_admin_unit_years_one else Res.string.photobooth_admin_unit_years_other
        },
    )
}

/**
 * The amount (1 to 999) and the unit. A typed amount is saved when it is done (keyboard action, focus leaving,
 * page closing), never digit by digit: "100" must not pass through "1 jour" on its way, since the server deletes.
 */
@Composable
private fun AgeRow(
    value: PhotoBoothAutoDelete,
    enabled: Boolean,
    saveAmount: (Int) -> Unit,
    onChange: (PhotoBoothAutoDelete?) -> Unit,
) {
    var text by remember(value.amount) { mutableStateOf(value.amount.toString()) }
    val typed = text.toIntOrNull()?.takeIf { it in 1..PhotoBoothAutoDelete.MAX_AMOUNT }
    val currentTyped by rememberUpdatedState(typed)
    val currentSave by rememberUpdatedState(saveAmount)
    val commit = { currentTyped?.let { currentSave(it) } }
    DisposableEffect(Unit) { onDispose { commit() } }
    var unitMenu by remember { mutableStateOf(false) }
    SettingsRow(
        title = stringResource(Res.string.photobooth_admin_auto_delete_age),
        enabled = enabled,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> text = input.filter { it in '0'..'9' }.take(3) },
                    enabled = enabled,
                    singleLine = true,
                    isError = typed == null,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commit() }),
                    modifier = Modifier
                        .width(76.dp)
                        .onFocusChanged {
                            if (it.isFocused) return@onFocusChanged
                            // Left empty or out of range: the saved age comes back.
                            if (typed == null) text = value.amount.toString() else commit()
                        },
                )
                TextButton(onClick = { unitMenu = true }, enabled = enabled) {
                    Text(unitName(value.unit, typed ?: value.amount))
                }
                DropdownMenu(expanded = unitMenu, onDismissRequest = { unitMenu = false }) {
                    AutoDeleteUnit.entries.forEach { unit ->
                        DropdownMenuItem(
                            text = { Text(unitName(unit, typed ?: value.amount)) },
                            onClick = {
                                unitMenu = false
                                onChange(PhotoBoothAutoDelete(typed ?: value.amount, unit))
                            },
                        )
                    }
                }
            }
        },
    )
}

/** A row whose value is picked from a short list, like the backup frequency. */
@Composable
private fun <T> ChoiceRow(
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    enabled: Boolean,
    label: @Composable (T) -> String,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    SettingsRow(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        trailing = {
            TextButton(onClick = { open = true }, enabled = enabled) { Text(label(selected)) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(label(option)) },
                        onClick = {
                            open = false
                            if (option != selected) onPick(option)
                        },
                    )
                }
            }
        },
    )
}
