package com.eventmanager.app.email

/**
 * The texts of the mail that carries an account-creation link, in the app's language. Each `%1$s` is filled in:
 * [subject] and [body] with the association, [greetingNamed] with the first name, [validity] with the last day.
 */
data class SignupMailTexts(
    val subject: String,
    val greetingNamed: String,
    val greeting: String,
    val body: String,
    val validity: String,
    val closing: String,
)

/** How the mail of a link ended. UNAVAILABLE: this device has neither Gmail nor the site's relay. */
enum class FormMailResult { SENT, FAILED, UNAVAILABLE }

/** The plain-text mail of an account-creation link. Nothing of it is ever logged. */
object SignupFormMail {
    private const val SLOT = "%1\$s"

    /** One line: every line break or other control character becomes a space, so no value can add a line or a header. */
    private fun oneLine(value: String): String =
        value.map { if (it.isISOControl() || it == '\u2028' || it == '\u2029') ' ' else it }
            .joinToString("")
            .replace(Regex(" {2,}"), " ")
            .trim()

    private fun fill(template: String, value: String): String = oneLine(template.replace(SLOT, oneLine(value)))

    fun subject(texts: SignupMailTexts, association: String): String = fill(texts.subject, association)

    /** Greeting, the link on its own line, its validity, and the association as signature. */
    fun plainText(texts: SignupMailTexts, firstName: String, association: String, link: String, validUntil: String): String {
        val name = oneLine(firstName)
        val greeting = if (name.isEmpty()) oneLine(texts.greeting) else fill(texts.greetingNamed, name)
        val signature = oneLine(association)
        return buildList {
            add(greeting)
            add("")
            add(fill(texts.body, association))
            add(oneLine(link))
            add("")
            add(fill(texts.validity, validUntil))
            add("")
            add(oneLine(texts.closing))
            if (signature.isNotEmpty()) add(signature)
        }.joinToString("\n")
    }

    /** [plainText] for a client that only sends HTML: escaped, one `<br>` per line break, no link markup. */
    fun html(plainText: String): String =
        plainText.lines().joinToString("<br>\n") { line ->
            line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
        }
}
