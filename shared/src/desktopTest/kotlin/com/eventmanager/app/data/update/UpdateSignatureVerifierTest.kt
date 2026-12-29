package com.eventmanager.app.data.update

import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateSignatureVerifierTest {
    private val name = "NoctuList-4.0.1-arm64.dmg"
    private val url = "https://github.com/TouristeAG/NoctuList/releases/download/4.0.1/$name"

    private fun newKey(): Ed25519PrivateKeyParameters {
        val generator = Ed25519KeyPairGenerator()
        generator.init(Ed25519KeyGenerationParameters(SecureRandom()))
        return generator.generateKeyPair().private as Ed25519PrivateKeyParameters
    }

    private val primary = newKey()
    private val backup = newKey()
    private val trusted = listOf(primary.generatePublicKey().encoded, backup.generatePublicKey().encoded)

    private fun file(bytes: ByteArray = "dmg bytes".encodeToByteArray()): File =
        File.createTempFile("noctulist-update", ".dmg").apply {
            deleteOnExit()
            writeBytes(bytes)
        }

    private fun sha256(f: File): String =
        MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

    /** The JSON is written here by hand, so the test does not depend on the code it checks. */
    private fun payload(versionCode: Int, files: Map<String, String>): ByteArray =
        ("{\"versionCode\":$versionCode,\"files\":{" +
            files.entries.joinToString(",") { "\"${it.key}\":\"${it.value}\"" } + "}}").encodeToByteArray()

    private fun sign(key: Ed25519PrivateKeyParameters, bytes: ByteArray): String {
        val signer = Ed25519Signer()
        signer.init(true, key)
        signer.update(bytes, 0, bytes.size)
        return Base64.getEncoder().encodeToString(signer.generateSignature())
    }

    private fun manifest(
        payload: ByteArray,
        signature: String?,
        latest: Int = 60,
    ) = UpdateManifest(
        latestVersionCode = latest,
        latestVersionName = "4.0.1",
        desktopDownloadUrlDmgArm64 = url,
        signedPayload = Base64.getEncoder().encodeToString(payload),
        signature = signature,
    )

    private fun signedFor(f: File, key: Ed25519PrivateKeyParameters = primary, versionCode: Int = 60): UpdateManifest {
        val bytes = payload(versionCode, mapOf(name to sha256(f), "NoctuList-4.0.1.msi" to "00".repeat(32)))
        return manifest(bytes, sign(key, bytes))
    }

    @Test
    fun matchingFileAndSignatureAreAccepted() {
        val f = file()
        assertEquals(UpdateVerification.OK, UpdateSignatureVerifier.verify(signedFor(f), f, url, trusted))
    }

    @Test
    fun theBackupKeyIsAcceptedToo() {
        val f = file()
        assertEquals(UpdateVerification.OK, UpdateSignatureVerifier.verify(signedFor(f, key = backup), f, url, trusted))
    }

    @Test
    fun oneChangedByteIsAHashMismatch() {
        val f = file()
        val m = signedFor(f)
        f.writeBytes("dmg bytez".encodeToByteArray())
        assertEquals(UpdateVerification.HASH_MISMATCH, UpdateSignatureVerifier.verify(m, f, url, trusted))
    }

    @Test
    fun aPayloadSignedByAnUnknownKeyIsRefused() {
        val f = file()
        assertEquals(UpdateVerification.BAD_SIGNATURE, UpdateSignatureVerifier.verify(signedFor(f, key = newKey()), f, url, trusted))
    }

    @Test
    fun aPayloadChangedAfterSigningIsRefused() {
        val f = file()
        val signed = payload(60, mapOf(name to sha256(f)))
        val other = payload(60, mapOf(name to "11".repeat(32)))
        assertEquals(UpdateVerification.BAD_SIGNATURE, UpdateSignatureVerifier.verify(manifest(other, sign(primary, signed)), f, url, trusted))
    }

    @Test
    fun aSignatureThatIsNotBase64IsRefused() {
        val f = file()
        val bytes = payload(60, mapOf(name to sha256(f)))
        assertEquals(UpdateVerification.BAD_SIGNATURE, UpdateSignatureVerifier.verify(manifest(bytes, "not base64 !"), f, url, trusted))
    }

    @Test
    fun anOlderSignedVersionIsAVersionMismatch() {
        val f = file()
        assertEquals(UpdateVerification.VERSION_MISMATCH, UpdateSignatureVerifier.verify(signedFor(f, versionCode = 59), f, url, trusted))
    }

    @Test
    fun aFileMissingFromTheSignedListIsRefused() {
        val f = file()
        val bytes = payload(60, mapOf("NoctuList-4.0.1.msi" to sha256(f)))
        assertEquals(UpdateVerification.NOT_LISTED, UpdateSignatureVerifier.verify(manifest(bytes, sign(primary, bytes)), f, url, trusted))
    }

    @Test
    fun onlyReleaseDownloadsOfTheNoctuListRepositoryAreAccepted() {
        val f = file()
        val m = signedFor(f)
        listOf(
            "http://github.com/TouristeAG/NoctuList/releases/download/4.0.1/$name",
            "https://github.com/someone/NoctuList/releases/download/4.0.1/$name",
            "https://github.com/TouristeAG/NoctuListX/releases/download/4.0.1/$name",
            "https://github.com.evil.example/TouristeAG/NoctuList/releases/download/4.0.1/$name",
            "https://github.com/TouristeAG/NoctuList/releases/download/4.0.1/../../../x/$name",
            "https://github.com/TouristeAG/NoctuList/releases/download/4.0.1/$name?x=1",
            "",
        ).forEach { bad ->
            assertEquals(UpdateVerification.BAD_URL, UpdateSignatureVerifier.verify(m, f, bad, trusted), bad)
        }
    }

    @Test
    fun aManifestWithoutSignatureIsRefused() {
        val f = file()
        val bytes = payload(60, mapOf(name to sha256(f)))
        assertEquals(UpdateVerification.NO_SIGNATURE, UpdateSignatureVerifier.verify(manifest(bytes, null), f, url, trusted))
        assertEquals(UpdateVerification.NO_SIGNATURE, UpdateSignatureVerifier.verify(manifest(bytes, " "), f, url, trusted))
        val unsigned = UpdateManifest(latestVersionCode = 60, desktopDownloadUrlDmgArm64 = url)
        assertEquals(UpdateVerification.NO_SIGNATURE, UpdateSignatureVerifier.verify(unsigned, f, url, trusted))
    }

    @Test
    fun aRefusedDownloadIsDeletedAndNeverInstallable() {
        val f = file()
        val m = signedFor(f)
        f.writeBytes("tampered".encodeToByteArray())
        assertEquals(UpdateVerification.HASH_MISMATCH, UpdateSignatureVerifier.accept(m, f, url, trusted))
        assertFalse(f.exists(), "the refused file is deleted")
        assertFalse(UpdateSignatureVerifier.isAccepted(f))
    }

    @Test
    fun onlyTheAcceptedBytesCanBeInstalled() {
        val f = file()
        assertFalse(UpdateSignatureVerifier.isAccepted(f), "a file that was never checked is not installed")
        assertEquals(UpdateVerification.OK, UpdateSignatureVerifier.accept(signedFor(f), f, url, trusted))
        assertTrue(UpdateSignatureVerifier.isAccepted(f))
        // Swapped on disk between the check and the install.
        f.writeBytes("swapped".encodeToByteArray())
        assertFalse(UpdateSignatureVerifier.isAccepted(f))
    }

    @Test
    fun theBuiltInKeysAreTwoEd25519PublicKeys() {
        assertEquals(2, UpdateSignatureVerifier.RELEASE_KEYS.size)
        UpdateSignatureVerifier.RELEASE_KEYS.forEach { assertEquals(32, it.size) }
        assertTrue(UpdateSignatureVerifier.RELEASE_KEYS[0].contentEquals(UpdateSignatureVerifier.RELEASE_KEYS[1]).not())
    }
}
