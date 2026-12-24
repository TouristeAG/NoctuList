package com.eventmanager.app.ui.guestform

import com.eventmanager.app.platform.PlatformFileManager
import com.eventmanager.app.resources.Res
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * The static public form site, shipped inside the app so an admin can export it and deploy it
 * once to Firebase Hosting. The Gradle `syncWebFormResources` task keeps these bytes aligned
 * with the `webform/` folder at the repo root.
 */
object GuestFormSiteBundle {

    val files: List<String> = listOf(
        "index.html",
        "styles.css",
        "app.js",
        "i18n.js",
        "topo.js",
        "photo.html",
        "photo.js",
        "photo-i18n.js",
        // PhotoBooth download page (/b/).
        "photobooth.html",
        "photobooth.js",
        "photobooth-common.js",
        "photobooth-i18n.js",
        "photobooth.css",
        "firebase.json",
        // Shared Sunset Mist theme (light / dark) and self-hosted font.
        "theme.css",
        "theme.js",
        "firebase-env.js",
        "fonts/nunito-400.ttf",
        "fonts/nunito-600.ttf",
        "fonts/nunito-700.ttf",
        "fonts/nunito-800.ttf",
        "fonts/nunito-300-italic.ttf",
        "fonts/OFL.txt",
        "icons/icon-192.png",
        "icons/icon-512.png",
        "icons/icon-maskable-512.png",
        "icons/apple-touch-icon.png",
        "favicon.ico",
        // Volunteer portal: registration (/s/) and personal space (/v/).
        "signup.html",
        "signup.js",
        "portal.html",
        "portal.js",
        "portal.css",
        "portal-i18n.js",
        "portal-common.js",
        // Offline QR code in the volunteer space and the service worker that keeps it.
        "portal-qr.js",
        "portal-certificate.js",
        "portal-richdoc.js",
        "portal-sw.js",
        // Site drop-downs and the NoctuSpace-Temps looks, with their self-hosted typefaces.
        "portal-style-boot.js",
        "portal-styles.js",
        "portal-styles.css",
        "portal-style-fonts.css",
        "ns-select.js",
        "fonts/archivo-italic-latin.woff2",
        "fonts/archivo-italic-latin-ext.woff2",
        "fonts/bricolage-grotesque-latin.woff2",
        "fonts/bricolage-grotesque-latin-ext.woff2",
        "fonts/instrument-serif-latin.woff2",
        "fonts/instrument-serif-latin-ext.woff2",
        "fonts/instrument-serif-italic-latin.woff2",
        "fonts/instrument-serif-italic-latin-ext.woff2",
        "fonts/inter-tight-latin.woff2",
        "fonts/inter-tight-latin-ext.woff2",
        "fonts/newsreader-latin.woff2",
        "fonts/newsreader-latin-ext.woff2",
        "fonts/newsreader-italic-latin.woff2",
        "fonts/newsreader-italic-latin-ext.woff2",
        "fonts/plus-jakarta-sans-latin.woff2",
        "fonts/plus-jakarta-sans-latin-ext.woff2",
        "fonts/space-grotesk-latin.woff2",
        "fonts/space-grotesk-latin-ext.woff2",
        "fonts/licenses/archivo-OFL.txt",
        "fonts/licenses/bricolagegrotesque-OFL.txt",
        "fonts/licenses/instrumentserif-OFL.txt",
        "fonts/licenses/intertight-OFL.txt",
        "fonts/licenses/newsreader-OFL.txt",
        "fonts/licenses/plusjakartasans-OFL.txt",
        "fonts/licenses/spacegrotesk-OFL.txt",
        "vendor/qrcode.js",
        "manifest.webmanifest",
        "portal-org.webmanifest",
        // Cloud Functions (portal server): sources are prebuilt into lib/index.js.
        "functions/package.json",
        "functions/package-lock.json",
        "functions/lib/index.js",
        "functions/assets/OFL.txt",
        "functions/assets/nunito-400.ttf",
        "functions/assets/nunito-700.ttf",
        "functions/assets/nunito-latin-400-italic.woff",
        "functions/assets/nunito-latin-700-italic.woff",
        "functions/assets/nunito-latin-ext-400-italic.woff",
        "functions/assets/nunito-latin-ext-700-italic.woff",
    )

    @OptIn(ExperimentalResourceApi::class)
    suspend fun exportZip(fileManager: PlatformFileManager): Boolean {
        val zip = File(fileManager.getCacheDirectory(), "noctulist-guestform-site.zip")
        zip.parentFile?.mkdirs()
        return runCatching {
            ZipOutputStream(zip.outputStream().buffered()).use { out ->
                for (name in files) {
                    val bytes = Res.readBytes("files/webform/$name")
                    out.putNextEntry(ZipEntry(name))
                    out.write(bytes)
                    out.closeEntry()
                }
            }
            fileManager.saveFileToUserLocation(
                zip,
                "noctulist-guestform-site.zip",
                "application/zip",
            )
        }.getOrDefault(false)
    }
}
