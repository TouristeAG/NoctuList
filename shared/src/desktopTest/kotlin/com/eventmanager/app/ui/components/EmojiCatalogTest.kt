package com.eventmanager.app.ui.components

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmojiCatalogTest {

    private fun catalog(tag: String) = runBlocking { loadEmojiCatalog(tag) }

    @Test
    fun everyTabIsFilledWithoutDuplicates() {
        val categories = catalog("en").categories
        assertEquals(11, categories.size)
        categories.forEach { category ->
            assertTrue(category.emojis.isNotEmpty())
            assertEquals(category.emojis.size, category.emojis.map { it.emoji }.toSet().size)
        }
        assertEquals(1812, categories.drop(2).sumOf { it.emojis.size })
        assertTrue(categories.flatMap { it.emojis }.any { it.emoji == "#️⃣" })
    }

    @Test
    fun noctuListPackComesFirstAndIsSearchable() {
        val first = catalog("fr").categories.first()
        assertEquals(noctuDrinkPack.map { it.token }, first.emojis.map { it.emoji })
        assertTrue(noctuDrinkPack.all { noctuDrinkOf(it.token) === it })
        assertNull(noctuDrinkOf("🍺"))
        assertTrue(catalog("fr").search("chope").first().emoji.startsWith(NOCTU_PACK_PREFIX))
        assertTrue(catalog("en").search("spritz").any { it.emoji == "nl:spritz" })
    }

    @Test
    fun selectionOnlyUsesKnownEmojis() {
        assertEquals(emptyList(), catalog("en").categories[1].emojis.filter { it.searchText.isEmpty() }.map { it.emoji })
    }

    @Test
    fun englishSearchWorksInEveryLanguage() {
        val en = catalog("en")
        assertTrue(en.search("beer").any { it.emoji == "🍺" })
        assertTrue(en.search("switz").any { it.emoji == "🇨🇭" })
        assertTrue(en.search("   ").isEmpty())
        assertTrue(en.search("zzzzqq").isEmpty())
        assertTrue(catalog("fr").search("beer").any { it.emoji == "🍺" })
    }

    @Test
    fun searchUsesAppLanguageKeywords() {
        val fr = catalog("fr")
        assertTrue(fr.search("bière").any { it.emoji == "🍺" })
        assertTrue(fr.search("biere").any { it.emoji == "🍺" })
        assertTrue(fr.search("manteau").any { it.emoji == "🧥" })
        assertTrue(catalog("es").search("cerveza").any { it.emoji == "🍺" })
        assertTrue(catalog("zh-CN").search("啤酒").any { it.emoji == "🍺" })
        assertTrue(catalog("zh-TW").search("啤酒").any { it.emoji == "🍺" })
        assertTrue(catalog("hi").search("बियर").any { it.emoji == "🍺" })
        // English app has no French keywords.
        assertTrue(catalog("en").search("manteau").none { it.emoji == "🧥" })
    }

    @Test
    fun skinTonesAreAvailableForPeople() {
        val wave = catalog("en").categories.flatMap { it.emojis }.first { it.emoji == "👋" }
        assertEquals("👋", wave.withTone(0))
        assertEquals("👋🏻", wave.withTone(1))
        assertEquals("👋🏿", wave.withTone(5))
        val beer = catalog("en").categories.flatMap { it.emojis }.first { it.emoji == "🍺" }
        assertEquals("🍺", beer.withTone(3))
        assertTrue(catalog("en").categories.flatMap { it.emojis }.count { it.tones.size == 5 } > 250)
    }

    @Test
    fun keywordFileFollowsAppLanguage() {
        assertEquals("keywords-fr.tsv", emojiKeywordFile("fr-CH"))
        assertEquals("keywords-fr.tsv", emojiKeywordFile("la"))
        assertEquals("keywords-zh-Hant.tsv", emojiKeywordFile("zh-TW"))
        assertEquals("keywords-zh-Hans.tsv", emojiKeywordFile("zh-CN"))
        assertNull(emojiKeywordFile("en"))
    }
}
