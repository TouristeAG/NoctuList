package com.eventmanager.app.ui.screens.onboarding

import com.eventmanager.app.onboarding.WorkspaceState
import com.eventmanager.app.onboarding.workspace.AddressCheck
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the Workspace window and the card row allow (D3, D4, C3, C4, C5). */
class WorkspaceWindowLogicTest {
    private val ready = WorkspaceWindowState(
        mode = WorkspaceWindowMode.CREATE,
        name = "Léa Martin",
        address = "lea.martin@x.org",
        check = AddressCheck.OK,
        personalEmail = "lea@gmail.com",
        consentNeeded = false,
        consentRefused = false,
        running = false,
        result = null,
        groups = DirectoryLoad.Ready(emptyList()),
        unitsLoad = DirectoryLoad.Ready(emptyList()),
    )

    @Test
    fun createWaitsUntilBothListsHaveAnAnswer() {
        assertTrue(ready.primaryReady)
        for (pending in listOf(DirectoryLoad.Waiting, DirectoryLoad.Loading)) {
            assertFalse(ready.copy(groups = pending).primaryReady, "$pending")
            assertFalse(ready.copy(unitsLoad = pending).primaryReady, "$pending")
        }
        // A list Google refused or does not allow is an answer: the default groups go anyway.
        assertTrue(ready.copy(groups = DirectoryLoad.Failed(500), unitsLoad = DirectoryLoad.NoAccess).primaryReady)
        // « Autoriser Google » does not wait for the lists.
        assertTrue(ready.copy(consentNeeded = true, groups = DirectoryLoad.Waiting).primaryReady)
        // A scenario with a real-looking domain: nothing is created.
        assertFalse(ready.copy(simulation = listOf("asso.ch"), simulationUnsafe = listOf("asso.ch")).primaryReady)
    }

    @Test
    fun theRowOnlyShowsARealAccountInTheSimulationAndABlockOfANewerVersion() {
        val real = WorkspaceRowModel(WorkspaceState.CREATED, "lea.martin@x.org", 0L, canCreate = true, simulated = true, pendingGroups = 2)
        assertTrue(real.readOnly)
        assertFalse(real.hasPending)
        assertFalse(real.canSimulateSignIn)
        assertFalse(real.canClearSimulated)
        val fake = real.copy(sim = true)
        assertFalse(fake.readOnly)
        assertTrue(fake.canSimulateSignIn)
        assertTrue(fake.canClearSimulated)
        assertTrue(fake.copy(state = WorkspaceState.DONE).canClearSimulated)
        assertFalse(fake.copy(state = WorkspaceState.DONE).canSimulateSignIn)
        // Outside the simulation a real account is acted on as usual.
        assertFalse(real.copy(simulated = false).readOnly)
        val newer = WorkspaceRowModel(WorkspaceState.UNKNOWN, "lea.martin@x.org", 0L, canCreate = true, pendingGroups = 1)
        assertTrue(newer.readOnly)
        assertFalse(newer.hasPending)
    }
}
