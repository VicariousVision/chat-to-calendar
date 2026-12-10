package com.vicariousvision.chattocalendar.domain.parser

import com.vicariousvision.chattocalendar.domain.model.Frequency
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import java.time.DayOfWeek

/** A repeat rule found in text, and where it was (so the title can drop it). */
data class RecurrenceMatch(val recurrence: Recurrence, val span: IntRange)

/**
 * Finds repeat phrases: "every Tuesday", "every other week", "weekly", "daily", "every weekday",
 * "monthly", "every year", and Afrikaans "elke Dinsdag", "weekliks", "daagliks", "maandeliks", "jaarliks".
 */
object RecurrenceDetector {

    private val IC = setOf(RegexOption.IGNORE_CASE)
    private const val EVERY = "(?:every|each|elke)"
    private const val OTHER = "(?:other|second|2nd|alternate|tweede|ander)"
    private const val END = "(?![\\p{L}])"

    private val weekdays = Regex(
        """\b$EVERY\s+(?:($OTHER)\s+)?(${Vocabulary.WEEKDAY_RX.trim('(', ')')}|${Vocabulary.SHORT_WEEKDAY_RX.trim('(', ')')})s?$END""" +
            """(?:\s*(?:,|and|&|en)\s*(${Vocabulary.WEEKDAY_RX.trim('(', ')')}|${Vocabulary.SHORT_WEEKDAY_RX.trim('(', ')')})s?$END)*""",
        IC,
    )
    private val weekdayList = Regex("""(${Vocabulary.WEEKDAY_RX.trim('(', ')')}|${Vocabulary.SHORT_WEEKDAY_RX.trim('(', ')')})""", IC)
    private val workdays = Regex("""\b(?:$EVERY\s+(?:week\s?day|weeksdag|werksdag)|weekdays|on\s+weekdays|weeksdae)$END""", IC)
    private val otherWeek = Regex("""\b(?:$EVERY\s+$OTHER\s+week|fortnightly|biweekly|bi-weekly|every\s+2\s+weeks|elke\s+twee\s+weke)$END""", IC)
    private val daily = Regex("""\b(?:$EVERY\s+(?:day|dag)|daily|daagliks|nsuku\s+zonke)$END""", IC)
    private val weekly = Regex("""\b(?:$EVERY\s+week|weekly|weekliks|onceaweek|once\s+a\s+week)$END""", IC)
    private val monthly = Regex("""\b(?:$EVERY\s+(?:month|maand)|monthly|maandeliks|once\s+a\s+month)$END""", IC)
    private val yearly = Regex("""\b(?:$EVERY\s+(?:year|jaar)|yearly|annually|jaarliks|once\s+a\s+year)$END""", IC)

    fun detect(text: String): RecurrenceMatch? {
        workdays.find(text)?.let {
            return RecurrenceMatch(Recurrence(Frequency.WEEKLY, days = Recurrence.WEEKDAYS), it.range)
        }
        weekdays.find(text)?.let { m ->
            val days = weekdayList.findAll(m.value).mapNotNull { Vocabulary.weekday(it.value) }.toSet()
            if (days.isNotEmpty()) {
                val interval = if (m.groupValues[1].isNotEmpty()) 2 else 1
                return RecurrenceMatch(Recurrence(Frequency.WEEKLY, interval, days), m.range)
            }
        }
        otherWeek.find(text)?.let { return RecurrenceMatch(Recurrence(Frequency.WEEKLY, interval = 2), it.range) }
        daily.find(text)?.let { return RecurrenceMatch(Recurrence(Frequency.DAILY), it.range) }
        weekly.find(text)?.let { return RecurrenceMatch(Recurrence(Frequency.WEEKLY), it.range) }
        monthly.find(text)?.let { return RecurrenceMatch(Recurrence(Frequency.MONTHLY), it.range) }
        yearly.find(text)?.let { return RecurrenceMatch(Recurrence(Frequency.YEARLY), it.range) }
        return null
    }

    /** Fills in the weekday for a bare "weekly" so the rule matches the event's own day. */
    fun withDay(r: Recurrence, day: DayOfWeek): Recurrence =
        if (r.frequency == Frequency.WEEKLY && r.days.isEmpty() && r.raw == null) r.copy(days = setOf(day)) else r
}
