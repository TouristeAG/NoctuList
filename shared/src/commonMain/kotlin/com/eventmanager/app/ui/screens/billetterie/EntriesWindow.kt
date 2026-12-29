package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.entries.entryPersonId
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.models.listVenueValue
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.DateTimeUtils
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminUsesSheet
import com.eventmanager.app.ui.components.admin.isDarkScheme
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jetbrains.compose.resources.stringResource

/*
 * "Entrées": the door's window of tonight, the next 7 days and the last 7 nights.
 * Tonight and the past nights come from the entries record (Firebase orgs). On Google Sheets orgs
 * there is no record: tonight is left out (as before) and the past nights list their temporary guests.
 */

private enum class EntriesTab { Tonight, Next, Past }

/** The colour family of a person, as on the door Guest List dots. */
private enum class PersonTone(val color: Color) {
    Volunteer(Color(0xFF7FA8FF)),
    Permanent(Color(0xFFB79CFF)),
    Temporary(Color(0xFFF2A65A)),
}

/** One person line of the window. [at] is the entry time, null for someone expected. */
private data class PersonLine(
    val key: String,
    val name: String,
    val tone: PersonTone,
    val via: String,
    val at: Long? = null,
    val plus: Int = 0,
    val repeat: Boolean = false,
    val rank: String? = null,
    val guest: Guest? = null,
    val volunteer: Volunteer? = null,
)

/** A temporary list of a coming day, or the guests of a day added one by one. */
private data class ListGroup(val name: String, val venue: String, val people: Int, val names: List<String>)

private data class NextDay(
    val day: LocalDate,
    val lists: List<ListGroup>,
    val volunteers: List<PersonLine>,
    val solo: List<PersonLine>,
    val expected: Int,
)

private data class PastNight(val day: LocalDate, val lines: List<PersonLine>, val people: Int, val tempIn: Int, val tempTotal: Int)

/** A volunteer who has no Guest List access now and gets it on [day]. */
private data class NewAccess(val volunteer: Volunteer, val day: LocalDate, val rank: VolunteerRank?, val shiftName: String?)

@Composable
fun EntriesWindow(
    viewModel: EventManagerViewModel,
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    onGuestClick: (Guest) -> Unit,
    onVolunteerClick: (Volunteer) -> Unit,
    onDismiss: () -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val offsetHours = remember(platformContext) { settingsManagerFor(platformContext).getDateChangeOffsetHours() }
    val zone = GuestListDefaultZoneId
    val today = rememberGuestListEffectiveToday(zone = zone, offsetHours = offsetHours)
    val recorded = rememberTemporaryGuestFeatures(viewModel).enabled
    val jobs by viewModel.jobs.collectAsState()
    val jobTypeConfigs by viewModel.jobTypeConfigs.collectAsState()
    val tonightRecords by viewModel.entriesTonight.collectAsState()

    var tab by remember(recorded) { mutableStateOf(if (recorded) EntriesTab.Tonight else EntriesTab.Next) }
    var query by remember { mutableStateOf("") }
    var showWaiting by remember { mutableStateOf(false) }
    var openNight by remember { mutableStateOf<LocalDate?>(null) }

    var pastRecords by remember { mutableStateOf<List<EntryRecord>>(emptyList()) }
    LaunchedEffect(today, recorded) {
        pastRecords = if (!recorded) emptyList() else runCatching {
            viewModel.loadEntries(today.minusDays(7).toString(), today.minusDays(1).toString())
        }.getOrDefault(emptyList())
    }

    val guestsById = remember(guests) { guests.associateBy { it.nanoId } }
    val volunteersById = remember(volunteers) { volunteers.associateBy { it.id } }
    val tempsByDay = remember(guests, zone) {
        guests.filter { it.isTemporaryGuest }.mapNotNull { g ->
            g.temporaryEventDate?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() to g }
        }.groupBy({ it.first }, { it.second })
    }

    val strings = rememberEntriesStrings()
    fun lineOf(r: EntryRecord): PersonLine {
        val guest = guestsById[r.personId]
        val volunteer = volunteersById[r.personId]
        val tone = when (r.kind) {
            EntryKind.PERMANENT_GUEST -> PersonTone.Permanent
            EntryKind.TEMPORARY_GUEST -> PersonTone.Temporary
            else -> PersonTone.Volunteer
        }
        val name = when (r.kind) {
            EntryKind.FRIEND -> strings.friendOf.format(r.personName)
            else -> volunteer?.fullName ?: guest?.fullName ?: r.personName
        }
        val via = when (r.kind) {
            EntryKind.TEMPORARY_GUEST -> guest?.temporaryArtistName?.takeIf { it.isNotBlank() }?.let { strings.listOf.format(it) } ?: strings.temporary
            EntryKind.PERMANENT_GUEST -> strings.permanent
            EntryKind.FRIEND -> strings.plusOne
            else -> if (r.reason == EntryReason.UNIQUE_ENTRY) strings.uniqueEntry else strings.volunteer
        }
        return PersonLine(r.id, name, tone, via, r.at, (r.people - 1).coerceAtLeast(0), r.repeat, guest = guest, volunteer = volunteer)
    }
    fun expectedLine(g: Guest): PersonLine = PersonLine(
        key = g.nanoId,
        name = g.fullName,
        tone = PersonTone.Temporary,
        via = g.temporaryArtistName.takeIf { it.isNotBlank() }?.let { strings.listOf.format(it) } ?: strings.temporary,
        at = g.temporaryEntryValidatedAt.takeIf { it > 0L },
        plus = g.invitations,
        guest = g,
    )

    // Tonight.
    val todayKey = today.toString()
    val tonightLines = remember(tonightRecords, todayKey, guestsById, volunteersById, strings) {
        tonightRecords.filter { it.day == todayKey }.sortedByDescending { it.at }.map(::lineOf)
    }
    val tonightPeople = remember(tonightRecords, todayKey) { tonightRecords.filter { it.day == todayKey }.sumOf { it.people } }
    val enteredIds = remember(tonightRecords, todayKey) { tonightRecords.filter { it.day == todayKey }.map { it.personId }.toSet() }
    val tonightTemps = tempsByDay[today].orEmpty()
    val tempIn = tonightTemps.count { it.temporaryEntryValidated || entryPersonId(it, null) in enteredIds }
    val waiting = remember(tonightTemps, enteredIds, strings) {
        tonightTemps.filter { !it.temporaryEntryValidated && entryPersonId(it, null) !in enteredIds }
            .sortedBy { it.fullName.lowercase() }.map { expectedLine(it).copy(at = null) }
    }

    // The next 7 days (today too on Sheets orgs, which have no Tonight tab).
    val newAccess = remember(volunteers, jobs, jobTypeConfigs, today, offsetHours) {
        newGuestListAccess(volunteers, jobs, jobTypeConfigs, today, offsetHours, zone)
    }
    val nextDays = remember(tempsByDay, newAccess, today, recorded, strings) {
        val first = if (recorded) 1L else 0L
        (first..7L).map { today.plusDays(it) }.mapNotNull { day ->
            val temps = tempsByDay[day].orEmpty()
            val (listed, solo) = temps.partition { it.temporaryArtistName.isNotBlank() }
            val lists = listed.groupBy { it.temporaryArtistName.trim() }.map { (name, members) ->
                ListGroup(
                    name = name,
                    venue = members.first().listVenueValue(),
                    people = members.sumOf { 1 + it.invitations },
                    names = members.map { it.fullName }.sortedBy { it.lowercase() },
                )
            }.sortedBy { it.name.lowercase() }
            val vols = newAccess.filter { it.day == day }.map { a ->
                PersonLine(
                    key = "access_${a.volunteer.id}",
                    name = a.volunteer.fullName,
                    tone = PersonTone.Volunteer,
                    via = a.shiftName?.let { strings.shiftThatNight.format(it) } ?: strings.fromThatNight,
                    rank = a.rank?.name,
                    volunteer = a.volunteer,
                )
            }
            val soloLines = solo.sortedBy { it.fullName.lowercase() }.map { expectedLine(it).copy(at = null) }
            if (lists.isEmpty() && vols.isEmpty() && soloLines.isEmpty()) null
            else NextDay(day, lists, vols, soloLines, lists.sumOf { it.people } + soloLines.sumOf { 1 + it.plus } + vols.size)
        }
    }

    // The last 7 nights.
    val pastNights = remember(pastRecords, tempsByDay, today, guestsById, volunteersById, strings) {
        val byDay = pastRecords.groupBy { it.day }
        (1L..7L).map { today.minusDays(it) }.mapNotNull { day ->
            val records = byDay[day.toString()].orEmpty()
            val temps = tempsByDay[day].orEmpty()
            val ids = records.map { it.personId }.toSet()
            val lines = if (records.isNotEmpty()) {
                records.sortedByDescending { it.at }.map(::lineOf)
            } else {
                temps.sortedBy { it.fullName.lowercase() }.map(::expectedLine)
            }
            if (lines.isEmpty()) null
            else PastNight(
                day = day,
                lines = lines,
                people = records.sumOf { it.people },
                tempIn = temps.count { it.temporaryEntryValidated || entryPersonId(it, null) in ids },
                tempTotal = temps.size,
            )
        }
    }
    LaunchedEffect(pastNights.firstOrNull()?.day) { if (openNight == null) openNight = pastNights.firstOrNull()?.day }

    val q = query.trim().lowercase()
    fun PersonLine.matches() = q.isEmpty() || name.lowercase().contains(q) || via.lowercase().contains(q)
    val phone = adminUsesSheet()
    val dayFormat = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()) }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.entries_title),
        subtitle = today.format(dayFormat).replaceFirstChar { it.titlecase(Locale.getDefault()) },
        maxWidth = 660.dp,
        scrollable = false,
    ) {
        val tabs = buildList {
            if (recorded) add(EntriesTab.Tonight to stringResource(Res.string.entries_tab_tonight))
            add(EntriesTab.Next to stringResource(if (phone) Res.string.entries_tab_next_short else Res.string.entries_tab_next))
            add(EntriesTab.Past to stringResource(if (phone) Res.string.entries_tab_past_short else Res.string.entries_tab_past))
        }
        MainSwitch(tabs, tab, { tab = it }, Modifier.fillMaxWidth(), segmentWidth = null)
        PillSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(Res.string.entries_search),
            modifier = Modifier.fillMaxWidth(),
            height = 44.dp,
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp, max = if (phone) 640.dp else 520.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            when (tab) {
                EntriesTab.Tonight -> {
                    item(key = "hero") { TonightHero(tonightPeople, tempIn, tonightTemps.size, phone) }
                    item(key = "filters") {
                        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdminFilterPill(stringResource(Res.string.entries_filter_in), !showWaiting, { showWaiting = false }, count = tonightLines.size)
                            AdminFilterPill(stringResource(Res.string.entries_filter_waiting), showWaiting, { showWaiting = true }, count = waiting.size)
                        }
                    }
                    val rows = (if (showWaiting) waiting else tonightLines).filter { it.matches() }
                    if (rows.isEmpty()) {
                        item(key = "empty") {
                            EmptyText(
                                when {
                                    q.isNotEmpty() -> stringResource(Res.string.entries_no_match)
                                    showWaiting -> stringResource(Res.string.entries_empty_waiting)
                                    else -> stringResource(Res.string.entries_empty_tonight)
                                },
                            )
                        }
                    }
                    items(rows, key = { "t_${it.key}" }) { PersonRow(it, onGuestClick, onVolunteerClick) }
                }
                EntriesTab.Next -> {
                    val days = nextDays.map { d ->
                        d.copy(
                            lists = d.lists.mapNotNull { l ->
                                if (q.isEmpty() || l.name.lowercase().contains(q)) l
                                else l.names.filter { it.lowercase().contains(q) }.takeIf { it.isNotEmpty() }?.let { l.copy(names = it) }
                            },
                            volunteers = d.volunteers.filter { it.matches() },
                            solo = d.solo.filter { it.matches() },
                        )
                    }.filter { it.lists.isNotEmpty() || it.volunteers.isNotEmpty() || it.solo.isNotEmpty() }
                    if (days.isEmpty()) {
                        item(key = "empty") { EmptyText(stringResource(if (q.isNotEmpty()) Res.string.entries_no_match else Res.string.entries_empty_next)) }
                    }
                    days.forEach { d ->
                        item(key = "d_${d.day}") {
                            DayHeader(d.day, d.day.format(dayFormat), if (d.expected == 1) stringResource(Res.string.entries_expected_one) else stringResource(Res.string.entries_expected, d.expected))
                        }
                        items(d.lists, key = { "l_${d.day}_${it.name}" }) { ListCard(it, filtered = q.isNotEmpty()) }
                        if (d.volunteers.isNotEmpty()) {
                            item(key = "vh_${d.day}") { SectionLabel(stringResource(Res.string.entries_new_volunteers)) }
                            items(d.volunteers, key = { "v_${d.day}_${it.key}" }) { PersonRow(it, onGuestClick, onVolunteerClick) }
                        }
                        if (d.solo.isNotEmpty()) {
                            item(key = "sh_${d.day}") { SectionLabel(stringResource(Res.string.entries_solo)) }
                            items(d.solo, key = { "s_${d.day}_${it.key}" }) { PersonRow(it, onGuestClick, onVolunteerClick) }
                        }
                        item(key = "gap_${d.day}") { Spacer(Modifier.height(10.dp)) }
                    }
                }
                EntriesTab.Past -> {
                    val nights = pastNights.map { n -> n.copy(lines = n.lines.filter { it.matches() }) }
                        .filter { q.isEmpty() || it.lines.isNotEmpty() }
                    if (nights.isEmpty()) {
                        item(key = "empty") { EmptyText(stringResource(if (q.isNotEmpty()) Res.string.entries_no_match else Res.string.entries_empty_past)) }
                    }
                    nights.forEach { n ->
                        val open = q.isNotEmpty() || openNight == n.day
                        item(key = "n_${n.day}") {
                            NightHeader(n, recorded, open) { openNight = if (openNight == n.day) null else n.day }
                        }
                        if (open) {
                            items(n.lines, key = { "nl_${n.day}_${it.key}" }) { PersonRow(it, onGuestClick, onVolunteerClick) }
                            item(key = "ng_${n.day}") { Spacer(Modifier.height(8.dp)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Volunteers with no Guest List access tonight who get it on one of the next 7 nights, through a
 * planned shift or a new rank. Each is listed once, on the first night it starts.
 */
private fun newGuestListAccess(
    volunteers: List<Volunteer>,
    jobs: List<com.eventmanager.app.data.models.Job>,
    configs: List<com.eventmanager.app.data.models.JobTypeConfig>,
    today: LocalDate,
    offsetHours: Int,
    zone: java.time.ZoneId,
): List<NewAccess> {
    if (volunteers.isEmpty()) return emptyList()
    val jobsByVolunteer = jobs.groupBy { it.volunteerId }
    fun nightStart(day: LocalDate): Long =
        DateTimeUtils.getStartOfDayWithOffset(day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), offsetHours)
    val nowAt = nightStart(today)
    val lastDay = today.plusDays(7)
    return volunteers.filter { it.isActive }.mapNotNull { v ->
        val own = jobsByVolunteer[v.id].orEmpty()
        if (own.isEmpty()) return@mapNotNull null
        // Only someone with a shift ahead can gain anything in the next days.
        if (own.none { Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate().let { d -> d.isAfter(today.minusDays(1)) && !d.isAfter(lastDay) } }) return@mapNotNull null
        fun accessAt(at: Long) = BenefitCalculator.calculateVolunteerBenefitStatusFromVolunteerJobs(v, own, configs, at, offsetHours)
        val now = accessAt(nowAt)
        if (now.benefits.isActive && now.benefits.guestListAccess) return@mapNotNull null
        (1L..7L).map { today.plusDays(it) }.firstNotNullOfOrNull { day ->
            val status = accessAt(nightStart(day))
            if (!status.benefits.isActive || !status.benefits.guestListAccess) return@firstNotNullOfOrNull null
            val shift = own.firstOrNull { Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate() == day }?.jobTypeName?.takeIf { it.isNotBlank() }
            NewAccess(v, day, status.rank, shift)
        }
    }
}

/** The texts the plain (non composable) helpers of the window need. */
private data class EntriesStrings(
    val friendOf: String,
    val listOf: String,
    val temporary: String,
    val permanent: String,
    val plusOne: String,
    val volunteer: String,
    val uniqueEntry: String,
    val shiftThatNight: String,
    val fromThatNight: String,
)

private fun String.format(arg: String): String = replace("%1\$s", arg)

@Composable
private fun rememberEntriesStrings(): EntriesStrings {
    val s = EntriesStrings(
        friendOf = stringResource(Res.string.entries_friend_of, "%1\$s"),
        listOf = stringResource(Res.string.billetterie_list_of, "%1\$s"),
        temporary = stringResource(Res.string.billetterie_chip_temporary),
        permanent = stringResource(Res.string.billetterie_chip_permanent),
        plusOne = stringResource(Res.string.entries_plus_one),
        volunteer = stringResource(Res.string.entries_volunteer),
        uniqueEntry = stringResource(Res.string.entries_unique_entry),
        shiftThatNight = stringResource(Res.string.entries_shift_that_night, "%1\$s"),
        fromThatNight = stringResource(Res.string.entries_from_that_night),
    )
    return remember(s) { s }
}

@Composable
private fun toneColor(tone: PersonTone): Color =
    if (isDarkScheme()) tone.color else lerp(tone.color, Color.Black, 0.45f)

@Composable
private fun TonightHero(people: Int, tempIn: Int, tempTotal: Int, phone: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    val bg = Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.16f), scheme.primary.copy(alpha = 0.05f)))
    val figures: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("$people", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Medium)
            Text(
                stringResource(if (people == 1) Res.string.entries_people_in_one else Res.string.entries_people_in),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    val temps: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.billetterie_filter_temporary), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("$tempIn", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = ok)
                Text(" / $tempTotal", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            }
            val target = if (tempTotal == 0) 0f else tempIn.toFloat() / tempTotal
            val progress by animateFloatAsState(target, label = "tempBar")
            Box(Modifier.fillMaxWidth().height(8.dp).clip(AdminShapes.pill).background(scheme.onSurface.copy(alpha = 0.08f))) {
                Box(Modifier.fillMaxWidth(if (adminMotionOn()) progress else target).fillMaxHeight().clip(AdminShapes.pill).background(ok))
            }
            Text(
                stringResource(Res.string.entries_not_yet, (tempTotal - tempIn).coerceAtLeast(0)),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    val box = Modifier.fillMaxWidth().clip(AdminShapes.panel).background(bg).padding(horizontal = 18.dp, vertical = 16.dp)
    if (phone) {
        Column(box, verticalArrangement = Arrangement.spacedBy(14.dp)) { figures(); temps(Modifier.fillMaxWidth()) }
    } else {
        Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) { figures(); temps(Modifier.weight(1f)) }
    }
}

@Composable
private fun Initials(name: String, tone: PersonTone, size: Int = 40) {
    val c = toneColor(tone)
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(tone.color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() },
            color = c,
            style = if (size >= 36) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PersonRow(line: PersonLine, onGuestClick: (Guest) -> Unit, onVolunteerClick: (Volunteer) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    val click: (() -> Unit)? = when {
        line.guest != null -> { { onGuestClick(line.guest) } }
        line.volunteer != null -> { { onVolunteerClick(line.volunteer) } }
        else -> null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AdminShapes.row)
            .then(if (click != null) Modifier.clickable(onClick = click) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Initials(line.name, line.tone)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(line.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (line.plus > 0) Text("+${line.plus}", style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val rank = line.rank?.let { r -> billeterieRankName(VolunteerRank.entries.firstOrNull { it.name == r }) }
                if (rank != null) {
                    Text(
                        rank,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = toneColor(PersonTone.Volunteer),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(PersonTone.Volunteer.color.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                }
                Text(line.via, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (line.at != null) {
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = ok, modifier = Modifier.size(16.dp))
                    Text(billeterieEntryTime(line.at), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = ok)
                }
                if (line.repeat) {
                    Text(stringResource(Res.string.entries_repeat), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = toneColor(PersonTone.Temporary))
                }
            }
        }
    }
}

@Composable
private fun DateTile(day: LocalDate) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.width(50.dp).height(54.dp).clip(RoundedCornerShape(16.dp)).background(scheme.primary.copy(alpha = 0.12f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val dow = remember(day) { day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())).trimEnd('.').uppercase(Locale.getDefault()) }
        Text(dow, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = scheme.primary)
        Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DayHeader(day: LocalDate, title: String, sub: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        DateTile(day)
        Column(Modifier.weight(1f)) {
            Text(title.replaceFirstChar { it.titlecase(Locale.getDefault()) }, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ListCard(list: ListGroup, filtered: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val shown = 5
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp)).background(adminCardColor()).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row {
                list.names.take(3).forEachIndexed { i, n ->
                    Box(Modifier.offset(x = (-8 * i).dp)) { Initials(n, PersonTone.Temporary, size = 30) }
                }
            }
            Column(Modifier.weight(1f).offset(x = (-8 * (list.names.take(3).size - 1)).dp)) {
                Text(list.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(billeterieVenueLabel(list.venue), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = scheme.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${list.people}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                Text(
                    stringResource(if (list.people == 1) Res.string.entries_list_people_one else Res.string.entries_list_people),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        val more = if (filtered) 0 else (list.names.size - shown).coerceAtLeast(0)
        val names = list.names.take(if (filtered) list.names.size else shown).joinToString(", ")
        val moreText = if (more > 0) stringResource(Res.string.entries_and_more, more) else ""
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append(names)
                if (moreText.isNotEmpty()) {
                    append(" ")
                    withStyle(androidx.compose.ui.text.SpanStyle(color = scheme.primary, fontWeight = FontWeight.SemiBold)) { append(moreText) }
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface.copy(alpha = 0.85f),
        )
    }
}

@Composable
private fun NightHeader(night: PastNight, recorded: Boolean, open: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "nightChevron")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (open) adminCardColor() else Color.Transparent)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DateTile(night.day)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val dayName = remember(night.day) {
                night.day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())).replaceFirstChar { it.titlecase(Locale.getDefault()) }
            }
            Text(dayName, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (recorded && night.people > 0) {
                    Text(
                        if (night.people == 1) stringResource(Res.string.entries_count_one) else stringResource(Res.string.entries_count, night.people),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                }
                if (night.tempTotal > 0) {
                    Box(Modifier.width(90.dp).height(6.dp).clip(AdminShapes.pill).background(scheme.onSurface.copy(alpha = 0.08f))) {
                        Box(Modifier.fillMaxWidth(night.tempIn.toFloat() / night.tempTotal).fillMaxHeight().clip(AdminShapes.pill).background(ok))
                    }
                    Text(stringResource(Res.string.entries_temp_ratio, night.tempIn, night.tempTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = scheme.onSurfaceVariant)
                }
            }
        }
        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.rotate(if (adminMotionOn()) turn else if (open) 180f else 0f))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 10.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}
