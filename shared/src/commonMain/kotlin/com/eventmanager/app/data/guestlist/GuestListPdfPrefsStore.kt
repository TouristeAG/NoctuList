package com.eventmanager.app.data.guestlist

import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.PlatformFileManager

/**
 * The guest list PDF creator settings JSON: a file in the app data folder of this device, never
 * synced. Desktop Preferences rejects values over ~8 KiB, and twenty themes plus a few dozen added
 * people pass that, so the JSON cannot stay in Preferences.
 *
 * Same mechanism as [GuestListPartnerLogoStore]: the app root installs a platform reader and writer.
 */
object GuestListPdfPrefsStore {

    private var diskWriter: ((String?) -> Boolean)? = null
    private var diskReader: (() -> String?)? = null

    /** [writer] returns false when the file could not be written. */
    fun installDiskWriter(writer: (String?) -> Boolean) {
        diskWriter = writer
    }

    fun installDiskReader(reader: () -> String?) {
        diskReader = reader
    }

    /** The stored JSON, or null before the reader is installed or when no file is stored. */
    fun read(): String? = diskReader?.let { runCatching { it() }.getOrNull() }?.takeIf { it.isNotEmpty() }

    /** True once the JSON is on disk; false when writing failed or before the writer is installed. */
    fun save(json: String): Boolean {
        val writer = diskWriter ?: return false
        return runCatching { writer(json) }.getOrDefault(false)
    }

    /** The installed reader and writer, so tests can put them back. */
    internal class Hooks(val writer: ((String?) -> Boolean)?, val reader: (() -> String?)?)

    internal fun hooks(): Hooks = Hooks(diskWriter, diskReader)

    internal fun restoreHooks(hooks: Hooks) {
        diskWriter = hooks.writer
        diskReader = hooks.reader
    }
}

/** Wires the creator settings to local storage. Called with the institution logo bridge by each app root. */
fun installGuestListPdfPrefsBridge(platformContext: PlatformContext) {
    GuestListPdfPrefsStore.installDiskWriter { json ->
        PlatformFileManager(platformContext).saveGuestListPdfPrefsJson(json)
    }
    GuestListPdfPrefsStore.installDiskReader {
        PlatformFileManager(platformContext).readGuestListPdfPrefsJson()
    }
}
