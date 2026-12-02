package com.eventmanager.app.data.guestlist

import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.PlatformFileManager

/**
 * The guest list PDF second logo (partner association): a PNG file in the app data folder of
 * this device, never synced. Chosen once, it stays until it is replaced or removed.
 *
 * Same mechanism as `InstitutionLogoStore`: the app root installs a platform reader and writer.
 */
object GuestListPartnerLogoStore {

    private var diskWriter: ((ByteArray?) -> Boolean)? = null
    private var diskReader: (() -> ByteArray?)? = null

    /** [writer] returns false when the file could not be written. */
    fun installDiskWriter(writer: (ByteArray?) -> Boolean) {
        diskWriter = writer
    }

    fun installDiskReader(reader: () -> ByteArray?) {
        diskReader = reader
    }

    /** The stored PNG, or null before the reader is installed or when none is stored. */
    fun read(): ByteArray? = diskReader?.let { runCatching { it() }.getOrNull() }?.takeIf { it.isNotEmpty() }

    /** True once the PNG is on disk; false when writing failed or before the writer is installed. */
    fun save(png: ByteArray): Boolean {
        val writer = diskWriter ?: return false
        return runCatching { writer(png) }.getOrDefault(false)
    }

    /** The installed reader and writer, so tests can put them back. */
    internal class Hooks(val writer: ((ByteArray?) -> Boolean)?, val reader: (() -> ByteArray?)?)

    internal fun hooks(): Hooks = Hooks(diskWriter, diskReader)

    internal fun restoreHooks(hooks: Hooks) {
        diskWriter = hooks.writer
        diskReader = hooks.reader
    }

    fun clear() {
        val writer = diskWriter ?: return
        runCatching { writer(null) }
    }
}

/** Wires the second logo to local storage. Called with the institution logo bridge by each app root. */
fun installGuestListPartnerLogoBridge(platformContext: PlatformContext) {
    GuestListPartnerLogoStore.installDiskWriter { bytes ->
        PlatformFileManager(platformContext).saveGuestListPartnerLogoBytes(bytes)
    }
    GuestListPartnerLogoStore.installDiskReader {
        PlatformFileManager(platformContext).readGuestListPartnerLogoBytes()
    }
}
