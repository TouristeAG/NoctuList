package com.eventmanager.app.setup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * The folder the app deploys from: the bundled form site, the functions and the rules, plus a
 * firebase.json that publishes them all. Replaces the zip the admin used to unzip by hand.
 */
class SiteWorkspace(
    private val root: File,
    private val siteFiles: List<String>,
    private val readResource: suspend (String) -> ByteArray,
) {
    /**
     * [hookRegion]: the functions' region when the functions are (or are being) deployed. The Intégration reception
     * link (every path under `/h/`) is then routed to `onboardingHook`; without it no such rewrite is written, so a
     * hosting-only deploy never depends on a function that does not exist.
     */
    suspend fun prepare(projectId: String, withStorage: Boolean, hookRegion: String? = null): File {
        require(SetupValidators.projectId(projectId)) { "invalid project id" }
        require(hookRegion == null || REGION.matches(hookRegion)) { "invalid region" }
        val dir = root.resolve(projectId).apply { mkdirs() }
        for (name in siteFiles) {
            if (name == FIREBASE_JSON) continue
            val target = dir.resolve(name)
            target.parentFile.mkdirs()
            target.writeBytes(readResource("files/webform/$name"))
        }
        dir.resolve(FIRESTORE_RULES).writeBytes(readResource("files/$FIRESTORE_RULES"))
        val storageRules = dir.resolve(STORAGE_RULES)
        if (withStorage) storageRules.writeBytes(readResource("files/$STORAGE_RULES")) else storageRules.delete()

        val bundled = Json.parseToJsonElement(readResource("files/webform/$FIREBASE_JSON").decodeToString()).jsonObject
        val config = JsonObject(
            bundled + mapOf("hosting" to withHook(hostingWithoutRules(bundled["hosting"]), hookRegion)) + buildMap {
                put("firestore", buildJsonObject { put("rules", FIRESTORE_RULES) })
                if (withStorage) put("storage", buildJsonObject { put("rules", STORAGE_RULES) })
            },
        )
        dir.resolve(FIREBASE_JSON).writeText(prettyJson.encodeToString(JsonObject.serializer(), config))
        val rc = buildJsonObject { put("projects", buildJsonObject { put("default", JsonPrimitive(projectId)) }) }
        dir.resolve(".firebaserc").writeText(prettyJson.encodeToString(JsonObject.serializer(), rc))
        return dir
    }

    /** The rules files sit in the public folder for the deploy; they must not be served. */
    private fun hostingWithoutRules(hosting: kotlinx.serialization.json.JsonElement?): JsonObject {
        val h = hosting?.jsonObject ?: JsonObject(emptyMap())
        val ignore = (h["ignore"] as? kotlinx.serialization.json.JsonArray)?.toList().orEmpty()
        val extra = listOf(FIRESTORE_RULES, STORAGE_RULES).map(::JsonPrimitive).filterNot { it in ignore }
        return JsonObject(h + ("ignore" to kotlinx.serialization.json.JsonArray(ignore + extra)))
    }

    /** The reception link's rewrite first, so no other rule can take a path under `/h/`. */
    private fun withHook(hosting: JsonObject, hookRegion: String?): JsonObject {
        if (hookRegion == null) return hosting
        val rewrites = (hosting["rewrites"] as? kotlinx.serialization.json.JsonArray)?.toList().orEmpty()
        val hook = buildJsonObject {
            put("source", HOOK_SOURCE)
            put("function", buildJsonObject {
                put("functionId", HOOK_FUNCTION)
                put("region", hookRegion)
            })
        }
        val others = rewrites.filterNot { (it as? JsonObject)?.get("source") == JsonPrimitive(HOOK_SOURCE) }
        return JsonObject(hosting + ("rewrites" to kotlinx.serialization.json.JsonArray(listOf(hook) + others)))
    }

    /**
     * Non-secret function parameters, so the deploy never stops to ask. [from] and [sa] are only used in
     * [MailMode.WORKSPACE], where both are required; in [MailMode.APP_PASSWORD] they may be blank.
     */
    fun writeFunctionParams(dir: File, projectId: String, gmailUser: String, region: String, mode: MailMode, from: String, sa: String) {
        require(SetupValidators.projectId(projectId)) { "invalid project id" }
        require(SetupValidators.gmail(gmailUser)) { "invalid gmail address" }
        require(REGION.matches(region)) { "invalid region" }
        val workspace = mode == MailMode.WORKSPACE
        require(if (workspace) SetupValidators.gmail(from) else from.isEmpty() || SetupValidators.gmail(from)) { "invalid from address" }
        require(if (workspace) SetupValidators.gmail(sa) else sa.isEmpty() || SetupValidators.gmail(sa)) { "invalid service account" }
        val file = dir.resolve("functions/.env.$projectId")
        file.parentFile.mkdirs()
        file.writeText("GMAIL_USER=$gmailUser\nREGION=$region\nMAIL_MODE=${mode.param}\nMAIL_FROM=$from\nMAIL_SA=$sa\nMAIL_PER_HOUR=100\nMAIL_PER_DAY=400\n")
    }

    private companion object {
        const val FIREBASE_JSON = "firebase.json"
        const val FIRESTORE_RULES = "firestore.rules"
        const val STORAGE_RULES = "storage.rules"
        const val HOOK_SOURCE = "/h/**"
        const val HOOK_FUNCTION = "onboardingHook"
        val REGION = Regex("^[a-z]+-[a-z]+[0-9]+$")
        val prettyJson = Json { prettyPrint = true }
    }
}
