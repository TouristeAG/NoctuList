package com.eventmanager.app.onboarding

import com.eventmanager.app.data.drive.DriveConsentResult
import com.eventmanager.app.data.drive.GoogleUserApiAuth
import com.eventmanager.app.onboarding.google.HttpReply
import com.eventmanager.app.onboarding.google.STATUS_NO_CREDENTIAL
import com.eventmanager.app.onboarding.workspace.DIRECTORY_USERS_URL
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.DirectoryResult
import com.eventmanager.app.onboarding.workspace.GoogleDirectoryHttp
import com.eventmanager.app.onboarding.workspace.NewWorkspaceUser
import com.eventmanager.app.onboarding.workspace.WorkspaceDirectory
import com.eventmanager.app.onboarding.workspace.WorkspaceHttp
import com.eventmanager.app.onboarding.workspace.WorkspaceUserInfo
import com.eventmanager.app.onboarding.workspace.directoryError
import com.google.api.client.http.HttpRequestInitializer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** Records every call; answers from [replies] by URL, else [default]. */
class FakeWorkspaceHttp(var default: HttpReply = HttpReply(200, "{}")) : WorkspaceHttp {
    data class Call(val method: String, val url: String, val body: String?)
    val calls = mutableListOf<Call>()
    val replies = mutableMapOf<String, HttpReply>()
    override suspend fun send(method: String, url: String, body: String?): HttpReply {
        calls += Call(method, url, body)
        return replies[url.substringBefore('?')] ?: default
    }
}

/**
 * An error body as Google's Directory API sends it: `error.code`, `error.message`, `error.errors[]` (each with
 * `"domain": "global"` or another, which is NOT about the Workspace domain), and for some errors `status` and
 * `details[]` with an ErrorInfo reason.
 */
fun googleError(code: Int, message: String, reason: String, errorDomain: String = "global", detailReason: String? = null): HttpReply {
    val esc = message.replace("\"", "\\\"")
    val details = detailReason?.let {
        ""","status":"PERMISSION_DENIED","details":[{"@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"$it","domain":"googleapis.com","metadata":{"service":"admin.googleapis.com"}}]"""
    }.orEmpty()
    return HttpReply(
        code,
        """{"error":{"code":$code,"message":"$esc","errors":[{"message":"$esc","domain":"$errorDomain","reason":"$reason"}]$details}}""",
    )
}

val NOT_FOUND_REPLY = googleError(404, "Resource Not Found: userKey", "notFound")

class WorkspaceDirectoryTest {
    private val user = NewWorkspaceUser("lea.martin@x.org", "Léa", "Martin \"L\"", "Secret-Pass-1234", "lea@gmail.com")

    private fun err(status: Int, body: String = "", auth: String = "") = directoryError(HttpReply(status, body, auth))

    @Test
    fun insertSendsTheSixFields() = runBlocking {
        val http = FakeWorkspaceHttp()
        assertEquals(DirectoryResult.Ok(Unit), WorkspaceDirectory(http).insert(user))
        val call = http.calls.single()
        assertEquals("POST", call.method)
        assertEquals(DIRECTORY_USERS_URL, call.url)
        val json = Json.parseToJsonElement(call.body!!).jsonObject
        assertEquals("lea.martin@x.org", (json["primaryEmail"] as JsonPrimitive).content)
        val name = json["name"] as JsonObject
        assertEquals("Léa", (name["givenName"] as JsonPrimitive).content)
        assertEquals("Martin \"L\"", (name["familyName"] as JsonPrimitive).content)
        assertEquals("Secret-Pass-1234", (json["password"] as JsonPrimitive).content)
        assertEquals("true", (json["changePasswordAtNextLogin"] as JsonPrimitive).content)
        assertEquals("lea@gmail.com", (json["recoveryEmail"] as JsonPrimitive).content)
        WorkspaceDirectory(http).insert(user.copy(recoveryEmail = " "))
        assertFalse("recoveryEmail" in Json.parseToJsonElement(http.calls.last().body!!).jsonObject)
    }

    private fun err(reply: HttpReply) = directoryError(reply)

    @Test
    fun errorsAreMappedFromGooglesRealAnswers() = runBlocking {
        val taken = googleError(409, "Entity already exists.", "duplicate")
        val http = FakeWorkspaceHttp(taken)
        assertEquals(DirectoryResult.Failed(DirectoryError.TAKEN, 409), WorkspaceDirectory(http).insert(user))
        assertEquals(DirectoryError.TAKEN, err(taken))
        assertEquals(DirectoryError.TAKEN, err(googleError(400, "Entity already exists.", "duplicate")))
        // "domain": "global" is in every body: never read as the Workspace domain.
        assertEquals(DirectoryError.NOT_FOUND, err(NOT_FOUND_REPLY))
        assertEquals(DirectoryError.NOT_FOUND, err(googleError(404, "Domain not found.", "notFound")))
        assertEquals(DirectoryError.INVALID, err(googleError(400, "Invalid Input: primary_user_email", "invalid")))
        assertEquals(DirectoryError.DOMAIN, err(googleError(400, "Domain not found.", "invalid")))
        assertEquals(DirectoryError.DOMAIN, err(googleError(400, "Invalid domain name", "invalid")))
        assertEquals(DirectoryError.FAILED, err(googleError(400, "Bad Request", "badRequest")))
        assertEquals(DirectoryError.NO_CONSENT, err(googleError(401, "Request had invalid authentication credentials.", "authError")))
        assertEquals(DirectoryError.NO_CONSENT, err(HttpReply(STATUS_NO_CREDENTIAL, "")))
        assertEquals(
            DirectoryError.NO_CONSENT,
            err(googleError(403, "Request had insufficient authentication scopes.", "insufficientPermissions", detailReason = "ACCESS_TOKEN_SCOPE_INSUFFICIENT")),
        )
        assertEquals(DirectoryError.NO_CONSENT, err(HttpReply(403, "", "Bearer realm=\"x\", error=\"insufficient_scope\"")))
        assertEquals(DirectoryError.NOT_ADMIN, err(googleError(403, "Not Authorized to access this resource/api", "forbidden")))
        assertEquals(
            DirectoryError.API_DISABLED,
            err(
                googleError(
                    403,
                    "Admin SDK API has not been used in project 123 before or it is disabled.",
                    "accessNotConfigured",
                    errorDomain = "usageLimits",
                    detailReason = "SERVICE_DISABLED",
                ),
            ),
        )
        assertEquals(DirectoryError.API_DISABLED, err(googleError(403, "Access Not Configured.", "SERVICE_DISABLED")))
        assertEquals(DirectoryError.LICENSES, err(googleError(412, "Domain user limit reached.", "conditionNotMet")))
        assertEquals(DirectoryError.LICENSES, err(googleError(403, "Limit exceeded.", "limitExceeded", errorDomain = "usageLimits")))
        // Google's rate and quota answers are a 403 too: not a question of being administrator.
        assertEquals(DirectoryError.BUSY, err(googleError(403, "Rate Limit Exceeded", "rateLimitExceeded", errorDomain = "usageLimits")))
        assertEquals(DirectoryError.BUSY, err(googleError(403, "User Rate Limit Exceeded", "userRateLimitExceeded", errorDomain = "usageLimits")))
        assertEquals(
            DirectoryError.BUSY,
            err(googleError(403, "Quota exceeded for quota metric 'Queries' of service 'admin.googleapis.com'.", "quotaExceeded", errorDomain = "usageLimits")),
        )
        assertEquals(DirectoryError.BUSY, err(googleError(429, "Too Many Requests", "rateLimitExceeded", errorDomain = "usageLimits")))
        assertEquals(DirectoryError.LICENSES, err(googleError(400, "No available licenses for this product.", "invalid")))
        assertEquals(DirectoryError.NETWORK, err(HttpReply(0, "")))
        assertEquals(DirectoryError.FAILED, err(googleError(500, "Backend Error", "backendError")))
        assertEquals(DirectoryError.FAILED, err(googleError(503, "The service is currently unavailable.", "backendError")))
        // A body that is not JSON is still read by its status.
        assertEquals(DirectoryError.NOT_FOUND, err(HttpReply(404, "<html>Not Found</html>")))
        assertEquals(DirectoryError.FAILED, err(HttpReply(502, "<html>Bad Gateway</html>")))
    }

    @Test
    fun aMissingDomainOnCreationIsADomainError() = runBlocking {
        val http = FakeWorkspaceHttp(googleError(404, "Domain not found.", "notFound"))
        assertEquals(DirectoryResult.Failed(DirectoryError.DOMAIN, 404), WorkspaceDirectory(http).insert(user))
        http.default = googleError(404, "Resource Not Found: customer", "notFound")
        assertEquals(DirectoryResult.Failed(DirectoryError.FAILED, 404), WorkspaceDirectory(http).insert(user))
    }

    @Test
    fun getParsesTheLoginTheFlagsAndTheCreation() = runBlocking {
        val http = FakeWorkspaceHttp(
            HttpReply(
                200,
                """{"primaryEmail":"Lea.Martin@x.org","lastLoginTime":"2026-12-01T10:00:00.000Z","changePasswordAtNextLogin":false,""" +
                    """"isAdmin":false,"isDelegatedAdmin":false,"creationTime":"2026-11-30T10:00:00.000Z","recoveryEmail":" Lea@Gmail.com ",""" +
                    """"name":{"givenName":" Léa ","familyName":"Martin","fullName":"Léa Martin"}}""",
            ),
        )
        val dir = WorkspaceDirectory(http)
        assertEquals(
            DirectoryResult.Ok(
                WorkspaceUserInfo(1796119200000L, false, false, false, 1796032800000L, "Lea.Martin@x.org", "Lea@Gmail.com", givenName = "Léa", familyName = "Martin"),
            ),
            dir.get("léa martin@x.org"),
        )
        assertEquals("GET", http.calls.single().method)
        assertEquals(
            "$DIRECTORY_USERS_URL/l%C3%A9a%20martin%40x.org?fields=primaryEmail,lastLoginTime,changePasswordAtNextLogin,isAdmin,isDelegatedAdmin,creationTime,recoveryEmail,name",
            http.calls.single().url,
        )
        http.default = HttpReply(
            200,
            """{"lastLoginTime":"1970-01-01T00:00:00.000Z","changePasswordAtNextLogin":true,"isAdmin":true,"isDelegatedAdmin":false}""",
        )
        assertEquals(DirectoryResult.Ok(WorkspaceUserInfo(0L, true, true, false, 0L, "")), dir.get("a@x.org"))
        // Nothing readable: the login is unknown (-1, not "never") and whether it is an administrator is unknown,
        // which is neither "administrator" nor "not one".
        http.default = HttpReply(200, """{"lastLoginTime":"soon","isAdmin":"false","isDelegatedAdmin":null}""")
        assertEquals(DirectoryResult.Ok(WorkspaceUserInfo(-1L, false, false, false, 0L, "", adminKnown = false)), dir.get("a@x.org"))
        // One flag missing is enough to not know.
        http.default = HttpReply(200, """{"lastLoginTime":"1970-01-01T00:00:00.000Z","isAdmin":false}""")
        assertEquals(false, (dir.get("a@x.org") as DirectoryResult.Ok).value.adminKnown)
        http.default = HttpReply(200, "not json")
        assertEquals(DirectoryResult.Failed(DirectoryError.FAILED, 200), dir.get("a@x.org"))
    }

    @Test
    fun resetPasswordPutsThePassword() = runBlocking {
        val http = FakeWorkspaceHttp()
        assertEquals(DirectoryResult.Ok(Unit), WorkspaceDirectory(http).resetPassword("a@x.org", "New-Pass"))
        val call = http.calls.single()
        assertEquals("PUT", call.method)
        assertEquals("$DIRECTORY_USERS_URL/a%40x.org", call.url)
        val json = Json.parseToJsonElement(call.body!!).jsonObject
        assertEquals("New-Pass", (json["password"] as JsonPrimitive).content)
        assertEquals("true", (json["changePasswordAtNextLogin"] as JsonPrimitive).content)
    }

    @Test
    fun nextFreeTriesTwoToNine() = runBlocking {
        val http = FakeWorkspaceHttp(HttpReply(200, "{\"primaryEmail\":\"someone@x.org\"}"))
        http.replies["$DIRECTORY_USERS_URL/lea.martin2%40x.org"] = NOT_FOUND_REPLY
        assertEquals("lea.martin2@x.org", WorkspaceDirectory(http).nextFree("lea.martin@x.org"))
        http.replies.clear()
        http.replies["$DIRECTORY_USERS_URL/lea.martin4%40x.org"] = NOT_FOUND_REPLY
        assertEquals("lea.martin4@x.org", WorkspaceDirectory(http).nextFree("lea.martin@x.org"))
        http.replies.clear()
        http.calls.clear()
        assertNull(WorkspaceDirectory(http).nextFree("lea.martin@x.org"))
        assertEquals(8, http.calls.size)
        http.default = HttpReply(0, "")
        assertNull(WorkspaceDirectory(http).nextFree("lea.martin@x.org"))
    }

    @Test
    fun nextFreeStartsAfterTheLastRefusedSuggestion() = runBlocking {
        // lea.martin2 is a group or an alias: users.get says 404, users.insert says 409.
        val http = FakeWorkspaceHttp(NOT_FOUND_REPLY)
        val dir = WorkspaceDirectory(http)
        assertEquals("lea.martin2@x.org", dir.nextFree("lea.martin@x.org"))
        assertEquals("lea.martin3@x.org", dir.nextFree("lea.martin@x.org", after = 2))
        http.calls.clear()
        assertNull(dir.nextFree("lea.martin@x.org", after = 9))
        assertTrue(http.calls.isEmpty())
    }

    @Test
    fun aNewUserNeverPrintsItsPassword() {
        assertFalse("Secret-Pass-1234" in user.toString())
        assertFalse("Secret-Pass-1234" in "$user")
    }

    private class NoCredentialAllowed : GoogleUserApiAuth {
        override val isSupported = true
        override fun grantedScopes(): Set<String> = emptySet()
        override fun requestInitializer(): HttpRequestInitializer? = fail("the credential was loaded for another address")
        override suspend fun requestDriveConsent(): DriveConsentResult = fail("no consent")
        override suspend fun requestScopes(scopes: List<String>): DriveConsentResult = fail("no consent")
    }

    @Test
    fun onlyTheDirectoryUsersEndpointIsCalled() = runBlocking<Unit> {
        val http = GoogleDirectoryHttp(NoCredentialAllowed())
        for (url in listOf(
            "https://example.org/admin/directory/v1/users",
            "https://admin.googleapis.com/admin/directory/v1/groups",
            "https://admin.googleapis.com/admin/directory/v1/users/a%40x.org/aliases",
            "https://admin.googleapis.com/admin/directory/v1/usersx",
            "https://admin.googleapis.com/admin/directory/v1/users/..",
            "http://admin.googleapis.com/admin/directory/v1/users",
            "https://admin.googleapis.com.evil.org/admin/directory/v1/users",
        )) {
            assertEquals(HttpReply(0, ""), http.send("GET", url, null), url)
        }
        assertEquals(HttpReply(0, ""), http.send("DELETE", "$DIRECTORY_USERS_URL/a%40x.org", null))
    }
}
