package com.eventmanager.app.desktop

import java.io.File
import javax.imageio.ImageIO

/** Window and tray icon; the artwork comes from scripts/brand/generate_brand_assets.py. */
object DesktopAppIcon {
    private const val CLASSPATH_ICON = "/noctulist-icon.png"

    fun resolveIconFile(): File? {
        val workingDir = File(System.getProperty("user.dir"))
        val candidates = listOf(
            workingDir.resolve("../desktopApp/icons/icon.png"),
            workingDir.resolve("desktopApp/icons/icon.png"),
            workingDir.resolve("icons/icon.png"),
        )
        return candidates.firstOrNull { it.isFile }
    }

    fun loadAwtIcon(): java.awt.Image? {
        DesktopAppIcon::class.java.getResourceAsStream(CLASSPATH_ICON)?.use { stream ->
            return ImageIO.read(stream)
        }
        return resolveIconFile()?.let { file -> ImageIO.read(file) }
    }
}
