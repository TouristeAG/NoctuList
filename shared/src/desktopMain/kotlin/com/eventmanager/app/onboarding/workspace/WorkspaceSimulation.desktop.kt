package com.eventmanager.app.onboarding.workspace

import java.io.File

/** The built-in scenario, a copy of `docs/fake-workspace.example.json` (a test keeps both identical). */
internal const val DEFAULT_SIMULATION_SCENARIO_RESOURCE = "fake-workspace.example.json"

/**
 * Where the scenario is read from: `<user.home>/.noctulist/fake-workspace.json` (the isolated test session has its
 * own home). The file may not exist: the built-in scenario is used then. The state file sits next to it. Null
 * without a home.
 */
fun workspaceSimulationScenarioFile(userHome: String?): File? {
    val home = userHome?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return File(File(home, ".noctulist"), SIMULATION_SCENARIO_FILE)
}

/** The built-in scenario's text; null only if the app was packaged without it. */
internal fun defaultWorkspaceSimulationScenario(): String? = defaultScenarioText

private val defaultScenarioText: String? by lazy {
    runCatching {
        WorkspaceSimulation::class.java.classLoader?.getResourceAsStream(DEFAULT_SIMULATION_SCENARIO_RESOURCE)
            ?.use { it.readBytes().toString(Charsets.UTF_8) }
    }.getOrNull()
}

actual fun createWorkspaceSimulation(log: (String) -> Unit): WorkspaceSimulation? {
    val file = workspaceSimulationScenarioFile(System.getProperty("user.home")) ?: return null
    return WorkspaceSimulation(FileSimulationStore(file, ::defaultWorkspaceSimulationScenario), log = log)
}

actual fun workspaceSimulationScenarioPath(): String? = workspaceSimulationScenarioFile(System.getProperty("user.home"))?.absolutePath
