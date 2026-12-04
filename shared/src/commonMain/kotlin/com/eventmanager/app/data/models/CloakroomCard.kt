package com.eventmanager.app.data.models

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One numbered cloakroom position of a venue and the card currently bound to it.
 *
 * [activeUid] is in the `NfcUid.normalize` form and empty while the number has no card.
 */
@Entity(
    tableName = "cloakroom_cards",
    indices = [Index(value = ["firebaseOrgId", "venueName", "number"], unique = true)],
)
data class CloakroomCard(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val firebaseOrgId: String = "",
    val venueName: String,
    val number: Int,
    val activeUid: String = "",
    val formerCardsJson: String = "[]",
    /** 0 means the number is not lost. */
    val lostAt: Long = 0L,
    val lostComment: String = "",
    val createdAt: Long = 0L,
    val cardLastModified: Long = 0L,
    val lossLastModified: Long = 0L,
)
