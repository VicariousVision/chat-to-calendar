package com.vicariousvision.chattocalendar.testing

import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.model.StoredEvent
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import com.vicariousvision.chattocalendar.domain.repository.ImageTextReader
import com.vicariousvision.chattocalendar.domain.repository.SettingsRepository
import com.vicariousvision.chattocalendar.domain.repository.WidgetRefresher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import java.time.Instant

class FakeCalendars(var existing: List<CalendarEvent> = emptyList()) : CalendarRepository {
    val inserted = mutableListOf<EventDraft>()
    val updated = mutableListOf<Pair<Long, EventDraft>>()
    val deleted = mutableListOf<Long>()
    val deletedOccurrences = mutableListOf<Pair<Long, Instant>>()
    var stored: Map<Long, StoredEvent> = emptyMap()
    var lastQuery: Pair<Instant, Instant>? = null

    override fun changes(): Flow<Unit> = flowOf(Unit)
    override suspend fun calendars() = listOf(
        CalendarInfo(1, "Holidays", "x", 0, isPrimary = false, isWritable = false),
        CalendarInfo(2, "Work", "me@work.com", 0, isPrimary = true, isWritable = true),
        CalendarInfo(3, "me@gmail.com", "me@gmail.com", 0, isPrimary = true, isWritable = true),
    )
    override suspend fun eventsBetween(start: Instant, end: Instant): List<CalendarEvent> {
        lastQuery = start to end
        return existing.filter { it.start.isBefore(end) && start.isBefore(it.end) }
    }
    override suspend fun event(eventId: Long) = stored[eventId]
    override suspend fun insert(draft: EventDraft): Long { inserted += draft; return 99 }
    override suspend fun update(eventId: Long, draft: EventDraft) { updated += eventId to draft }
    override suspend fun delete(eventId: Long) { deleted += eventId }
    override suspend fun deleteOccurrence(eventId: Long, occurrenceStart: Instant) {
        deletedOccurrences += eventId to occurrenceStart
    }
}

class FakeSettings(initial: AppSettings = AppSettings()) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state
    override suspend fun setDefaultCalendar(id: Long) = state.update { it.copy(defaultCalendarId = id) }
    override suspend fun setDefaultReminder(minutes: Int?) = state.update { it.copy(defaultReminderMinutes = minutes) }
    override suspend fun setDefaultDuration(minutes: Int) = state.update { it.copy(defaultDurationMinutes = minutes) }
}

class FakeImageReader(private val result: () -> String) : ImageTextReader {
    val read = mutableListOf<String>()
    override suspend fun read(uri: String): String { read += uri; return result() }
}

class CountingWidget : WidgetRefresher {
    var count = 0
    override suspend fun refresh() { count++ }
}
