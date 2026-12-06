package com.eventmanager.app.photobooth

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PhotoBoothConfigTest {
    private val full = PhotoBoothConfig(
        appearance = PhotoBoothAppearance.Manual(ManualLook(FilmStock.TRI_X_400, 0.5f, 0.25f, PrintFrame.THIN_WHITE, DateStampStyle.YELLOW_DIGITAL)),
        publicChoice = true,
        publicCameras = listOf("leica_m3", "contax_t2"),
        logo = true,
        caption = "Nuit blanche",
        modes = setOf(PhotoBoothMode.SINGLE, PhotoBoothMode.GRID),
        timerSeconds = 10,
        sound = false,
        fillLight = false,
        linkHours = 72,
    )

    @Test fun roundTripOfEveryField() {
        assertEquals(full, PhotoBoothConfig.decode(full.encode()))
        assertEquals(PhotoBoothConfig.DEFAULT, PhotoBoothConfig.decode(PhotoBoothConfig.DEFAULT.encode()))
        val none = PhotoBoothConfig(appearance = PhotoBoothAppearance.None)
        assertEquals(none, PhotoBoothConfig.decode(none.encode()))
        val cam = PhotoBoothConfig(appearance = PhotoBoothAppearance.Camera("polaroid_sx70"))
        assertEquals(cam, PhotoBoothConfig.decode(cam.encode()))
        PhotoBoothConfig.LINK_HOUR_CHOICES.forEach {
            assertEquals(it, PhotoBoothConfig.decode(PhotoBoothConfig(linkHours = it).encode()).linkHours)
        }
        CaptureSequence.TIMER_CHOICES.forEach {
            assertEquals(it, PhotoBoothConfig.decode(PhotoBoothConfig(timerSeconds = it).encode()).timerSeconds)
        }
    }

    @Test fun blankNullAndGarbageGiveTheDefault() {
        listOf(null, "", "   ", "not json", "[1,2]", "\"x\"", "{", "42").forEach {
            assertEquals(PhotoBoothConfig.DEFAULT, PhotoBoothConfig.decode(it), "for $it")
        }
    }

    @Test fun unknownKeysAreIgnored() {
        val raw = full.encode().removeSuffix("}") + ""","zz":{"a":1},"future":[1]}"""
        assertEquals(full, PhotoBoothConfig.decode(raw))
    }

    private fun changed(json: String) = PhotoBoothConfig.decode(json)

    @Test fun eachBadFieldFallsBackAlone() {
        val d = PhotoBoothConfig.DEFAULT
        // modes
        assertEquals(d.modes, changed("""{"m":[]}""").modes)
        assertEquals(setOf(PhotoBoothMode.STRIP), changed("""{"m":["STRIP","CUBE"]}""").modes)
        assertEquals(d.modes, changed("""{"m":["CUBE"]}""").modes)
        assertEquals(d.modes, changed("""{"m":"STRIP"}""").modes)
        // timer and link hours
        assertEquals(d.timerSeconds, changed("""{"t":4}""").timerSeconds)
        assertEquals(d.timerSeconds, changed("""{"t":"10"}""").timerSeconds)
        assertEquals(d.linkHours, changed("""{"lh":5}""").linkHours)
        // caption
        assertEquals("x".repeat(40), changed("""{"cp":"${"x".repeat(80)}"}""").caption)
        assertEquals("Soiree d'ete", changed("""{"cp":"  Soiree\nd'ete \n"}""").caption)
        assertEquals("", changed("""{"cp":12}""").caption)
        // cameras
        assertEquals(listOf("leica_m3"), changed("""{"pcs":["nope","leica_m3","leica_m3"]}""").publicCameras)
        assertEquals(emptyList(), changed("""{"pcs":"leica_m3"}""").publicCameras)
        // appearance
        assertEquals(d.appearance, changed("""{"a":"garbage"}""").appearance)
        assertEquals(d.appearance, changed("""{"a":7}""").appearance)
        // booleans keep their own value when the others are bad
        val mixed = changed("""{"s":"yes","fl":false,"lg":1,"pc":true,"t":9}""")
        assertEquals(d.copy(fillLight = false, publicChoice = true), mixed)
    }

    @Test fun autoDeleteRoundTrip() {
        listOf("30:D" to PhotoBoothAutoDelete(30, AutoDeleteUnit.DAYS), "6:M" to PhotoBoothAutoDelete(6, AutoDeleteUnit.MONTHS), "2:Y" to PhotoBoothAutoDelete(2, AutoDeleteUnit.YEARS))
            .forEach { (raw, v) ->
                assertEquals(v, PhotoBoothAutoDelete.decode(raw))
                assertEquals(raw, v.encode())
            }
        assertEquals(PhotoBoothAutoDelete(999, AutoDeleteUnit.DAYS), PhotoBoothAutoDelete.decode("999:D"))
    }

    @Test fun autoDeleteRejects() {
        listOf(null, "", "0:D", "1000:D", "3:W", "x", "5", "5:", ":D", "-1:D", "1:DD", "1:D:D").forEach {
            assertNull(PhotoBoothAutoDelete.decode(it), "for $it")
        }
    }

    private fun ms(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test fun cutoffGoesBackCalendarMonthsAndYears() {
        assertEquals(ms("2026-02-28T12:00:00Z"), PhotoBoothAutoDelete(1, AutoDeleteUnit.MONTHS).cutoffMillis(ms("2026-03-31T12:00:00Z")))
        assertEquals(ms("2027-02-28T00:00:00Z"), PhotoBoothAutoDelete(1, AutoDeleteUnit.YEARS).cutoffMillis(ms("2028-02-29T00:00:00Z")))
        assertEquals(864_000_000L, 1_000_000_000L - PhotoBoothAutoDelete(10, AutoDeleteUnit.DAYS).cutoffMillis(1_000_000_000L))
    }

    @Test fun theUseQuestionSurvivesEncodingAndIsOffByDefault() {
        assertFalse(PhotoBoothConfig.decode(null).useQuestion.enabled)
        assertFalse(PhotoBoothConfig.decode(PhotoBoothConfig.DEFAULT.copy(sound = false).encode()).useQuestion.enabled)
        val q = PhotoBoothUseQuestion(enabled = true, question = "May we?\nReally?", yes = "Yes", no = "No, mine")
        assertEquals(q, PhotoBoothConfig.decode(PhotoBoothConfig.DEFAULT.copy(useQuestion = q).encode()).useQuestion)
    }

    @Test fun theUseQuestionTextsAreCleaned() {
        assertEquals("a b\nc", PhotoBoothUseQuestion.cleanQuestion("  a   b \r\n c  "))
        assertEquals(PhotoBoothUseQuestion.QUESTION_MAX, PhotoBoothUseQuestion.cleanQuestion("x".repeat(900)).length)
        assertEquals("Yes please", PhotoBoothUseQuestion.cleanAnswer(" Yes\n please "))
        assertEquals(PhotoBoothUseQuestion.ANSWER_MAX, PhotoBoothUseQuestion.cleanAnswer("y".repeat(90)).length)
    }

    @Test fun theLogoPlacementsSurviveEncodingAndDefaultsAreNotStored() {
        val place = LogoPlacement(LogoPosition.TOP_RIGHT, 150)
        val config = PhotoBoothConfig().withLogoPlacement(PhotoBoothMode.STRIP, place).withLogoPlacement(PhotoBoothMode.GRID, LogoPlacement.DEFAULT)
        assertEquals(mapOf(PhotoBoothMode.STRIP to place), config.logoPlacements)
        val read = PhotoBoothConfig.decode(config.encode())
        assertEquals(config, read)
        assertEquals(place, read.logoPlacement(PhotoBoothMode.STRIP))
        assertEquals(LogoPlacement.DEFAULT, read.logoPlacement(PhotoBoothMode.SINGLE))
        assertEquals(PhotoBoothConfig(), config.withLogoPlacement(PhotoBoothMode.STRIP, LogoPlacement.DEFAULT))
    }

    @Test fun aBadLogoPlacementFallsBackAlone() {
        assertEquals(null, LogoPlacement.decode("XX:100"))
        assertEquals(null, LogoPlacement.decode("TL"))
        assertEquals(LogoPlacement(LogoPosition.TOP_LEFT, LogoPlacement.SIZE_MAX), LogoPlacement.decode("TL:999"))
        assertEquals(LogoPlacement(LogoPosition.BOTTOM_CENTER, 120), LogoPlacement.decode("BC:123"))
        val read = PhotoBoothConfig.decode("""{"lg":true,"lp":{"STRIP":"nope","GRID":"TC:80","WHAT":"TL:100"}}""")
        assertEquals(mapOf(PhotoBoothMode.GRID to LogoPlacement(LogoPosition.TOP_CENTER, 80)), read.logoPlacements)
    }
}
