package com.eventmanager.app.setup

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Output shapes from firebase-tools 15.36 (deploy/functions/release/reporter.js and index.js). */
class HookDeployRefusalTest {
    private val esc = "\u001B"

    private fun output(errored: List<String>, invoker: List<String>, extra: List<String> = emptyList()) =
        listOf("i  functions: updating Node.js 22 (2nd Gen) function noctulist:onSignupWritten(europe-west1)...", "") +
            listOf("Functions deploy had errors with the following functions:") + errored.map { "\t$it" } + "" +
            listOf("Unable to set the invoker for the IAM policy on the following functions:") + invoker.map { "\t$it" } +
            listOf("", "Some common causes of this:", "", "- An organization policy that restricts Network Access on your project.") +
            extra + "" + "$esc[1m$esc[31mError:$esc[39m$esc[22m There was an error deploying functions"

    private val hook = "noctulist:onboardingHook(europe-west1)"

    @Test
    fun onlyTheReceptionLinksInvokerIsRecognised() {
        assertTrue(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(hook), listOf(hook))))
        assertTrue(HookDeployRefusal.onlyHookInvokerRefused(output(listOf("onboardingHook(europe-west6)"), listOf("onboardingHook(europe-west6)"))))
    }

    @Test
    fun anyOtherFailureIsNotHidden() {
        val other = "noctulist:onSignupWritten(europe-west1)"
        // Another function failed too, or failed for another reason.
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(hook, other), listOf(hook, other))))
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(hook, other), listOf(hook))))
        // The hook failed, but not (only) on its invoker.
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(hook), emptyList())))
        // Deletes were skipped.
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(hook), listOf(hook),
            listOf("Because there were errors creating or updating functions, the following functions were not deleted", "\tnoctulist:old(europe-west1)"))))
        // Another error line.
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(hook), listOf(hook), listOf("Error: HTTP Error: 403, hosting"))))
        // No final error, or no lists at all.
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(hook), listOf(hook)).dropLast(1)))
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(listOf("Error: There was an error deploying functions")))
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(emptyList()))
        // A function merely named like it.
        val lookalike = "noctulist:onboardingHookOld(europe-west1)"
        assertFalse(HookDeployRefusal.onlyHookInvokerRefused(output(listOf(lookalike), listOf(lookalike))))
    }
}
