package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.remote.NoOpFirestoreGateway
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * In-memory Firestore: documents per "collection/id", listeners fed by the test. Background
 * publish coroutines write while the test reads, so every collection here is thread-safe.
 */
internal class FakeGateway : NoOpFirestoreGateway() {
    val docs: MutableMap<String, Map<String, Any?>> = ConcurrentHashMap()
    val deleted: MutableList<String> = CopyOnWriteArrayList()
    val listeners: MutableMap<String, suspend (List<Pair<String, Map<String, Any?>>>) -> Unit> = ConcurrentHashMap()
    var claimsRefused = false
    var failApprovalWrites = false
    var qrWrites = 0
    var qrDeleteFailures = 0
    /** Every write, as "collection/id", in order. */
    val writes: MutableList<String> = CopyOnWriteArrayList()
    /** Every plain write with the data it sent, in order. */
    val payloads: MutableList<Pair<String, Map<String, Any?>>> = CopyOnWriteArrayList()
    /** Makes [setPlainDocument] and [createDocumentIfAbsent] fail as if offline or refused. */
    @Volatile var refuseWrites = false
    /** "collection/id" keys whose writes the rules refuse (permission denied). */
    val deniedPaths: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Whether the last snapshot came from the server. False by default, as the real gateway before its first snapshot. */
    @Volatile var serverReachable = false
    /** Runs after each plain write or delete is applied, with its "collection/id" (a snapshot or a call landing mid-operation). */
    @Volatile var afterWrite: (suspend (String) -> Unit)? = null
    /** Makes [getDocumentFromServer] fail as if the server could not be reached. */
    @Volatile var failServerReads = false
    /** "collection/id" keys whose server reads the rules refuse (permission denied). */
    val deniedReads: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    override fun isAvailable() = true

    override fun isServerReachable() = serverReachable

    override suspend fun setPlainDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>, merge: Boolean) {
        val key = "$collection/$docId"
        if (collection == "certificateApprovals" && failApprovalWrites) throw IllegalStateException("offline")
        if (refuseWrites) throw IllegalStateException("offline")
        if (key in deniedPaths) throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        if (collection == "volunteerPortalQr") qrWrites++
        writes += key
        payloads += key to data
        // Firestore merges map fields key by key, so a merge write here is deep too.
        synchronized(docs) { docs[key] = if (merge) deepMerge(docs[key].orEmpty(), data) else data }
        afterWrite?.invoke(key)
    }

    override suspend fun createDocumentIfAbsent(orgId: String, collection: String, docId: String, data: Map<String, Any?>): Boolean {
        if (refuseWrites) throw IllegalStateException("offline")
        val key = "$collection/$docId"
        if (key in deniedPaths) throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        synchronized(docs) {
            if (docs.containsKey(key)) return false
            writes += key
            payloads += key to data
            docs[key] = data
        }
        return true
    }

    override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
        if (collection == "volunteerPortalQr" && qrDeleteFailures > 0) {
            qrDeleteFailures--
            throw IllegalStateException("offline")
        }
        docs.remove("$collection/$docId")
        deleted += "$collection/$docId"
        afterWrite?.invoke("$collection/$docId")
    }

    override suspend fun getDocumentFromServer(orgId: String, collection: String, docId: String): Map<String, Any?>? {
        if (failServerReads) throw IllegalStateException("offline")
        return docs["$collection/$docId"]
    }

    override suspend fun readDocumentFromServerOrThrow(orgId: String, collection: String, docId: String): Map<String, Any?>? {
        if (failServerReads) throw IllegalStateException("offline")
        val key = "$collection/$docId"
        if (key in deniedReads) throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        return docs[key]
    }

    override fun listenCollection(
        orgId: String,
        collection: String,
        onSnapshot: suspend (List<Pair<String, Map<String, Any?>>>) -> Unit,
    ): AutoCloseable {
        listeners[collection] = onSnapshot
        return AutoCloseable { listeners.remove(collection) }
    }

    override suspend fun claimDocument(
        orgId: String,
        collection: String,
        docId: String,
        claimable: (Map<String, Any?>) -> Boolean,
        claimFields: Map<String, Any?>,
    ): Map<String, Any?>? {
        if (claimsRefused) return null
        val key = "$collection/$docId"
        // The real gateway swallows a refused transaction and answers null.
        if (key in deniedPaths) return null
        synchronized(docs) {
            val current = docs[key] ?: return null
            if (!claimable(current)) return null
            docs[key] = if (deepMergeClaims) deepMerge(current, claimFields) else current + claimFields
            writes += key
            payloads += key to claimFields
            return current
        }
    }

    /** Claims merge map fields key by key, as a Firestore `set(merge = true)` may; off: a map field is replaced whole. */
    @Volatile var deepMergeClaims = false

    private fun deepMerge(base: Map<String, Any?>, patch: Map<String, Any?>): Map<String, Any?> {
        val out = base.toMutableMap()
        for ((k, v) in patch) {
            val old = out[k]
            @Suppress("UNCHECKED_CAST")
            out[k] = if (v is Map<*, *> && old is Map<*, *>) {
                deepMerge(old as Map<String, Any?>, v as Map<String, Any?>)
            } else {
                v
            }
        }
        return out
    }

    suspend fun push(collection: String) {
        val prefix = "$collection/"
        val snapshot = docs.filterKeys { it.startsWith(prefix) }.map { (k, v) -> k.removePrefix(prefix) to v }
        listeners[collection]!!.invoke(snapshot)
    }
}

internal class FakeHost(initial: List<Volunteer>) : VolunteerPortalHost {
    val volunteers = initial.toMutableList()
    val created = mutableListOf<Volunteer>()
    val mailed = mutableListOf<Volunteer>()
    val storage = mutableMapOf<String, ByteArray>()
    var canMail = true
    var mailSubject = "Your QR code"
    var mailTemplateEnabled = true
    var guestMailSubject = "Your guest QR code"
    var guestMailTemplateEnabled = true
    var googleEnabled = true
    var qrEnabled = true
    var googleDomains = listOf("asso.ch")
    private var pending = emptyList<VolunteerSignupForm>()
    private var hashes = emptyMap<String, String>()

    override val deviceId = "device-1"
    override fun apiKey() = "key"
    override fun currencyCode() = "CHF"
    override fun associationName() = "Asso"
    var dateOffset = 0
    var venues: Set<String> = emptySet()
    var catalog: List<com.eventmanager.app.data.models.VenueAccess> = emptyList()
    val addedBatches = mutableListOf<com.eventmanager.app.data.models.ManualTemporaryGuestBatch>()
    override fun activeVenueNames(): Set<String> = venues
    override fun venueAccessCatalog(): List<com.eventmanager.app.data.models.VenueAccess> = catalog
    override suspend fun addTemporaryGuests(batch: com.eventmanager.app.data.models.ManualTemporaryGuestBatch): Boolean {
        addedBatches += batch
        return true
    }
    override suspend fun deleteTemporaryGuest(guest: Guest): Boolean = guests.removeAll { it.nanoId == guest.nanoId }
    override fun dateOffsetHours() = dateOffset
    var portalValidate = false
    override fun portalValidateEnabled() = portalValidate
    val forms = mutableListOf<com.eventmanager.app.data.models.GuestForm>()
    override suspend fun guestForms() = forms.toList()
    data class AcceptedReview(
        val form: com.eventmanager.app.data.models.GuestForm,
        val people: List<com.eventmanager.app.data.models.ManualTemporaryGuestEntry>,
        val contactEmail: String,
        val phone: String,
        val notes: String,
        val reviewedBy: String,
    )
    val acceptedReviews = mutableListOf<AcceptedReview>()
    val rejectedReviews = mutableListOf<Pair<com.eventmanager.app.data.models.GuestForm, String>>()
    val removedReviews = mutableListOf<Pair<com.eventmanager.app.data.models.GuestForm, String>>()
    var acceptResult = GuestReviewOutcome.DONE
    var removeResult = GuestReviewOutcome.DONE
    var rejectResult = GuestReviewOutcome.DONE
    override suspend fun acceptGuestFormFromPortal(
        form: com.eventmanager.app.data.models.GuestForm,
        people: List<com.eventmanager.app.data.models.ManualTemporaryGuestEntry>,
        contactEmail: String,
        phone: String,
        notes: String,
        reviewedBy: String,
    ): GuestReviewOutcome {
        if (acceptResult == GuestReviewOutcome.DONE) acceptedReviews += AcceptedReview(form, people, contactEmail, phone, notes, reviewedBy)
        return acceptResult
    }
    override suspend fun acceptGuestFormRemovalFromPortal(form: com.eventmanager.app.data.models.GuestForm, reviewedBy: String): GuestReviewOutcome {
        if (removeResult == GuestReviewOutcome.DONE) removedReviews += form to reviewedBy
        return removeResult
    }
    override suspend fun rejectGuestFormFromPortal(form: com.eventmanager.app.data.models.GuestForm, reviewedBy: String): GuestReviewOutcome {
        if (rejectResult == GuestReviewOutcome.DONE) rejectedReviews += form to reviewedBy
        return rejectResult
    }
    override fun institutionLogoPng() = ""
    override fun profilePhotosEnabled() = true
    override fun portalGoogleEnabled() = googleEnabled
    override fun portalGoogleDomains() = googleDomains
    var googleTemplate = ""
    var googleAny = false
    override fun portalGoogleAnyAccount() = googleAny
    override fun portalGoogleAddressTemplate() = googleTemplate
    override fun portalQrEnabled() = qrEnabled
    var certificateOn = false
    var certTemplate: com.eventmanager.app.portal.certificate.CertificateTemplate? = null
    override fun certificateEnabled() = certificateOn
    override fun certificateTemplate() = certTemplate
    var benefitsOn = false
    var benefitsDoc: com.eventmanager.app.portal.info.InfoDoc? = null
    override fun benefitsInfoEnabled() = benefitsOn
    override fun benefitsInfo() = benefitsDoc
    override suspend fun volunteers() = volunteers.toList()
    override suspend fun createVolunteer(volunteer: Volunteer, photo: ByteArray?): Volunteer {
        created += volunteer
        volunteers += volunteer
        return volunteer
    }
    override suspend fun saveVolunteer(volunteer: Volunteer): Boolean {
        val i = volunteers.indexOfFirst { it.id == volunteer.id }
        if (i < 0) return false
        volunteers[i] = volunteer
        return true
    }
    val attached = mutableListOf<Pair<String, ByteArray>>()
    override suspend fun attachVolunteerPhoto(volunteer: Volunteer, bytes: ByteArray): Boolean {
        attached += volunteer.id to bytes
        return true
    }
    override suspend fun downloadStorage(path: String) = storage[path]
    /** Storage paths uploaded and deleted, in order. */
    val storageUploads = mutableListOf<String>()
    val storageDeletes = mutableListOf<String>()
    override suspend fun uploadStorageJpeg(path: String, bytes: ByteArray): Boolean {
        storageUploads += path
        storage[path] = bytes
        return true
    }
    /** Paths whose delete fails (the object stays). */
    val failingStorageDeletes: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    override suspend fun deleteStorage(path: String): Boolean {
        if (path in failingStorageDeletes) return false
        storageDeletes += path
        storage.remove(path)
        return true
    }
    /** Photo bytes by volunteer id; none by default. */
    val volunteerPhotos = mutableMapOf<String, ByteArray>()
    override suspend fun volunteerPhotoBytes(volunteer: Volunteer): ByteArray? = volunteerPhotos[volunteer.id]

    val guests = mutableListOf<Guest>()
    var guestSpace = false
    var tempSpace = false
    var tempCredits = false
    /** Photo bytes by guest nanoId; none by default. */
    val guestPhotos = mutableMapOf<String, ByteArray>()
    override fun guestPortalEnabled() = guestSpace
    override fun temporaryGuestPortalEnabled() = tempSpace
    override fun temporaryGuestCreditsEnabled() = tempCredits
    override suspend fun guests() = guests.toList()
    override suspend fun guestPhotoBytes(guest: Guest): ByteArray? = guestPhotos[guest.nanoId]
    override suspend fun saveGuest(guest: Guest): Boolean {
        val i = guests.indexOfFirst { it.nanoId == guest.nanoId }
        if (i < 0) return false
        guests[i] = guest
        return true
    }
    /** Guests created through [createGuest], with the photo they came with. */
    val createdGuests = mutableListOf<Pair<Guest, ByteArray?>>()
    override suspend fun createGuest(guest: Guest, photo: ByteArray?): Guest {
        createdGuests += guest to photo
        guests += guest
        return guest
    }
    /** Photos attached to guests, as nanoId to bytes. */
    val guestAttached = mutableListOf<Pair<String, ByteArray>>()
    override suspend fun attachGuestPhoto(guest: Guest, bytes: ByteArray): Boolean {
        guestAttached += guest.nanoId to bytes
        return true
    }
    val guestMailed = mutableListOf<Guest>()
    override suspend fun sendGuestQrEmail(guest: Guest): Boolean {
        guestMailed += guest
        return true
    }
    override suspend fun portalMailTemplate(): PortalMailTemplate? =
        if (mailTemplateEnabled) PortalMailTemplate(mailSubject, "<p>Hello $PORTAL_FIRST_NAME_TOKEN</p>", "Hello $PORTAL_FIRST_NAME_TOKEN", "") else null
    override suspend fun portalGuestMailTemplate(): PortalMailTemplate? =
        if (guestMailTemplateEnabled) PortalMailTemplate(guestMailSubject, "<p>Welcome $PORTAL_FIRST_NAME_TOKEN</p>", "Welcome $PORTAL_FIRST_NAME_TOKEN", "") else null
    override fun canSendQrEmail() = canMail
    override suspend fun sendQrEmail(volunteer: Volunteer): Boolean {
        mailed += volunteer
        return true
    }
    /** Reads of the device-local link list: the portal service's clean-up makes one per retry tick. */
    val pendingReads = java.util.concurrent.atomic.AtomicInteger()
    override fun loadPendingSignupForms(): List<VolunteerSignupForm> {
        pendingReads.incrementAndGet()
        return pending
    }
    override fun savePendingSignupForms(forms: List<VolunteerSignupForm>) {
        pending = forms
    }
    override fun loadPublishedHashes() = hashes
    override fun savePublishedHashes(hashes: Map<String, String>) {
        this.hashes = hashes
    }
}

internal class FakeAuth(private val create: PortalAuthResult) : PortalAuthApi {
    val resets = mutableListOf<String>()
    /** Addresses createAccount was called with. */
    val creates = mutableListOf<String>()
    override suspend fun createAccount(email: String, password: String): PortalAuthResult {
        creates += email
        return create
    }
    override suspend fun sendPasswordReset(email: String, languageCode: String): PortalAuthResult {
        resets += email
        return PortalAuthResult.Sent
    }
}
