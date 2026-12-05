package com.eventmanager.app.data.models

import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.sync.SettingsManager

/** The spaces an org admin can turn on or off for every device of the organisation. */
enum class AppSpace { TICKETING, POS, CLOAKROOM, PHOTOBOOTH }

/**
 * Which spaces this device shows. A space that is off has no welcome card, no button in the
 * other spaces and no settings of its own. Data (credits, cards, products) is never touched.
 */
data class EnabledSpaces(
    val ticketing: Boolean,
    val pos: Boolean,
    val cloakroom: Boolean,
    val photobooth: Boolean = false,
) {
    /** At least one space is on. */
    val any: Boolean get() = ticketing || pos || cloakroom || photobooth

    val count: Int get() = listOf(ticketing, pos, cloakroom, photobooth).count { it }

    companion object {
        val DEFAULT = EnabledSpaces(ticketing = true, pos = true, cloakroom = false)

        /** The Vestiaire and the PhotoBooth also need the Firebase backend; Billetterie and POS work on both. */
        fun resolve(
            backend: BackendType,
            ticketingEnabled: Boolean,
            posEnabled: Boolean,
            cloakroomEnabled: Boolean,
            photoBoothEnabled: Boolean = false,
        ): EnabledSpaces = EnabledSpaces(
            ticketing = ticketingEnabled,
            pos = posEnabled,
            cloakroom = backend == BackendType.FIREBASE && cloakroomEnabled,
            photobooth = backend == BackendType.FIREBASE && photoBoothEnabled,
        )

        fun from(backend: BackendType, settings: SettingsManager?): EnabledSpaces =
            if (settings == null) {
                DEFAULT
            } else {
                resolve(
                    backend = backend,
                    ticketingEnabled = settings.isTicketingSpaceEnabled(),
                    posEnabled = settings.isPosSpaceEnabled(),
                    cloakroomEnabled = settings.isCloakroomSpaceEnabled(),
                    photoBoothEnabled = settings.isPhotoBoothSpaceEnabled(),
                )
            }
    }
}
