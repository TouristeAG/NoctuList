package com.eventmanager.app.release

import com.eventmanager.app.data.update.UpdateManifestEvaluator
import com.eventmanager.app.data.update.UpdateSignatureVerifier
import com.eventmanager.app.data.update.UpdateVerification
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ReleaseSignerTest {
    private val prefix = "https://github.com/TouristeAG/NoctuList/releases/download/4.0.1/"

    private fun newKey(): Ed25519PrivateKeyParameters {
        val generator = Ed25519KeyPairGenerator()
        generator.init(Ed25519KeyGenerationParameters(SecureRandom()))
        return generator.generateKeyPair().private as Ed25519PrivateKeyParameters
    }

    private fun releaseFiles(vararg names: String): Map<String, File> {
        val dir = Files.createTempDirectory("release-test").toFile().apply { deleteOnExit() }
        return names.associateWith { name -> File(dir, name).apply { writeText("bytes of $name"); deleteOnExit() } }
    }

    private val manifest = """
        {
          "latestVersionCode": 60,
          "latestVersionName": "4.0.1",
          "changelogShort": "Toute l'app passe à un même style, l’accueil aussi.",
          "desktopDownloadUrlDmgArm64": "${prefix}NoctuList-4.0.1-arm64.dmg",
          "desktopDownloadUrlMsi": "${prefix}NoctuList-4.0.1.msi",
          "changelogVersions": [
            {
              "versionCode": 60,
              "items": []
            }
          ]
        }
    """.trimIndent()

    @Test
    fun everyDesktopFileIsSignedAndTheAppAcceptsIt() {
        val key = newKey()
        val files = releaseFiles("NoctuList-4.0.1-arm64.dmg", "NoctuList-4.0.1.msi")
        val signed = ReleaseSigner.signInto(manifest, files, key, listOf(key.generatePublicKey().encoded))
        val parsed = UpdateManifestEvaluator.parseManifest(signed)
        listOf("NoctuList-4.0.1-arm64.dmg", "NoctuList-4.0.1.msi").forEach { name ->
            assertEquals(
                UpdateVerification.OK,
                UpdateSignatureVerifier.verify(parsed, files.getValue(name), prefix + name, listOf(key.generatePublicKey().encoded)),
            )
        }
        // The rest of the manifest is kept as it was: no \u0027 for apostrophes, no 60.0.
        assertTrue("\"changelogShort\": \"Toute l'app passe à un même style, l’accueil aussi.\"" in signed, signed)
        assertTrue("\"latestVersionCode\": 60," in signed, signed)
        val payload = Base64.getDecoder().decode(parsed.signedPayload).decodeToString()
        assertTrue(payload.startsWith("{\"versionCode\":60,\"files\":{\"NoctuList-4.0.1-arm64.dmg\":\""), payload)
    }

    @Test
    fun aKeyTheAppDoesNotTrustIsRefused() {
        val files = releaseFiles("NoctuList-4.0.1-arm64.dmg", "NoctuList-4.0.1.msi")
        val failure = assertFailsWith<SignerException> {
            ReleaseSigner.signInto(manifest, files, newKey(), listOf(newKey().generatePublicKey().encoded))
        }
        assertTrue("built-in" in failure.message.orEmpty(), failure.message)
    }

    @Test
    fun aManifestFileMissingFromTheReleaseIsRefused() {
        val files = releaseFiles("NoctuList-4.0.1-arm64.dmg")
        val key = newKey()
        val failure = assertFailsWith<SignerException> {
            ReleaseSigner.signInto(manifest, files, key, listOf(key.generatePublicKey().encoded))
        }
        assertTrue("desktopDownloadUrlMsi" in failure.message.orEmpty(), failure.message)
    }

    @Test
    fun generatedKeysReadBackAndAreNeverOverwritten() {
        val dir = Files.createTempDirectory("release-keys").toFile().apply { deleteOnExit() }
        ReleaseSigner.generateKeys(dir)
        listOf("primary", "backup").forEach { name ->
            val key = ReleaseSigner.readKey(File(dir, "$name.key"))
            val public = Base64.getDecoder().decode(File(dir, "$name.pub").readText().trim())
            assertTrue(key.generatePublicKey().encoded.contentEquals(public))
        }
        val before = File(dir, "primary.key").readText()
        assertFailsWith<SignerException> { ReleaseSigner.generateKeys(dir) }
        assertEquals(before, File(dir, "primary.key").readText())
        dir.deleteRecursively()
    }

    @Test
    fun theLocalReleaseKeysMatchTheBuiltInOnes() {
        // Only on the release computer. Public files only: the private backup key may be kept
        // elsewhere, and tests never need to read a private key.
        val dir = File(System.getProperty("user.home"), ".noctulist-release")
        listOf("primary", "backup").forEachIndexed { index, name ->
            val file = File(dir, "$name.pub")
            if (!file.isFile) return@forEachIndexed
            val public = Base64.getDecoder().decode(file.readText().trim())
            assertTrue(public.contentEquals(UpdateSignatureVerifier.RELEASE_KEYS[index]), "$name.pub")
        }
    }
}
