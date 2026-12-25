package com.eventmanager.app.ui.components.guestform

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.ManualTemporaryGuestBatch
import com.eventmanager.app.data.models.ManualTemporaryGuestEntry
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.VenueAccessCatalog
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.encodeTemporaryAccessIds
import com.eventmanager.app.data.models.entryVenues
import com.eventmanager.app.data.models.listVenues
import com.eventmanager.app.data.models.splitVenueChoice
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.models.withEntryVenues
import com.eventmanager.app.data.models.withListVenues
import com.eventmanager.app.data.remote.isStoredProfilePhotoRef
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.add
import com.eventmanager.app.resources.add_guest
import com.eventmanager.app.resources.add_guest_tab_temporary
import com.eventmanager.app.resources.add_profile_photo
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.change_profile_photo
import com.eventmanager.app.resources.edit_guest
import com.eventmanager.app.resources.email
import com.eventmanager.app.resources.ge_add_n_people
import com.eventmanager.app.resources.ge_add_one_person
import com.eventmanager.app.resources.ge_add_person
import com.eventmanager.app.resources.ge_all_venues
import com.eventmanager.app.resources.ge_back_to_profile
import com.eventmanager.app.resources.ge_contact_email_hint
import com.eventmanager.app.resources.ge_discount
import com.eventmanager.app.resources.ge_discount_less
import com.eventmanager.app.resources.ge_discount_more
import com.eventmanager.app.resources.ge_discount_percent
import com.eventmanager.app.resources.ge_invitation_less
import com.eventmanager.app.resources.ge_invitation_more
import com.eventmanager.app.resources.ge_invitations_none
import com.eventmanager.app.resources.ge_list_name
import com.eventmanager.app.resources.ge_list_name_placeholder
import com.eventmanager.app.resources.ge_name_placeholder
import com.eventmanager.app.resources.ge_people
import com.eventmanager.app.resources.ge_remove_person
import com.eventmanager.app.resources.ge_reset_changes
import com.eventmanager.app.resources.ge_tab_permanent
import com.eventmanager.app.resources.ge_tab_temporary
import com.eventmanager.app.resources.ge_their_list
import com.eventmanager.app.resources.ge_this_person
import com.eventmanager.app.resources.guest_form_create
import com.eventmanager.app.resources.guest_free_entry_venues
import com.eventmanager.app.resources.invitations
import com.eventmanager.app.resources.name
import com.eventmanager.app.resources.notes
import com.eventmanager.app.resources.phone
import com.eventmanager.app.resources.portal_add_choice_link
import com.eventmanager.app.resources.portal_guest_create_access_toggle
import com.eventmanager.app.resources.portal_guest_create_access_toggle_desc
import com.eventmanager.app.resources.remove_profile_photo
import com.eventmanager.app.resources.remove_profile_photo_confirm
import com.eventmanager.app.resources.save
import com.eventmanager.app.resources.temp_guest_access_person_label
import com.eventmanager.app.resources.temp_guest_contact_email_label
import com.eventmanager.app.resources.temp_guest_contact_phone_label
import com.eventmanager.app.resources.temp_guest_event_date_label
import com.eventmanager.app.resources.venues as venuesLabel
import com.eventmanager.app.ui.components.EventDatePickerField
import com.eventmanager.app.ui.components.PortalAccessToggleRow
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.AdminHoverScale
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.fadeThrough
import com.eventmanager.app.ui.components.rememberProfilePhotoPicker
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/*
 * The windows that add and edit a guest, on every platform: a centred window on computers and
 * tablets, a sheet on phones (AdminDialog decides). Permanent guests and temporary lists can enter
 * several venues; on the Google Sheets backend only one venue can be picked, because the venue
 * list is a Firebase field ([Guest.venueNames]).
 */

private const val MaxInvitations = 99
private val WideBody = 640.dp

// ---------------------------------------------------------------- values

private data class PermanentValues(
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val invitations: Int = 1,
    val venues: Set<String> = emptySet(),
    val notes: String = "",
    val discount: Int = 0,
)

private data class PersonValues(val key: Int, val name: String = "", val accessIds: Set<String> = emptySet())

private data class ListValues(
    val date: Long? = null,
    val name: String = "",
    val venues: Set<String> = emptySet(),
    val phone: String = "",
    val email: String = "",
    val notes: String = "",
    val discount: Int = 0,
)

/** Active venue names, in the association's order. */
private fun venueChoices(venues: List<VenueEntity>): List<String> =
    venues.filter { it.isActive }.map { it.name.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/** A guest's venues as chip values: null (every venue) ticks them all. */
private fun pickedFrom(allowed: List<String>?, choices: List<String>): Set<String> =
    allowed?.map { name -> choices.firstOrNull { it.equals(name.trim(), ignoreCase = true) } ?: name.trim() }
        ?.filter { it.isNotEmpty() }?.toSet()
        ?: choices.toSet()

/** The picked venues that have special accesses, each with its accesses, in the association's order. */
private fun accessGroups(picked: Set<String>, choices: List<String>, catalog: List<VenueAccess>): List<Pair<String, List<VenueAccess>>> =
    (choices.filter { it in picked } + picked.filter { it !in choices })
        .map { it to VenueAccessCatalog.forVenue(catalog, it) }
        .filter { it.second.isNotEmpty() }

/** Access ids of the venues that were unticked, to drop from each person. */
private fun droppedAccessIds(before: Set<String>, after: Set<String>, choices: List<String>, catalog: List<VenueAccess>): Set<String> {
    val kept = accessGroups(after, choices, catalog).flatMap { (_, list) -> list.map { it.id } }.toSet()
    return accessGroups(before, choices, catalog).flatMap { (_, list) -> list.map { it.id } }.filter { it !in kept }.toSet()
}

private fun stepDown(value: Int): Int = (if (value % 5 == 0) value - 5 else value - value % 5).coerceIn(0, 100)
private fun stepUp(value: Int): Int = (value - value % 5 + 5).coerceIn(0, 100)

// ---------------------------------------------------------------- add

@Composable
fun GuestAddDialog(
    venues: List<VenueEntity>,
    onDismiss: () -> Unit,
    /** The last value asks for the portal access to be opened right after saving. */
    onConfirmPermanent: (Guest, ByteArray?, Boolean) -> Unit,
    onConfirmTemporary: (ManualTemporaryGuestBatch) -> Unit,
    profilePhotosEnabled: Boolean = false,
    barDiscountEnabled: Boolean = false,
    temporaryFeaturesEnabled: Boolean = false,
    venueAccesses: List<VenueAccess> = emptyList(),
    guestFormsEnabled: Boolean = false,
    onCreateForm: () -> Unit = {},
    /** Registration form for a new permanent guest; null while the guest space cannot offer one. */
    onSendSignupForm: (() -> Unit)? = null,
    /** Shows the "create portal access" switch (needs an e-mail). */
    portalAccessToggle: Boolean = false,
    /** 1 opens on the temporary list tab. */
    initialTab: Int = 0,
) {
    val choices = remember(venues) { venueChoices(venues) }
    // Several venues need the Firebase field; Google Sheets keeps one venue per guest.
    val multiVenue = temporaryFeaturesEnabled
    var tab by remember { mutableIntStateOf(initialTab) }

    var permanent by remember { mutableStateOf(PermanentValues()) }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    var createPortalAccess by remember { mutableStateOf(true) }

    var list by remember { mutableStateOf(ListValues(venues = choices.toSet())) }
    var nextKey by remember { mutableIntStateOf(1) }
    val people = remember { mutableStateListOf(PersonValues(0)) }

    val permanentValid = permanent.name.isNotBlank() && (choices.isEmpty() || permanent.venues.isNotEmpty())
    val named = people.count { it.name.isNotBlank() }
    val listVenuesShown = temporaryFeaturesEnabled && choices.isNotEmpty()
    val temporaryValid = list.date != null && list.name.isNotBlank() && named > 0 &&
        (!listVenuesShown || list.venues.isNotEmpty())

    val addLabel = when {
        tab == 0 || named == 0 -> stringResource(Res.string.add)
        named == 1 -> stringResource(Res.string.ge_add_one_person)
        else -> stringResource(Res.string.ge_add_n_people, named)
    }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.add_guest),
        maxWidth = 820.dp,
        scrollable = false,
        actions = {
            CancelAction()
            Action(
                text = addLabel,
                enabled = if (tab == 0) permanentValid else temporaryValid,
                onClick = {
                    close {
                        if (tab == 0) {
                            val base = Guest(
                                name = permanent.name.trim(),
                                email = permanent.email.trim(),
                                phoneNumber = permanent.phone.trim(),
                                invitations = permanent.invitations,
                                venueName = "BOTH",
                                notes = permanent.notes.trim(),
                                barDiscountPercent = if (barDiscountEnabled) permanent.discount else 0,
                            )
                            val guest = if (choices.isEmpty()) base else base.withEntryVenues(permanent.venues, choices)
                            onConfirmPermanent(guest, photo, portalAccessToggle && permanent.email.isNotBlank() && createPortalAccess)
                        } else {
                            val millis = list.date ?: return@close
                            val allowed = accessGroups(list.venues, choices, venueAccesses).flatMap { (_, l) -> l.map { it.id } }.toSet()
                            val (single, many) = if (listVenuesShown) splitVenueChoice(list.venues, choices, "") else "" to ""
                            onConfirmTemporary(
                                ManualTemporaryGuestBatch(
                                    eventDateMillis = millis,
                                    artistName = list.name.trim(),
                                    emergencyContactPhone = list.phone.trim(),
                                    comments = list.notes.trim(),
                                    guests = people.filter { it.name.isNotBlank() }.map {
                                        ManualTemporaryGuestEntry(name = it.name.trim(), accessIds = it.accessIds.filter { id -> id in allowed }.toSet())
                                    },
                                    venueName = single,
                                    venueNames = many,
                                    contactEmail = if (temporaryFeaturesEnabled) list.email.trim() else "",
                                    barDiscountPercent = if (barDiscountEnabled) list.discount else 0,
                                )
                            )
                        }
                    }
                },
            )
        },
    ) {
        val tabs = listOf(0 to stringResource(Res.string.ge_tab_permanent), 1 to stringResource(Res.string.ge_tab_temporary))
        val link: (@Composable (Modifier) -> Unit)? = when {
            tab == 0 && onSendSignupForm != null -> { m ->
                AdminDialogButton(stringResource(Res.string.portal_add_choice_link), onSendSignupForm, m, kind = AdminButtonKind.Secondary, icon = Icons.Outlined.Email)
            }
            tab == 1 && guestFormsEnabled -> { m ->
                AdminDialogButton(stringResource(Res.string.guest_form_create), onCreateForm, m, kind = AdminButtonKind.Secondary, icon = Icons.Outlined.Description)
            }
            else -> null
        }
        if (isSheet) {
            MainSwitch(tabs, tab, { tab = it }, Modifier.fillMaxWidth(), segmentWidth = null)
            link?.invoke(Modifier.fillMaxWidth())
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MainSwitch(tabs, tab, { tab = it }, segmentWidth = 170.dp)
                Spacer(Modifier.weight(1f))
                link?.invoke(Modifier)
            }
        }
        val motion = adminMotionOn()
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 4.dp)) {
            AnimatedContent(targetState = tab, transitionSpec = { fadeThrough(motion) }, label = "guestAddTab") { shown ->
                if (shown == 0) {
                    PermanentBody(
                        values = permanent,
                        onChange = { permanent = it },
                        choices = choices,
                        multiVenue = multiVenue,
                        barDiscountEnabled = barDiscountEnabled,
                        photo = if (profilePhotosEnabled) {
                            {
                                PhotoPicker(
                                    name = permanent.name,
                                    photoUrl = "",
                                    photoPath = "",
                                    pending = photo,
                                    hasStored = false,
                                    onPicked = { photo = it },
                                    onRemove = { photo = null },
                                    size = it,
                                )
                            }
                        } else null,
                        extra = {
                            AnimatedVisibility(
                                visible = portalAccessToggle && permanent.email.isNotBlank(),
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically(),
                            ) {
                                PortalAccessToggleRow(
                                    checked = createPortalAccess,
                                    onCheckedChange = { createPortalAccess = it },
                                    enabled = true,
                                    title = stringResource(Res.string.portal_guest_create_access_toggle),
                                    description = stringResource(Res.string.portal_guest_create_access_toggle_desc),
                                )
                            }
                        },
                    )
                } else {
                    TemporaryAddBody(
                        list = list,
                        onListChange = { next ->
                            if (next.venues != list.venues) {
                                val dropped = droppedAccessIds(list.venues, next.venues, choices, venueAccesses)
                                if (dropped.isNotEmpty()) people.indices.forEach { i -> people[i] = people[i].copy(accessIds = people[i].accessIds - dropped) }
                            }
                            list = next
                        },
                        people = people,
                        onAddPerson = { people.add(PersonValues(nextKey)); nextKey++ },
                        choices = choices,
                        multiVenue = multiVenue,
                        temporaryFeaturesEnabled = temporaryFeaturesEnabled,
                        barDiscountEnabled = barDiscountEnabled,
                        groups = if (temporaryFeaturesEnabled) accessGroups(list.venues, choices, venueAccesses) else emptyList(),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- edit

/**
 * Edits one guest. [fromProfile] names the way back ("Back to profile") when the window opened
 * over the person's profile. A temporary guest's list fields change for this person only, as
 * every guest keeps its own copy of them.
 */
@Composable
fun GuestEditDialog(
    guest: Guest,
    venues: List<VenueEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Guest) -> Unit,
    profilePhotosEnabled: Boolean = false,
    barDiscountEnabled: Boolean = false,
    temporaryFeaturesEnabled: Boolean = false,
    venueAccesses: List<VenueAccess> = emptyList(),
    viewModel: EventManagerViewModel? = null,
    fromProfile: Boolean = true,
) {
    val choices = remember(venues) { venueChoices(venues) }
    val multiVenue = temporaryFeaturesEnabled
    val temporary = guest.isTemporaryGuest

    val initialPermanent = remember(guest) {
        PermanentValues(
            name = guest.name,
            email = guest.email,
            phone = guest.phoneNumber,
            invitations = guest.invitations.coerceAtLeast(0),
            venues = pickedFrom(guest.entryVenues(), choices),
            notes = guest.notes,
            discount = guest.barDiscountPercent.coerceIn(0, 100),
        )
    }
    val initialList = remember(guest) {
        ListValues(
            date = guest.temporaryEventDate,
            name = guest.temporaryArtistName,
            venues = pickedFrom(guest.listVenues(), choices),
            phone = guest.temporaryContactPhone,
            email = guest.temporaryContactEmail,
            notes = guest.notes,
            discount = guest.barDiscountPercent.coerceIn(0, 100),
        )
    }
    val initialPerson = remember(guest) { PersonValues(0, guest.name, guest.temporaryAccessIdSet()) }

    var permanent by remember(guest) { mutableStateOf(initialPermanent) }
    var list by remember(guest) { mutableStateOf(initialList) }
    var person by remember(guest) { mutableStateOf(initialPerson) }
    var photo by remember(guest) { mutableStateOf<ByteArray?>(null) }
    var confirmPhotoRemoval by remember { mutableStateOf(false) }

    val dirty = if (temporary) list != initialList || person != initialPerson else permanent != initialPermanent || photo != null
    val listVenuesShown = temporaryFeaturesEnabled && choices.isNotEmpty()
    val valid = if (temporary) {
        person.name.isNotBlank() && list.date != null && (!listVenuesShown || list.venues.isNotEmpty() || list.venues == initialList.venues)
    } else {
        permanent.name.isNotBlank() && (choices.isEmpty() || permanent.venues.isNotEmpty() || permanent.venues == initialPermanent.venues)
    }
    val reset = {
        permanent = initialPermanent
        list = initialList
        person = initialPerson
        photo = null
    }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.edit_guest),
        subtitle = if (temporary) stringResource(Res.string.add_guest_tab_temporary) else null,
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
                enabled = dirty && valid,
                onClick = {
                    close {
                        val now = System.currentTimeMillis()
                        val updated = if (temporary) {
                            val allowedChange = list.venues != initialList.venues
                            val base = guest.copy(
                                name = person.name.trim(),
                                notes = list.notes.trim(),
                                temporaryArtistName = list.name.trim(),
                                temporaryEventDate = list.date,
                                temporaryContactPhone = list.phone.trim(),
                                temporaryContactEmail = if (temporaryFeaturesEnabled) list.email.trim() else guest.temporaryContactEmail,
                                temporaryAccessIds = if (temporaryFeaturesEnabled) encodeTemporaryAccessIds(person.accessIds) else guest.temporaryAccessIds,
                                barDiscountPercent = if (barDiscountEnabled && temporaryFeaturesEnabled) list.discount else guest.barDiscountPercent,
                                lastModified = now,
                            )
                            if (listVenuesShown && allowedChange) base.withListVenues(list.venues, choices) else base
                        } else {
                            val base = guest.copy(
                                name = permanent.name.trim(),
                                email = permanent.email.trim(),
                                phoneNumber = permanent.phone.trim(),
                                invitations = permanent.invitations,
                                notes = permanent.notes.trim(),
                                barDiscountPercent = if (barDiscountEnabled) permanent.discount else guest.barDiscountPercent,
                                lastModified = now,
                            )
                            if (choices.isNotEmpty() && permanent.venues != initialPermanent.venues) base.withEntryVenues(permanent.venues, choices) else base
                        }
                        onConfirm(updated)
                        if (!temporary) photo?.let { viewModel?.uploadProfilePhotoForGuest(updated, it) }
                    }
                },
            )
        },
    ) {
        val sheet = isSheet
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 4.dp)) {
            if (temporary) {
                TemporaryEditBody(
                    person = person,
                    onPersonChange = { person = it },
                    list = list,
                    onListChange = { next ->
                        if (next.venues != list.venues) {
                            val dropped = droppedAccessIds(list.venues, next.venues, choices, venueAccesses)
                            if (dropped.isNotEmpty()) person = person.copy(accessIds = person.accessIds - dropped)
                        }
                        list = next
                    },
                    choices = choices,
                    multiVenue = multiVenue,
                    temporaryFeaturesEnabled = temporaryFeaturesEnabled,
                    barDiscountEnabled = barDiscountEnabled,
                    groups = if (temporaryFeaturesEnabled) accessGroups(list.venues, choices, venueAccesses) else emptyList(),
                )
            } else {
                val storedPhoto = guest.profilePhotoUrl.isStoredProfilePhotoRef() || guest.resolvedProfilePhotoPath().isStoredProfilePhotoRef()
                PermanentBody(
                    values = permanent,
                    onChange = { permanent = it },
                    choices = choices,
                    multiVenue = multiVenue,
                    barDiscountEnabled = barDiscountEnabled,
                    photo = if (profilePhotosEnabled) {
                        {
                            PhotoPicker(
                                name = permanent.name,
                                photoUrl = guest.profilePhotoUrl,
                                photoPath = guest.resolvedProfilePhotoPath(),
                                pending = photo,
                                hasStored = storedPhoto,
                                onPicked = { photo = it },
                                onRemove = { if (photo != null) photo = null else confirmPhotoRemoval = true },
                                size = it,
                            )
                        }
                    } else null,
                    extra = {},
                )
            }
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
                viewModel?.removeProfilePhotoForGuest(guest)
            },
            onDismiss = { confirmPhotoRemoval = false },
        )
    }
}

// ---------------------------------------------------------------- bodies

@Composable
private fun PermanentBody(
    values: PermanentValues,
    onChange: (PermanentValues) -> Unit,
    choices: List<String>,
    multiVenue: Boolean,
    barDiscountEnabled: Boolean,
    /** The photo column, drawn at the given avatar size; null when photos are off. */
    photo: (@Composable (Dp) -> Unit)?,
    extra: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideBody
        val fields = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LabeledField(
                    label = stringResource(Res.string.name),
                    value = values.name,
                    onValueChange = { onChange(values.copy(name = it)) },
                    placeholder = stringResource(Res.string.ge_name_placeholder),
                )
                TwoFields(wide) {
                    LabeledField(
                        label = stringResource(Res.string.email),
                        value = values.email,
                        onValueChange = { onChange(values.copy(email = it)) },
                        keyboardType = KeyboardType.Email,
                        modifier = it,
                    )
                    LabeledField(
                        label = stringResource(Res.string.phone),
                        value = values.phone,
                        onValueChange = { onChange(values.copy(phone = it)) },
                        keyboardType = KeyboardType.Phone,
                        modifier = it,
                    )
                }
                if (choices.isNotEmpty()) {
                    VenueChips(
                        label = stringResource(Res.string.guest_free_entry_venues),
                        choices = choices,
                        picked = values.venues,
                        multi = multiVenue,
                        onChange = { onChange(values.copy(venues = it)) },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    InvitationsField(values.invitations, { onChange(values.copy(invitations = it)) }, Modifier.weight(1f))
                    if (barDiscountEnabled) {
                        DiscountField(values.discount, { onChange(values.copy(discount = it)) }, Modifier.weight(if (wide) 1.4f else 1f))
                    } else if (wide) {
                        Spacer(Modifier.weight(1.4f))
                    }
                }
                LabeledField(
                    label = stringResource(Res.string.notes),
                    value = values.notes,
                    onValueChange = { onChange(values.copy(notes = it)) },
                    singleLine = false,
                    minLines = 2,
                )
                extra()
            }
        }
        if (wide && photo != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Box(Modifier.width(180.dp).padding(top = 6.dp), contentAlignment = Alignment.TopCenter) { photo(132.dp) }
                fields(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (photo != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { photo(96.dp) }
                fields(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TemporaryAddBody(
    list: ListValues,
    onListChange: (ListValues) -> Unit,
    people: MutableList<PersonValues>,
    onAddPerson: () -> Unit,
    choices: List<String>,
    multiVenue: Boolean,
    temporaryFeaturesEnabled: Boolean,
    barDiscountEnabled: Boolean,
    groups: List<Pair<String, List<VenueAccess>>>,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideBody
        val listColumn = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ListFields(list, onListChange, choices, multiVenue, temporaryFeaturesEnabled, dateFirst = true)
            }
        }
        val peopleColumn = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AdminSectionLabel(stringResource(Res.string.ge_people), trailing = people.count { it.name.isNotBlank() }.takeIf { it > 0 }?.toString())
                people.forEachIndexed { index, person ->
                    key(person.key) {
                        val remove: (() -> Unit)? = if (people.size > 1) { { people.removeAt(index) } } else null
                        PersonRow(
                            index = index,
                            person = person,
                            groups = groups,
                            onChange = { people[index] = it },
                            onRemove = remove,
                        )
                    }
                }
                AdminDialogButton(
                    text = stringResource(Res.string.ge_add_person),
                    onClick = onAddPerson,
                    modifier = Modifier.fillMaxWidth(),
                    kind = AdminButtonKind.Secondary,
                    icon = Icons.Default.Add,
                )
                if (barDiscountEnabled) {
                    DiscountField(list.discount, { onListChange(list.copy(discount = it)) }, Modifier.fillMaxWidth().padding(top = 4.dp))
                }
                LabeledField(
                    label = stringResource(Res.string.notes),
                    value = list.notes,
                    onValueChange = { onListChange(list.copy(notes = it)) },
                    singleLine = false,
                    minLines = 2,
                )
            }
        }
        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                listColumn(Modifier.weight(1f))
                peopleColumn(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                listColumn(Modifier.fillMaxWidth())
                peopleColumn(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun TemporaryEditBody(
    person: PersonValues,
    onPersonChange: (PersonValues) -> Unit,
    list: ListValues,
    onListChange: (ListValues) -> Unit,
    choices: List<String>,
    multiVenue: Boolean,
    temporaryFeaturesEnabled: Boolean,
    barDiscountEnabled: Boolean,
    groups: List<Pair<String, List<VenueAccess>>>,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideBody
        val personColumn = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AdminSectionLabel(stringResource(Res.string.ge_this_person))
                LabeledField(
                    label = stringResource(Res.string.name),
                    value = person.name,
                    onValueChange = { onPersonChange(person.copy(name = it)) },
                    placeholder = stringResource(Res.string.ge_name_placeholder),
                )
                if (groups.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FieldLabel(stringResource(Res.string.temp_guest_access_person_label))
                        AccessChips(groups, person.accessIds, { id ->
                            onPersonChange(person.copy(accessIds = if (id in person.accessIds) person.accessIds - id else person.accessIds + id))
                        })
                    }
                }
                if (barDiscountEnabled && temporaryFeaturesEnabled) {
                    DiscountField(list.discount, { onListChange(list.copy(discount = it)) }, Modifier.fillMaxWidth())
                }
                LabeledField(
                    label = stringResource(Res.string.notes),
                    value = list.notes,
                    onValueChange = { onListChange(list.copy(notes = it)) },
                    singleLine = false,
                    minLines = 2,
                )
            }
        }
        val listColumn = @Composable { modifier: Modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AdminSectionLabel(stringResource(Res.string.ge_their_list))
                ListFields(list, onListChange, choices, multiVenue, temporaryFeaturesEnabled, dateFirst = false)
            }
        }
        if (wide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                personColumn(Modifier.weight(1f))
                listColumn(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                personColumn(Modifier.fillMaxWidth())
                listColumn(Modifier.fillMaxWidth())
            }
        }
    }
}

/** Date, list name, venues and contacts of a temporary list. */
@Composable
private fun ListFields(
    list: ListValues,
    onListChange: (ListValues) -> Unit,
    choices: List<String>,
    multiVenue: Boolean,
    temporaryFeaturesEnabled: Boolean,
    dateFirst: Boolean,
) {
    val date = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel(stringResource(Res.string.temp_guest_event_date_label))
            EventDatePickerField(
                selectedDateMillis = list.date,
                onDateSelected = { onListChange(list.copy(date = it)) },
                labelInside = false,
                shape = AdminFieldShape,
                colors = adminTextFieldColors(),
            )
        }
    }
    val name = @Composable {
        LabeledField(
            label = stringResource(Res.string.ge_list_name),
            value = list.name,
            onValueChange = { onListChange(list.copy(name = it)) },
            placeholder = stringResource(Res.string.ge_list_name_placeholder),
        )
    }
    if (dateFirst) { date(); name() } else { name(); date() }
    if (temporaryFeaturesEnabled && choices.isNotEmpty()) {
        VenueChips(
            label = stringResource(Res.string.venuesLabel),
            choices = choices,
            picked = list.venues,
            multi = multiVenue,
            onChange = { onListChange(list.copy(venues = it)) },
        )
    }
    LabeledField(
        label = stringResource(Res.string.temp_guest_contact_phone_label),
        value = list.phone,
        onValueChange = { onListChange(list.copy(phone = it)) },
        keyboardType = KeyboardType.Phone,
    )
    if (temporaryFeaturesEnabled) {
        LabeledField(
            label = stringResource(Res.string.temp_guest_contact_email_label),
            value = list.email,
            onValueChange = { onListChange(list.copy(email = it)) },
            keyboardType = KeyboardType.Email,
            hint = stringResource(Res.string.ge_contact_email_hint),
        )
    }
}

// ---------------------------------------------------------------- pieces

@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Two fields side by side on a wide window, one under the other on a phone. */
@Composable
private fun TwoFields(wide: Boolean, content: @Composable (Modifier) -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) { content(Modifier.weight(1f)) }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) { content(Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    hint: String? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            placeholder = if (placeholder != null) ({ Text(placeholder) }) else null,
            supportingText = if (hint != null) ({ Text(hint) }) else null,
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
        )
    }
}

/** A chip that is ticked or not, with a check mark when ticked. */
@Composable
private fun CheckChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.primaryContainer else adminFieldColor(), adminTween(180), label = "checkChipBg")
    val border by animateColorAsState(if (selected) scheme.primary else adminBorderColor(), adminTween(180), label = "checkChipBorder")
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = AdminShapes.pill,
        color = bg,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .adminPress(interaction, hoverScale = AdminHoverScale)
            .clip(AdminShapes.pill)
            .toggleable(
                value = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Checkbox,
                onValueChange = { onClick() },
            ),
    ) {
        Row(
            Modifier.height(if (compact) 34.dp else 40.dp).padding(start = if (selected) 10.dp else 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(selected) {
                Row {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
            }
            Text(
                label,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** "All venues" and each venue. With [multi] off, a tap keeps only that venue. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VenueChips(label: String, choices: List<String>, picked: Set<String>, multi: Boolean, onChange: (Set<String>) -> Unit) {
    val shown = remember(choices, picked) { choices + picked.filter { it !in choices } }
    val all = choices.all { it in picked }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CheckChip(stringResource(Res.string.ge_all_venues), all, { onChange(if (all && multi) emptySet() else choices.toSet()) })
            Box(Modifier.align(Alignment.CenterVertically).padding(horizontal = 2.dp).width(1.dp).height(24.dp).background(adminBorderColor()))
            shown.forEach { venue ->
                val on = venue in picked
                CheckChip(venue, on, { onChange(if (!multi) setOf(venue) else if (on) picked - venue else picked + venue) })
            }
        }
    }
}

/** A person's special accesses, grouped by venue. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccessChips(groups: List<Pair<String, List<VenueAccess>>>, selected: Set<String>, onToggle: (String) -> Unit, modifier: Modifier = Modifier) {
    val named = groups.size > 1
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        groups.forEachIndexed { index, (venue, accesses) ->
            if (index > 0) Box(Modifier.align(Alignment.CenterVertically).padding(horizontal = 4.dp).width(1.dp).height(20.dp).background(adminBorderColor()))
            if (named) {
                Text(
                    venue,
                    modifier = Modifier.align(Alignment.CenterVertically).padding(end = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            accesses.forEach { access ->
                CheckChip(access.name, access.id in selected, { onToggle(access.id) }, compact = true)
            }
        }
    }
}

@Composable
private fun PersonRow(
    index: Int,
    person: PersonValues,
    groups: List<Pair<String, List<VenueAccess>>>,
    onChange: (PersonValues) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val nameLabel = stringResource(Res.string.name)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(AdminFieldShape)
            .border(1.dp, adminBorderColor(), AdminFieldShape)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                Text("${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.onPrimaryContainer)
            }
            OutlinedTextField(
                value = person.name,
                onValueChange = { onChange(person.copy(name = it)) },
                modifier = Modifier.weight(1f).semantics { contentDescription = "$nameLabel ${index + 1}" },
                placeholder = { Text(stringResource(Res.string.ge_name_placeholder)) },
                singleLine = true,
                shape = AdminFieldShape,
                colors = adminTextFieldColors(),
            )
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.ge_remove_person))
                }
            } else {
                Spacer(Modifier.width(8.dp))
            }
        }
        if (groups.isNotEmpty()) {
            AccessChips(
                groups = groups,
                selected = person.accessIds,
                onToggle = { id -> onChange(person.copy(accessIds = if (id in person.accessIds) person.accessIds - id else person.accessIds + id)) },
                modifier = Modifier.padding(start = 38.dp, end = 8.dp),
            )
        }
    }
}

@Composable
private fun StepperBox(
    onMinus: () -> Unit,
    minusEnabled: Boolean,
    minusLabel: String,
    onPlus: () -> Unit,
    plusEnabled: Boolean,
    plusLabel: String,
    modifier: Modifier = Modifier,
    middle: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(AdminFieldShape)
            .background(adminFieldColor())
            .border(1.dp, adminBorderColor(), AdminFieldShape)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMinus, enabled = minusEnabled) { Icon(Icons.Default.Remove, contentDescription = minusLabel) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { middle() }
        IconButton(onClick = onPlus, enabled = plusEnabled) { Icon(Icons.Default.Add, contentDescription = plusLabel) }
    }
}

@Composable
private fun InvitationsField(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(stringResource(Res.string.invitations))
        StepperBox(
            onMinus = { onChange((value - 1).coerceAtLeast(0)) },
            minusEnabled = value > 0,
            minusLabel = stringResource(Res.string.ge_invitation_less),
            onPlus = { onChange((value + 1).coerceAtMost(MaxInvitations)) },
            plusEnabled = value < MaxInvitations,
            plusLabel = stringResource(Res.string.ge_invitation_more),
        ) {
            Text(
                if (value > 0) "+$value" else stringResource(Res.string.ge_invitations_none),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (value > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Discount in percent: typed, by steps of 5, or with the slider. */
@Composable
private fun DiscountField(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(stringResource(Res.string.ge_discount))
        StepperBox(
            onMinus = { onChange(stepDown(value)) },
            minusEnabled = value > 0,
            minusLabel = stringResource(Res.string.ge_discount_less),
            onPlus = { onChange(stepUp(value)) },
            plusEnabled = value < 100,
            plusLabel = stringResource(Res.string.ge_discount_more),
        ) {
            val description = stringResource(Res.string.ge_discount_percent)
            var text by remember { mutableStateOf(value.toString()) }
            LaunchedEffect(value) { if (text.toIntOrNull() != value) text = value.toString() }
            val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = scheme.onSurface)
            BasicTextField(
                value = text,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(3)
                    val number = digits.toIntOrNull()?.coerceIn(0, 100) ?: 0
                    text = if (digits.isEmpty()) "" else number.toString()
                    onChange(number)
                },
                singleLine = true,
                textStyle = style.copy(textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier.width(48.dp).semantics { contentDescription = description },
            )
            Text(" %", style = style)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(0, 100)) },
            valueRange = 0f..100f,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The avatar with a camera badge, and the buttons to add, change or remove the photo. */
@Composable
private fun PhotoPicker(
    name: String,
    photoUrl: String,
    photoPath: String,
    pending: ByteArray?,
    hasStored: Boolean,
    onPicked: (ByteArray) -> Unit,
    onRemove: () -> Unit,
    size: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val pick = rememberProfilePhotoPicker(onPicked)
    val hasPhoto = pending != null || hasStored
    val pickLabel = stringResource(if (hasPhoto) Res.string.change_profile_photo else Res.string.add_profile_photo)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            ProfilePhotoAvatar(
                name = name,
                photoUrl = photoUrl,
                photoPath = photoPath,
                pendingBytes = pending,
                size = size,
                onClick = pick,
            )
            Surface(
                onClick = pick,
                shape = CircleShape,
                color = scheme.primary,
                contentColor = scheme.onPrimary,
                border = BorderStroke(3.dp, scheme.surface),
                modifier = Modifier.align(Alignment.BottomEnd).size(if (size > 100.dp) 40.dp else 34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = pickLabel, modifier = Modifier.size(18.dp))
                }
            }
        }
        AdminDialogButton(text = pickLabel, onClick = pick, kind = AdminButtonKind.Text)
        if (hasPhoto) {
            AdminDialogButton(text = stringResource(Res.string.remove_profile_photo), onClick = onRemove, kind = AdminButtonKind.Text)
        }
    }
}
