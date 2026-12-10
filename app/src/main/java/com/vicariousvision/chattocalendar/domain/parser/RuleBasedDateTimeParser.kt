package com.vicariousvision.chattocalendar.domain.parser

import com.vicariousvision.chattocalendar.domain.parser.Vocabulary.Relative
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** How the date was found. Used by [MultiEventSplitter] to decide where one event ends. */
enum class DateKind { EXPLICIT, RELATIVE, WEEKDAY }

/** Result of the no-model parser. [spans] are the character ranges it consumed (for title cleanup). */
data class DateTimeMatch(
    val date: LocalDate?,
    val start: LocalTime?,
    val end: LocalTime?,
    val spans: List<IntRange>,
    /** Null when the text had no date words (a date may still be filled in from a time alone). */
    val dateKind: DateKind? = null,
    /** True when the text had a clock time or a part of the day. */
    val hasTime: Boolean = start != null,
) {
    val isEmpty get() = date == null && start == null
}

/**
 * Finds a date and time in chat text with plain regular expressions. No model, no network,
 * runs on any phone. This is the fallback when ML Kit is missing or has no model yet.
 *
 * Understands English, Afrikaans and isiZulu day/month words (see [Vocabulary]).
 * Day-first numeric dates (12/03 = 12 March) because the user is in South Africa.
 * See docs/Parsing rules.md for the full list of supported phrases.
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
        val kind = when {
            explicit != null -> DateKind.EXPLICIT
            relative != null -> DateKind.RELATIVE
            weekday != null -> DateKind.WEEKDAY
            else -> null
        }

        // ---- Time
        var (start, end) = findTime(text, spans)
        if (start == null) {
            start = findPartOfDay(text, spans) ?: relative?.second
        }

        // Time but no date: the next time that clock time comes round.
        if (date == null && start != null) {
            date = if (start.isAfter(now.toLocalTime())) today else today.plusDays(1)
        }
        return DateTimeMatch(date, start, end, spans.sortedBy { it.first }, kind, start != null)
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
            val g = m.groupValues
            val (aS, bS, yS) = if (g[2].isNotEmpty()) Triple(g[1], g[2], g[3]) else Triple(g[1], g[4], g[5])
            val a = aS.toInt()
            val b = bS.toInt()
            val (d, mo) = if (dayFirst) a to b else b to a
            val y = yS.takeIf { it.isNotEmpty() }?.let(::fullYear)
            resolve(y, mo, d, today)?.let { found += m.range.first to it; spans += m.range }
        }
        dayMonth.findAll(text).forEach { m ->
            val d = m.groupValues[1].toInt()
            val mo = Vocabulary.month(m.groupValues[2]) ?: return@forEach
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()
            resolve(y, mo, d, today)?.let { found += m.range.first to it; spans += m.range }
        }
        monthDay.findAll(text).forEach { m ->
            if (spans.any { it.overlaps(m.range) }) return@forEach
            val mo = Vocabulary.month(m.groupValues[1]) ?: return@forEach
            val d = m.groupValues[2].toInt()
            val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()
            resolve(y, mo, d, today)?.let { found += m.range.first to it; spans += m.range }
        }
        return found.minByOrNull { it.first }?.second
    }

    /** Returns the date and, for "tonight" / "môreoggend", a default time. */
    private fun findRelativeDate(
        text: String,
        today: LocalDate,
        spans: MutableList<IntRange>,
    ): Pair<LocalDate, LocalTime?>? {
        val m = relativeDate.find(text) ?: return null
        spans += m.range
        return when (Vocabulary.relative(m.groupValues[1])) {
            Relative.TODAY -> today to null
            Relative.TONIGHT -> today to LocalTime.of(19, 0)
            Relative.DAY_AFTER -> today.plusDays(2) to null
            Relative.TOMORROW -> today.plusDays(1) to null
            Relative.TOMORROW_MORNING -> today.plusDays(1) to LocalTime.of(9, 0)
            Relative.TOMORROW_EVENING -> today.plusDays(1) to LocalTime.of(19, 0)
        }
    }

    private fun findWeekday(text: String, today: LocalDate, spans: MutableList<IntRange>): LocalDate? {
        val m = weekdayFull.find(text) ?: weekdayShort.find(text) ?: weekdayShortListed.find(text) ?: return null
        spans += m.range
        val modifier = m.groupValues[1].lowercase()
        val day = Vocabulary.weekday(m.groupValues[2]) ?: return null
        return if (modifier in Vocabulary.NEXT_WORDS) {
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
        val (h, min) = Vocabulary.partOfDayHour(m.groupValues[1])
        return LocalTime.of(h, min)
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

    /** a/v → am, p/n → pm (Afrikaans voormiddag / namiddag). */
    private fun String.marker(): String? = lowercase().firstOrNull { it in "apvn" }
        ?.let { if (it == 'a' || it == 'v') "am" else "pm" }

    private fun IntRange.overlaps(o: IntRange) = first <= o.last && o.first <= last

    companion object {
        private val IC = setOf(RegexOption.IGNORE_CASE)
        private const val END = "(?![\\p{L}])" // word end that also works after letters like ô

        private const val TIME_RX = """(\d{1,2})(?:[:h.](\d{2}))?\s*${Vocabulary.MARKER_RX}?"""

        private val isoDate = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")

        // dd/mm, dd/mm/yy, dd/mm/yyyy, dd-mm-yyyy, dd.mm.yyyy. Without a year only "/" counts,
        // so "3-5pm" and "15.30" are not read as dates.
        private val numericDate = Regex(
            """(?<![\d:/.\-])(\d{1,2})(?:/(\d{1,2})(?:/(\d{2}|\d{4}))?|[.\-](\d{1,2})[.\-](\d{2}|\d{4}))(?![\d:/])""",
        )
        private val dayMonth = Regex(
            """\b(\d{1,2})(?:st|nd|rd|th|ste|de)?(?:\s+(?:of|van))?\s+${Vocabulary.MONTH_RX}\.?$END(?:,?\s+(\d{4}))?""",
            IC,
        )
        private val monthDay = Regex(
            """\b${Vocabulary.MONTH_RX}\.?\s+(\d{1,2})(?:st|nd|rd|th|ste|de)?\b(?:,?\s+(\d{4}))?""",
            IC,
        )
        private val relativeDate = Regex(Vocabulary.RELATIVE_RX, IC)
        private val weekdayFull = Regex("""\b(?:${Vocabulary.WEEKDAY_LEAD_RX}\s+)?${Vocabulary.WEEKDAY_RX}$END""", IC)
        private val weekdayShort = Regex("""\b${Vocabulary.WEEKDAY_LEAD_RX}\s+${Vocabulary.SHORT_WEEKDAY_RX}\b\.?""", IC)
        // A list line like "Mon 9am standup": a short name at the start of a line or after a comma, then a number.
        private val weekdayShortListed = Regex(
            """(?:^|(?<=[,;•(]))\s*()${Vocabulary.SHORT_WEEKDAY_RX}\.?(?=\s*\d)""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
        )

        private val timeRange = Regex(
            """(?<![\d/])$TIME_RX\s*(?:-|–|—|to|till|until|tot)\s*$TIME_RX(?![\d/])""",
            IC,
        )
        private val twelveHour = Regex(
            """(?<![\d/:])(\d{1,2})(?:[:h.](\d{2}))?\s*${Vocabulary.MARKER_RX}(?![\p{L}])""",
            IC,
        )
        private val twentyFourHour = Regex("""(?<![\d/:])([01]?\d|2[0-3])[:h]([0-5]\d)(?![\d/])""", IC)
        private val atBareHour = Regex(
            """\b${Vocabulary.BARE_HOUR_LEAD_RX}\s*(\d{1,2})\b(?![:/.\d]|\s*(?:people|guests|of|th|st|nd|rd|mense))""",
            IC,
        )
        private val partOfDay = Regex(Vocabulary.PART_OF_DAY_RX, IC)
    }
}
