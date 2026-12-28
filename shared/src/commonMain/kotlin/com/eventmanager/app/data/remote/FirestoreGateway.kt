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

data class FirestoreRemoteChange(
    val orgId: String,
    val collection: String,
    val documentId: String,
    val data: Map<String, Any?>?,
    val deleted: Boolean,
)

data class FirebaseTeamMemberListing(
    val email: String?,
    val role: String?,
)

/**
 * Internal member row including Firestore document id. Never expose [uid] to UI or local settings.
 */
internal data class FirestoreMemberRecord(
    val uid: String,
    val email: String?,
    val role: String?,
)

/**
 * Server-confirmed membership state for `orgs/{orgId}/members/{uid}`.
 *
 * [Absent] and [Denied] must never be collapsed together: bootstrapping an org admin on top of a
 * [Denied] probe rewrites an existing member doc as `role: admin`, which the rules refuse and
 * which would otherwise wipe the org invitation code.
 */
sealed class MembershipProbe {
    data class Member(val role: String) : MembershipProbe()

    /** The server confirmed the member document does not exist. */
    data object Absent : MembershipProbe()

    /** The server refused the read (rules not published, email domain not allowed, ...). */
    data object Denied : MembershipProbe()

    /** Offline, timed out, or Firestore not configured — membership is unknown, do not write. */
    data object Unavailable : MembershipProbe()
}

/**
 * Result of an append-only POS/ledger Firestore transaction.
 *
 * [Unknown] is not a failure: the write may already be on the server (timeout after commit).
 */
enum class LedgerCommitResult {
    Accepted,
    RejectedInsufficientFunds,
    Unknown,
}

/**
 * Abstraction over GitLive Firestore so Desktop spike / missing config can no-op safely.
 */
interface FirestoreGateway {
    fun isAvailable(): Boolean
    /** True when the last Firestore snapshot was confirmed by the server (not cache-only). */
    fun isServerReachable(): Boolean = false
    fun setServerReachabilityListener(listener: (() -> Unit)?) {}
    suspend fun startOrgListeners(orgIds: List<String>, onChange: suspend (FirestoreRemoteChange) -> Unit)
    fun stopOrgListeners()
    suspend fun flushPendingWrites()
    suspend fun upsertDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>)
    suspend fun deleteDocument(orgId: String, collection: String, docId: String)
    /** Server-backed get. Null when the document is missing or the server cannot be reached. */
    suspend fun getDocumentFromServer(orgId: String, collection: String, docId: String): Map<String, Any?>? = null

    /**
     * Server-backed get with a definite answer: the document, or null only when the server confirmed it is
     * missing. Throws when the read is refused, the server cannot be reached, or the gateway cannot ask it.
     */
    suspend fun readDocumentFromServerOrThrow(orgId: String, collection: String, docId: String): Map<String, Any?>? =
        throw IllegalStateException("Server reads are not available")

    /**
     * Writes [data] exactly as given: no legacy `json` envelope, no flattening. Used for documents
     * read by the public pages (volunteer portal), whose shape the Firestore rules check.
     */
    suspend fun setPlainDocument(
        orgId: String,
        collection: String,
        docId: String,
        data: Map<String, Any?>,
        merge: Boolean = true,
    ) = upsertDocument(orgId, collection, docId, data)

    /**
     * Live view of a whole small collection (`orgs/{orgId}/{collection}`): [onSnapshot] gets every
     * document each time something changes. Null when Firestore is unavailable. Close to stop.
     */
    fun listenCollection(
        orgId: String,
        collection: String,
        onSnapshot: suspend (List<Pair<String, Map<String, Any?>>>) -> Unit,
    ): AutoCloseable? = null

    /**
     * Live view of the documents of `orgs/{orgId}/{collection}` whose string [field] lies between [from]
     * and [to] (both included), for collections that grow forever. Null when Firestore is unavailable.
     */
    fun listenCollectionRange(
        orgId: String,
        collection: String,
        field: String,
        from: String,
        to: String,
        onSnapshot: suspend (List<Pair<String, Map<String, Any?>>>) -> Unit,
    ): AutoCloseable? = null

    /** One read of the same range as [listenCollectionRange]. Throws when the read fails. */
    suspend fun queryCollectionRange(
        orgId: String,
        collection: String,
        field: String,
        from: String,
        to: String,
    ): List<Pair<String, Map<String, Any?>>> = emptyList()

    /**
     * Transaction: when the document exists and [claimable] accepts its current data, merges
     * [claimFields] into it and returns the data as it was. Null otherwise — someone else won.
     * Lets several devices race for the same portal request without processing it twice.
     */
    suspend fun claimDocument(
        orgId: String,
        collection: String,
        docId: String,
        claimable: (Map<String, Any?>) -> Boolean,
        claimFields: Map<String, Any?>,
    ): Map<String, Any?>? = null

    /**
     * Transaction: writes [data] only when the document does not exist. True when this call created it,
     * false when it was already there. Throws when the transaction fails (offline, refused, update lock).
     */
    suspend fun createDocumentIfAbsent(orgId: String, collection: String, docId: String, data: Map<String, Any?>): Boolean = false

    suspend fun pullAllIntoRepository(
        orgId: String,
        repository: EventManagerRepository,
        collections: Collection<String>? = null,
    )
    suspend fun applyChangeToRepository(change: FirestoreRemoteChange, repository: EventManagerRepository)
    suspend fun readBackendAnnouncement(orgId: String): InstitutionBackendAnnouncement?
    suspend fun readMemberRole(orgId: String, uid: String): String?
    /** Member role from the Firestore server (not the local cache). */
    suspend fun readMemberRoleFromServer(orgId: String, uid: String): String? = readMemberRole(orgId, uid)
    /** Confirms membership against the Firestore server (avoids optimistic offline cache). */
    suspend fun isOrgAccessibleOnServer(orgId: String, uid: String): Boolean

    /**
     * Server-confirmed membership, distinguishing "no member doc" from "read refused" and from
     * "cannot reach the server". Callers decide between bootstrap, join, and doing nothing.
     */
    suspend fun probeMembership(orgId: String, uid: String): MembershipProbe {
        if (!isAvailable()) return MembershipProbe.Unavailable
        val role = readMemberRoleFromServer(orgId, uid)?.takeIf { it.isNotBlank() }
            ?: return MembershipProbe.Unavailable
        return MembershipProbe.Member(role)
    }
    suspend fun listMembers(orgId: String): List<FirebaseTeamMemberListing> = emptyList()
    suspend fun writeBackendAnnouncement(orgId: String, announcement: InstitutionBackendAnnouncement)
    suspend fun runPeopleCounterTransaction(
        orgId: String,
        venueName: String,
        count: Int,
        deviceId: String,
        writerAccountEmail: String = "",
        lastModified: Long = 0L,
    )
    /**
     * Append-only ledger write. [LedgerCommitResult.Unknown] means the client cannot tell whether
     * the server committed (timeout). Callers must retry the *same* [AccountTransfer.sourceReference]
     * instead of creating a second sale.
     */
    suspend fun runLedgerTransaction(
        orgId: String,
        transfer: AccountTransfer,
        holderKey: String,
        newBalance: Double,
        buffer: Double,
    ): LedgerCommitResult

    fun guestToMap(guest: Guest): Map<String, Any?>
    fun volunteerToMap(volunteer: Volunteer): Map<String, Any?>
    fun jobToMap(job: Job): Map<String, Any?>
    fun jobTypeToMap(config: JobTypeConfig): Map<String, Any?>
    fun venueToMap(venue: VenueEntity): Map<String, Any?>
    fun salesItemToMap(item: SalesSheetItem): Map<String, Any?>
    fun transferToMap(transfer: AccountTransfer): Map<String, Any?>
    fun guestFormToMap(form: GuestForm): Map<String, Any?>
}

/** Safe default when Firebase is not configured — used for Sheets-only installs. */
open class NoOpFirestoreGateway : FirestoreGateway {
    override fun isAvailable(): Boolean = false
    override suspend fun startOrgListeners(orgIds: List<String>, onChange: suspend (FirestoreRemoteChange) -> Unit) {}
    override fun stopOrgListeners() {}
    override suspend fun flushPendingWrites() {}
    override suspend fun upsertDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>) {}
    override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {}
    override suspend fun pullAllIntoRepository(
        orgId: String,
        repository: EventManagerRepository,
        collections: Collection<String>?,
    ) {}
    override suspend fun applyChangeToRepository(change: FirestoreRemoteChange, repository: EventManagerRepository) {}
    override suspend fun readBackendAnnouncement(orgId: String): InstitutionBackendAnnouncement? = null
    override suspend fun readMemberRole(orgId: String, uid: String): String? = null
    override suspend fun isOrgAccessibleOnServer(orgId: String, uid: String): Boolean = false
    override suspend fun writeBackendAnnouncement(orgId: String, announcement: InstitutionBackendAnnouncement) {}
    override suspend fun runPeopleCounterTransaction(
        orgId: String,
        venueName: String,
        count: Int,
        deviceId: String,
        writerAccountEmail: String,
        lastModified: Long,
    ) {}
    override suspend fun runLedgerTransaction(
        orgId: String,
        transfer: AccountTransfer,
        holderKey: String,
        newBalance: Double,
        buffer: Double,
    ): LedgerCommitResult = LedgerCommitResult.Unknown

    override fun guestToMap(guest: Guest) = mapOf("nanoId" to guest.nanoId, "name" to guest.name)
    override fun volunteerToMap(volunteer: Volunteer) = mapOf("id" to volunteer.id, "name" to volunteer.name)
    override fun jobToMap(job: Job) = mapOf(
        "jobNanoId" to job.jobNanoId,
        "volunteerId" to job.volunteerId,
        "jobTypeName" to job.jobTypeName,
    )
    override fun jobTypeToMap(config: JobTypeConfig) = mapOf("name" to config.name)
    override fun venueToMap(venue: VenueEntity) = mapOf("name" to venue.name)
    override fun salesItemToMap(item: SalesSheetItem) = mapOf("name" to item.name)
    override fun transferToMap(transfer: AccountTransfer) = mapOf(
        "transferId" to transfer.transferId,
        "sourceReference" to transfer.sourceReference,
        "amount" to transfer.amount,
    )
    override fun guestFormToMap(form: GuestForm) = mapOf("formId" to form.formId)
}
