package com.eventmanager.app.data.announcements

/** Where a send from this device stands, for the send window and the toast after it. */
sealed interface AnnouncementSendState {
    data object Idle : AnnouncementSendState
    data object Sending : AnnouncementSendState
    /** [destination]: venue names, in the order picked; [allVenues] when "Tous les lieux" was chosen. */
    data class Sent(val destination: List<String>, val allVenues: Boolean) : AnnouncementSendState
    data object Failed : AnnouncementSendState
}
