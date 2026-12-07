package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppearanceDraftTest {
    private val allIds = VintageCameras.ALL.map { it.id }

    @Test fun selectingACameraKeepsTheManualValuesForLater() {
        val draft = AppearanceDraft(PhotoBoothConfig())
        val look = ManualLook(FilmStock.VELVIA_50, 0.2f, 0.8f, PrintFrame.THIN_WHITE, DateStampStyle.ORANGE_SEGMENTS)
        draft.setManual(look)
        assertEquals(PhotoBoothAppearance.Manual(look), draft.config.appearance)
        draft.selectCamera("leica_m3")
        assertEquals(PhotoBoothAppearance.Camera("leica_m3"), draft.config.appearance)
        draft.selectNone()
        assertEquals(PhotoBoothAppearance.None, draft.config.appearance)
        draft.selectManual()
        assertEquals(PhotoBoothAppearance.Manual(look), draft.config.appearance)
        assertEquals(look, draft.manual)
    }

    @Test fun aStoredManualLookIsTheOneTheManualTabStartsFrom() {
        val look = ManualLook(null, 0f, 1f, PrintFrame.INSTANT_MINI, DateStampStyle.NONE)
        val draft = AppearanceDraft(PhotoBoothConfig(appearance = PhotoBoothAppearance.Manual(look)))
        draft.selectCamera("canon_ae1")
        draft.selectManual()
        assertEquals(PhotoBoothAppearance.Manual(look), draft.config.appearance)
    }

    @Test fun backToTheMuseumReturnsToTheLastCamera() {
        val draft = AppearanceDraft(PhotoBoothConfig(appearance = PhotoBoothAppearance.Camera("lomo_lca")))
        assertEquals("lomo_lca", draft.lastCameraId)
        draft.selectNone()
        assertEquals("lomo_lca", draft.lastCameraId)
        draft.selectCamera("hasselblad_500c")
        assertEquals("hasselblad_500c", draft.lastCameraId)
    }

    @Test fun firstSwitchOnChecksEveryCamera() {
        val draft = AppearanceDraft(PhotoBoothConfig())
        draft.setPublicChoice(true)
        assertTrue(draft.config.publicChoice)
        assertEquals(allIds, draft.config.publicCameras)
        // Off and on again keeps the admin's own selection.
        draft.togglePublicCamera("leica_m3")
        draft.setPublicChoice(false)
        assertFalse(draft.config.publicChoice)
        draft.setPublicChoice(true)
        assertEquals(allIds - "leica_m3", draft.config.publicCameras)
    }

    @Test fun aStoredSelectionIsKeptWhenSwitchingOn() {
        val draft = AppearanceDraft(PhotoBoothConfig(publicChoice = false, publicCameras = listOf("canon_ae1", "leica_m3")))
        draft.setPublicChoice(true)
        assertEquals(listOf("leica_m3", "canon_ae1"), draft.config.publicCameras)
    }

    @Test fun theLastPublicCameraCannotBeUnchecked() {
        val draft = AppearanceDraft(PhotoBoothConfig(publicChoice = true, publicCameras = listOf("contax_t2")))
        draft.togglePublicCamera("contax_t2")
        assertEquals(listOf("contax_t2"), draft.config.publicCameras)
        assertFalse(draft.canUncheck("contax_t2"))
        draft.togglePublicCamera("leica_m3")
        assertTrue(draft.canUncheck("contax_t2"))
        draft.togglePublicCamera("contax_t2")
        assertEquals(listOf("leica_m3"), draft.config.publicCameras)
    }

    @Test fun publicCamerasAreAlwaysWrittenInMuseumOrder() {
        val draft = AppearanceDraft(PhotoBoothConfig(publicChoice = true, publicCameras = listOf("digicam_2002")))
        draft.togglePublicCamera("photomaton_1925")
        draft.togglePublicCamera("contax_t2")
        assertEquals(listOf("photomaton_1925", "contax_t2", "digicam_2002"), draft.config.publicCameras)
    }

    @Test fun theCaptionIsCleanedAndCutButTheFieldKeepsWhatIsTyped() {
        val draft = AppearanceDraft(PhotoBoothConfig())
        draft.setCaption("Soirée ")
        assertEquals("Soirée ", draft.captionInput)
        assertEquals("Soirée", draft.config.caption)
        draft.setCaption("a\nb")
        assertEquals("a b", draft.captionInput)
        draft.setCaption("x".repeat(60))
        assertEquals(PhotoBoothConfig.CAPTION_MAX, draft.captionInput.length)
        assertEquals("x".repeat(PhotoBoothConfig.CAPTION_MAX), draft.config.caption)
    }

    @Test fun changedIsFalseAfterEditingBackToTheStart() {
        val start = PhotoBoothConfig(
            appearance = PhotoBoothAppearance.Camera("leica_m3"),
            logo = true,
            caption = "Gala",
            timerSeconds = 10,
        )
        val draft = AppearanceDraft(start)
        assertFalse(draft.changed)
        draft.selectCamera("canon_ae1")
        assertTrue(draft.changed)
        draft.selectCamera("leica_m3")
        assertFalse(draft.changed)
        draft.setCaption("Gala 2026")
        draft.setLogo(false)
        assertTrue(draft.changed)
        draft.setCaption("Gala")
        draft.setLogo(true)
        assertFalse(draft.changed)
        draft.setPublicChoice(true)
        draft.setPublicChoice(false)
        // Switching on filled the list: the booth reads it only while the choice is on, so nothing changed.
        assertFalse(draft.changed)
        assertEquals(start, draft.config)
    }

    @Test fun theOtherSettingsAreLeftAsTheyWere() {
        val start = PhotoBoothConfig(modes = setOf(PhotoBoothMode.STRIP), timerSeconds = 10, sound = false, fillLight = false, linkHours = 48)
        val draft = AppearanceDraft(start)
        draft.selectNone()
        assertEquals(start.copy(appearance = PhotoBoothAppearance.None), draft.config)
    }

    @Test fun savingKeepsTheSettingsChangedElsewhereMeanwhile() {
        val draft = AppearanceDraft(PhotoBoothConfig())
        draft.selectCamera("polaroid_sx70")
        draft.setCaption("Gala")
        val meanwhile = PhotoBoothConfig(timerSeconds = 10, sound = false, caption = "Old")
        assertEquals(
            meanwhile.copy(appearance = PhotoBoothAppearance.Camera("polaroid_sx70"), caption = "Gala"),
            draft.applyTo(meanwhile),
        )
    }

    @Test fun aStoredListOutOfMuseumOrderIsNotAChange() {
        val draft = AppearanceDraft(PhotoBoothConfig(publicChoice = true, publicCameras = listOf("digicam_2002", "leica_m3")))
        assertFalse(draft.changed)
        assertEquals(listOf("leica_m3", "digicam_2002"), draft.config.publicCameras)
        val off = AppearanceDraft(PhotoBoothConfig(publicChoice = false, publicCameras = listOf("digicam_2002", "leica_m3")))
        assertFalse(off.changed)
    }

    @Test fun aStoredPublicChoiceWithNoCameraOpensAsTheBoothReadsItOffAndUnchanged() {
        val stored = PhotoBoothConfig(publicChoice = true, publicCameras = emptyList())
        assertTrue(camerasOffered(stored).isEmpty())
        val draft = AppearanceDraft(stored)
        assertFalse(draft.publicChoice)
        assertFalse(draft.changed)
        draft.setPublicChoice(true)
        assertEquals(allIds, draft.config.publicCameras)
        assertTrue(draft.changed)
    }
}
