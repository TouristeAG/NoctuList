package com.eventmanager.app.data.guestlist

import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GuestListPdfBuilderTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val offset = 0
    private val day = LocalDate.of(2026, 12, 11)

    private val shiftConfig = JobTypeConfig(name = "Bar", isShiftJob = true)
    private val orionConfig = JobTypeConfig(name = "Comite", isShiftJob = false, isOrionJob = true)
    private val configs = listOf(shiftConfig, orionConfig)

    private fun noonOf(d: LocalDate): Long = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun eveningOf(d: LocalDate): Long = d.atTime(22, 0).atZone(zone).toInstant().toEpochMilli()

    private fun volunteer(id: String, name: String = id, abbr: String = "X", active: Boolean = true) =
        Volunteer(
            id = id, name = name, lastNameAbbreviation = abbr, email = "", phoneNumber = "", isActive = active,
        )

    private fun job(
        volunteerId: String,
        on: LocalDate,
        config: JobTypeConfig = shiftConfig,
        futureEntries: Int? = null,
    ) = Job(
        volunteerId = volunteerId,
        jobType = JobType.BAR,
        jobTypeName = config.name,
        venueName = "Groove",
        date = eveningOf(on),
        shiftTime = ShiftTime.BEFORE_MIDNIGHT,
        benefitFutureEntriesRemaining = futureEntries,
    )

    private fun guest(
        id: String,
        name: String = id,
        invitations: Int = 0,
        venue: String = "Groove",
        temporaryOn: LocalDate? = null,
        artist: String = "",
        temporaryVenue: String = "",
        accessIds: String = "",
        mirror: Boolean = false,
    ) = Guest(
        nanoId = id,
        name = name,
        invitations = invitations,
        venueName = venue,
        isVolunteerBenefit = mirror,
        isTemporaryGuest = temporaryOn != null,
        temporaryArtistName = artist,
        temporaryEventDate = temporaryOn?.let(::eveningOf),
        temporaryVenueName = temporaryVenue,
        temporaryAccessIds = accessIds,
    )

    private fun selection(
        start: LocalDate = day,
        end: LocalDate = day,
        venue: String? = null,
        temporary: Boolean = true,
        permanent: Boolean = true,
        volunteers: Boolean = true,
        ranks: Set<VolunteerRank> = setOf(VolunteerRank.NOVA, VolunteerRank.GALAXIE, VolunteerRank.ORION, VolunteerRank.VETERAN, VolunteerRank.SPECIAL),
        unique: Boolean = false,
        partial: Boolean = true,
        externals: List<GuestListExternalPerson> = emptyList(),
        excluded: Set<String> = emptySet(),
    ) = GuestListSelection(
        startDay = start, endDay = end, venueName = venue,
        includeTemporary = temporary, includePermanent = permanent, includeVolunteers = volunteers,
        ranks = ranks, includeUniqueEntries = unique, includePartial = partial,
        externals = externals, excludedIds = excluded,
    )

    private fun build(
        selection: GuestListSelection,
        guests: List<Guest> = emptyList(),
        volunteers: List<Volunteer> = emptyList(),
        jobs: List<Job> = emptyList(),
        accesses: List<VenueAccess> = emptyList(),
        now: Long = noonOf(day),
        applyExclusions: Boolean = true,
    ) = GuestListPdfBuilder.build(
        guests = guests, volunteers = volunteers, jobs = jobs, jobTypeConfigs = configs,
        venueAccesses = accesses, selection = selection, nowMillis = now, offsetHours = offset,
        applyExclusions = applyExclusions, zone = zone,
    )

    @Test
    fun permanentGuestIsFullPeriodWithItsInvitations() {
        val result = build(
            selection(start = day.minusDays(1), end = day.plusDays(1)),
            guests = listOf(guest("p1", "Anna", invitations = 3)),
        )
        val entry = result.single()
        assertEquals(GuestListEntryKind.PERMANENT_GUEST, entry.kind)
        assertEquals(GuestListValidity.Full, entry.validity)
        assertEquals(3, entry.plusOnes)
        assertEquals("g:p1", entry.id)
    }

    @Test
    fun temporaryGuestOutsidePeriodIsAbsent() {
        val result = build(
            selection(),
            guests = listOf(guest("t1", temporaryOn = day.plusDays(2))),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun temporaryGuestInMultiDayPeriodIsPartialOnItsDay() {
        val result = build(
            selection(start = day.minusDays(1), end = day.plusDays(1)),
            guests = listOf(guest("t1", temporaryOn = day, artist = "DJ Nox")),
        )
        val entry = result.single()
        assertEquals(GuestListValidity.Days(listOf(day)), entry.validity)
        assertEquals("DJ Nox", entry.typeLabel)
        assertEquals(GuestListEntryKind.TEMPORARY_GUEST, entry.kind)
    }

    @Test
    fun temporaryGuestOnSingleEveningIsFull() {
        val result = build(selection(), guests = listOf(guest("t1", temporaryOn = day, invitations = 2)))
        assertEquals(GuestListValidity.Full, result.single().validity)
        assertEquals(2, result.single().plusOnes)
    }

    @Test
    fun temporaryGuestRemarkListsAccessNames() {
        val accesses = listOf(
            VenueAccess("a1", "Groove", "Backstage"),
            VenueAccess("a2", "Groove", "Scène"),
            VenueAccess("a3", "Groove", "VIP"),
        )
        val result = build(
            selection(),
            guests = listOf(guest("t1", temporaryOn = day, accessIds = "a1,a2")),
            accesses = accesses,
        )
        assertEquals("Backstage, Scène", result.single().remark)
    }

    @Test
    fun volunteerBenefitMirrorGuestsAreIgnored() {
        val result = build(selection(), guests = listOf(guest("m1", mirror = true)))
        assertTrue(result.isEmpty())
    }

    @Test
    fun shiftVolunteerIsListedWhenListIsBuiltTheDayBefore() {
        val result = build(
            selection(),
            volunteers = listOf(volunteer("v1")),
            jobs = listOf(job("v1", day)),
            now = noonOf(day.minusDays(1)),
        )
        val entry = result.single()
        assertEquals(GuestListEntryKind.VOLUNTEER, entry.kind)
        assertEquals(GuestListValidity.Full, entry.validity)
        assertEquals(1, entry.plusOnes)
        assertTrue(entry.countsAsVolunteer)
    }

    @Test
    fun shiftVolunteerIsPartialOnShiftDayInThreeDayPeriod() {
        val result = build(
            selection(start = day.minusDays(1), end = day.plusDays(1)),
            volunteers = listOf(volunteer("v1")),
            jobs = listOf(job("v1", day)),
        )
        assertEquals(GuestListValidity.Days(listOf(day)), result.single().validity)
    }

    @Test
    fun orionIsFullPeriod() {
        val result = build(
            selection(start = day.minusDays(1), end = day.plusDays(1)),
            volunteers = listOf(volunteer("o1")),
            jobs = listOf(job("o1", LocalDate.of(2026, 6, 1), orionConfig)),
        )
        assertEquals(GuestListValidity.Full, result.single().validity)
        assertEquals(1, result.single().plusOnes)
    }

    @Test
    fun rankFilterDropsUncheckedRanks() {
        val volunteers = listOf(volunteer("o1"), volunteer("v1"))
        val jobs = listOf(job("o1", LocalDate.of(2026, 6, 1), orionConfig), job("v1", day))
        val novaOnly = build(selection(ranks = setOf(VolunteerRank.NOVA)), volunteers = volunteers, jobs = jobs)
        assertEquals(listOf("v:v1"), novaOnly.map { it.id })
        val orionOnly = build(selection(ranks = setOf(VolunteerRank.ORION)), volunteers = volunteers, jobs = jobs)
        assertEquals(listOf("v:o1"), orionOnly.map { it.id })
    }

    @Test
    fun etoileCountsAsNova() {
        val result = build(
            selection(ranks = setOf(VolunteerRank.ETOILE)),
            volunteers = listOf(volunteer("v1")),
            jobs = listOf(job("v1", day)),
        )
        assertEquals(listOf("v:v1"), result.map { it.id })
    }

    @Test
    fun uniqueEntriesOnlyWhenSettingIsOn() {
        val volunteers = listOf(volunteer("v1"))
        val jobs = listOf(job("v1", day.minusDays(10), futureEntries = 2))
        val off = build(selection(unique = false), volunteers = volunteers, jobs = jobs)
        assertTrue(off.isEmpty())
        val on = build(selection(unique = true), volunteers = volunteers, jobs = jobs)
        assertEquals(GuestListValidity.UniqueEntries(2), on.single().validity)
        assertEquals(0, on.single().plusOnes)
    }

    @Test
    fun volunteerWithAccessIsNotListedAsUniqueEntries() {
        val result = build(
            selection(unique = true),
            volunteers = listOf(volunteer("v1")),
            jobs = listOf(job("v1", day, futureEntries = 2)),
        )
        assertEquals(GuestListValidity.Full, result.single().validity)
    }

    @Test
    fun partialEntriesDroppedWhenIncludePartialIsFalse() {
        val result = build(
            selection(start = day.minusDays(1), end = day.plusDays(1), partial = false, unique = true),
            guests = listOf(guest("t1", temporaryOn = day), guest("p1")),
            volunteers = listOf(volunteer("v1"), volunteer("v2")),
            jobs = listOf(job("v1", day), job("v2", day.minusDays(10), futureEntries = 1)),
        )
        assertEquals(setOf("g:p1", "v:v2"), result.map { it.id }.toSet())
        assertEquals(GuestListValidity.UniqueEntries(1), result.single { it.id == "v:v2" }.validity)
    }

    @Test
    fun singleVenueKeepsBothAndVolunteersAndExternals() {
        val result = build(
            selection(
                venue = "Groove",
                externals = listOf(GuestListExternalPerson(id = "e1", name = "Ext")),
            ),
            guests = listOf(
                guest("pg", venue = "Groove"),
                guest("pt", venue = "Le Terreau"),
                guest("pb", venue = "BOTH"),
                guest("tg", temporaryOn = day, temporaryVenue = "Groove"),
                guest("tt", temporaryOn = day, temporaryVenue = "Le Terreau"),
                guest("ta", temporaryOn = day, temporaryVenue = ""),
            ),
            volunteers = listOf(volunteer("v1")),
            jobs = listOf(job("v1", day)),
        )
        assertEquals(
            setOf("g:pg", "g:pb", "g:tg", "g:ta", "v:v1", "x:e1"),
            result.map { it.id }.toSet(),
        )
    }

    @Test
    fun inactiveVolunteerIsAbsent() {
        val result = build(
            selection(),
            volunteers = listOf(volunteer("v1", active = false)),
            jobs = listOf(job("v1", day)),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun externalsRespectIncludedFlagAndCustomType() {
        val result = build(
            selection(
                externals = listOf(
                    GuestListExternalPerson("e1", "Zed", plusOnes = 2, type = GuestListExternalType.CUSTOM, customType = "Presse", remark = "Photo"),
                    GuestListExternalPerson("e2", "Yan", included = false),
                    GuestListExternalPerson("e3", "Xav", type = GuestListExternalType.VOLUNTEER, customType = "ignore"),
                ),
            ),
        )
        assertEquals(listOf("x:e3", "x:e1"), result.map { it.id })
        val custom = result.single { it.id == "x:e1" }
        assertEquals("Presse", custom.typeLabel)
        assertEquals("Photo", custom.remark)
        assertEquals(2, custom.plusOnes)
        assertEquals(GuestListEntryKind.EXTERNAL, custom.kind)
        assertEquals(GuestListValidity.Full, custom.validity)
        val volunteerType = result.single { it.id == "x:e3" }
        assertEquals("", volunteerType.typeLabel)
        assertTrue(volunteerType.countsAsVolunteer)
    }

    @Test
    fun exclusionsAppliedLastAndSkippedWhenFlagIsFalse() {
        val guests = listOf(guest("p1"), guest("p2"))
        val sel = selection(excluded = setOf("g:p1"))
        assertEquals(listOf("g:p2"), build(sel, guests = guests).map { it.id })
        assertEquals(2, build(sel, guests = guests, applyExclusions = false).size)
    }

    @Test
    fun invertedDatesAreSwapped() {
        val result = build(
            selection(start = day.plusDays(1), end = day.minusDays(1)),
            guests = listOf(guest("t1", temporaryOn = day)),
        )
        assertEquals(GuestListValidity.Days(listOf(day)), result.single().validity)
    }

    @Test
    fun sortIgnoresAccentsAndCase() {
        val result = build(
            selection(),
            guests = listOf(
                guest("g1", "Farid"), guest("g2", "élise"), guest("g3", "Dana"), guest("g4", "alice"),
            ),
        )
        assertEquals(listOf("alice", "Dana", "élise", "Farid"), result.map { it.name })
    }

    @Test
    fun totalsCountExternalVolunteersAsVolunteers() {
        val result = build(
            selection(
                externals = listOf(
                    GuestListExternalPerson("e1", "A", plusOnes = 1, type = GuestListExternalType.VOLUNTEER),
                    GuestListExternalPerson("e2", "B", plusOnes = 2),
                ),
            ),
            guests = listOf(guest("p1", invitations = 1)),
            volunteers = listOf(volunteer("v1")),
            jobs = listOf(job("v1", day)),
        )
        assertEquals(GuestListTotals(people = 4, plusOnes = 5, volunteers = 2, guests = 2), GuestListPdfBuilder.totals(result))
    }

    @Test
    fun yearLongPeriodWithFiveHundredVolunteersFinishes() {
        val volunteers = (1..500).map { volunteer("v$it") }
        val jobs = volunteers.mapIndexed { i, v -> job(v.id, day.plusDays((i % 300).toLong())) }
        val start = System.nanoTime()
        val result = build(selection(start = day, end = day.plusDays(364), unique = true), volunteers = volunteers, jobs = jobs)
        val seconds = (System.nanoTime() - start) / 1_000_000_000.0
        assertEquals(500, result.size)
        assertTrue(seconds < 20, "took $seconds s")
    }
}
