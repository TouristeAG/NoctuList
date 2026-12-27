package com.eventmanager.app.ui.components.personform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.onboarding.VolunteerDraft
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.admin.LocalAdminSheetOverride
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.util.Calendar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rules of the volunteer windows, and pictures of them. Set VOLUNTEER_EDITOR_RENDER_DIR to keep the pictures. */
class VolunteerEditorTest {
    private val complete = VolunteerValues("Léa", "DUBOIS", "lea.dubois@mail.ch", "+41 79 412 33 08", "14.03.2001", Gender.FEMALE)
    private fun day(year: Int, month: Int, dayOfMonth: Int) = Calendar.getInstance().apply { clear(); set(year, month - 1, dayOfMonth) }

    @Test
    fun ageCountsWholeYears() {
        assertEquals(25, ageOn("14.03.2001", day(2026, 12, 25)))
        assertEquals(24, ageOn("26.12.2001", day(2026, 12, 25)))
        assertEquals(25, ageOn("25.12.2001", day(2026, 12, 25)))
        assertNull(ageOn("31.02.2001", day(2026, 12, 25)))
        assertNull(ageOn("2001-03-14", day(2026, 12, 25)))
        assertNull(ageOn("", day(2026, 12, 25)))
        assertNull(ageOn("01.01.2030", day(2026, 12, 25)))
    }

    @Test
    fun addNeedsEveryFieldButGender() {
        assertTrue(complete.canSave())
        assertTrue(complete.copy(gender = null).canSave())
        assertFalse(complete.copy(first = "  ").canSave())
        assertFalse(complete.copy(last = "").canSave())
        assertFalse(complete.copy(email = "lea.dubois@mail").canSave())
        assertFalse(complete.copy(phone = "").canSave())
        assertFalse(complete.copy(birth = "14.03").canSave())
    }

    @Test
    fun editKeepsUntouchedGaps() {
        // An old profile without phone or birth date can still be saved when only the e-mail changes.
        val old = complete.copy(phone = "", birth = "")
        assertTrue(old.copy(email = "lea@mail.ch").canSave(old))
        assertFalse(old.copy(email = "lea@").canSave(old))
        // A gap the admin creates still blocks.
        assertFalse(complete.copy(phone = "").canSave(complete))
    }

    private val volunteer = Volunteer(
        name = "Léa",
        lastNameAbbreviation = "DUBOIS",
        email = "lea.dubois@mail.ch",
        phoneNumber = "+41 79 412 33 08",
        dateOfBirth = "2001-03-14",
        gender = Gender.FEMALE,
    )

    private fun render(name: String, width: Int = 1200, height: Int = 900, sheet: Boolean = false, dark: Boolean = false, content: @Composable () -> Unit) {
        val context = PlatformContext(Files.createTempDirectory("volunteer-editor-render").toFile())
        val image = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminSheetOverride provides sheet) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) { content() }
                }
            }
        }.use { scene ->
            (0..20).forEach { scene.render(it * 100_000_000L) }
            scene.render(2_100_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("VOLUNTEER_EDITOR_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 8_000, "$name looks empty")
    }

    @Test
    fun windows() {
        val draft = VolunteerDraft("Noé", "Favre", "noe.favre@mail", "", "", null)
        render("add") {
            VolunteerAddDialog({}, { _, _, _, _, _, _, _, _ -> }, profilePhotosEnabled = true, portalAccessAvailable = true, onSendSignupForm = {})
        }
        render("add-prefilled") {
            VolunteerAddDialog({}, { _, _, _, _, _, _, _, _ -> }, profilePhotosEnabled = true, portalAccessAvailable = true, onSendSignupForm = {}, initial = draft)
        }
        render("add-no-photo-no-portal") {
            VolunteerAddDialog({}, { _, _, _, _, _, _, _, _ -> })
        }
        render("edit") {
            VolunteerEditDialog(volunteer, {}, {}, profilePhotosEnabled = true)
        }
        render("edit-dark", dark = true) {
            VolunteerEditDialog(volunteer, {}, {}, profilePhotosEnabled = true)
        }
        render("phone-add", width = 400, height = 860, sheet = true) {
            VolunteerAddDialog({}, { _, _, _, _, _, _, _, _ -> }, profilePhotosEnabled = true, portalAccessAvailable = true, onSendSignupForm = {}, initial = draft)
        }
        render("phone-edit", width = 400, height = 860, sheet = true) {
            VolunteerEditDialog(volunteer, {}, {}, profilePhotosEnabled = true)
        }
    }
}
