package com.eventmanager.app.data.guestlist

import com.eventmanager.app.data.models.VolunteerRank
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Device-local settings of the guest list PDF creator (never synced). Title, dates and exclusions are not kept. */
@Serializable
data class GuestListPdfPrefs(
    val includeTemporary: Boolean = true,
    val includePermanent: Boolean = true,
    val includeVolunteers: Boolean = true,
    val ranks: Set<String> = setOf("NOVA", "GALAXIE", "ORION", "VETERAN", "SPECIAL"),
    val includeUniqueEntries: Boolean = false,
    val showUniqueCount: Boolean = true,
    val includePartial: Boolean = true,
    /** Empty = every venue. */
    val venueName: String = "",
    val periodMode: Boolean = false,
    val grouping: String = "ALPHABETICAL",
    val compact: Boolean = false,
    val checkboxes: Boolean = false,
    val blankLines: Int = 5,
    val topography: Boolean = true,
    val dark: Boolean = false,
    /** Association logo on the guest list and on the POS report, when the association has one. */
    val showLogo: Boolean = true,
    /** Second logo (partner association), guest list only; the image itself is a file on the device. */
    val showPartnerLogo: Boolean = false,
    val externals: List<GuestListExternalPerson> = emptyList(),
)

object GuestListPdfPrefsCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val allowedBlankLines = setOf(0, 5, 10, 20)
    private val allowedGroupings = setOf("ALPHABETICAL", "BY_TYPE")
    private val rankNames = VolunteerRank.entries.map { it.name }.toSet()

    fun encode(prefs: GuestListPdfPrefs): String = json.encodeToString(GuestListPdfPrefs.serializer(), prefs)

    fun decode(raw: String): GuestListPdfPrefs {
        if (raw.isBlank()) return GuestListPdfPrefs()
        val parsed = runCatching { json.decodeFromString(GuestListPdfPrefs.serializer(), raw) }.getOrNull()
        return sanitise(parsed ?: GuestListPdfPrefs(externals = readableExternals(raw)))
    }

    /** Settings are unreadable but the manually added people may still be: keep each one that decodes. */
    private fun readableExternals(raw: String): List<GuestListExternalPerson> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return emptyList()
        val array = root["externals"] as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement(GuestListExternalPerson.serializer(), element) }.getOrNull()
        }
    }

    private fun sanitise(prefs: GuestListPdfPrefs): GuestListPdfPrefs = prefs.copy(
        blankLines = if (prefs.blankLines in allowedBlankLines) prefs.blankLines else 5,
        ranks = prefs.ranks.filter { it in rankNames }.toSet(),
        grouping = if (prefs.grouping in allowedGroupings) prefs.grouping else "ALPHABETICAL",
        externals = prefs.externals.map { if (it.plusOnes < 0) it.copy(plusOnes = 0) else it },
    )
}
