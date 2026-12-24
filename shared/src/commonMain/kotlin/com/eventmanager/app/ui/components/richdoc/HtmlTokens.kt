package com.eventmanager.app.ui.components.richdoc

/** One element of the tolerant HTML tree. Children are [HtmlNode]s or decoded text [String]s. */
internal class HtmlNode(val name: String, val attrs: Map<String, String>) {
    val children = ArrayList<Any>()
    val css: Map<String, String> by lazy { HtmlTokens.declarations(attrs["style"]) }

    fun elements(): List<HtmlNode> = children.filterIsInstance<HtmlNode>()
}

/** The parsed tree, plus the text of the page's `<style>` blocks (Word keeps its body size there). */
internal class HtmlDocument(val root: HtmlNode, val styleCss: String)

/**
 * A forgiving HTML reader for clipboard content: Word (unquoted attributes, `o:p`, conditional
 * comments), Google Docs, LibreOffice and browsers. It never throws: unknown closing tags are
 * ignored, open elements close at the end, and the common implied closes (`p`, `li`, `td`, `tr`)
 * are applied.
 */
internal object HtmlTokens {
    private val styleBlock = Regex("""<style\b[^>]*>(.*?)</style\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val rawBlocks = Regex(
        """<(script|noscript|template|textarea|title|xml)\b[^>]*>.*?</\1\s*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val comments = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
    private val declarationsAndPi = Regex("""<![^>]*>|<\?[^>]*>""")
    private val tagRegex = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9:_.-]*)((?:"[^"]*"|'[^']*'|[^>"'])*?)(/?)>""")
    private val attrRegex = Regex("""([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*(?:=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+)))?""")

    private val voidTags = setOf("br", "img", "hr", "meta", "link", "col", "input", "wbr", "area", "base", "source", "param", "embed")
    private val listBoundary = setOf("ul", "ol", "table", "td", "th")
    private val paragraphBoundary = setOf("table", "td", "th", "li", "div", "ul", "ol", "blockquote", "body")
    private val paragraphTags = setOf("p", "h1", "h2", "h3", "h4", "h5", "h6")

    fun parse(html: String): HtmlDocument {
        val css = StringBuilder()
        styleBlock.findAll(html).forEach { css.append(it.groupValues[1]).append('\n') }
        val cleaned = html
            .replace(styleBlock, "")
            .replace(comments, "")
            .replace(rawBlocks, "")
            .replace(declarationsAndPi, "")
        val root = HtmlNode("#root", emptyMap())
        val stack = arrayListOf(root)
        var pos = 0
        for (m in tagRegex.findAll(cleaned)) {
            if (m.range.first > pos) addText(stack.last(), cleaned.substring(pos, m.range.first))
            pos = m.range.last + 1
            val closing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()
            if (closing) {
                // A stray </p> or </li> must not close the table or list around it.
                val boundary = when (name) {
                    in paragraphTags -> paragraphBoundary
                    "li" -> listBoundary
                    else -> emptySet()
                }
                var at = -1
                for (i in stack.indices.reversed()) {
                    if (stack[i].name == name) { at = i; break }
                    if (stack[i].name in boundary) break
                }
                if (at > 0) while (stack.size > at) stack.removeAt(stack.lastIndex)
                continue
            }
            impliedClose(stack, name)
            val node = HtmlNode(name, attrs(m.groupValues[3]))
            stack.last().children += node
            if (m.groupValues[4] != "/" && name !in voidTags) stack += node
        }
        if (pos < cleaned.length) addText(stack.last(), cleaned.substring(pos))
        return HtmlDocument(root, css.toString())
    }

    private fun addText(parent: HtmlNode, raw: String) {
        if (raw.isEmpty()) return
        parent.children += unescape(raw)
    }

    /** Closes the element a new one implicitly ends: a `p` before a block, the previous `li`, cell or row. */
    private fun impliedClose(stack: ArrayList<HtmlNode>, name: String) {
        fun popTo(target: Set<String>, boundary: Set<String>) {
            for (i in stack.indices.reversed()) {
                val n = stack[i].name
                if (n in boundary) return
                if (n in target) {
                    while (stack.size > i) stack.removeAt(stack.lastIndex)
                    return
                }
            }
        }
        when (name) {
            in paragraphTags, "ul", "ol", "table", "div", "blockquote" -> popTo(paragraphTags, paragraphBoundary)
            "li" -> popTo(setOf("li"), listBoundary)
            "td", "th" -> popTo(setOf("td", "th"), setOf("table", "tr"))
            "tr" -> popTo(setOf("tr"), setOf("table"))
        }
    }

    private fun attrs(raw: String): Map<String, String> =
        attrRegex.findAll(raw).associate { m ->
            m.groupValues[1].lowercase() to unescape(m.groups[2]?.value ?: m.groups[3]?.value ?: m.groups[4]?.value ?: "")
        }

    /** CSS declarations of a `style` attribute: lowercase property names, trimmed values. */
    fun declarations(style: String?): Map<String, String> {
        if (style.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (part in style.split(';')) {
            val i = part.indexOf(':')
            if (i <= 0) continue
            out[part.substring(0, i).trim().lowercase()] = part.substring(i + 1).trim()
        }
        return out
    }

    fun unescape(s: String): String {
        if ('&' !in s) return s
        return Regex("""&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);""").replace(s) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") || e.startsWith("#X") -> e.substring(2).toIntOrNull(16)?.let(::codePoint) ?: m.value
                e.startsWith("#") -> e.substring(1).toIntOrNull()?.let(::codePoint) ?: m.value
                else -> NAMED_ENTITIES[e] ?: m.value
            }
        }
    }

    private val NAMED_ENTITIES: Map<String, String> = buildMap {
        put("amp", "&"); put("lt", "<"); put("gt", ">"); put("quot", "\""); put("apos", "'")
        put("lsquo", "\u2018"); put("rsquo", "\u2019"); put("ldquo", "\u201C"); put("rdquo", "\u201D")
        put("sbquo", "\u201A"); put("bdquo", "\u201E"); put("ndash", "\u2013"); put("mdash", "\u2014")
        put("hellip", "\u2026"); put("bull", "\u2022"); put("euro", "\u20AC"); put("OElig", "\u0152")
        put("oelig", "\u0153"); put("trade", "\u2122"); put("thinsp", "\u2009"); put("ensp", "\u2002")
        put("emsp", "\u2003"); put("zwj", "\u200D"); put("zwnj", "\u200C"); put("lsaquo", "\u2039"); put("rsaquo", "\u203A")
        val latin1 = ("nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn " +
            "sup2 sup3 acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave Aacute Acirc " +
            "Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml ETH Ntilde Ograve Oacute " +
            "Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig agrave aacute acirc atilde auml " +
            "aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml eth ntilde ograve oacute ocirc otilde " +
            "ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml").split(" ")
        latin1.forEachIndexed { index, name -> put(name, (160 + index).toChar().toString()) }
    }

    private fun codePoint(cp: Int): String = when {
        cp <= 0 || cp > 0x10FFFF -> ""
        cp < 0x10000 -> cp.toChar().toString()
        else -> {
            val v = cp - 0x10000
            charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
        }
    }
}
