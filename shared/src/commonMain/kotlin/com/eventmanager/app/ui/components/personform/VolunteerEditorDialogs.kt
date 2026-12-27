package com.eventmanager.app.ui.components.personform

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.remote.isStoredProfilePhotoRef
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.onboarding.VolunteerDraft
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.add_volunteer
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.date_of_birth
import com.eventmanager.app.resources.date_of_birth_placeholder
import com.eventmanager.app.resources.edit_volunteer
import com.eventmanager.app.resources.email
import com.eventmanager.app.resources.email_placeholder
import com.eventmanager.app.resources.full_name
import com.eventmanager.app.resources.ge_back_to_profile
import com.eventmanager.app.resources.ge_reset_changes
import com.eventmanager.app.resources.last_name_abbreviation
import com.eventmanager.app.resources.last_name_abbreviation_placeholder
import com.eventmanager.app.resources.phone_number
import com.eventmanager.app.resources.portal_add_choice_link
import com.eventmanager.app.resources.portal_create_access_toggle
import com.eventmanager.app.resources.portal_create_access_toggle_desc
import com.eventmanager.app.resources.remove_profile_photo
import com.eventmanager.app.resources.remove_profile_photo_confirm
import com.eventmanager.app.resources.save
import com.eventmanager.app.resources.select_date
import com.eventmanager.app.resources.ve_add_confirm
import com.eventmanager.app.resources.ve_age
import com.eventmanager.app.resources.ve_date_invalid
import com.eventmanager.app.resources.ve_email_invalid
import com.eventmanager.app.resources.ve_gender_optional
import com.eventmanager.app.ui.components.BirthdayDatePicker
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.genderDisplayLabel
import com.eventmanager.app.ui.components.rememberProfilePhotosUploadEnabled
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.utils.ValidationUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import org.jetbrains.compose.resources.stringResource

/*
 * The windows that add and edit a volunteer, on every platform: a centred window on computers and
 * tablets, a sheet on phones (AdminDialog decides). Same look as the guest windows.
 */

/** What the fields hold; the birth date as typed (dd.mm.yyyy). */
internal data class VolunteerValues(
    val first: String = "",
    val last: String = "",
    val email: String = "",
    val phone: String = "",
    val birth: String = "",
    val gender: Gender? = null,
)

/** Age in whole years on [today] for a dd.mm.yyyy birth date; null when the date is not valid. */
internal fun ageOn(birth: String, today: Calendar = Calendar.getInstance()): Int? {
    if (!ValidationUtils.isValidDate(birth)) return null
    val date = runCatching {
        SimpleDateFormat("dd.MM.yyyy", Locale.ROOT).apply { isLenient = false }.parse(birth)
    }.getOrNull() ?: return null
    val born = Calendar.getInstance().apply { time = date }
    val month = today.get(Calendar.MONTH)
    val bornMonth = born.get(Calendar.MONTH)
    val beforeBirthday = month < bornMonth ||
        (month == bornMonth && today.get(Calendar.DAY_OF_MONTH) < born.get(Calendar.DAY_OF_MONTH))
    val age = today.get(Calendar.YEAR) - born.get(Calendar.YEAR) - if (beforeBirthday) 1 else 0
    return age.takeIf { it in 0..120 }
}

/**
 * Every field but the gender is needed. When editing, a field left as it was does not block the
 * save (old profiles may miss a phone number or hold an older date).
 */
internal fun VolunteerValues.canSave(start: VolunteerValues? = null): Boolean {
    fun ok(now: String, then: String?, check: (String) -> Boolean) = check(now.trim()) || (then != null && now == then)
    return ok(first, start?.first) { it.isNotEmpty() } &&
        ok(last, start?.last) { it.isNotEmpty() } &&
        ok(email, start?.email) { ValidationUtils.isValidEmail(it) } &&
        ok(phone, start?.phone) { it.isNotEmpty() } &&
        ok(birth, start?.birth) { ValidationUtils.isValidDate(it) }
}

private fun VolunteerValues.emailWrong(start: VolunteerValues?): Boolean =
    email.isNotBlank() && !ValidationUtils.isValidEmail(email.trim()) && email != start?.email

private fun VolunteerValues.birthWrong(start: VolunteerValues?): Boolean =
    birth.isNotBlank() && !ValidationUtils.isValidDate(birth.trim()) && birth != start?.birth

private fun VolunteerValues.storageBirth(): String =
    ValidationUtils.convertDateToStorageFormat(birth.trim()) ?: birth.trim()

private fun VolunteerValues.displayName(): String = listOf(first.trim(), last.trim()).filter { it.isNotEmpty() }.joinToString(" ")

// ---------------------------------------------------------------- add

/**
 * Adds a volunteer. [onConfirm] gets the first name, last name, e-mail, phone, birth date
 * (yyyy-mm-dd), gender, photo and whether to open the platform access. [initial] fills the fields
 * (« Créer à la main » from an Intégration card). [onSendSignupForm] offers the registration form
 * instead, while the platform can send one.
 */
@Composable
fun VolunteerAddDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, Gender?, ByteArray?, Boolean) -> Unit,
    profilePhotosEnabled: Boolean = false,
    portalAccessAvailable: Boolean = false,
    /** Team setting "open access for every new volunteer": no switch, access always opened. */
    portalAccessAlways: Boolean = false,
    onSendSignupForm: (() -> Unit)? = null,
    initial: VolunteerDraft? = null,
) {
    var values by remember {
        mutableStateOf(
            VolunteerValues(
                first = initial?.firstName.orEmpty(),
                last = initial?.lastName.orEmpty().uppercase(),
                email = initial?.email.orEmpty(),
                phone = initial?.phone.orEmpty(),
                birth = ValidationUtils.convertDateToDisplayFormat(initial?.dateOfBirthIso.orEmpty()),
                gender = initial?.gender,
            )
        )
    }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var createPortalAccess by remember { mutableStateOf(portalAccessAvailable) }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.add_volunteer),
        maxWidth = 820.dp,
        scrollable = false,
        // The registration form sits next to the title, as in the mockup; on a phone it opens the body.
        headerTrailing = if (onSendSignupForm != null) {
            { scope -> SignupFormButton { scope.close(onSendSignupForm) } }
        } else null,
        actions = {
            CancelAction()
            Action(
                text = stringResource(Res.string.ve_add_confirm),
                kind = AdminButtonKind.Primary,
                enabled = values.canSave(),
                onClick = {
                    close {
                        onConfirm(
                            values.first.trim(),
                            values.last.trim(),
                            values.email.trim(),
                            values.phone.trim(),
                            values.storageBirth(),
                            values.gender,
                            photo,
                            portalAccessAvailable && (portalAccessAlways || createPortalAccess),
                        )
                    }
                },
            )
        },
    ) {
        val sheet = isSheet
        val closeThen: (() -> Unit) -> Unit = { close(it) }
        if (onSendSignupForm != null) {
            val link = @Composable { m: Modifier ->
                AdminDialogButton(
                    stringResource(Res.string.portal_add_choice_link),
                    { closeThen(onSendSignupForm) },
                    m,
                    kind = AdminButtonKind.Secondary,
                    icon = Icons.Outlined.Email,
                )
            }
            if (sheet) link(Modifier.fillMaxWidth())
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 4.dp)) {
            VolunteerBody(
                values = values,
                onChange = { values = it },
                start = null,
                photo = if (profilePhotosEnabled) {
                    { size ->
                        PhotoPicker(
                            name = values.displayName(),
                            photoUrl = "",
                            photoPath = "",
                            pending = photo,
                            hasStored = false,
                            onPicked = { photo = it },
                            onRemove = { photo = null },
                            size = size,
                        )
                    }
                } else null,
                extra = {
                    if (portalAccessAvailable && !portalAccessAlways) {
                        PortalCard(checked = createPortalAccess, onCheckedChange = { createPortalAccess = it })
                    }
                },
            )
        }
    }
}

// ---------------------------------------------------------------- edit

/** Edits one volunteer. [fromProfile] names the way back ("Back to profile"). */
@Composable
fun VolunteerEditDialog(
    volunteer: Volunteer,
    onDismiss: () -> Unit,
    onConfirm: (Volunteer) -> Unit,
    viewModel: EventManagerViewModel? = null,
    fromProfile: Boolean = true,
    profilePhotosEnabled: Boolean = rememberProfilePhotosUploadEnabled(viewModel),
) {
    val start = remember(volunteer) {
        VolunteerValues(
            first = volunteer.name,
            last = volunteer.lastNameAbbreviation,
            email = volunteer.email,
            phone = volunteer.phoneNumber,
            birth = ValidationUtils.convertDateToDisplayFormat(volunteer.dateOfBirth),
            gender = volunteer.gender,
        )
    }
    var values by remember(volunteer) { mutableStateOf(start) }
    var photo by remember(volunteer) { mutableStateOf<ByteArray?>(null) }
    var confirmPhotoRemoval by remember { mutableStateOf(false) }

    val dirty = values != start || photo != null
    val reset = {
        values = start
        photo = null
    }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.edit_volunteer),
        maxWidth = 820.dp,
        scrollable = false,
        actions = {
            if (dirty && !isSheet) {
                Action(text = stringResource(Res.string.ge_reset_changes), onClick = reset, kind = AdminButtonKind.Text)
                Spacer(Modifier.weight(1f))
            }
            CancelAction(text = stringResource(if (fromProfile) Res.string.ge_back_to_profile else Res.string.cancel))
            Action(
                text = stringResource(Res.string.save),
                kind = AdminButtonKind.Primary,
                enabled = dirty && values.canSave(start),
                onClick = {
                    close {
                        val updated = volunteer.copy(
                            name = if (values.first == start.first) volunteer.name else values.first.trim(),
                            lastNameAbbreviation = if (values.last == start.last) volunteer.lastNameAbbreviation else values.last.trim(),
                            email = if (values.email == start.email) volunteer.email else values.email.trim(),
                            phoneNumber = if (values.phone == start.phone) volunteer.phoneNumber else values.phone.trim(),
                            dateOfBirth = if (values.birth == start.birth) volunteer.dateOfBirth else values.storageBirth(),
                            gender = values.gender,
                        )
                        onConfirm(updated)
                        photo?.let { viewModel?.uploadProfilePhotoForVolunteer(updated, it) }
                    }
                },
            )
        },
    ) {
        val sheet = isSheet
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 4.dp)) {
            val stored = volunteer.profilePhotoUrl.isStoredProfilePhotoRef() || volunteer.resolvedProfilePhotoPath().isStoredProfilePhotoRef()
            VolunteerBody(
                values = values,
                onChange = { values = it },
                start = start,
                photo = if (profilePhotosEnabled) {
                    { size ->
                        PhotoPicker(
                            name = values.displayName(),
                            photoUrl = volunteer.profilePhotoUrl,
                            photoPath = volunteer.resolvedProfilePhotoPath(),
                            pending = photo,
                            hasStored = stored,
                            onPicked = { photo = it },
                            onRemove = { if (photo != null) photo = null else confirmPhotoRemoval = true },
                            size = size,
                        )
                    }
                } else null,
                extra = {},
            )
            if (dirty && sheet) {
                AdminDialogButton(
                    text = stringResource(Res.string.ge_reset_changes),
                    onClick = reset,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    kind = AdminButtonKind.Text,
                )
            }
        }
    }

    if (confirmPhotoRemoval) {
        AdminConfirmDialog(
            title = stringResource(Res.string.remove_profile_photo),
            message = stringResource(Res.string.remove_profile_photo_confirm),
            confirmLabel = stringResource(Res.string.remove_profile_photo),
            danger = true,
            onConfirm = {
                confirmPhotoRemoval = false
                viewModel?.removeProfilePhotoForVolunteer(volunteer)
            },
            onDismiss = { confirmPhotoRemoval = false },
        )
    }
}

// ---------------------------------------------------------------- body

@Composable
private fun VolunteerBody(
    values: VolunteerValues,
    onChange: (VolunteerValues) -> Unit,
    /** The values the edit window opened with; null when adding. */
    start: VolunteerValues?,
    photo: (@Composable (Dp) -> Unit)?,
    extra: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideBody
        PhotoAndFields(wide, photo) { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                TwoFields(wide) {
                    LabeledField(
                        label = stringResource(Res.string.full_name),
                        value = values.first,
                        onValueChange = { onChange(values.copy(first = it)) },
                        modifier = it,
                    )
                    LabeledField(
                        label = stringResource(Res.string.last_name_abbreviation),
                        value = values.last,
                        onValueChange = { onChange(values.copy(last = it.uppercase())) },
                        placeholder = stringResource(Res.string.last_name_abbreviation_placeholder),
                        modifier = it,
                    )
                }
                TwoFields(wide) {
                    LabeledField(
                        label = stringResource(Res.string.email),
                        value = values.email,
                        onValueChange = { onChange(values.copy(email = it)) },
                        placeholder = stringResource(Res.string.email_placeholder),
                        keyboardType = KeyboardType.Email,
                        error = if (values.emailWrong(start)) stringResource(Res.string.ve_email_invalid) else null,
                        modifier = it,
                    )
                    LabeledField(
                        label = stringResource(Res.string.phone_number),
                        value = values.phone,
                        onValueChange = { onChange(values.copy(phone = it)) },
                        keyboardType = KeyboardType.Phone,
                        modifier = it,
                    )
                }
                BirthField(
                    value = values.birth,
                    onChange = { onChange(values.copy(birth = it)) },
                    error = if (values.birthWrong(start)) stringResource(Res.string.ve_date_invalid) else null,
                    // Half the row on a wide window, level with the fields above.
                    modifier = if (wide) Modifier.fillMaxWidth(0.5f).padding(end = 8.dp) else Modifier.fillMaxWidth(),
                )
                GenderChips(values.gender) { onChange(values.copy(gender = it)) }
                extra()
            }
        }
    }
}

@Composable
private fun BirthField(value: String, onChange: (String) -> Unit, error: String?, modifier: Modifier = Modifier) {
    val age = ageOn(value.trim())
    val under: (@Composable () -> Unit)? = when {
        error != null -> ({ Text(error) })
        age != null -> ({ Text(stringResource(Res.string.ve_age, age)) })
        else -> null
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(stringResource(Res.string.date_of_birth))
        BirthdayDatePicker(
            dateString = value,
            onDateSelected = onChange,
            label = null,
            placeholder = { Text(stringResource(Res.string.date_of_birth_placeholder)) },
            isError = error != null,
            supportingText = under,
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
            pickDateLabel = stringResource(Res.string.select_date),
        )
    }
}

/** One gender or none: a second tap on the chosen one clears it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenderChips(selected: Gender?, onSelect: (Gender?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(Res.string.ve_gender_optional))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Gender.values().forEach { gender ->
                CheckChip(
                    label = genderDisplayLabel(gender),
                    selected = selected == gender,
                    onClick = { onSelect(if (selected == gender) null else gender) },
                    role = Role.RadioButton,
                )
            }
        }
    }
}

@Composable
private fun PortalCard(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = adminFieldColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    stringResource(Res.string.portal_create_access_toggle),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    stringResource(Res.string.portal_create_access_toggle_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/** The tonal pill next to the title that sends the registration form instead. */
@Composable
private fun SignupFormButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = com.eventmanager.app.ui.components.admin.AdminShapes.pill,
        color = scheme.primaryContainer.copy(alpha = 0.55f),
        contentColor = scheme.onPrimaryContainer,
    ) {
        Row(
            Modifier.height(40.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(Res.string.portal_add_choice_link), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
