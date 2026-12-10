package com.vicariousvision.chattocalendar.domain

import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.parser.MessageCleaner
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class DuplicatesAndDurationTest {

    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 12, 12)
    private val t15 = Instant.parse("2026-12-12T15:00:00Z")
    private fun ev(id: Long, title: String, start: Instant = t15, allDay: Boolean = false) =
        CalendarEvent(id, title, start, start.plusSeconds(3600), allDay, null, 1, "c", 0)

    @Test fun `same title and start is a duplicate, ignoring case and emoji`() {
        val d = DuplicateDetector.duplicates("Sipho's braai 🔥", date, t15, false, listOf(ev(1, "sipho's BRAAI")), zone)
        assertThat(d.map { it.eventId }).containsExactly(1L)
    }

    @Test fun `contained title counts`() {
        assertThat(DuplicateDetector.duplicates("Braai", date, t15, false, listOf(ev(1, "Braai at Sipho's")), zone)).hasSize(1)
    }

    @Test fun `different time or title is not a duplicate`() {
        val later = t15.plusSeconds(7200)
        assertThat(DuplicateDetector.duplicates("Braai", date, t15, false, listOf(ev(1, "Braai", later)), zone)).isEmpty()
        assertThat(DuplicateDetector.duplicates("Braai", date, t15, false, listOf(ev(1, "Dentist")), zone)).isEmpty()
    }

    @Test fun `short titles must match exactly`() {
        assertThat(DuplicateDetector.duplicates("Gym", date, t15, false, listOf(ev(1, "Gymkhana")), zone)).isEmpty()
    }

    @Test fun `ignores the event being edited`() {
        assertThat(DuplicateDetector.duplicates("Braai", date, t15, false, listOf(ev(1, "Braai")), zone, ignoreEventId = 1)).isEmpty()
    }

    @Test fun `ical durations`() {
        assertThat(IcalDuration.parseSeconds("P3600S")).isEqualTo(3600)
        assertThat(IcalDuration.parseSeconds("PT1H30M")).isEqualTo(5400)
        assertThat(IcalDuration.parseSeconds("P1D")).isEqualTo(86_400)
        assertThat(IcalDuration.parseSeconds("P1W")).isEqualTo(604_800)
        assertThat(IcalDuration.parseSeconds("P")).isNull()
        assertThat(IcalDuration.parseSeconds("junk")).isNull()
        assertThat(IcalDuration.parseSeconds(null)).isNull()
    }

    @Test fun `exdate format is utc basic`() {
        assertThat(IcalDate.utc(Instant.parse("2026-12-21T07:00:00Z").toEpochMilli())).isEqualTo("20261221T070000Z")
    }

    @Test fun `screenshot cleaner drops chat chrome and send times`() {
        val ocr = """
            21:45
            Thandi
            online
            Today
            Braai at mine Saturday 3pm 21:04 ✓✓
            Meet at 14:00
            21:05
            Type a message
        """.trimIndent()
        assertThat(MessageCleaner.cleanScreenshot(ocr)).isEqualTo("Thandi\nBraai at mine Saturday 3pm\nMeet at 14:00")
    }
}
