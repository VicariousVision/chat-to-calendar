package com.vicariousvision.chattocalendar.ui.review

import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.data.share.InMemoryPendingShareRepository
import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.parser.LayeredMessageParser
import com.vicariousvision.chattocalendar.domain.parser.RuleBasedDateTimeParser
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import com.vicariousvision.chattocalendar.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val zone = ZoneId.of("Africa/Johannesburg")
    private val clock = Clock.fixed(ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, zone).toInstant(), zone)

    private class FakeCalendars(val existing: List<CalendarEvent> = emptyList()) : CalendarRepository {
        val inserted = mutableListOf<EventDraft>()
        override fun changes(): Flow<Unit> = flowOf(Unit)
        override suspend fun calendars() = listOf(
            CalendarInfo(1, "Holidays", "x", 0, isPrimary = false, isWritable = false),
            CalendarInfo(2, "Work", "me@work.com", 0, isPrimary = true, isWritable = true),
            CalendarInfo(3, "me@gmail.com", "me@gmail.com", 0, isPrimary = true, isWritable = true),
        )
        override suspend fun eventsBetween(start: Instant, end: Instant) =
            existing.filter { it.start.isBefore(end) && start.isBefore(it.end) }
        override suspend fun insert(draft: EventDraft): Long { inserted += draft; return 99 }
        override suspend fun delete(eventId: Long) = Unit
    }

    private class FakeSettings(initial: AppSettings = AppSettings()) : SettingsRepository {
        val state = MutableStateFlow(initial)
        override val settings: Flow<AppSettings> = state
        override suspend fun setDefaultCalendar(id: Long) = state.update { it.copy(defaultCalendarId = id) }
        override suspend fun setDefaultReminder(minutes: Int?) = state.update { it.copy(defaultReminderMinutes = minutes) }
        override suspend fun setDefaultDuration(minutes: Int) = state.update { it.copy(defaultDurationMinutes = minutes) }
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(
        cal: FakeCalendars = FakeCalendars(),
        settings: FakeSettings = FakeSettings(),
        share: InMemoryPendingShareRepository = InMemoryPendingShareRepository(),
    ) = ReviewViewModel(LayeredMessageParser(null, RuleBasedDateTimeParser(), clock), cal, settings, share, clock)

    @Test fun `shared text is parsed into the form`() = runTest {
        val share = InMemoryPendingShareRepository().apply { offer("Braai at Sipho's on Saturday 3pm") }
        val s = vm(share = share).state.value
        assertThat(s.title).isEqualTo("Braai at Sipho's")
        assertThat(s.date).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(s.start).isEqualTo(LocalTime.of(15, 0))
        assertThat(s.end).isEqualTo(LocalTime.of(16, 0))
        assertThat(s.allDay).isFalse()
        assertThat(share.pending.value).isNull()
    }

    @Test fun `picks gmail primary calendar and skips read only`() = runTest {
        val s = vm().state.value
        assertThat(s.calendars.map { it.id }).containsExactly(2L, 3L)
        assertThat(s.calendarId).isEqualTo(3L)
    }

    @Test fun `default reminder comes from settings`() = runTest {
        assertThat(vm(settings = FakeSettings(AppSettings(defaultReminderMinutes = 1440))).state.value.reminderMinutes)
            .isEqualTo(1440)
    }

    @Test fun `date without time becomes all day`() = runTest {
        val v = vm()
        v.parse("Year-end party on Friday")
        assertThat(v.state.value.allDay).isTrue()
    }

    @Test fun `conflicts are found`() = runTest {
        val clash = CalendarEvent(
            7, "Dentist",
            ZonedDateTime.of(2026, 12, 12, 15, 30, 0, 0, zone).toInstant(),
            ZonedDateTime.of(2026, 12, 12, 16, 30, 0, 0, zone).toInstant(),
            false, null, 2, "Work", 0,
        )
        val v = vm(cal = FakeCalendars(listOf(clash)))
        v.parse("Braai Saturday 3pm")
        assertThat(v.state.value.conflicts.map { it.title }).containsExactly("Dentist")
        v.setStart(LocalTime.of(18, 0))
        assertThat(v.state.value.conflicts).isEmpty()
    }

    @Test fun `moving start keeps length`() = runTest {
        val v = vm()
        v.parse("Call Friday 14:00 - 15:30")
        v.setStart(LocalTime.of(9, 0))
        assertThat(v.state.value.end).isEqualTo(LocalTime.of(10, 30))
    }

    @Test fun `save writes draft with reminder and notes, and remembers calendar`() = runTest {
        val cal = FakeCalendars()
        val settings = FakeSettings()
        val v = vm(cal = cal, settings = settings)
        v.parse("Braai Saturday 3pm")
        v.setReminder(30)
        v.save()
        val d = cal.inserted.single()
        assertThat(d.reminderMinutes).isEqualTo(30)
        assertThat(d.notes).isEqualTo("Braai Saturday 3pm")
        assertThat(d.calendarId).isEqualTo(3L)
        assertThat(v.state.value.saved).isTrue()
        assertThat(settings.state.value.defaultCalendarId).isEqualTo(3L)
    }

    @Test fun `blank title blocks save`() = runTest {
        val cal = FakeCalendars()
        val v = vm(cal = cal)
        v.parse("Braai Saturday 3pm")
        v.setTitle("  ")
        v.save()
        assertThat(cal.inserted).isEmpty()
        assertThat(v.state.value.error).isNotNull()
    }
}
