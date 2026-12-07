package com.eventmanager.app.photobooth.share

import com.eventmanager.app.email.SiteMailOutcome
import com.eventmanager.app.email.SiteMailResult
import com.eventmanager.app.photobooth.PhotoBoothSession
import com.eventmanager.app.photobooth.SessionPhotoStore
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class PhotoBoothLinkMailTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "pb-mail-test-${System.nanoTime()}")
    private val session = PhotoBoothSession(SessionPhotoStore(dir))
    @AfterTest fun cleanup() { dir.deleteRecursively(); detached.cancel() }

    private class Sent(val to: String, val mime: String, val fromName: String)

    private val sent = mutableListOf<Sent>()
    private var outcome = SiteMailOutcome(SiteMailResult.Sent)
    private var serverRan = true
    private var serverCheckFailure: Throwable? = null
    private var onSend: () -> Unit = {}
    private var clock = 1_000_000L
    private val cap = LinkMailHourlyCap(now = { clock })

    private val strings = LinkMailStrings(
        subject = "Vos photos",
        intro = "Voici le lien :",
        until = "Disponible jusqu'au samedi à 23:41",
        kept = "L'association garde une copie de ces photos.",
    )

    private fun mail() = PhotoBoothLinkMail(
        serverHasRun = { serverCheckFailure?.let { throw it }; serverRan },
        send = { to, mimeFor ->
            onSend()
            sent += Sent(to, mimeFor("Asso"), "Asso")
            outcome
        },
        texts = { url, _ -> buildLinkMailTexts(strings, url) },
        scope = detached,
        cap = cap,
    )

    private val detached = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun send(to: String, url: String = URL, epoch: Int = session.epoch) =
        runBlocking { mail().send(session, epoch, to, url, 5_000L) }

    @Test fun aCancelledScreenDoesNotCancelTheSend() {
        var finished = false
        val started = kotlinx.coroutines.CompletableDeferred<Unit>()
        val slow = PhotoBoothLinkMail(
            serverHasRun = { true },
            send = { to, mimeFor ->
                sent += Sent(to, mimeFor("Asso"), "Asso")
                started.complete(Unit)
                kotlinx.coroutines.delay(300)
                finished = true
                outcome
            },
            texts = { url, _ -> buildLinkMailTexts(strings, url) },
            scope = detached,
            cap = cap,
        )
        runBlocking {
            val caller = launch { slow.send(session, session.epoch, "lea@mail.example", URL, 5_000L) }
            started.await()
            caller.cancel()
            caller.join()
            assertFalse(finished)
            withTimeout(5_000) { while (!finished) delay(20) }
            // The count is made by the detached send, so the limit stays exact.
            withTimeout(5_000) { while (session.emailsSent == 0) delay(20) }
        }
        assertEquals(1, session.emailsSent)
    }

    @Test fun sendsTheLinkAndCountsIt() {
        assertEquals(LinkMailResult.SENT, send("  lea@mail.example "))
        assertEquals(1, session.emailsSent)
        assertEquals(1, sent.size)
        assertEquals("lea@mail.example", sent[0].to)
        assertTrue(sent[0].mime.contains("To: lea@mail.example\r\n"))
    }

    @Test fun refusesAnInvalidAddressWithoutSending() {
        assertEquals(LinkMailResult.INVALID_ADDRESS, send("not an address"))
        assertEquals(LinkMailResult.INVALID_ADDRESS, send("a@b"))
        assertTrue(sent.isEmpty())
        assertEquals(0, session.emailsSent)
    }

    @Test fun stopsAfterThreePerSession() {
        val m = mail()
        repeat(PhotoBoothShare.MAX_EMAILS_PER_SESSION) {
            assertEquals(LinkMailResult.SENT, runBlocking { m.send(session, session.epoch, "a$it@mail.example", URL, 5_000L) })
        }
        assertEquals(LinkMailResult.LIMIT_REACHED, runBlocking { m.send(session, session.epoch, "late@mail.example", URL, 5_000L) })
        assertEquals(3, sent.size)
        assertEquals(3, session.emailsSent)
    }

    @Test fun aNewGroupHasItsOwnThree() {
        repeat(3) { send("a$it@mail.example") }
        session.end()
        assertEquals(0, session.emailsSent)
        assertEquals(LinkMailResult.SENT, send("b@mail.example"))
    }

    @Test fun aFailedSendIsNotCounted() {
        for (result in listOf(SiteMailResult.NoAnswer, SiteMailResult.TooLarge)) {
            outcome = SiteMailOutcome(result, "x")
            assertEquals(LinkMailResult.FAILED, send("lea@mail.example"))
        }
        outcome = SiteMailOutcome(SiteMailResult.Rejected)
        assertEquals(LinkMailResult.REJECTED_ADDRESS, send("lea@mail.example"))
        outcome = SiteMailOutcome(SiteMailResult.Unavailable)
        assertEquals(LinkMailResult.UNAVAILABLE, send("lea@mail.example"))
        assertEquals(0, session.emailsSent)
    }

    @Test fun unavailableWhenTheServerNeverRan() {
        serverRan = false
        assertFalse(runBlocking { mail().isAvailable() })
        serverRan = true
        assertTrue(runBlocking { mail().isAvailable() })
    }

    @Test fun anUnreadableStatusMeansUnavailableButCancellationPropagates() {
        serverCheckFailure = IllegalStateException("offline")
        assertFalse(runBlocking { mail().isAvailable() })
        serverCheckFailure = CancellationException("stop")
        var cancelled = false
        try { runBlocking { mail().isAvailable() } } catch (_: CancellationException) { cancelled = true }
        assertTrue(cancelled)
    }

    @Test fun theMessageCarriesTheLinkAndTheEndTime() {
        send("lea@mail.example")
        val mime = sent.single().mime
        assertTrue(mime.contains("Subject: Vos photos"))
        // Plain part and HTML part both carry the link, the end time and the copy notice.
        assertEquals(3, Regex(Regex.escape(URL)).findAll(mime).count(), "link in the plain part, as href and as text in the html")
        assertTrue(mime.contains("Disponible jusqu'au samedi à 23:41"))
        assertTrue(mime.contains("L'association garde une copie de ces photos."))
        assertTrue(mime.contains("""<a href="$URL""""))
        // No image, no attachment, no tracking.
        assertFalse(mime.contains("image/"))
        assertFalse(mime.contains("Content-Disposition"))
        assertFalse(mime.contains("<img"))
    }

    @Test fun theHtmlEscapesWhatItInterpolates() {
        val hostile = "https://site.example/b/o?a=1&b=\"><script>x</script>"
        val texts = buildLinkMailTexts(strings.copy(until = "until <b>&", intro = "<i>"), hostile)
        assertFalse(texts.html.contains("<script>"))
        assertFalse(texts.html.contains("<b>"))
        assertFalse(texts.html.contains("<i>"))
        assertTrue(texts.html.contains("&amp;b=&quot;&gt;&lt;script&gt;"))
        assertTrue(texts.plain.contains(hostile))
        assertFalse(texts.plain.contains("<a "))
    }

    @Test fun aStaleSessionSendsNothing() {
        val old = session.epoch
        session.end()
        assertEquals(LinkMailResult.FAILED, send("lea@mail.example", epoch = old))
        assertTrue(sent.isEmpty())
        assertEquals(0, session.emailsSent)
    }

    @Test fun aSessionThatEndsDuringTheSendCountsNothing() {
        onSend = { session.end() }
        assertEquals(LinkMailResult.FAILED, send("lea@mail.example"))
        assertEquals(0, session.emailsSent)
    }

    @Test fun staleEpochCannotCountAnEmail() {
        val old = session.epoch
        assertTrue(session.noteEmailSent(old))
        session.end()
        assertFalse(session.noteEmailSent(old))
        assertEquals(0, session.emailsSent)
    }

    @Test fun plausibleEmail() {
        val good = listOf(
            "lea@mail.example", "  lea@mail.example  ", "lea@mail.example\n", "a.b+c@sub.mail.example", "l_ea-1@mail.co", "LEA@MAIL.EXAMPLE", "o'brien@example.org",
            "a@" + "b".repeat(63) + ".c",
        )
        good.forEach { assertTrue(isPlausibleEmail(it), "should accept: $it") }
        val bad = listOf(
            "", "   ", "lea", "lea@", "@mail.example", "lea@mail", "lea@@mail.example", "le@a@mail.example",
            "lea @mail.example", "lea@mail .example", "le a@mail.example", "lea@mail.example x",
            "lea@.mail.example", "lea@mail.example.", ".lea@mail.example", "lea.@mail.example",
            "lea@mail..example", "le..a@mail.example", "lea@mail.",
            "lea\n@mail.example", "lea@mail\n.example", "lea@mail.example\r\nBcc: x@y.example", "lea\t@mail.example",
            "lea\u0000@mail.example", "lea\u007f@mail.example", "lea\u00a0@mail.example",
            "<lea@mail.example>", "lea@mail.example>", "lea,x@mail.example", "lea@mail.example,b@mail.example",
            "lea;x@mail.example", "\"lea\"@mail.example", "lea@mail.example\"",
            "a".repeat(250) + "@b.cd",
        )
        bad.forEach { assertFalse(isPlausibleEmail(it), "should refuse: ${it.replace("\n", "\\n").replace("\r", "\\r")}") }
        // The limit is 254 characters after trimming.
        val atLimit = "a".repeat(254 - "@b.cd".length) + "@b.cd"
        assertEquals(254, atLimit.length)
        assertTrue(isPlausibleEmail(atLimit))
        assertFalse(isPlausibleEmail("a$atLimit"))
    }

    @Test fun anAdminSendNeedsNoSessionAndKeepsNoCount() {
        val result = runBlocking { mail().sendForAdmin(" lea@mail.example ", URL, 5_000L) }
        assertEquals(LinkMailResult.SENT, result)
        assertEquals("lea@mail.example", sent.single().to)
        assertTrue(sent.single().mime.contains(URL))
        assertEquals(0, session.emailsSent)
    }

    @Test fun anAdminSendRefusesABadAddressWithoutSending() {
        assertEquals(LinkMailResult.INVALID_ADDRESS, runBlocking { mail().sendForAdmin("lea@", URL, 5_000L) })
        assertTrue(sent.isEmpty())
    }

    @Test fun anAdminSendReportsTheServerAnswer() {
        outcome = SiteMailOutcome(SiteMailResult.Rejected)
        assertEquals(LinkMailResult.REJECTED_ADDRESS, runBlocking { mail().sendForAdmin("lea@mail.example", URL, 5_000L) })
    }

    @Test fun aServerSendFailureIsNotBlamedOnTheAddress() {
        outcome = SiteMailOutcome(SiteMailResult.Rejected, "smtp:535")
        assertEquals(LinkMailResult.FAILED, send("lea@mail.example"))
        assertEquals(LinkMailResult.FAILED, runBlocking { mail().sendForAdmin("lea@mail.example", URL, 5_000L) })
    }

    @Test fun twentyMailsAnHourPerDeviceBoothAndAdminTogether() {
        repeat(10) { assertEquals(LinkMailResult.SENT, runBlocking { mail().sendForAdmin("lea@mail.example", URL, 5_000L) }) }
        // Groups come and go: the per-group three never stop it, the device's twenty do.
        repeat(10) {
            session.end()
            assertEquals(LinkMailResult.SENT, send("lea@mail.example"))
        }
        session.end()
        assertEquals(LinkMailResult.LIMIT_REACHED, send("lea@mail.example"))
        assertEquals(LinkMailResult.LIMIT_REACHED, runBlocking { mail().sendForAdmin("lea@mail.example", URL, 5_000L) })
        assertEquals(20, sent.size)
        clock += 3_600_000L
        assertEquals(LinkMailResult.SENT, send("lea@mail.example"))
    }

    @Test fun aMailThatSurelyDidNotLeaveDoesNotCountTowardsTheHour() {
        outcome = SiteMailOutcome(SiteMailResult.Unavailable)
        repeat(25) { runBlocking { mail().sendForAdmin("lea@mail.example", URL, 5_000L) } }
        outcome = SiteMailOutcome(SiteMailResult.Sent)
        assertEquals(LinkMailResult.SENT, runBlocking { mail().sendForAdmin("lea@mail.example", URL, 5_000L) })
    }

    private companion object { const val URL = "https://site.example/b/org1/AbCdEf" }
}
