package com.eventmanager.app.ui.components.settings.nav

import com.eventmanager.app.ui.screens.SettingsScreenVariant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsNavModelTest {
    private fun input(
        variant: SettingsScreenVariant = SettingsScreenVariant.Full,
        isFirebase: Boolean = true,
        isDesktop: Boolean = true,
        photoBooth: Boolean = true,
        onboarding: Boolean = true,
        pos: Boolean = true,
        cloakroom: Boolean = true,
        guestForms: Boolean = true,
    ) = SettingsNavInput(variant, isFirebase, isDesktop, photoBooth, onboarding, pos, cloakroom, guestForms)

    private fun List<SettingsNavGroup>.page(id: SettingsPageId) =
        flatMap { it.pages }.first { it.id == id }

    @Test
    fun fullFirebaseDesktopHasThreeGroupsInOrder() {
        val nav = buildSettingsNav(input())
        assertEquals(
            listOf(SettingsGroupId.Association, SettingsGroupId.Data, SettingsGroupId.Device),
            nav.map { it.id },
        )
        assertEquals(
            listOf(
                SettingsPageId.Association, SettingsPageId.Spaces, SettingsPageId.Catalog,
                SettingsPageId.Email, SettingsPageId.PhotoBoothAdmin, SettingsPageId.Onboarding,
            ),
            nav[0].pages.map { it.id },
        )
        assertEquals(
            listOf(SettingsPageId.Sync, SettingsPageId.Online, SettingsPageId.Maintenance),
            nav[1].pages.map { it.id },
        )
        assertEquals(
            listOf(
                SettingsPageId.Appearance, SettingsPageId.Localization, SettingsPageId.ExternalReader,
                SettingsPageId.Announcements, SettingsPageId.About, SettingsPageId.Developer,
            ),
            nav[2].pages.map { it.id },
        )
        assertEquals(
            listOf(SettingsChildId.SyncConnection, SettingsChildId.SyncTeam, SettingsChildId.SyncBackup),
            nav.page(SettingsPageId.Sync).children,
        )
        assertEquals(
            listOf(SettingsChildId.AssociationLogo, SettingsChildId.AssociationRanks, SettingsChildId.AssociationCurrency),
            nav.page(SettingsPageId.Association).children,
        )
        assertEquals(
            listOf(SettingsChildId.NfcSetup, SettingsChildId.NfcAdvanced),
            nav.page(SettingsPageId.ExternalReader).children,
        )
        assertFalse(nav.page(SettingsPageId.Spaces).expandable)
        assertTrue(nav.page(SettingsPageId.Sync).expandable)
    }

    @Test
    fun sheetsBackendHasNoTeamOnlineOrBackup() {
        val nav = buildSettingsNav(input(isFirebase = false))
        assertEquals(
            listOf(SettingsChildId.SyncConnection, SettingsChildId.SyncSheets),
            nav.page(SettingsPageId.Sync).children,
        )
        assertTrue(nav.flatMap { it.pages }.none { it.id == SettingsPageId.Online })
    }

    @Test
    fun photoBoothPageFollowsTheSpace() {
        val nav = buildSettingsNav(input(photoBooth = false))
        assertTrue(nav.flatMap { it.pages }.none { it.id == SettingsPageId.PhotoBoothAdmin })
    }

    @Test
    fun onboardingPageFollowsTheSpace() {
        val off = buildSettingsNav(input(onboarding = false))
        assertTrue(off.flatMap { it.pages }.none { it.id == SettingsPageId.Onboarding })
        val on = buildSettingsNav(input(onboarding = true))
        assertTrue(on[0].pages.any { it.id == SettingsPageId.Onboarding })
        assertTrue(on.page(SettingsPageId.Onboarding).children.isEmpty())
    }

    @Test
    fun onboardingPageSitsRightAfterPhotoBoothAdmin() {
        val ids = buildSettingsNav(input(photoBooth = true, onboarding = true))[0].pages.map { it.id }
        assertEquals(ids.indexOf(SettingsPageId.PhotoBoothAdmin) + 1, ids.indexOf(SettingsPageId.Onboarding))
        val withoutBooth = buildSettingsNav(input(photoBooth = false, onboarding = true))[0].pages.map { it.id }
        assertEquals(withoutBooth.indexOf(SettingsPageId.Email) + 1, withoutBooth.indexOf(SettingsPageId.Onboarding))
    }

    @Test
    fun onboardingPageIsFullVariantOnly() {
        SettingsScreenVariant.entries.filter { it != SettingsScreenVariant.Full }.forEach { variant ->
            val nav = buildSettingsNav(input(variant = variant, onboarding = true))
            assertTrue(nav.flatMap { it.pages }.none { it.id == SettingsPageId.Onboarding }, "$variant")
        }
    }

    @Test
    fun catalogLinksFollowTheirConditions() {
        val nav = buildSettingsNav(input(pos = false, cloakroom = false, guestForms = false))
        assertEquals(
            listOf(SettingsChildId.CatalogShiftTypes, SettingsChildId.CatalogVenues),
            nav.page(SettingsPageId.Catalog).children,
        )
        assertEquals(
            listOf(
                SettingsChildId.CatalogShiftTypes, SettingsChildId.CatalogSalesItems, SettingsChildId.CatalogVenues,
                SettingsChildId.CatalogCloakroom, SettingsChildId.CatalogGuestForms,
            ),
            buildSettingsNav(input()).page(SettingsPageId.Catalog).children,
        )
    }

    @Test
    fun nfcHasNoChildrenOnAndroid() {
        val reader = buildSettingsNav(input(isDesktop = false)).page(SettingsPageId.ExternalReader)
        assertTrue(reader.children.isEmpty())
        assertFalse(reader.expandable)
    }

    @Test
    fun reducedVariantsStayFlat() {
        val expected = mapOf(
            SettingsScreenVariant.CloakroomBasic to listOf(
                SettingsPageId.Cloakroom, SettingsPageId.Appearance, SettingsPageId.ExternalReader, SettingsPageId.Announcements,
                SettingsPageId.Localization, SettingsPageId.About,
            ),
            SettingsScreenVariant.PhotoBoothBasic to listOf(
                SettingsPageId.PhotoBooth, SettingsPageId.Appearance, SettingsPageId.Localization, SettingsPageId.About,
            ),
            SettingsScreenVariant.BilleterieBasic to listOf(
                SettingsPageId.Appearance, SettingsPageId.ExternalReader,
                SettingsPageId.Announcements, SettingsPageId.Localization, SettingsPageId.About,
            ),
            SettingsScreenVariant.PosBasic to listOf(
                SettingsPageId.Appearance, SettingsPageId.ExternalReader,
                SettingsPageId.Announcements, SettingsPageId.Localization, SettingsPageId.About,
            ),
        )
        expected.forEach { (variant, pages) ->
            val nav = buildSettingsNav(input(variant = variant))
            assertEquals(1, nav.size, "$variant")
            assertNull(nav.single().id, "$variant")
            assertEquals(pages, nav.single().pages.map { it.id }, "$variant")
            assertTrue(nav.single().pages.all { it.children.isEmpty() }, "$variant")
        }
    }

    @Test
    fun resolveFallsBackToFirstPage() {
        val nav = buildSettingsNav(input(photoBooth = false))
        assertEquals(SettingsPageId.Association, resolveSettingsPage(nav, SettingsPageId.PhotoBoothAdmin))
        assertEquals(SettingsPageId.Maintenance, resolveSettingsPage(nav, SettingsPageId.Maintenance))
    }

    @Test
    fun searchIgnoresCaseAndAccents() {
        val nav = buildSettingsNav(input())
        val titleOf: (SettingsNavTarget) -> String = { target ->
            when {
                target.child == SettingsChildId.SyncTeam -> "Équipe"
                target.child == SettingsChildId.AssociationRanks -> "Noms des rangs"
                else -> "zzz"
            }
        }
        assertEquals(
            listOf(SettingsNavTarget(SettingsPageId.Sync, SettingsChildId.SyncTeam)),
            searchSettingsNav(nav, "equipe", titleOf),
        )
        assertEquals(
            listOf(SettingsNavTarget(SettingsPageId.Association, SettingsChildId.AssociationRanks)),
            searchSettingsNav(nav, "RANGS", titleOf),
        )
        assertTrue(searchSettingsNav(nav, "  ", titleOf).isEmpty())
    }

    @Test
    fun searchListsPagesBeforeChildren() {
        val nav = buildSettingsNav(input())
        val hits = searchSettingsNav(nav, "x") { if (it.page == SettingsPageId.Sync) "x" else "no" }
        assertEquals(SettingsNavTarget(SettingsPageId.Sync), hits.first())
        assertEquals(4, hits.size)
    }

    @Test
    fun rowClickOnSubPageParentOpensItsFirstChild() {
        val nav = buildSettingsNav(input())
        assertEquals(
            SettingsNavTarget(SettingsPageId.Sync, SettingsChildId.SyncConnection),
            nav.page(SettingsPageId.Sync).defaultTarget(),
        )
        assertEquals(SettingsNavTarget(SettingsPageId.Association), nav.page(SettingsPageId.Association).defaultTarget())
        assertEquals(SettingsNavTarget(SettingsPageId.Catalog), nav.page(SettingsPageId.Catalog).defaultTarget())
    }

    @Test
    fun selectingAPageOpensItAndClosesTheOthers() {
        val nav = buildSettingsNav(input())
        assertEquals(
            setOf(SettingsPageId.Sync),
            expandedAfterSelect(nav, SettingsNavTarget(SettingsPageId.Sync, SettingsChildId.SyncTeam)),
        )
        assertTrue(expandedAfterSelect(nav, SettingsNavTarget(SettingsPageId.Spaces)).isEmpty())
    }

    @Test
    fun chevronTogglesOnePageOnly() {
        val open = toggleExpanded(setOf(SettingsPageId.Sync), SettingsPageId.Association)
        assertEquals(setOf(SettingsPageId.Sync, SettingsPageId.Association), open)
        assertEquals(setOf(SettingsPageId.Association), toggleExpanded(open, SettingsPageId.Sync))
    }

    @Test
    fun aTargetSurvivesSavedState() {
        val withChild = SettingsNavTarget(SettingsPageId.Sync, SettingsChildId.SyncTeam)
        assertEquals(withChild, SettingsNavTarget.decode(withChild.encode()))
        val pageOnly = SettingsNavTarget(SettingsPageId.About)
        assertEquals(pageOnly, SettingsNavTarget.decode(pageOnly.encode()))
        assertNull(SettingsNavTarget.decode("NoSuchPage"))
    }
}
