package com.vicariousvision.chattocalendar.domain.parser

import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.domain.model.ParseSource
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class LayeredMessageParserTest {

    private val zone = ZoneId.of("Africa/Johannesburg")
    private val clock = Clock.fixed(ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, zone).toInstant(), zone)

    private class FakeSource(val result: EntityResult?) : EntityDateTimeSource {
        override suspend fun extract(text: String, now: ZonedDateTime) = result
    }

    private class ThrowingSource : EntityDateTimeSource {
        override suspend fun extract(text: String, now: ZonedDateTime): EntityResult = error("no play services")
    }

    @Test fun `uses ML Kit when it finds a date`() = runTest {
        val ml = EntityResult(LocalDate.of(2026, 12, 20), LocalTime.of(11, 0), null, "Kirstenbosch", emptyList())
        val p = LayeredMessageParser(FakeSource(ml), RuleBasedDateTimeParser(), clock).parse("Picnic sometime soon")
        assertThat(p.source).isEqualTo(ParseSource.ML_KIT)
        assertThat(p.date).isEqualTo(LocalDate.of(2026, 12, 20))
        assertThat(p.startTime).isEqualTo(LocalTime.of(11, 0))
        assertThat(p.location).isEqualTo("Kirstenbosch")
    }

    @Test fun `ML Kit day only borrows time from rules on the same day`() = runTest {
        val ml = EntityResult(LocalDate.of(2026, 12, 12), null, null, null, emptyList())
        val p = LayeredMessageParser(FakeSource(ml), RuleBasedDateTimeParser(), clock).parse("Braai Saturday 3-5pm")
        assertThat(p.startTime).isEqualTo(LocalTime.of(15, 0))
        assertThat(p.endTime).isEqualTo(LocalTime.of(17, 0))
    }

    @Test fun `falls back to rules without a model`() = runTest {
        val p = LayeredMessageParser(FakeSource(null), RuleBasedDateTimeParser(), clock).parse("Braai Saturday 3pm")
        assertThat(p.source).isEqualTo(ParseSource.RULES)
        assertThat(p.date).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(p.title).isEqualTo("Braai")
    }

    @Test fun `falls back to rules when the model throws`() = runTest {
        val p = LayeredMessageParser(ThrowingSource(), RuleBasedDateTimeParser(), clock).parse("Gym tomorrow 6am")
        assertThat(p.source).isEqualTo(ParseSource.RULES)
        assertThat(p.startTime).isEqualTo(LocalTime.of(6, 0))
    }

    @Test fun `works with no model at all`() = runTest {
        val p = LayeredMessageParser(null, RuleBasedDateTimeParser(), clock).parse("Hello there")
        assertThat(p.source).isEqualTo(ParseSource.NONE)
        assertThat(p.date).isNull()
        assertThat(p.title).isEqualTo("Hello there")
    }
}
