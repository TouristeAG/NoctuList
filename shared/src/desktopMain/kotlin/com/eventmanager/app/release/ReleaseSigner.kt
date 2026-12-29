package com.eventmanager.app.release

import com.eventmanager.app.data.update.UpdateManifestEvaluator
import com.eventmanager.app.data.update.UpdateSignatureVerifier
import com.eventmanager.app.data.update.UpdateVerification
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import kotlin.system.exitProcess

/**
 * Signs the desktop files of a GitHub release into version.json, on the owner's computer only
 * (never on the CI: the private key stays off GitHub). See .github/PUBLISHING.md.
 *
 * ```
 * ./gradlew :desktopApp:signRelease -PsigningKey=$HOME/.noctulist-release/primary.key
 * ./gradlew :desktopApp:signRelease -PgenerateKeys=$HOME/.noctulist-release-new
 * ```
 */
fun main(args: Array<String>) {
    exitProcess(ReleaseSigner.run(args.toList()))
}

class SignerException(message: String) : Exception(message)

object ReleaseSigner {
    const val REPOSITORY = "TouristeAG/NoctuList"

    /** Fields of version.json that point at a desktop file: each one must be signed. */
    val DESKTOP_URL_FIELDS = listOf(
        "desktopDownloadUrlDmgArm64",
        "desktopDownloadUrlDmgX86",
        "desktopDownloadUrlDmg",
        "desktopDownloadUrlMsi",
        "desktopDownloadUrlExe",
        "desktopDownloadUrlDeb",
        "desktopDownloadUrlAppImage",
        "desktopDownloadUrl",
    )

    private val USAGE = """
        |Sign a release:   --key <primary.key> [--manifest version.json] [--release-dir <folder>]
        |                  Downloads the release named by latestVersionName with gh, unless
        |                  --release-dir already holds its NoctuList-* files.
        |New key pairs:    --generate-keys <folder>
    """.trimMargin()

    fun run(args: List<String>): Int {
        return try {
            val options = parseOptions(args)
            when {
                options.containsKey("--generate-keys") -> generateKeys(File(options.getValue("--generate-keys")))
                options.containsKey("--key") -> sign(
                    keyFile = File(options.getValue("--key")),
                    manifestFile = File(options["--manifest"] ?: "version.json"),
                    releaseDir = options["--release-dir"]?.let(::File),
                )
                else -> {
                    println(USAGE)
                    return 2
                }
            }
            0
        } catch (e: SignerException) {
            System.err.println("signRelease: ${e.message}")
            1
        }
    }

    private fun parseOptions(args: List<String>): Map<String, String> {
        val options = mutableMapOf<String, String>()
        var i = 0
        while (i < args.size) {
            val name = args[i]
            val value = args.getOrNull(i + 1)
            if (!name.startsWith("--") || value == null || value.startsWith("--")) throw SignerException("bad arguments\n$USAGE")
            options[name] = value
            i += 2
        }
        return options
    }

    private fun sign(keyFile: File, manifestFile: File, releaseDir: File?) {
        if (!manifestFile.isFile) throw SignerException("no manifest at ${manifestFile.absolutePath}")
        val manifestText = manifestFile.readText()
        val key = readKey(keyFile)
        val dir = releaseDir ?: download(tagOf(manifestText))
        try {
            val files = dir.listFiles().orEmpty()
                .filter { it.isFile && it.name.startsWith("NoctuList-") }
                .associateBy { it.name }
            val signed = signInto(manifestText, files, key, UpdateSignatureVerifier.RELEASE_KEYS)
            manifestFile.writeText(signed)
            println("Signed ${files.size} files into ${manifestFile.path}. Next: commit it, push main, copy it to the manifest repository.")
        } finally {
            if (releaseDir == null) dir.deleteRecursively()
        }
    }

    /**
     * [manifestText] with `signedPayload` and `signature` for every file of [files], checked the way
     * the app checks it, against [trustedKeys] (the app's built-in keys when signing for real).
     */
    fun signInto(
        manifestText: String,
        files: Map<String, File>,
        key: Ed25519PrivateKeyParameters,
        trustedKeys: List<ByteArray>,
    ): String {
        val root = runCatching { JsonParser.parseString(manifestText).asJsonObject }
            .getOrElse { throw SignerException("the manifest is not a JSON object") }
        val versionCode = runCatching { root.get("latestVersionCode").asInt }
            .getOrElse { throw SignerException("the manifest has no latestVersionCode") }
        val tag = tagOf(root)
        val urls = DESKTOP_URL_FIELDS.mapNotNull { field ->
            val value = root.get(field)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
            if (value.isEmpty()) null else field to value
        }
        if (urls.isEmpty()) throw SignerException("the manifest has no desktop download URL")
        val wrong = urls.filter { (_, url) ->
            !url.startsWith("${UpdateSignatureVerifier.RELEASE_URL_PREFIX}$tag/") ||
                UpdateSignatureVerifier.releaseFileName(url)?.let { it in files } != true
        }
        if (wrong.isNotEmpty()) {
            throw SignerException(
                "not a file of release $tag: " + wrong.joinToString { (field, url) -> "$field = $url" },
            )
        }
        val hashes = files.toSortedMap().mapValues { (name, file) ->
            UpdateSignatureVerifier.sha256Hex(file) ?: throw SignerException("cannot read $name")
        }
        val payload = payloadJson(versionCode, hashes).encodeToByteArray()
        root.addProperty("signedPayload", Base64.getEncoder().encodeToString(payload))
        root.addProperty("signature", Base64.getEncoder().encodeToString(signBytes(key, payload)))
        val text = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n"

        val manifest = UpdateManifestEvaluator.parseManifest(text)
        urls.forEach { (field, url) ->
            val file = files.getValue(UpdateSignatureVerifier.releaseFileName(url)!!)
            when (val result = UpdateSignatureVerifier.verify(manifest, file, url, trustedKeys)) {
                UpdateVerification.OK -> Unit
                UpdateVerification.BAD_SIGNATURE ->
                    throw SignerException("this key is not one of the app's built-in release keys")
                else -> throw SignerException("$field: $result")
            }
        }
        return text
    }

    /** `{"versionCode":N,"files":{...}}`, names sorted: the exact bytes that are signed. */
    fun payloadJson(versionCode: Int, files: Map<String, String>): String {
        val root = JsonObject()
        root.addProperty("versionCode", versionCode)
        val list = JsonObject()
        files.toSortedMap().forEach { (name, hash) -> list.addProperty(name, hash.lowercase()) }
        root.add("files", list)
        return GsonBuilder().disableHtmlEscaping().create().toJson(root)
    }

    /** A key file holds the base64 of the 32-byte Ed25519 private key, on one line. */
    fun readKey(file: File): Ed25519PrivateKeyParameters {
        if (!file.isFile) throw SignerException("no key at ${file.absolutePath}")
        val bytes = runCatching { Base64.getDecoder().decode(file.readText().trim()) }.getOrNull()
        if (bytes == null || bytes.size != Ed25519PrivateKeyParameters.KEY_SIZE) {
            throw SignerException("${file.name} is not a release key")
        }
        return Ed25519PrivateKeyParameters(bytes, 0)
    }

    /**
     * Writes `primary.key` and `backup.key` (private, owner-only) with their `.pub` files in [dir],
     * and prints the public keys. Never overwrites a key.
     */
    fun generateKeys(dir: File) {
        val names = listOf("primary", "backup")
        names.forEach { name ->
            if (File(dir, "$name.key").exists()) throw SignerException("${File(dir, "$name.key")} exists, not overwritten")
        }
        dir.mkdirs()
        ownerOnly(dir, "rwx------")
        names.forEach { name ->
            val generator = Ed25519KeyPairGenerator()
            generator.init(Ed25519KeyGenerationParameters(SecureRandom()))
            val private = generator.generateKeyPair().private as Ed25519PrivateKeyParameters
            writePrivate(File(dir, "$name.key"), Base64.getEncoder().encodeToString(private.encoded) + "\n")
            val public = Base64.getEncoder().encodeToString(private.generatePublicKey().encoded)
            File(dir, "$name.pub").writeText(public + "\n")
            println("$name public key: $public")
        }
        println("Put both public keys in UpdateSignatureVerifier. Keep backup.key somewhere else (a password manager), never on GitHub.")
    }

    private fun signBytes(key: Ed25519PrivateKeyParameters, bytes: ByteArray): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, key)
        signer.update(bytes, 0, bytes.size)
        return signer.generateSignature()
    }

    private fun tagOf(manifestText: String): String =
        tagOf(runCatching { JsonParser.parseString(manifestText).asJsonObject }.getOrElse { throw SignerException("the manifest is not a JSON object") })

    private fun tagOf(root: JsonObject): String =
        runCatching { root.get("latestVersionName").asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: throw SignerException("the manifest has no latestVersionName")

    private fun download(tag: String): File {
        val dir = Files.createTempDirectory("noctulist-release-").toFile()
        println("Downloading the NoctuList-* files of release $tag")
        val exit = runCatching {
            ProcessBuilder("gh", "release", "download", tag, "--repo", REPOSITORY, "--pattern", "NoctuList-*", "--dir", dir.path)
                .inheritIO()
                .start()
                .waitFor()
        }.getOrDefault(-1)
        if (exit != 0) {
            dir.deleteRecursively()
            throw SignerException("gh release download $tag failed (is gh installed and signed in?)")
        }
        return dir
    }

    /** Created owner-only from the start where the system has POSIX permissions (not on Windows). */
    private fun writePrivate(file: File, text: String) {
        val path = file.toPath()
        try {
            Files.createFile(path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
        } catch (e: UnsupportedOperationException) {
            Files.createFile(path)
        }
        file.writeText(text)
    }

    /** POSIX permissions where the system has them (not on Windows). */
    private fun ownerOnly(file: File, permissions: String) {
        runCatching { Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString(permissions)) }
    }
}
