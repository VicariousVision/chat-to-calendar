package com.vicariousvision.chattocalendar.domain.parser

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Result of the no-model parser. [spans] are the character ranges it consumed (for title cleanup). */
data class DateTimeMatch(
    val date: LocalDate?,
    val start: LocalTime?,
    val end: LocalTime?,
    val spans: List<IntRange>,
) {
    val isEmpty get() = date == null && start == null
}

/**
 * Finds a date and time in chat text with plain regular expressions. No model, no network,
 * runs on any phone. This is the fallback when ML Kit is missing or has no model yet.
 *
 * Day-first numeric dates (12/03 = 12 March) because the user is in South Africa.
 * See docs/Reference/Parsing rules.md for the full list of supported phrases.
 */
class RuleBasedDateTimeParser(private val dayFirst: Boolean = true) {

    fun parse(text: String, now: LocalDateTime): DateTimeMatch {
        val today = now.toLocalDate()
        val spans = mutableListOf<IntRange>()

        // ---- Date: explicit beats relative beats weekday. All matches are recorded as spans.
        val explicit = findExplicitDate(text, today, spans)
        val relative = findRelativeDate(text, today, spans)
        val weekday = findWeekday(text, today, spans)
        var date = explicit ?: relative?.first ?: weekday

        // ---- Time
        var (start, end) = findTime(text, spans)
        if (start == null) {
            start = findPartOfDay(text, spans) ?: relative?.second
        }

        // Time but no date: the next time that clock time comes round.
        if (date == null && start != null) {
            date = if (start.isAfter(now.toLocalTime())) today else today.plusDays(1)
        }
        return DateTimeMatch(date, start, end, spans.sortedBy { it.first })
    }

    // ------------------------------------------------------------------ dates

    private fun findExplicitDate(text: String, today: LocalDate, spans: MutableList<IntRange>): LocalDate? {
        val found = mutableListOf<Pair<Int, LocalDate>>()

        isoDate.findAll(text).forEach { m ->
            val (y, mo, d) = m.destructured
            safeDate(y.toInt(), mo.toInt(), d.toInt())?.let { found += m.range.first to it; spans += m.range }
        }
        numericDate.findAll(text).forEach { m ->
            if (spans.any { it.overlaps(m.range) }) return@forEach
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val (d, mo) = if (dayFirst) a to b else b to a
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.let(::fullYear)
            resolve(y, mo, d, today)?.let { found += m.range.first to it; spans += m.range }
        }
        dayMonth.findAll(text).forEach { m ->
            val d = m.groupValues[1].toInt()
            val mo = month(m.groupValues[2]) ?: return@forEach
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()
            resolve(y, mo, d, today)?.let { found += m.range.first to it; spans += m.range }
        }
        monthDay.findAll(text).forEach { m ->
            if (spans.any { it.overlaps(m.range) }) return@forEach
            val mo = month(m.groupValues[1]) ?: return@forEach
            val d = m.groupValues[2].toInt()
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()
            resolve(y, mo, d, today)?.let { found += m.range.first to it; spans += m.range }
        }
        return found.minByOrNull { it.first }?.second
    }

    /** Returns the date and, for "tonight", a default time. */
    private fun findRelativeDate(
        text: String,
        today: LocalDate,
        spans: MutableList<IntRange>,
    ): Pair<LocalDate, LocalTime?>? {
        val m = relativeDate.find(text) ?: return null
        spans += m.range
        val word = m.groupValues[1].lowercase().replace(Regex("\\s+"), " ")
        return when (word) {
            "today" -> today to null
            "tonight" -> today to LocalTime.of(19, 0)
            "day after tomorrow" -> today.plusDays(2) to null
            else -> today.plusDays(1) to null // tomorrow, tmrw, tmr, 2moro
        }
    }

    private fun findWeekday(text: String, today: LocalDate, spans: MutableList<IntRange>): LocalDate? {
        val m = weekdayFull.find(text) ?: weekdayShort.find(text) ?: return null
        spans += m.range
        val modifier = m.groupValues[1].lowercase()
        val day = weekdayOf(m.groupValues[2]) ?: return null
        return if (modifier == "next") {
            today.with(TemporalAdjusters.next(day))
        } else {
            today.with(TemporalAdjusters.nextOrSame(day))
        }
    }

    // ------------------------------------------------------------------ times

    private data class RawTime(val hour: Int, val minute: Int, val marker: String?)

    private fun findTime(text: String, spans: MutableList<IntRange>): Pair<LocalTime?, LocalTime?> {
        timeRange.findAll(text).firstOrNull { m -> spans.none { it.overlaps(m.range) } }?.let { m ->
            val a = RawTime(m.groupValues[1].toInt(), m.groupValues[2].toIntOrZero(), m.groupValues[3].marker())
            val b = RawTime(m.groupValues[4].toInt(), m.groupValues[5].toIntOrZero(), m.groupValues[6].marker())
            val sure = a.marker != null || b.marker != null ||
                m.groupValues[2].isNotEmpty() || m.groupValues[5].isNotEmpty()
            if (sure) {
                val (s, e) = resolveRange(a, b)
                if (s != null && e != null) {
                    spans += m.range
                    return s to e
                }
            }
        }
        twelveHour.findAll(text).firstOrNull { m -> spans.none { it.overlaps(m.range) } }?.let { m ->
            val t = to24(RawTime(m.groupValues[1].toInt(), m.groupValues[2].toIntOrZero(), m.groupValues[3].marker()))
            if (t != null) {
                spans += m.range
                return t to null
            }
        }
        twentyFourHour.findAll(text).firstOrNull { m -> spans.none { it.overlaps(m.range) } }?.let { m ->
            val t = safeTime(m.groupValues[1].toInt(), m.groupValues[2].toInt())
            if (t != null) {
                spans += m.range
                return t to null
            }
        }
        atBareHour.find(text)?.let { m ->
            val h = m.groupValues[1].toInt()
            val t = when (h) {
                in 1..7 -> LocalTime.of(h + 12, 0) // "dinner at 7" means 19:00
                in 8..11 -> LocalTime.of(h, 0)
                12 -> LocalTime.NOON
                else -> null
            }
            if (t != null) {
                spans += m.groups[1]!!.range
                return t to null
            }
        }
        return null to null
    }

    private fun findPartOfDay(text: String, spans: MutableList<IntRange>): LocalTime? {
        val m = partOfDay.find(text) ?: return null
        spans += m.range
        return when (m.groupValues[1].lowercase()) {
            "noon", "midday", "lunchtime", "lunch time" -> LocalTime.NOON
            "midnight" -> LocalTime.MIDNIGHT
            "morning" -> LocalTime.of(9, 0)
            "afternoon" -> LocalTime.of(14, 0)
            else -> LocalTime.of(18, 0) // evening
        }
    }

    /** "3-5pm" gives the start the end's am/pm, unless that would put the start after the end. */
    private fun resolveRange(a: RawTime, b: RawTime): Pair<LocalTime?, LocalTime?> {
        val start: LocalTime?
        val end: LocalTime?
        when {
            a.marker == null && b.marker != null -> {
                end = to24(b)
                val same = to24(a.copy(marker = b.marker))
                val other = to24(a.copy(marker = if (b.marker == "am") "pm" else "am"))
                start = if (same != null && end != null && !same.isAfter(end)) same else other
            }
            a.marker != null && b.marker == null -> {
                start = to24(a)
                val same = to24(b.copy(marker = a.marker))
                val other = to24(b.copy(marker = if (a.marker == "am") "pm" else "am"))
                end = if (same != null && start != null && same.isAfter(start)) same else other
            }
            else -> {
                start = to24(a)
                end = to24(b)
            }
        }
        return start to end
    }

    private fun to24(t: RawTime): LocalTime? {
        val h = when (t.marker) {
            null -> t.hour
            "am" -> if (t.hour == 12) 0 else t.hour
            else -> if (t.hour == 12) 12 else t.hour + 12
        }
        if (t.marker != null && t.hour !in 1..12) return null
        return safeTime(h, t.minute)
    }

    // ------------------------------------------------------------------ helpers

    private fun resolve(year: Int?, month: Int, day: Int, today: LocalDate): LocalDate? {
        if (year != null) return safeDate(year, month, day)
        val thisYear = safeDate(today.year, month, day) ?: return safeDate(today.year + 1, month, day)
        return if (thisYear.isBefore(today)) safeDate(today.year + 1, month, day) else thisYear
    }

    private fun fullYear(y: String): Int = y.toInt().let { if (y.length == 2) 2000 + it else it }
    private fun safeDate(y: Int, m: Int, d: Int) = runCatching { LocalDate.of(y, m, d) }.getOrNull()
    private fun safeTime(h: Int, m: Int) = runCatching { LocalTime.of(h, m) }.getOrNull()
    private fun String.toIntOrZero() = toIntOrNull() ?: 0
    private fun String.marker(): String? = lowercase().filter { it == 'a' || it == 'p' }.takeIf { it.isNotEmpty() }
        ?.let { if (it.startsWith("a")) "am" else "pm" }
    private fun IntRange.overlaps(o: IntRange) = first <= o.last && o.first <= last

    private fun month(s: String): Int? = MONTHS.entries.firstOrNull { s.lowercase().startsWith(it.key) }?.value

    private fun weekdayOf(s: String): DayOfWeek? {
        val k = s.lowercase().take(3)
        return DayOfWeek.entries.firstOrNull { it.name.lowercase().startsWith(k) }
    }

    companion object {
        private val MONTHS = linkedMapOf(
            "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
            "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
        )
        private const val MONTH_RX =
            "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
        private val IC = setOf(RegexOption.IGNORE_CASE)

        private const val TIME_RX = """(\d{1,2})(?:[:h.](\d{2}))?\s*([ap]\.?\s?m\.?)?"""

        private val isoDate = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")
        // dd/mm, dd/mm/yy, dd/mm/yyyy, dd-mm-yyyy, dd.mm.yyyy. Without a year only "/" counts,
        // so "3-5pm" and "15.30" are not read as dates.
        private val numericDate = Regex(
            """(?<![\d:/.\-])(\d{1,2})(?:/(\d{1,2})(?:/(\d{2}|\d{4}))?|[.\-](\d{1,2})[.\-](\d{2}|\d{4}))(?![\d:/])""",
        ).let { NumericDateRegex(it) }
        private val dayMonth = Regex("""\b(\d{1,2})(?:st|nd|rd|th)?(?:\s+of)?\s+$MONTH_RX\b\.?(?:,?\s+(\d{4}))?""", IC)
        private val monthDay = Regex("""\b$MONTH_RX\.?\s+(\d{1,2})(?:st|nd|rd|th)?\b(?:,?\s+(\d{4}))?""", IC)
        private val relativeDate = Regex("""\b(day\s+after\s+tomorrow|tomorrow|tmrw|tmr|2moro|today|tonight)\b""", IC)
        private val weekdayFull = Regex(
            """\b(?:(this|next|coming|on)\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b""",
            IC,
        )
        // Short names ("sat", "sun", "wed") are also words, so they need a lead-in.
        private val weekdayShort = Regex("""\b(this|next|coming|on)\s+(mon|tues?|wed|thu(?:rs?)?|fri|sat|sun)\b\.?""", IC)

        private val timeRange = Regex("""(?<![\d/])$TIME_RX\s*(?:-|–|—|to|till|until)\s*$TIME_RX(?![\d/])""", IC)
        private val twelveHour = Regex("""(?<![\d/:])(\d{1,2})(?:[:h.](\d{2}))?\s*([ap]\.?\s?m)\b\.?""", IC)
        private val twentyFourHour = Regex("""(?<![\d/:])([01]?\d|2[0-3])[:h]([0-5]\d)(?![\d/])""", IC)
        private val atBareHour = Regex("""\b(?:at|@|from)\s+(\d{1,2})\b(?![:/.\d]|\s*(?:people|guests|of|th|st|nd|rd))""", IC)
        // "Good morning" is a greeting, not a time.
        private val partOfDay = Regex("""(?<!good\s)\b(noon|midday|lunch\s?time|midnight|morning|afternoon|evening)\b""", IC)
    }
}

/**
 * Wraps the numeric date regex so callers read groups as (first, second, year) regardless of
 * which alternative matched ("/" form or "-"/"." form with a year).
 */
private class NumericDateRegex(private val rx: Regex) {
    data class M(val range: IntRange, val groupValues: List<String>)

    fun findAll(text: String): Sequence<M> = rx.findAll(text).map { m ->
        val g = m.groupValues
        if (g[2].isNotEmpty()) M(m.range, listOf(m.value, g[1], g[2], g[3]))
        else M(m.range, listOf(m.value, g[1], g[4], g[5]))
    }
}
