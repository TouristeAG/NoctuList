package com.eventmanager.app.data.entries

import com.eventmanager.app.data.models.EntryRecord
import java.time.LocalDate

/**
 * An age of the entries history: how long entries are kept ([EntriesRetention]), and how old the
 * entries are that "Supprimer l'historique des entrées" removes.
 */
enum class EntriesAge(private val weeks: Long = 0, private val months: Long = 0) {
    WEEK_1(weeks = 1),
    MONTH_1(months = 1),
    MONTH_3(months = 3),
    MONTH_6(months = 6),
    YEAR_1(months = 12),
    YEAR_2(months = 24),
    YEAR_3(months = 36),
    YEAR_5(months = 60),
    YEAR_10(months = 120),
    ;

    /** The first night kept: every entry of a night before it is older than this age. */
    fun firstKeptDay(today: LocalDate): LocalDate = today.minusWeeks(weeks).minusMonths(months)

    companion object {
        /** The choices of "Conserver les entrées" (null = for ever). */
        val retentionChoices: List<EntriesAge?> = listOf(MONTH_1, MONTH_3, MONTH_6, YEAR_1, YEAR_2, YEAR_3, YEAR_5, YEAR_10, null)

        /** The steps of the delete slider, from "everything" (null) to the oldest. */
        val deleteSteps: List<EntriesAge?> = listOf(null) + entries

        /** The stored value of the retention setting: an age name, or [FOREVER]. */
        const val FOREVER = "FOREVER"

        fun parse(stored: String?): EntriesAge? = entries.firstOrNull { it.name == stored?.trim() }
    }
}

/**
 * The entries a delete of the history removes: with [age] null every entry up to tonight, else the
 * entries of the nights before [EntriesAge.firstKeptDay].
 */
fun entriesOlderThan(entries: List<EntryRecord>, age: EntriesAge?, today: LocalDate): List<EntryRecord> {
    if (age == null) return entries
    val firstKept = age.firstKeptDay(today).toString()
    return entries.filter { it.day < firstKept }
}

/**
 * The history of some people: their own passes and the companions recorded under their id
 * (a volunteer's friends, a guest's +1).
 */
fun entriesOfPeople(entries: List<EntryRecord>, personIds: Collection<String>): List<EntryRecord> {
    val ids = personIds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    if (ids.isEmpty()) return emptyList()
    return entries.filter { it.personId in ids }
}
