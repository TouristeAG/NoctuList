package com.eventmanager.app.onboarding

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** The reception link's secret on the server. */
sealed interface StoredHookToken {
    data class Found(val token: String) : StoredHookToken

    /** No secret, or one the server would refuse: « Nouvelle adresse » makes one. */
    data object Absent : StoredHookToken

    /** The read failed (offline, refused): try again. */
    data object Unreadable : StoredHookToken
}

/** The reception link's address as the block shows it. */
sealed interface HookAddressRead {
    data class Shown(val address: String) : HookAddressRead
    data object Absent : HookAddressRead
    data object Unreadable : HookAddressRead
}

/** What « Nouvelle adresse » did, read back from the server after the attempt. */
sealed interface HookRotation {
    /** The new secret is stored. [address]: the new address. [forgetFailed]: the received questions were not forgotten. */
    data class Done(val address: String, val forgetFailed: Boolean = false) : HookRotation

    /** The new secret is not stored: [address], the one the server holds, still works. */
    data class Unchanged(val address: String) : HookRotation

    /** Nothing could be read back: the address may have changed or not. */
    data object Unknown : HookRotation

    /** Refused before anything was written (not the organisation admin, update lock, offline, no reception link). */
    data object Refused : HookRotation
}

/**
 * The reception link's actions and the automatic field sync, for the organisation admin only. The view model gives the
 * guards: [canWrite] is false under the update lock or while the server is out of reach; [isOrgAdmin] asks the server
 * (a false answer may come from an error, so it is never kept). The link is never logged.
 */
class OnboardingAdminActions(
    private val service: OnboardingService,
    private val canWrite: () -> Boolean,
    private val isOrgAdmin: suspend () -> Boolean,
    private val siteOrigin: () -> String,
    private val now: () -> Long = System::currentTimeMillis,
    private val newToken: () -> String = { newHookToken() },
) {
    private suspend fun mayAct(): Boolean =
        canWrite() && !service.fieldsLocked.value && isOrgAdmin()

    /**
     * Creates the reception link: a new secret, the link as the linked source, and the fields document. Only when the
     * server's link answers publicly ([hookAvailable]). The address, null when it could not be created.
     */
    suspend fun create(): String? {
        val origin = siteOrigin()
        if (!hookAvailable(service.server.value, origin, now())) return null
        if (!mayAct()) return null
        val token = newToken()
        return if (service.createWebhook(token)) hookAddress(origin, service.orgId, token) else null
    }

    /**
     * « Nouvelle adresse »: a new secret, so the old address stops at once. With [forgetQuestions], the questions received
     * so far are forgotten and the received fields without any answer go. Works while the server is silent too:
     * closing a leaked address must not wait for it. The outcome is worded from the secret the server holds afterwards,
     * never from the result of a later step.
     */
    suspend fun rotate(forgetQuestions: Boolean): HookRotation {
        if (service.source.value?.kind != OnboardingSourceKind.WEBHOOK) return HookRotation.Refused
        val origin = siteOrigin()
        if (origin.isBlank() || !mayAct()) return HookRotation.Refused
        val token = newToken()
        // Its result is not the outcome: the secret may be stored while a later step failed.
        service.createWebhook(token)
        val stored = service.webhookToken()
        return when {
            stored == token -> {
                val forgot = !forgetQuestions || service.forgetWebhookQuestions()
                HookRotation.Done(hookAddress(origin, service.orgId, token), forgetFailed = !forgot)
            }
            // The old secret, or one another device just made: the address the server answers now.
            stored != null -> HookRotation.Unchanged(hookAddress(origin, service.orgId, stored))
            else -> HookRotation.Unknown
        }
    }

    /** The reception link's address, read from the server; unreadable for anyone but the organisation admin. */
    suspend fun address(): HookAddressRead {
        val origin = siteOrigin()
        if (origin.isBlank() || !isOrgAdmin()) return HookAddressRead.Unreadable
        return when (val stored = service.readWebhookToken()) {
            is StoredHookToken.Found -> HookAddressRead.Shown(hookAddress(origin, service.orgId, stored.token))
            StoredHookToken.Absent -> HookAddressRead.Absent
            StoredHookToken.Unreadable -> HookAddressRead.Unreadable
        }
    }

    /** Removes the reception link's received fields that hold no answer. How many went; null when refused. */
    suspend fun removeUnusedFields(): Int? = if (mayAct()) service.removeUnusedReceivedFields() else null

    /**
     * Whenever the linked Google form lists a question that has no field ([fieldsNeedSync]), the organisation admin's
     * device adds the field ([OnboardingService.syncFieldsWithSource]). The reception link is the server's alone.
     * Other admins cannot write the fields: the answers wait under the question's id, nothing is lost. Waits
     * [retryMs] while the guards are off; at most [attempts] tries per change of the source or fields. Only a true
     * admin answer is kept.
     */
    suspend fun syncFieldsWhenNeeded(retryMs: Long, attempts: Int = 3) {
        var admin = false
        // Keyed on what would be synced, not on a yes/no: a change while a sync is still needed asks again (a "no"
        // from the admin check may have been an error).
        combine(service.loaded, service.source, service.fields, service.fieldsLocked) { loaded, source, fields, locked ->
            if (loaded && !locked && fieldsNeedSync(fields, source)) source to fields else null
        }.distinctUntilChanged().collectLatest { needed ->
            if (needed == null) return@collectLatest
            repeat(attempts) {
                while (!canWrite()) delay(retryMs)
                if (!admin) admin = isOrgAdmin()
                if (!admin) return@collectLatest
                val synced = try {
                    service.syncFieldsWithSource()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    println("Onboarding field sync failed: ${e::class.simpleName}")
                    false
                }
                if (synced) return@collectLatest
                delay(retryMs)
            }
        }
    }
}
