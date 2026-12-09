package com.eventmanager.app.data.update

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChangelogHistoryTest {

    private fun manifest(vararg codes: Int, latest: Int = codes.max()) = UpdateManifest(
        latestVersionCode = latest,
        changelogVersions = codes.map {
            ChangelogEntry(versionCode = it, versionName = "v$it", items = listOf(ChangelogItem(text = "change $it")))
        },
    )

    @Test
    fun listsEveryVersionAfterTheInstalledOneNewestFirst() {
        val changes = manifest(44, 47, 49, 51).changesSince(installedVersionCode = 47)
        assertEquals(listOf(51, 49), changes.map { it.versionCode })
    }

    @Test
    fun ignoresEntriesNewerThanTheOfferedVersion() {
        val changes = manifest(49, 50, 51, latest = 50).changesSince(installedVersionCode = 48)
        assertEquals(listOf(50, 49), changes.map { it.versionCode })
    }

    @Test
    fun skipsEntriesWithoutText() {
        val m = UpdateManifest(
            latestVersionCode = 51,
            changelogVersions = listOf(
                ChangelogEntry(versionCode = 51, items = listOf(ChangelogItem(title = " ", text = ""))),
                ChangelogEntry(versionCode = 50, items = null),
            ),
        )
        assertTrue(m.changesSince(49).isEmpty())
    }

    @Test
    fun manifestWithoutHistoryGivesNoChanges() {
        val m = UpdateManifestEvaluator.parseManifest("""{"latestVersionCode": 51, "changelogShort": "x"}""")
        assertTrue(m.changesSince(47).isEmpty())
    }

    @Test
    fun publishedManifestHasAHistoryForTheLatestVersion() {
        val file = listOf(File("../version.json"), File("version.json")).first { it.exists() }
        val m = UpdateManifestEvaluator.parseManifest(file.readText())
        val changes = m.changesSince(47)
        assertEquals(m.latestVersionCode, changes.first().versionCode)
        assertTrue(changes.all { entry -> entry.items.orEmpty().isNotEmpty() })
        assertTrue(file.readText().contains("\"changelogVersions\""))
        assertTrue(changes.flatMap { it.items.orEmpty() }.none { "—" in it.text.orEmpty() || "—" in it.title.orEmpty() })
    }

    @Test
    fun publishedManifestNeverUsesTheKeyThatCrashesOldAndroidApps() {
        val file = listOf(File("../version.json"), File("version.json")).first { it.exists() }
        assertTrue("\"changelogHistory\"" !in file.readText())
    }
}
