package com.vicariousvision.chattocalendar.domain.parser

import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.domain.model.Frequency
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class MultiEventAndRepeatTest {

    private val now = LocalDateTime.of(2026, 12, 10, 10, 0)
    private val zone = ZoneId.of("Africa/Johannesburg")
    private val clock = Clock.fixed(now.atZone(zone).toInstant(), zone)
    private val rules = RuleBasedDateTimeParser()
    private val splitter = MultiEventSplitter(rules)
    private val parser = LayeredMessageParser(null, rules, clock)

    private fun split(text: String) = splitter.split(text, now).events

    // ---------------------------------------------------------- splitting

    @Test fun `comma list splits into events`() {
        assertThat(split("Mon 9am standup, Wed 2pm review")).containsExactly("Mon 9am standup", "Wed 2pm review").inOrder()
    }

    @Test fun `weekday then explicit date stays one event`() {
        assertThat(split("Saturday, 14 December at 3pm")).hasSize(1)
    }

    @Test fun `extra details stay with the event`() {
        assertThat(split("Braai Saturday 3pm, bring meat")).hasSize(1)
        assertThat(split("Book club\nThursday 18:00\nBring snacks")).hasSize(1)
        assertThat(split("Party Saturday 7pm, see you then!")).hasSize(1)
    }

    @Test fun `date and time on separate pieces join`() {
        assertThat(split("Sat 12 Dec, 10am")).hasSize(1)
        assertThat(split("12/12, 15:00")).hasSize(1)
        assertThat(split("Jan 5th, 2027 at 9am")).hasSize(1)
    }

    @Test fun `header lines are kept apart`() {
        val s = splitter.split("Schedule:\nMon 9am standup\nWed 2pm review\nFri 10am demo", now)
        assertThat(s.events).containsExactly("Mon 9am standup", "Wed 2pm review", "Fri 10am demo").inOrder()
        assertThat(s.header).isEqualTo("Schedule")
    }

    @Test fun `two times with no dates are two events`() {
        assertThat(split("Call at 3pm; dinner at 7pm")).hasSize(2)
    }

    @Test fun `parseAll uses the header when a piece has no title`() = runTest {
        val all = parser.parseAll("Netball practice:\nTuesday 4pm\nThursday 4pm")
        assertThat(all.map { it.title }).containsExactly("Netball practice", "Netball practice")
        assertThat(all.map { it.date }).containsExactly(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 10)).inOrder()
    }

    @Test fun `single event messages are untouched`() = runTest {
        val all = parser.parseAll("Hi all! Join us for Sipho's braai on Saturday at 3pm")
        assertThat(all).hasSize(1)
        assertThat(all.single().title).isEqualTo("Sipho's braai")
    }

    // ---------------------------------------------------------- repeats

    private fun repeat(text: String) = RecurrenceDetector.detect(text)?.recurrence

    @Test fun `every weekday name`() {
        assertThat(repeat("Choir every Tuesday 7pm")).isEqualTo(Recurrence(Frequency.WEEKLY, days = setOf(DayOfWeek.TUESDAY)))
        assertThat(repeat("Gym every Mon and Wed")).isEqualTo(
            Recurrence(Frequency.WEEKLY, days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
        )
        assertThat(repeat("elke Dinsdag om 7")).isEqualTo(Recurrence(Frequency.WEEKLY, days = setOf(DayOfWeek.TUESDAY)))
    }

    @Test fun `every other week`() {
        assertThat(repeat("Cleaning every other Friday")).isEqualTo(
            Recurrence(Frequency.WEEKLY, interval = 2, days = setOf(DayOfWeek.FRIDAY)),
        )
        assertThat(repeat("Book club fortnightly")?.interval).isEqualTo(2)
    }

    @Test fun `simple frequencies`() {
        assertThat(repeat("Stand-up every weekday at 9")).isEqualTo(Recurrence(Frequency.WEEKLY, days = Recurrence.WEEKDAYS))
        assertThat(repeat("Pills daily 8am")?.frequency).isEqualTo(Frequency.DAILY)
        assertThat(repeat("Rent due every month")?.frequency).isEqualTo(Frequency.MONTHLY)
        assertThat(repeat("Anniversary yearly")?.frequency).isEqualTo(Frequency.YEARLY)
        assertThat(repeat("Vergadering weekliks")?.frequency).isEqualTo(Frequency.WEEKLY)
        assertThat(repeat("Braai Saturday 3pm")).isNull()
    }

    @Test fun `repeat words are removed from the title`() = runTest {
        val p = parser.parse("Choir practice every Tuesday at 7pm")
        assertThat(p.title).isEqualTo("Choir practice")
        assertThat(p.date).isEqualTo(LocalDate.of(2026, 12, 15))
        assertThat(p.startTime).isEqualTo(LocalTime.of(19, 0))
    }

    // ---------------------------------------------------------- rrule

    @Test fun `rrule round trip`() {
        val r = Recurrence(Frequency.WEEKLY, 2, setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY))
        assertThat(r.toRRule()).isEqualTo("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,FR")
        assertThat(Recurrence.fromRRule(r.toRRule())).isEqualTo(r)
        assertThat(Recurrence.fromRRule("FREQ=DAILY")).isEqualTo(Recurrence(Frequency.DAILY))
    }

    @Test fun `unknown rrule parts are kept verbatim`() {
        val rule = "FREQ=MONTHLY;BYMONTHDAY=15;COUNT=6"
        val r = Recurrence.fromRRule(rule)
        assertThat(r.isCustom).isTrue()
        assertThat(r.toRRule()).isEqualTo(rule)
        assertThat(r.label()).isEqualTo("Custom repeat")
    }

    @Test fun `labels`() {
        assertThat(Recurrence(Frequency.WEEKLY, days = Recurrence.WEEKDAYS).label()).isEqualTo("Every weekday")
        assertThat(Recurrence(Frequency.WEEKLY, 2, setOf(DayOfWeek.FRIDAY)).label()).isEqualTo("Every 2 weeks on Fri")
        assertThat(Recurrence(Frequency.MONTHLY).label()).isEqualTo("Every month")
    }
}
