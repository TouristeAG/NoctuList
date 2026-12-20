package com.eventmanager.app.onboarding.workspace

/** A phone never simulates the Workspace: accounts are only created from a computer. */
actual fun createWorkspaceSimulation(log: (String) -> Unit): WorkspaceSimulation? = null

actual fun workspaceSimulationScenarioPath(): String? = null
