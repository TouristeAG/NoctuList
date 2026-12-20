package com.eventmanager.app.onboarding.workspace

import java.io.File

/** The end of the Preferences node the isolated test session runs with (`-Dnoctulist.prefsNode=...`). */
private const val TEST_PREFS_NODE_END = "noctulist-test"

/**
 * The scenario of the simulated Workspace, or null. Both must hold: the app runs with a Preferences node ending
 * in `noctulist-test` (the test session's `-Dnoctulist.prefsNode`, never set by a normal or packaged build), and
 * `fake-workspace.json` exists in that session's data folder, `<user.home>/.noctulist`.
 */
fun workspaceSimulationScenarioFile(prefsNode: String?, userHome: String?): File? {
    val node = prefsNode?.trim().orEmpty()
    if (!node.endsWith(TEST_PREFS_NODE_END)) return null
    val home = userHome?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return File(File(home, ".noctulist"), SIMULATION_SCENARIO_FILE).takeIf { it.isFile }
}

actual fun createWorkspaceSimulation(log: (String) -> Unit): WorkspaceSimulation? {
    val file = workspaceSimulationScenarioFile(System.getProperty("noctulist.prefsNode"), System.getProperty("user.home")) ?: return null
    return WorkspaceSimulation(FileSimulationStore(file), log = log)
}
