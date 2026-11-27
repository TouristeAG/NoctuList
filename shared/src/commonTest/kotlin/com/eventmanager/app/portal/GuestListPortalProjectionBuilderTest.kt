package com.eventmanager.app.portal

import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.GuestForm
import com.eventmanager.app.data.models.GuestFormPerson
import com.eventmanager.app.data.models.GuestFormStatus
import com.eventmanager.app.data.models.GuestFormSubmission
import com.eventmanager.app.data.models.GuestFormSubmissionCodec
import com.eventmanager.app.data.models.VenueAccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuestListPortalProjectionBuilderTest {
    private val day = 86_400_000L
    private val now = 1_800_000_000_000L
    private val offset = 8
    private val today = GuestListDays.todayKey(now, offset)
    private val accesses = listOf(
        VenueAccess(id = "bs", venueName = "Groove", name = "Backstage"),
        VenueAccess(id = "vip", venueName = "Terreau", name = "VIP"),
    )

    private fun k(n: Int) = GuestListDays.plusDays(today, n)
    private fun at(n: Int) = GuestListDays.start(k(n))!! + 20 * 3_600_000L

    private fun grant(id: String, from: Int, until: Int = from, venue: String = "", unlimited: Boolean = false) =
        GuestListGrant(id = id, eventDateMillis = at(from), venueName = venue, untilDateMillis = if (until == from) 0L else at(until), unlimited = unlimited)

    private fun coverage(vararg grants: GuestListGrant, at: Long = now) = GuestListCoverage.of(grants.toList(), at, offset)

    private fun temp(nano: String, name: String, n: Int = 0, venue: String = "Groove", list: String = "Band", used: Long = 0L, access: String = "") = Guest(
        nanoId = nano, name = name, lastNameAbbreviation = "X", invitations = 0, venueName = "Main",
        isTemporaryGuest = true, temporaryEventDate = at(n), temporaryVenueName = venue, temporaryArtistName = list,
        temporaryContactPhone = "+41 79 1", temporaryEntryValidatedAt = used, temporaryAccessIds = access,
    )

    private fun pendingForm(id: String = "F1", n: Int = 0) = GuestForm(
        formId = id, eventName = "Band", eventDateMillis = at(n),
        status = GuestFormStatus.PENDING_REVIEW.name,
        submissionJson = GuestFormSubmissionCodec.encode(GuestFormSubmission(people = listOf(GuestFormPerson("Ann", emptySet())))),
    )

    private fun days(c: GuestListCoverage, guests: List<Guest>, forms: List<GuestForm> = emptyList(), reviews: Boolean = false) =
        GuestListPortalProjectionBuilder.buildDays("U1", c, guests, accesses, now, offset, reviewForms = forms, reviewsEnabled = reviews)

    private fun summary(c: GuestListCoverage, withContent: List<String> = emptyList(), at: Long = now) =
        GuestListPortalProjectionBuilder.buildSummary(c, withContent, accesses, "Asso", at, offset)

    private fun json(p: PortalProjection) = Json.parseToJsonElement(p.payload).jsonObject

    private fun names(o: JsonObject) = o.getValue("guests").jsonArray.map { it.jsonObject.getValue("firstName").jsonPrimitive.content }

    private fun strings(o: JsonObject, field: String) = o.getValue(field).jsonArray.map { it.jsonPrimitive.content }

    @Test
    fun summaryRangesMergeConsecutiveDays() {
        val p = summary(coverage(grant("G1", 1, 3, venue = "Groove"), grant("G2", 4, 6, venue = "Groove")))!!
        assertEquals(3, p.schema)
        val ranges = json(p).getValue("ranges").jsonArray.map { it.jsonObject }
        assertEquals(1, ranges.size)
        assertEquals(k(1), ranges[0].getValue("fromKey").jsonPrimitive.content)
        assertEquals(k(6), ranges[0].getValue("untilKey").jsonPrimitive.content)
        assertEquals(listOf("Groove"), strings(ranges[0], "venueNames"))
        assertEquals("G1", ranges[0].getValue("grantId").jsonPrimitive.content)
        assertEquals(listOf("bs"), json(p).getValue("accesses").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content })
    }

    @Test
    fun summaryRangesSplitOnGapOrVenue() {
        val p = summary(coverage(grant("G1", 1, 2), grant("G2", 4, venue = "Groove"), grant("G3", 5)))!!
        val ranges = json(p).getValue("ranges").jsonArray.map { it.jsonObject }
        assertEquals(listOf(k(1) to k(2), k(4) to k(4), k(5) to k(5)), ranges.map { it.getValue("fromKey").jsonPrimitive.content to it.getValue("untilKey").jsonPrimitive.content })
        assertEquals(listOf("bs", "vip"), json(p).getValue("accesses").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content })
    }

    @Test
    fun summaryNullWhenNothingCovered() {
        assertNull(summary(coverage()))
        assertNull(summary(coverage(grant("G1", -3))))
    }

    @Test
    fun summaryPayloadFields() {
        val p = summary(coverage(grant("G1", 1)), withContent = listOf(k(1)))!!
        val o = json(p)
        assertEquals("Asso", o.getValue("association").jsonPrimitive.content)
        assertEquals(today, o.getValue("todayKey").jsonPrimitive.content)
        assertEquals("null", o.getValue("unlimited").toString())
        assertEquals(listOf(k(1)), strings(o, "daysWithContent"))
    }

    @Test
    fun envelopeFields() {
        val finite = summary(coverage(grant("G1", 2, 4)))!!
        assertEquals(k(2), finite.extraFields["coverFromKey"])
        assertEquals(k(4), finite.extraFields["coverUntilKey"])
        assertEquals(false, finite.extraFields["coverUnlimited"])
        assertEquals(TemporaryGuestPortalProjectionBuilder.visibleUntil(GuestListDays.start(k(4))!!, offset), finite.extraFields["expiresAtMillis"])

        val unlimited = summary(coverage(grant("U1", 0, unlimited = true, venue = "Terreau"), grant("G1", 3)))!!
        assertEquals(today, unlimited.extraFields["coverFromKey"])
        assertEquals("", unlimited.extraFields["coverUntilKey"])
        assertEquals(true, unlimited.extraFields["coverUnlimited"])
        assertEquals(now + 400 * day, unlimited.extraFields["expiresAtMillis"])
        val u = json(unlimited).getValue("unlimited").jsonObject
        assertEquals(listOf("Terreau"), strings(u, "venueNames"))
        assertEquals("U1", u.getValue("grantId").jsonPrimitive.content)
    }

    @Test
    fun unlimitedSummaryHashChangesWithToday() {
        val grants = arrayOf(grant("U1", 0, unlimited = true))
        val a = summary(coverage(*grants), at = now)!!
        val b = summary(coverage(*grants, at = now + day), at = now + day)!!
        assertNotEquals(a.contentHash, b.contentHash)
    }

    @Test
    fun venueNamesSortedForStableHash() {
        val a = summary(coverage(grant("G1", 1, venue = "terreau"), grant("G2", 1, venue = "Groove")))!!
        val r = json(a).getValue("ranges").jsonArray.single().jsonObject
        assertEquals(listOf("Groove", "terreau"), strings(r, "venueNames"))
    }

    @Test
    fun emptyDayHasNoPage() {
        val pages = days(coverage(grant("G1", 0, 3)), listOf(temp("A1", "Ann", n = 2)))
        assertEquals(setOf(k(2)), pages.keys)
    }

    @Test
    fun longGrantWithoutGuestsHasNoDayPages() {
        val c = coverage(grant("G1", 0, 3659))
        assertEquals(3660, c.days.size)
        assertTrue(days(c, emptyList()).isEmpty())
        assertEquals(setOf(k(5)), days(c, emptyList(), listOf(pendingForm(n = 5)), reviews = true).keys)
        assertTrue(days(c, listOf(temp("B1", "Bob", n = -2))).isEmpty())
    }

    @Test
    fun dayPageHasNoNanoIdNorQr() {
        val a = temp("SECRETNANO000001", "Ann", used = 5L, access = "bs")
        val p = days(coverage(grant("G1", 0)), listOf(a)).getValue(k(0))
        assertFalse(p.payload.contains("SECRETNANO000001"))
        assertFalse(p.payload.contains("nanoId"))
        assertFalse(p.payload.contains("\"qr\""))
        val guest = json(p).getValue("guests").jsonArray.single().jsonObject
        assertEquals(TemporaryGuestPortalQrDocument.guestKey(a), guest.getValue("guestKey").jsonPrimitive.content)
        assertTrue(guest.getValue("entryUsed").jsonPrimitive.boolean)
        assertEquals("Backstage", guest.getValue("accessNames").jsonArray.single().jsonPrimitive.content)
        assertEquals("bs", guest.getValue("accessIds").jsonArray.single().jsonPrimitive.content)
    }

    @Test
    fun dayPageFields() {
        val p = days(coverage(grant("G1", 1, venue = "Groove")), listOf(temp("A1", "Ann", n = 1))).getValue(k(1))
        val o = json(p)
        val visibleUntil = TemporaryGuestPortalProjectionBuilder.visibleUntil(GuestListDays.start(k(1))!!, offset)
        assertEquals(3, p.schema)
        assertEquals(k(1), o.getValue("dayKey").jsonPrimitive.content)
        assertEquals(GuestListDays.start(k(1))!!, o.getValue("date").jsonPrimitive.long)
        assertEquals(listOf("Groove"), strings(o, "venueNames"))
        assertEquals("G1", o.getValue("grantId").jsonPrimitive.content)
        assertEquals(visibleUntil, o.getValue("visibleUntil").jsonPrimitive.long)
        assertEquals(listOf("Band"), o.getValue("lists").jsonArray.map { it.jsonObject.getValue("name").jsonPrimitive.content })
        assertFalse(o.containsKey("reviews"))
        assertEquals("U1", p.extraFields["uid"])
        assertEquals(visibleUntil, p.extraFields["expiresAtMillis"])
        assertEquals("U1_${k(1)}", GuestListPortalProjectionBuilder.dayDocId("U1", k(1)))
    }

    @Test
    fun dayPageOnlyCoveredVenue() {
        val p = days(coverage(grant("G1", 0, venue = "Terreau")), listOf(temp("A1", "Ann"), temp("B1", "Bob", venue = "Terreau"))).getValue(k(0))
        assertEquals(listOf("Bob"), names(json(p)))
        assertTrue(days(coverage(grant("G1", 0, venue = "Terreau")), listOf(temp("A1", "Ann"))).isEmpty())
    }

    @Test
    fun unlimitedPublishesFutureDaysWithGuestsOnly() {
        val guests = listOf(temp("A1", "Ann", n = 10), temp("B1", "Bob", n = -2), temp("C1", "Cy", n = 40))
        val pages = days(coverage(grant("U1", -30, unlimited = true)), guests)
        assertEquals(setOf(k(10), k(40)), pages.keys)
        assertEquals(listOf("Ann"), names(json(pages.getValue(k(10)))))
        assertEquals("U1", json(pages.getValue(k(40))).getValue("grantId").jsonPrimitive.content)
    }

    @Test
    fun reviewsMakeADayPageWhenOn() {
        val c = coverage(grant("U1", 0, unlimited = true))
        assertTrue(days(c, emptyList(), listOf(pendingForm(n = 5))).isEmpty())
        val pages = days(c, emptyList(), listOf(pendingForm(n = 5), pendingForm("F2", n = -3)), reviews = true)
        assertEquals(setOf(k(5)), pages.keys)
        val reviews = json(pages.getValue(k(5))).getValue("reviews").jsonArray
        assertEquals(GuestListReviews.reviewKey(pendingForm(n = 5)), reviews.single().jsonObject.getValue("reviewKey").jsonPrimitive.content)
        val withGuest = days(coverage(grant("G1", 1)), listOf(temp("A1", "Ann", n = 1)), reviews = true).getValue(k(1))
        assertEquals(0, json(withGuest).getValue("reviews").jsonArray.size)
    }

    @Test
    fun aListWithoutVenueShowsNoVenue() {
        val noVenue = temp("A1", "Ann", venue = "").copy(venueName = "BOTH")
        val o = json(days(coverage(grant("G1", 0)), listOf(noVenue)).getValue(k(0)))
        assertEquals("", o.getValue("lists").jsonArray.single().jsonObject.getValue("venueName").jsonPrimitive.content)
        assertEquals("", o.getValue("guests").jsonArray.single().jsonObject.getValue("venueName").jsonPrimitive.content)
    }
}
