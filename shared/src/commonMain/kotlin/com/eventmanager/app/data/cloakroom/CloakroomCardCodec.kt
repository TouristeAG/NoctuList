package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

enum class CloakroomCardState { EMPTY, ACTIVE, LOST }

enum class CloakroomFormerReason { REPLACED, LOST }

/** A card that used to be bound to a number. [reason] is a [CloakroomFormerReason] name, kept as text so unknown values never break decoding. */
@Serializable
data class CloakroomFormerCard(val uid: String, val deactivatedAt: Long, val reason: String)

val CloakroomCard.state: CloakroomCardState
    get() = when {
        activeUid.isBlank() -> CloakroomCardState.EMPTY
        lostAt > 0L -> CloakroomCardState.LOST
        else -> CloakroomCardState.ACTIVE
    }

val CloakroomCard.formerCards: List<CloakroomFormerCard>
    get() = CloakroomCardCodec.decodeFormer(formerCardsJson)

/** Which group of fields a Firestore write carries. Card and loss fields are written apart so they merge independently. */
enum class CloakroomWriteParts { ALL, CARD, LOSS }

object CloakroomCardCodec {
    const val COLLECTION = "cloakroomCards"

    private val json = Json { ignoreUnknownKeys = true }
    private val formerSerializer = ListSerializer(CloakroomFormerCard.serializer())

    fun documentId(venueName: String, number: Int): String = "${venueName.trim()}__$number"

    fun decodeFormer(json: String): List<CloakroomFormerCard> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return emptyList()
        return runCatching { this.json.decodeFromString(formerSerializer, trimmed) }
            .getOrElse { emptyList() }
    }

    fun encodeFormer(cards: List<CloakroomFormerCard>): String =
        json.encodeToString(formerSerializer, cards)

    fun toMap(card: CloakroomCard, parts: CloakroomWriteParts): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>(
            "venueName" to card.venueName,
            "number" to card.number,
        )
        if (parts == CloakroomWriteParts.ALL || parts == CloakroomWriteParts.CARD) {
            map["activeUid"] = card.activeUid
            map["formerCardsJson"] = card.formerCardsJson
            map["createdAt"] = card.createdAt
            map["cardLastModified"] = card.cardLastModified
        }
        if (parts == CloakroomWriteParts.ALL || parts == CloakroomWriteParts.LOSS) {
            map["lostAt"] = card.lostAt
            map["lostComment"] = card.lostComment
            map["lossLastModified"] = card.lossLastModified
        }
        return map
    }
}
