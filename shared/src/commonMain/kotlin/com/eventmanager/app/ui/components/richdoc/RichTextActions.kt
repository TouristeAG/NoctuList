package com.eventmanager.app.ui.components.richdoc

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoLinks
import com.mohamedrejeb.richeditor.model.RichTextState
import kotlin.math.roundToInt

/** Paragraph styles of the toolbar: a size, and bold for the headings. */
enum class InfoStyle(val px: Int, val bold: Boolean) {
    TITLE(28, true),
    SUBTITLE(20, true),
    BODY(16, false),
    SMALL(12, false),
}

/** What the toolbar and the shortcuts do to the editor that has the focus. */
object RichTextActions {
    /** Colours offered by the toolbar; all stay readable on light and dark backgrounds. */
    val PALETTE = listOf("#d33d1b", "#c62828", "#ef6c00", "#2e7d32", "#00838f", "#1565c0", "#6a1b9a", "#ad1457")

    private val bold = SpanStyle(fontWeight = FontWeight.Bold)
    private val italic = SpanStyle(fontStyle = FontStyle.Italic)
    private val underline = SpanStyle(textDecoration = TextDecoration.Underline)
    private val strike = SpanStyle(textDecoration = TextDecoration.LineThrough)

    fun isBold(state: RichTextState) = (state.currentSpanStyle.fontWeight?.weight ?: 400) >= 600
    fun isItalic(state: RichTextState) = state.currentSpanStyle.fontStyle == FontStyle.Italic
    fun isUnderline(state: RichTextState) = state.currentSpanStyle.textDecoration?.contains(TextDecoration.Underline) == true
    fun isStrike(state: RichTextState) = state.currentSpanStyle.textDecoration?.contains(TextDecoration.LineThrough) == true

    fun toggleBold(state: RichTextState) = state.toggleSpanStyle(bold)
    fun toggleItalic(state: RichTextState) = state.toggleSpanStyle(italic)
    fun toggleUnderline(state: RichTextState) = state.toggleSpanStyle(underline)
    fun toggleStrike(state: RichTextState) = state.toggleSpanStyle(strike)

    fun size(state: RichTextState): Int =
        state.currentSpanStyle.fontSize.takeIf { it.isSpecified }?.value?.roundToInt() ?: RichPaste.BODY_PX

    /** On the selection, or on what is typed next when nothing is selected. */
    fun setSize(state: RichTextState, px: Int) = state.addSpanStyle(SpanStyle(fontSize = px.sp))

    fun style(state: RichTextState): InfoStyle? {
        val size = size(state)
        val isBold = isBold(state)
        return InfoStyle.entries.firstOrNull { it.px == size && (it.bold == isBold || it == InfoStyle.SMALL) }
    }

    /** A style covers whole paragraphs: every paragraph the selection touches gets it. */
    fun setStyle(state: RichTextState, style: InfoStyle) {
        val selection = state.selection
        val range = paragraphRange(state)
        fun apply() {
            state.addSpanStyle(SpanStyle(fontSize = style.px.sp))
            if (style.bold) state.addSpanStyle(bold) else state.removeSpanStyle(bold)
        }
        if (range != null && range.max > range.min) {
            state.selection = range
            apply()
            state.selection = selection
        } else {
            apply()
        }
    }

    /** From the start of the first paragraph the selection touches to the end of the last one. */
    private fun paragraphRange(state: RichTextState): TextRange? {
        val selection = state.selection
        val length = state.annotatedString.text.length
        // Each range covers one paragraph and the separator after it (none after the last one).
        val touched = state.annotatedString.paragraphStyles.filter {
            it.start <= selection.max && (selection.min < it.end || it.end == length) &&
                !(selection.max == it.start && !selection.collapsed && it.start > selection.min)
        }
        val start = touched.minOfOrNull { it.start } ?: return null
        val last = touched.maxBy { it.end }
        val end = if (last.end < length) last.end - 1 else last.end
        return TextRange(start, end)
    }

    fun color(state: RichTextState): String? =
        state.currentSpanStyle.color.takeIf { it.isSpecified }?.let(::hex)

    /** Null goes back to the default text colour. */
    fun setColor(state: RichTextState, hex: String?) {
        if (hex == null) {
            state.removeSpanStyle(SpanStyle(color = Color.Black))
        } else {
            parse(hex)?.let { state.addSpanStyle(SpanStyle(color = it)) }
        }
    }

    fun hex(color: Color): String = "#" + (color.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

    fun parse(hex: String): Color? {
        val value = hex.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16) ?: return null
        return Color(0xFF000000 or value)
    }

    fun align(state: RichTextState): InfoAlign = when (state.currentParagraphStyle.textAlign) {
        TextAlign.Center -> InfoAlign.C
        TextAlign.Right, TextAlign.End -> InfoAlign.R
        TextAlign.Justify -> InfoAlign.J
        else -> InfoAlign.L
    }

    fun setAlign(state: RichTextState, align: InfoAlign) {
        val textAlign = when (align) {
            InfoAlign.L -> TextAlign.Left
            InfoAlign.C -> TextAlign.Center
            InfoAlign.R -> TextAlign.Right
            InfoAlign.J -> TextAlign.Justify
        }
        state.addParagraphStyle(ParagraphStyle(textAlign = textAlign))
    }

    fun toggleBullets(state: RichTextState) = state.toggleUnorderedList()
    fun toggleNumbered(state: RichTextState) = state.toggleOrderedList()

    /**
     * What the person typed, as a link the portal accepts: "noctuliste.ch" becomes https, an
     * e-mail address becomes mailto. Null when it cannot be a link.
     */
    fun normalizeUrl(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val withScheme = when {
            Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(text) -> text
            '@' in text && ' ' !in text && '/' !in text -> "mailto:$text"
            Regex("^\\+?[0-9 ().-]{6,}$").matches(text) -> "tel:$text"
            else -> "https://$text"
        }
        return InfoLinks.safe(withScheme)
    }

    /** On a link: changes its address. With a selection: links it. Else inserts [text] as a link. */
    fun setLink(state: RichTextState, text: String, url: String) {
        when {
            state.isLink -> state.updateLink(url)
            !state.selection.collapsed -> state.addLinkToSelection(url)
            else -> state.addLink(text.ifBlank { url.substringAfter(':').removePrefix("//") }, url)
        }
    }

    fun removeLink(state: RichTextState) = state.removeLink()
}
