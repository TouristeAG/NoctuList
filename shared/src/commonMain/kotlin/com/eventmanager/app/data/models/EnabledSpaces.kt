package com.eventmanager.app.data.models

import com.eventmanager.app.data.remote.BackendType
import com.eventmanager.app.data.sync.SettingsManager

/** The spaces an org admin can turn on or off for every device of the organisation. */
enum class AppSpace { TICKETING, POS, CLOAKROOM }

/**
 * Which spaces this device shows. A space that is off has no welcome card, no button in the
 * other spaces and no settings of its own. Data (credits, cards, products) is never touched.
 */
data class EnabledSpaces(
    val ticketing: Boolean,
    val pos: Boolean,
    val cloakroom: Boolean,
) {
    /** At least one space is on. */
    val any: Boolean get() = ticketing || pos || cloakroom

    val count: Int get() = listOf(ticketing, pos, cloakroom).count { it }

    companion object {
        val DEFAULT = EnabledSpaces(ticketing = true, pos = true, cloakroom = false)

        /** The Vestiaire also needs the Firebase backend; Billetterie and POS work on both. */
        fun resolve(
            backend: BackendType,
            ticketingEnabled: Boolean,
            posEnabled: Boolean,
            cloakroomEnabled: Boolean,
        ): EnabledSpaces = EnabledSpaces(
            ticketing = ticketingEnabled,
            pos = posEnabled,
            cloakroom = backend == BackendType.FIREBASE && cloakroomEnabled,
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
                )
            }
    }
}
