package com.vicariousvision.chattocalendar.domain.repository

import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.model.SharedContent
import com.vicariousvision.chattocalendar.domain.model.StoredEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** The phone's calendars. Backed by the Android Calendar Provider, which Google Calendar syncs. */
interface CalendarRepository {
    /** Emits once now, then again whenever any calendar on the device changes. */
    fun changes(): Flow<Unit>
    suspend fun calendars(): List<CalendarInfo>
    suspend fun eventsBetween(start: Instant, end: Instant): List<CalendarEvent>
    /** Reads one event for editing, or null if it is gone. */
    suspend fun event(eventId: Long): StoredEvent?
    /** Returns the new event id. */
    suspend fun insert(draft: EventDraft): Long
    /** Replaces an event's fields and reminder. For a series this changes every occurrence. */
    suspend fun update(eventId: Long, draft: EventDraft)
    /** Deletes the event, or the whole series if it repeats. */
    suspend fun delete(eventId: Long)
    /** Removes one occurrence of a repeating event, keeping the rest. */
    suspend fun deleteOccurrence(eventId: Long, occurrenceStart: Instant)
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setDefaultCalendar(id: Long)
    suspend fun setDefaultReminder(minutes: Int?)
    suspend fun setDefaultDuration(minutes: Int)
}

/** Hands content from the share intent, the clipboard or the photo picker to the Review screen. */
interface PendingShareRepository {
    val pending: StateFlow<SharedContent?>
    fun offer(content: SharedContent)
    fun offer(text: String) = offer(SharedContent.Text(text))
    /** Returns the content and clears it, so a screen rotation does not re-import it. */
    fun consume(): SharedContent?
}

/** Reads text from a picture (a screenshot of an invite). */
interface ImageTextReader {
    /** Throws when the image cannot be opened or read. */
    suspend fun read(uri: String): String
}

/** Redraws the home-screen widget after the calendar changes. */
fun interface WidgetRefresher {
    suspend fun refresh()
}
