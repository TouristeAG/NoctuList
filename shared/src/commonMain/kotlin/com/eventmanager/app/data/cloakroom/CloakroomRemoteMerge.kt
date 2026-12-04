package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard

/** What to do with the local row after reading a remote cloakroom card document. */
sealed interface CloakroomRemoteMerge {
    data object Keep : CloakroomRemoteMerge
    data class Upsert(val card: CloakroomCard) : CloakroomRemoteMerge
    data object DeleteLocal : CloakroomRemoteMerge
}

/**
 * Merges a remote cloakroom card document into [local].
 *
 * The card group and the loss group are written apart and each one is taken only when its
 * remote timestamp is strictly newer. A document without `createdAt` only holds a loss written
 * on a number that was deleted meanwhile: it never creates a row, and it removes a local one.
 */
fun mergeRemoteCloakroomCard(local: CloakroomCard?, orgId: String, data: Map<String, Any?>): CloakroomRemoteMerge {
    if (!data.containsKey("createdAt")) {
        return if (local == null) CloakroomRemoteMerge.Keep else CloakroomRemoteMerge.DeleteLocal
    }
    val venueName = (data["venueName"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        ?: return CloakroomRemoteMerge.Keep
    val number = longOf(data["number"])
        ?.takeIf { it in 1L..CloakroomTransitions.MAX_NUMBER.toLong() }
        ?.toInt()
        ?: return CloakroomRemoteMerge.Keep

    if (local == null) {
        return CloakroomRemoteMerge.Upsert(
            CloakroomCard(
                firebaseOrgId = orgId,
                venueName = venueName,
                number = number,
                activeUid = stringOf(data["activeUid"]) ?: "",
                formerCardsJson = stringOf(data["formerCardsJson"]) ?: "[]",
                lostAt = longOf(data["lostAt"]) ?: 0L,
                lostComment = stringOf(data["lostComment"]) ?: "",
                createdAt = longOf(data["createdAt"]) ?: 0L,
                cardLastModified = longOf(data["cardLastModified"]) ?: 0L,
                lossLastModified = longOf(data["lossLastModified"]) ?: 0L,
            ),
        )
    }

    var merged = local
    var changed = false
    val remoteCardLastModified = longOf(data["cardLastModified"])
    if (remoteCardLastModified != null && remoteCardLastModified > local.cardLastModified) {
        merged = merged.copy(
            activeUid = stringOf(data["activeUid"]) ?: local.activeUid,
            formerCardsJson = stringOf(data["formerCardsJson"]) ?: local.formerCardsJson,
            createdAt = longOf(data["createdAt"]) ?: local.createdAt,
            cardLastModified = remoteCardLastModified,
        )
        changed = true
    }
    val remoteLossLastModified = longOf(data["lossLastModified"])
    if (remoteLossLastModified != null && remoteLossLastModified > local.lossLastModified) {
        merged = merged.copy(
            lostAt = longOf(data["lostAt"]) ?: local.lostAt,
            lostComment = stringOf(data["lostComment"]) ?: local.lostComment,
            lossLastModified = remoteLossLastModified,
        )
        changed = true
    }
    return if (changed) CloakroomRemoteMerge.Upsert(merged) else CloakroomRemoteMerge.Keep
}

/** Groups this device holds strictly newer than the remote document, to push back so the server converges. */
fun cloakroomGroupsToRepush(local: CloakroomCard?, data: Map<String, Any?>): CloakroomWriteParts? {
    if (local == null) return null
    // A leftover loss on a deleted number: pushing the card group back would recreate the number.
    if (!data.containsKey("createdAt")) return null
    val cardNewer = local.cardLastModified > (longOf(data["cardLastModified"]) ?: 0L)
    val lossNewer = local.lossLastModified > (longOf(data["lossLastModified"]) ?: 0L)
    return when {
        cardNewer && lossNewer -> CloakroomWriteParts.ALL
        cardNewer -> CloakroomWriteParts.CARD
        lossNewer -> CloakroomWriteParts.LOSS
        else -> null
    }
}

private fun stringOf(value: Any?): String? = when (value) {
    null -> null
    is String -> value
    else -> value.toString()
}

private fun longOf(value: Any?): Long? = when (value) {
    null -> null
    is Number -> value.toLong()
    is String -> value.trim().let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
    else -> null
}
