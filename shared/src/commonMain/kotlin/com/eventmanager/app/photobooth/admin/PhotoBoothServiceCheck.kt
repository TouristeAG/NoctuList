package com.eventmanager.app.photobooth.admin

import com.eventmanager.app.photobooth.share.PhotoBoothShare
import com.eventmanager.app.portal.PortalServerStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** What the "Mise en service" panel checks, in the order it shows them. */
enum class ServiceItem { SITE, FIRESTORE_RULES, STORAGE_RULES, SERVER, MAIL }

/**
 * [TO_PUBLISH]: the published version is missing or too old; [LATE]: the server's hourly task has not run for a
 * while; [NOT_INSTALLED]: an optional part that was never set up; [UNKNOWN]: no answer, or not allowed to ask.
 */
enum class ServiceState { OK, TO_PUBLISH, LATE, NOT_INSTALLED, UNKNOWN }

/**
 * Tells an administrator what is published for the booth and what is not. Every probe is asked at the same time and
 * a probe that fails or throws only makes its own line unknown. Logs nothing.
 */
class PhotoBoothServiceCheck(
    /** The site carries the download page (true), an older site (false), no answer (null). */
    private val site: suspend () -> Boolean?,
    /** The Firestore rules know photo links (true), older rules (false), no answer (null). */
    private val rules: suspend () -> Boolean?,
    /** The state of [probePath] read by an organisation admin. */
    private val storage: suspend () -> StorageObjectState,
    /** The server's status document, null when it does not exist; throws when it cannot be read. */
    private val status: suspend () -> PortalServerStatus?,
    private val now: () -> Long,
) {
    suspend fun run(): Map<ServiceItem, ServiceState> = coroutineScope {
        val siteState = async { answer(site) { it.published() } }
        val rulesState = async { answer(rules) { it.published() } }
        val storageState = async { answer(storage) { it.storageRules() } }
        val statusRead = async { runCatchingButCancel { status() } }
        val server = statusRead.await()
        mapOf(
            ServiceItem.SITE to siteState.await(),
            ServiceItem.FIRESTORE_RULES to rulesState.await(),
            ServiceItem.STORAGE_RULES to storageState.await(),
            ServiceItem.SERVER to server.fold({ serverState(it) }, { ServiceState.UNKNOWN }),
            ServiceItem.MAIL to server.fold({ mailState(it) }, { ServiceState.UNKNOWN }),
        )
    }

    private fun serverState(status: PortalServerStatus?): ServiceState {
        if (status == null) return ServiceState.NOT_INSTALLED
        // The PhotoBooth's hourly task has never run: a server published before the PhotoBooth, or one published
        // less than an hour ago. Both show as "to do"; the panel's words cover both.
        val runAt = status.photoBoothRunAt ?: return ServiceState.TO_PUBLISH
        return if (now() - runAt <= SERVER_LATE_AFTER_MS) ServiceState.OK else ServiceState.LATE
    }

    /** E-mail goes through the server: without a server it is not installed either. */
    private fun mailState(status: PortalServerStatus?): ServiceState = when {
        status == null -> ServiceState.NOT_INSTALLED
        status.mail == true -> ServiceState.OK
        status.mail == false -> ServiceState.NOT_INSTALLED
        else -> ServiceState.UNKNOWN
    }

    private suspend fun <T> answer(probe: suspend () -> T, toState: (T) -> ServiceState): ServiceState =
        runCatchingButCancel { probe() }.fold(toState) { ServiceState.UNKNOWN }

    private suspend fun <T> runCatchingButCancel(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun Boolean?.published(): ServiceState = when (this) {
        true -> ServiceState.OK
        false -> ServiceState.TO_PUBLISH
        null -> ServiceState.UNKNOWN
    }

    /** The probe file never exists: an admin reading it gets "missing" under the booth's rules, "denied" before them. */
    private fun StorageObjectState.storageRules(): ServiceState = when (this) {
        StorageObjectState.MISSING -> ServiceState.OK
        StorageObjectState.DENIED -> ServiceState.TO_PUBLISH
        // A file under this name is not a booth photo; it still proves the admin may read the folder.
        StorageObjectState.EXISTS -> ServiceState.OK
        StorageObjectState.FAILED -> ServiceState.UNKNOWN
    }

    companion object {
        /** The hourly task is late once its last run is more than three hours old. */
        const val SERVER_LATE_AFTER_MS = 3 * 3_600_000L

        /** 21 zeros: the shape of a photo name; a random photo id is never all zeros in practice. */
        private const val PROBE_NAME = "000000000000000000000"

        /** The file the storage check reads; never listed, never logged. */
        fun probePath(orgId: String): String = PhotoBoothShare.photoPath(orgId, PROBE_NAME)
    }
}
