package com.eventmanager.app.onboarding.workspace

import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.AppStorage
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The simulated Workspace is on only through the « Workspace fictif » switch of this computer, off by default. Its
 * scenario is the file in `<user.home>/.noctulist` when there is one, else the built-in one.
 */
class WorkspaceSimulationActivationTest {
    private val home: File = Files.createTempDirectory("noctulist-home").toFile()
    private val scenario = File(File(home, ".noctulist"), SIMULATION_SCENARIO_FILE)

    @AfterTest
    fun cleanUp() {
        home.deleteRecursively()
    }

    private fun simulation() = WorkspaceSimulation(FileSimulationStore(scenario, ::defaultWorkspaceSimulationScenario))

    @Test
    fun theSwitchIsOffByDefault() {
        val settings = SettingsManager(MemoryStorage())
        assertFalse(settings.isWorkspaceSimulationEnabled())
        assertFalse(workspaceSimulationWanted(isDesktop = true, switchOn = settings.isWorkspaceSimulationEnabled()))
    }

    @Test
    fun onlyTheSwitchTurnsItOn() {
        val settings = SettingsManager(MemoryStorage())
        settings.setWorkspaceSimulationEnabled(true)
        assertTrue(settings.isWorkspaceSimulationEnabled())
        assertTrue(workspaceSimulationWanted(isDesktop = true, switchOn = settings.isWorkspaceSimulationEnabled()))
        settings.setWorkspaceSimulationEnabled(false)
        assertFalse(workspaceSimulationWanted(isDesktop = true, switchOn = settings.isWorkspaceSimulationEnabled()))
    }

    @Test
    fun aPhoneNeverSimulates() {
        assertFalse(workspaceSimulationWanted(isDesktop = false, switchOn = true))
        assertFalse(workspaceSimulationWanted(isDesktop = false, switchOn = false))
    }

    @Test
    fun withoutAFileTheBuiltInScenarioIsUsed() {
        val read = assertNotNull(simulation().scenario())
        assertEquals(listOf("asso-test.example"), read.domains)
        assertTrue(read.groups.any { it.email == "benevoles@asso-test.example" })
        assertTrue(read.orgUnits.any { it.path == "/Bénévoles" })
        assertTrue(read.users.any { it.email == "jules.martin@asso-test.example" })
        assertEquals(SimulatedMail.SIMULATED, read.mail)
        assertTrue(unsafeSimulationDomains(read.domains).isEmpty())
    }

    @Test
    fun aFileOverridesTheBuiltInScenario() {
        scenario.parentFile.mkdirs()
        scenario.writeText("""{"domains": ["autre.test"], "mail": "fail"}""")
        val read = assertNotNull(simulation().scenario())
        assertEquals(listOf("autre.test"), read.domains)
        assertEquals(SimulatedMail.FAIL, read.mail)
        assertTrue(read.groups.isEmpty())
    }

    @Test
    fun aFolderWithTheScenarioNameGivesNoScenario() {
        scenario.mkdirs()
        assertNull(simulation().scenario())
    }

    @Test
    fun theScenarioFileIsInTheHomeDataFolder() {
        assertEquals(scenario, workspaceSimulationScenarioFile(home.path))
        assertNull(workspaceSimulationScenarioFile(null))
        assertNull(workspaceSimulationScenarioFile(" "))
    }

    @Test
    fun theStateFileSitsNextToTheScenarioAndResetDeletesIt() {
        val store = FileSimulationStore(scenario, ::defaultWorkspaceSimulationScenario)
        assertEquals(File(scenario.parentFile, SIMULATION_STATE_FILE), store.stateFile)
        val simulation = WorkspaceSimulation(store)
        // The data folder may not exist yet: the first write makes it.
        simulation.setDefaultOrgUnit("/Staff")
        assertTrue(store.stateFile.isFile)
        assertEquals("/Staff", simulation.defaultOrgUnit())
        simulation.reset()
        assertFalse(store.stateFile.exists())
        assertNull(simulation.defaultOrgUnit())
    }

    /** One source of truth: the built-in scenario is the documented example, byte for byte. */
    @Test
    fun theBuiltInScenarioIsTheDocumentedExample() {
        val doc = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "docs/fake-workspace.example.json") }
            .first { it.isFile }
        assertEquals(doc.readText(Charsets.UTF_8), defaultWorkspaceSimulationScenario())
    }

    private class MemoryStorage : AppStorage {
        private val values = mutableMapOf<String, Any>()

        override fun getString(key: String, default: String): String = values[key] as? String ?: default
        override fun putString(key: String, value: String) { values[key] = value }
        override fun getBoolean(key: String, default: Boolean): Boolean = values[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { values[key] = value }
        override fun getInt(key: String, default: Int): Int = values[key] as? Int ?: default
        override fun putInt(key: String, value: Int) { values[key] = value }
        override fun getLong(key: String, default: Long): Long = values[key] as? Long ?: default
        override fun putLong(key: String, value: Long) { values[key] = value }
        override fun getFloat(key: String, default: Float): Float = values[key] as? Float ?: default
        override fun putFloat(key: String, value: Float) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun contains(key: String): Boolean = values.containsKey(key)

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, default: Set<String>): Set<String> = values[key] as? Set<String> ?: default

        override fun putStringSet(key: String, value: Set<String>) { values[key] = value }
        override fun clear() = values.clear()
    }
}
