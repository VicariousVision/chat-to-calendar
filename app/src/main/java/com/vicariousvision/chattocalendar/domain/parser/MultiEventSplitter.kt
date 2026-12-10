package com.vicariousvision.chattocalendar.domain.parser

import java.time.LocalDateTime

/**
 * Splits a message that lists several events ("Mon 9am standup, Wed 2pm review") into one
 * piece of text per event. Most messages hold one event and come back as a single piece.
 *
 * The text is cut at new lines, ";", "•" and "," (not inside numbers). Then pieces are
 * joined back while they still describe the same event:
 * - a piece with no date or time belongs to the event before it (or to a header),
 * - a time joins a date that has no time yet, and the other way round,
 * - "Saturday, 14 December" joins (a weekday followed by its explicit date).
 * A new event starts when a piece brings a date or time the current event already has.
 */
class MultiEventSplitter(private val rules: RuleBasedDateTimeParser) {

    /** One event's text, plus any heading lines before the first event (e.g. "Schedule:"). */
    data class Split(val events: List<String>, val header: String?)

    private val separator = Regex("""\n+|;|•|·|,(?!\d)""")

    private class Group(var start: Int, var end: Int, var hasDate: Boolean, var hasTime: Boolean, var kind: DateKind?) {
        val anchored get() = hasDate || hasTime
    }

    fun split(text: String, now: LocalDateTime): Split {
        val pieces = pieces(text)
        if (pieces.size < 2) return Split(listOf(text), null)

        val groups = mutableListOf<Group>()
        for (range in pieces) {
            val m = rules.parse(text.substring(range), now)
            val hasDate = m.dateKind != null
            val hasTime = m.hasTime
            val cur = groups.lastOrNull()
            val startsNew = cur != null && cur.anchored && when {
                !hasDate && !hasTime -> false
                cur.hasDate && cur.hasTime -> true
                cur.hasTime && !cur.hasDate -> hasTime
                // current has a date but no time
                hasDate && cur.kind == DateKind.WEEKDAY && m.dateKind == DateKind.EXPLICIT && !cur.hasTime -> false
                else -> hasDate
            }
            if (cur == null || startsNew) {
                groups += Group(range.first, range.last, hasDate, hasTime, m.dateKind)
            } else {
                cur.end = range.last
                cur.hasDate = cur.hasDate || hasDate
                cur.hasTime = cur.hasTime || hasTime
                if (cur.kind == null || m.dateKind == DateKind.EXPLICIT) cur.kind = m.dateKind ?: cur.kind
            }
        }

        val anchored = groups.filter { it.anchored }
        if (anchored.size < 2) return Split(listOf(text), null)

        // Lines before the first date belong to a header, not to the first event.
        var header: String? = null
        val first = groups.first()
        if (first.anchored) {
            val firstAnchor = pieces.first { p -> p.first >= first.start && rules.parse(text.substring(p), now).let { it.dateKind != null || it.hasTime } }
            if (firstAnchor.first > first.start) {
                header = text.substring(first.start, firstAnchor.first).trim().trimEnd(',', ';', ':').ifBlank { null }
                first.start = firstAnchor.first
            }
        } else {
            header = text.substring(first.start, first.end + 1).trim().trimEnd(':').ifBlank { null }
        }
        return Split(anchored.map { text.substring(it.start, it.end + 1).trim() }, header)
    }

    /** Non-blank ranges between separators. */
    private fun pieces(text: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var from = 0
        fun add(until: Int) {
            val s = text.substring(from, until)
            if (s.isNotBlank()) {
                val lead = s.indexOfFirst { !it.isWhitespace() }
                val trail = s.indexOfLast { !it.isWhitespace() }
                out += (from + lead)..(from + trail)
            }
        }
        separator.findAll(text).forEach { m -> add(m.range.first); from = m.range.last + 1 }
        add(text.length)
        return out
    }
}
