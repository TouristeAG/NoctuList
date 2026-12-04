package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.nfc.NfcUid
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class CloakroomInventoryAnomaly(val uid: String, val kind: String, val number: Int? = null, val at: Long)

@Serializable
data class CloakroomInventory(
    val orgId: String,
    val venueName: String,
    val scanned: Set<Int> = emptySet(),
    val anomalies: List<CloakroomInventoryAnomaly> = emptyList(),
)

data class CloakroomInventorySummary(
    val expected: Int,
    val scanned: Int,
    val missing: List<Int>,
    val lost: List<Int>,
    val empty: List<Int>,
)

object CloakroomInventoryCalc {
    private val json = Json { ignoreUnknownKeys = true }

    fun record(inventory: CloakroomInventory, verdict: CloakroomVerdict, uid: String, now: Long): CloakroomInventory {
        if (verdict is CloakroomVerdict.Valid) {
            return inventory.copy(scanned = inventory.scanned + verdict.card.number)
        }
        val normalized = NfcUid.normalize(uid)
        if (inventory.anomalies.any { it.uid == normalized }) return inventory
        val (kind, number) = when (verdict) {
            is CloakroomVerdict.Lost -> "LOST" to verdict.card.number
            is CloakroomVerdict.Deactivated -> "DEACTIVATED" to verdict.card.number
            is CloakroomVerdict.OtherVenue -> "OTHER_VENUE" to verdict.card.number
            CloakroomVerdict.Unknown -> "UNKNOWN" to null
            CloakroomVerdict.Ambiguous -> "AMBIGUOUS" to null
            is CloakroomVerdict.Valid -> return inventory
        }
        return inventory.copy(anomalies = inventory.anomalies + CloakroomInventoryAnomaly(normalized, kind, number, now))
    }

    fun summary(inventory: CloakroomInventory, venueCards: List<CloakroomCard>): CloakroomInventorySummary {
        val active = venueCards.filter { it.state == CloakroomCardState.ACTIVE }.map { it.number }
        return CloakroomInventorySummary(
            expected = active.size,
            scanned = active.count { it in inventory.scanned },
            missing = active.filter { it !in inventory.scanned }.sorted(),
            lost = venueCards.filter { it.state == CloakroomCardState.LOST }.map { it.number }.sorted(),
            empty = venueCards.filter { it.state == CloakroomCardState.EMPTY }.map { it.number }.sorted(),
        )
    }

    fun encode(inventory: CloakroomInventory): String =
        json.encodeToString(CloakroomInventory.serializer(), inventory)

    fun decode(json: String): CloakroomInventory? {
        if (json.isBlank()) return null
        return runCatching { this.json.decodeFromString(CloakroomInventory.serializer(), json) }.getOrNull()
    }
}
