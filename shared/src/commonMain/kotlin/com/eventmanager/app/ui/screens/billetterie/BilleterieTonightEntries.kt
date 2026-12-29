package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.entries.entryPersonId
import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.components.admin.positiveColor
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.ZoneId

/*
 * The Billetterie homes read the entries record (Firebase only): "Ce soir" with who is in out of
 * who is on the list, and the last entries of the night. Sheets orgs have no record and keep the
 * old figures.
 */

/**
 * Tonight from the record, every figure in people: [people] came in out of [onList] expected (each list
 * row with its allowed companions). Each row is one person of its category; its companions (+n, a
 * volunteer's friends) are the +1. A side is never shown above its total: walk-ins raise the total.
 */
data class BilleterieEntriesFigures(
    val people: Int,
    val onList: Int,
    val volunteersIn: Int,
    val volunteers: Int,
    val permanentIn: Int,
    val permanent: Int,
    val temporaryIn: Int,
    val temporary: Int,
    val plusOneIn: Int = 0,
    val plusOne: Int = 0,
    /** The +n written on the list; 0 means no +1 was planned, so the +1 tile shows only who came. */
    val plusOnePlanned: Int = 0,
)

/** Entries of tonight's night key, newest first. */
fun billeterieEntriesOfTonight(entries: List<EntryRecord>, today: LocalDate): List<EntryRecord> {
    val day = today.toString()
    return entries.filter { it.day == day }.sortedByDescending { it.at }
}

/** Person ids with an entry tonight; what a volunteer brought along does not count as their own entry. */
fun billeterieEnteredIds(tonightEntries: List<EntryRecord>): Set<String> =
    tonightEntries.asSequence().filter { it.kind != EntryKind.FRIEND }.map { it.personId }.toSet()

/** The person ids of tonight's list, to keep only the entries of a chosen venue. */
fun billeterieListPersonIds(guests: List<Guest>, zone: ZoneId, today: LocalDate): Set<String> =
    guests.asSequence()
        .filter { !it.isTemporaryGuest || it.isTonightTemporary(zone, today) }
        .map { entryPersonId(it, null) }
        .filter { it.isNotBlank() }
        .toSet()

/**
 * [guests] is the list shown (one venue or all). [onlyListed] keeps only the entries of people on
 * that list (a venue is chosen); otherwise every pass of the night counts. Everything is counted in
 * people: a list row expects itself in its category and its +n as +1; an entry brings its main person
 * and its other people as +1, and the friends a volunteer brings are +1 too. A second pass (repeat) adds nobody.
 */
fun billeterieEntriesFigures(
    guests: List<Guest>,
    tonightEntries: List<EntryRecord>,
    zone: ZoneId,
    today: LocalDate,
    onlyListed: Boolean = false,
): BilleterieEntriesFigures {
    var volunteers = 0
    var permanent = 0
    var temporary = 0
    var plusOne = 0
    val listed = mutableSetOf<String>()
    val validatedTemporaries = mutableListOf<Pair<String, Int>>()
    guests.forEach { g ->
        if (g.isTemporaryGuest && !g.isTonightTemporary(zone, today)) return@forEach
        val id = entryPersonId(g, null)
        if (id.isNotBlank()) listed += id
        val companions = g.invitations.coerceAtLeast(0)
        plusOne += companions
        when {
            g.isTemporaryGuest -> {
                temporary += 1
                if (g.temporaryEntryValidated) validatedTemporaries += id to companions
            }
            g.isVolunteerBenefit -> volunteers += 1
            else -> permanent += 1
        }
    }
    var volunteersIn = 0
    var permanentIn = 0
    var temporaryIn = 0
    var plusOneIn = 0
    val passes = tonightEntries.filter { !it.repeat && (!onlyListed || it.personId in listed) }
    passes.forEach { e ->
        val n = e.people.coerceAtLeast(1)
        when (e.kind) {
            EntryKind.VOLUNTEER, EntryKind.VOLUNTEER_GUEST -> volunteersIn += 1
            EntryKind.PERMANENT_GUEST -> permanentIn += 1
            EntryKind.TEMPORARY_GUEST -> temporaryIn += 1
            EntryKind.FRIEND -> plusOneIn += 1
        }
        plusOneIn += n - 1
    }
    // Temporaries validated by an old app version have no entry: they still came in, with their +n.
    val recordedTemporaries = passes.asSequence().filter { it.kind == EntryKind.TEMPORARY_GUEST }.map { it.personId }.toSet()
    validatedTemporaries.forEach { (id, companions) ->
        if (id !in recordedTemporaries) {
            temporaryIn += 1
            plusOneIn += companions
        }
    }
    val people = volunteersIn + permanentIn + temporaryIn + plusOneIn
    val volunteersShown = maxOf(volunteers, volunteersIn)
    val permanentShown = maxOf(permanent, permanentIn)
    val temporaryShown = maxOf(temporary, temporaryIn)
    val plusOneShown = maxOf(plusOne, plusOneIn)
    return BilleterieEntriesFigures(
        people = people,
        // The sum of the four groups as shown, so the total always matches them.
        onList = volunteersShown + permanentShown + temporaryShown + plusOneShown,
        volunteersIn = volunteersIn,
        volunteers = volunteersShown,
        permanentIn = permanentIn,
        permanent = permanentShown,
        temporaryIn = temporaryIn,
        temporary = temporaryShown,
        plusOneIn = plusOneIn,
        plusOne = plusOneShown,
        plusOnePlanned = plusOne,
    )
}

/** The dot of an entry row, the colour of its list category. */
fun billeterieEntryDotColor(kind: EntryKind): Color = when (kind) {
    EntryKind.VOLUNTEER, EntryKind.VOLUNTEER_GUEST -> BilleterieDotColors.Volunteer
    EntryKind.PERMANENT_GUEST -> BilleterieDotColors.Permanent
    EntryKind.TEMPORARY_GUEST -> BilleterieDotColors.Temporary
    EntryKind.FRIEND -> BilleterieDotColors.PlusOne
}

@Composable
private fun EntriesTitle(title: String, trailing: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.invoke()
    }
}

/**
 * "Aujourd'hui": N people in (+1 included), a bar in four colours (each part filled by who of
 * that group is in), then the four groups as "x / y" (two lines of two when narrow). The +1 tile
 * has no total when the list planned no +n.
 */
@Composable
fun BilleterieTonightEntriesCard(figures: BilleterieEntriesFigures, size: HomeSize, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    val phone = size == HomeSize.Phone
    Column(
        modifier.billeterieHomeCard(if (phone) 22 else 24).padding(horizontal = if (phone) 18.dp else 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        EntriesTitle(stringResource(Res.string.billetterie_tonight))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RollingNumber(
                figures.people,
                style = com.eventmanager.app.ui.theme.scaledDisplay(if (phone) 44.sp else 56.sp).copy(letterSpacing = (-1).sp),
                color = if (figures.people > 0) ok else scheme.onSurface,
            )
            Text(
                stringResource(if (figures.people == 1) Res.string.billetterie_people_in_one else Res.string.billetterie_people_in),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = if (phone) 6.dp else 9.dp),
            )
        }
        val parts = listOf(
            Triple(figures.volunteersIn, figures.volunteers, BilleterieDotColors.Volunteer),
            Triple(figures.permanentIn, figures.permanent, BilleterieDotColors.Permanent),
            Triple(figures.temporaryIn, figures.temporary, BilleterieDotColors.Temporary),
            Triple(figures.plusOneIn, figures.plusOne, BilleterieDotColors.PlusOne),
        )
        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(8.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (figures.onList == 0) {
                Box(Modifier.fillMaxSize().background(scheme.outlineVariant.copy(alpha = 0.4f)))
            } else {
                parts.filter { it.second > 0 }.forEach { (inside, total, color) ->
                    val p = animatedProgress((inside.toFloat() / total).coerceIn(0f, 1f))
                    Box(Modifier.weight(total.toFloat()).fillMaxHeight().background(color.copy(alpha = 0.28f))) {
                        Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(color))
                    }
                }
            }
        }
        val gap = if (phone) 8.dp else 10.dp
        val tiles: List<@Composable (Modifier) -> Unit> = listOf(
            { m -> EntriesFigure(figures.volunteersIn, figures.volunteers, stringResource(Res.string.billetterie_filter_volunteers), BilleterieDotColors.Volunteer, phone, m) },
            { m -> EntriesFigure(figures.permanentIn, figures.permanent, stringResource(Res.string.billetterie_filter_permanent), BilleterieDotColors.Permanent, phone, m) },
            { m -> EntriesFigure(figures.temporaryIn, figures.temporary, stringResource(Res.string.billetterie_filter_temporary), BilleterieDotColors.Temporary, phone, m) },
            { m -> EntriesFigure(figures.plusOneIn, figures.plusOne.takeIf { figures.plusOnePlanned > 0 }, stringResource(Res.string.stats_entries_plus_one), BilleterieDotColors.PlusOne, phone, m) },
        )
        // Four tiles on one line when they have room for their names, else two lines of two.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val perLine = if (!phone && maxWidth >= 520.dp) 4 else 2
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                tiles.chunked(perLine).forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        line.forEach { tile -> tile(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntriesFigure(inside: Int, total: Int?, label: String, dot: Color, phone: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(billeterieHomeTileColor()).padding(horizontal = if (phone) 12.dp else 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$inside", style = if (phone) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (inside > 0) positiveColor() else scheme.onSurface)
            if (total != null) Text(" / $total", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 2.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(dot))
            Text(label, style = if (phone) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One pass at the door: dot of its category, full name, its companions, the time. */
@Composable
fun BilleterieEntryRow(entry: EntryRecord, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val name = entry.personName.trim().ifBlank { "?" }
    val shown = when {
        entry.isAllowancePlusOne -> stringResource(Res.string.billetterie_entry_plus_one_of, name)
        entry.kind == EntryKind.FRIEND -> stringResource(Res.string.billetterie_entry_friend_of, name)
        else -> name
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(billeterieHomeTileColor()).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(billeterieEntryDotColor(entry.kind)))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(shown, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (entry.kind != EntryKind.FRIEND && entry.people > 1) {
                Text("+${entry.people - 1}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Text(billeterieEntryTime(entry.at), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

/**
 * "Dernières entrées": the last [limit] passes of the night, newest first, and "Tout voir" for all of
 * them in a window (a sheet on phones). [tonightEntries] is already newest first.
 */
@Composable
fun BilleterieLastEntriesCard(tonightEntries: List<EntryRecord>, size: HomeSize, modifier: Modifier = Modifier, limit: Int = 3) {
    val scheme = MaterialTheme.colorScheme
    var showAll by rememberSaveable { mutableStateOf(false) }
    val phone = size == HomeSize.Phone
    Column(
        modifier.billeterieHomeCard(if (phone) 22 else 24).padding(horizontal = if (phone) 18.dp else 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        EntriesTitle(stringResource(Res.string.billetterie_last_entries)) {
            if (tonightEntries.isNotEmpty()) {
                Text(
                    stringResource(Res.string.profile_see_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showAll = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        if (tonightEntries.isEmpty()) {
            EntriesEmpty(stringResource(Res.string.billetterie_no_entries_tonight))
        } else {
            // The phone page scrolls already and shows a few rows; the wide panels have a bounded height.
            val rows = if (phone) Modifier else Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
            Column(rows, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tonightEntries.take(limit).forEach { BilleterieEntryRow(it) }
            }
        }
    }
    if (showAll) {
        BilleterieAllEntriesDialog(tonightEntries, onDismiss = { showAll = false })
    }
}

@Composable
private fun EntriesEmpty(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
    }
}

/** All of tonight's entries, newest first. */
@Composable
fun BilleterieAllEntriesDialog(tonightEntries: List<EntryRecord>, onDismiss: () -> Unit) {
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.billetterie_entries_tonight_title),
        maxWidth = 520.dp,
    ) {
        if (tonightEntries.isEmpty()) {
            Text(stringResource(Res.string.billetterie_no_entries_tonight), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tonightEntries.forEach { BilleterieEntryRow(it) }
            }
        }
    }
}

/** The phone's special accesses of tonight: one chip "Name · n" per access. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BilleterieAccessChipsCard(accesses: List<BilleterieTonightAccess>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.billeterieHomeCard(22).padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EntriesTitle(stringResource(Res.string.billetterie_accesses_tonight))
        if (accesses.isEmpty()) {
            EntriesEmpty(stringResource(Res.string.billetterie_no_accesses_tonight))
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accesses.forEach { a ->
                    Box(
                        Modifier.height(34.dp).clip(RoundedCornerShape(50)).background(scheme.primaryContainer).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${a.access.name} · ${a.people}", style = MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
