package com.eventmanager.app.setup

/**
 * Reads a failed `firebase deploy` for one case only: every function deployed except that the Intégration reception
 * link `onboardingHook` could not be made public (an organisation policy, such as domain restricted sharing refusing
 * `allUsers`, or a role missing for whoever deploys). firebase-tools 15.x then creates the function, fails its "set invoker" step, prints the two lists
 * below, throws "There was an error deploying functions" (exit 2) and skips the releases that come after functions,
 * hosting included. Anything else in the output (another function, an aborted delete, another error) is not this
 * case, so a real deploy failure is never hidden.
 */
object HookDeployRefusal {
    const val FUNCTION_ID = "onboardingHook"
    private const val ERRORS_HEADER = "Functions deploy had errors with the following functions:"
    private const val INVOKER_HEADER = "Unable to set the invoker for the IAM policy on the following functions:"
    private const val FINAL_ERROR = "Error: There was an error deploying functions"
    private const val NOT_DELETED = "were not deleted"
    private val ANSI = Regex("\u001B\\[[0-9;]*m")
    private val HOOK_LABEL = Regex("^(?:[a-z0-9_-]+:)?$FUNCTION_ID\\([a-z0-9-]+\\)$")

    /** True only when the output says that the reception link's invoker, and nothing else, failed. */
    fun onlyHookInvokerRefused(lines: List<String>): Boolean {
        val clean = lines.map { it.replace(ANSI, "").trimEnd() }
        if (clean.none { it.trim() == FINAL_ERROR }) return false
        if (clean.any { NOT_DELETED in it }) return false
        // Every error line is the final one: no other target or step failed.
        if (clean.any { it.trim().startsWith("Error:") && it.trim() != FINAL_ERROR }) return false
        val errored = listAfter(clean, ERRORS_HEADER) ?: return false
        val invoker = listAfter(clean, INVOKER_HEADER) ?: return false
        if (errored.isEmpty() || errored.any { !HOOK_LABEL.matches(it) }) return false
        return invoker.toSet() == errored.toSet()
    }

    /** The indented labels printed under [header] (once), null when the header is missing or printed twice. */
    private fun listAfter(lines: List<String>, header: String): List<String>? {
        val at = lines.indices.filter { lines[it].trim() == header }
        if (at.size != 1) return null
        return lines.drop(at.single() + 1)
            .takeWhile { it.isNotEmpty() && it.first().isWhitespace() && it.isNotBlank() }
            .map { it.trim() }
    }
}
