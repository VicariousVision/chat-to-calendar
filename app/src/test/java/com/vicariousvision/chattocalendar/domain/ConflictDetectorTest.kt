package com.vicariousvision.chattocalendar.domain

import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import org.junit.Test
import java.time.Instant

class ConflictDetectorTest {

    private fun at(h: Int, m: Int = 0) = Instant.parse("2026-12-12T%02d:%02d:00Z".format(h, m))
    private fun ev(id: Long, s: Instant, e: Instant, allDay: Boolean = false) =
        CalendarEvent(id, "E$id", s, e, allDay, null, 1, "Cal", 0)

    @Test fun `overlap is detected`() {
        val events = listOf(ev(1, at(14), at(15)), ev(2, at(16), at(17)))
        assertThat(ConflictDetector.conflicts(at(14, 30), at(15, 30), events).map { it.eventId }).containsExactly(1L)
    }

    @Test fun `touching edges do not clash`() {
        assertThat(ConflictDetector.conflicts(at(15), at(16), listOf(ev(1, at(14), at(15))))).isEmpty()
    }

    @Test fun `all day events are ignored by default`() {
        val allDay = ev(1, at(0), at(23, 59), allDay = true)
        assertThat(ConflictDetector.conflicts(at(10), at(11), listOf(allDay))).isEmpty()
        assertThat(ConflictDetector.conflicts(at(10), at(11), listOf(allDay), includeAllDay = true)).hasSize(1)
    }

    @Test fun `enclosing event clashes`() {
        assertThat(ConflictDetector.conflicts(at(10), at(11), listOf(ev(1, at(9), at(12))))).hasSize(1)
    }

    @Test fun `clashing ids across a list`() {
        val events = listOf(ev(1, at(9), at(12)), ev(2, at(11), at(13)), ev(3, at(13), at(14)), ev(4, at(15), at(16)))
        assertThat(ConflictDetector.clashingIds(events)).containsExactly(1L, 2L)
    }

    @Test fun `long event clashes with a later one past a gap`() {
        val events = listOf(ev(1, at(8), at(18)), ev(2, at(9), at(10)), ev(3, at(16), at(17)))
        assertThat(ConflictDetector.clashingIds(events)).containsExactly(1L, 2L, 3L)
    }
}
