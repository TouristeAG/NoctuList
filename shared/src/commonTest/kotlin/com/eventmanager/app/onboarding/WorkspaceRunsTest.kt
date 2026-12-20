package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceRunKind
import com.eventmanager.app.onboarding.workspace.WorkspaceRuns
import com.eventmanager.app.onboarding.workspace.WorkspaceStep
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A run's result outlives the window that started it, until the admin has read it (M12). */
class WorkspaceRunsTest {
    private val runs = WorkspaceRuns(CoroutineScope(SupervisorJob() + Dispatchers.Default))

    private suspend fun settle(personId: String) = withTimeout(5_000L) {
        while (runs.runs.value[personId]?.running == true) yield()
    }

    @Test
    fun aPasswordStaysUntilTheAdminHasReadIt() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        assertTrue(runs.start("p1", "org1", WorkspaceRunKind.CREATE, "lea@x.org") { step ->
            step(WorkspaceStep.Account)
            gate.await()
            WorkspaceCreateOutcome.Done(false, "Pw-1")
        })
        // One run per card at a time.
        assertFalse(runs.start("p1", "org1", WorkspaceRunKind.CREATE, "lea@x.org") { WorkspaceCreateOutcome.NotAllowed() })
        assertTrue(runs.runs.value.getValue("p1").running)
        gate.complete(Unit)
        settle("p1")
        val run = runs.runs.value.getValue("p1")
        assertEquals(WorkspaceCreateOutcome.Done(false, "Pw-1"), run.outcome)
        assertNull(run.step)
        // The window closed by itself (the card left the screen): the password is still there.
        runs.windowGone("p1")
        assertEquals(setOf("p1"), runs.waiting("org1"))
        assertFalse("Pw-1" in run.toString())
        runs.acknowledge("p1")
        assertNull(runs.runs.value["p1"])
        assertTrue(runs.waiting("org1").isEmpty())
    }

    @Test
    fun aResultWithoutPasswordGoesWithItsWindow() = runBlocking {
        runs.start("p1", "org1", WorkspaceRunKind.RESEND, "lea@x.org") { WorkspaceCreateOutcome.Done(true, null) }
        settle("p1")
        assertTrue(runs.waiting("org1").isEmpty())
        runs.windowGone("p1")
        assertNull(runs.runs.value["p1"])
    }

    @Test
    fun aRetryAfterACreationKeepsTheUnreadPassword() = runBlocking {
        runs.start("p1", "org1", WorkspaceRunKind.CREATE, "lea@x.org") { WorkspaceCreateOutcome.CreatedNotSaved("Pw-1") }
        settle("p1")
        val first = runs.runs.value.getValue("p1").seq
        runs.start("p1", "org1", WorkspaceRunKind.RETRY, "lea@x.org") { WorkspaceCreateOutcome.Finished(com.eventmanager.app.onboarding.workspace.WorkspaceFollowUp()) }
        settle("p1")
        val run = runs.runs.value.getValue("p1")
        assertTrue(run.seq > first)
        // The window opened again keeps the title of the creation.
        assertEquals(WorkspaceRunKind.CREATE, run.primary)
        assertEquals(WorkspaceCreateOutcome.CreatedNotSaved("Pw-1"), run.kept)
        assertTrue(run.outcome is WorkspaceCreateOutcome.Finished)
        runs.windowGone("p1")
        assertEquals(setOf("p1"), runs.waiting("org1"))
    }

    @Test
    fun aRunThatThrowsEndsAsRefused() = runBlocking {
        runs.start("p1", "org1", WorkspaceRunKind.CREATE, "lea@x.org") { throw IllegalStateException("boom") }
        settle("p1")
        assertEquals(WorkspaceCreateOutcome.NotAllowed(), runs.runs.value.getValue("p1").outcome)
        var reacted: WorkspaceCreateOutcome? = null
        runs.acknowledge("p1")
        runs.start("p1", "org1", WorkspaceRunKind.CREATE, "lea@x.org", after = { reacted = it }) { WorkspaceCreateOutcome.Done(true, null) }
        settle("p1")
        assertEquals(WorkspaceCreateOutcome.Done(true, null), reacted)
    }

    @Test
    fun aHeldRunIsOnlyShownInItsOwnOrganisation() = runBlocking {
        runs.start("p1", "org1", WorkspaceRunKind.CREATE, "lea@x.org") { WorkspaceCreateOutcome.Done(false, "Pw-1") }
        settle("p1")
        runs.windowGone("p1")
        assertEquals(setOf("p1"), runs.waiting("org1"))
        // Another organisation is open on this device: its admin never sees the password.
        assertTrue(runs.waiting("org2").isEmpty())
        assertNull(runs.held("p1", "org2"))
        assertEquals("org1", runs.held("p1", "org1")?.orgId)
    }

    @Test
    fun clearDropsEveryRunAndARunEndingAfterwardsIsNotKept() = runBlocking {
        runs.start("p1", "org1", WorkspaceRunKind.CREATE, "lea@x.org") { WorkspaceCreateOutcome.Done(false, "Pw-1") }
        settle("p1")
        val gate = CompletableDeferred<Unit>()
        var reacted = false
        runs.start("p2", "org1", WorkspaceRunKind.CREATE, "tom@x.org", after = { reacted = true }) {
            gate.await()
            WorkspaceCreateOutcome.CreatedNotSaved("Pw-2")
        }
        // The organisation changes, or Firebase signs out: nothing is held any more.
        runs.clear()
        assertTrue(runs.runs.value.isEmpty())
        gate.complete(Unit)
        withTimeout(5_000L) { while (!gate.isCompleted) yield() }
        // Give the run time to end: it must not come back.
        repeat(50) { yield(); kotlinx.coroutines.delay(2) }
        assertTrue(runs.runs.value.isEmpty())
        assertFalse(reacted)
        assertTrue(runs.waiting("org1").isEmpty())
    }
}
