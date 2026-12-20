package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.workspace.AddressCheck
import com.eventmanager.app.onboarding.workspace.WorkspaceUserInfo
import com.eventmanager.app.onboarding.workspace.checkWorkspaceAddress
import com.eventmanager.app.onboarding.workspace.proposedWorkspaceAddress
import com.eventmanager.app.onboarding.workspace.welcomeMailText
import com.eventmanager.app.onboarding.workspace.workspaceDone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorkspaceAccountLogicTest {
    @Test
    fun theAddressComesFromTheTemplateOrTheFallback() {
        assertEquals("lea.martin@x.org", proposedWorkspaceAddress("{prénom}.{nom}@x.org", "{p}{nom}@y.org", "Léa", "Martin"))
        assertEquals("lmartin@y.org", proposedWorkspaceAddress(" ", "{p}{nom}@y.org", "Léa", "Martin"))
        assertEquals("", proposedWorkspaceAddress("", "", "Léa", "Martin"))
        assertEquals("", proposedWorkspaceAddress("{prénom}.{nom}@x.org", "", "", "Martin"))
    }

    @Test
    fun addressesAreChecked() {
        assertEquals(AddressCheck.EMPTY, checkWorkspaceAddress(" ", listOf("x.org")))
        assertEquals(AddressCheck.INVALID, checkWorkspaceAddress("lea@", listOf("x.org")))
        assertEquals(AddressCheck.DOMAIN, checkWorkspaceAddress("lea@gmail.com", listOf("x.org")))
        assertEquals(AddressCheck.OK, checkWorkspaceAddress("Lea@X.org", listOf("x.org")))
        assertEquals(AddressCheck.OK, checkWorkspaceAddress("lea@gmail.com", emptyList()))
    }

    @Test
    fun theMailReplacesEachPlaceholder() {
        val text = welcomeMailText(
            "Salut {prénom}, ton adresse {adresse}, mot de passe {mot de passe}, {association}.",
            "default", "Léa", "lea@x.org", "P{adresse}w", "Asso",
        )
        assertEquals("Salut Léa, ton adresse lea@x.org, mot de passe P{adresse}w, Asso.", text)
        assertEquals("Hi Léa {mot de passe}-pw", welcomeMailText("", "Hi {prenom} {mot de passe}-pw", "Léa", "a", "{mot de passe}", "A"))
    }

    @Test
    fun aTextWithoutThePasswordGetsItAppended() {
        val text = welcomeMailText("Bienvenue {prénom}\n", "d", "Léa", "lea@x.org", "Pw-123", "A")
        assertEquals("Bienvenue Léa\n\nlea@x.org\nPw-123", text)
    }

    @Test
    fun doneNeedsALoginAndAChosenPassword() {
        assertTrue(workspaceDone(WorkspaceUserInfo(5L, false)))
        assertFalse(workspaceDone(WorkspaceUserInfo(5L, true)))
        assertFalse(workspaceDone(WorkspaceUserInfo(0L, false)))
        assertFalse(workspaceDone(WorkspaceUserInfo(-1L, false)))
    }
}
