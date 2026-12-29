package com.eventmanager.app.data.remote

import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.PlatformContext
import kotlin.coroutines.cancellation.CancellationException

object FirebaseTeamActions {
    suspend fun loadMembers(
        platformContext: PlatformContext?,
        settings: SettingsManager,
    ): Result<List<FirebaseTeamMemberListing>> = runCatchingExceptCancellation {
        val org = settings.resolveWritableFirebaseOrgId()
        if (org.isBlank()) error("NO_ORG")
        val gateway = createFirestoreGateway(platformContext, settings)
        if (!gateway.isAvailable()) {
            error("NOT_READY")
        }
        gateway.listMembers(org)
    }
}

internal fun resolveMemberUid(
    records: List<FirestoreMemberRecord>,
    email: String,
    selfUid: String?,
): Result<String> = resolveMemberRecord(records, email, selfUid).map { it.uid }

internal fun resolveMemberRecord(
    records: List<FirestoreMemberRecord>,
    email: String,
    selfUid: String?,
): Result<FirestoreMemberRecord> {
    val wanted = email.trim().lowercase()
    if (wanted.isEmpty()) return Result.failure(IllegalStateException("NOT_FOUND"))
    val matches = records.filter { it.email?.trim()?.lowercase() == wanted }
    return when {
        matches.isEmpty() -> Result.failure(IllegalStateException("NOT_FOUND"))
        matches.size > 1 -> Result.failure(IllegalStateException("AMBIGUOUS"))
        matches[0].uid == selfUid -> Result.failure(IllegalStateException("SELF"))
        else -> Result.success(matches[0])
    }
}

/** Like [resolveMemberRecord] but fails closed (NOT_READY) when the signed-in uid is unknown. */
internal fun resolveMemberRecordForActor(
    records: List<FirestoreMemberRecord>,
    email: String,
    selfUid: String?,
): Result<FirestoreMemberRecord> {
    if (selfUid.isNullOrBlank()) return Result.failure(IllegalStateException("NOT_READY"))
    return resolveMemberRecord(records, email, selfUid)
}

/** Server-only member rows; NOT_READY when this gateway cannot provide them. */
internal suspend fun serverMemberRecords(gateway: FirestoreGateway, org: String): List<FirestoreMemberRecord> =
    platformMemberRecords(gateway, org) ?: error("NOT_READY")

internal suspend fun resolveServerMember(
    gateway: FirestoreGateway,
    org: String,
    email: String,
    selfUid: String?,
): FirestoreMemberRecord {
    if (selfUid.isNullOrBlank()) error("NOT_READY")
    val records = try {
        serverMemberRecords(gateway, org)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (isFirestorePermissionDenied(e)) error("PERMISSION")
        if (e.message == "NOT_READY") throw e
        error("NOT_READY")
    }
    return resolveMemberRecordForActor(records, email, selfUid).getOrThrow()
}

private suspend fun gatewayForMutation(
    platformContext: PlatformContext?,
    settings: SettingsManager,
): Pair<String, FirestoreGateway> {
    val org = settings.resolveWritableFirebaseOrgId()
    if (org.isBlank()) error("NO_ORG")
    val gateway = createFirestoreGateway(platformContext, settings)
    if (!gateway.isAvailable()) error("NOT_READY")
    return org to gateway
}

suspend fun FirebaseTeamActions.setRoleByEmail(
    platformContext: PlatformContext?,
    settings: SettingsManager,
    email: String,
    role: MemberRole,
): Result<Unit> = runCatchingExceptCancellation {
    val (org, gateway) = gatewayForMutation(platformContext, settings)
    val selfUid = createFirebaseAuthService(platformContext).currentUserId()
    val member = resolveServerMember(gateway, org, email, selfUid)
    // Only update: never re-create a member removed in the meantime.
    val stillThere = try {
        gateway.readMemberRoleFromServer(org, member.uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (isFirestorePermissionDenied(e)) error("PERMISSION")
        error("NOT_READY")
    }
    if (stillThere == null) error("NOT_FOUND")
    MemberRoleAdmin.assignTeamMember(
        gateway = gateway,
        orgId = org,
        uid = member.uid,
        role = role,
        email = member.email ?: email.trim(),
        allowedEmailDomains = settings.getAllowedEmailDomains(),
    )
}

/**
 * What happened to the invitation code after a member was removed. [codeRotated] false: the member
 * is removed but the old code still works ([rotationError] says why); the admin changes it by hand.
 */
data class MemberRemoval(
    val codeRotated: Boolean,
    val newCode: String?,
    val rotationError: Exception? = null,
)

/**
 * Removes the member, then changes the invitation code: the removed device still holds the old one
 * and could join again with it. Old QR codes and invitations already sent stop working too.
 */
suspend fun FirebaseTeamActions.removeMemberByEmail(
    platformContext: PlatformContext?,
    settings: SettingsManager,
    email: String,
): Result<MemberRemoval> = runCatchingExceptCancellation {
    val (org, gateway) = gatewayForMutation(platformContext, settings)
    val selfUid = createFirebaseAuthService(platformContext).currentUserId()
    val member = resolveServerMember(gateway, org, email, selfUid)
    removeMemberAndRotateCode(gateway, org, member.uid, settings.getAllowedEmailDomains()) {
        settings.setFirebaseBootstrapCode(it)
    }
}

/**
 * Deletes `members/{uid}` (failures thrown, PERMISSION when refused), then publishes a new code and
 * hands it to [storeCode]. A failed code change never undoes the removal: it is reported instead.
 */
internal suspend fun removeMemberAndRotateCode(
    gateway: FirestoreGateway,
    org: String,
    uid: String,
    allowedEmailDomains: List<String>,
    storeCode: (String) -> Unit,
): MemberRemoval {
    try {
        gateway.deleteDocument(org, "members", uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (isFirestorePermissionDenied(e)) error("PERMISSION")
        throw e
    }
    return try {
        val code = MemberRoleAdmin.rotateBootstrapCode(gateway, org, allowedEmailDomains)
        storeCode(code)
        MemberRemoval(codeRotated = true, newCode = code)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        println("Team: member removed, invitation code not changed: ${e.message}")
        MemberRemoval(codeRotated = false, newCode = null, rotationError = e)
    }
}

private suspend inline fun <T> runCatchingExceptCancellation(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
