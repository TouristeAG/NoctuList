package com.eventmanager.app.onboarding.workspace

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The simulated Workspace is on only in the isolated test session, and only with its scenario file. */
class WorkspaceSimulationActivationTest {
    private val home: File = Files.createTempDirectory("noctulist-home").toFile()
    private val scenario = File(File(home, ".noctulist"), SIMULATION_SCENARIO_FILE)

    @AfterTest
    fun cleanUp() {
        home.deleteRecursively()
    }

    private fun withScenario() {
        scenario.parentFile.mkdirs()
        scenario.writeText("""{"domains": ["asso-test.example"]}""")
    }

    @Test
    fun theTestSessionWithAScenarioSimulates() {
        withScenario()
        assertEquals(scenario, workspaceSimulationScenarioFile("com/eventmanager/app/noctulist-test", home.path))
    }

    @Test
    fun theRealAppNeverSimulatesEvenWithAScenario() {
        withScenario()
        assertNull(workspaceSimulationScenarioFile("com/eventmanager/app/noctulist", home.path))
        assertNull(workspaceSimulationScenarioFile(null, home.path))
        assertNull(workspaceSimulationScenarioFile("", home.path))
        assertNull(workspaceSimulationScenarioFile("com/eventmanager/app/noctulist-test/other", home.path))
        assertNull(workspaceSimulationScenarioFile("com/eventmanager/app/noctulist-render-preview", home.path))
    }

    @Test
    fun theTestSessionWithoutAScenarioDoesNotSimulate() {
        assertNull(workspaceSimulationScenarioFile("com/eventmanager/app/noctulist-test", home.path))
        // A folder with the scenario's name is no scenario.
        scenario.mkdirs()
        assertNull(workspaceSimulationScenarioFile("com/eventmanager/app/noctulist-test", home.path))
    }

    @Test
    fun noHomeNoSimulation() {
        withScenario()
        assertNull(workspaceSimulationScenarioFile("com/eventmanager/app/noctulist-test", null))
        assertNull(workspaceSimulationScenarioFile("com/eventmanager/app/noctulist-test", " "))
    }

    @Test
    fun theStateFileSitsNextToTheScenario() {
        withScenario()
        assertEquals(File(scenario.parentFile, SIMULATION_STATE_FILE), FileSimulationStore(scenario).stateFile)
    }
}
