package com.eventmanager.app.setup

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SiteWorkspaceTest {
    private val root: File = Files.createTempDirectory("site ws").toFile().resolve("Files/site 4")

    private val bundled = mapOf(
        "files/webform/index.html" to "<html></html>",
        "files/webform/functions/package.json" to "{}",
        "files/webform/functions/lib/index.js" to "export {}",
        "files/webform/firebase.json" to """
            {"hosting":{"public":".","ignore":["firebase.json","**/.*","functions/**"],
              "rewrites":[{"source":"/g/**","destination":"/index.html"},{"source":"/v/**","destination":"/portal.html"}]},
             "functions":[{"source":"functions","codebase":"noctulist","runtime":"nodejs22"}]}
        """.trimIndent(),
        "files/firestore.rules" to "rules_version = '2';\nservice cloud.firestore {}",
        "files/storage.rules" to "rules_version = '2';\nservice firebase.storage {}",
    )

    private val workspace = SiteWorkspace(
        root = root,
        siteFiles = listOf("index.html", "functions/package.json", "functions/lib/index.js", "firebase.json"),
        readResource = { path -> bundled.getValue(path).encodeToByteArray() },
    )

    @AfterTest
    fun cleanUp() {
        root.parentFile.parentFile.deleteRecursively()
    }

    private fun config(dir: File): JsonObject = Json.parseToJsonElement(dir.resolve("firebase.json").readText()).jsonObject

    @Test
    fun firebaseJsonKeepsFunctionsOffHostingAndAddsRules() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = false)
        val c = config(dir)
        val ignore = c.getValue("hosting").jsonObject.getValue("ignore").jsonArray.map { it.jsonPrimitive.content }
        assertTrue("functions/**" in ignore)
        assertTrue("firestore.rules" in ignore, "rules must not be served on the public site")
        assertTrue("storage.rules" in ignore)
        assertEquals("firestore.rules", c.getValue("firestore").jsonObject.getValue("rules").jsonPrimitive.content)
        assertFalse("storage" in c)
        assertTrue(dir.resolve("firestore.rules").readText().contains("cloud.firestore"))
        assertTrue(dir.resolve("functions/lib/index.js").isFile)
        assertTrue(dir.absolutePath.contains("site 4"))
    }

    @Test
    fun storageOnlyWhenEnabled() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = true)
        assertEquals("storage.rules", config(dir).getValue("storage").jsonObject.getValue("rules").jsonPrimitive.content)
        assertTrue(dir.resolve("storage.rules").isFile)
    }

    @Test
    fun firebasercPointsToProject() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = false)
        val rc = Json.parseToJsonElement(dir.resolve(".firebaserc").readText()).jsonObject
        assertEquals("demo-project", rc.getValue("projects").jsonObject.getValue("default").jsonPrimitive.content)
    }

    @Test
    fun functionParamsFileHasTheFiveParams() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = false)
        workspace.writeFunctionParams(dir, "demo-project", "info@example.org", "europe-west6", MailMode.APP_PASSWORD, "", "")
        assertEquals(
            "GMAIL_USER=info@example.org\nREGION=europe-west6\nMAIL_MODE=app_password\nMAIL_FROM=\nMAIL_SA=\nMAIL_PER_HOUR=100\nMAIL_PER_DAY=400\n",
            dir.resolve("functions/.env.demo-project").readText(),
        )
    }

    @Test
    fun workspaceParamsNameTheFromAddressAndTheServiceAccount() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = false)
        val sa = "noctulist-mail@demo-project.iam.gserviceaccount.com"
        workspace.writeFunctionParams(dir, "demo-project", "info@example.org", "europe-west6", MailMode.WORKSPACE, "no-reply@example.org", sa)
        assertEquals(
            "GMAIL_USER=info@example.org\nREGION=europe-west6\nMAIL_MODE=workspace\nMAIL_FROM=no-reply@example.org\nMAIL_SA=$sa\nMAIL_PER_HOUR=100\nMAIL_PER_DAY=400\n",
            dir.resolve("functions/.env.demo-project").readText(),
        )
    }

    @Test
    fun writeFunctionParamsRejectsBadFrom() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = false)
        val sa = "noctulist-mail@demo-project.iam.gserviceaccount.com"
        assertFailsWith<IllegalArgumentException> {
            workspace.writeFunctionParams(dir, "demo-project", "info@example.org", "europe-west6", MailMode.WORKSPACE, "a@b.c\nX=1", sa)
        }
        assertFailsWith<IllegalArgumentException> {
            workspace.writeFunctionParams(dir, "demo-project", "info@example.org", "europe-west6", MailMode.WORKSPACE, "no-reply@example.org", "sa\nX=1")
        }
        assertFailsWith<IllegalArgumentException> {
            workspace.writeFunctionParams(dir, "demo-project", "info@example.org", "europe-west6", MailMode.WORKSPACE, "no-reply@example.org", "")
        }
        assertFalse(dir.resolve("functions/.env.demo-project").exists())
    }

    @Test
    fun existingNodeModulesSurvive() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = false)
        val kept = dir.resolve("functions/node_modules/x/index.js").apply { parentFile.mkdirs(); writeText("x") }
        workspace.prepare("demo-project", withStorage = false)
        assertTrue(kept.isFile)
    }

    @Test
    fun noSecretEverLandsOnDisk() = runBlocking {
        val dir = workspace.prepare("demo-project", withStorage = true)
        workspace.writeFunctionParams(dir, "demo-project", "info@example.org", "europe-west1", MailMode.APP_PASSWORD, "", "")
        val secret = "abcd efgh ijkl mnop"
        assertFalse(dir.walkTopDown().filter { it.isFile }.any { it.readText().contains(secret) })
        assertTrue(config(dir).getValue("functions") is JsonArray)
    }

    @Test
    fun theReceptionRewriteIsThereOnlyWithTheServer() = runBlocking {
        val others = listOf("/g/**" to "/index.html", "/v/**" to "/portal.html")
        fun rewrites(dir: File) = config(dir).getValue("hosting").jsonObject.getValue("rewrites").jsonArray.map { it.jsonObject }
        fun plain(list: List<JsonObject>) = list.filter { "destination" in it }
            .map { it.getValue("source").jsonPrimitive.content to it.getValue("destination").jsonPrimitive.content }

        val withHook = rewrites(workspace.prepare("demo-project", withStorage = false, hookRegion = "europe-west6"))
        val first = withHook.first()
        assertEquals("/h/**", first.getValue("source").jsonPrimitive.content)
        val function = first.getValue("function").jsonObject
        assertEquals("onboardingHook", function.getValue("functionId").jsonPrimitive.content)
        assertEquals("europe-west6", function.getValue("region").jsonPrimitive.content)
        assertEquals(1, withHook.count { it["source"]?.jsonPrimitive?.content == "/h/**" })
        assertEquals(others, plain(withHook.drop(1)))
        assertEquals(withHook.size - 1, plain(withHook).size)

        val without = rewrites(workspace.prepare("demo-project", withStorage = false))
        assertTrue(without.none { it["source"]?.jsonPrimitive?.content == "/h/**" })
        assertEquals(others, plain(without))
        assertEquals(others.size, without.size)
    }
}
