package com.vicariousvision.chattocalendar.domain.parser

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDateTime

class ExtractorsTest {

    private val now = LocalDateTime.of(2026, 12, 10, 10, 0)
    private val rules = RuleBasedDateTimeParser()

    private fun title(text: String): String {
        val clean = MessageCleaner.clean(text)
        return TitleExtractor.extract(clean, rules.parse(clean, now).spans)
    }

    @Test fun `title drops greeting invite and date words`() {
        assertThat(title("Hi all! Join us for Sipho's braai on Saturday at 3pm")).isEqualTo("Sipho's braai")
    }

    @Test fun `title keeps the place`() {
        assertThat(title("Dinner at Nando's on Friday 7pm")).isEqualTo("Dinner at Nando's")
    }

    @Test fun `title from first meaningful line`() {
        assertThat(title("Book club 📚\nThursday 18:00\nBring snacks")).isEqualTo("Book club 📚")
    }

    @Test fun `title strips question form`() {
        assertThat(title("Are you free for coffee tomorrow at 10?")).isEqualTo("Coffee")
    }

    @Test fun `title falls back when only a date`() {
        assertThat(title("Saturday 3pm")).isEqualTo(TitleExtractor.FALLBACK)
    }

    @Test fun `title is truncated on a word`() {
        val t = title("This is a really long message about the annual general meeting of the residents association on Monday")
        assertThat(t.length).isAtMost(TitleExtractor.MAX_LENGTH + 1)
        assertThat(t).endsWith("…")
    }

    @Test fun `cleaner strips whatsapp copy headers`() {
        val raw = "[09/12/2026, 21:04] Thandi: Braai Saturday 2pm\n[09/12/2026, 21:05] Thandi: bring meat"
        assertThat(MessageCleaner.clean(raw)).isEqualTo("Braai Saturday 2pm\nbring meat")
    }

    @Test fun `cleaner strips android export headers`() {
        assertThat(MessageCleaner.clean("09/12/2026, 21:04 - Thandi: Party at 8pm")).isEqualTo("Party at 8pm")
    }

    @Test fun `header date is not read as the event date`() {
        val clean = MessageCleaner.clean("[09/12/2026, 21:04] Thandi: Braai on Saturday")
        assertThat(rules.parse(clean, now).date).isEqualTo(java.time.LocalDate.of(2026, 12, 12))
    }

    @Test fun `location from label`() {
        assertThat(LocationExtractor.extract("Party Friday\nVenue: 12 Long Street, Cape Town")).isEqualTo("12 Long Street, Cape Town")
    }

    @Test fun `location from at capitalised`() {
        assertThat(LocationExtractor.extract("Dinner at Nando's Sea Point on Friday")).isEqualTo("Nando's Sea Point")
    }

    @Test fun `location ignores at time and weekday`() {
        assertThat(LocationExtractor.extract("Meet at 3pm on Saturday")).isNull()
        assertThat(LocationExtractor.extract("See you at Saturday")).isNull()
    }

    @Test fun `location from at sign`() {
        assertThat(LocationExtractor.extract("Coffee @ Truth Coffee, 10am")).isEqualTo("Truth Coffee")
    }
}
