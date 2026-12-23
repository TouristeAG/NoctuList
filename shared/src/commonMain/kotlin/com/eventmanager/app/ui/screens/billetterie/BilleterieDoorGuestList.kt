package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.data.remote.MultiOrgMerge
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.billetterie_search_empty
import com.eventmanager.app.resources.filter_all
import com.eventmanager.app.resources.filter_permanent_guests
import com.eventmanager.app.resources.filter_temporary_guests
import com.eventmanager.app.resources.filter_volunteer_benefits
import com.eventmanager.app.resources.billetterie_search_name
import com.eventmanager.app.ui.components.GuestFormPendingCard
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.generateVenueFilterOptions
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import androidx.compose.foundation.border
import org.jetbrains.compose.resources.stringResource

private enum class DoorCategory { All, Permanent, Temporary, Volunteers }

/** Dot colour of each kind of person, the same on every row. */
@Composable
private fun categoryColor(guest: Guest): Color = when {
    guest.isVolunteerBenefit -> Color(0xFF4FA3E0)
    guest.isTemporaryGuest -> Color(0xFFE0A23A)
    else -> MaterialTheme.colorScheme.primary
}

/**
 * The Guest List of the door: who is on tonight's list, by venue and kind. Rows only say who the
 * person is and where they go; opening one shows the verdict, which says what to do.
 */
@Composable
fun BilleterieDoorGuestList(
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    viewModel: EventManagerViewModel?,
    onOpenPerson: (ScannerMatch) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { settingsManagerFor(platformContext) }
    val zone = GuestListDefaultZoneId
    val today = rememberGuestListEffectiveToday(zone = zone, offsetHours = settings.getDateChangeOffsetHours())
    val venues by (viewModel?.venues?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val venueOptions = generateVenueFilterOptions(venues)
    val allOrgsMode = viewModel?.isFirebaseAllOrgsMode() == true
    val features = rememberTemporaryGuestFeatures(viewModel)
    val formsValidate by (viewModel?.guestFormsBilleterieValidateEnabled?.collectAsState() ?: remember { mutableStateOf(false) })
    val volunteersById = remember(volunteers) { volunteers.associateBy { it.id } }
    val accessesById = remember(features.venueAccesses) { features.venueAccesses.associateBy { it.id } }

    var query by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf<String?>(null) }
    var category by remember { mutableStateOf(DoorCategory.All) }

    val rows = remember(guests, volunteersById, query, venue, category, today, venues, allOrgsMode) {
        val q = query.trim()
        guests.asSequence()
            .filter { g -> !g.isTemporaryGuest || (g.isTonightTemporary(zone, today) && !g.temporaryEntryValidated) }
            .filter { g -> MultiOrgMerge.matchesGuestVenueSelection(g, venue, venues, allOrgsMode) }
            .filter { g ->
                when (category) {
                    DoorCategory.All -> true
                    DoorCategory.Permanent -> !g.isVolunteerBenefit && !g.isTemporaryGuest
                    DoorCategory.Temporary -> g.isTemporaryGuest
                    DoorCategory.Volunteers -> g.isVolunteerBenefit
                }
            }
            .map { g -> g to (g.volunteerId?.let { volunteersById[it]?.name } ?: g.name) }
            .filter { (_, name) -> q.isEmpty() || name.contains(q, ignoreCase = true) }
            .sortedBy { it.second.lowercase() }
            .toList()
    }

    ProvideAdminMotion(settings) {
        Column(modifier.fillMaxSize().padding(contentPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BilleterieSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(Res.string.billetterie_search_name),
                height = 52.dp,
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
            )
            if (venueOptions.size > 2) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    venueOptions.forEach { option ->
                        val selected = if (option.isAllOption) venue == null else venue == option.venueName
                        AdminFilterPill(
                            label = option.displayName,
                            selected = selected,
                            onClick = { venue = if (option.isAllOption || selected) null else option.venueName },
                            leading = { Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    DoorCategory.All to stringResource(Res.string.filter_all),
                    DoorCategory.Permanent to stringResource(Res.string.filter_permanent_guests),
                    DoorCategory.Temporary to stringResource(Res.string.filter_temporary_guests),
                    DoorCategory.Volunteers to stringResource(Res.string.filter_volunteer_benefits),
                ).forEach { (cat, label) ->
                    AdminFilterPill(label = label, selected = category == cat, onClick = { category = cat })
                }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (viewModel != null && formsValidate) {
                    item(key = "guest_form_pending") { GuestFormPendingCard(viewModel = viewModel, isPhone = false) }
                }
                if (rows.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(Res.string.billetterie_search_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
                itemsIndexed(rows, key = { _, row -> "${row.first.firebaseOrgId}:${row.first.nanoId}:${row.first.id}" }) { index, (guest, name) ->
                    val accesses = remember(guest, accessesById) {
                        guest.temporaryAccessIdSet().mapNotNull { accessesById[it] }
                    }
                    DoorRow(
                        guest = guest,
                        name = name,
                        accesses = accesses,
                        modifier = Modifier.adminEntrance(index.coerceAtMost(10), key = category to venue).animateItem(),
                        onClick = {
                            val volunteer = guest.volunteerId?.let { volunteersById[it] }
                            onOpenPerson(
                                if (guest.isVolunteerBenefit && volunteer != null) ScannerMatch.VolunteerMatch(volunteer)
                                else ScannerMatch.GuestMatch(guest),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DoorRow(guest: Guest, name: String, accesses: List<VenueAccess>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val venue = if (guest.isTemporaryGuest) guest.temporaryVenueName.ifBlank { guest.venueName } else guest.venueName
    Row(
        modifier
            .fillMaxWidth()
            .adminPress(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(16.dp))
            .background(adminCardColor())
            .border(1.dp, adminBorderColor(), RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(categoryColor(guest)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (guest.invitations > 0) {
                    Text("+${guest.invitations}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = positiveColor())
                }
            }
            val details = buildList {
                if (venue.isNotBlank() && venue != "BOTH") add(venue)
                if (accesses.isNotEmpty()) add(accesses.joinToString(", ") { it.name })
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}
