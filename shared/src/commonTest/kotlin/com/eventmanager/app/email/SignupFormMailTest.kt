package com.eventmanager.app.email

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SignupFormMailTest {
    private val texts = SignupMailTexts(
        subject = "%1\$s : crée ton compte bénévole",
        greetingNamed = "Bonjour %1\$s,",
        greeting = "Bonjour,",
        body = "Voici le lien pour créer ton compte bénévole chez %1\$s :",
        validity = "Il marche jusqu'au %1\$s et ne sert qu'une fois.",
        closing = "À bientôt,",
    )
    private val link = "https://site.example/s/org-a/form-1"

    @Test
    fun theMailNamesTheAssociationAndCarriesTheLinkOnItsOwnLine() {
        val text = SignupFormMail.plainText(texts, "Léa", "Les Hiboux", link, "27 décembre 2026")

        assertEquals(
            listOf(
                "Bonjour Léa,",
                "",
                "Voici le lien pour créer ton compte bénévole chez Les Hiboux :",
                link,
                "",
                "Il marche jusqu'au 27 décembre 2026 et ne sert qu'une fois.",
                "",
                "À bientôt,",
                "Les Hiboux",
            ),
            text.lines(),
        )
        assertEquals("Les Hiboux : crée ton compte bénévole", SignupFormMail.subject(texts, "Les Hiboux"))
    }

    @Test
    fun withoutAFirstNameTheGreetingIsPlain() {
        for (name in listOf("", "   ", "\n")) {
            val text = SignupFormMail.plainText(texts, name, "Les Hiboux", link, "27 décembre 2026")
            assertEquals("Bonjour,", text.lines().first(), "'$name'")
        }
    }

    @Test
    fun aLineBreakInANameCannotAddAHeader() {
        val subject = SignupFormMail.subject(texts, "Hiboux\r\nBcc: spy@example.org")
        assertFalse(subject.contains('\r') || subject.contains('\n'))
        assertEquals("Hiboux Bcc: spy@example.org : crée ton compte bénévole", subject)

        val text = SignupFormMail.plainText(texts, "Léa\r\nBcc: spy@example.org", "Les\nHiboux", link, "27\ndécembre")
        val lines = text.lines()
        assertEquals("Bonjour Léa Bcc: spy@example.org,", lines.first())
        assertTrue(lines.none { it.startsWith("Bcc:") })
        assertTrue("Voici le lien pour créer ton compte bénévole chez Les Hiboux :" in lines)
        assertTrue("Il marche jusqu'au 27 décembre et ne sert qu'une fois." in lines)
        assertEquals("Les Hiboux", lines.last())
    }

    @Test
    fun markupInANameIsEscapedInTheHtmlPart() {
        val text = SignupFormMail.plainText(texts, "<b>&\"", "Les Hiboux", link, "27 décembre 2026")
        val html = SignupFormMail.html(text)

        assertTrue(html.startsWith("Bonjour &lt;b&gt;&amp;&quot;,<br>"), html)
        assertFalse(html.contains("<b>"))
        assertTrue(html.contains(link))
    }
}
