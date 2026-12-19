package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.portal.PortalGrantResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What « Créer à la main » leaves behind, held above the fiche so a closed fiche loses nothing: the portal
 * access result to show once (its one-time password), and the cards whose volunteer was saved but which could
 * not be marked. Cleared on organisation switch, logout and when the admin area is left. Never logged.
 */
class CardCreationOutcomes {
    /** Every access result not shown yet, oldest first: a second creation never overwrites the first result. */
    private var pending: List<Pair<Volunteer, PortalGrantResult>> = emptyList()

    private val _grant = MutableStateFlow<Pair<Volunteer, PortalGrantResult>?>(null)

    /** The access result to show now (the oldest held), with the volunteer it belongs to. */
    val grant: StateFlow<Pair<Volunteer, PortalGrantResult>?> = _grant.asStateFlow()

    private val _unlinked = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Card id to the id of the volunteer saved for it, while the card is not marked. */
    val unlinked: StateFlow<Map<String, String>> = _unlinked.asStateFlow()

    /** Bumped by [clear]: a result that started before it is dropped. */
    @Volatile
    var generation: Int = 0
        private set

    /**
     * The outcome of one « Créer à la main » that started at [startedAt] ([generation] then). [asked] is the
     * volunteer as typed, [saved] the one stored (null when nothing was saved), [grant] the access result when an
     * access was asked.
     */
    @Synchronized
    fun record(startedAt: Int, personId: String, asked: Volunteer, saved: Volunteer?, marked: Boolean, grant: PortalGrantResult?) {
        if (startedAt != generation) return
        if (grant != null) {
            pending = pending + ((saved ?: asked) to grant)
            _grant.value = pending.first()
        }
        _unlinked.value = when {
            saved != null && !marked -> _unlinked.value + (personId to saved.id)
            marked -> _unlinked.value - personId
            else -> _unlinked.value
        }
    }

    /** The result shown was seen: the next one held, if any, comes. */
    @Synchronized
    fun consumeGrant() {
        pending = pending.drop(1)
        _grant.value = pending.firstOrNull()
    }

    /** The card was linked, or became active: its line goes. */
    fun forget(personId: String) {
        _unlinked.value = _unlinked.value - personId
    }

    @Synchronized
    fun clear() {
        generation++
        pending = emptyList()
        _grant.value = null
        _unlinked.value = emptyMap()
    }

    companion object {
        /** `createVolunteerFromCard`'s code when its guards refused before anything was saved. */
        const val REFUSED = "CARD_REFUSED"
    }
}
