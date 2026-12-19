package com.eventmanager.app.data.remote

import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.GuestForm
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.repository.EventManagerRepository
import com.eventmanager.app.data.sync.InstitutionSettingsKeys
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.PlatformContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Desktop Firestore. macOS and Windows start on GitLive and fall back to REST when gRPC hangs.
 * Linux starts on REST: GitLive's gRPC channel crashes the process on the first pull.
 */
internal class DesktopFirestoreGateway(
    private val platformContext: PlatformContext?,
    private val settingsManager: SettingsManager?,
) : FirestoreGateway {
    private enum class Transport { GITLIVE, REST }

    private val gitlive by lazy { GitLiveFirestoreGateway(platformContext, settingsManager) }
    private val rest = when {
        platformContext != null && settingsManager != null ->
            DesktopFirestoreRestClient(platformContext, settingsManager)
        else -> null
    }

    @Volatile
    private var transport: Transport = if (
        desktopFirestorePrefersRest(
            System.getProperty("os.name").orEmpty(),
            System.getProperty("noctulist.firestore.transport"),
        )
    ) {
        Transport.REST
    } else {
        Transport.GITLIVE
    }

    @Volatile
    private var serverReachable = false

    private val listenerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var listenerWatchdog: CoroutineJob? = null
    private var changePoller: DesktopFirestoreRestChangePoller? = null
    private val gitLiveListenerConfirmed = AtomicBoolean(false)

    private var reachabilityListener: (() -> Unit)? = null

    private val watchedCollections = listOf(
        "guests",
        "volunteers",
        "jobs",
        "jobTypeConfigs",
        "venues",
        "salesItems",
        "transfers",
        "accounts",
        "institutionSettings",
        "metadata",
        "guestForms",
        "cloakroomCards",
    )

    override fun isAvailable(): Boolean {
        // Touching GitLive initializes the gRPC channel. On Linux that is the crash we avoid.
        if (transport == Transport.REST) return rest?.isReady() == true
        val gitLiveUp = runCatching { gitlive.isAvailable() }.getOrDefault(false)
        return gitLiveUp || rest?.isReady() == true
    }

    override fun isServerReachable(): Boolean = serverReachable

    override fun setServerReachabilityListener(listener: (() -> Unit)?) {
        reachabilityListener = listener
    }

    private fun noteServerReachable(fromServer: Boolean) {
        if (serverReachable == fromServer) return
        serverReachable = fromServer
        reachabilityListener?.invoke()
    }

    override suspend fun startOrgListeners(
        orgIds: List<String>,
        onChange: suspend (FirestoreRemoteChange) -> Unit,
    ) {
        val distinct = orgIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (distinct.isEmpty()) return
        stopOrgListeners()

        if (transport == Transport.REST || !gitlive.isAvailable()) {
            logTransport("listeners", Transport.REST)
            startRestPoller(distinct, onChange)
            return
        }

        transport = Transport.GITLIVE
        gitLiveListenerConfirmed.set(false)
        logTransport("listeners", Transport.GITLIVE)

        listenerWatchdog = listenerScope.launch {
            delay(GITLIVE_LISTENER_PROBE_MS)
            if (!gitLiveListenerConfirmed.get()) {
                println(
                    "Desktop Firestore: GitLive listeners did not confirm within " +
                        "${GITLIVE_LISTENER_PROBE_MS / 1000}s — switching to REST poller",
                )
                transport = Transport.REST
                gitlive.stopOrgListeners()
                startRestPoller(distinct, onChange)
            }
        }

        gitlive.startOrgListeners(distinct) { change ->
            gitLiveListenerConfirmed.set(true)
            transport = Transport.GITLIVE
            noteServerReachable(true)
            onChange(change)
        }
    }

    override fun stopOrgListeners() {
        listenerWatchdog?.cancel()
        listenerWatchdog = null
        if (transport != Transport.REST) {
            runCatching { gitlive.stopOrgListeners() }
        }
        changePoller?.stop()
        changePoller = null
        gitLiveListenerConfirmed.set(false)
        noteServerReachable(false)
    }

    private fun startRestPoller(
        orgIds: List<String>,
        onChange: suspend (FirestoreRemoteChange) -> Unit,
    ) {
        val client = rest ?: return
        val interval = FirestoreRealtimeCapability.listenerPollIntervalMs() ?: 20_000L
        changePoller = DesktopFirestoreRestChangePoller(
            client = client,
            orgIds = orgIds,
            collections = watchedCollections,
            pollIntervalMs = interval,
        ).also { poller ->
            poller.start { change ->
                noteServerReachable(true)
                onChange(change)
            }
        }
    }

    override suspend fun flushPendingWrites() {
        if (transport == Transport.REST) return
        try {
            gitlive.flushPendingWrites()
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Throwable) {
            markRestFallback("flush failed: ${e.message}")
        }
    }

    override suspend fun upsertDocument(
        orgId: String,
        collection: String,
        docId: String,
        data: Map<String, Any?>,
    ) = withContext(Dispatchers.IO) {
        val gitLiveOk = tryGitLive { gitlive.upsertDocument(orgId, collection, docId, data) }
        // Public pages read the server. GitLive set() can succeed on the local cache only, and
        // GitLive sometimes stores millis as strings — REST writes typed numbers and waits for HTTP 200.
        val restClient = rest
        if (collection in PUBLIC_PAGE_COLLECTIONS && restClient?.isReady() == true) {
            restClient.upsertDocument(orgId, collection, docId, data)
            noteServerReachable(true)
            return@withContext
        }
        if (gitLiveOk) {
            noteServerReachable(true)
            return@withContext
        }
        val client = rest ?: throw IllegalStateException("Firestore REST client not configured")
        client.upsertDocument(orgId, collection, docId, data)
        noteServerReachable(true)
    }

    override suspend fun getDocumentFromServer(
        orgId: String,
        collection: String,
        docId: String,
    ): Map<String, Any?>? = withContext(Dispatchers.IO) {
        if (orgId.isBlank() || collection.isBlank() || docId.isBlank()) return@withContext null
        val restClient = rest
        if (collection in PUBLIC_PAGE_COLLECTIONS && restClient?.isReady() == true) {
            val fromRest = runCatching { restClient.getDocument(orgId, collection, docId) }.getOrNull()
            if (fromRest != null) {
                noteServerReachable(true)
                return@withContext fromRest
            }
        }
        val fromGitLive = if (transport == Transport.REST) {
            null
        } else {
            try {
                withTimeoutOrNull(READ_TIMEOUT_MS) {
                    gitlive.getDocumentFromServer(orgId, collection, docId)
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Throwable) {
                markRestFallback("getDocument failed: ${e.message}")
                null
            }
        }
        if (fromGitLive != null) {
            noteServerReachable(true)
            return@withContext fromGitLive
        }
        val fromRest = rest?.let { client ->
            runCatching { client.getDocument(orgId, collection, docId) }.getOrNull()
        }
        if (fromRest != null) noteServerReachable(true)
        fromRest
    }

    override suspend fun readDocumentFromServerOrThrow(
        orgId: String,
        collection: String,
        docId: String,
    ): Map<String, Any?>? = withContext(Dispatchers.IO) {
        require(orgId.isNotBlank() && collection.isNotBlank() && docId.isNotBlank()) { "Blank document path" }
        if (transport != Transport.REST && gitlive.isAvailable()) {
            try {
                val answer = withTimeoutOrNull(READ_TIMEOUT_MS) {
                    Result.success(gitlive.readDocumentFromServerOrThrow(orgId, collection, docId))
                }
                if (answer != null) {
                    noteServerReachable(true)
                    return@withContext answer.getOrNull()
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Throwable) {
                // A refusal is an answer; anything else (gRPC errors included, as in tryGitLive) may still be answered over REST.
                if (isFirestorePermissionDenied(e)) throw e
            }
        }
        val client = rest ?: throw IllegalStateException("Firestore REST client is not ready")
        // Throws on a refusal or a network error; null only for a confirmed missing document (HTTP 404).
        val data = client.getDocument(orgId, collection, docId)
        noteServerReachable(true)
        data
    }

    override suspend fun deleteDocument(orgId: String, collection: String, docId: String) =
        withContext(Dispatchers.IO) {
            if (tryGitLive { gitlive.deleteDocument(orgId, collection, docId) }) {
                noteServerReachable(true)
                return@withContext
            }
            rest?.deleteDocument(orgId, collection, docId)
            noteServerReachable(true)
        }

    override suspend fun pullAllIntoRepository(
        orgId: String,
        repository: EventManagerRepository,
        collections: Collection<String>?,
    ) = withContext(Dispatchers.IO) {
        if (orgId.isBlank()) return@withContext
        if (tryGitLivePull { gitlive.pullAllIntoRepository(orgId, repository, collections) }) {
            noteServerReachable(true)
            return@withContext
        }
        pullAllViaRest(orgId, repository, collections)
    }

    private suspend fun tryGitLivePull(block: suspend () -> Unit): Boolean {
        if (transport == Transport.REST) return false
        if (!runCatching { gitlive.isAvailable() }.getOrDefault(false)) return false
        return try {
            val completed = withTimeoutOrNull(PULL_TIMEOUT_MS) {
                block()
                true
            }
            if (completed == true) return true
            markRestFallback("pullAll timed out")
            false
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Throwable) {
            markRestFallback("pullAll failed: ${e.message}")
            false
        }
    }

    private suspend fun pullAllViaRest(
        orgId: String,
        repository: EventManagerRepository,
        collections: Collection<String>?,
    ) {
        val client = rest ?: return
        markRestFallback("pullAll")
        val requested = collections
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
        val toPull = if (requested.isNullOrEmpty()) {
            watchedCollections
        } else {
            watchedCollections.filter { it in requested }
        }
        for (collection in toPull) {
            val docs = client.listCollection(orgId, collection)
            noteServerReachable(true)
            for ((docId, data) in docs) {
                if (data.isEmpty()) continue
                if (collection == "institutionSettings") {
                    val value = data["value"]?.toString().orEmpty()
                    val lm = when (val raw = data["lastModified"]) {
                        is Number -> raw.toLong()
                        is String -> raw.toLongOrNull() ?: System.currentTimeMillis()
                        else -> System.currentTimeMillis()
                    }
                    settingsManager?.applyInstitutionSettingFromRemote(docId, value, lm, sourceOrgId = orgId)
                    continue
                }
                if (collection == "metadata") continue
                FirestoreChangeApplier.apply(
                    FirestoreRemoteChange(
                        orgId = orgId,
                        collection = collection,
                        documentId = docId,
                        data = data,
                        deleted = false,
                    ),
                    repository,
                )
            }
        }
    }

    override suspend fun applyChangeToRepository(
        change: FirestoreRemoteChange,
        repository: EventManagerRepository,
    ) {
        FirestoreChangeApplier.apply(change, repository)
    }

    override suspend fun readBackendAnnouncement(orgId: String): InstitutionBackendAnnouncement? =
        withContext(Dispatchers.IO) {
            if (orgId.isBlank()) return@withContext null
            val fromGitLive = if (transport == Transport.REST) {
                null
            } else {
                try {
                    withTimeoutOrNull(READ_TIMEOUT_MS) {
                        gitlive.readBackendAnnouncement(orgId)
                    }
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    markRestFallback("readBackendAnnouncement failed: ${e.message}")
                    null
                }
            }
            if (fromGitLive != null) {
                noteServerReachable(true)
                return@withContext fromGitLive
            }
            val client = rest ?: return@withContext null
            markRestFallback("readBackendAnnouncement")
            runCatching {
                val data = client.getDocument(orgId, "metadata", "config") ?: return@withContext null
                val typeRaw = data["backendType"] as? String ?: return@withContext null
                noteServerReachable(true)
                InstitutionBackendAnnouncement(
                    backendType = BackendType.fromStorage(typeRaw),
                    migrationId = (data["migrationId"] as? String).orEmpty(),
                    migratedAt = (data["migratedAt"] as? Number)?.toLong()
                        ?: (data["migratedAt"] as? String)?.toLongOrNull()
                        ?: 0L,
                    migratedBy = (data["migratedBy"] as? String).orEmpty(),
                    firebaseOrgId = (data["firebaseOrgId"] as? String)?.takeIf { it.isNotBlank() },
                    sheetsSpreadsheetIdHint = (data["sheetsSpreadsheetIdHint"] as? String)
                        ?.takeIf { it.isNotBlank() },
                    firebaseProjectId = (data["firebaseProjectId"] as? String)?.takeIf { it.isNotBlank() },
                    firebaseApplicationId = (data["firebaseApplicationId"] as? String)?.takeIf { it.isNotBlank() },
                    firebaseWebClientId = (data["firebaseWebClientId"] as? String)?.takeIf { it.isNotBlank() },
                )
            }.getOrNull()
        }

    override suspend fun readMemberRole(orgId: String, uid: String): String? =
        readMemberRoleInternal(orgId, uid, fromServer = false)

    override suspend fun readMemberRoleFromServer(orgId: String, uid: String): String? =
        readMemberRoleInternal(orgId, uid, fromServer = true)

    override suspend fun isOrgAccessibleOnServer(orgId: String, uid: String): Boolean =
        readMemberRoleFromServer(orgId, uid) != null

    override suspend fun probeMembership(orgId: String, uid: String): MembershipProbe =
        withContext(Dispatchers.IO) {
            if (orgId.isBlank() || uid.isBlank() || isFirebaseOrgAllSentinel(orgId)) {
                return@withContext MembershipProbe.Unavailable
            }
            if (transport != Transport.REST && gitlive.isAvailable()) {
                val fromGitLive = withTimeoutOrNull(READ_TIMEOUT_MS) {
                    gitlive.probeMembership(orgId, uid)
                }
                if (fromGitLive != null && fromGitLive != MembershipProbe.Unavailable) {
                    noteServerReachable(true)
                    return@withContext fromGitLive
                }
            }
            val client = rest ?: return@withContext MembershipProbe.Unavailable
            markRestFallback("probeMembership")
            try {
                val data = client.getDocument(orgId, "members", uid)
                noteServerReachable(true)
                when {
                    data == null -> MembershipProbe.Absent
                    else -> MembershipProbe.Member(
                        data["role"]?.toString()?.trim()?.ifBlank { null }
                            ?: MemberRole.MEMBER.storageValue(),
                    )
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isFirestorePermissionDenied(e)) MembershipProbe.Denied
                else MembershipProbe.Unavailable
            }
        }

    override suspend fun listMembers(orgId: String): List<FirebaseTeamMemberListing> =
        withContext(Dispatchers.IO) {
            if (orgId.isBlank() || isFirebaseOrgAllSentinel(orgId)) return@withContext emptyList()
            val fromGitLive = if (transport == Transport.REST) {
                null
            } else {
                try {
                    withTimeoutOrNull(READ_TIMEOUT_MS) {
                        gitlive.listMembers(orgId)
                    }
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    markRestFallback("listMembers failed: ${e.message}")
                    null
                }
            }
            if (fromGitLive != null) {
                noteServerReachable(true)
                return@withContext fromGitLive
            }
            val client = rest ?: error("Firestore REST client not configured")
            markRestFallback("listMembers")
            runCatching {
                client.listCollection(orgId, "members")
                    .map { (_, data) ->
                        FirebaseTeamMemberListing(
                            email = data["email"]?.toString()?.trim()?.ifBlank { null },
                            role = data["role"]?.toString()?.trim()?.ifBlank { null },
                        )
                    }
                    .sortedWith(
                        compareBy<FirebaseTeamMemberListing> { MemberRole.fromStorage(it.role) != MemberRole.ADMIN }
                            .thenBy { it.email.orEmpty().lowercase() },
                    )
                    .also { noteServerReachable(true) }
            }.getOrElse { e ->
                println("Firebase team: listMembers failed: ${e.message}")
                throw e
            }
        }

    /** Server-only member rows including document ids (data layer only). */
    internal suspend fun listMemberRecords(orgId: String): List<FirestoreMemberRecord> =
        withContext(Dispatchers.IO) {
            if (orgId.isBlank() || isFirebaseOrgAllSentinel(orgId)) return@withContext emptyList()
            val fromGitLive = if (transport == Transport.REST) {
                null
            } else {
                try {
                    withTimeoutOrNull(READ_TIMEOUT_MS) { gitlive.listMemberRecords(orgId) }
                } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    markRestFallback("listMemberRecords failed: ${e.message}")
                    null
                }
            }
            if (fromGitLive != null) {
                noteServerReachable(true)
                return@withContext fromGitLive
            }
            val client = rest ?: error("NOT_READY")
            markRestFallback("listMemberRecords")
            client.listCollection(orgId, "members")
                .map { (docId, data) ->
                    FirestoreMemberRecord(
                        uid = docId,
                        email = data["email"]?.toString()?.trim()?.ifBlank { null },
                        role = data["role"]?.toString()?.trim()?.ifBlank { null },
                    )
                }
                .also { noteServerReachable(true) }
        }

    override suspend fun writeBackendAnnouncement(
        orgId: String,
        announcement: InstitutionBackendAnnouncement,
    ) {
        if (tryGitLive { gitlive.writeBackendAnnouncement(orgId, announcement) }) return
        markRestFallback("writeBackendAnnouncement")
        upsertDocument(
            orgId,
            "institutionSettings",
            InstitutionSettingsKeys.BACKEND_TYPE,
            mapOf(
                "value" to announcement.backendType.name,
                "lastModified" to announcement.migratedAt,
            ),
        )
        upsertDocument(
            orgId,
            "metadata",
            "config",
            mapOf(
                "backendType" to announcement.backendType.name,
                "migrationId" to announcement.migrationId,
                "migratedAt" to announcement.migratedAt,
                "migratedBy" to announcement.migratedBy,
                "firebaseOrgId" to announcement.firebaseOrgId,
                "sheetsSpreadsheetIdHint" to announcement.sheetsSpreadsheetIdHint,
                "firebaseProjectId" to announcement.firebaseProjectId,
                "firebaseApplicationId" to announcement.firebaseApplicationId,
                "firebaseWebClientId" to announcement.firebaseWebClientId,
            ),
        )
    }

    override suspend fun runPeopleCounterTransaction(
        orgId: String,
        venueName: String,
        count: Int,
        deviceId: String,
        writerAccountEmail: String,
        lastModified: Long,
    ) {
        try {
            withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
                gitlive.runPeopleCounterTransaction(
                    orgId, venueName, count, deviceId, writerAccountEmail, lastModified,
                )
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Throwable) {
            markRestFallback("people counter failed: ${e.message}")
        }
    }

    override suspend fun runLedgerTransaction(
        orgId: String,
        transfer: AccountTransfer,
        holderKey: String,
        newBalance: Double,
        buffer: Double,
    ): LedgerCommitResult = try {
        withTimeoutOrNull(TRANSACTION_TIMEOUT_MS) {
            gitlive.runLedgerTransaction(orgId, transfer, holderKey, newBalance, buffer)
        } ?: LedgerCommitResult.Unknown
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (e: Throwable) {
        markRestFallback("ledger failed: ${e.message}")
        LedgerCommitResult.Unknown
    }

    override fun guestToMap(guest: Guest) = gitlive.guestToMap(guest)
    override fun volunteerToMap(volunteer: Volunteer) = gitlive.volunteerToMap(volunteer)
    override fun jobToMap(job: Job) = gitlive.jobToMap(job)
    override fun jobTypeToMap(config: JobTypeConfig) = gitlive.jobTypeToMap(config)
    override fun venueToMap(venue: VenueEntity) = gitlive.venueToMap(venue)
    override fun salesItemToMap(item: SalesSheetItem) = gitlive.salesItemToMap(item)
    override fun transferToMap(transfer: AccountTransfer) = gitlive.transferToMap(transfer)
    override fun guestFormToMap(form: GuestForm) = gitlive.guestFormToMap(form)

    private suspend fun readMemberRoleInternal(
        orgId: String,
        uid: String,
        fromServer: Boolean,
    ): String? = withContext(Dispatchers.IO) {
        if (orgId.isBlank() || uid.isBlank()) return@withContext null
        val fromGitLive = if (transport == Transport.REST) {
            null
        } else {
            try {
                withTimeoutOrNull(READ_TIMEOUT_MS) {
                    if (fromServer) gitlive.readMemberRoleFromServer(orgId, uid)
                    else gitlive.readMemberRole(orgId, uid)
                }
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Throwable) {
                markRestFallback("readMemberRole failed: ${e.message}")
                null
            }
        }
        if (fromGitLive != null) {
            noteServerReachable(true)
            return@withContext fromGitLive
        }
        val client = rest ?: return@withContext null
        markRestFallback("readMemberRole")
        runCatching {
            val data = client.getDocument(orgId, "members", uid) ?: return@withContext null
            noteServerReachable(true)
            data["role"]?.toString()?.trim()?.ifBlank { null }
        }.getOrNull()
    }

    private suspend fun tryGitLive(block: suspend () -> Unit): Boolean {
        if (transport == Transport.REST || !gitlive.isAvailable()) return false
        return try {
            val completed = withTimeoutOrNull(WRITE_TIMEOUT_MS) {
                block()
                true
            }
            if (completed == true) return true
            markRestFallback("gitlive call timed out")
            false
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            markRestFallback("gitlive call error: ${e.message}")
            false
        }
    }

    private fun markRestFallback(reason: String) {
        if (transport == Transport.GITLIVE) {
            println("Desktop Firestore: GitLive $reason failed — using REST for subsequent calls")
            transport = Transport.REST
        }
    }

    private fun logTransport(feature: String, mode: Transport) {
        println("Desktop Firestore: $feature via ${mode.name}")
    }

    companion object {
        /** Read by anonymous public pages: always write and read them on the server via REST. */
        private val PUBLIC_PAGE_COLLECTIONS = setOf("guestForms", "photoRequests")
        private const val GITLIVE_LISTENER_PROBE_MS = 45_000L
        private const val PULL_TIMEOUT_MS = 120_000L
        private const val READ_TIMEOUT_MS = 30_000L
        private const val WRITE_TIMEOUT_MS = 45_000L
        private const val TRANSACTION_TIMEOUT_MS = 30_000L
    }
}
