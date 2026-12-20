package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.runtime.Immutable
import com.eventmanager.app.onboarding.BoardColumn
import com.eventmanager.app.onboarding.OnboardingPerson

/**
 * The board's selection mode: off, or on with the cards picked by id. The mode stays on with nothing
 * picked; only leaving it (the close button, Escape, a bulk action) turns it off.
 */
@Immutable
data class BoardSelection(val active: Boolean, val ids: Set<String>) {
    /** « Sélectionner » on a card: the mode starts with that card. */
    fun start(id: String): BoardSelection = BoardSelection(true, setOf(id))

    /** A click on a card in the mode picks it or lets it go; outside the mode nothing changes. */
    fun toggle(id: String): BoardSelection =
        if (!active) this else copy(ids = if (id in ids) ids - id else ids + id)

    /** « Tout sélectionner » on a column: its cards join the selection, and the mode starts if it was off. */
    fun addAll(more: Collection<String>): BoardSelection = BoardSelection(true, ids + more)

    /** Drops the cards no longer on the active board ([activeIds]); the same value when none left. */
    fun pruned(activeIds: Set<String>): BoardSelection =
        if (ids.all { it in activeIds }) this else copy(ids = ids.filterTo(LinkedHashSet()) { it in activeIds })

    /** After a bulk action: the cards that could not be changed are selected again, in the mode. */
    fun withFailed(failed: Collection<String>): BoardSelection =
        if (failed.isEmpty()) this else BoardSelection(true, (if (active) ids else emptySet()) + failed)

    companion object {
        val NONE = BoardSelection(false, emptySet())
    }
}

/** The cards of [ids] in board order: column by column, then by position in the column. */
fun selectedInBoardOrder(ids: Set<String>, columns: List<BoardColumn>): List<OnboardingPerson> =
    if (ids.isEmpty()) emptyList() else columns.flatMap { column -> column.cards.filter { it.id in ids } }

/** What a drag that starts on [grabbed] carries: the whole selection when the card is in it, else the card alone. */
fun dragGroup(grabbed: OnboardingPerson, selection: BoardSelection, columns: List<BoardColumn>): List<OnboardingPerson> {
    if (!selection.active || grabbed.id !in selection.ids) return listOf(grabbed)
    val group = selectedInBoardOrder(selection.ids, columns)
    return if (group.any { it.id == grabbed.id }) group else listOf(grabbed)
}

/** The cards a « Déplacer » of the bar moves into [toColumnId]: those already shown there keep their place. */
fun bulkMovers(chosen: List<OnboardingPerson>, toColumnId: String, columns: List<BoardColumn>): List<OnboardingPerson> {
    val there = columns.firstOrNull { it.column.id == toColumnId }?.cards?.map { it.id }?.toSet().orEmpty()
    return chosen.filter { it.id !in there }
}
