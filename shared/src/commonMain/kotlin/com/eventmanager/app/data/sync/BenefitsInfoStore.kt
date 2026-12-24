package com.eventmanager.app.data.sync

import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.PlatformFileManager

/**
 * Keeps the volunteer benefits text (`benefits_info.json`) on disk, like [CertificateTemplateStore]:
 * desktop Preferences accept ~8 KiB per value, so Preferences only holds a marker.
 */
object BenefitsInfoStore {

    private var diskWriter: ((String?) -> Unit)? = null
    private var diskReader: (() -> String?)? = null

    fun installDiskWriter(writer: (String?) -> Unit) {
        diskWriter = writer
    }

    fun installDiskReader(reader: () -> String?) {
        diskReader = reader
    }

    /** The stored JSON, or null before the reader is installed or when nothing is saved. */
    fun readFromDisk(): String? = diskReader?.let { runCatching { it() }.getOrNull() }

    /** No-op before the writer is installed. A blank [json] removes the file. */
    fun mirrorToDisk(json: String) {
        val writer = diskWriter ?: return
        runCatching { writer(json.takeIf { it.isNotBlank() }) }
    }
}

/** Wires the benefits text to local storage. Called with the logo bridge by each app root. */
fun installBenefitsInfoBridge(platformContext: PlatformContext) {
    BenefitsInfoStore.installDiskWriter { json ->
        PlatformFileManager(platformContext).saveBenefitsInfoJson(json)
    }
    BenefitsInfoStore.installDiskReader {
        PlatformFileManager(platformContext).readBenefitsInfoJson()
    }
}
