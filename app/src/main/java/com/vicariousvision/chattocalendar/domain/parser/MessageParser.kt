package com.vicariousvision.chattocalendar.domain.parser

import com.vicariousvision.chattocalendar.domain.model.ParseSource
import com.vicariousvision.chattocalendar.domain.model.ParsedMessage
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Turns raw message text into event guesses. */
interface MessageParser {
    /** One event for the whole message. */
    suspend fun parse(text: String): ParsedMessage

    /** Every event in the message. Most messages hold one; lists like "Mon 9am…, Wed 2pm…" hold several. */
    suspend fun parseAll(text: String): List<ParsedMessage>
}

/** What an on-device entity model (ML Kit) found. Implemented in the data layer. */
data class EntityResult(
    val date: LocalDate?,
    val start: LocalTime?,
    val end: LocalTime?,
    val address: String?,
    val spans: List<IntRange>,
)

interface EntityDateTimeSource {
    /** Returns null when the model is not available (no Play Services, no model yet, offline, error). */
    suspend fun extract(text: String, now: ZonedDateTime): EntityResult?
}

/**
 * Layered parser: ML Kit first (best on odd phrasing), the rule parser second (always works),
 * and finally an empty result so Review opens with the text for manual entry.
 */
class LayeredMessageParser(
    private val entitySource: EntityDateTimeSource?,
    private val rules: RuleBasedDateTimeParser,
    private val clock: Clock,
) : MessageParser {

    private val splitter = MultiEventSplitter(rules)

    override suspend fun parse(text: String): ParsedMessage = parseClean(MessageCleaner.clean(text))

    override suspend fun parseAll(text: String): List<ParsedMessage> {
        val clean = MessageCleaner.clean(text)
        val split = splitter.split(clean, ZonedDateTime.now(clock).toLocalDateTime())
        if (split.events.size < 2) return listOf(parseClean(clean))
        val headerTitle = split.header?.let { TitleExtractor.extract(it, emptyList()) }
            ?.takeIf { it != TitleExtractor.FALLBACK }
        return split.events.map { part ->
            val p = parseClean(part)
            if (p.title == TitleExtractor.FALLBACK && headerTitle != null) p.copy(title = headerTitle) else p
        }
    }

    private suspend fun parseClean(clean: String): ParsedMessage {
        val now = ZonedDateTime.now(clock)
        val ruled = rules.parse(clean, now.toLocalDateTime())
        val ml = runCatching { entitySource?.extract(clean, now) }.getOrNull()
        val repeat = RecurrenceDetector.detect(clean)

        val date: LocalDate?
        val start: LocalTime?
        val end: LocalTime?
        val source: ParseSource
        when {
            ml?.date != null -> {
                date = ml.date
                val rulesAgree = ruled.date == null || ruled.date == ml.date
                start = ml.start ?: ruled.start.takeIf { rulesAgree }
                end = ml.end ?: ruled.end.takeIf { rulesAgree && ruled.start == start }
                source = ParseSource.ML_KIT
            }
            !ruled.isEmpty -> {
                date = ruled.date
                start = ruled.start
                end = ruled.end
                source = ParseSource.RULES
            }
            else -> {
                date = null; start = null; end = null
                source = ParseSource.NONE
            }
        }

        val spans = ruled.spans + (ml?.spans ?: emptyList()) + listOfNotNull(repeat?.span)
        return ParsedMessage(
            title = TitleExtractor.extract(clean, spans),
            date = date,
            startTime = start,
            endTime = end,
            location = ml?.address ?: LocationExtractor.extract(clean),
            source = source,
            recurrence = repeat?.recurrence?.let { r -> date?.let { RecurrenceDetector.withDay(r, it.dayOfWeek) } ?: r },
            sourceText = clean,
        )
    }
}
