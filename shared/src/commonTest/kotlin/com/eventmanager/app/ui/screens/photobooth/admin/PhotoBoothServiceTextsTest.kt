package com.eventmanager.app.ui.screens.photobooth.admin

import com.eventmanager.app.photobooth.admin.ServiceItem
import com.eventmanager.app.photobooth.admin.ServiceState
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_service_mail_needs_server
import com.eventmanager.app.resources.photobooth_service_mail_not_installed
import com.eventmanager.app.resources.photobooth_service_mail_unknown
import com.eventmanager.app.resources.photobooth_service_no_answer
import com.eventmanager.app.resources.photobooth_service_server_closing
import com.eventmanager.app.resources.photobooth_service_server_not_installed
import com.eventmanager.app.resources.photobooth_service_server_to_publish
import com.eventmanager.app.resources.photobooth_service_signed_out
import com.eventmanager.app.resources.photobooth_service_site_to_publish
import com.eventmanager.app.resources.photobooth_service_step
import com.eventmanager.app.resources.photobooth_service_step_photos
import com.eventmanager.app.resources.photobooth_service_storage_admin_only
import com.eventmanager.app.resources.photobooth_service_storage_after_photo
import com.eventmanager.app.resources.setup_step_photos_title
import com.eventmanager.app.resources.setup_step_server_title
import com.eventmanager.app.resources.setup_step_site_title
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhotoBoothServiceTextsTest {
    private val admin = ServiceAccount(signedIn = true, isOrgAdmin = true)
    private val member = ServiceAccount(signedIn = true, isOrgAdmin = false)
    private val signedOut = ServiceAccount(signedIn = false, isOrgAdmin = false)

    @Test
    fun anOkLineSaysNothing() {
        ServiceItem.entries.forEach { item ->
            assertNull(serviceReason(item, ServiceState.OK, ServiceState.OK, admin))
            assertNull(serviceStep(item, ServiceState.OK, ServiceState.OK, admin))
        }
    }

    @Test
    fun aSiteToPublishNamesTheSiteStep() {
        assertEquals(Res.string.photobooth_service_site_to_publish, serviceReason(ServiceItem.SITE, ServiceState.TO_PUBLISH, ServiceState.OK, admin))
        assertEquals(
            ServiceStep(Res.string.photobooth_service_step, Res.string.setup_step_site_title),
            serviceStep(ServiceItem.SITE, ServiceState.TO_PUBLISH, ServiceState.OK, admin),
        )
    }

    @Test
    fun theStorageStepSaysItAlsoPublishesThePhotoBoothRules() {
        assertEquals(
            ServiceStep(Res.string.photobooth_service_step_photos, Res.string.setup_step_photos_title),
            serviceStep(ServiceItem.STORAGE_RULES, ServiceState.TO_PUBLISH, ServiceState.OK, admin),
        )
    }

    @Test
    fun anUnknownLineNamesNoStep() {
        ServiceItem.entries.forEach { item ->
            assertNull(serviceStep(item, ServiceState.UNKNOWN, ServiceState.UNKNOWN, admin))
        }
        assertEquals(Res.string.photobooth_service_no_answer, serviceReason(ServiceItem.SITE, ServiceState.UNKNOWN, ServiceState.OK, admin))
        assertEquals(Res.string.photobooth_service_no_answer, serviceReason(ServiceItem.MAIL, ServiceState.UNKNOWN, ServiceState.UNKNOWN, admin))
    }

    @Test
    fun aSignedOutDeviceIsToldOnceToSignInAndTheLinesKeepOnlyTheirPill() {
        assertEquals(Res.string.photobooth_service_signed_out, serviceNotice(signedOut))
        assertNull(serviceNotice(admin))
        assertNull(serviceNotice(member))
        listOf(ServiceItem.FIRESTORE_RULES, ServiceItem.STORAGE_RULES, ServiceItem.SERVER, ServiceItem.MAIL).forEach { item ->
            assertNull(serviceReason(item, ServiceState.UNKNOWN, ServiceState.UNKNOWN, signedOut))
        }
        // The site page is public: its line still points at the connection.
        assertEquals(Res.string.photobooth_service_no_answer, serviceReason(ServiceItem.SITE, ServiceState.UNKNOWN, ServiceState.UNKNOWN, signedOut))
    }

    @Test
    fun aServerNotInServiceSaysClosingWaitsForIt() {
        listOf(ServiceState.NOT_INSTALLED, ServiceState.TO_PUBLISH, ServiceState.LATE).forEach { state ->
            assertEquals(Res.string.photobooth_service_server_closing, serviceNote(ServiceItem.SERVER, state))
        }
        assertNull(serviceNote(ServiceItem.SERVER, ServiceState.OK))
        assertNull(serviceNote(ServiceItem.SERVER, ServiceState.UNKNOWN))
        assertNull(serviceNote(ServiceItem.MAIL, ServiceState.NOT_INSTALLED))
    }

    @Test
    fun aMemberIsToldOnlyAnAdminCanCheckTheStorage() {
        assertEquals(
            Res.string.photobooth_service_storage_admin_only,
            serviceReason(ServiceItem.STORAGE_RULES, ServiceState.UNKNOWN, ServiceState.OK, member),
        )
    }

    @Test
    fun withoutAServerTheMailLineSaysItNeedsOneAndLeavesTheStepToTheServerLine() {
        assertEquals(
            Res.string.photobooth_service_server_not_installed,
            serviceReason(ServiceItem.SERVER, ServiceState.NOT_INSTALLED, ServiceState.NOT_INSTALLED, admin),
        )
        assertEquals(
            ServiceStep(Res.string.photobooth_service_step, Res.string.setup_step_server_title),
            serviceStep(ServiceItem.SERVER, ServiceState.NOT_INSTALLED, ServiceState.NOT_INSTALLED, admin),
        )
        assertEquals(
            Res.string.photobooth_service_mail_needs_server,
            serviceReason(ServiceItem.MAIL, ServiceState.NOT_INSTALLED, ServiceState.NOT_INSTALLED, admin),
        )
        assertNull(serviceStep(ServiceItem.MAIL, ServiceState.NOT_INSTALLED, ServiceState.NOT_INSTALLED, admin))
    }

    @Test
    fun aRunningServerWithoutMailNamesTheServerStepOnTheMailLine() {
        assertEquals(Res.string.photobooth_service_mail_not_installed, serviceReason(ServiceItem.MAIL, ServiceState.NOT_INSTALLED, ServiceState.OK, admin))
        assertEquals(
            ServiceStep(Res.string.photobooth_service_step, Res.string.setup_step_server_title),
            serviceStep(ServiceItem.MAIL, ServiceState.NOT_INSTALLED, ServiceState.OK, admin),
        )
    }

    @Test
    fun aServerWhoseTaskNeverRanGetsTheWordsForBothCases() {
        assertEquals(Res.string.photobooth_service_server_to_publish, serviceReason(ServiceItem.SERVER, ServiceState.TO_PUBLISH, ServiceState.TO_PUBLISH, admin))
        assertEquals(Res.string.photobooth_service_mail_unknown, serviceReason(ServiceItem.MAIL, ServiceState.UNKNOWN, ServiceState.TO_PUBLISH, admin))
    }

    @Test
    fun anAdminWhoseStorageIsUnknownWhileTheServerAnsweredIsToldToShowAPhotoFirst() {
        // No bucket known yet: the line can only be checked once the gallery has read a photo.
        assertEquals(
            Res.string.photobooth_service_storage_after_photo,
            serviceReason(ServiceItem.STORAGE_RULES, ServiceState.UNKNOWN, ServiceState.OK, admin),
        )
        assertEquals(
            Res.string.photobooth_service_storage_after_photo,
            serviceReason(ServiceItem.STORAGE_RULES, ServiceState.UNKNOWN, ServiceState.NOT_INSTALLED, admin),
        )
        // Nothing answered: the connection is the likely cause.
        assertEquals(
            Res.string.photobooth_service_no_answer,
            serviceReason(ServiceItem.STORAGE_RULES, ServiceState.UNKNOWN, ServiceState.UNKNOWN, admin),
        )
    }
}
