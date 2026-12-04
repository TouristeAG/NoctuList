package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CloakroomScanResolverTest {
    private val org = "org1"
    private val venue = "Room 58"

    private fun card(
        number: Int,
        uid: String = "",
        lostAt: Long = 0L,
        former: List<CloakroomFormerCard> = emptyList(),
        venueName: String = venue,
        orgId: String = org,
    ) = CloakroomCard(
        firebaseOrgId = orgId,
        venueName = venueName,
        number = number,
        activeUid = uid,
        lostAt = lostAt,
        formerCardsJson = CloakroomCardCodec.encodeFormer(former),
    )

    private fun resolve(cards: List<CloakroomCard>, scan: String) =
        CloakroomScanResolver.resolve(cards, org, venue, scan)

    @Test
    fun activeCardIsValid() {
        val c = card(5, "04AABBCC")
        assertEquals(CloakroomVerdict.Valid(c), resolve(listOf(c), "04:aa:bb:cc"))
    }

    @Test
    fun lostCardIsLostNotValid() {
        val c = card(5, "04AABBCC", lostAt = 10L)
        assertEquals(CloakroomVerdict.Lost(c), resolve(listOf(c), "04AABBCC"))
    }

    @Test
    fun formerCardIsDeactivated() {
        val f = CloakroomFormerCard("04AABBCC", 5L, CloakroomFormerReason.REPLACED.name)
        val c = card(5, "04112233", former = listOf(f))
        assertEquals(CloakroomVerdict.Deactivated(c, f), resolve(listOf(c), "04AABBCC"))
    }

    @Test
    fun cardOfOtherVenue() {
        val c = card(5, "04AABBCC", venueName = "Other")
        assertEquals(CloakroomVerdict.OtherVenue(c), resolve(listOf(c), "04AABBCC"))
    }

    @Test
    fun unknownCard() {
        assertEquals(CloakroomVerdict.Unknown, resolve(listOf(card(5, "04AABBCC")), "04FFFFFF"))
    }

    @Test
    fun otherOrgIsUnknown() {
        val c = card(5, "04AABBCC", orgId = "org2")
        assertEquals(CloakroomVerdict.Unknown, resolve(listOf(c), "04AABBCC"))
    }

    @Test
    fun fullScanMatchesTruncatedStoredUid() {
        val c = card(5, "04AABBCC")
        assertEquals(CloakroomVerdict.Valid(c), resolve(listOf(c), "04AABBCC112233"))
    }

    @Test
    fun fullScanPrefersExactOverPrefix() {
        val f = CloakroomFormerCard("04AABBCC", 5L, CloakroomFormerReason.REPLACED.name)
        val c12 = card(12, "04999999", former = listOf(f))
        val c40 = card(40, "04AABBCC112233")
        assertEquals(CloakroomVerdict.Valid(c40), resolve(listOf(c12, c40), "04AABBCC112233"))
    }

    @Test
    fun shortScanFittingTwoCardsIsAmbiguous() {
        val f = CloakroomFormerCard("04AABBCC998877", 5L, CloakroomFormerReason.REPLACED.name)
        val c12 = card(12, "04999999", former = listOf(f))
        val c40 = card(40, "04AABBCC112233")
        assertIs<CloakroomVerdict.Ambiguous>(resolve(listOf(c12, c40), "04AABBCC"))
    }

    @Test
    fun shortScanFittingOneCardResolves() {
        val c40 = card(40, "04AABBCC112233")
        assertEquals(CloakroomVerdict.Valid(c40), resolve(listOf(c40), "04AABBCC"))
    }

    @Test
    fun blankScanIsUnknown() {
        assertEquals(CloakroomVerdict.Unknown, resolve(listOf(card(5, "04AABBCC"), card(6)), "  "))
    }
}
