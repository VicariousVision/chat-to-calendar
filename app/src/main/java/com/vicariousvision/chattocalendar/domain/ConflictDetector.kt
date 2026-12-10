package com.vicariousvision.chattocalendar.domain

import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import java.time.Instant

/**
 * Finds existing events that overlap a time range. Ranges are half-open [start, end),
 * so a meeting ending at 15:00 does not clash with one starting at 15:00.
 *
 * All-day events are skipped by default: birthdays and holidays would otherwise
 * flag every timed event that day.
 */
object ConflictDetector {

    fun conflicts(
        start: Instant,
        end: Instant,
        events: List<CalendarEvent>,
        includeAllDay: Boolean = false,
        ignoreEventId: Long? = null,
    ): List<CalendarEvent> = events.filter { e ->
        (includeAllDay || !e.allDay) &&
            e.eventId != ignoreEventId &&
            overlaps(start, end, e.start, e.end)
    }

    /** Event ids, in [events], that overlap at least one other timed event in the same list. */
    fun clashingIds(events: List<CalendarEvent>): Set<Long> {
        val timed = events.filterNot { it.allDay }.sortedBy { it.start }
        val result = mutableSetOf<Long>()
        for (i in timed.indices) {
            for (j in i + 1 until timed.size) {
                if (!timed[j].start.isBefore(timed[i].end)) break
                if (timed[i].eventId != timed[j].eventId) {
                    result += timed[i].eventId
                    result += timed[j].eventId
                }
            }
        }
        return result
    }

    fun overlaps(aStart: Instant, aEnd: Instant, bStart: Instant, bEnd: Instant): Boolean =
        aStart.isBefore(bEnd) && bStart.isBefore(aEnd)
}
