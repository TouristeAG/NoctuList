package com.eventmanager.app.data.update

import com.eventmanager.app.ui.desktop.DesktopNavigationHooks
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities
import kotlin.system.exitProcess

/**
 * Installs a downloaded update in place and reopens NoctuList, so nobody has to drag the app
 * into Applications or click through an installer.
 *
 * macOS: a script waits for the app to quit, copies the .app out of the DMG over the installed one
 * and reopens it. Windows: a script waits for the app to quit, runs the MSI with `/passive`
 * (one administrator prompt, a progress bar, no clicks) and reopens it.
 *
 * Only works from a packaged install the app can write to (not from `:run`, a DMG, a translocated
 * copy, or Linux). Callers fall back to opening the file when [canInstallInPlace] is false or
 * [installAndRestart] fails.
 */
object DesktopSelfUpdater {
    private const val QUIT_DELAY_MS = 2_500L
    private const val FORCED_EXIT_DELAY_MS = 10_000L

    private val osName = System.getProperty("os.name").orEmpty().lowercase()
    private val isMac = "mac" in osName || "darwin" in osName
    private val isWindows = "win" in osName

    /** The packaged launcher (`…/NoctuList.app/Contents/MacOS/NoctuList` or `…\NoctuList.exe`), null under `:run`. */
    private fun launcherPath(): File? =
        System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.isFile }

    private fun macAppBundle(): File? {
        val bundle = launcherPath()?.parentFile?.parentFile?.parentFile ?: return null
        if (!bundle.name.endsWith(".app", ignoreCase = true)) return null
        if ("/AppTranslocation/" in bundle.absolutePath) return null
        val parent = bundle.absoluteFile.parentFile ?: return null
        return bundle.takeIf { it.canWrite() && parent.canWrite() }
    }

    private fun windowsExe(): File? =
        launcherPath()?.takeIf { it.name.endsWith(".exe", ignoreCase = true) }

    fun canInstallInPlace(filePath: String): Boolean {
        val name = filePath.lowercase()
        return when {
            isMac -> name.endsWith(".dmg") && macAppBundle() != null
            isWindows -> name.endsWith(".msi") && windowsExe() != null
            else -> false
        }
    }

    /** Starts the installer script and quits the app. Returns false (and keeps running) if the script could not start. */
    fun installAndRestart(file: File): Boolean {
        if (!canInstallInPlace(file.absolutePath)) return false
        val started = runCatching {
            when {
                isMac -> startMac(file, macAppBundle()!!)
                isWindows -> startWindows(file, windowsExe()!!)
                else -> false
            }
        }.getOrElse {
            it.printStackTrace()
            false
        }
        if (started) quitSoon()
        return started
    }

    private fun startMac(dmg: File, bundle: File): Boolean {
        val dir = dmg.absoluteFile.parentFile
        val script = copyScript("install-update-macos.sh", File(dir, "install-update-macos.sh")) ?: return false
        script.setExecutable(true)
        val log = File(dir, "install-update.log")
        ProcessBuilder(
            "/bin/bash",
            script.absolutePath,
            ProcessHandle.current().pid().toString(),
            dmg.absolutePath,
            bundle.absolutePath,
        )
            .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log))
            .redirectErrorStream(true)
            .start()
        return true
    }

    private fun startWindows(msi: File, exe: File): Boolean {
        val dir = msi.absoluteFile.parentFile
        val script = copyScript("install-update-windows.ps1", File(dir, "install-update-windows.ps1")) ?: return false
        val commandLine = listOf(
            "powershell.exe -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden",
            "-File \"${script.absolutePath}\"",
            "-AppPid ${ProcessHandle.current().pid()}",
            "-Msi \"${msi.absolutePath}\"",
            "-Exe \"${exe.absolutePath}\"",
            "-MsiLog \"${File(dir, "install-update-msi.log").absolutePath}\"",
            "-LogFile \"${File(dir, "install-update.log").absolutePath}\"",
        ).joinToString(" ")
        // Started through WMI so it does not belong to the app's process tree: the jpackage
        // launcher may close its job object (and every child) when the app quits.
        val quoted = commandLine.replace("'", "''")
        val launcher = """
            ${'$'}cmd = '$quoted'
            try {
                ${'$'}r = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = ${'$'}cmd }
                if (${'$'}r.ReturnValue -ne 0) { throw "Win32_Process.Create returned ${'$'}(${'$'}r.ReturnValue)" }
            } catch {
                Start-Process -FilePath cmd.exe -ArgumentList @('/c', 'start', '""', ${'$'}cmd) -WindowStyle Hidden
            }
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(launcher.toByteArray(StandardCharsets.UTF_16LE))
        val process = ProcessBuilder(
            "powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
            "-EncodedCommand", encoded,
        )
            .redirectOutput(ProcessBuilder.Redirect.appendTo(File(dir, "install-update.log")))
            .redirectErrorStream(true)
            .start()
        if (!process.waitFor(20, TimeUnit.SECONDS)) {
            process.destroy()
            return false
        }
        return process.exitValue() == 0
    }

    private fun copyScript(resourceName: String, target: File): File? {
        val input = DesktopSelfUpdater::class.java.getResourceAsStream("/update/$resourceName") ?: return null
        input.use { stream -> target.outputStream().use { stream.copyTo(it) } }
        return target
    }

    /** Leaves the "restarting" message on screen for a moment, then quits the normal way. */
    private fun quitSoon() {
        Thread {
            Thread.sleep(QUIT_DELAY_MS)
            SwingUtilities.invokeLater {
                // onQuit also wipes the PhotoBooth photos, like closing the window.
                val quit = DesktopNavigationHooks.onQuit
                if (quit != null) {
                    quit()
                } else {
                    runCatching { DesktopNavigationHooks.endPhotoBoothSession?.invoke() }
                    exitProcess(0)
                }
            }
            // The installer waits for this process to end: never let a stuck shutdown block it.
            Thread.sleep(FORCED_EXIT_DELAY_MS)
            exitProcess(0)
        }.apply {
            isDaemon = true
            name = "noctulist-update-quit"
        }.start()
    }
}
