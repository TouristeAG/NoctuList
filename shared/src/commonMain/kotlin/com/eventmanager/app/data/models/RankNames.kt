package com.eventmanager.app.data.models

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Names an association gives to the ranks and to the automatic benefit system. A blank field
 * means "keep the built-in name". Only what people read changes: the code, the database and the
 * Google Sheets "Rank" column keep [VolunteerRank].
 */
@Serializable
data class CustomRankNames(
    val nova: String = "",
    val galaxie: String = "",
    val orion: String = "",
    val veteran: String = "",
    val special: String = "",
    val stellar: String = "",
) {
    fun normalized(): CustomRankNames = CustomRankNames(
        nova = clean(nova),
        galaxie = clean(galaxie),
        orion = clean(orion),
        veteran = clean(veteran),
        special = clean(special),
        stellar = clean(stellar),
    )

    val isDefault: Boolean get() = normalized() == CustomRankNames()

    companion object {
        const val MAX_LENGTH = 24
        private val json = Json { ignoreUnknownKeys = true }

        private fun clean(raw: String): String =
            raw.trim().replace(Regex("\\s+"), " ").take(MAX_LENGTH)

        fun encode(names: CustomRankNames): String {
            val normalized = names.normalized()
            return if (normalized.isDefault) "" else json.encodeToString(serializer(), normalized)
        }

        fun decode(raw: String): CustomRankNames {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return CustomRankNames()
            return runCatching { json.decodeFromString(serializer(), trimmed).normalized() }
                .getOrDefault(CustomRankNames())
        }
    }
}

/**
 * The names in use on this device, shared by every screen and by the documents the app writes.
 * [custom] is Compose state: a screen that reads a name is redrawn when an admin changes it or
 * when the change arrives from another device.
 */
object RankNames {
    var custom: CustomRankNames by mutableStateOf(CustomRankNames())
        private set

    fun publish(names: CustomRankNames) {
        val normalized = names.normalized()
        if (normalized != custom) custom = normalized
    }

    /** The association's name for [rank], or null when it kept the built-in one. */
    fun customOrNull(rank: VolunteerRank?): String? = when (rank) {
        VolunteerRank.NOVA -> custom.nova
        VolunteerRank.GALAXIE -> custom.galaxie
        VolunteerRank.ORION -> custom.orion
        VolunteerRank.VETERAN -> custom.veteran
        VolunteerRank.SPECIAL -> custom.special
        VolunteerRank.ETOILE, null -> ""
    }.ifBlank { null }

    /** The association's name for [rank], or [builtIn] when it kept the built-in one. */
    fun display(rank: VolunteerRank?, builtIn: String): String = customOrNull(rank) ?: builtIn

    /** Same as [display], for a rank known only by its enum name (stored preferences, statistics keys). */
    fun displayByKey(rankKey: String, builtIn: String): String =
        display(VolunteerRank.entries.firstOrNull { it.name == rankKey }, builtIn)

    private val token = Regex("\\{(nova|galaxie|orion|veteran|special|stellar)\\|([^}]*)\\}")

    /** The text with every placeholder replaced by its built-in wording, whatever the association chose. */
    fun builtInOf(text: String): String = token.replace(text) { it.groupValues[2] }

    /**
     * Fills the rank placeholders of a translated text. A placeholder is written
     * `{orion|Orion}`: the key, then the built-in wording of that language, which is used as is
     * when the association did not rename that rank.
     */
    fun applyTo(text: String): String {
        if (!text.contains('{')) return text
        val names = custom
        return token.replace(text) { match ->
            val chosen = when (match.groupValues[1]) {
                "nova" -> names.nova
                "galaxie" -> names.galaxie
                "orion" -> names.orion
                "veteran" -> names.veteran
                "special" -> names.special
                else -> names.stellar
            }
            chosen.ifBlank { match.groupValues[2] }
        }
    }
}
