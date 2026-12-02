package com.eventmanager.app.ui.components.guestlistpdf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.guestlist.GuestListExternalPerson
import com.eventmanager.app.data.guestlist.GuestListExternalType
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.add
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.guest_list_pdf_add_person
import com.eventmanager.app.resources.guest_list_pdf_custom_type
import com.eventmanager.app.resources.guest_list_pdf_name
import com.eventmanager.app.resources.guest_list_pdf_plus_ones
import com.eventmanager.app.resources.guest_list_pdf_remark
import com.eventmanager.app.resources.guest_list_pdf_type_custom
import com.eventmanager.app.resources.guest_list_pdf_type_guest
import com.eventmanager.app.resources.guest_list_pdf_type_volunteer
import org.jetbrains.compose.resources.stringResource
import java.util.UUID

private const val MAX_PLUS_ONES_DIGITS = 3

/** Adds a person who is not in NoctuList: name, +1, type (guest, volunteer or typed), remark. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GuestListPdfAddPersonDialog(
    customTypeSuggestions: List<String>,
    onDismiss: () -> Unit,
    onAdd: (GuestListExternalPerson) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var plusOnes by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(GuestListExternalType.GUEST) }
    var customType by remember { mutableStateOf("") }
    var remark by remember { mutableStateOf("") }

    val canAdd = name.isNotBlank() && (type != GuestListExternalType.CUSTOM || customType.isNotBlank())
    val suggestions = customTypeSuggestions.filter {
        it.contains(customType.trim(), ignoreCase = true) && !it.equals(customType.trim(), ignoreCase = true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.guest_list_pdf_add_person)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.guest_list_pdf_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = plusOnes,
                    onValueChange = { value ->
                        plusOnes = value.filter { it.isDigit() }.take(MAX_PLUS_ONES_DIGITS)
                    },
                    label = { Text(stringResource(Res.string.guest_list_pdf_plus_ones)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                val types = listOf(
                    GuestListExternalType.GUEST to stringResource(Res.string.guest_list_pdf_type_guest),
                    GuestListExternalType.VOLUNTEER to stringResource(Res.string.guest_list_pdf_type_volunteer),
                    GuestListExternalType.CUSTOM to stringResource(Res.string.guest_list_pdf_type_custom),
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    types.forEachIndexed { index, (value, label) ->
                        SegmentedButton(
                            selected = type == value,
                            onClick = { type = value },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = types.size),
                        ) { Text(label, maxLines = 1) }
                    }
                }
                if (type == GuestListExternalType.CUSTOM) {
                    OutlinedTextField(
                        value = customType,
                        onValueChange = { customType = it },
                        label = { Text(stringResource(Res.string.guest_list_pdf_custom_type)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (suggestions.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            suggestions.forEach { suggestion ->
                                SuggestionChip(
                                    onClick = { customType = suggestion },
                                    label = { Text(suggestion) },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = remark,
                    onValueChange = { remark = it },
                    label = { Text(stringResource(Res.string.guest_list_pdf_remark)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canAdd,
                onClick = {
                    onAdd(
                        GuestListExternalPerson(
                            id = UUID.randomUUID().toString(),
                            name = name.trim(),
                            plusOnes = plusOnes.toIntOrNull() ?: 0,
                            type = type,
                            customType = if (type == GuestListExternalType.CUSTOM) customType.trim() else "",
                            remark = remark.trim(),
                            included = true,
                        ),
                    )
                },
            ) { Text(stringResource(Res.string.add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}
