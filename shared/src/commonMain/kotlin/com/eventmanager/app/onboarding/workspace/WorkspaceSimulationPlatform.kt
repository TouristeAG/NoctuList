package com.eventmanager.app.onboarding.workspace

/**
 * The simulated Workspace is on only on a computer whose « Workspace fictif » switch (Développeur & Débogage, a
 * preference of this device, off by default) is on. A phone never simulates: accounts are only created from a computer.
 */
fun workspaceSimulationWanted(isDesktop: Boolean, switchOn: Boolean): Boolean = isDesktop && switchOn

/**
 * The simulated Workspace of this computer, built when [workspaceSimulationWanted] holds: the scenario file when
 * there is one, else the built-in scenario. Null on a phone. [log] gets the calls and their status codes only.
 */
expect fun createWorkspaceSimulation(log: (String) -> Unit): WorkspaceSimulation?

/** Where the scenario file is read from on this computer (it may not exist); null on a phone. */
expect fun workspaceSimulationScenarioPath(): String?
