package com.eventmanager.app.photobooth.share

import com.eventmanager.app.email.MimeEmailBuilder
import com.eventmanager.app.email.SiteMailOutcome
import com.eventmanager.app.email.SiteMailResult
import com.eventmanager.app.photobooth.PhotoBoothSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex

/** [REJECTED_ADDRESS]: the server refused the address; [FAILED]: anything else that went wrong. */
enum class LinkMailResult { SENT, INVALID_ADDRESS, REJECTED_ADDRESS, LIMIT_REACHED, FAILED, UNAVAILABLE }

/** Subject and both parts of the message, in the app's language. */
data class LinkMailTexts(val subject: String, val plain: String, val html: String)

/** The sentences of the message, already in the app's language. [until] is the whole line with the end time. */
data class LinkMailStrings(val subject: String, val intro: String, val until: String, val kept: String)

/** The plain part carries the link as text, the HTML part as a link; everything put into the HTML is escaped. */
fun buildLinkMailTexts(strings: LinkMailStrings, url: String): LinkMailTexts {
    val plain = listOf(strings.intro, url, strings.until, strings.kept).joinToString("\r\n\r\n")
    val link = escapeHtml(url)
    val html = """<!DOCTYPE html>
<html><body style="margin:0;padding:24px;font-family:Arial,Helvetica,sans-serif;font-size:16px;line-height:1.5;color:#1f2937;">
<p style="margin:0 0 16px 0;">${escapeHtml(strings.intro)}</p>
<p style="margin:0 0 16px 0;"><a href="$link" style="color:#e11d48;">$link</a></p>
<p style="margin:0 0 16px 0;"><strong>${escapeHtml(strings.until)}</strong></p>
<p style="margin:0;color:#64748b;font-size:14px;">${escapeHtml(strings.kept)}</p>
</body></html>"""
    return LinkMailTexts(strings.subject, plain, html)
}

private fun escapeHtml(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

private const val MAX_ADDRESS_LENGTH = 254
private const val FORBIDDEN_IN_ADDRESS = "<>,;\""

/**
 * A cheap check that an address is worth sending to, and safe to put into a mail header: one `@`, a dotted domain,
 * no space, control character, line break, double quote, angle bracket, comma or semicolon. The mail server has the last word.
 */
fun isPlausibleEmail(value: String): Boolean {
    val v = value.trim()
    if (v.isEmpty() || v.length > MAX_ADDRESS_LENGTH) return false
    if (v.any { it.isWhitespace() || it.isISOControl() || it in FORBIDDEN_IN_ADDRESS }) return false
    if (v.count { it == '@' } != 1) return false
    val (local, domain) = v.split('@')
    if (local.isEmpty() || '.' !in domain) return false
    return listOf(local, domain).none { it.startsWith('.') || it.endsWith('.') || ".." in it }
}

/**
 * The e-mails one device may send in an hour, booth and admin page together: a person left alone at a tablet
 * cannot turn the association's mailbox into a sender of links to any address. In memory only.
 */
class LinkMailHourlyCap(
    private val limit: Int = DEFAULT_LIMIT,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val sent = ArrayDeque<Long>()

    /** Takes a slot when one is free in the last hour. */
    @Synchronized
    fun tryTake(): Boolean {
        val at = now()
        while (sent.isNotEmpty() && at - sent.first() >= HOUR_MS) sent.removeFirst()
        if (sent.size >= limit) return false
        sent.addLast(at)
        return true
    }

    /** Gives back the last slot taken: the message surely did not leave. */
    @Synchronized
    fun giveBack() {
        if (sent.isNotEmpty()) sent.removeLast()
    }

    companion object {
        const val DEFAULT_LIMIT = 20
        private const val HOUR_MS = 3_600_000L

        /** The one cap of this device. */
        val DEVICE = LinkMailHourlyCap()
    }
}

/**
 * Sends the link of the shared photos to an address the group types. The address goes to [send] and nowhere else:
 * not into the session (which only counts), not into a log, not into the result.
 */
class PhotoBoothLinkMail(
    /** `orgs/{org}/portalServer/status` exists: the site's server has run at least once. */
    private val serverHasRun: suspend () -> Boolean,
    private val send: suspend (to: String, mimeFor: (fromName: String) -> String) -> SiteMailOutcome,
    private val texts: (url: String, expiresAtMillis: Long) -> LinkMailTexts,
    /** Outlives the screen and the session: a send that has begun always runs to its end (and cleans up after itself). */
    private val scope: CoroutineScope,
    private val cap: LinkMailHourlyCap = LinkMailHourlyCap.DEVICE,
) {
    private val busy = Mutex()

    /** False when the status document is missing or cannot be read. */
    suspend fun isAvailable(): Boolean = try {
        serverHasRun()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    suspend fun send(session: PhotoBoothSession, epoch: Int, to: String, url: String, expiresAtMillis: Long): LinkMailResult {
        // The group has left: nothing is sent.
        if (epoch != session.epoch) return LinkMailResult.FAILED
        if (session.emailsSent >= PhotoBoothShare.MAX_EMAILS_PER_SESSION) return LinkMailResult.LIMIT_REACHED
        val recipient = to.trim()
        if (!isPlausibleEmail(recipient)) return LinkMailResult.INVALID_ADDRESS
        // One at a time; the screen already ignores a second tap, this keeps the limit exact whatever calls us.
        if (!busy.tryLock()) return LinkMailResult.FAILED
        if (!cap.tryTake()) {
            busy.unlock()
            return LinkMailResult.LIMIT_REACHED
        }
        // The count is made inside the delivery for the same reason the delivery is detached.
        return deliver(recipient, url, expiresAtMillis) { session.noteEmailSent(epoch) }
    }

    /**
     * Sends a link an administrator created to the address typed on the admin page. No group, so no per-group limit,
     * only the device's hourly one; the address goes the same way as the booth's and is kept nowhere.
     */
    suspend fun sendForAdmin(to: String, url: String, expiresAtMillis: Long): LinkMailResult {
        val recipient = to.trim()
        if (!isPlausibleEmail(recipient)) return LinkMailResult.INVALID_ADDRESS
        if (!busy.tryLock()) return LinkMailResult.FAILED
        if (!cap.tryTake()) {
            busy.unlock()
            return LinkMailResult.LIMIT_REACHED
        }
        return deliver(recipient, url, expiresAtMillis) { true }
    }

    /**
     * Runs with [busy] held and releases it. Not a child of the caller: when the screen goes away the send still
     * reaches the end of the outbox's own clean-up, so the address is never left in the outbox. [counted] is asked
     * once the server took the message. The slot of the hourly cap is given back when the message surely did not
     * leave; an unanswered one keeps it (it may have gone). A refusal that carries a send failure is the server's
     * own trouble, not the address's.
     */
    private suspend fun deliver(recipient: String, url: String, expiresAtMillis: Long, counted: () -> Boolean): LinkMailResult =
        scope.async {
            var left = false
            try {
                val message = texts(url, expiresAtMillis)
                val outcome = send(recipient) {
                    MimeEmailBuilder.buildMultipartRelatedEmail(recipient, message.subject, message.plain, message.html, emptyList())
                }
                left = outcome.result == SiteMailResult.Sent || outcome.result == SiteMailResult.NoAnswer
                when (outcome.result) {
                    SiteMailResult.Sent -> if (counted()) LinkMailResult.SENT else LinkMailResult.FAILED
                    SiteMailResult.Unavailable -> LinkMailResult.UNAVAILABLE
                    SiteMailResult.Rejected ->
                        if (outcome.failure.isEmpty()) LinkMailResult.REJECTED_ADDRESS else LinkMailResult.FAILED
                    SiteMailResult.NoAnswer, SiteMailResult.TooLarge, SiteMailResult.RateLimited -> LinkMailResult.FAILED
                }
            } finally {
                if (!left) cap.giveBack()
                busy.unlock()
            }
        }.await()
}
