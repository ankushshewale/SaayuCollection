package com.saayu.collection.domain

/**
 * WhatsApp text styles: *bold*, _italic_, ~strikethrough~, ```monospace```, plus line starts
 * "- " (bullet), "1. " (numbered) and "> " (quote). Notes are stored with these markers so they
 * look right when shared, and this object edits and reads them.
 */
object WhatsAppMarkup {
    enum class Kind { BOLD, ITALIC, STRIKE, MONO }
    data class Span(val start: Int, val end: Int, val kind: Kind)
    class Parsed(val text: String, val spans: List<Span>)

    /** Text after an edit, with the selection to show. */
    data class Edit(val text: String, val selStart: Int, val selEnd: Int)

    enum class LinePrefix { BULLET, NUMBER, QUOTE }

    const val BOLD = "*"
    const val ITALIC = "_"
    const val STRIKE = "~"
    const val MONO = "```"

    // ---- editing ----

    /** Wraps the selection in [marker], or removes the marker if it is already there. */
    fun toggleInline(text: String, start: Int, end: Int, marker: String): Edit {
        var s = start.coerceIn(0, text.length)
        var e = end.coerceIn(s, text.length)
        val len = marker.length
        if (s == e) {
            return Edit(text.substring(0, s) + marker + marker + text.substring(e), s + len, s + len)
        }
        // Leave spaces outside the markers: WhatsApp ignores "* bold*".
        while (s < e && text[s].isWhitespace()) s++
        while (e > s && text[e - 1].isWhitespace()) e--
        if (s == e) return Edit(text, start, end)
        val sel = text.substring(s, e)

        if (sel.length >= 2 * len && sel.startsWith(marker) && sel.endsWith(marker)) {
            val inner = sel.substring(len, sel.length - len)
            return Edit(text.substring(0, s) + inner + text.substring(e), s, s + inner.length)
        }
        if (s >= len && text.startsWith(marker, s - len) && text.startsWith(marker, e)) {
            return Edit(text.substring(0, s - len) + sel + text.substring(e + len), s - len, s - len + sel.length)
        }
        val wrapped = if (marker == MONO) marker + sel + marker else sel.split("\n").joinToString("\n") { wrapLine(it, marker) }
        return Edit(text.substring(0, s) + wrapped + text.substring(e), s, s + wrapped.length)
    }

    private fun wrapLine(line: String, marker: String): String {
        if (line.isBlank()) return line
        val lead = line.takeWhile { it.isWhitespace() }
        val trail = line.takeLastWhile { it.isWhitespace() }
        return lead + marker + line.trim() + marker + trail
    }

    private val bulletRegex = Regex("""^(- |\* )""")
    private val numberRegex = Regex("""^\d+\. """)
    private const val QUOTE_PREFIX = "> "

    private fun prefixOf(line: String, kind: LinePrefix): String? = when (kind) {
        LinePrefix.BULLET -> bulletRegex.find(line)?.value
        LinePrefix.NUMBER -> numberRegex.find(line)?.value
        LinePrefix.QUOTE -> if (line.startsWith(QUOTE_PREFIX)) QUOTE_PREFIX else null
    }

    /** Adds the list or quote start to every line touched by the selection, or removes it if all have it. */
    fun toggleLinePrefix(text: String, start: Int, end: Int, kind: LinePrefix): Edit {
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(s, text.length)
        val blockStart = text.lastIndexOf('\n', s - 1) + 1
        val lookFrom = if (e > s && text[e - 1] == '\n') e - 1 else e
        val nl = text.indexOf('\n', lookFrom)
        val blockEnd = if (nl == -1) text.length else nl
        val lines = text.substring(blockStart, blockEnd).split("\n")
        val filled = lines.filter { it.isNotBlank() }
        val allHave = filled.isNotEmpty() && filled.all { prefixOf(it, kind) != null }
        var number = 1
        val changed = lines.map { line ->
            when {
                line.isBlank() && !(lines.size == 1) -> line
                allHave -> line.removePrefix(prefixOf(line, kind) ?: "")
                else -> {
                    // Another list or quote start on the line is replaced.
                    val bare = LinePrefix.entries.firstNotNullOfOrNull { prefixOf(line, it) }?.let { line.removePrefix(it) } ?: line
                    when (kind) {
                        LinePrefix.BULLET -> "- $bare"
                        LinePrefix.NUMBER -> "${number++}. $bare"
                        LinePrefix.QUOTE -> QUOTE_PREFIX + bare
                    }
                }
            }
        }
        val replaced = changed.joinToString("\n")
        val newText = text.substring(0, blockStart) + replaced + text.substring(blockEnd)
        return Edit(newText, blockStart + (if (lines.size == 1) replaced.length else 0), blockStart + replaced.length)
    }

    // ---- reading ----

    private val markers = mapOf('*' to Kind.BOLD, '_' to Kind.ITALIC, '~' to Kind.STRIKE, '`' to Kind.MONO)

    /** Removes the markers and reports which parts of the remaining text are styled. */
    fun parse(src: String): Parsed {
        val sb = StringBuilder()
        val spans = mutableListOf<Span>()
        parseInto(src, sb, spans, atStart = true)
        return Parsed(sb.toString(), spans)
    }

    private fun parseInto(src: String, sb: StringBuilder, spans: MutableList<Span>, atStart: Boolean) {
        var i = 0
        while (i < src.length) {
            val ch = src[i]
            val kind = markers[ch]
            val prevOk = if (i == 0) atStart || true else !src[i - 1].isLetterOrDigit()
            if (kind != null && prevOk) {
                val triple = ch == '`' && src.startsWith("```", i)
                val marker = if (triple) "```" else ch.toString()
                val close = findClose(src, i + marker.length, marker)
                if (close != -1) {
                    val inner = src.substring(i + marker.length, close)
                    val spanStart = sb.length
                    if (kind == Kind.MONO) sb.append(inner) else parseInto(inner, sb, spans, atStart = true)
                    spans += Span(spanStart, sb.length, kind)
                    i = close + marker.length
                    continue
                }
            }
            sb.append(ch)
            i++
        }
    }

    private fun findClose(src: String, from: Int, marker: String): Int {
        if (from >= src.length || src[from].isWhitespace() || src.startsWith(marker, from)) return -1
        var j = from + 1
        while (j < src.length) {
            if (marker.length == 1 && src[j] == '\n') return -1
            if (src.startsWith(marker, j) && !src[j - 1].isWhitespace()) {
                val after = j + marker.length
                if (after >= src.length || !src[after].isLetterOrDigit()) return j
            }
            j++
        }
        return -1
    }
}
