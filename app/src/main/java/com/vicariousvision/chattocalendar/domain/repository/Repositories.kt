package com.vicariousvision.chattocalendar.domain.repository

import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant

/** The phone's calendars. Backed by the Android Calendar Provider, which Google Calendar syncs. */
interface CalendarRepository {
    /** Emits once now, then again whenever any calendar on the device changes. */
    fun changes(): Flow<Unit>
    suspend fun calendars(): List<CalendarInfo>
    suspend fun eventsBetween(start: Instant, end: Instant): List<CalendarEvent>
    /** Returns the new event id. */
    suspend fun insert(draft: EventDraft): Long
    suspend fun delete(eventId: Long)
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setDefaultCalendar(id: Long)
    suspend fun setDefaultReminder(minutes: Int?)
    suspend fun setDefaultDuration(minutes: Int)
}

/** Hands text from the share intent (or the clipboard) to the Review screen. */
interface PendingShareRepository {
    val pending: StateFlow<String?>
    fun offer(text: String)
    /** Returns the text and clears it, so a screen rotation does not re-import it. */
    fun consume(): String?
}
