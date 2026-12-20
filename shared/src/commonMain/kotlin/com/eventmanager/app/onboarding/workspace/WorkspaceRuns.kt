package com.eventmanager.app.onboarding.workspace

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Which press started a run, so a window opened again shows it the same way. [RETRY]: « Réessayer » after a run. */
enum class WorkspaceRunKind { CREATE, ATTACH, RESEND, FINISH, RETRY }

/**
 * One card's Workspace run: what started it, at which [address], whether it is [running] and at which [step], and
 * its [outcome] once over. [kept] is the last outcome that carried a password, until the admin has read it, even
 * after another run. Held in memory only; [toString] never prints a password.
 */
data class WorkspaceRun(
    val kind: WorkspaceRunKind,
    val address: String,
    val running: Boolean,
    val step: WorkspaceStep? = null,
    val outcome: WorkspaceCreateOutcome? = null,
    val kept: WorkspaceCreateOutcome? = null,
    /** A window shows this run now. */
    val shown: Boolean = true,
    /** Grows with each run of the card, so a window applies each outcome once. */
    val seq: Long = 0L,
    /** The press of the first run, for the window's title: a retry keeps it. */
    val primary: WorkspaceRunKind = kind,
    /** The card's name and the personal address the mail went to, for a window shown after the card left. */
    val name: String = "",
    val mailTo: String = "",
    /** The organisation whose board started the run: it is shown only while that organisation is open. */
    val orgId: String = "",
) {
    /** Still going on, or a password the admin has not read yet. */
    val needsReading: Boolean
        get() = running || outcome?.hasPassword == true || kept != null

    override fun toString(): String = "WorkspaceRun(kind=$kind, org=$orgId, running=$running, seq=$seq, outcome=$outcome, kept=${kept != null})"
}

/** The outcome carries a temporary password the admin must still see. */
val WorkspaceCreateOutcome.hasPassword: Boolean
    get() = (this is WorkspaceCreateOutcome.Done && password != null) ||
        this is WorkspaceCreateOutcome.CreatedNotSaved || this is WorkspaceCreateOutcome.CreatedConflict

/**
 * The Workspace runs of the board, held apart from any window: a run goes on, and its result (password included)
 * stays here, when its window closes or its card leaves the screen, until the admin has read it ([acknowledge]).
 * A run belongs to the organisation that started it: it is only shown while that organisation is open, and
 * [clear] drops them all when the organisation changes or Firebase signs out. Nothing here is written anywhere or
 * logged.
 */
class WorkspaceRuns(private val scope: CoroutineScope) {
    private val _runs = MutableStateFlow<Map<String, WorkspaceRun>>(emptyMap())
    private var counter = 0L

    /** Grows with each [clear]: a run started before it ends without coming back. */
    @Volatile
    private var generation = 0L
    val runs: StateFlow<Map<String, WorkspaceRun>> = _runs.asStateFlow()

    /**
     * Starts [block] for [personId]; false when a run is already going on for it. [block] gets the step callback.
     * A throw ends the run as [WorkspaceCreateOutcome.NotAllowed]. [after] runs with the outcome, once it is held.
     */
    fun start(
        personId: String,
        orgId: String,
        kind: WorkspaceRunKind,
        address: String,
        name: String = "",
        mailTo: String = "",
        after: (WorkspaceCreateOutcome) -> Unit = {},
        block: suspend (onStep: (WorkspaceStep) -> Unit) -> WorkspaceCreateOutcome,
    ): Boolean {
        var started = false
        val startedIn = generation
        _runs.update { map ->
            val before = map[personId]
            if (before?.running == true) return@update map
            started = true
            val kept = before?.outcome?.takeIf { it.hasPassword } ?: before?.kept
            val primary = if (kind == WorkspaceRunKind.RETRY) before?.primary ?: WorkspaceRunKind.FINISH else kind
            counter += 1
            map + (personId to WorkspaceRun(kind, address, running = true, kept = kept, seq = counter, primary = primary, name = name, mailTo = mailTo, orgId = orgId))
        }
        if (!started) return false
        scope.launch {
            val outcome = try {
                block { step -> _runs.update { map -> map[personId]?.let { map + (personId to it.copy(step = step)) } ?: map } }
            } catch (e: Exception) {
                WorkspaceCreateOutcome.NotAllowed()
            }
            var kept = false
            _runs.update { map ->
                kept = false
                // Dropped by [clear] meanwhile: the result goes with the organisation it was made for.
                if (generation != startedIn) return@update map
                val run = map[personId] ?: WorkspaceRun(kind, address, running = false, orgId = orgId)
                kept = true
                map + (personId to run.copy(running = false, step = null, outcome = outcome))
            }
            if (!kept) return@launch
            try {
                after(outcome)
            } catch (e: Exception) {
                // The window that asked may be gone; the outcome is held above.
            }
        }
        return true
    }

    /** The window of [personId] is open again. */
    fun windowShown(personId: String) = _runs.update { map -> map[personId]?.let { map + (personId to it.copy(shown = true)) } ?: map }

    /**
     * The window of [personId] went without the admin closing it: a result with a password stays, to be shown
     * again; anything else goes with the window.
     */
    fun windowGone(personId: String) = _runs.update { map ->
        val run = map[personId] ?: return@update map
        if (run.needsReading) map + (personId to run.copy(shown = false)) else map - personId
    }

    /** The admin closed the window: what it showed is read. A run still going on is kept. */
    fun acknowledge(personId: String) = _runs.update { map ->
        val run = map[personId] ?: return@update map
        if (run.running) map + (personId to run.copy(outcome = null, kept = null)) else map - personId
    }

    /**
     * The cards of [orgId] whose run is going on or holds a password not read yet, and no window shows. A run of
     * another organisation is never offered.
     */
    fun waiting(orgId: String): Set<String> =
        _runs.value.filterValues { !it.shown && it.needsReading && it.orgId == orgId && orgId.isNotEmpty() }.keys

    /** The run of [personId] when it belongs to [orgId]; null otherwise. */
    fun held(personId: String, orgId: String): WorkspaceRun? =
        _runs.value[personId]?.takeIf { it.orgId == orgId && orgId.isNotEmpty() }

    /**
     * The organisation changed or Firebase signed out: every run is dropped, a password not read yet included (the
     * card's « Renvoyer le mail » gives a new one). A run still going on ends without coming back.
     */
    fun clear() {
        generation += 1
        _runs.value = emptyMap()
    }
}
