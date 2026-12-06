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
 * The rules of the automatic deletion's controls, without Compose. The switch can always turn a stored value off,
 * whatever this device knows of the server: deletions that run must stay stoppable. Turning it on and changing the
 * age need a server that can delete ([available]).
 */
internal object AutoDeleteInput {
    /** What turning the automatic deletion on proposes; the admin can change it once it is on. */
    val PROPOSED = PhotoBoothAutoDelete(30, AutoDeleteUnit.DAYS)

    sealed interface Action {
        /** Write this value (null: off). */
        data class Save(val value: PhotoBoothAutoDelete?) : Action
        /** Ask first, proposing [proposed]. */
        data class Confirm(val proposed: PhotoBoothAutoDelete) : Action
        /** Put the stored amount back in the field. */
        data object Restore : Action
        data object None : Action
    }

    /**
     * Whether [text] may stand in the field: empty or up to three digits. Anything else ("1000", "1 000", "-5",
     * "1.5", letters) is refused whole, so it can never turn into a plausible wrong number.
     */
    fun accepts(text: String): Boolean = text.length <= 3 && text.all { it in '0'..'9' }

    /** The amount the field stands for, or null when it is empty or out of 1..999. */
    fun amountOf(text: String): Int? =
        text.takeIf(::accepts)?.toIntOrNull()?.takeIf { it in 1..PhotoBoothAutoDelete.MAX_AMOUNT }

    fun switchEnabled(stored: PhotoBoothAutoDelete?, available: Boolean, canEdit: Boolean): Boolean =
        canEdit && (stored != null || available)

    fun ageEnabled(available: Boolean, canEdit: Boolean): Boolean = canEdit && available

    /** Off is saved at once, whatever the field holds; on goes through the confirmation. */
    fun onSwitch(on: Boolean): Action = if (on) Action.Confirm(PROPOSED) else Action.Save(null)

    /** The field is done (Done key, focus leaving): save a new valid amount, put back an invalid one. */
    fun onCommit(stored: PhotoBoothAutoDelete?, text: String, editable: Boolean): Action {
        if (stored == null || !editable) return Action.None
        val amount = amountOf(text) ?: return Action.Restore
        return if (amount == stored.amount) Action.None else Action.Save(stored.copy(amount = amount))
    }
}

/**
 * The automatic deletion: a switch, then the age past which the server deletes the kept photos. Turning it on goes
 * through [onTurnOn] (a confirmation); turning it off and changing the age go straight to [onChange]. See
 * [AutoDeleteInput] for what stays usable when the server cannot delete.
 */
@Composable
internal fun AutoDeleteRows(
    value: PhotoBoothAutoDelete?,
    available: Boolean,
    canEdit: Boolean,
    onTurnOn: () -> Unit,
    onChange: (PhotoBoothAutoDelete?) -> Unit,
) {
    val ageEnabled = AutoDeleteInput.ageEnabled(available, canEdit)
    // Read when a typed amount is saved: after the switch went off it is null and the amount is dropped.
    val latest by rememberUpdatedState(value)
    val latestEditable by rememberUpdatedState(ageEnabled)
    val commit: (String) -> AutoDeleteInput.Action = { text ->
        AutoDeleteInput.onCommit(latest, text, latestEditable).also { if (it is AutoDeleteInput.Action.Save) onChange(it.value) }
    }
    SettingsSwitchRow(
        title = stringResource(Res.string.photobooth_admin_auto_delete),
        subtitle = when {
            // While it is on, the screen always says what is being deleted.
            value != null -> stringResource(Res.string.photobooth_admin_auto_delete_on_hint, autoDeleteAge(value))
            !available -> stringResource(Res.string.photobooth_admin_auto_delete_unavailable)
            else -> stringResource(Res.string.photobooth_admin_auto_delete_off_hint)
        },
        checked = value != null,
        enabled = AutoDeleteInput.switchEnabled(value, available, canEdit),
        onCheckedChange = { on ->
            when (val action = AutoDeleteInput.onSwitch(on)) {
                is AutoDeleteInput.Action.Confirm -> onTurnOn()
                is AutoDeleteInput.Action.Save -> onChange(action.value)
                else -> Unit
            }
        },
        expanded = {
            if (value != null) AgeRow(value, ageEnabled, commit, onChange)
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
 * The amount (1 to 999) and the unit. A typed amount is saved by the Done key or the field losing focus, never digit
 * by digit ("100" must not pass through "1 jour", since the server deletes) and never on leaving the page: a
 * half-typed amount is dropped.
 */
@Composable
private fun AgeRow(
    value: PhotoBoothAutoDelete,
    enabled: Boolean,
    commit: (String) -> AutoDeleteInput.Action,
    onChange: (PhotoBoothAutoDelete?) -> Unit,
) {
    var text by remember(value.amount) { mutableStateOf(value.amount.toString()) }
    val typed = AutoDeleteInput.amountOf(text)
    val done = { if (commit(text) == AutoDeleteInput.Action.Restore) text = value.amount.toString() }
    var unitMenu by remember { mutableStateOf(false) }
    SettingsRow(
        title = stringResource(Res.string.photobooth_admin_auto_delete_age),
        enabled = enabled,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> if (AutoDeleteInput.accepts(input)) text = input },
                    enabled = enabled,
                    singleLine = true,
                    isError = typed == null,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { done() }),
                    modifier = Modifier
                        .width(76.dp)
                        // Left empty or out of range: the saved age comes back.
                        .onFocusChanged { if (!it.isFocused) done() },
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
