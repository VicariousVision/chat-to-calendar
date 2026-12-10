package com.vicariousvision.chattocalendar.domain

import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Spots an event that is already in the calendar, e.g. when the same WhatsApp message is
 * shared twice. A duplicate has the same start (same day for all-day events) and the same
 * title, ignoring case, punctuation and emoji, or one title contains the other.
 */
object DuplicateDetector {

    private val TOLERANCE: Duration = Duration.ofMinutes(1)
    private val nonWord = Regex("""[^\p{L}\p{N}]+""")

    fun normalize(title: String): String = title.lowercase().replace(nonWord, " ").trim()

    fun duplicates(
        title: String,
        date: LocalDate,
        start: Instant,
        allDay: Boolean,
        events: List<CalendarEvent>,
        zone: ZoneId,
        ignoreEventId: Long? = null,
    ): List<CalendarEvent> {
        val wanted = normalize(title)
        if (wanted.isEmpty()) return emptyList()
        return events.filter { e ->
            e.eventId != ignoreEventId &&
                e.allDay == allDay &&
                sameStart(e, date, start, allDay, zone) &&
                similar(wanted, normalize(e.title))
        }
    }

    private fun sameStart(e: CalendarEvent, date: LocalDate, start: Instant, allDay: Boolean, zone: ZoneId) =
        if (allDay) e.start.atZone(zone).toLocalDate() == date
        else Duration.between(e.start, start).abs() <= TOLERANCE

    private fun similar(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length < 4 || b.length < 4) return false
        return a.contains(b) || b.contains(a)
    }
}
