package com.eventmanager.app.photobooth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The appearance editor's working copy of [initial]: the look, the logo, the caption and the public's choice of
 * camera. The other settings of [initial] are passed through as they are. Every field is snapshot state, so a screen
 * reading the draft follows its changes.
 *
 * The manual look and the last camera are kept while another tab is chosen, so going back finds them as they were.
 * The public's selection is written only while the choice is on; switched off, the stored selection stays.
 *
 * [stored] is read as the booth reads it ([camerasOffered]): a public list out of museum order opens in museum order,
 * and a public choice that is on with no camera (the booth then offers none) opens switched off, so opening and
 * closing the editor is never a change.
 */
class AppearanceDraft(stored: PhotoBoothConfig) {
    private val initial: PhotoBoothConfig = normalized(stored)

    var appearance: PhotoBoothAppearance by mutableStateOf(initial.appearance)
        private set

    /** The look the manual tab shows, even while a camera or no filter is chosen. */
    private var manualState: ManualLook by mutableStateOf((initial.appearance as? PhotoBoothAppearance.Manual)?.look ?: DEFAULT_MANUAL)
    val manual: ManualLook get() = manualState

    /** The camera the museum tab marks, even while the manual look or no filter is chosen. */
    var lastCameraId: String by mutableStateOf(
        (initial.appearance as? PhotoBoothAppearance.Camera)?.id?.takeIf { VintageCameras.byId(it) != null } ?: VintageCameras.DEFAULT_ID,
    )
        private set

    private var logoState: Boolean by mutableStateOf(initial.logo)
    val logo: Boolean get() = logoState

    private var logoPlacementsState: Map<PhotoBoothMode, LogoPlacement> by mutableStateOf(initial.logoPlacements)

    fun logoPlacement(mode: PhotoBoothMode): LogoPlacement = logoPlacementsState[mode] ?: LogoPlacement.DEFAULT

    /** The caption field as typed: one line, at most [PhotoBoothConfig.CAPTION_MAX] characters, not yet trimmed. */
    var captionInput: String by mutableStateOf(initial.caption)
        private set

    private var publicChoiceState: Boolean by mutableStateOf(initial.publicChoice)
    val publicChoice: Boolean get() = publicChoiceState

    private var selection: List<String> by mutableStateOf(museumOrder(initial.publicCameras))

    val publicCameras: List<String> get() = selection

    val config: PhotoBoothConfig get() = applyTo(initial)

    val changed: Boolean get() = config != initial

    /** [current] with the fields this editor owns replaced by the draft's, for a save over settings changed meanwhile. */
    fun applyTo(current: PhotoBoothConfig): PhotoBoothConfig = current.copy(
        appearance = appearance,
        logo = logo,
        logoPlacements = logoPlacementsState,
        caption = PhotoBoothConfig.cleanCaption(captionInput),
        publicChoice = publicChoice,
        publicCameras = if (publicChoice) selection else current.publicCameras,
    )

    fun selectCamera(id: String) {
        if (VintageCameras.byId(id) == null) return
        lastCameraId = id
        appearance = PhotoBoothAppearance.Camera(id)
    }

    fun selectManual() {
        appearance = PhotoBoothAppearance.Manual(manual)
    }

    fun selectNone() {
        appearance = PhotoBoothAppearance.None
    }

    /** Keeps [look] for the manual tab and chooses it. */
    fun setManual(look: ManualLook) {
        manualState = look.copy(grain = look.grain.coerceIn(0f, 1f), vignette = look.vignette.coerceIn(0f, 1f))
        appearance = PhotoBoothAppearance.Manual(manualState)
    }

    fun setLogo(on: Boolean) {
        logoState = on
    }

    fun setLogoPlacement(mode: PhotoBoothMode, placement: LogoPlacement) {
        val clean = placement.copy(sizePercent = LogoPlacement.cleanSize(placement.sizePercent))
        logoPlacementsState = if (clean == LogoPlacement.DEFAULT) logoPlacementsState - mode else logoPlacementsState + (mode to clean)
    }

    fun setCaption(text: String) {
        captionInput = text.replace(Regex("[\\r\\n\\t]+"), " ").take(PhotoBoothConfig.CAPTION_MAX)
    }

    /** The first time it is switched on with nothing selected, every camera is checked. */
    fun setPublicChoice(on: Boolean) {
        if (on && selection.isEmpty()) selection = VintageCameras.ALL.map { it.id }
        publicChoiceState = on
    }

    /** Checks or unchecks [id]; the last checked camera stays checked. */
    fun togglePublicCamera(id: String) {
        if (VintageCameras.byId(id) == null) return
        selection = if (id in selection) {
            if (!canUncheck(id)) return
            selection - id
        } else {
            museumOrder(selection + id)
        }
    }

    fun canUncheck(id: String): Boolean = id !in selection || selection.size > 1

    companion object {
        /** What the manual tab starts from when no manual look was ever saved: the default camera's film. */
        val DEFAULT_MANUAL = ManualLook(
            film = FilmStock.PORTRA_400,
            grain = FilmStock.PORTRA_400.look.grain,
            vignette = FilmStock.PORTRA_400.look.vignette,
            frame = PrintFrame.NONE,
            dateStamp = DateStampStyle.NONE,
        )

        private fun normalized(config: PhotoBoothConfig): PhotoBoothConfig {
            val ordered = museumOrder(config.publicCameras)
            val offersNone = config.publicChoice && camerasOffered(config).isEmpty()
            return config.copy(publicChoice = config.publicChoice && !offersNone, publicCameras = ordered)
        }

        private fun museumOrder(ids: List<String>): List<String> {
            val wanted = ids.toSet()
            return VintageCameras.ALL.map { it.id }.filter { it in wanted }
        }
    }
}
