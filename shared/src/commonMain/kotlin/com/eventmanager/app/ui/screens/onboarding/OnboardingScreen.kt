package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.fadeThrough
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.remote.FirebaseOrgAdminAccess
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.onboarding.OnboardingBulkResult
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.remote.FirebaseSyncTransport
import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.data.utils.NanoIdGenerator
import com.eventmanager.app.onboarding.AccountDisplay
import com.eventmanager.app.onboarding.CheckAbility
import com.eventmanager.app.onboarding.accountState
import com.eventmanager.app.onboarding.nextAccountExpiry
import com.eventmanager.app.onboarding.OnboardingBoard
import com.eventmanager.app.onboarding.checkLine
import com.eventmanager.app.onboarding.checkStatus
import com.eventmanager.app.onboarding.localCheckLine
import com.eventmanager.app.onboarding.onboardingSourceKey
import com.eventmanager.app.onboarding.serverAlive
import com.eventmanager.app.onboarding.OnboardingColumn
import com.eventmanager.app.onboarding.OnboardingDefaultsResult
import com.eventmanager.app.onboarding.OnboardingField
import com.eventmanager.app.onboarding.OnboardingLimits
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingService
import com.eventmanager.app.onboarding.OnboardingStatus
import com.eventmanager.app.onboarding.boardColumns
import com.eventmanager.app.onboarding.displayName
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.numpad_clear
import com.eventmanager.app.resources.onboarding_add
import com.eventmanager.app.resources.onboarding_archives
import com.eventmanager.app.resources.onboarding_column_add
import com.eventmanager.app.resources.onboarding_column_rename
import com.eventmanager.app.resources.onboarding_empty
import com.eventmanager.app.resources.onboarding_no_name
import com.eventmanager.app.resources.onboarding_in_progress
import com.eventmanager.app.resources.onboarding_readonly_offline
import com.eventmanager.app.resources.onboarding_rules_outdated
import com.eventmanager.app.resources.onboarding_rules_outdated_member
import com.eventmanager.app.resources.onboarding_search
import com.eventmanager.app.resources.onboarding_search_empty
import com.eventmanager.app.resources.onboarding_title
import com.eventmanager.app.resources.onboarding_unavailable
import com.eventmanager.app.resources.save
import com.eventmanager.app.resources.update_required_message
import com.eventmanager.app.ui.components.settings.SettingsNotice
import com.eventmanager.app.ui.components.PortalGrantResultDialog
import com.eventmanager.app.ui.components.SignupReviewDialog
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the screen can do right now. */
enum class OnboardingAccess { LOADING, UNAVAILABLE, READ_ONLY, EDIT }

/** Why the space is read-only right now: a required update, or the server cannot be reached. */
enum class OnboardingReadOnlyReason { OFFLINE, UPDATE }

/**
 * The reason the board and its settings cannot write right now, or null when they can. The same
 * signals as the app: the update lock, and the sync pill's offline state (the server did not
 * confirm the last snapshot).
 */
@Composable
fun rememberOnboardingReadOnlyReason(viewModel: EventManagerViewModel): OnboardingReadOnlyReason? {
    val syncStatus by viewModel.firebaseSyncStatus.collectAsState()
    val locked by RequiredUpdateLock.engaged.collectAsState()
    return when {
        locked -> OnboardingReadOnlyReason.UPDATE
        syncStatus.mode == FirebaseSyncTransport.OFFLINE -> OnboardingReadOnlyReason.OFFLINE
        else -> null
    }
}

/** The line that tells why the space is read-only. */
fun onboardingReadOnlyMessage(reason: OnboardingReadOnlyReason): StringResource = when (reason) {
    OnboardingReadOnlyReason.OFFLINE -> Res.string.onboarding_readonly_offline
    OnboardingReadOnlyReason.UPDATE -> Res.string.update_required_message
}

/** How long the board may take to arrive before the screen says it cannot be loaded. */
private const val LOAD_TIMEOUT_MS = 10_000L

/** Where the space's data stands: still arriving, there, or not coming. */
enum class OnboardingLoad { LOADING, READY, UNAVAILABLE }

/**
 * Waits for the first snapshot, creates the default board once it came ([OnboardingService.ensureDefaults]),
 * and says whether the board can be shown. LOADING until the board arrives (a board just created comes with
 * the next server snapshot); UNAVAILABLE only when its creation failed, or when nothing arrived within
 * [LOAD_TIMEOUT_MS]. Used by the board and its settings page.
 */
@Composable
fun rememberOnboardingLoad(service: OnboardingService): OnboardingLoad {
    val board by service.board.collectAsState()
    val loaded by service.loaded.collectAsState()
    val names by rememberUpdatedState(rememberOnboardingDefaultNames())
    var timedOut by remember(service) { mutableStateOf(false) }
    var defaults by remember(service) { mutableStateOf<OnboardingDefaultsResult?>(null) }
    LaunchedEffect(service) {
        delay(LOAD_TIMEOUT_MS)
        timedOut = true
    }
    LaunchedEffect(service, loaded) {
        if (!loaded) return@LaunchedEffect
        defaults = service.ensureDefaults(names)
    }
    return onboardingLoadState(loaded = loaded, hasBoard = board != null, defaults = defaults, timedOut = timedOut)
}

/** The rule of [rememberOnboardingLoad], apart from Compose. */
fun onboardingLoadState(loaded: Boolean, hasBoard: Boolean, defaults: OnboardingDefaultsResult?, timedOut: Boolean): OnboardingLoad =
    when {
        loaded && hasBoard -> OnboardingLoad.READY
        timedOut -> OnboardingLoad.UNAVAILABLE
        loaded && defaults == OnboardingDefaultsResult.FAILED -> OnboardingLoad.UNAVAILABLE
        else -> OnboardingLoad.LOADING
    }

/**
 * What the space shows while no board service runs: the rules line once the probe found older rules,
 * otherwise the usual wait (the probe or the start may still come) and, after [LOAD_TIMEOUT_MS], the
 * "cannot load" line. Opening the page asks the probe again after an "outdated" answer.
 */
enum class OnboardingNoService { LOADING, UNAVAILABLE, RULES_OUTDATED }

@Composable
fun rememberOnboardingNoService(viewModel: EventManagerViewModel, waiting: Boolean): OnboardingNoService {
    val outdated by viewModel.onboardingRulesOutdated.collectAsState()
    LaunchedEffect(Unit) { viewModel.onOnboardingPageOpened() }
    var timedOut by remember(waiting) { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        if (!waiting) return@LaunchedEffect
        delay(LOAD_TIMEOUT_MS)
        timedOut = true
    }
    return when {
        outdated -> OnboardingNoService.RULES_OUTDATED
        timedOut -> OnboardingNoService.UNAVAILABLE
        else -> OnboardingNoService.LOADING
    }
}

/**
 * The line shown when the published rules are too old for the space: what to publish for an organisation
 * admin, who can do it; that an admin must do it for anyone else.
 */
@Composable
fun onboardingRulesOutdatedText(isOrgAdmin: Boolean): String =
    if (isOrgAdmin) {
        stringResource(Res.string.onboarding_rules_outdated, NOCTULIST_FIRESTORE_RULES_VERSION)
    } else {
        stringResource(Res.string.onboarding_rules_outdated_member)
    }

/** The icon of the "rules too old" state, on the board and on the settings page: not the offline cloud. */
val OnboardingRulesIcon: ImageVector get() = Icons.Outlined.Shield

/**
 * Whether the signed-in account is an admin of the organisation, read from the server: null until known,
 * false when the read fails (the member wording is then shown).
 */
@Composable
private fun rememberIsOrgAdmin(): Boolean? {
    val platformContext = LocalPlatformContext.current
    var isOrgAdmin by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(platformContext) {
        isOrgAdmin = try {
            withContext(Dispatchers.Default) {
                val settings = settingsManagerFor(platformContext)
                settings.getBackendType() == BackendType.FIREBASE &&
                    FirebaseOrgAdminAccess.currentUserIsOrgAdmin(platformContext, settings)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }
    return isOrgAdmin
}

/**
 * The Intégration tab: the board of people who signed up, in their columns. [onOpenFormSettings] opens the settings
 * page of the space (where the form is linked); without it the empty board does not offer to link one.
 */
@Composable
fun OnboardingScreen(
    viewModel: EventManagerViewModel,
    isPhone: Boolean,
    modifier: Modifier = Modifier,
    onOpenFormSettings: (() -> Unit)? = null,
) {
    val service by viewModel.onboardingService.collectAsState()
    val readOnly = rememberOnboardingReadOnlyReason(viewModel)
    val noService = rememberOnboardingNoService(viewModel, waiting = service == null)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val compact = isPhone || maxWidth < 600.dp
        val motion = adminMotionOn()
        // The wait, the notices and the board replace each other with the admin pages' fade through.
        val phase: Any = service ?: noService
        AnimatedContent(
            targetState = phase,
            modifier = Modifier.fillMaxSize(),
            contentKey = { if (it is OnboardingService) OnboardingService::class else it },
            transitionSpec = { fadeThrough(motion) },
            label = "onboardingPhase",
        ) { shown ->
            if (shown is OnboardingService) {
                OnboardingServiceContent(viewModel, shown, compact, readOnly, onOpenFormSettings)
            } else {
                when (shown as OnboardingNoService) {
                    OnboardingNoService.LOADING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    OnboardingNoService.UNAVAILABLE -> UnavailableContent(compact)
                    OnboardingNoService.RULES_OUTDATED -> {
                        // Neither wording before the role is known: the same wait as while loading.
                        val isOrgAdmin = rememberIsOrgAdmin()
                        if (isOrgAdmin == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        } else {
                            RulesOutdatedContent(compact, onboardingRulesOutdatedText(isOrgAdmin))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingServiceContent(
    viewModel: EventManagerViewModel,
    service: OnboardingService,
    compact: Boolean,
    readOnly: OnboardingReadOnlyReason?,
    onOpenFormSettings: (() -> Unit)?,
) {
    val people by service.people.collectAsState()
    val board by service.board.collectAsState()
    val fields by service.fields.collectAsState()
    val load = rememberOnboardingLoad(service)

    val shownBoard = board
    val access = when {
        load == OnboardingLoad.LOADING -> OnboardingAccess.LOADING
        load == OnboardingLoad.UNAVAILABLE || shownBoard == null -> OnboardingAccess.UNAVAILABLE
        readOnly != null -> OnboardingAccess.READ_ONLY
        else -> OnboardingAccess.EDIT
    }
    val motion = adminMotionOn()
    // Read-only and editable share one key: the board stays and keeps its state between the two.
    AnimatedContent(
        targetState = access,
        modifier = Modifier.fillMaxSize(),
        contentKey = { if (it == OnboardingAccess.READ_ONLY || it == OnboardingAccess.EDIT) OnboardingAccess.EDIT else it },
        transitionSpec = { fadeThrough(motion) },
        label = "onboardingAccess",
    ) { shownAccess ->
        when (shownAccess) {
            OnboardingAccess.LOADING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            OnboardingAccess.UNAVAILABLE -> UnavailableContent(compact)
            OnboardingAccess.READ_ONLY, OnboardingAccess.EDIT -> if (shownBoard != null) {
                BoardContent(
                    viewModel = viewModel,
                    service = service,
                    board = shownBoard,
                    people = people,
                    fields = fields,
                    compact = compact,
                    editable = shownAccess == OnboardingAccess.EDIT,
                    readOnlyReason = if (shownAccess == OnboardingAccess.EDIT) null else readOnly,
                    onOpenFormSettings = onOpenFormSettings,
                )
            }
        }
    }
}

/** The line shown above the board when it has no one to show. */
private enum class BoardEmptyLine { LINK, EMPTY, NO_MATCH }

/** A dialog the board can show. */
private sealed interface ColumnDialog {
    data object Add : ColumnDialog
    data class Rename(val column: OnboardingColumn) : ColumnDialog
    data class Delete(val column: OnboardingColumn) : ColumnDialog

    /** Asks before deleting [people]: one by name, several by their count. */
    data class DeletePeople(val people: List<OnboardingPerson>) : ColumnDialog
}

/**
 * Bulk actions of the selection run here, not in the screen's scope: leaving the screen halfway does
 * not stop them with only some cards written.
 */
private val boardWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

@Composable
private fun BoardContent(
    viewModel: EventManagerViewModel,
    service: OnboardingService,
    board: OnboardingBoard,
    people: List<OnboardingPerson>,
    fields: List<OnboardingField>,
    compact: Boolean,
    editable: Boolean,
    readOnlyReason: OnboardingReadOnlyReason?,
    onOpenFormSettings: (() -> Unit)?,
) {
    val motion = adminMotionOn()
    val scope = rememberCoroutineScope()
    val source by service.source.collectAsState()
    val intake by service.intake.collectAsState()
    val ability by viewModel.onboardingCheckAbility.collectAsState()
    val checking by viewModel.onboardingChecking.collectAsState()
    val server by service.server.collectAsState()
    val localProblem by viewModel.onboardingLocalCheckProblem.collectAsState()
    // Null until known: the wording for someone who cannot act is used meanwhile.
    val isOrgAdmin = rememberIsOrgAdmin() == true
    val status = checkStatus(source, intake, ability, checking)
    val serverKnown = serverAlive(server, System.currentTimeMillis())
    val checkLine = checkLine(status, ability, source?.kind, isOrgAdmin, serverKnown)
    val localCode = localProblem?.takeIf { it.sourceKey == onboardingSourceKey(source) }?.code.orEmpty()
    val localLine = localCheckLine(status, ability, localCode, source?.kind, isOrgAdmin)
    var query by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf<ColumnDialog?>(null) }

    val all = remember(board, people, fields) { boardColumns(board, people, fields, "") }
    val shown = remember(all, board, people, fields, query) {
        if (query.isBlank()) all else boardColumns(board, people, fields, query)
    }
    val names = remember(people, fields) { people.associate { it.id to displayName(it, fields) } }
    val forms by viewModel.signupForms.collectAsState()
    val formsLoaded by viewModel.signupFormsLoaded.collectAsState()
    // Looked at again only when a sent link expires: no tick while no card waits for one.
    val now = rememberAccountClock { at -> nextAccountExpiry(people, forms, formsLoaded, at) }
    val accounts = remember(people, forms, formsLoaded, now) {
        val byId = forms.associateBy { it.formId }
        people.associate { it.id to accountState(it.account, byId[it.account.formId], formsLoaded, now) }
    }
    val activeCount = all.sumOf { it.cards.size }
    val shownCount = shown.sumOf { it.cards.size }
    val archiveCount = people.count { it.status == OnboardingStatus.ARCHIVED }

    var openId by remember { mutableStateOf<String?>(null) }
    // Saved: a theme or language change recreates the screen and must not close the window.
    var sendingId by rememberSaveable { mutableStateOf<String?>(null) }
    // The request open in the review window, by form id: from the fiche's « Relire » or the card's « À valider ».
    var reviewingId by rememberSaveable { mutableStateOf<String?>(null) }
    // The Workspace window, by card id. Saved like the form window; the password it may show is not.
    var workspaceId by rememberSaveable { mutableStateOf<String?>(null) }
    // Opened from « Terminer »: the window finishes what the creation left.
    var workspaceFinish by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var archivesOpen by remember { mutableStateOf(false) }
    // The selection mode: kept by organisation, ended when the screen leaves or the board turns read-only.
    var selection by remember(service) { mutableStateOf(BoardSelection.NONE) }
    // How many cards the last bulk action could not change; shown in the selection bar.
    var bulkFailed by remember(service) { mutableStateOf(0) }
    val activeIds = remember(all) { all.flatMapTo(HashSet()) { column -> column.cards.map { it.id } } }
    LaunchedEffect(activeIds) { selection = selection.pruned(activeIds) }
    LaunchedEffect(editable) {
        if (!editable) {
            selection = BoardSelection.NONE
            bulkFailed = 0
        }
    }
    val leaveSelection: () -> Unit = {
        selection = BoardSelection.NONE
        bulkFailed = 0
    }
    PlatformBackHandler(enabled = selection.active, onBack = leaveSelection)
    // The mode ends at once; the cards that could not be changed come back selected, with the count.
    val runBulk: (suspend () -> OnboardingBulkResult) -> Unit = { block ->
        leaveSelection()
        boardWrites.launch {
            val result = block()
            if (result.failedIds.isNotEmpty()) {
                selection = selection.withFailed(result.failedIds)
                bulkFailed = result.failedIds.size
            }
        }
    }
    val chosen = selectedInBoardOrder(selection.ids, all)
    // The count the bar keeps while it folds away, instead of « Aucune sélectionnée ».
    val barCount = remember { IntArray(1) }
    if (selection.active) barCount[0] = chosen.size
    val openAdd: () -> Unit = { if (editable) adding = true }
    val openArchives: () -> Unit = { archivesOpen = true }
    val openPerson: (OnboardingPerson) -> Unit = { openId = it.id }

    val write: (suspend () -> Boolean) -> Unit = { block -> scope.launch { block() } }
    val actions = OnboardingBoardActions(
        onOpen = openPerson,
        onToggleCheck = { person, checkId, on ->
            if (editable) write { service.setCheck(person.id, checkId, on) }
        },
        onMovePerson = { person, columnId ->
            if (editable) {
                val first = all.firstOrNull { it.column.id == columnId }?.cards?.firstOrNull { it.id != person.id }
                write { service.movePerson(person.id, columnId, before = null, after = first) }
            }
        },
        onRenameColumn = { column -> if (editable) dialog = ColumnDialog.Rename(column) },
        onMoveColumn = { column, by ->
            if (editable) {
                val from = board.columns.indexOfFirst { it.id == column.id }
                val to = from + by
                if (from >= 0 && to in board.columns.indices) {
                    val reordered = board.columns.toMutableList().apply { add(to, removeAt(from)) }
                    write { service.saveBoard(board.copy(columns = reordered)) }
                }
            }
        },
        onDeleteColumn = { column ->
            if (editable && column.id != board.arrivalColumnId) {
                val count = all.firstOrNull { it.column.id == column.id }?.cards?.size ?: 0
                if (count > 0) {
                    dialog = ColumnDialog.Delete(column)
                } else {
                    write { service.deleteColumn(column.id) }
                }
            }
        },
        onAddColumn = { if (editable && board.columns.size < OnboardingLimits.COLUMNS) dialog = ColumnDialog.Add },
        onReviewAccount = { person -> person.account.formId.takeIf { it.isNotBlank() }?.let { reviewingId = it } },
        onSelect = { person ->
            if (editable) {
                bulkFailed = 0
                selection = selection.start(person.id)
            }
        },
        onToggleSelected = { person -> selection = selection.toggle(person.id) },
        onSelectColumn = { column -> if (editable) selection = selection.addAll(column.cards.map { it.id }) },
        onArchivePerson = { person -> if (editable) write { service.archive(person.id) } },
        onDeletePerson = { person -> if (editable) dialog = ColumnDialog.DeletePeople(listOf(person)) },
    )
    val content = OnboardingBoardContent(
        columns = shown,
        arrivalColumnId = board.arrivalColumnId,
        checks = board.checks,
        nameOf = { names[it.id].orEmpty() },
        accountOf = { accounts[it.id] ?: AccountDisplay.NONE },
        selection = selection,
        entranceKey = query.trim(),
    )

    val drag = remember(service) { OnboardingDragState() }
    SideEffect {
        drag.enabled = editable
        drag.singleColumn = compact
        drag.fullColumns = all
        drag.shownColumns = shown
        drag.groupOf = { person -> dragGroup(person, selection, all) }
        drag.onDrop = { group, columnId, before, after ->
            when {
                !editable || group.isEmpty() -> Unit
                group.size == 1 -> write { service.movePerson(group[0].id, columnId, before, after) }
                // Several cards: the selection stays, so the same cards can be dragged on.
                else -> boardWrites.launch {
                    val result = service.movePeople(group.map { it.id }, columnId, before, after)
                    bulkFailed = result.failedIds.size
                    if (result.failedIds.isNotEmpty()) selection = selection.withFailed(result.failedIds)
                }
            }
        }
        // A card deleted or moved on another device during its drag ends the drag, unwritten.
        drag.onData()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                compact = compact,
                query = query,
                onQuery = { query = it },
                addEnabled = editable,
                onAdd = openAdd,
                status = checkLine?.let { line ->
                    { stacked ->
                        FormCheckStatus(
                            line = line,
                            local = localLine,
                            canCheck = ability == CheckAbility.CAN_CHECK,
                            running = checking,
                            // The same signals as every other action: the update lock and the server.
                            checkEnabled = editable,
                            onCheck = viewModel::checkOnboardingForm,
                            onOpenSettings = onOpenFormSettings,
                            maxLines = if (stacked) 3 else 2,
                        )
                    }
                },
            )
            if (readOnlyReason != null) ReadOnlyLine(readOnlyReason, compact)
            AnimatedVisibility(
                visible = selection.active && editable,
                enter = barEnter(motion),
                exit = barExit(motion),
            ) {
                OnboardingSelectionBar(
                    compact = compact,
                    count = barCount[0],
                    columns = board.columns,
                    arrivalColumnId = board.arrivalColumnId,
                    failed = bulkFailed,
                    onClose = leaveSelection,
                    onMove = { columnId ->
                        val movers = bulkMovers(chosen, columnId, all)
                        if (movers.isEmpty()) {
                            leaveSelection()
                        } else {
                            val moving = movers.map { it.id }.toSet()
                            val last = all.firstOrNull { it.column.id == columnId }?.cards?.lastOrNull { it.id !in moving }
                            runBulk { service.movePeople(movers.map { it.id }, columnId, before = last, after = null) }
                        }
                    },
                    onArchive = { runBulk { service.archivePeople(chosen.map { it.id }) } },
                    onDelete = { if (chosen.isNotEmpty()) dialog = ColumnDialog.DeletePeople(chosen) },
                    modifier = Modifier.padding(horizontal = if (compact) 16.dp else 24.dp).padding(bottom = 12.dp),
                )
            }
            val emptyLine = when {
                activeCount == 0 && source == null && onOpenFormSettings != null && isOrgAdmin -> BoardEmptyLine.LINK
                activeCount == 0 -> BoardEmptyLine.EMPTY
                shownCount == 0 && query.isNotBlank() -> BoardEmptyLine.NO_MATCH
                else -> null
            }
            // The line above the board comes, goes and changes with the admin pages' fade through.
            AnimatedContent(
                targetState = emptyLine,
                transitionSpec = {
                    fadeThrough(motion) using if (motion) SizeTransform { _, _ -> spring(dampingRatio = 0.9f, stiffness = 500f) } else null
                },
                label = "onboardingEmptyLine",
            ) { line ->
                when (line) {
                    BoardEmptyLine.LINK -> if (onOpenFormSettings != null) EmptyLinkLine(compact, onLink = onOpenFormSettings)
                    BoardEmptyLine.EMPTY -> EmptyLine(stringResource(Res.string.onboarding_empty), compact)
                    BoardEmptyLine.NO_MATCH -> EmptyLine(stringResource(Res.string.onboarding_search_empty), compact)
                    null -> Unit
                }
            }
            // The board's container: every drag position is in its pixels.
            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { drag.container = it }) {
                if (compact) {
                    OnboardingBoardPager(
                        content = content,
                        enabled = editable,
                        actions = actions,
                        modifier = Modifier.fillMaxSize(),
                        drag = drag,
                    )
                } else {
                    OnboardingBoardRow(
                        content = content,
                        enabled = editable,
                        actions = actions,
                        modifier = Modifier.fillMaxSize(),
                        drag = drag,
                    )
                }
                OnboardingDragOverlay(drag, content)
            }
            Footer(
                compact = compact,
                archiveCount = archiveCount,
                activeCount = activeCount,
                onArchives = openArchives,
            )
        }
        OnboardingPersonSheetHost(
            viewModel = viewModel,
            openId = openId,
            people = people,
            board = board,
            columns = all,
            fields = fields,
            editable = editable,
            service = service,
            onClose = { openId = null },
            onSendForm = { sendingId = it.id },
            onShowLink = { sendingId = it.id },
            onReview = { form -> reviewingId = form.formId },
            onWorkspace = {
                workspaceFinish = false
                workspaceId = it.id
            },
            onWorkspaceFinish = {
                workspaceFinish = true
                workspaceId = it.id
            },
        )
    }

    // An opened fiche reads its Workspace account once (at most once a minute): « Compte actif » after the first sign-in.
    LaunchedEffect(openId) { openId?.let(viewModel::refreshWorkspaceAccount) }

    val workspacePerson = workspaceId?.let { id -> people.firstOrNull { it.id == id } }
    // A Workspace run outlives its window: one still going on, or a password not read yet, opens its window again.
    val workspaceRuns by viewModel.workspaceRuns.runs.collectAsState()
    // Only the runs of the organisation this board shows: another organisation's result is never offered here.
    val heldRun = workspaceId?.let { id -> workspaceRuns[id]?.takeIf { it.orgId == service.orgId } }?.takeIf { it.needsReading }
    LaunchedEffect(workspaceRuns, workspaceId, service.orgId) {
        if (workspaceId == null) {
            viewModel.workspaceRuns.waiting(service.orgId).firstOrNull()?.let {
                workspaceFinish = false
                workspaceId = it
            }
        }
    }
    LaunchedEffect(workspaceId, workspacePerson == null, heldRun == null) {
        if (workspaceId != null && workspacePerson == null && heldRun == null) workspaceId = null
    }
    if (workspacePerson != null) {
        key(workspacePerson.id) {
            OnboardingWorkspaceDialog(
                viewModel = viewModel,
                orgId = service.orgId,
                person = workspacePerson,
                fields = fields,
                compact = compact,
                onDismiss = { workspaceId = null },
                finish = workspaceFinish,
            )
        }
    } else if (workspaceId != null && heldRun != null) {
        key(workspaceId) {
            WorkspaceHeldRunDialog(
                viewModel = viewModel,
                personId = workspaceId.orEmpty(),
                orgId = service.orgId,
                compact = compact,
                onDismiss = { workspaceId = null },
            )
        }
    }

    // « Envoyer le formulaire » and « Voir le lien » open the same window; it shows the link at once when the
    // card's form is open and in date. It follows the card live and closes when the card disappears.
    val sending = sendingId?.let { id -> people.firstOrNull { it.id == id } }
    LaunchedEffect(sendingId, sending == null) {
        if (sendingId != null && sending == null) sendingId = null
    }
    if (sending != null) {
        key(sending.id) {
            OnboardingSendFormDialog(
                viewModel = viewModel,
                person = sending,
                fields = fields,
                existing = forms.firstOrNull { sending.account.formId.isNotBlank() && it.formId == sending.account.formId },
                compact = compact,
                onDismiss = { sendingId = null },
            )
        }
    }

    // The review window follows its form live; it opens only on a form the list knows, and stays on it once seen
    // (a refused form is deleted a moment after the refusal, and the window still says so).
    val liveReviewed = reviewingId?.let { id -> forms.firstOrNull { it.formId == id } }
    var reviewedSeen by remember(reviewingId) { mutableStateOf<com.eventmanager.app.portal.SignupFormView?>(null) }
    if (liveReviewed != null && liveReviewed != reviewedSeen) SideEffect { reviewedSeen = liveReviewed }
    val reviewed = liveReviewed ?: reviewedSeen
    LaunchedEffect(reviewingId, formsLoaded, reviewed == null) {
        if (reviewingId != null && formsLoaded && reviewed == null) reviewingId = null
    }
    if (reviewed != null) {
        key(reviewed.formId) {
            SignupReviewDialog(viewModel = viewModel, form = reviewed, compact = compact, onDismiss = { reviewingId = null })
        }
    }

    // The one-time passwords of « Créer à la main », held by the view model: shown here whether or not the fiche
    // that asked for them is still open, one after the other.
    val cardGrant by viewModel.onboardingPortalGrant.collectAsState()
    cardGrant?.let { held ->
        key(held) {
            val (volunteer, result) = held
            PortalGrantResultDialog(viewModel, volunteer, result, onDismiss = { viewModel.consumeOnboardingPortalGrant() })
        }
    }

    if (adding) {
        OnboardingAddDialog(
            fields = fields,
            enabled = editable,
            onAdd = { values ->
                adding = false
                write { service.addPerson(values) }
            },
            onDismiss = { adding = false },
        )
    }
    if (archivesOpen) {
        OnboardingArchivesDialog(
            people = people,
            fields = fields,
            editable = editable,
            onRestore = { person -> if (editable) write { service.restore(person.id) } },
            onDelete = { person -> if (editable) write { service.delete(person.id) } },
            onDismiss = { archivesOpen = false },
        )
    }

    when (val shownDialog = dialog) {
        null -> Unit
        ColumnDialog.Add -> OnboardingColumnNameDialog(
            title = stringResource(Res.string.onboarding_column_add),
            initialName = "",
            confirmLabel = stringResource(Res.string.onboarding_add),
            onConfirm = { name ->
                dialog = null
                if (board.columns.size < OnboardingLimits.COLUMNS) {
                    val column = OnboardingColumn("c_" + NanoIdGenerator.generateGuestFormId(), name)
                    write { service.saveBoard(board.copy(columns = board.columns + column)) }
                }
            },
            onDismiss = { dialog = null },
        )
        is ColumnDialog.Rename -> OnboardingColumnNameDialog(
            title = stringResource(Res.string.onboarding_column_rename),
            initialName = shownDialog.column.name,
            confirmLabel = stringResource(Res.string.save),
            onConfirm = { name ->
                dialog = null
                val renamed = board.columns.map { if (it.id == shownDialog.column.id) it.copy(name = name) else it }
                if (renamed != board.columns) write { service.saveBoard(board.copy(columns = renamed)) }
            },
            onDismiss = { dialog = null },
        )
        is ColumnDialog.DeletePeople -> {
            val people = shownDialog.people
            val ids = people.map { it.id }
            val confirm: () -> Unit = {
                dialog = null
                if (editable) {
                    // From the selection: the mode ends, the cards not deleted come back selected.
                    if (selection.active) runBulk { service.deletePeople(ids) } else write { service.delete(ids.single()) }
                }
            }
            if (people.size == 1) {
                OnboardingDeleteDialog(
                    name = names[people[0].id].orEmpty().ifBlank { stringResource(Res.string.onboarding_no_name) },
                    onConfirm = confirm,
                    onDismiss = { dialog = null },
                )
            } else {
                OnboardingDeleteManyDialog(count = people.size, onConfirm = confirm, onDismiss = { dialog = null })
            }
        }
        is ColumnDialog.Delete -> OnboardingColumnDeleteDialog(
            arrivalName = board.columns.firstOrNull { it.id == board.arrivalColumnId }?.name.orEmpty(),
            onConfirm = {
                dialog = null
                write { service.deleteColumn(shownDialog.column.id) }
            },
            onDismiss = { dialog = null },
        )
    }
}

/** Title, state of the linked form ([status], absent without a form), search field and « Ajouter », as in the mockup. */
@Composable
private fun TopBar(
    compact: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    addEnabled: Boolean,
    onAdd: () -> Unit,
    /** Gets whether it sits on a line of its own (stacked), where it may take three lines. */
    status: (@Composable (stacked: Boolean) -> Unit)?,
) {
    // Measured from the bar's own width: the wide row only leaves enough room for the state from about 840 dp.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        TopBarLayout(
            stacked = compact || (status != null && maxWidth < TOP_BAR_STACK_BELOW),
            compact = compact,
            query = query,
            onQuery = onQuery,
            addEnabled = addEnabled,
            onAdd = onAdd,
            status = status,
        )
    }
}

/** Below this width the state of the form gets its own line under the title, as on a phone. */
private val TOP_BAR_STACK_BELOW = 840.dp

@Composable
private fun TopBarLayout(
    stacked: Boolean,
    compact: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    addEnabled: Boolean,
    onAdd: () -> Unit,
    /** Gets whether it sits on a line of its own (stacked), where it may take three lines. */
    status: (@Composable (stacked: Boolean) -> Unit)?,
) {
    if (stacked && !compact) {
        // A desktop window between 600 and 840 dp: title, search and « Ajouter » on one row, the state under it.
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Title(Modifier.weight(1f))
                SearchPill(query = query, onQuery = onQuery, modifier = Modifier.width(220.dp))
                AddButton(enabled = addEnabled, onClick = onAdd)
            }
            status?.invoke(true)
        }
    } else if (compact) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title(Modifier.weight(1f))
                AddButton(enabled = addEnabled, onClick = onAdd)
            }
            status?.invoke(true)
            SearchPill(query = query, onQuery = onQuery, modifier = Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Title()
            // The state follows the title; what is left of the width pushes the search field to the end.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { status?.invoke(false) }
            SearchPill(query = query, onQuery = onQuery, modifier = Modifier.width(220.dp))
            AddButton(enabled = addEnabled, onClick = onAdd)
        }
    }
}

@Composable
private fun Title(modifier: Modifier = Modifier) {
    // The title every admin page has: same size and weight as Bénévoles or Shifts.
    com.eventmanager.app.ui.components.admin.AdminPageTitle(stringResource(Res.string.onboarding_title), modifier)
}

@Composable
private fun AddButton(enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(start = 14.dp, end = 18.dp),
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.onboarding_add), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Rounded search field, as in the mockup: a filled pill with a search icon and a clear button. */
@Composable
internal fun SearchPill(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface)
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier,
        decorationBox = { field ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(com.eventmanager.app.ui.components.admin.adminFieldColor())
                    .border(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor(), CircleShape)
                    .padding(start = 14.dp, end = if (query.isEmpty()) 14.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(Res.string.onboarding_search),
                            style = textStyle,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(Res.string.numpad_clear),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

/** Why the board cannot be changed, in the same tinted box as the settings page. */
@Composable
private fun ReadOnlyLine(reason: OnboardingReadOnlyReason, compact: Boolean) {
    SettingsNotice(
        stringResource(onboardingReadOnlyMessage(reason)),
        modifier = Modifier
            .padding(horizontal = if (compact) 16.dp else 24.dp)
            .padding(bottom = 12.dp),
    )
}

/** One muted sentence above the board: nobody in progress, or no card matches the search. */
@Composable
private fun EmptyLine(text: String, compact: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 16.dp else 24.dp)
            .padding(bottom = 12.dp),
    )
}

/**
 * The count of people in progress, then the « Archives » pill at the end. The admin shell draws its
 * scanner button over the bottom start corner (and, on Android, the sync pill over the end one): the
 * footer keeps clear of them through [FooterStartClearance] and [FooterBottomClearance].
 */
@Composable
private fun Footer(compact: Boolean, archiveCount: Int, activeCount: Int, onArchives: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val edge = if (compact) 16.dp else 24.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = maxOf(edge, FooterStartClearance),
                end = edge,
                top = 10.dp,
                bottom = 14.dp + FooterBottomClearance,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.onboarding_in_progress, activeCount),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clip(CircleShape)
                .background(com.eventmanager.app.ui.components.admin.adminCardColor())
                .border(1.dp, com.eventmanager.app.ui.components.admin.adminBorderColor(), CircleShape)
                .clickable(role = Role.Button, onClick = onArchives)
                .padding(start = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Inventory2,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(Res.string.onboarding_archives),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.width(8.dp))
            CountPill(archiveCount)
        }
    }
}

/** Older rules: the title, then the tinted notice the settings page shows too, with the rules icon. */
@Composable
private fun RulesOutdatedContent(compact: Boolean, message: String) {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().padding(
                start = if (compact) 16.dp else 24.dp,
                end = if (compact) 16.dp else 24.dp,
                top = if (compact) 14.dp else 18.dp,
                bottom = 14.dp,
            ),
        ) { Title() }
        SettingsNotice(
            message,
            icon = OnboardingRulesIcon,
            modifier = Modifier
                .padding(horizontal = if (compact) 16.dp else 24.dp)
                .widthIn(max = 720.dp),
        )
    }
}

@Composable
private fun UnavailableContent(compact: Boolean, message: String = stringResource(Res.string.onboarding_unavailable)) {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().padding(
                start = if (compact) 16.dp else 24.dp,
                end = if (compact) 16.dp else 24.dp,
                top = if (compact) 14.dp else 18.dp,
                bottom = 14.dp,
            ),
        ) { Title() }
        Box(Modifier.fillMaxWidth().weight(1f).padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 420.dp),
                )
            }
        }
    }
}
