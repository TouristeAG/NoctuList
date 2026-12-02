package com.eventmanager.app.data.guestlist

import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.AppStorage
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfTheme
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuestListPdfPrefsStoreTest {
    private val legacyKey = "guest_list_pdf_prefs"

    /** Every test installs its own hooks: the ones found before are put back afterwards. */
    private inline fun withRestoredHooks(block: () -> Unit) {
        val previous = GuestListPdfPrefsStore.hooks()
        try {
            block()
        } finally {
            GuestListPdfPrefsStore.restoreHooks(previous)
        }
    }

    private fun largePrefs(): GuestListPdfPrefs = GuestListPdfPrefs(
        themeId = "c20",
        customThemes = (1..20).map {
            GuestListPdfTheme(
                id = "c$it", name = "Thème partenaire $it",
                background = "#FFFFFF", title = "#151B23", text = "#151B23",
                accent = "#2F6FDE", lines = "#D0D5DC", topo = "#E4E8EE",
            )
        },
        externals = (1..200).map {
            GuestListExternalPerson(id = "e$it", name = "Personne ajoutée numéro $it", plusOnes = it % 3, remark = "Remarque $it")
        },
    )

    @Test
    fun largePrefsOver8KiBRoundTripThroughTheFile() {
        val dir = Files.createTempDirectory("guestlist-prefs").toFile()
        withRestoredHooks {
            try {
                installGuestListPdfPrefsBridge(PlatformContext(dir))
                val storage = PreferencesLikeStorage()
                val settings = SettingsManager(storage)
                val json = GuestListPdfPrefsCodec.encode(largePrefs())
                assertTrue(json.length > 8192, "the test data must pass the Preferences limit")

                settings.saveGuestListPdfPrefsJson(json)

                assertEquals(json, settings.getGuestListPdfPrefsJson())
                assertEquals(largePrefs(), GuestListPdfPrefsCodec.decode(SettingsManager(storage).getGuestListPdfPrefsJson()))
                assertTrue(File(dir, "guestlist_pdf_prefs.json").exists())
                assertFalse(storage.contains(legacyKey))
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    @Test
    fun legacyPrefsKeyIsMigratedToFileOnce() {
        val dir = Files.createTempDirectory("guestlist-prefs-legacy").toFile()
        withRestoredHooks {
            try {
                installGuestListPdfPrefsBridge(PlatformContext(dir))
                val legacy = GuestListPdfPrefsCodec.encode(GuestListPdfPrefs(compact = true, blankLines = 10))
                val storage = PreferencesLikeStorage().apply { putString(legacyKey, legacy) }
                val settings = SettingsManager(storage)

                assertEquals(legacy, settings.getGuestListPdfPrefsJson())
                assertFalse(storage.contains(legacyKey), "the old key is removed once the file holds the value")
                assertEquals(legacy, File(dir, "guestlist_pdf_prefs.json").readText())

                // A later save goes to the file only; an old key reappearing is never read over the file.
                val next = GuestListPdfPrefsCodec.encode(GuestListPdfPrefs(compact = false))
                settings.saveGuestListPdfPrefsJson(next)
                storage.putString(legacyKey, legacy)
                assertEquals(next, settings.getGuestListPdfPrefsJson())
            } finally {
                dir.deleteRecursively()
            }
        }
    }

    @Test
    fun saveFailureDoesNotThrow() {
        val parent = Files.createTempDirectory("guestlist-prefs-ro").toFile()
        // A plain file where the app folder should be: the prefs file cannot be written below it.
        val notADirectory = File(parent, "app").apply { writeText("x") }
        withRestoredHooks {
            try {
                val settings = SettingsManager(PreferencesLikeStorage())
                val json = GuestListPdfPrefsCodec.encode(largePrefs())

                installGuestListPdfPrefsBridge(PlatformContext(notADirectory))
                settings.saveGuestListPdfPrefsJson(json)

                GuestListPdfPrefsStore.installDiskWriter { throw java.io.IOException("disk full") }
                settings.saveGuestListPdfPrefsJson(json)
                assertFalse(GuestListPdfPrefsStore.save(json))
            } finally {
                parent.deleteRecursively()
            }
        }
    }
}

/** In-memory storage that rejects long values the way desktop java.util.prefs does. */
private class PreferencesLikeStorage : AppStorage {
    private val values = mutableMapOf<String, Any>()

    override fun getString(key: String, default: String): String = values[key] as? String ?: default
    override fun putString(key: String, value: String) {
        require(value.length <= 8192) { "Value too long" }
        values[key] = value
    }
    override fun getBoolean(key: String, default: Boolean): Boolean = values[key] as? Boolean ?: default
    override fun putBoolean(key: String, value: Boolean) { values[key] = value }
    override fun getInt(key: String, default: Int): Int = values[key] as? Int ?: default
    override fun putInt(key: String, value: Int) { values[key] = value }
    override fun getLong(key: String, default: Long): Long = values[key] as? Long ?: default
    override fun putLong(key: String, value: Long) { values[key] = value }
    override fun getFloat(key: String, default: Float): Float = values[key] as? Float ?: default
    override fun putFloat(key: String, value: Float) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
    override fun contains(key: String): Boolean = key in values
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, default: Set<String>): Set<String> = values[key] as? Set<String> ?: default
    override fun putStringSet(key: String, value: Set<String>) { values[key] = value }
    override fun clear() { values.clear() }
}
