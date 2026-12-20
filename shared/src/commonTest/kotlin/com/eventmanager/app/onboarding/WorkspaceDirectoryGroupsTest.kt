package com.eventmanager.app.onboarding

import com.eventmanager.app.data.drive.DriveConsentResult
import com.eventmanager.app.data.drive.GoogleUserApiAuth
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.workspace.DIRECTORY_URL
import com.eventmanager.app.onboarding.workspace.DIRECTORY_USERS_URL
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.DirectoryResult
import com.eventmanager.app.onboarding.workspace.GoogleDirectoryHttp
import com.eventmanager.app.onboarding.workspace.MemberResult
import com.eventmanager.app.onboarding.workspace.NewWorkspaceUser
import com.eventmanager.app.onboarding.workspace.WorkspaceDirectory
import com.eventmanager.app.onboarding.workspace.WorkspaceGroup
import com.eventmanager.app.onboarding.workspace.WorkspaceGroups
import com.eventmanager.app.onboarding.workspace.WorkspaceOrgUnit
import com.eventmanager.app.onboarding.workspace.directoryError
import com.eventmanager.app.onboarding.workspace.isAllowedDirectoryCall
import com.eventmanager.app.onboarding.workspace.phoneForDirectory
import com.eventmanager.app.onboarding.workspace.photoMimeType
import com.eventmanager.app.onboarding.workspace.recoveryPhoneOf
import com.google.api.client.http.HttpRequestInitializer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class WorkspaceDirectoryGroupsTest {
    private val groupsUrl = "$DIRECTORY_URL/groups"

    private fun groupsPage(vararg groups: Pair<String, String>, next: String? = null): HttpReply {
        val items = groups.joinToString(",") { (email, name) ->
            """{"kind":"admin#directory#group","id":"0abc","email":"$email","name":"$name","directMembersCount":"3","adminCreated":true}"""
        }
        val token = next?.let { ""","nextPageToken":"$it"""" }.orEmpty()
        return HttpReply(200, """{"kind":"admin#directory#groups","etag":"\"x\"","groups":[$items]$token}""")
    }

    @Test
    fun groupsAreReadPageByPage() = runBlocking {
        val replies = ArrayDeque(
            listOf(
                groupsPage("benevoles@x.org" to "Bénévoles", "bureau@x.org" to "Bureau", next = "tok/2+=="),
                groupsPage("news@x.org" to ""),
            ),
        )
        val calls = mutableListOf<String>()
        val dir = WorkspaceDirectory { method, url, _ ->
            calls += "$method $url"
            replies.removeFirst()
        }
        assertEquals(
            DirectoryResult.Ok(
                listOf(
                    WorkspaceGroup("benevoles@x.org", "Bénévoles"),
                    WorkspaceGroup("bureau@x.org", "Bureau"),
                    WorkspaceGroup("news@x.org", "news@x.org"),
                ),
            ),
            dir.listGroups(),
        )
        assertEquals(2, calls.size)
        assertTrue(calls[0].startsWith("GET $groupsUrl?customer=my_customer&maxResults=200"), calls[0])
        assertFalse("pageToken" in calls[0])
        assertTrue(calls[1].endsWith("&pageToken=tok%2F2%2B%3D%3D"), calls[1])
        calls.forEach { assertTrue(isAllowedDirectoryCall("GET", it.removePrefix("GET ")), it) }
    }

    @Test
    fun aWorkspaceWithoutGroupsGivesAnEmptyList() = runBlocking {
        val dir = WorkspaceDirectory { _, _, _ -> HttpReply(200, """{"kind":"admin#directory#groups","etag":"\"x\""}""") }
        assertEquals(DirectoryResult.Ok(emptyList()), dir.listGroups())
    }

    @Test
    fun aPageThatNeverEndsStops() = runBlocking {
        var calls = 0
        val dir = WorkspaceDirectory { _, _, _ ->
            calls++
            groupsPage("g$calls@x.org" to "G$calls", next = "again")
        }
        val result = dir.listGroups() as DirectoryResult.Ok
        assertEquals(calls, result.value.size)
        assertTrue(calls in 2..50, "$calls")
        // The list says it stopped before Google's end, so the window can say so.
        assertTrue((result.value as WorkspaceGroups).truncated)
    }

    @Test
    fun aRefusedListSaysWhy() = runBlocking {
        val scope = googleError(403, "Request had insufficient authentication scopes.", "insufficientPermissions", detailReason = "ACCESS_TOKEN_SCOPE_INSUFFICIENT")
        assertEquals(DirectoryResult.Failed(DirectoryError.NO_CONSENT, 403), WorkspaceDirectory(FakeWorkspaceHttp(scope)).listGroups())
        assertEquals(DirectoryResult.Failed(DirectoryError.NO_CONSENT, 403), WorkspaceDirectory(FakeWorkspaceHttp(scope)).listOrgUnits())
        val notAdmin = googleError(403, "Not Authorized to access this resource/api", "forbidden")
        assertEquals(DirectoryResult.Failed(DirectoryError.NOT_ADMIN, 403), WorkspaceDirectory(FakeWorkspaceHttp(notAdmin)).listGroups())
        assertEquals(DirectoryResult.Failed(DirectoryError.FAILED, 200), WorkspaceDirectory(FakeWorkspaceHttp(HttpReply(200, "nope"))).listGroups())
        assertEquals(DirectoryResult.Failed(DirectoryError.NETWORK, 0), WorkspaceDirectory(FakeWorkspaceHttp(HttpReply(0, ""))).listOrgUnits())
    }

    @Test
    fun orgUnitsStartWithTheRoot() = runBlocking {
        val http = FakeWorkspaceHttp(
            HttpReply(
                200,
                """{"kind":"admin#directory#orgUnits","organizationUnits":[""" +
                    """{"name":"Staff","orgUnitPath":"/Staff","orgUnitId":"id:1","parentOrgUnitPath":"/"},""" +
                    """{"name":"Bénévoles","orgUnitPath":"/Bénévoles","orgUnitId":"id:2","parentOrgUnitPath":"/"},""" +
                    """{"name":"Bar","orgUnitPath":"/Bénévoles/Bar","orgUnitId":"id:3","parentOrgUnitPath":"/Bénévoles"},""" +
                    """{"name":"Broken"}]}""",
            ),
        )
        assertEquals(
            DirectoryResult.Ok(
                listOf(
                    WorkspaceOrgUnit("/", ""),
                    WorkspaceOrgUnit("/Bénévoles", "Bénévoles"),
                    WorkspaceOrgUnit("/Bénévoles/Bar", "Bar"),
                    WorkspaceOrgUnit("/Staff", "Staff"),
                ),
            ),
            WorkspaceDirectory(http).listOrgUnits(),
        )
        val call = http.calls.single()
        assertEquals("GET", call.method)
        assertTrue(call.url.startsWith("$DIRECTORY_URL/customer/my_customer/orgunits?type=all"), call.url)
        assertTrue(isAllowedDirectoryCall("GET", call.url))
        // A customer with no unit under the root answers without the key.
        http.default = HttpReply(200, """{"kind":"admin#directory#orgUnits","etag":"\"x\""}""")
        assertEquals(DirectoryResult.Ok(listOf(WorkspaceOrgUnit("/", ""))), WorkspaceDirectory(http).listOrgUnits())
    }

    @Test
    fun addingAMemberAndItsAnswers() = runBlocking {
        val http = FakeWorkspaceHttp(HttpReply(200, """{"kind":"admin#directory#member","email":"lea@x.org","role":"MEMBER","type":"USER"}"""))
        val dir = WorkspaceDirectory(http)
        assertEquals(MemberResult.Added, dir.addMember("Bénévoles@x.org", "lea@x.org"))
        val call = http.calls.single()
        assertEquals("POST", call.method)
        assertEquals("$DIRECTORY_URL/groups/B%C3%A9n%C3%A9voles%40x.org/members", call.url)
        assertTrue(isAllowedDirectoryCall("POST", call.url))
        val body = Json.parseToJsonElement(call.body!!).jsonObject
        assertEquals("lea@x.org", (body["email"] as JsonPrimitive).content)
        assertEquals("MEMBER", (body["role"] as JsonPrimitive).content)
        // Already in the group: what was wanted is there.
        http.default = googleError(409, "Member already exists.", "duplicate")
        assertEquals(MemberResult.Added, dir.addMember("g@x.org", "lea@x.org"))
        // The group is gone.
        http.default = googleError(404, "Resource Not Found: groupKey", "notFound")
        assertEquals(MemberResult.Gone, dir.addMember("g@x.org", "lea@x.org"))
        // The new account is not known everywhere yet: worth another try, not a gone group.
        http.default = googleError(404, "Resource Not Found: memberKey", "notFound")
        assertEquals(MemberResult.Failed(DirectoryError.NOT_FOUND, 404), dir.addMember("g@x.org", "lea@x.org"))
        http.default = googleError(403, "Rate Limit Exceeded", "rateLimitExceeded", errorDomain = "usageLimits")
        assertEquals(MemberResult.Failed(DirectoryError.BUSY, 403), dir.addMember("g@x.org", "lea@x.org"))
        http.default = googleError(403, "Request had insufficient authentication scopes.", "insufficientPermissions", detailReason = "ACCESS_TOKEN_SCOPE_INSUFFICIENT")
        assertEquals(MemberResult.Failed(DirectoryError.NO_CONSENT, 403), dir.addMember("g@x.org", "lea@x.org"))
    }

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x3E, 0x3F, 0x7E, 0x7F)

    @Test
    fun aPhotoIsSentInWebSafeBase64() = runBlocking {
        val http = FakeWorkspaceHttp()
        assertEquals(DirectoryResult.Ok(Unit), WorkspaceDirectory(http).setPhoto("lea@x.org", jpeg))
        val call = http.calls.single()
        assertEquals("PUT", call.method)
        assertEquals("$DIRECTORY_USERS_URL/lea%40x.org/photos/thumbnail", call.url)
        assertTrue(isAllowedDirectoryCall("PUT", call.url))
        val body = Json.parseToJsonElement(call.body!!).jsonObject
        val data = (body["photoData"] as JsonPrimitive).content
        assertFalse('+' in data || '/' in data, data)
        assertEquals(jpeg.toList(), Base64.getUrlDecoder().decode(data).toList())
        assertEquals("JPEG", (body["mimeType"] as JsonPrimitive).content)
    }

    @Test
    fun aPhotoGoogleCannotTakeIsNotSent() = runBlocking {
        val http = FakeWorkspaceHttp()
        val dir = WorkspaceDirectory(http)
        assertEquals(DirectoryResult.Failed(DirectoryError.INVALID, 0), dir.setPhoto("lea@x.org", byteArrayOf(1, 2, 3, 4)))
        assertEquals(DirectoryResult.Failed(DirectoryError.INVALID, 0), dir.setPhoto("lea@x.org", ByteArray(0)))
        assertEquals(DirectoryResult.Failed(DirectoryError.INVALID, 0), dir.setPhoto("lea@x.org", jpeg + ByteArray(3_000_000)))
        assertTrue(http.calls.isEmpty())
        assertEquals("PNG", photoMimeType(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals("JPEG", photoMimeType(jpeg))
        assertNull(photoMimeType(byteArrayOf(0x47, 0x49)))
    }

    @Test
    fun theInsertCarriesTheUnitAndThePhone() = runBlocking {
        val http = FakeWorkspaceHttp()
        val user = NewWorkspaceUser(
            "lea@x.org", "Léa", "Martin", "Pw-123456789", "lea@gmail.com",
            orgUnitPath = "/Bénévoles", phone = "079 123 45 67", recoveryPhone = "+41791234567",
        )
        WorkspaceDirectory(http).insert(user)
        val json = Json.parseToJsonElement(http.calls.single().body!!).jsonObject
        assertEquals("/Bénévoles", (json["orgUnitPath"] as JsonPrimitive).content)
        assertEquals("+41791234567", (json["recoveryPhone"] as JsonPrimitive).content)
        val phone = (json["phones"] as JsonArray).single() as JsonObject
        assertEquals("079 123 45 67", (phone["value"] as JsonPrimitive).content)
        assertEquals("mobile", (phone["type"] as JsonPrimitive).content)
        // A card has no function: nothing is ever sent as one.
        assertFalse("organizations" in json)
        assertFalse("Pw-123456789" in user.toString())
        // Nothing to add: none of the keys.
        WorkspaceDirectory(http).insert(NewWorkspaceUser("lea@x.org", "Léa", "Martin", "Pw", ""))
        val bare = Json.parseToJsonElement(http.calls.last().body!!).jsonObject
        for (key in listOf("orgUnitPath", "recoveryPhone", "phones", "organizations")) assertFalse(key in bare, key)
    }

    @Test
    fun aUnitGoogleDoesNotKnowIsItsOwnError() = runBlocking {
        val http = FakeWorkspaceHttp(googleError(400, "Invalid Input: INVALID_OU_ID", "invalid"))
        val user = NewWorkspaceUser("lea@x.org", "Léa", "Martin", "Pw", "", orgUnitPath = "/Gone")
        assertEquals(DirectoryResult.Failed(DirectoryError.ORG_UNIT, 400), WorkspaceDirectory(http).insert(user))
        assertEquals(DirectoryError.ORG_UNIT, directoryError(googleError(404, "Org unit not found", "notFound")))
        assertEquals(DirectoryError.INVALID, directoryError(googleError(400, "Invalid Input: primary_user_email", "invalid")))
    }

    @Test
    fun aRecoveryPhoneOnlyWhenItsCountryIsCertain() {
        assertEquals("+41791234567", recoveryPhoneOf("+41 79 123 45 67"))
        assertEquals("+41791234567", recoveryPhoneOf("0041 79 123 45 67"))
        assertEquals("+41791234567", recoveryPhoneOf("+41 (0)79 123 45 67"))
        assertEquals("+33612345678", recoveryPhoneOf("+33 6.12.34.56.78"))
        assertEquals("+14155552671", recoveryPhoneOf(" +1-415-555-2671 "))
        // A national number could belong to several countries (079… is Swiss or French).
        assertNull(recoveryPhoneOf("079 123 45 67"))
        assertNull(recoveryPhoneOf("0612345678"))
        // The trunk 0 kept after the country code: the number is not certain.
        assertNull(recoveryPhoneOf("+41 079 123 45 67"))
        // The trunk 0 written without a space after the country code, for 1, 2 and 3 digit codes.
        assertNull(recoveryPhoneOf("+410791234567"))
        assertNull(recoveryPhoneOf("00410791234567"))
        assertNull(recoveryPhoneOf("+330612345678"))
        assertNull(recoveryPhoneOf("+10415555267"))
        assertNull(recoveryPhoneOf("+3520621123456"))
        assertEquals("+352621123456", recoveryPhoneOf("+352 621 123 456"))
        assertEquals("+4915112345678", recoveryPhoneOf("+49 151 12345678"))
        assertNull(recoveryPhoneOf("+41 79 123 45 67 ext 2"))
        assertNull(recoveryPhoneOf("+4179"))
        assertNull(recoveryPhoneOf("+0 79 123 45 67"))
        assertNull(recoveryPhoneOf("+41 79 123 45 67 89 01 23"))
        assertNull(recoveryPhoneOf("+41+79 123 45 67"))
        assertNull(recoveryPhoneOf(""))
    }

    @Test
    fun aPhoneLineOnlyWhenItLooksLikeOne() {
        assertEquals("079 123 45 67", phoneForDirectory(" 079 123 45 67 "))
        assertEquals("+41 (0)79 123 45 67", phoneForDirectory("+41 (0)79 123 45 67"))
        assertNull(phoneForDirectory("appelle-moi"))
        assertNull(phoneForDirectory("12345"))
        assertNull(phoneForDirectory("1".repeat(25)))
        assertNull(phoneForDirectory(""))
    }

    private class NoCredentialAllowed : GoogleUserApiAuth {
        override val isSupported = true
        override fun grantedScopes(): Set<String> = emptySet()
        override fun requestInitializer(): HttpRequestInitializer? = fail("the credential was loaded for another address")
        override suspend fun requestDriveConsent(): DriveConsentResult = fail("no consent")
        override suspend fun requestScopes(scopes: List<String>): DriveConsentResult = fail("no consent")
    }

    @Test
    fun onlyTheCallsThisPartNeedsAreAllowed() = runBlocking<Unit> {
        val allowed = listOf(
            "GET" to "$DIRECTORY_URL/groups?customer=my_customer&maxResults=200",
            "POST" to "$DIRECTORY_URL/groups/g%40x.org/members",
            "PUT" to "$DIRECTORY_USERS_URL/a%40x.org/photos/thumbnail",
            "GET" to "$DIRECTORY_URL/customer/my_customer/orgunits?type=all",
            "GET" to "$DIRECTORY_USERS_URL/a%40x.org?fields=primaryEmail",
            "POST" to DIRECTORY_USERS_URL,
            "PUT" to "$DIRECTORY_USERS_URL/a%40x.org",
        )
        for ((method, url) in allowed) assertTrue(isAllowedDirectoryCall(method, url), "$method $url")
        val refused = listOf(
            "GET" to "$DIRECTORY_URL/groups",
            "GET" to "$DIRECTORY_URL/groups?customer=other",
            "POST" to "$DIRECTORY_URL/groups?customer=my_customer",
            "GET" to "$DIRECTORY_URL/groups/g%40x.org/members",
            "POST" to "$DIRECTORY_URL/groups/g%40x.org/members?x=1",
            "POST" to "$DIRECTORY_URL/groups/../members",
            "POST" to "$DIRECTORY_URL/groups/g%40x.org/members/a%40x.org",
            "DELETE" to "$DIRECTORY_URL/groups/g%40x.org/members/a%40x.org",
            "GET" to "$DIRECTORY_USERS_URL/a%40x.org/photos/thumbnail",
            "DELETE" to "$DIRECTORY_USERS_URL/a%40x.org/photos/thumbnail",
            "PUT" to "$DIRECTORY_USERS_URL/a%40x.org/aliases",
            "POST" to "$DIRECTORY_URL/customer/my_customer/orgunits",
            "GET" to "$DIRECTORY_URL/customer/other/orgunits?type=all",
            "GET" to "$DIRECTORY_URL/customer/my_customer/orgunits/x",
            "GET" to "https://admin.googleapis.com.evil.org/admin/directory/v1/groups?customer=my_customer",
            "GET" to "http://admin.googleapis.com/admin/directory/v1/groups?customer=my_customer",
            "GET" to "$DIRECTORY_URL/groups?customer=my_customer#x",
        )
        for ((method, url) in refused) assertFalse(isAllowedDirectoryCall(method, url), "$method $url")
        val http = GoogleDirectoryHttp(NoCredentialAllowed())
        for ((method, url) in refused) assertEquals(HttpReply(0, ""), http.send(method, url, null), "$method $url")
    }
}
