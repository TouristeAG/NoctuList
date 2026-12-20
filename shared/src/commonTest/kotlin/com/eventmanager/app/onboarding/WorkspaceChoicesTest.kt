package com.eventmanager.app.onboarding

import com.eventmanager.app.data.remote.InstitutionGoogleWebOAuth
import com.eventmanager.app.onboarding.workspace.WorkspaceConsent
import com.eventmanager.app.onboarding.workspace.WorkspaceGroup
import com.eventmanager.app.onboarding.workspace.WorkspaceCardDetails
import com.eventmanager.app.onboarding.workspace.workspaceCardDetails
import com.eventmanager.app.onboarding.workspace.workspaceConsent
import com.eventmanager.app.onboarding.workspace.WorkspaceOrgUnit
import com.eventmanager.app.onboarding.workspace.filterGroups
import com.eventmanager.app.onboarding.workspace.groupChoice
import com.eventmanager.app.onboarding.workspace.orgUnitFromSetting
import com.eventmanager.app.onboarding.workspace.savedUnitIn
import com.eventmanager.app.onboarding.workspace.workspaceGroupsFromSetting
import com.eventmanager.app.onboarding.workspace.workspaceGroupsToSetting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkspaceChoicesTest {
    private val benevoles = WorkspaceGroup("benevoles@x.org", "Bénévoles")
    private val bureau = WorkspaceGroup("bureau@x.org", "Bureau")
    private val news = WorkspaceGroup("news@x.org", "Newsletter \"N\"")

    @Test
    fun theDefaultGroupsRoundTrip() {
        val raw = workspaceGroupsToSetting(listOf(benevoles, news))
        assertEquals(listOf(benevoles, news), workspaceGroupsFromSetting(raw))
        assertEquals("", workspaceGroupsToSetting(emptyList()))
        assertEquals(emptyList(), workspaceGroupsFromSetting(""))
    }

    @Test
    fun aDamagedSettingIsReadLeniently() {
        assertEquals(emptyList(), workspaceGroupsFromSetting("not json"))
        assertEquals(emptyList(), workspaceGroupsFromSetting("""{"email":"a@x.org"}"""))
        val raw = """[{"email":" A@x.org ","name":" A "},{"email":"a@x.org","name":"twice"},{"name":"no address"},5,""" +
            """{"email":"b@x.org"},{"email":"${"x".repeat(300)}@x.org","name":"long"}]"""
        assertEquals(listOf(WorkspaceGroup("A@x.org", "A"), WorkspaceGroup("b@x.org", "b@x.org")), workspaceGroupsFromSetting(raw))
        val many = (1..80).map { WorkspaceGroup("g$it@x.org", "G$it") }
        assertEquals(50, workspaceGroupsFromSetting(workspaceGroupsToSetting(many)).size)
    }

    @Test
    fun theUnitSettingFallsBackToTheRootOnlyWhenEmpty() {
        assertEquals("/", orgUnitFromSetting(""))
        assertEquals("/", orgUnitFromSetting("  "))
        assertEquals("/Bénévoles", orgUnitFromSetting(" /Bénévoles "))
        assertEquals("/", orgUnitFromSetting("Bénévoles"))
    }

    @Test
    fun theWindowTicksTheDefaultsAndShowsTheGoneOnes() {
        val gone = WorkspaceGroup("old@x.org", "Ancien")
        val choice = groupChoice(listOf(bureau, news, benevoles), listOf(WorkspaceGroup("Benevoles@X.org", "Bénévoles"), gone))
        assertEquals(listOf(benevoles, bureau, news), choice.groups)
        assertEquals(setOf("benevoles@x.org"), choice.ticked)
        assertEquals(listOf(gone), choice.gone)
        assertTrue(groupChoice(emptyList(), emptyList()).groups.isEmpty())
    }

    @Test
    fun theSearchLooksAtNamesAndAddresses() {
        val all = listOf(benevoles, bureau, news)
        assertEquals(listOf(benevoles), filterGroups(all, "bené"))
        assertEquals(listOf(benevoles), filterGroups(all, "BENEV"))
        assertEquals(listOf(news), filterGroups(all, "news@"))
        assertEquals(all, filterGroups(all, "  "))
        assertEquals(emptyList(), filterGroups(all, "zzz"))
    }

    @Test
    fun aSavedUnitIsFoundOrSaidGone() {
        val units = listOf(WorkspaceOrgUnit("/", ""), WorkspaceOrgUnit("/Bénévoles", "Bénévoles"))
        assertEquals("/Bénévoles", savedUnitIn(units, "/bénévoles"))
        assertEquals("/", savedUnitIn(units, "/"))
        assertNull(savedUnitIn(units, "/Staff"))
    }

    @Test
    fun anAdminWhoConsentedBeforeTheGroupsIsAskedAgain() {
        val user = InstitutionGoogleWebOAuth.SCOPE_ADMIN_DIRECTORY_USER
        assertEquals(WorkspaceConsent.NONE, workspaceConsent(emptySet()))
        assertEquals(WorkspaceConsent.NONE, workspaceConsent(setOf("openid", InstitutionGoogleWebOAuth.SCOPE_ADMIN_DIRECTORY_GROUP_MEMBER)))
        // The consent given before groups and units existed: accounts work, the rest is asked again.
        assertEquals(WorkspaceConsent.ACCOUNTS_ONLY, workspaceConsent(setOf("openid", user)))
        assertEquals(WorkspaceConsent.ACCOUNTS_ONLY, workspaceConsent(InstitutionGoogleWebOAuth.WORKSPACE_SCOPES.toSet() - InstitutionGoogleWebOAuth.SCOPE_ADMIN_DIRECTORY_ORGUNIT_READONLY))
        assertEquals(WorkspaceConsent.FULL, workspaceConsent(InstitutionGoogleWebOAuth.WORKSPACE_SCOPES.toSet() + "openid"))
    }

    @Test
    fun theCardGivesWhatItHas() {
        assertEquals(WorkspaceCardDetails(true, "+41 79 123 45 67", "+41791234567"), workspaceCardDetails("+41 79 123 45 67", "", true))
        assertEquals(WorkspaceCardDetails(false, "079 123 45 67", ""), workspaceCardDetails(" ", "079 123 45 67", false))
        assertEquals(WorkspaceCardDetails(false, "", ""), workspaceCardDetails("pas de téléphone", "", false))
        assertTrue(workspaceCardDetails("", "", false).isEmpty)
    }
}
