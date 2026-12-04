package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.nfc.NfcUid

object CloakroomTransitions {
    const val MAX_NUMBER = 9999
    const val MAX_BATCH = 1000
    private const val MAX_COMMENT = 200

    fun numbersToCreate(from: Int, to: Int, existing: Set<Int>): List<Int> {
        if (from > to) return emptyList()
        val low = from.coerceIn(1, MAX_NUMBER)
        val high = to.coerceIn(1, MAX_NUMBER)
        return (low..high).asSequence().filter { it !in existing }.take(MAX_BATCH).toList()
    }

    fun newNumber(orgId: String, venueName: String, number: Int, now: Long): CloakroomCard =
        CloakroomCard(
            firebaseOrgId = orgId,
            venueName = venueName.trim(),
            number = number,
            createdAt = now,
            cardLastModified = now,
        )

    fun assign(card: CloakroomCard, uid: String, now: Long): CloakroomCard {
        val newUid = NfcUid.normalize(uid)
        val former = card.formerCards.filterNot { NfcUid.matches(it.uid, newUid) }.toMutableList()
        val previous = card.state
        if (previous != CloakroomCardState.EMPTY && !NfcUid.matches(card.activeUid, newUid)) {
            val reason = if (previous == CloakroomCardState.LOST) CloakroomFormerReason.LOST else CloakroomFormerReason.REPLACED
            former += CloakroomFormerCard(card.activeUid, now, reason.name)
        }
        return card.copy(
            activeUid = newUid,
            formerCardsJson = CloakroomCardCodec.encodeFormer(former),
            lostAt = 0L,
            lostComment = "",
            cardLastModified = next(card.cardLastModified, now),
            lossLastModified = next(card.lossLastModified, now),
        )
    }

    fun declareLost(card: CloakroomCard, comment: String, now: Long): CloakroomCard? {
        if (card.state != CloakroomCardState.ACTIVE) return null
        return card.copy(
            lostAt = now,
            lostComment = comment.trim().take(MAX_COMMENT),
            lossLastModified = next(card.lossLastModified, now),
        )
    }

    fun cancelLoss(card: CloakroomCard, now: Long): CloakroomCard? {
        if (card.state != CloakroomCardState.LOST) return null
        return card.copy(
            lostAt = 0L,
            lostComment = "",
            lossLastModified = next(card.lossLastModified, now),
        )
    }

    fun withoutFormer(card: CloakroomCard, uid: String, now: Long): CloakroomCard {
        val kept = card.formerCards.filterNot { NfcUid.matches(it.uid, uid) }
        return card.copy(
            formerCardsJson = CloakroomCardCodec.encodeFormer(kept),
            cardLastModified = next(card.cardLastModified, now),
        )
    }

    /** The normalized UID when it has 4, 7 or 10 bytes of hex, else null. */
    fun parseManualUid(raw: String): String? {
        val uid = NfcUid.normalize(raw)
        if (uid.length != 8 && uid.length != 14 && uid.length != 20) return null
        return uid.takeIf { value -> value.all { it in '0'..'9' || it in 'A'..'F' } }
    }

    private fun next(previous: Long, now: Long): Long = maxOf(now, previous + 1)
}

sealed interface CloakroomAssignCheck {
    data object Ok : CloakroomAssignCheck
    data object Unchanged : CloakroomAssignCheck
    data class ActiveElsewhere(val owner: CloakroomCard) : CloakroomAssignCheck
    data class FormerOf(val owner: CloakroomCard) : CloakroomAssignCheck
}

fun checkCloakroomAssign(cards: List<CloakroomCard>, target: CloakroomCard, uid: String): CloakroomAssignCheck {
    if (NfcUid.matches(target.activeUid, uid)) return CloakroomAssignCheck.Unchanged
    fun isTarget(c: CloakroomCard) = c.firebaseOrgId == target.firebaseOrgId &&
        c.venueName == target.venueName && c.number == target.number
    cards.firstOrNull { !isTarget(it) && NfcUid.matches(it.activeUid, uid) }
        ?.let { return CloakroomAssignCheck.ActiveElsewhere(it) }
    cards.firstOrNull { c -> !isTarget(c) && c.formerCards.any { NfcUid.matches(it.uid, uid) } }
        ?.let { return CloakroomAssignCheck.FormerOf(it) }
    return CloakroomAssignCheck.Ok
}

sealed interface CloakroomLossTarget {
    data class Ok(val card: CloakroomCard) : CloakroomLossTarget
    data object NotANumber : CloakroomLossTarget
    data object UnknownNumber : CloakroomLossTarget
    data object NoCard : CloakroomLossTarget
    data object AlreadyLost : CloakroomLossTarget
}

fun findCloakroomLossTarget(venueCards: List<CloakroomCard>, numberText: String): CloakroomLossTarget {
    val text = numberText.trim()
    if (text.isEmpty() || !text.all { it in '0'..'9' }) return CloakroomLossTarget.NotANumber
    val number = text.toIntOrNull() ?: return CloakroomLossTarget.UnknownNumber
    val card = venueCards.firstOrNull { it.number == number } ?: return CloakroomLossTarget.UnknownNumber
    return when (card.state) {
        CloakroomCardState.EMPTY -> CloakroomLossTarget.NoCard
        CloakroomCardState.LOST -> CloakroomLossTarget.AlreadyLost
        CloakroomCardState.ACTIVE -> CloakroomLossTarget.Ok(card)
    }
}
