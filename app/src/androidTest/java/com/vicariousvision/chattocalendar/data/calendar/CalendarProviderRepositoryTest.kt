package com.vicariousvision.chattocalendar.data.calendar

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.model.Frequency
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Runs against the real Android Calendar Provider on an emulator, in a throw-away local
 * calendar, so the provider rules (DURATION for repeats, exceptions, UTC all-day) are checked.
 */
@RunWith(AndroidJUnit4::class)
class CalendarProviderRepositoryTest {

    @get:Rule
    val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

    private val resolver: ContentResolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
    private val repo = CalendarProviderRepository(resolver, Dispatchers.IO)
    private val zone = ZoneId.systemDefault()
    private var calendarId = -1L

    private fun asSyncAdapter() = Calendars.CONTENT_URI.buildUpon()
        .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(Calendars.ACCOUNT_NAME, ACCOUNT)
        .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
        .build()

    @Before fun createCalendar() {
        val v = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, ACCOUNT)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, "chat2cal-test")
            put(Calendars.CALENDAR_DISPLAY_NAME, "Chat2Cal test")
            put(Calendars.CALENDAR_COLOR, 0xFF1B6B4F.toInt())
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, ACCOUNT)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
            put(Calendars.CALENDAR_TIME_ZONE, zone.id)
        }
        calendarId = ContentUris.parseId(resolver.insert(asSyncAdapter(), v)!!)
    }

    @After fun deleteCalendar() {
        resolver.delete(ContentUris.withAppendedId(asSyncAdapter(), calendarId), null, null)
    }

    private val monday = LocalDate.now(zone).plusDays(7).with(java.time.DayOfWeek.MONDAY)

    private fun draft(
        title: String = "Standup",
        recurrence: Recurrence? = null,
        allDay: Boolean = false,
        reminder: Int? = 30,
    ) = EventDraft(
        title, monday, LocalTime.of(9, 0), LocalTime.of(9, 15), allDay, "Room 1", "notes",
        calendarId, reminder, recurrence,
    )

    private suspend fun ownEvents(days: Long) = repo.eventsBetween(
        monday.atStartOfDay(zone).toInstant(),
        monday.plusDays(days).atStartOfDay(zone).toInstant(),
    ).filter { it.calendarId == calendarId }

    @Test fun calendarIsListedAsWritable() = runTest {
        assertThat(repo.calendars().single { it.id == calendarId }.isWritable).isTrue()
    }

    @Test fun insertReadBackAndReminder() = runTest {
        val id = repo.insert(draft())
        val stored = repo.event(id)!!
        assertThat(stored.draft.title).isEqualTo("Standup")
        assertThat(stored.draft.date).isEqualTo(monday)
        assertThat(stored.draft.startTime).isEqualTo(LocalTime.of(9, 0))
        assertThat(stored.draft.endTime).isEqualTo(LocalTime.of(9, 15))
        assertThat(stored.draft.reminderMinutes).isEqualTo(30)
        assertThat(stored.isRecurring).isFalse()
    }

    @Test fun allDayKeepsItsDate() = runTest {
        val id = repo.insert(draft(allDay = true))
        assertThat(repo.event(id)!!.draft.date).isEqualTo(monday)
        assertThat(ownEvents(1).single().allDay).isTrue()
    }

    @Test fun repeatingEventExpandsAndOneOccurrenceCanBeRemoved() = runTest {
        val weekly = Recurrence(Frequency.WEEKLY, days = setOf(java.time.DayOfWeek.MONDAY))
        val id = repo.insert(draft(recurrence = weekly))
        val three = ownEvents(21)
        assertThat(three).hasSize(3)
        assertThat(three.all { it.isRecurring }).isTrue()
        assertThat(repo.event(id)!!.draft.recurrence).isEqualTo(weekly)

        repo.deleteOccurrence(id, three[1].start)
        val left = ownEvents(21)
        assertThat(left.map { it.start }).containsExactly(three[0].start, three[2].start)
    }

    @Test fun allDayRepeatCanLoseOneOccurrence() = runTest {
        val id = repo.insert(draft(recurrence = Recurrence(Frequency.DAILY), allDay = true))
        val three = ownEvents(3)
        assertThat(three).hasSize(3)
        repo.deleteOccurrence(id, three[1].start)
        assertThat(ownEvents(3).map { it.start }).containsExactly(three[0].start, three[2].start)
    }

    @Test fun twoOccurrencesCanBeRemoved() = runTest {
        val id = repo.insert(draft(recurrence = Recurrence(Frequency.DAILY)))
        val four = ownEvents(4)
        repo.deleteOccurrence(id, four[1].start)
        repo.deleteOccurrence(id, four[2].start)
        assertThat(ownEvents(4).map { it.start }).containsExactly(four[0].start, four[3].start)
    }

    @Test fun updateChangesEverySeriesOccurrence() = runTest {
        val id = repo.insert(draft(recurrence = Recurrence(Frequency.DAILY)))
        repo.update(id, draft(title = "Daily sync", recurrence = Recurrence(Frequency.DAILY), reminder = null))
        val events = ownEvents(3)
        assertThat(events).hasSize(3)
        assertThat(events.map { it.title }.toSet()).containsExactly("Daily sync")
        assertThat(repo.event(id)!!.draft.reminderMinutes).isNull()
    }

    @Test fun newEventsShowUpBeforeAnySync() = runTest {
        // Regression: STATUS is NULL on fresh inserts and must not hide the event.
        repo.insert(draft())
        assertThat(ownEvents(1).map { it.title }).containsExactly("Standup")
    }

    @Test fun deleteRemovesTheSeries() = runTest {
        val id = repo.insert(draft(recurrence = Recurrence(Frequency.DAILY)))
        assertThat(ownEvents(3)).hasSize(3)
        repo.delete(id)
        assertThat(ownEvents(3)).isEmpty()
    }

    private companion object {
        const val ACCOUNT = "chat2cal-test@local"
    }
}
