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
import com.vicariousvision.chattocalendar.domain.IcalDate
import com.vicariousvision.chattocalendar.domain.IcalDuration
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import com.vicariousvision.chattocalendar.domain.model.StoredEvent
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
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
 * Provider rules are listed in docs/Dev reference.md ("Calendar Provider gotchas").
 */
@Singleton
class CalendarProviderRepository @Inject constructor(
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher,
) : CalendarRepository {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    override fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val registered = runCatching {
            resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        }.isSuccess
        trySend(Unit)
        awaitClose { if (registered) resolver.unregisterContentObserver(observer) }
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
            Instances.RRULE,
            Instances.ORIGINAL_ID,
        )
        // STATUS is NULL until a sync adapter sets it (e.g. events this app just saved), and in SQL
        // "NULL != 2" is not true, so NULL must be allowed explicitly. Found by the device tests.
        val selection = "${Instances.VISIBLE} = 1 AND " +
            "(${Instances.STATUS} IS NULL OR ${Instances.STATUS} != ${Events.STATUS_CANCELED})"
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
                            isRecurring = !c.getString(9).isNullOrBlank() || !c.isNull(10),
                        ),
                    )
                }
            }
        }.orEmpty()
            // The provider's window is inclusive at both ends, so an event starting exactly at
            // `end` comes back too. Keep the app's half-open [start, end) rule. Zero-length
            // events at `start` are kept.
            .filter { it.start.isBefore(end) && (it.end.isAfter(start) || it.start == start) }
    }

    override suspend fun event(eventId: Long): StoredEvent? = withContext(io) {
        val cols = arrayOf(
            Events.TITLE, Events.DTSTART, Events.DTEND, Events.DURATION, Events.ALL_DAY,
            Events.EVENT_LOCATION, Events.DESCRIPTION, Events.CALENDAR_ID, Events.RRULE, Events.ORIGINAL_ID,
        )
        val row = resolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), cols, null, null, null)
            ?.use { c -> if (!c.moveToFirst()) null else c.run {
                val allDay = getInt(4) == 1
                val startMs = getLong(1)
                val endMs = if (!isNull(2)) getLong(2)
                else startMs + 1000 * (IcalDuration.parseSeconds(getString(3)) ?: 3600L)
                val rrule = getString(8)?.takeIf { it.isNotBlank() }
                StoredRow(
                    title = getString(0).orEmpty(),
                    start = providerTime(startMs, allDay),
                    end = providerTime(endMs, allDay),
                    allDay = allDay,
                    location = getString(5)?.takeIf { it.isNotBlank() },
                    notes = getString(6)?.takeIf { it.isNotBlank() },
                    calendarId = getLong(7),
                    rrule = rrule,
                    isException = !isNull(9),
                )
            } } ?: return@withContext null

        val reminder = resolver.query(
            Reminders.CONTENT_URI, arrayOf(Reminders.MINUTES),
            "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()), "${Reminders.MINUTES} ASC",
        )?.use { c -> if (c.moveToFirst()) c.getInt(0) else null }

        val s = row.start.atZone(zone)
        val e = row.end.atZone(zone)
        StoredEvent(
            eventId = eventId,
            draft = EventDraft(
                title = row.title,
                date = s.toLocalDate(),
                startTime = if (row.allDay) LocalTime.of(9, 0) else s.toLocalTime(),
                endTime = if (row.allDay) LocalTime.of(10, 0) else e.toLocalTime(),
                allDay = row.allDay,
                location = row.location,
                notes = row.notes,
                calendarId = row.calendarId,
                reminderMinutes = reminder,
                recurrence = row.rrule?.let(Recurrence::fromRRule),
            ),
            isRecurring = row.rrule != null || row.isException,
        )
    }

    private data class StoredRow(
        val title: String, val start: Instant, val end: Instant, val allDay: Boolean, val location: String?,
        val notes: String?, val calendarId: Long, val rrule: String?, val isException: Boolean,
    )

    override suspend fun insert(draft: EventDraft): Long = withContext(io) {
        val values = eventValues(draft).apply { put(Events.CALENDAR_ID, draft.calendarId) }
        val uri = resolver.insert(Events.CONTENT_URI, values)
            ?: error("The calendar app refused the event. Is the calendar read-only?")
        val id = ContentUris.parseId(uri)
        writeReminder(id, draft.reminderMinutes, replace = false)
        id
    }

    override suspend fun update(eventId: Long, draft: EventDraft) {
        withContext(io) {
            val values = eventValues(draft).apply { put(Events.CALENDAR_ID, draft.calendarId) }
            val n = resolver.update(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), values, null, null)
            check(n > 0) { "The event could not be changed. It may have been deleted." }
            writeReminder(eventId, draft.reminderMinutes, replace = true)
        }
    }

    override suspend fun delete(eventId: Long) {
        withContext(io) {
            // A changed single occurrence points at its series; "delete all" removes the series.
            val seriesId = originalId(eventId) ?: eventId
            resolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, seriesId), null, null)
        }
    }

    override suspend fun deleteOccurrence(eventId: Long, occurrenceStart: Instant) {
        withContext(io) {
            val row = seriesRow(eventId) ?: error("This event no longer exists.")
            val uri = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)
            val instanceMs = occurrenceStartMillis(row.allDay, occurrenceStart)
            when {
                row.isException -> {
                    // Already a one-off exception row: cancel it, so the original time does not come back.
                    val v = ContentValues().apply { put(Events.STATUS, Events.STATUS_CANCELED) }
                    resolver.update(uri, v, null, null)
                }
                row.synced -> {
                    // Documented way for synced series: insert a cancelled exception.
                    val v = ContentValues().apply {
                        put(Events.ORIGINAL_INSTANCE_TIME, instanceMs)
                        put(Events.STATUS, Events.STATUS_CANCELED)
                    }
                    resolver.insert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, eventId), v)
                        ?: error("Could not remove this occurrence.")
                }
                else -> {
                    // Not synced yet (new, offline, or a phone-only calendar). Android's exception
                    // path re-expands only the exception row here, which hides EVERY occurrence
                    // (AOSP CalendarInstancesHelper: "passing rowId is wrong if this is an exception").
                    // An EXDATE on the series is re-expanded correctly and syncs as a normal exclusion.
                    val exdate = listOfNotNull(row.exdate?.takeIf { it.isNotBlank() }, IcalDate.utc(instanceMs))
                        .joinToString(",")
                    // The provider only rebuilds instances when the update carries DTSTART and RRULE
                    // (CalendarInstancesHelper.updateInstancesLocked returns early without DTSTART),
                    // so the unchanged timing fields are sent again with the new EXDATE.
                    val v = ContentValues().apply {
                        put(Events.EXDATE, exdate)
                        put(Events.DTSTART, row.dtstart)
                        put(Events.RRULE, row.rrule)
                        put(Events.DURATION, row.duration)
                        put(Events.EVENT_TIMEZONE, row.timezone)
                        put(Events.ALL_DAY, if (row.allDay) 1 else 0)
                    }
                    check(resolver.update(uri, v, null, null) > 0) { "Could not remove this occurrence." }
                }
            }
        }
    }

    private data class SeriesRow(
        val allDay: Boolean, val synced: Boolean, val isException: Boolean, val exdate: String?,
        val dtstart: Long, val rrule: String?, val duration: String?, val timezone: String?,
    )

    private fun seriesRow(eventId: Long): SeriesRow? = resolver.query(
        ContentUris.withAppendedId(Events.CONTENT_URI, eventId),
        arrayOf(
            Events.ALL_DAY, Events._SYNC_ID, Events.ORIGINAL_ID, Events.EXDATE,
            Events.DTSTART, Events.RRULE, Events.DURATION, Events.EVENT_TIMEZONE,
        ),
        null, null, null,
    )?.use { c ->
        if (!c.moveToFirst()) null
        else SeriesRow(
            allDay = c.getInt(0) == 1,
            synced = !c.getString(1).isNullOrBlank(),
            isException = !c.isNull(2),
            exdate = c.getString(3),
            dtstart = c.getLong(4),
            rrule = c.getString(5),
            duration = c.getString(6),
            timezone = c.getString(7),
        )
    }

    // ------------------------------------------------------------------ helpers

    private fun eventValues(draft: EventDraft): ContentValues = ContentValues().apply {
        put(Events.TITLE, draft.title)
        put(Events.EVENT_LOCATION, draft.location)
        put(Events.DESCRIPTION, draft.notes)
        val startMs: Long
        val lengthMs: Long
        if (draft.allDay) {
            // The provider requires all-day events at UTC midnight with a UTC time zone.
            put(Events.ALL_DAY, 1)
            put(Events.EVENT_TIMEZONE, "UTC")
            startMs = draft.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            lengthMs = Duration.ofDays(1).toMillis()
        } else {
            val startAt = draft.date.atTime(draft.startTime).atZone(zone)
            var endAt = draft.date.atTime(draft.endTime).atZone(zone)
            if (!endAt.isAfter(startAt)) endAt = endAt.plusDays(1) // e.g. 22:00 to 01:00
            put(Events.ALL_DAY, 0)
            put(Events.EVENT_TIMEZONE, zone.id)
            startMs = startAt.toInstant().toEpochMilli()
            lengthMs = endAt.toInstant().toEpochMilli() - startMs
        }
        put(Events.DTSTART, startMs)
        val rule = draft.recurrence
        if (rule == null) {
            put(Events.DTEND, startMs + lengthMs)
            putNull(Events.RRULE)
            putNull(Events.DURATION)
        } else {
            // Repeating events must use DURATION instead of DTEND.
            putNull(Events.DTEND)
            put(Events.RRULE, rule.toRRule())
            put(
                Events.DURATION,
                if (draft.allDay) IcalDuration.ofDays(1) else IcalDuration.ofSeconds(lengthMs / 1000),
            )
        }
    }

    private fun writeReminder(eventId: Long, minutes: Int?, replace: Boolean) {
        if (replace) {
            resolver.delete(Reminders.CONTENT_URI, "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()))
        }
        if (minutes == null) return
        resolver.insert(
            Reminders.CONTENT_URI,
            ContentValues().apply {
                put(Reminders.EVENT_ID, eventId)
                put(Reminders.MINUTES, minutes)
                put(Reminders.METHOD, Reminders.METHOD_ALERT)
            },
        )
    }

    private fun originalId(eventId: Long): Long? = resolver.query(
        ContentUris.withAppendedId(Events.CONTENT_URI, eventId), arrayOf(Events.ORIGINAL_ID), null, null, null,
    )?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    /** All-day instances are shown at local midnight; the provider keys them by UTC midnight. */
    private fun occurrenceStartMillis(allDay: Boolean, shown: Instant): Long =
        if (allDay) shown.atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        else shown.toEpochMilli()

    /** All-day events are stored as UTC midnights; shift them to local midnight for display/conflicts. */
    private fun providerTime(millis: Long, allDay: Boolean): Instant {
        val i = Instant.ofEpochMilli(millis)
        if (!allDay) return i
        return i.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(zone).toInstant()
    }
}
