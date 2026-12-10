package com.vicariousvision.chattocalendar.data.calendar

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads and writes the Android Calendar Provider. Google Calendar syncs this store with
 * the user's Google account, so there is no login or Google API key in this app.
 * Writes work offline; the Google Calendar sync adapter uploads them later.
 *
 * Every call needs READ_CALENDAR / WRITE_CALENDAR. The UI asks before calling.
 */
@Singleton
class CalendarProviderRepository @Inject constructor(
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
) : CalendarRepository {

    override fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        runCatching { resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    override suspend fun calendars(): List<CalendarInfo> = withContext(io) {
        val cols = arrayOf(
            Calendars._ID,
            Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.ACCOUNT_NAME,
            Calendars.CALENDAR_COLOR,
            Calendars.IS_PRIMARY,
            Calendars.CALENDAR_ACCESS_LEVEL,
        )
        resolver.query(Calendars.CONTENT_URI, cols, "${Calendars.VISIBLE} = 1", null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        CalendarInfo(
                            id = c.getLong(0),
                            name = c.getString(1) ?: "Calendar",
                            accountName = c.getString(2) ?: "",
                            color = c.getInt(3),
                            isPrimary = c.getInt(4) == 1,
                            isWritable = c.getInt(5) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    override suspend fun eventsBetween(start: Instant, end: Instant): List<CalendarEvent> = withContext(io) {
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, start.toEpochMilli())
            ContentUris.appendId(it, end.toEpochMilli())
        }.build()
        val cols = arrayOf(
            Instances.EVENT_ID,
            Instances.TITLE,
            Instances.BEGIN,
            Instances.END,
            Instances.ALL_DAY,
            Instances.EVENT_LOCATION,
            Instances.CALENDAR_ID,
            Instances.CALENDAR_DISPLAY_NAME,
            Instances.DISPLAY_COLOR,
        )
        val selection = "${Instances.VISIBLE} = 1 AND ${Instances.STATUS} != ${Events.STATUS_CANCELED}"
        resolver.query(uri, cols, selection, null, "${Instances.BEGIN} ASC")?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val allDay = c.getInt(4) == 1
                    add(
                        CalendarEvent(
                            eventId = c.getLong(0),
                            title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "(No title)",
                            start = providerTime(c.getLong(2), allDay),
                            end = providerTime(c.getLong(3), allDay),
                            allDay = allDay,
                            location = c.getString(5)?.takeIf { it.isNotBlank() },
                            calendarId = c.getLong(6),
                            calendarName = c.getString(7) ?: "",
                            color = c.getInt(8),
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    override suspend fun insert(draft: EventDraft): Long = withContext(io) {
        val z = ZoneId.systemDefault()
        val values = ContentValues().apply {
            put(Events.CALENDAR_ID, draft.calendarId)
            put(Events.TITLE, draft.title)
            draft.location?.let { put(Events.EVENT_LOCATION, it) }
            draft.notes?.let { put(Events.DESCRIPTION, it) }
            if (draft.allDay) {
                // The provider requires all-day events at UTC midnight with a UTC time zone.
                put(Events.ALL_DAY, 1)
                put(Events.EVENT_TIMEZONE, "UTC")
                put(Events.DTSTART, draft.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                put(Events.DTEND, draft.date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            } else {
                val startAt = draft.date.atTime(draft.startTime).atZone(z)
                var endAt = draft.date.atTime(draft.endTime).atZone(z)
                if (!endAt.isAfter(startAt)) endAt = endAt.plusDays(1) // e.g. 22:00 to 01:00
                put(Events.EVENT_TIMEZONE, z.id)
                put(Events.DTSTART, startAt.toInstant().toEpochMilli())
                put(Events.DTEND, endAt.toInstant().toEpochMilli())
            }
        }
        val uri = resolver.insert(Events.CONTENT_URI, values)
            ?: error("The calendar app refused the event. Is the calendar read-only?")
        val id = ContentUris.parseId(uri)

        draft.reminderMinutes?.let { minutes ->
            resolver.insert(
                Reminders.CONTENT_URI,
                ContentValues().apply {
                    put(Reminders.EVENT_ID, id)
                    put(Reminders.MINUTES, minutes)
                    put(Reminders.METHOD, Reminders.METHOD_ALERT)
                },
            )
        }
        id
    }

    override suspend fun delete(eventId: Long) {
        withContext(io) {
            resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null)
        }
    }

    /** All-day events are stored as UTC midnights; shift them to local midnight for display/conflicts. */
    private fun providerTime(millis: Long, allDay: Boolean): Instant {
        val i = Instant.ofEpochMilli(millis)
        if (!allDay) return i
        return i.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant()
    }
}
