package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.runtime.Composable
import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.billetterie_banner_entered_tonight
import com.eventmanager.app.resources.billetterie_banner_unique_at
import com.eventmanager.app.resources.billetterie_banner_unique_at_friend
import com.eventmanager.app.resources.billetterie_banner_unique_at_friends
import org.jetbrains.compose.resources.stringResource

/**
 * A person's entry tonight as the fiche shows it: when, how many people came with that entry, and
 * whether it spent a single entry ("Entrée à 03:14 avec 2 ami·e·s").
 */
class FicheEntry(val at: Long, val people: Int, val unique: Boolean)

/** The person's last entry of night [day] in the record; what they brought along does not count. */
fun ficheEntryOf(entries: List<EntryRecord>, personId: String, day: String): FicheEntry? {
    if (personId.isBlank()) return null
    return entries.asSequence()
        .filter { it.day == day && it.personId == personId && it.kind != EntryKind.FRIEND }
        .maxByOrNull { it.at }
        ?.let { FicheEntry(it.at, it.people, it.reason == EntryReason.UNIQUE_ENTRY) }
}

/**
 * A +1 let in from the host's allowed +n: a [EntryKind.FRIEND] entry with no job. A friend let in
 * with a single entry keeps the job of that entry.
 */
val EntryRecord.isAllowancePlusOne: Boolean
    get() = kind == EntryKind.FRIEND && jobId == null

/** Times of the friends this person let in on night [day] with a single entry each, oldest first. */
fun ficheFriendsOf(entries: List<EntryRecord>, personId: String, day: String): List<Long> {
    if (personId.isBlank()) return emptyList()
    return entries.asSequence()
        .filter { it.day == day && it.personId == personId && it.kind == EntryKind.FRIEND && !it.isAllowancePlusOne }
        .map { it.at }
        .sorted()
        .toList()
}

/** How many +1 of their allowed +n this person let in on night [day]. */
fun plusOnesOf(entries: List<EntryRecord>, personId: String, day: String): Int {
    if (personId.isBlank()) return 0
    return entries.count { it.day == day && it.personId == personId && it.isAllowancePlusOne }
}

/**
 * What the +1 button does now: let in a +1 of the allowed +n, spend a single entry for one more
 * friend, or nothing. [allowed] is the person's +n (0 when their entry already brought its +n).
 */
enum class PlusOneMode { Allowance, UniqueEntry, None }

fun plusOneModeOf(allowed: Int, entered: Int, uniqueLeft: Int): PlusOneMode = when {
    entered < allowed -> PlusOneMode.Allowance
    uniqueLeft > 0 -> PlusOneMode.UniqueEntry
    else -> PlusOneMode.None
}

/**
 * Where a person stands on the fiche. A temporary guest follows their ticket; anyone else who came
 * in tonight is [FicheState.Entered] (the banner, never the swipe again: a second pass is a new scan).
 */
fun ficheStateOf(
    isTemporary: Boolean,
    temporaryValidated: Boolean,
    justValidated: Boolean,
    entered: Boolean,
    freeEntry: Boolean,
    uniqueLeft: Int,
): FicheState = when {
    isTemporary && (temporaryValidated || justValidated) -> if (justValidated) FicheState.JustValidated else FicheState.Used
    isTemporary -> FicheState.Pending
    entered -> FicheState.Entered
    freeEntry -> FicheState.Granted
    uniqueLeft > 0 -> FicheState.Unique
    else -> FicheState.Refused
}

/** "Entré·e à 03:14", or for a single entry "Entrée à 03:14 avec 2 ami·e·s". */
@Composable
fun ficheEnteredTitle(entry: FicheEntry): String {
    val time = billeterieEntryTime(entry.at)
    if (!entry.unique) return stringResource(Res.string.billetterie_banner_entered_tonight, time)
    val friends = (entry.people - 1).coerceAtLeast(0)
    return when (friends) {
        0 -> stringResource(Res.string.billetterie_banner_unique_at, time)
        1 -> stringResource(Res.string.billetterie_banner_unique_at_friend, time)
        else -> stringResource(Res.string.billetterie_banner_unique_at_friends, time, friends)
    }
}
