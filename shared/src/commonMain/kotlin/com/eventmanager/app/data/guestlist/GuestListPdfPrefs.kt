package com.eventmanager.app.data.guestlist

import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfTheme
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfThemes
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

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
    /** "light", "dark" or the id of a custom theme. Replaces the old "dark" switch, read once for migration. */
    val themeId: String = GuestListPdfThemes.LIGHT_ID,
    /** At most 20, in creation order. */
    val customThemes: List<GuestListPdfTheme> = emptyList(),
    /** Association logo on the guest list and on the POS report, when the association has one. */
    val showLogo: Boolean = true,
    /** Second logo (partner association), guest list only; the image itself is a file on the device. */
    val showPartnerLogo: Boolean = false,
    val externals: List<GuestListExternalPerson> = emptyList(),
    /** 1, 2 or 3 columns of people in the PDF. */
    val columns: Int = 2,
    /** Shows each person's type (text, symbols, totals breakdown, grouping by type). */
    val showType: Boolean = true,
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
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
        val parsed = runCatching { json.decodeFromString(GuestListPdfPrefs.serializer(), raw) }.getOrNull()
            ?: GuestListPdfPrefs(
                customThemes = readableItems(root, "customThemes", GuestListPdfTheme.serializer()),
                externals = readableItems(root, "externals", GuestListExternalPerson.serializer()),
            )
        return sanitise(migrateDarkFlag(parsed, root))
    }

    /** Settings saved before themes existed: the old "PDF sombre" switch becomes the dark theme. */
    private fun migrateDarkFlag(prefs: GuestListPdfPrefs, root: JsonObject?): GuestListPdfPrefs {
        if (root == null || "themeId" in root) return prefs
        val dark = (root["dark"] as? JsonPrimitive)?.booleanOrNull == true
        return if (dark) prefs.copy(themeId = GuestListPdfThemes.DARK_ID) else prefs
    }

    /** Settings are unreadable but the people added by hand and the themes may still be: keep each one that decodes. */
    private fun <T> readableItems(root: JsonObject?, key: String, serializer: KSerializer<T>): List<T> {
        val array = root?.get(key) as? JsonArray ?: return emptyList()
        return array.mapNotNull { element -> runCatching { json.decodeFromJsonElement(serializer, element) }.getOrNull() }
    }

    /** Built-in ids and duplicates dropped, at most 20, colours repaired, names trimmed to 30 characters. */
    private fun sanitiseThemes(themes: List<GuestListPdfTheme>): List<GuestListPdfTheme> =
        themes.asSequence()
            .filter { it.id.isNotBlank() && !GuestListPdfThemes.isBuiltIn(it.id) }
            .distinctBy { it.id }
            .take(GuestListPdfThemes.MAX_CUSTOM_THEMES)
            .mapIndexed { index, theme ->
                val name = GuestListPdfThemes.cleanName(theme.name).ifEmpty { "#${index + 1}" }
                GuestListPdfThemes.repaired(theme).copy(name = name)
            }
            .toList()

    private fun sanitise(prefs: GuestListPdfPrefs): GuestListPdfPrefs {
        val themes = sanitiseThemes(prefs.customThemes)
        val themeId = prefs.themeId.takeIf { id -> GuestListPdfThemes.isBuiltIn(id) || themes.any { it.id == id } }
        return prefs.copy(
            blankLines = if (prefs.blankLines in allowedBlankLines) prefs.blankLines else 5,
            ranks = prefs.ranks.filter { it in rankNames }.toSet(),
            grouping = if (prefs.grouping in allowedGroupings) prefs.grouping else "ALPHABETICAL",
            columns = if (prefs.columns in 1..3) prefs.columns else 2,
            themeId = themeId ?: GuestListPdfThemes.LIGHT_ID,
            customThemes = themes,
            externals = prefs.externals.map { if (it.plusOnes < 0) it.copy(plusOnes = 0) else it },
        )
    }
}
