package com.eventmanager.app.data.update

import com.google.gson.JsonParser
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/** Why a downloaded desktop update was refused; [OK] when it may be installed. */
enum class UpdateVerification { OK, BAD_URL, NO_SIGNATURE, BAD_SIGNATURE, VERSION_MISMATCH, NOT_LISTED, HASH_MISMATCH }

/**
 * A desktop update is installed only when the release signature matches. At each release,
 * ReleaseSigner signs the SHA-256 of every desktop file with an Ed25519 key kept off GitHub, and
 * writes into version.json `signedPayload` (base64 of `{"versionCode":N,"files":{"<name>":"<sha256>"}}`)
 * and `signature` (base64 of the Ed25519 signature of those exact bytes). A changed manifest or a
 * swapped file on GitHub then never reaches the installer.
 */
object UpdateSignatureVerifier {
    /** Desktop files come only from the NoctuList releases on GitHub: `<prefix><tag>/<file>`. */
    const val RELEASE_URL_PREFIX = "https://github.com/TouristeAG/NoctuList/releases/download/"

    /**
     * The primary release key, then the backup one kept elsewhere: losing the primary key must not
     * end automatic updates. Public keys only; the private ones never go to GitHub or the CI.
     */
    private val RELEASE_KEYS_BASE64 = listOf(
        "x+wIBTifeN+h1jVHymUK/v5FU/kBc7fJcDc7QGto8EA=",
        "qbTKVgNqa5yxrdigBDR2CUIuFUzfAxCzAmsYCLQadD0=",
    )

    val RELEASE_KEYS: List<ByteArray>
        get() = RELEASE_KEYS_BASE64.map { Base64.getDecoder().decode(it) }

    /** Files that passed [accept] in this run, by path, with their SHA-256 at that moment. */
    private val accepted = ConcurrentHashMap<String, String>()

    fun verify(manifest: UpdateManifest, file: File, downloadUrl: String, publicKeys: List<ByteArray>): UpdateVerification =
        check(manifest, file, downloadUrl, publicKeys).first

    /**
     * [verify], then remembers the file for [isAccepted] when it is [UpdateVerification.OK].
     * Any other result deletes the file: it is never installed or opened.
     */
    fun accept(
        manifest: UpdateManifest,
        file: File,
        downloadUrl: String,
        publicKeys: List<ByteArray> = RELEASE_KEYS,
    ): UpdateVerification {
        val key = pathKey(file)
        accepted.remove(key)
        val (result, digest) = check(manifest, file, downloadUrl, publicKeys)
        if (result == UpdateVerification.OK && digest != null) {
            accepted[key] = digest
        } else {
            file.delete()
        }
        return result
    }

    /** True only for a file [accept] let through in this run and still holding the same bytes. */
    fun isAccepted(file: File): Boolean {
        val expected = accepted[pathKey(file)] ?: return false
        return file.isFile && sha256Hex(file) == expected
    }

    /** The release file name of [downloadUrl], or null when it is not a NoctuList release download. */
    fun releaseFileName(downloadUrl: String): String? {
        if (!downloadUrl.startsWith(RELEASE_URL_PREFIX)) return null
        val rest = downloadUrl.removePrefix(RELEASE_URL_PREFIX)
        if (rest.any { it == '?' || it == '#' || it == '\\' || it == '%' || it.isWhitespace() }) return null
        val parts = rest.split('/')
        if (parts.size != 2) return null
        val (tag, name) = parts
        if (tag.isEmpty() || name.isEmpty() || tag.startsWith('.') || name.startsWith('.')) return null
        return name
    }

    fun sha256Hex(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** The result, with the file's SHA-256 once it was computed. */
    private fun check(
        manifest: UpdateManifest,
        file: File,
        downloadUrl: String,
        publicKeys: List<ByteArray>,
    ): Pair<UpdateVerification, String?> {
        val fileName = releaseFileName(downloadUrl) ?: return UpdateVerification.BAD_URL to null
        val payloadText = manifest.signedPayload?.trim().orEmpty()
        val signatureText = manifest.signature?.trim().orEmpty()
        if (payloadText.isEmpty() || signatureText.isEmpty()) return UpdateVerification.NO_SIGNATURE to null
        val payload = decode(payloadText) ?: return UpdateVerification.BAD_SIGNATURE to null
        val signature = decode(signatureText) ?: return UpdateVerification.BAD_SIGNATURE to null
        if (publicKeys.none { signedBy(it, payload, signature) }) return UpdateVerification.BAD_SIGNATURE to null
        // Signed by us but unreadable: a signer bug, refused all the same.
        val signed = parsePayload(payload) ?: return UpdateVerification.BAD_SIGNATURE to null
        // An older signed list replayed under a newer version number.
        if (signed.versionCode != manifest.latestVersionCode) return UpdateVerification.VERSION_MISMATCH to null
        val expected = signed.files[fileName] ?: return UpdateVerification.NOT_LISTED to null
        val actual = sha256Hex(file) ?: return UpdateVerification.HASH_MISMATCH to null
        if (!actual.equals(expected, ignoreCase = true)) return UpdateVerification.HASH_MISMATCH to actual
        return UpdateVerification.OK to actual
    }

    private class SignedFiles(val versionCode: Int, val files: Map<String, String>)

    private fun parsePayload(bytes: ByteArray): SignedFiles? = runCatching {
        val root = JsonParser.parseString(bytes.decodeToString()).asJsonObject
        val files = root.getAsJsonObject("files").entrySet().associate { it.key to it.value.asString }
        SignedFiles(root.get("versionCode").asInt, files)
    }.getOrNull()

    private fun signedBy(key: ByteArray, payload: ByteArray, signature: ByteArray): Boolean {
        if (key.size != Ed25519PublicKeyParameters.KEY_SIZE || signature.size != SIGNATURE_SIZE) return false
        return runCatching {
            val verifier = Ed25519Signer()
            verifier.init(false, Ed25519PublicKeyParameters(key, 0))
            verifier.update(payload, 0, payload.size)
            verifier.verifySignature(signature)
        }.getOrDefault(false)
    }

    private fun decode(text: String): ByteArray? = runCatching { Base64.getDecoder().decode(text) }.getOrNull()

    private fun pathKey(file: File): String = file.absoluteFile.normalize().path

    private const val SIGNATURE_SIZE = 64
}
