package com.eventmanager.app.photobooth

import com.eventmanager.app.photobooth.admin.PhotoBoothServiceCheck
import com.eventmanager.app.portal.PortalServerStatus

/** What the published server offers the booth, read from its status document. */
data class PhotoBoothServerState(val mailAvailable: Boolean, val autoDeleteAvailable: Boolean) {
    companion object {
        /**
         * No status: the server never ran, nothing is offered. A server older than the PhotoBooth's hourly task says
         * nothing about e-mail and could already send it; only that task can delete old photos, and only a task that
         * ran within the last three hours counts (the service panel calls an older run late).
         */
        fun from(status: PortalServerStatus?, nowMillis: Long = System.currentTimeMillis()): PhotoBoothServerState {
            val runAt = status?.photoBoothRunAt
            return PhotoBoothServerState(
                mailAvailable = status != null && status.mail != false,
                autoDeleteAvailable = runAt != null && nowMillis - runAt <= PhotoBoothServiceCheck.SERVER_LATE_AFTER_MS,
            )
        }
    }
}
