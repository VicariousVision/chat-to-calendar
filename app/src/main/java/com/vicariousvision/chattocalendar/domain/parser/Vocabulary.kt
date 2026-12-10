package com.vicariousvision.chattocalendar.domain.parser

import java.time.DayOfWeek

/**
 * Day, month and time words in English, Afrikaans and isiZulu.
 * See docs/Parsing rules.md. Add words here, then add a test.
 */
internal object Vocabulary {

    // ---------------------------------------------------------------- months

    private val englishAfrikaansMonths: Map<String, Int> = buildMap {
        // English
        listOf("january", "february", "march", "april", "may", "june", "july", "august",
            "september", "october", "november", "december").forEachIndexed { i, n -> put(n, i + 1) }
        listOf("jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec")
            .forEach { put(it, englishAbbrev(it)) }
        // Afrikaans
        listOf("januarie", "februarie", "maart", "april", "mei", "junie", "julie", "augustus",
            "september", "oktober", "november", "desember").forEachIndexed { i, n -> put(n, i + 1) }
        put("mrt", 3); put("okt", 10); put("des", 12)
    }

    private val zuluMonths: Map<String, Int> = listOf(
        "masingana", "nhlolanja", "ndasa", "mbasa", "nhlaba", "nhlangulana",
        "ntulikazi", "ncwaba", "mandulo", "mfumfu", "lwezi", "zibandlela",
    ).withIndex().associate { (i, n) -> n to i + 1 }

    /** isiZulu nouns take a prefix: uZibandlela, kuZibandlela, ngoZibandlela. */
    private const val ZULU_PREFIX = "(?:u|ku|ngo|ka)?"

    val MONTH_RX: String = "(" +
        englishAfrikaansMonths.keys.sortedByDescending { it.length }.joinToString("|") +
        "|" + ZULU_PREFIX + "(?:" + zuluMonths.keys.sortedByDescending { it.length }.joinToString("|") + ")" +
        ")"

    fun month(word: String): Int? {
        val w = word.lowercase().trimEnd('.')
        englishAfrikaansMonths[w]?.let { return it }
        zuluMonths[w]?.let { return it }
        return listOf("ngo", "ku", "ka", "u").firstNotNullOfOrNull { p -> if (w.startsWith(p)) zuluMonths[w.removePrefix(p)] else null }
    }

    private fun englishAbbrev(a: String) = when (a) {
        "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "jun" -> 6; "jul" -> 7; "aug" -> 8
        "sep", "sept" -> 9; "oct" -> 10; "nov" -> 11; else -> 12
    }

    // ---------------------------------------------------------------- weekdays

    private val fullWeekdays: Map<String, DayOfWeek> = buildMap {
        DayOfWeek.entries.forEach { put(it.name.lowercase(), it) }
        listOf("maandag", "dinsdag", "woensdag", "donderdag", "vrydag", "saterdag", "sondag")
            .forEachIndexed { i, n -> put(n, DayOfWeek.of(i + 1)) }
    }

    private val zuluWeekdays: Map<String, DayOfWeek> = listOf(
        "msombuluko", "lwesibili", "lwesithathu", "lwesine", "lwesihlanu", "mgqibelo",
    ).withIndex().associate { (i, n) -> n to DayOfWeek.of(i + 1) }

    /**
     * Full names. isiZulu takes "u"/"ngo" (uMgqibelo, ngoMgqibelo). Sunday is only "ngeSonto",
     * because "isonto" also means church and week.
     */
    val WEEKDAY_RX: String = "(" +
        fullWeekdays.keys.sortedByDescending { it.length }.joinToString("|") +
        "|(?:u|ngo)?(?:" + zuluWeekdays.keys.joinToString("|") + ")" +
        "|ngesonto)"

    /** Short names are also ordinary words ("sat", "sun", "wed"), so they need a lead-in. */
    const val SHORT_WEEKDAY_RX = "(mon|tues?|wed|thu(?:rs?)?|fri|sat|sun)"

    /** Words before a weekday. "next"/"volgende" skip today; the rest include it. */
    const val WEEKDAY_LEAD_RX = "(this|next|coming|on|every|each|hierdie|volgende|aanstaande|op|elke)"
    val NEXT_WORDS = setOf("next", "volgende")

    fun weekday(word: String): DayOfWeek? {
        val w = word.lowercase().trimEnd('.')
        fullWeekdays[w]?.let { return it }
        if (w == "ngesonto") return DayOfWeek.SUNDAY
        zuluWeekdays[w]?.let { return it }
        listOf("ngo", "u").firstNotNullOfOrNull { p -> if (w.startsWith(p)) zuluWeekdays[w.removePrefix(p)] else null }
            ?.let { return it }
        val k = w.take(3)
        return DayOfWeek.entries.firstOrNull { it.name.lowercase().startsWith(k) }
    }

    // ---------------------------------------------------------------- relative days

    enum class Relative { TODAY, TONIGHT, TOMORROW, TOMORROW_MORNING, TOMORROW_EVENING, DAY_AFTER }

    /**
     * "môre" means tomorrow, but "goeie môre" is "good morning", so it is skipped after "goeie".
     * Unaccented "more" is not read: it is an everyday English word.
     */
    val RELATIVE_RX =
        "\\b(day\\s+after\\s+tomorrow|tomorrow|tmrw|tmr|2moro|today|tonight|" +
            "oormôre|vandag|vanaand|môre-?oggend|môre-?aand|(?<!goeie\\s)môre|" +
            "namuhla|namhlanje|kusasa)(?![\\p{L}])"

    fun relative(word: String): Relative = when (word.lowercase().replace(Regex("\\s+"), " ")) {
        "today", "vandag", "namuhla", "namhlanje" -> Relative.TODAY
        "tonight", "vanaand" -> Relative.TONIGHT
        "day after tomorrow", "oormôre" -> Relative.DAY_AFTER
        "môreoggend", "môre-oggend" -> Relative.TOMORROW_MORNING
        "môreaand", "môre-aand" -> Relative.TOMORROW_EVENING
        else -> Relative.TOMORROW
    }

    // ---------------------------------------------------------------- times

    /** am/pm, and Afrikaans vm (voormiddag) / nm (namiddag). */
    const val MARKER_RX = "([ap]\\.?\\s?m\\.?|[vn]\\.?m\\.?)"

    /** Words before a bare hour: "at 7", "om 7" (Afrikaans), "ngo-7" (isiZulu). */
    const val BARE_HOUR_LEAD_RX = "(?:at|@|from|om|ngo-?)"

    /** Parts of the day, with greeting guards ("good morning", "goeie môre/middag/aand"). */
    val PART_OF_DAY_RX =
        "(?<!good\\s)(?<!goeie\\s)\\b(noon|midday|lunch\\s?time|midnight|morning|afternoon|evening|" +
            "oggend|middag|aand|ekuseni|emini|ntambama|kusihlwa)\\b"

    fun partOfDayHour(word: String): Pair<Int, Int> = when (word.lowercase().replace(" ", "")) {
        "noon", "midday", "lunchtime", "emini" -> 12 to 0
        "midnight" -> 0 to 0
        "morning", "oggend", "ekuseni" -> 9 to 0
        "afternoon", "middag", "ntambama" -> 14 to 0
        else -> 18 to 0 // evening, aand, kusihlwa
    }
}
