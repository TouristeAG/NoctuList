package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import com.eventmanager.app.onboarding.ONBOARDING_NAME_MAX
import com.eventmanager.app.onboarding.capInput
import com.eventmanager.app.onboarding.cleanName
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.onboarding_column_delete
import com.eventmanager.app.resources.onboarding_column_delete_confirm
import org.jetbrains.compose.resources.stringResource

/**
 * Asks for a name, to add or rename a column, a follow-up box or a field. [onConfirm] receives the
 * cleaned name ([cleanName]) and is never called with a blank one.
 */
@Composable
fun OnboardingColumnNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember {
        mutableStateOf(TextFieldValue(initialName, selection = TextRange(0, initialName.length)))
    }
    val cleaned = cleanName(value.text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val confirm = { if (cleaned.isNotEmpty()) onConfirm(cleaned) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { next ->
                    value = next.cappedTo(ONBOARDING_NAME_MAX)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = confirm, enabled = cleaned.isNotEmpty()) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/** This value with its text cut to [max] characters ([capInput]), the cursor kept inside. */
internal fun TextFieldValue.cappedTo(max: Int): TextFieldValue {
    if (text.length <= max) return this
    val cut = capInput(text, max)
    return TextFieldValue(cut, TextRange(selection.end.coerceAtMost(cut.length)))
}

/** Confirms deleting a column that still holds people, who go to the column [arrivalName]. */
@Composable
fun OnboardingColumnDeleteDialog(
    arrivalName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_column_delete)) },
        text = {
            Text(
                stringResource(Res.string.onboarding_column_delete_confirm, arrivalName),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(Res.string.onboarding_column_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}
