package com.eventmanager.app.photobooth

import com.eventmanager.app.portal.PortalServerStatus

/** What the published server offers the booth, read from its status document. */
data class PhotoBoothServerState(val mailAvailable: Boolean, val autoDeleteAvailable: Boolean) {
    companion object {
        /**
         * No status: the server never ran, nothing is offered. A server older than the PhotoBooth's hourly task says
         * nothing about e-mail and could already send it; only that task can delete old photos.
         */
        fun from(status: PortalServerStatus?): PhotoBoothServerState = PhotoBoothServerState(
            mailAvailable = status != null && status.mail != false,
            autoDeleteAvailable = status?.photoBoothRunAt != null,
        )
    }
}
