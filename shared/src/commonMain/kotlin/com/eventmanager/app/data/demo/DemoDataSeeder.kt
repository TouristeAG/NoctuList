package com.eventmanager.app.data.demo

import com.eventmanager.app.data.database.EventManagerDatabase
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import kotlinx.coroutines.flow.first
import kotlin.random.Random

/**
 * Fills the demo profile's own database with a made-up association. Every name, venue and
 * e-mail here is invented (example.org addresses). Only ever called on the demo database.
 */
object DemoDataSeeder {
    const val VENUE_CAVE = "La Cave"
    const val VENUE_GRENIER = "Le Grenier"
    private const val DAY = 24L * 60 * 60 * 1000

    private val people = listOf(
        Triple("Noémie", "Castella", Gender.FEMALE),
        Triple("Julien", "Morand", Gender.MALE),
        Triple("Inès", "Barras", Gender.FEMALE),
        Triple("Théo", "Rochat", Gender.MALE),
        Triple("Lina", "Perret", Gender.FEMALE),
        Triple("Sacha", "Dubois", Gender.NON_BINARY),
        Triple("Maël", "Fournier", Gender.MALE),
        Triple("Chloé", "Vuilleumier", Gender.FEMALE),
        Triple("Yanis", "Girard", Gender.MALE),
        Triple("Élise", "Monnier", Gender.FEMALE),
        Triple("Nathan", "Berset", Gender.MALE),
        Triple("Zoé", "Clerc", Gender.FEMALE),
        Triple("Arthur", "Python", Gender.MALE),
        Triple("Léa", "Jaquet", Gender.FEMALE),
    )

    private val guestNames = listOf(
        "Camille Roux", "Hugo Bonvin", "Manon Pittet", "Louis Favre", "Sarah Aebischer",
        "Gabriel Rey", "Jade Cuennet", "Adam Sallin", "Alice Grandjean", "Noah Overney",
        "Emma Bersier", "Liam Duc", "Margaux Savoy", "Tom Schaller", "Anaïs Brodard",
        "Victor Esseiva",
    )

    suspend fun seed(db: EventManagerDatabase, now: Long = System.currentTimeMillis()) {
        if (db.volunteerDao().getAllVolunteers().first().isNotEmpty()) return
        val random = Random(42)

        db.venueDao().insertVenuesAll(
            listOf(
                VenueEntity(
                    name = VENUE_CAVE,
                    description = "Club, 300 places",
                    peopleCounterCount = 184,
                    peopleCounterLastModified = now,
                    announcementTitle = "Briefing à 21h30",
                    announcementMessage = "Au bar, avant l'ouverture. Ce soir le concert est complet.",
                    announcementSentAt = now - 3_600_000L,
                ),
                VenueEntity(name = VENUE_GRENIER, description = "Salle de concert, 150 places", peopleCounterCount = 62, peopleCounterLastModified = now),
            ),
        )

        db.jobTypeConfigDao().insertJobTypeConfigsAll(
            listOf(
                JobTypeConfig(name = "Bar", accountCreditChf = 10.0),
                JobTypeConfig(name = "Accueil", accountCreditChf = 10.0),
                JobTypeConfig(name = "Vestiaire", accountCreditChf = 5.0),
                JobTypeConfig(name = "Montage", accountCreditChf = 10.0),
                JobTypeConfig(name = "Réunion", requiresShiftTime = false, novaJobType = NovaJobType.MEETING),
                JobTypeConfig(name = "Comité", isShiftJob = false, isOrionJob = true, requiresShiftTime = false),
            ),
        )

        val volunteers = people.mapIndexed { i, (first, last, gender) ->
            Volunteer(
                name = first,
                lastNameAbbreviation = last,
                email = "${first.lowercase().replace('é', 'e').replace('è', 'e').replace('ë', 'e')}.${last.lowercase()}@example.org",
                phoneNumber = "+41 79 000 ${10 + i} ${20 + i}",
                dateOfBirth = "${1990 + i % 10}-0${1 + i % 9}-1${i % 9}",
                gender = gender,
                currentRank = when {
                    i < 2 -> VolunteerRank.ORION
                    i < 6 -> VolunteerRank.GALAXIE
                    else -> VolunteerRank.NOVA
                },
                isAdmin = i == 0,
                lastModified = now,
            )
        }
        db.volunteerDao().insertVolunteersAll(volunteers)

        val shiftTypes = listOf(
            JobType.BAR to "Bar",
            JobType.ENTRANCE to "Accueil",
            JobType.CLOAKROOM to "Vestiaire",
            JobType.SETUP to "Montage",
        )
        val jobs = mutableListOf<Job>()
        volunteers.forEachIndexed { i, v ->
            val count = 2 + (i % 4)
            repeat(count) { k ->
                val (type, typeName) = shiftTypes[(i + k) % shiftTypes.size]
                val daysAgo = 2 + k * 6 + random.nextInt(3)
                jobs += Job(
                    volunteerId = v.id,
                    jobType = type,
                    jobTypeName = typeName,
                    venueName = if ((i + k) % 3 == 0) VENUE_GRENIER else VENUE_CAVE,
                    date = now - daysAgo * DAY,
                    shiftTime = if (k % 2 == 0) ShiftTime.BEFORE_MIDNIGHT else ShiftTime.AFTER_MIDNIGHT,
                    lastModified = now,
                )
            }
            if (i % 3 == 0) {
                jobs += Job(
                    volunteerId = v.id,
                    jobType = JobType.BAR,
                    jobTypeName = "Bar",
                    venueName = VENUE_CAVE,
                    date = now + (3 + i % 5) * DAY,
                    shiftTime = ShiftTime.BEFORE_MIDNIGHT,
                    lastModified = now,
                )
            }
        }
        db.jobDao().insertJobsAll(jobs)

        db.guestDao().insertGuestsAll(
            guestNames.mapIndexed { i, full ->
                val parts = full.split(" ", limit = 2)
                Guest(
                    name = parts[0],
                    lastNameAbbreviation = parts.getOrElse(1) { "" },
                    invitations = 1 + i % 3,
                    venueName = if (i % 4 == 0) VENUE_GRENIER else VENUE_CAVE,
                    notes = if (i % 5 == 0) "Artiste" else "",
                    lastModified = now,
                )
            },
        )

        db.salesSheetItemDao().insertSalesSheetItemsAll(
            listOf(
                SalesSheetItem(name = "Bière pression", price = 5.0, hasDiscount = true, categories = "BAR", emoji = "🍺"),
                SalesSheetItem(name = "Verre de vin", price = 6.0, hasDiscount = true, categories = "BAR", emoji = "🍷"),
                SalesSheetItem(name = "Softs", price = 4.0, hasDiscount = true, categories = "BAR", emoji = "🥤"),
                SalesSheetItem(name = "Eau", price = 2.0, categories = "BAR", emoji = "💧"),
                SalesSheetItem(name = "Consigne verre", price = 2.0, isDeposit = true, categories = "BAR", emoji = "♻️"),
                SalesSheetItem(name = "Entrée", price = 15.0, categories = "ENTRY", emoji = "🎟️"),
                SalesSheetItem(name = "Vestiaire", price = 2.0, categories = "VESTIAIRE", emoji = "🧥"),
                SalesSheetItem(name = "T-shirt", price = 25.0, categories = "MERCH", emoji = "👕"),
            ),
        )
    }
}
