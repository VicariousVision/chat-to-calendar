package com.vicariousvision.chattocalendar.domain.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class RuleBasedDateTimeParserTest {

    // Thursday 10 December 2026, 10:00
    private val now = LocalDateTime.of(2026, 12, 10, 10, 0)
    private val parser = RuleBasedDateTimeParser(dayFirst = true)
    private fun p(text: String) = parser.parse(text, now)

    @Test fun `day month name with 12h time`() {
        val r = p("Braai at Sipho's on 14 December at 3pm")
        assertThat(r.date).isEqualTo(LocalDate.of(2026, 12, 14))
        assertThat(r.start).isEqualTo(LocalTime.of(15, 0))
    }

    @Test fun `month day with ordinal and year`() {
        val r = p("Launch is Jan 5th, 2027 at 9:30am")
        assertThat(r.date).isEqualTo(LocalDate.of(2027, 1, 5))
        assertThat(r.start).isEqualTo(LocalTime.of(9, 30))
    }

    @Test fun `past date without year rolls to next year`() {
        assertThat(p("Party on 3 March").date).isEqualTo(LocalDate.of(2027, 3, 3))
    }

    @Test fun `numeric day first`() {
        val r = p("Meeting 12/01 at 14:00")
        assertThat(r.date).isEqualTo(LocalDate.of(2027, 1, 12))
        assertThat(r.start).isEqualTo(LocalTime.of(14, 0))
    }

    @Test fun `numeric with year and dashes`() {
        assertThat(p("Due 20-12-2026").date).isEqualTo(LocalDate.of(2026, 12, 20))
    }

    @Test fun `iso date`() {
        assertThat(p("on 2026-12-24 at 18:00").date).isEqualTo(LocalDate.of(2026, 12, 24))
    }

    @Test fun `tomorrow with south african h time`() {
        val r = p("Dentist tomorrow 15h30")
        assertThat(r.date).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(r.start).isEqualTo(LocalTime.of(15, 30))
    }

    @Test fun `tonight defaults to 19h`() {
        val r = p("Drinks tonight?")
        assertThat(r.date).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(r.start).isEqualTo(LocalTime.of(19, 0))
    }

    @Test fun `tonight with explicit time keeps the time`() {
        assertThat(p("Movie tonight at 8:15pm").start).isEqualTo(LocalTime.of(20, 15))
    }

    @Test fun `weekday is the next one`() {
        assertThat(p("Saturday braai").date).isEqualTo(LocalDate.of(2026, 12, 12))
    }

    @Test fun `weekday today counts unless next`() {
        assertThat(p("Thursday lunch").date).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(p("next Thursday lunch").date).isEqualTo(LocalDate.of(2026, 12, 17))
    }

    @Test fun `short weekday needs a lead in`() {
        assertThat(p("on Sat at 2pm").date).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(p("We sat down for coffee").date).isNull()
    }

    @Test fun `range inherits pm`() {
        val r = p("Workshop Friday 3-5pm")
        assertThat(r.date).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(r.start).isEqualTo(LocalTime.of(15, 0))
        assertThat(r.end).isEqualTo(LocalTime.of(17, 0))
    }

    @Test fun `range across noon`() {
        val r = p("Training 10 to 2pm on Monday")
        assertThat(r.start).isEqualTo(LocalTime.of(10, 0))
        assertThat(r.end).isEqualTo(LocalTime.of(14, 0))
    }

    @Test fun `24h range`() {
        val r = p("Call 14:00 - 15:30")
        assertThat(r.start).isEqualTo(LocalTime.of(14, 0))
        assertThat(r.end).isEqualTo(LocalTime.of(15, 30))
    }

    @Test fun `dinner at 7 means evening`() {
        assertThat(p("Dinner at 7 on Friday").start).isEqualTo(LocalTime.of(19, 0))
    }

    @Test fun `noon keyword`() {
        assertThat(p("Lunch Friday at noon").start).isEqualTo(LocalTime.NOON)
    }

    @Test fun `good morning is not a time`() {
        val r = p("Good morning! Braai on Saturday")
        assertThat(r.start).isNull()
        assertThat(r.date).isEqualTo(LocalDate.of(2026, 12, 12))
    }

    @Test fun `time only before now goes to tomorrow`() {
        assertThat(p("Call at 9am").date).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(p("Call at 4pm").date).isEqualTo(LocalDate.of(2026, 12, 10))
    }

    @Test fun `explicit date wins over weekday`() {
        assertThat(p("Saturday 19 December at 10am").date).isEqualTo(LocalDate.of(2026, 12, 19))
    }

    @Test fun `nothing to find`() {
        assertThat(p("Hey how are you?").isEmpty).isTrue()
    }

    @Test fun `people count is not a time`() {
        val r = p("Table at 5 people")
        assertThat(r.start).isNull()
    }

    @Test fun `invalid date is ignored`() {
        assertThat(p("on 31/02").date).isNull()
    }
}
