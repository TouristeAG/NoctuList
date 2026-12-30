package com.eventmanager.app.data.remote

import com.eventmanager.app.data.cloakroom.CloakroomWriteParts
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.GuestForm
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ManualTemporaryGuestBatch
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SyncResult
import kotlinx.coroutines.CoroutineScope

/**
 * The demo's backend: every change stays in the local database and nothing is ever sent.
 * Every sync "succeeds" at once so no screen waits or shows a connection error.
 */
class DemoOfflineBackend : RemoteBackend {
    override val backendType: BackendType = BackendType.FIREBASE
    private val ok = SyncResult.Success("demo")

    override fun startBackgroundRemoteSync(scope: CoroutineScope) = Unit
    override fun stopBackgroundRemoteSync() = Unit
    override suspend fun performStartupSync(): SyncResult = ok
    override suspend fun performManualSync(): SyncResult = ok
    override suspend fun performPageChangeSync(from: String, to: String): SyncResult = ok
    override suspend fun prepareForAdminGate(): SyncResult = ok
    override suspend fun bootstrapPosSessionSync(): SyncResult = ok
    override suspend fun repairRemoteStructureThenFullDownload(): SyncResult = ok
    override suspend fun readInstitutionBackendAnnouncement(): InstitutionBackendAnnouncement? = null
    override suspend fun announceInstitutionBackendMigration(announcement: InstitutionBackendAnnouncement) = Unit
    override suspend fun afterGuestSaved(guest: Guest) = Unit
    override suspend fun afterGuestDeleted(guest: Guest) = Unit
    override suspend fun afterTemporaryGuestBatch(batch: ManualTemporaryGuestBatch) = Unit
    override suspend fun afterVolunteerSaved(volunteer: Volunteer) = Unit
    override suspend fun afterVolunteerDeleted(volunteer: Volunteer, deleteShifts: Boolean) = Unit
    override suspend fun afterJobSaved(job: Job) = Unit
    override suspend fun afterJobDeleted(job: Job) = Unit
    override suspend fun afterBenefitEntryConsumed(job: Job) = Unit
    override suspend fun afterJobTypeSaved(config: JobTypeConfig) = Unit
    override suspend fun afterJobTypeDeleted(config: JobTypeConfig) = Unit
    override suspend fun afterVenueSaved(venue: VenueEntity) = Unit
    override suspend fun afterVenueDeleted(venue: VenueEntity) = Unit
    override suspend fun afterSalesItemSaved(item: SalesSheetItem) = Unit
    override suspend fun afterSalesItemDeleted(item: SalesSheetItem) = Unit
    override suspend fun afterGuestFormSaved(form: GuestForm) = Unit
    override suspend fun afterGuestFormDeleted(form: GuestForm) = Unit
    override suspend fun afterCloakroomCardSaved(card: CloakroomCard, parts: CloakroomWriteParts) = Unit
    override suspend fun afterCloakroomCardDeleted(card: CloakroomCard) = Unit
    override suspend fun afterTransfersChanged() = Unit
    override suspend fun afterInstitutionSettingsChanged() = Unit
    override suspend fun afterVolunteerGuestListRecalcNeeded() = Unit
    override suspend fun updatePeopleCounter(venue: VenueEntity, count: Int) = Unit
    override suspend fun sendVenueAnnouncement(venueIds: List<Long>, title: String, message: String, sentAt: Long) = Unit
}
