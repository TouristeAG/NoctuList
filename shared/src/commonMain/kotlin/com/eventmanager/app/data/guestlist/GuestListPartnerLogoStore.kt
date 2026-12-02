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

    private var diskWriter: ((ByteArray?) -> Unit)? = null
    private var diskReader: (() -> ByteArray?)? = null

    fun installDiskWriter(writer: (ByteArray?) -> Unit) {
        diskWriter = writer
    }

    fun installDiskReader(reader: () -> ByteArray?) {
        diskReader = reader
    }

    /** The stored PNG, or null before the reader is installed or when none is stored. */
    fun read(): ByteArray? = diskReader?.let { runCatching { it() }.getOrNull() }?.takeIf { it.isNotEmpty() }

    /** No-op before the writer is installed. */
    fun save(png: ByteArray) {
        val writer = diskWriter ?: return
        runCatching { writer(png) }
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
