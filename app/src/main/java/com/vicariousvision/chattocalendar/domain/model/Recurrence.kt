package com.vicariousvision.chattocalendar.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

/**
 * A simple repeat rule, stored in the calendar as an RFC 5545 RRULE.
 *
 * Only FREQ, INTERVAL and BYDAY are understood. A rule from another app with more parts
 * (COUNT, UNTIL, BYMONTHDAY…) is kept unchanged in [raw] so editing never breaks it.
 */
data class Recurrence(
    val frequency: Frequency,
    val interval: Int = 1,
    val days: Set<DayOfWeek> = emptySet(),
    val raw: String? = null,
) {
    val isCustom get() = raw != null

    fun toRRule(): String = raw ?: buildString {
        append("FREQ=").append(frequency.name)
        if (interval > 1) append(";INTERVAL=").append(interval)
        if (frequency == Frequency.WEEKLY && days.isNotEmpty()) {
            append(";BYDAY=").append(days.sorted().joinToString(",") { CODES.getValue(it) })
        }
    }

    fun label(): String {
        if (raw != null) return "Custom repeat"
        return when (frequency) {
            Frequency.DAILY -> if (interval == 1) "Every day" else "Every $interval days"
            Frequency.WEEKLY -> when {
                days == WEEKDAYS && interval == 1 -> "Every weekday"
                days.isEmpty() -> if (interval == 1) "Every week" else "Every $interval weeks"
                else -> (if (interval == 1) "Every week" else "Every $interval weeks") +
                    " on " + days.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
            }
            Frequency.MONTHLY -> if (interval == 1) "Every month" else "Every $interval months"
            Frequency.YEARLY -> if (interval == 1) "Every year" else "Every $interval years"
        }
    }

    companion object {
        val WEEKDAYS: Set<DayOfWeek> = DayOfWeek.entries.take(5).toSet()

        private val CODES = mapOf(
            DayOfWeek.MONDAY to "MO", DayOfWeek.TUESDAY to "TU", DayOfWeek.WEDNESDAY to "WE",
            DayOfWeek.THURSDAY to "TH", DayOfWeek.FRIDAY to "FR", DayOfWeek.SATURDAY to "SA", DayOfWeek.SUNDAY to "SU",
        )
        private val BY_CODE = CODES.entries.associate { (k, v) -> v to k }

        /** Choices for the Repeat picker, built around the event's date. */
        fun presets(date: LocalDate): List<Recurrence?> = listOf(
            null,
            Recurrence(Frequency.DAILY),
            Recurrence(Frequency.WEEKLY, days = setOf(date.dayOfWeek)),
            Recurrence(Frequency.WEEKLY, days = WEEKDAYS),
            Recurrence(Frequency.WEEKLY, interval = 2, days = setOf(date.dayOfWeek)),
            Recurrence(Frequency.MONTHLY),
            Recurrence(Frequency.YEARLY),
        )

        /** Reads an RRULE. Anything outside the simple subset is kept verbatim as a custom rule. */
        fun fromRRule(rule: String): Recurrence {
            val parts = rule.removePrefix("RRULE:").split(';')
                .mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] } }
                .toMap()
            val freq = parts["FREQ"]?.let { f -> Frequency.entries.firstOrNull { it.name == f.uppercase() } }
            val interval = parts["INTERVAL"]?.toIntOrNull() ?: 1
            val dayCodes = parts["BYDAY"]?.split(',')?.map { it.trim().uppercase() }.orEmpty()
            val days = dayCodes.mapNotNull { BY_CODE[it] }.toSet()
            val simple = freq != null &&
                parts.keys.all { it in setOf("FREQ", "INTERVAL", "BYDAY", "WKST") } &&
                days.size == dayCodes.size && interval >= 1 &&
                (dayCodes.isEmpty() || freq == Frequency.WEEKLY)
            return if (simple) Recurrence(freq!!, interval, days) else Recurrence(freq ?: Frequency.WEEKLY, raw = rule)
        }
    }
}
