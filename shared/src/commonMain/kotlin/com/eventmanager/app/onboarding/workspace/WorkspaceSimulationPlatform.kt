package com.eventmanager.app.onboarding.workspace

/**
 * The simulated Workspace of the isolated desktop test session, or null: always null on a phone, in a normal or
 * packaged build, and when the session has no scenario file. Decided once, when the app starts. [log] gets the
 * calls and their status codes only.
 */
expect fun createWorkspaceSimulation(log: (String) -> Unit): WorkspaceSimulation?
