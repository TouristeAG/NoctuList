package com.eventmanager.app.ui.screens.guestlist

import com.eventmanager.app.data.models.Guest

/**
 * Which page the shared body draws. [Result] is the Guest-List: who may enter, everyone together,
 * read only. [Invites] manages the permanent and temporary guests, one tab each.
 */
internal enum class GuestListMode { Result, Invites }

/** The two tabs of the Invité·e·s page. */
internal enum class InvitesTab { Permanent, Temporary }

/** Who the list shows. */
internal enum class GuestFilter { All, Volunteers, Permanent, Temporary }

/**
 * The order of the list. [Type] keeps one group per kind of guest and [Venue] one per venue;
 * every other choice mixes everyone in a single list. [id] is what the settings remember.
 */
internal enum class GuestSort(val id: String) {
    Type("type"), Venue("venue"), NameAsc("name_asc"), NameDesc("name_desc"), Invitations("invitations");

    companion object {
        fun of(id: String): GuestSort = entries.firstOrNull { it.id == id } ?: Type
    }
}

/**
 * One item of the "Demandes à valider" card. The page only shows it: what happens on a click
 * is decided by the existing review flows, passed in by the platform screen.
 */
internal data class PendingItem(
    val id: String,
    val title: String,
    val subtitle: String,
    /** Opens the full review. */
    val onOpen: () -> Unit,
    /** A one-tap answer, for requests small enough to settle from the card. Null keeps only "Revoir". */
    val quick: QuickAnswer? = null,
)

internal data class QuickAnswer(
    val acceptLabel: String,
    val refuseLabel: String,
    val onAccept: () -> Unit,
    val onRefuse: () -> Unit,
)

/** An entry of the add menu, in the order it should appear. */
internal data class AddMenuEntry(val label: String, val onClick: () -> Unit)

/** What the page can ask the platform screen to do. Every action already exists in the app. */
internal class GuestListActions(
    val openGuest: (Guest) -> Unit,
    val updateGuest: (Guest) -> Unit,
    val deleteGuests: (List<Guest>) -> Unit,
    val addMenu: List<AddMenuEntry>,
    val onAdd: () -> Unit,
    val readOnly: Boolean,
    /** Opens the timeline of every temporary guest, past and future. */
    val onHistory: (() -> Unit)? = null,
    val mode: GuestListMode = GuestListMode.Result,
    /** The Temporaires tab's add: opens the add dialog on its temporary list. */
    val onAddTemporary: (() -> Unit)? = null,
    val temporaryAddMenu: List<AddMenuEntry> = emptyList(),
    /** From the Guest-List: opens the Invité·e·s page. */
    val onOpenInvites: (() -> Unit)? = null,
    /** Opens the window that lists the guest list requests to answer. */
    val onOpenRequests: (() -> Unit)? = null,
    /** From the Guest-List: opens the PDF creator. */
    val onOpenPdf: (() -> Unit)? = null,
) {
    /** Rows can be ticked for the bulk bar only on the Invité·e·s page. */
    val canSelect: Boolean get() = mode == GuestListMode.Invites && !readOnly
}
