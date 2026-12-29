package com.eventmanager.app.data.remote

import com.eventmanager.app.data.security.crypto.BootstrapCodeHash
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FirebaseTeamActionsByEmailTest {
    private fun rec(uid: String, email: String?) = FirestoreMemberRecord(uid, email, "member")

    @Test
    fun singleMatchReturnsUidIgnoringCaseAndSpaces() {
        val r = resolveMemberUid(listOf(rec("u1", "jean@asso.ch"), rec("u2", "x@asso.ch")), "Jean@Asso.ch ", "u9")
        assertEquals("u1", r.getOrNull())
    }

    @Test
    fun ambiguousEmailIsRefused() {
        val r = resolveMemberUid(listOf(rec("u1", "a@b.ch"), rec("u2", "A@b.ch")), "a@b.ch", null)
        assertEquals("AMBIGUOUS", r.exceptionOrNull()?.message)
    }

    @Test
    fun unknownEmailIsNotFound() {
        val r = resolveMemberUid(listOf(rec("u1", "a@b.ch"), rec("u2", null)), "z@b.ch", null)
        assertEquals("NOT_FOUND", r.exceptionOrNull()?.message)
    }

    @Test
    fun ownEmailIsRefused() {
        val r = resolveMemberUid(listOf(rec("u1", "a@b.ch")), "a@b.ch", "u1")
        assertEquals("SELF", r.exceptionOrNull()?.message)
    }

    @Test
    fun blankEmailIsNotFound() {
        val r = resolveMemberUid(listOf(rec("u1", null)), "  ", null)
        assertEquals("NOT_FOUND", r.exceptionOrNull()?.message)
    }

    @Test
    fun missingSelfUidFailsClosed() {
        val records = listOf(rec("u1", "a@b.ch"))
        assertEquals("NOT_READY", resolveMemberRecordForActor(records, "a@b.ch", null).exceptionOrNull()?.message)
        assertEquals("NOT_READY", resolveMemberRecordForActor(records, "a@b.ch", " ").exceptionOrNull()?.message)
    }

    @Test
    fun resolvedRecordCarriesStoredEmail() {
        val r = resolveMemberRecord(listOf(rec("u1", "jean@asso.ch")), " JEAN@asso.ch", "u9")
        assertEquals("jean@asso.ch", r.getOrNull()?.email)
    }

    @Test
    fun unsupportedGatewayIsNotReadyNeverEmpty() {
        val gateway = NoOpFirestoreGateway()
        val r = runCatching { runBlocking { resolveServerMember(gateway, "org", "a@b.ch", "u9") } }
        assertEquals("NOT_READY", r.exceptionOrNull()?.message)
        val blankSelf = runCatching { runBlocking { resolveServerMember(gateway, "org", "a@b.ch", null) } }
        assertEquals("NOT_READY", blankSelf.exceptionOrNull()?.message)
    }

    /** Records the member deletion and the config write; can refuse either. */
    private class RemovalGateway(
        private val failConfig: Boolean = false,
        private val failDelete: Boolean = false,
    ) : NoOpFirestoreGateway() {
        val events = mutableListOf<String>()
        val config = mutableMapOf<String, Any?>("bootstrapCodeHash" to "old-hash")

        override suspend fun deleteDocument(orgId: String, collection: String, docId: String) {
            if (failDelete) throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
            events += "delete $orgId/$collection/$docId"
        }

        override suspend fun upsertDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>) {
            if (collection == "metadata" && failConfig) throw IllegalStateException("UNAVAILABLE: the client is offline")
            events += "upsert $orgId/$collection/$docId"
            if (collection == "metadata" && docId == "config") config.putAll(data)
        }
    }

    @Test
    fun removingAMemberChangesTheInvitationCode() = runBlocking {
        val gateway = RemovalGateway()
        val stored = mutableListOf<String>()
        val removal = removeMemberAndRotateCode(gateway, "org1", "u2", emptyList()) { stored += it }
        assertEquals(listOf("delete org1/members/u2", "upsert org1/metadata/config"), gateway.events)
        assertTrue(removal.codeRotated)
        val code = assertNotNull(removal.newCode)
        assertNull(removal.rotationError)
        assertEquals(listOf(code), stored, "the new code is kept on this device for the QR")
        // Same double hash as a join checks (bootstrapOrgAdmin, rotateBootstrapCode).
        assertEquals(BootstrapCodeHash.hash(BootstrapCodeHash.hash(code)), gateway.config["bootstrapCodeHash"])
    }

    @Test
    fun aFailedCodeChangeStillRemovesTheMember() = runBlocking {
        val gateway = RemovalGateway(failConfig = true)
        val stored = mutableListOf<String>()
        val removal = removeMemberAndRotateCode(gateway, "org1", "u2", emptyList()) { stored += it }
        assertEquals(listOf("delete org1/members/u2"), gateway.events)
        assertFalse(removal.codeRotated)
        assertNull(removal.newCode)
        assertNotNull(removal.rotationError, "the admin is told the code did not change")
        assertTrue(stored.isEmpty())
        assertEquals("old-hash", gateway.config["bootstrapCodeHash"])
    }

    @Test
    fun aRefusedRemovalKeepsTheCode() {
        val gateway = RemovalGateway(failDelete = true)
        val failure = runCatching {
            runBlocking { removeMemberAndRotateCode(gateway, "org1", "u2", emptyList()) { error("not stored") } }
        }.exceptionOrNull()
        assertEquals("PERMISSION", failure?.message)
        assertTrue(gateway.events.isEmpty())
    }

    @Test
    fun invitationCodesHaveEightCharactersOfTheAlphabet() {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val codes = (1..200).map { MemberRoleAdmin.generateBootstrapCode() }
        codes.forEach { code ->
            assertEquals(8, code.length)
            assertTrue(code.all { it in alphabet }, code)
        }
        assertTrue(codes.toSet().size > 190, "codes do not repeat")
    }
}
