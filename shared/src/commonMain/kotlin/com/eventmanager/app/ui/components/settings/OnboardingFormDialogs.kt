package com.eventmanager.app.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.eventmanager.app.onboarding.ImportResult
import com.eventmanager.app.onboarding.LinkOutcome
import com.eventmanager.app.onboarding.LinkProblem
import com.eventmanager.app.onboarding.OnboardingSourceKind
import com.eventmanager.app.onboarding.linkProblem
import com.eventmanager.app.resources.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Links a Google Form or a Google Sheet by its address: a help line, one field with an example under it, what happens
 * next, and « Relier », which shows progress while the source is read, consent is asked if Google needs it, and the
 * responses are imported. The error is shown under the field; an address of the other kind offers to switch.
 * Cancel during a link stops it while nothing is written. From the first write on, Cancel is off and the link and
 * its import run to their end, so the result is always shown.
 */
@Composable
internal fun LinkSourceDialog(
    kind: OnboardingSourceKind,
    initialAddress: String,
    link: suspend (address: String, onWriting: () -> Unit) -> LinkOutcome,
    onLinked: (LinkOutcome.Done) -> Unit,
    onSwitch: (OnboardingSourceKind, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheets = kind == OnboardingSourceKind.GOOGLE_SHEETS
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf(initialAddress) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var writing by remember { mutableStateOf(false) }
    // Set before the launch and cleared in its own finally: a link that returns without suspending can never leave
    // the dialog busy (a job reference could be assigned after its coroutine already ended).
    var busy by remember { mutableStateOf(false) }
    val submit = {
        if (!busy && address.isNotBlank()) {
            error = null
            busy = true
            job = scope.launch {
                try {
                    when (val outcome = link(address.trim()) { writing = true }) {
                        is LinkOutcome.Done -> onLinked(outcome)
                        is LinkOutcome.Failed -> error = outcome.code
                    }
                } finally {
                    busy = false
                    writing = false
                }
            }
        }
    }
    val problem = error?.let { linkProblem(it, kind) }
    SettingsAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(stringResource(if (sheets) Res.string.onboarding_form_link_sheets_title else Res.string.onboarding_form_link_forms_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(if (sheets) Res.string.onboarding_form_sheets_help else Res.string.onboarding_form_forms_help),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SettingsTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        error = null
                    },
                    label = {
                        Text(stringResource(if (sheets) Res.string.onboarding_form_sheet_address else Res.string.onboarding_form_address))
                    },
                    singleLine = true,
                    enabled = !busy,
                    isError = error != null,
                    supportingText = {
                        Text(
                            if (error != null) {
                                linkProblemText(error.orEmpty(), kind)
                            } else {
                                stringResource(if (sheets) Res.string.onboarding_form_example_sheets else Res.string.onboarding_form_example_forms)
                            },
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                when (problem) {
                    LinkProblem.IS_SHEET -> TextButton(onClick = { onSwitch(OnboardingSourceKind.GOOGLE_SHEETS, address) }) {
                        Text(stringResource(Res.string.onboarding_form_use_sheets))
                    }
                    LinkProblem.IS_FORM -> TextButton(onClick = { onSwitch(OnboardingSourceKind.GOOGLE_FORMS, address) }) {
                        Text(stringResource(Res.string.onboarding_form_use_forms))
                    }
                    else -> Unit
                }
                if (busy) {
                    // What is happening, and that a Google window may open for consent.
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(Res.string.onboarding_form_reading),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!writing) {
                            Text(
                                stringResource(Res.string.onboarding_form_consent_may_open),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (error == null) {
                    // With an error the promise would sit under it and read as a contradiction.
                    Text(
                        stringResource(Res.string.onboarding_form_link_next),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            SettingsButton(onClick = { submit() }, enabled = !busy && address.isNotBlank()) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(Res.string.onboarding_form_link))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    job?.cancel()
                    onDismiss()
                },
                enabled = !(busy && writing),
            ) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/** The sentence of a failed link or CSV import. [kind]: the source being linked, CSV for a file. */
@Composable
internal fun linkProblemText(code: String, kind: OnboardingSourceKind): String = when (linkProblem(code, kind)) {
    LinkProblem.ADDRESS -> stringResource(Res.string.onboarding_form_error_address)
    LinkProblem.PUBLISHED -> stringResource(Res.string.onboarding_form_error_published)
    LinkProblem.IS_SHEET -> stringResource(Res.string.onboarding_form_error_is_sheet)
    LinkProblem.IS_FORM -> stringResource(Res.string.onboarding_form_error_is_form)
    LinkProblem.CONSENT_REFUSED -> stringResource(Res.string.onboarding_form_error_consent)
    LinkProblem.NOT_SAVED -> stringResource(Res.string.onboarding_form_error_saved)
    LinkProblem.CSV_NOT_SAVED -> stringResource(Res.string.onboarding_form_csv_error_saved)
    LinkProblem.NOT_ADMIN -> stringResource(Res.string.onboarding_form_error_not_admin)
    LinkProblem.FIELDS_UNSURE -> stringResource(Res.string.onboarding_form_error_fields_unsure)
    LinkProblem.NO_TAB -> stringResource(Res.string.onboarding_form_error_no_tab)
    LinkProblem.NOT_FOUND -> stringResource(Res.string.onboarding_form_error_not_found)
    LinkProblem.NO_ACCESS -> stringResource(Res.string.onboarding_form_error_no_access)
    LinkProblem.API_DISABLED -> stringResource(Res.string.onboarding_check_error_api)
    LinkProblem.FORM_TOO_BIG -> stringResource(Res.string.onboarding_check_error_too_big)
    LinkProblem.SHEET_TOO_BIG -> stringResource(Res.string.onboarding_check_error_sheet_too_big)
    LinkProblem.SHEET_SHAPE -> stringResource(Res.string.onboarding_check_error_sheet_shape)
    LinkProblem.RETRY -> stringResource(Res.string.onboarding_form_error_retry)
    LinkProblem.CSV_TOO_BIG -> stringResource(Res.string.onboarding_form_csv_too_big)
    LinkProblem.CSV_UNREADABLE -> stringResource(Res.string.onboarding_form_csv_unreadable)
    LinkProblem.CSV_EMPTY -> stringResource(Res.string.onboarding_form_csv_empty)
    LinkProblem.CSV_HEADER_ONLY -> stringResource(Res.string.onboarding_form_csv_header_only)
    LinkProblem.OTHER -> stringResource(Res.string.onboarding_form_error_other, code)
}

/** « 9 questions » after the kind's name: the summary line under a linked form's title. */
@Composable
internal fun formSummaryText(kindName: String, questions: Int): String =
    if (questions == 1) {
        stringResource(Res.string.onboarding_form_summary_one, kindName)
    } else {
        stringResource(Res.string.onboarding_form_summary_many, kindName, questions)
    }

/** People added and already there, plus a line when some cards could not be written here. */
@Composable
private fun ImportLines(result: ImportResult) {
    Text(stringResource(Res.string.onboarding_form_csv_done, result.created, result.skipped))
    if (result.failed > 0) {
        Text(stringResource(Res.string.onboarding_check_error_write), color = MaterialTheme.colorScheme.error)
    }
}

/** What a link found and did: the form's title and questions, then who was added. */
@Composable
internal fun LinkedDialog(done: LinkOutcome.Done, kindName: String, onDismiss: () -> Unit) {
    ResultDialog(title = stringResource(Res.string.onboarding_form_linked), onDismiss = onDismiss) {
        // Without a title the kind's name is already in the line below.
        if (done.title.isNotBlank()) Text(done.title, fontWeight = FontWeight.SemiBold)
        Text(formSummaryText(kindName, done.questions), color = MaterialTheme.colorScheme.onSurfaceVariant)
        ImportLines(done.result)
    }
}

/** The result of a CSV import, or why the file could not be used. */
@Composable
internal fun CsvResultDialog(outcome: LinkOutcome, onDismiss: () -> Unit) {
    ResultDialog(title = stringResource(Res.string.onboarding_form_csv), onDismiss = onDismiss) {
        when (outcome) {
            is LinkOutcome.Done -> {
                ImportLines(outcome.result)
                val dropped = outcome.droppedColumns
                if (dropped > 0) {
                    Text(
                        if (dropped == 1) {
                            stringResource(Res.string.onboarding_form_csv_dropped_one)
                        } else {
                            stringResource(Res.string.onboarding_form_csv_dropped_many, dropped)
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            is LinkOutcome.Failed -> Text(linkProblemText(outcome.code, OnboardingSourceKind.CSV))
        }
    }
}

/** The result of « Réimporter les réponses »; null when the form could not be read again. */
@Composable
internal fun ReimportResultDialog(result: ImportResult?, onDismiss: () -> Unit) {
    ResultDialog(title = stringResource(Res.string.onboarding_form_reimport), onDismiss = onDismiss) {
        if (result == null) {
            Text(stringResource(Res.string.onboarding_form_reimport_failed))
        } else {
            Text(stringResource(Res.string.onboarding_form_reimport_done, result.updated, result.created))
            if (result.failed > 0) {
                Text(stringResource(Res.string.onboarding_check_error_write), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** A one-line message with « OK ». */
@Composable
internal fun FormMessageDialog(text: String, onDismiss: () -> Unit) {
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.ok)) } },
    )
}

/** A question before an action; [destructive] puts the confirm button in the error colour. */
@Composable
internal fun FormConfirmDialog(
    text: String,
    confirmLabel: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                if (destructive) Text(confirmLabel, color = MaterialTheme.colorScheme.error) else Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun ResultDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.ok)) } },
    )
}

/**
 * « Nouvelle adresse »: says that the old address stops and that the form tool must be given the new one, and offers to
 * forget the questions received so far (after a leaked link). [onConfirm] gets that choice.
 */
@Composable
internal fun NewHookLinkDialog(onConfirm: (forgetQuestions: Boolean) -> Unit, onDismiss: () -> Unit) {
    var forget by remember { mutableStateOf(false) }
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_form_hook_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.onboarding_form_hook_new_confirm), style = MaterialTheme.typography.bodyMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = forget, role = Role.Checkbox, onValueChange = { forget = it }),
                    verticalAlignment = Alignment.Top,
                ) {
                    Checkbox(checked = forget, onCheckedChange = null)
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(Res.string.onboarding_form_hook_forget), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(Res.string.onboarding_form_hook_forget_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(forget) }) { Text(stringResource(Res.string.onboarding_form_hook_new)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
