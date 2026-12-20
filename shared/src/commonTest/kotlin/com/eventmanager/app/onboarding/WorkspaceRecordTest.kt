package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The card's `workspace` block: the simulation marker, a block from a newer version, the compare-and-set. */
class WorkspaceRecordTest {
    private val real = WorkspaceAccount(WorkspaceState.CREATED, "lea.martin@x.org", 5_000L, 0L)
    private val fake = WorkspaceAccount(WorkspaceState.MAIL_SENT, "lea.martin@asso-test.example", 4_000L, 4_500L, sim = true)

    @Test
    fun theSimulationMarkerIsStoredAndReadAbsentMeansReal() {
        assertEquals(true, workspaceToMap(fake)["sim"])
        assertEquals(false, workspaceToMap(real)["sim"])
        assertEquals(fake, workspaceFromMap(workspaceToMap(fake)))
        assertFalse(workspaceFromMap(workspaceToMap(real) - "sim").sim)
    }

    @Test
    fun aSimulatedRecordIsNoAccountOutsideTheSimulation() {
        assertEquals(WorkspaceAccount(), fake.seenIn(simulated = false))
        assertEquals(fake, fake.seenIn(simulated = true))
        assertEquals(real, real.seenIn(simulated = false))
        assertEquals(real, real.seenIn(simulated = true))
    }

    @Test
    fun anUnknownStateFromANewerVersionCountsAsTaken() {
        val newer = workspaceFromMap(mapOf("state" to "LINKED", "email" to "lea.martin@x.org"))
        assertEquals(WorkspaceState.UNKNOWN, newer.state)
        assertEquals(WorkspaceState.UNKNOWN, workspaceFromMap(mapOf("email" to "lea.martin@x.org")).state)
        // Nothing there is still no account.
        assertEquals(WorkspaceAccount(), workspaceFromMap(emptyMap<String, Any?>()))
        assertEquals(WorkspaceAccount(), workspaceFromMap(null))
        assertEquals(WorkspaceAccount(), workspaceFromMap("x"))
        for (next in listOf(real, real.copy(state = WorkspaceState.DONE), newer)) {
            assertFalse(workspaceWriteAllowed(newer, next), "$next")
        }
        // An unknown state is never written.
        assertFalse(workspaceWriteAllowed(WorkspaceAccount(), newer))
    }

    @Test
    fun theCompareAndSetReplacesASimulatedRecordOnlyOutsideTheSimulation() {
        // Real mode: the simulated record is no account, the first real write takes its place.
        assertTrue(workspaceWriteAllowed(fake, real, simulated = false))
        // Simulation: a simulated write never lands on a real record, even the same address and time.
        val simulatedOnReal = real.copy(state = WorkspaceState.MAIL_SENT, sim = true)
        assertFalse(workspaceWriteAllowed(real, simulatedOnReal, simulated = true))
        assertFalse(workspaceWriteAllowed(real, real.copy(state = WorkspaceState.DONE, sim = true), simulated = true))
        // Simulation over its own record: as before.
        assertTrue(workspaceWriteAllowed(fake, fake.copy(state = WorkspaceState.DONE), simulated = true))
        assertTrue(workspaceWriteAllowed(WorkspaceAccount(), fake.copy(state = WorkspaceState.CREATED), simulated = true))
    }
}
