package com.vicariousvision.chattocalendar.data.parser

import com.google.mlkit.nl.entityextraction.DateTimeEntity
import com.google.mlkit.nl.entityextraction.Entity
import com.google.mlkit.nl.entityextraction.EntityExtraction
import com.google.mlkit.nl.entityextraction.EntityExtractionParams
import com.google.mlkit.nl.entityextraction.EntityExtractor
import com.google.mlkit.nl.entityextraction.EntityExtractorOptions
import com.vicariousvision.chattocalendar.domain.parser.EntityDateTimeSource
import com.vicariousvision.chattocalendar.domain.parser.EntityResult
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZonedDateTime
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Google ML Kit Entity Extraction: a small on-device model (a few MB, not an LLM) that
 * finds dates, times and addresses. It needs Google Play Services and a one-time model
 * download. Any failure returns null and the rule parser takes over.
 */
@Singleton
class MlKitEntitySource @Inject constructor() : EntityDateTimeSource {

    private val extractor: EntityExtractor? = runCatching {
        EntityExtraction.getClient(EntityExtractorOptions.Builder(EntityExtractorOptions.ENGLISH).build())
    }.getOrNull()

    @Volatile
    private var ready = false

    /** Called at app start so the model is on the phone before the user is offline. */
    suspend fun warmUp() {
        ensureModel(timeoutMs = 120_000)
    }

    override suspend fun extract(text: String, now: ZonedDateTime): EntityResult? {
        val client = extractor ?: return null
        if (!ensureModel(timeoutMs = 3_000)) return null

        val params = EntityExtractionParams.Builder(text)
            .setReferenceTime(now.toInstant().toEpochMilli())
            .setReferenceTimeZone(TimeZone.getTimeZone(now.zone))
            .setEntityTypesFilter(setOf(Entity.TYPE_DATE_TIME, Entity.TYPE_ADDRESS))
            .build()
        val annotations = withTimeoutOrNull(3_000) { client.annotate(params).await() } ?: return null

        val times = mutableListOf<Pair<ZonedDateTime, Boolean>>() // (when, hasTime)
        var address: String? = null
        val spans = mutableListOf<IntRange>()
        for (a in annotations) {
            for (e in a.entities) {
                when (e.type) {
                    Entity.TYPE_DATE_TIME -> {
                        val dt = e.asDateTimeEntity() ?: continue
                        val z = Instant.ofEpochMilli(dt.timestampMillis).atZone(now.zone)
                        times += z to (dt.dateTimeGranularity >= DateTimeEntity.GRANULARITY_HOUR)
                        spans += a.start until a.end
                    }
                    Entity.TYPE_ADDRESS -> if (address == null) address = a.annotatedText.trim()
                }
            }
        }
        if (times.isEmpty()) return EntityResult(null, null, null, address, spans)

        val (first, firstHasTime) = times.first()
        // A second time on the same day after the first is the end of a range ("3pm to 5pm").
        val end = times.drop(1).firstOrNull { (t, hasTime) ->
            hasTime && t.toLocalDate() == first.toLocalDate() && t.isAfter(first)
        }?.first
        return EntityResult(
            date = first.toLocalDate(),
            start = if (firstHasTime) first.toLocalTime().withSecond(0).withNano(0) else null,
            end = end?.toLocalTime()?.withSecond(0)?.withNano(0),
            address = address,
            spans = spans,
        )
    }

    private suspend fun ensureModel(timeoutMs: Long): Boolean {
        if (ready) return true
        val client = extractor ?: return false
        val ok = withTimeoutOrNull(timeoutMs) {
            runCatching { client.downloadModelIfNeeded().await() }.isSuccess
        } ?: false
        ready = ok
        return ok
    }
}
