package com.eventmanager.app.data.remote

import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.sync.SpacesMemoryStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * Rules 30 accept the first admin of a new organization only from an admin of another
 * organization of the project (named in sourceOrgId) or from a listed project owner. Creating an
 * organization must therefore name an organization where this account is admin, wherever it is in
 * the configured list, and a refusal must point to the project owners step.
 */
class FirebaseOrgCreationSourceTest {
    private val uid = "uid-1"
    private val newOrg = "Nouvelle-Salle"

    @Test
    fun adminOfActiveOrg_isNamedAsSource() = runBlocking {
        val gateway = RolesGateway(mapOf("Collectif" to "admin", "Le-Bar" to "admin"))
        val settings = settings(active = "Collectif", configured = listOf("Collectif", "Le-Bar", newOrg))

        create(gateway, settings)

        assertEquals("Collectif", memberWrite(gateway).data["sourceOrgId"])
    }

    @Test
    fun memberOfActiveOrg_namesAnotherConfiguredOrgWhereAdmin() = runBlocking {
        val gateway = RolesGateway(mapOf("Collectif" to "member", "Le-Bar" to "admin"))
        val settings = settings(active = "Collectif", configured = listOf("Collectif", "Le-Bar", newOrg))

        create(gateway, settings)

        assertEquals("Le-Bar", memberWrite(gateway).data["sourceOrgId"])
    }

    @Test
    fun theNewOrgItselfIsNeverTheSource() = runBlocking {
        val gateway = RolesGateway(mapOf(newOrg to "admin", "Le-Bar" to "member"))
        val settings = settings(active = newOrg, configured = listOf(newOrg, "Le-Bar"))

        create(gateway, settings)

        assertFalse(memberWrite(gateway).data.containsKey("sourceOrgId"))
    }

    @Test
    fun adminNowhere_writesNoSource() = runBlocking {
        val gateway = RolesGateway(mapOf("Collectif" to "member"))
        val settings = settings(active = "Collectif", configured = listOf("Collectif", newOrg))

        create(gateway, settings)

        assertFalse(memberWrite(gateway).data.containsKey("sourceOrgId"))
    }

    @Test
    fun unreadableRole_isSkipped() = runBlocking {
        val gateway = RolesGateway(mapOf("Le-Bar" to "admin"), failingOrgs = setOf("Collectif"))
        val settings = settings(active = "Collectif", configured = listOf("Collectif", "Le-Bar", newOrg))

        create(gateway, settings)

        assertEquals("Le-Bar", memberWrite(gateway).data["sourceOrgId"])
    }

    // Admin devices keep their org's invitation code to show the join QR. Joining the new org with
    // it is refused (the new org has no config yet), so the device must create the org instead.
    @Test
    fun adminDeviceHoldingItsInvitationCode_createsTheOrg() = runBlocking {
        val gateway = RolesGateway(mapOf("Collectif" to "admin"), refuseJoins = true)
        val settings = settings(active = "Collectif", configured = listOf("Collectif", newOrg))
        settings.setFirebaseBootstrapCode("ABCD2345")

        create(gateway, settings)

        val write = memberWrite(gateway)
        assertEquals("admin", write.data["role"])
        assertEquals("Collectif", write.data["sourceOrgId"])
    }

    @Test
    fun acceptedInvitationCode_joinsWithoutCreating() = runBlocking {
        val gateway = RolesGateway(mapOf("Collectif" to "admin"))
        val settings = settings(active = "Collectif", configured = listOf("Collectif", newOrg))
        settings.setFirebaseBootstrapCode("ABCD2345")

        create(gateway, settings)

        assertEquals("member", memberWrite(gateway).data["role"])
    }

    @Test
    fun refusedJoinAndRefusedCreation_pointToProjectOwners() = runBlocking {
        val gateway = RolesGateway(emptyMap(), refuseJoins = true, refuseWrites = true)
        val settings = settings(active = "Collectif", configured = listOf("Collectif", newOrg))
        settings.setFirebaseBootstrapCode("ABCD2345")

        val error = runCatching { create(gateway, settings) }.exceptionOrNull()

        assertNotNull(error)
        assertTrue(isOrgCreationDenial(error.message), error.message.orEmpty())
    }

    @Test
    fun refusedCreation_pointsToProjectOwners() = runBlocking {
        val gateway = RolesGateway(emptyMap(), refuseWrites = true)
        val settings = settings(active = "Collectif", configured = listOf("Collectif", newOrg))

        val error = runCatching { create(gateway, settings) }.exceptionOrNull()

        assertNotNull(error)
        val message = error.message.orEmpty()
        assertTrue(message.contains("Project owners"), message)
        assertTrue(message.contains(newOrg), message)
    }

    @Test
    fun ownersRefusal_getsItsOwnAdvice() {
        val message = firebaseOrgCreationDenialMessage(newOrg)
        assertTrue(isOrgCreationDenial(message))
        assertTrue(isOrgCreationDenial("Could not create Firebase organization \"x\": $message"))
        assertFalse(isOrgCreationDenial("PERMISSION_DENIED: Missing or insufficient permissions."))
    }

    private suspend fun create(gateway: RolesGateway, settings: SettingsManager) {
        FirebaseOrgBootstrap.ensureOrgBootstrappedIfNeeded(
            gateway = gateway,
            settings = settings,
            orgId = newOrg,
            intent = OrgBootstrapIntent.CREATE_IF_MISSING,
            signedInUid = uid,
            signedInEmail = "admin@team.example",
        )
    }

    private fun memberWrite(gateway: RolesGateway) =
        gateway.writes.single { it.first == "members" }.let { Write(it.first, it.second) }

    private data class Write(val collection: String, val data: Map<String, Any?>)

    private fun settings(active: String, configured: List<String>): SettingsManager {
        val settings = SettingsManager(SpacesMemoryStorage())
        settings.setFirebaseConfiguredOrgs(configured.map { FirebaseConfiguredOrg(orgId = it, colorArgb = 0xFF336699) })
        settings.setFirebaseOrgId(active)
        return settings
    }
}

/** Roles per organization; the new organization has no member doc yet. */
private class RolesGateway(
    private val roles: Map<String, String>,
    private val failingOrgs: Set<String> = emptySet(),
    private val refuseWrites: Boolean = false,
    private val refuseJoins: Boolean = false,
) : NoOpFirestoreGateway() {
    val writes = mutableListOf<Pair<String, Map<String, Any?>>>()

    override fun isAvailable(): Boolean = true

    // Only the new organization is probed, and the server has no member doc there yet, even when a
    // stale cache in readMemberRole says otherwise.
    override suspend fun probeMembership(orgId: String, uid: String): MembershipProbe = MembershipProbe.Absent

    override suspend fun readMemberRole(orgId: String, uid: String): String? {
        if (orgId in failingOrgs) throw IllegalStateException("UNAVAILABLE: offline")
        return roles[orgId]
    }

    override suspend fun upsertDocument(orgId: String, collection: String, docId: String, data: Map<String, Any?>) {
        val join = collection == "members" && data["role"] == "member"
        if (refuseWrites || (refuseJoins && join)) {
            throw IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
        }
        writes += collection to data
    }
}
