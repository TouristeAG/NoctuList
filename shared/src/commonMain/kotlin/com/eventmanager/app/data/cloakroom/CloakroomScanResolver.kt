package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.nfc.NfcUid

sealed interface CloakroomVerdict {
    data class Valid(val card: CloakroomCard) : CloakroomVerdict
    data class Lost(val card: CloakroomCard) : CloakroomVerdict
    data class Deactivated(val card: CloakroomCard, val former: CloakroomFormerCard) : CloakroomVerdict
    data class OtherVenue(val card: CloakroomCard) : CloakroomVerdict
    data object Unknown : CloakroomVerdict
    data object Ambiguous : CloakroomVerdict
}

/** Decides what a scanned NFC card is. A deactivated or lost card is never reported as valid. */
object CloakroomScanResolver {
    private const val SHORT_UID_LENGTH = 8

    /** A card with one of its stored UIDs; [former] is null when the UID is the active one. */
    private data class Candidate(val card: CloakroomCard, val storedUid: String, val former: CloakroomFormerCard?)

    fun resolve(cards: List<CloakroomCard>, orgId: String, venueName: String, scannedUid: String): CloakroomVerdict {
        val venue = venueName.trim()
        var candidates = cards.asSequence()
            .filter { it.firebaseOrgId == orgId }
            .flatMap { card ->
                val active = if (card.activeUid.isNotBlank()) listOf(Candidate(card, card.activeUid, null)) else emptyList()
                active + card.formerCards.map { Candidate(card, it.uid, it) }
            }
            .filter { NfcUid.matches(it.storedUid, scannedUid) }
            .toList()

        if (NfcUid.normalize(scannedUid).length > SHORT_UID_LENGTH) {
            val exact = candidates.filter { NfcUid.isExactMatch(it.storedUid, scannedUid) }
            if (exact.isNotEmpty()) candidates = exact
        }
        if (candidates.map { NfcUid.normalize(it.storedUid) }.distinct().size > 1) return CloakroomVerdict.Ambiguous

        fun Candidate.inVenue() = card.venueName.trim() == venue
        candidates.firstOrNull { it.former == null && it.inVenue() && it.card.state == CloakroomCardState.LOST }
            ?.let { return CloakroomVerdict.Lost(it.card) }
        candidates.firstOrNull { it.former == null && it.inVenue() && it.card.state == CloakroomCardState.ACTIVE }
            ?.let { return CloakroomVerdict.Valid(it.card) }
        candidates.firstOrNull { it.former != null && it.inVenue() }
            ?.let { return CloakroomVerdict.Deactivated(it.card, it.former!!) }
        candidates.firstOrNull { !it.inVenue() }
            ?.let { return CloakroomVerdict.OtherVenue(it.card) }
        return CloakroomVerdict.Unknown
    }
}
