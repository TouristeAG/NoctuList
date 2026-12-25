package com.eventmanager.app.ui.components

import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.StringResource

/**
 * One emoji of the picker.
 * [searchText] holds the English name and keywords, then the keywords of the app language, folded for search.
 * [tones] holds the five skin tone variants (light to dark), or is empty when the emoji has none.
 */
internal class EmojiEntry(
    val emoji: String,
    val searchText: String,
    val tones: List<String> = emptyList()
) {
    /** [tone] is 0 for the default yellow, 1..5 for light to dark. */
    fun withTone(tone: Int): String = if (tone in 1..5 && tones.size == 5) tones[tone - 1] else emoji
}

/** A titled block of emojis; the title is null for plain Unicode groups. */
internal class EmojiSection(val title: StringResource?, val emojis: List<EmojiEntry>)

/** [icon] may be a NoctuList pack token; [searchable] is false for tabs that only repeat other emojis. */
internal class EmojiCategory(
    val icon: String,
    val label: StringResource,
    val sections: List<EmojiSection>,
    val searchable: Boolean = true,
) {
    val emojis: List<EmojiEntry> get() = sections.flatMap { it.emojis }
}

/** Emojis most useful for an event venue, shown first in the picker. Each emoji appears once. */
private val selectionSections = listOf(
    Res.string.emoji_section_bar to listOf(
        "🍺", "🍻", "🍷", "🥂", "🍾", "🍸", "🍹", "🍶", "🥃", "🧉",
        "🥤", "🧃", "🧋", "🥛", "☕", "🍵", "🫖", "🧊", "💧", "🚰",
        "🍋", "🍊", "🍓", "🍒", "🥥", "🍍"
    ),
    Res.string.emoji_section_food to listOf(
        "🍕", "🍔", "🌭", "🍟", "🌮", "🌯", "🥙", "🥪", "🥗", "🍝",
        "🍜", "🍣", "🥡", "🥨", "🥐", "🥜", "🍿", "🍰", "🧁", "🍩",
        "🍪", "🍫", "🍬", "🍭", "🍦", "🍽️"
    ),
    Res.string.emoji_section_entry to listOf(
        "🎫", "🎟️", "🎪", "🎭", "🎤", "🎧", "🎵", "🎶", "🎸", "🥁",
        "🎹", "🎉", "🎊", "🌙", "⭐", "🌟", "🔞", "🆓", "📛", "🔖",
        "🎗️"
    ),
    Res.string.emoji_section_cloakroom to listOf(
        "🧥", "🥼", "👔", "🧣", "🧤", "🧢", "👒", "🎩", "👜", "👛",
        "🎒", "💼", "🧳", "☂️", "🌂", "🛍️", "🏷️", "🔑"
    ),
    Res.string.emoji_section_merch to listOf(
        "👕", "🎽", "👚", "👟", "🧦", "🕶️", "💿", "📀", "🖼️", "🪧",
        "🧸", "🎁"
    ),
    Res.string.emoji_section_services to listOf(
        "💰", "💵", "💶", "💳", "🪙", "🧾", "🛒", "♻️", "🔋", "🔌",
        "📱", "🚕", "🅿️", "🚻", "🔒", "🧻"
    )
)

/** Tab icon and label for each group of files/emoji/emoji.tsv, in file order. */
private val groupTabs = mapOf(
    "SMILEYS" to ("😀" to Res.string.emoji_category_smileys),
    "PEOPLE" to ("🧑" to Res.string.emoji_category_people),
    "ANIMALS" to ("🐻" to Res.string.emoji_category_animals),
    "FOOD" to ("🍔" to Res.string.emoji_category_food),
    "TRAVEL" to ("🚗" to Res.string.emoji_category_travel),
    "ACTIVITIES" to ("⚽" to Res.string.emoji_category_activities),
    "OBJECTS" to ("💡" to Res.string.emoji_category_objects),
    "SYMBOLS" to ("❤️" to Res.string.emoji_category_symbols),
    "FLAGS" to ("🏳️" to Res.string.emoji_category_flags)
)

internal class EmojiCatalog(val categories: List<EmojiCategory>) {
    private val all: List<EmojiEntry> = categories.filter { it.searchable }.flatMap { it.emojis }

    /**
     * Every word of the query must start a word of the emoji's keywords (accents ignored).
     * Chinese terms match anywhere. Emojis where a term is a whole keyword word come first.
     */
    fun search(query: String): List<EmojiEntry> {
        val terms = foldForSearch(query).split(wordSeparator).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        return all.mapNotNull { entry ->
            val words = entry.searchText.split(wordSeparator)
            var exact = 0
            val matches = terms.all { term ->
                when {
                    words.any { it == term } -> { exact++; true }
                    words.any { it.startsWith(term) } -> true
                    term.any { it in '㐀'..'鿿' } -> entry.searchText.contains(term)
                    else -> false
                }
            }
            if (matches) entry to exact else null
        }.sortedByDescending { it.second }.map { it.first }
    }
}

private val wordSeparator = Regex("[^\\p{L}\\p{M}\\p{N}]+")

private val accentFolds: Map<Char, Char> = buildMap {
    fun add(from: String, to: Char) = from.forEach { put(it, to) }
    add("àáâãäåā", 'a'); add("çćč", 'c'); add("èéêëēę", 'e'); add("ìíîïī", 'i')
    add("ñń", 'n'); add("òóôõöøō", 'o'); add("ùúûüū", 'u'); add("ýÿ", 'y'); add("śš", 's'); add("źżž", 'z')
}

internal fun foldForSearch(text: String): String =
    text.lowercase().map { accentFolds[it] ?: it }.joinToString("").replace("œ", "oe").replace("æ", "ae")

/** Keyword file for the app language, or null when English names are enough. */
internal fun emojiKeywordFile(languageTag: String): String? {
    val tag = languageTag.lowercase().replace('_', '-')
    return when {
        tag.startsWith("zh") ->
            if (listOf("tw", "hk", "mo", "hant").any { tag.contains(it) }) "keywords-zh-Hant.tsv" else "keywords-zh-Hans.tsv"
        tag.startsWith("fr") || tag.startsWith("la") -> "keywords-fr.tsv"
        tag.startsWith("es") -> "keywords-es.tsv"
        tag.startsWith("hi") -> "keywords-hi.tsv"
        else -> null
    }
}

/**
 * Builds the catalog from files/emoji/emoji.tsv ("#GROUP" lines, then "emoji<TAB>english<TAB>tones")
 * and an optional keyword file ("emoji<TAB>keywords").
 */
internal fun parseEmojiCatalog(emojiTsv: String, keywordsTsv: String?): EmojiCatalog {
    val localKeywords = keywordsTsv.orEmpty().lineSequence().mapNotNull { line ->
        val tab = line.indexOf('\t')
        if (tab <= 0) null else line.substring(0, tab) to line.substring(tab + 1)
    }.toMap()

    val groups = mutableListOf<Pair<String, MutableList<EmojiEntry>>>()
    emojiTsv.lineSequence().forEach { line ->
        when {
            // Group headers have no tab; the keycap emoji "#️⃣" also starts with "#".
            line.startsWith("#") && '\t' !in line -> groups += line.substring(1).trim() to mutableListOf()
            line.isNotBlank() && groups.isNotEmpty() -> {
                val parts = line.split('\t')
                val emoji = parts[0]
                val english = parts.getOrElse(1) { "" }
                val tones = parts.getOrElse(2) { "" }.split(' ').filter { it.isNotEmpty() }
                val search = foldForSearch(listOfNotNull(english, localKeywords[emoji]).joinToString(" | "))
                groups.last().second += EmojiEntry(emoji, search, if (tones.size == 5) tones else emptyList())
            }
        }
    }

    val tabs = groups.mapNotNull { (key, entries) ->
        groupTabs[key]?.let { (icon, label) -> EmojiCategory(icon, label, listOf(EmojiSection(null, entries))) }
    }
    val byEmoji = tabs.flatMap { it.emojis }.associateBy { it.emoji }
    val selection = EmojiCategory(
        "⭐",
        Res.string.emoji_category_suggestions,
        selectionSections.map { (title, list) ->
            EmojiSection(title, list.map { byEmoji[it] ?: EmojiEntry(it, "") })
        },
        searchable = false,
    )
    val pack = EmojiCategory(
        noctuDrinkPack.first().token,
        Res.string.emoji_category_noctulist,
        listOf(EmojiSection(null, noctuDrinkPack.map { EmojiEntry(it.token, it.searchText) })),
    )
    return EmojiCatalog(listOf(pack, selection) + tabs)
}

private val catalogMutex = Mutex()
private val catalogCache = mutableMapOf<String?, EmojiCatalog>()

/** Loads (once per keyword file) the emoji catalog for the app language. */
@OptIn(ExperimentalResourceApi::class)
internal suspend fun loadEmojiCatalog(languageTag: String): EmojiCatalog {
    val keywordFile = emojiKeywordFile(languageTag)
    return catalogMutex.withLock {
        catalogCache.getOrPut(keywordFile) {
            val emojis = Res.readBytes("files/emoji/emoji.tsv").decodeToString()
            val keywords = keywordFile?.let { Res.readBytes("files/emoji/$it").decodeToString() }
            parseEmojiCatalog(emojis, keywords)
        }
    }
}
