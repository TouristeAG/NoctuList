package com.eventmanager.app.ui.components.settings.certificate

/**
 * Decodes a PNG or JPEG, shrinks it to fit [maxWidth] x [maxHeight] pixels when larger (ratio kept),
 * and returns it as PNG (transparency kept). Null when unreadable.
 */
internal expect fun resizeSignatureToPng(bytes: ByteArray, maxWidth: Int, maxHeight: Int = Int.MAX_VALUE): ByteArray?
