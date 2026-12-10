package com.vicariousvision.chattocalendar.domain.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Afrikaans and isiZulu day, month and time words. "Now" is Thursday 10 Dec 2026, 10:00. */
class LanguagesTest {

    private val now = LocalDateTime.of(2026, 12, 10, 10, 0)
    private val parser = RuleBasedDateTimeParser()
    private fun p(text: String) = parser.parse(text, now)
    private fun title(text: String): String {
        val clean = MessageCleaner.clean(text)
        return TitleExtractor.extract(clean, parser.parse(clean, now).spans)
    }

    // ---------------------------------------------------------- Afrikaans

    @Test fun `afrikaans weekday and om time`() {
        val r = p("Braai op Saterdag om 3")
        assertThat(r.date).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(r.start).isEqualTo(LocalTime.of(15, 0))
    }

    @Test fun `afrikaans month with ordinal`() {
        assertThat(p("Partytjie op 14de Desember").date).isEqualTo(LocalDate.of(2026, 12, 14))
        assertThat(p("Vergadering 3 Maart 2027 om 09:00").date).isEqualTo(LocalDate.of(2027, 3, 3))
    }

    @Test fun `afrikaans nm and vm markers`() {
        assertThat(p("Kerk Sondag 9vm").start).isEqualTo(LocalTime.of(9, 0))
        assertThat(p("Ete vrydag 7nm").start).isEqualTo(LocalTime.of(19, 0))
    }

    @Test fun `more means tomorrow but goeie more is a greeting`() {
        assertThat(p("Sien jou môre om 10").date).isEqualTo(LocalDate.of(2026, 12, 11))
        val r = p("Goeie môre! Braai op Saterdag")
        assertThat(r.date).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(r.start).isNull()
    }

    @Test fun `afrikaans relative days`() {
        assertThat(p("Vanaand by ons").start).isEqualTo(LocalTime.of(19, 0))
        assertThat(p("Vandag 15h00").date).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(p("Oormôre koffie").date).isEqualTo(LocalDate.of(2026, 12, 12))
    }

    @Test fun `volgende skips today`() {
        assertThat(p("volgende Donderdag").date).isEqualTo(LocalDate.of(2026, 12, 17))
    }

    @Test fun `afrikaans title drops greeting and invite`() {
        assertThat(title("Hallo almal! Jy is genooi na Anja se partytjie op Saterdag")).isEqualTo("Anja se partytjie")
    }

    // ---------------------------------------------------------- isiZulu

    @Test fun `zulu weekday with prefix`() {
        assertThat(p("Umhlangano ngoMgqibelo ngo-10").date).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(p("uLwesihlanu").date).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(p("ngeSonto").date).isEqualTo(LocalDate.of(2026, 12, 13))
    }

    @Test fun `zulu bare hour with ngo`() {
        assertThat(p("Umhlangano ngoMgqibelo ngo-10").start).isEqualTo(LocalTime.of(10, 0))
    }

    @Test fun `zulu months`() {
        assertThat(p("Umshado 20 kuZibandlela").date).isEqualTo(LocalDate.of(2026, 12, 20))
        assertThat(p("15 uMasingana 2027").date).isEqualTo(LocalDate.of(2027, 1, 15))
    }

    @Test fun `zulu today and tomorrow`() {
        assertThat(p("kusasa 14:00").date).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(p("namuhla 16:00").date).isEqualTo(LocalDate.of(2026, 12, 10))
    }

    @Test fun `isonto alone is not sunday`() {
        assertThat(p("Siya esontweni isonto lonke").date).isNull()
    }

    @Test fun `zulu greeting is dropped from title`() {
        assertThat(title("Sawubona! Umhlangano ngoMgqibelo ngo-10")).isEqualTo("Umhlangano")
    }

    @Test fun `kumar is not march`() {
        assertThat(p("Call Kumar 5 later").date).isNull()
    }
}
