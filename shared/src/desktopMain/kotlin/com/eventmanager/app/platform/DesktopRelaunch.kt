package com.eventmanager.app.platform

import java.io.File
import kotlin.system.exitProcess

/** Starts a fresh copy of the packaged app once this one has quit, then quits. */
object DesktopRelaunch {
    private val osName = System.getProperty("os.name").orEmpty().lowercase()
    private val isMac = "mac" in osName || "darwin" in osName
    private val isWindows = "win" in osName

    private fun launcher(): File? =
        System.getProperty("jpackage.app-path")?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.isFile }

    /**
     * False when there is no packaged launcher (a development run): the caller then just quits
     * and the app has to be opened again by hand.
     */
    fun relaunchAfterExit(): Boolean {
        val exe = launcher() ?: return false
        val pid = ProcessHandle.current().pid()
        val started = runCatching {
            when {
                isMac -> {
                    val bundle = exe.parentFile?.parentFile?.parentFile
                        ?.takeIf { it.name.endsWith(".app", ignoreCase = true) } ?: return false
                    ProcessBuilder(
                        "/bin/sh", "-c",
                        "while kill -0 $pid 2>/dev/null; do sleep 0.3; done; open -n \"${bundle.absolutePath}\"",
                    ).redirectInput(ProcessBuilder.Redirect.from(File("/dev/null"))).start()
                }
                isWindows -> ProcessBuilder(
                    "cmd.exe", "/c", "start", "\"\"", "/b", "powershell.exe", "-NoProfile", "-WindowStyle", "Hidden",
                    "-Command", "Wait-Process -Id $pid -ErrorAction SilentlyContinue; Start-Process -FilePath '${exe.absolutePath.replace("'", "''")}'",
                ).start()
                else -> ProcessBuilder(
                    "/bin/sh", "-c",
                    "while kill -0 $pid 2>/dev/null; do sleep 0.3; done; \"${exe.absolutePath}\" >/dev/null 2>&1 &",
                ).redirectInput(ProcessBuilder.Redirect.from(File("/dev/null"))).start()
            }
            true
        }.getOrDefault(false)
        if (started) quit()
        return started
    }

    /** Quits the normal way (PhotoBooth photos are wiped), with a forced exit as a fallback. */
    fun quit() {
        Thread {
            Thread.sleep(400)
            javax.swing.SwingUtilities.invokeLater {
                val quit = com.eventmanager.app.ui.desktop.DesktopNavigationHooks.onQuit
                if (quit != null) quit() else exitProcess(0)
            }
            Thread.sleep(8_000)
            exitProcess(0)
        }.apply { isDaemon = true; name = "noctulist-relaunch-quit" }.start()
    }
}
