package com.vicariousvision.chattocalendar.ui.review

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.data.share.InMemoryPendingShareRepository
import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.model.Frequency
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import com.vicariousvision.chattocalendar.domain.model.SharedContent
import com.vicariousvision.chattocalendar.domain.model.StoredEvent
import com.vicariousvision.chattocalendar.domain.parser.LayeredMessageParser
import com.vicariousvision.chattocalendar.domain.parser.RuleBasedDateTimeParser
import com.vicariousvision.chattocalendar.testing.CountingWidget
import com.vicariousvision.chattocalendar.testing.FakeCalendars
import com.vicariousvision.chattocalendar.testing.FakeImageReader
import com.vicariousvision.chattocalendar.testing.FakeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val zone = ZoneId.of("Africa/Johannesburg")
    // Thursday 10 December 2026, 10:00
    private val clock = Clock.fixed(ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, zone).toInstant(), zone)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone).toInstant()

    private fun vm(
        cal: FakeCalendars = FakeCalendars(),
        settings: FakeSettings = FakeSettings(),
        share: InMemoryPendingShareRepository = InMemoryPendingShareRepository(),
        image: FakeImageReader = FakeImageReader { "" },
        widget: CountingWidget = CountingWidget(),
        args: Map<String, Any> = emptyMap(),
    ) = ReviewViewModel(
        LayeredMessageParser(null, RuleBasedDateTimeParser(), clock),
        cal, settings, share, image, widget, clock, SavedStateHandle(args),
    )

    // ------------------------------------------------------------ basics

    @Test fun `shared text is parsed into the form`() = runTest {
        val share = InMemoryPendingShareRepository().apply { offer("Braai at Sipho's on Saturday 3pm") }
        val s = vm(share = share).state.value
        assertThat(s.stage).isEqualTo(ReviewStage.FORM)
        assertThat(s.form.title).isEqualTo("Braai at Sipho's")
        assertThat(s.form.date).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(s.form.start).isEqualTo(LocalTime.of(15, 0))
        assertThat(s.form.end).isEqualTo(LocalTime.of(16, 0))
        assertThat(s.form.allDay).isFalse()
        assertThat(share.pending.value).isNull()
    }

    @Test fun `picks gmail primary calendar and skips read only`() = runTest {
        val s = vm().state.value
        assertThat(s.calendars.map { it.id }).containsExactly(2L, 3L)
        assertThat(s.calendarId).isEqualTo(3L)
    }

    @Test fun `default reminder comes from settings`() = runTest {
        val v = vm(settings = FakeSettings(AppSettings(defaultReminderMinutes = 1440)))
        v.parse("Gym tomorrow 6am")
        assertThat(v.state.value.form.reminderMinutes).isEqualTo(1440)
    }

    @Test fun `date without time becomes all day`() = runTest {
        val v = vm()
        v.parse("Year-end party on Friday")
        assertThat(v.state.value.form.allDay).isTrue()
    }

    @Test fun `moving start keeps length`() = runTest {
        val v = vm()
        v.parse("Call Friday 14:00 - 15:30")
        v.setStart(LocalTime.of(9, 0))
        assertThat(v.state.value.form.end).isEqualTo(LocalTime.of(10, 30))
    }

    @Test fun `save writes draft with reminder and notes, remembers calendar, refreshes widget`() = runTest {
        val cal = FakeCalendars()
        val settings = FakeSettings()
        val widget = CountingWidget()
        val v = vm(cal = cal, settings = settings, widget = widget)
        v.parse("Braai Saturday 3pm")
        v.setReminder(30)
        v.save()
        val d = cal.inserted.single()
        assertThat(d.reminderMinutes).isEqualTo(30)
        assertThat(d.notes).isEqualTo("Braai Saturday 3pm")
        assertThat(d.calendarId).isEqualTo(3L)
        assertThat(v.state.value.saved).isTrue()
        assertThat(settings.state.value.defaultCalendarId).isEqualTo(3L)
        assertThat(widget.count).isEqualTo(1)
    }

    @Test fun `blank title blocks save`() = runTest {
        val cal = FakeCalendars()
        val v = vm(cal = cal)
        v.parse("Braai Saturday 3pm")
        v.setTitle("  ")
        assertThat(v.state.value.canSave).isFalse()
        v.save()
        assertThat(cal.inserted).isEmpty()
        assertThat(v.state.value.error).isNotNull()
    }

    // ------------------------------------------------------------ 1. not an event

    @Test fun `message with no date or time is flagged and cannot be saved`() = runTest {
        val cal = FakeCalendars()
        val v = vm(cal = cal)
        v.parse("lol ok 😂 see you")
        val s = v.state.value
        assertThat(s.notAnEvent).isTrue()
        assertThat(s.form.date).isNull()
        assertThat(s.canSave).isFalse()
        v.save()
        assertThat(cal.inserted).isEmpty()
    }

    @Test fun `add anyway fills in today and allows save`() = runTest {
        val v = vm()
        v.parse("Remember to bring the cooler box")
        v.addAnyway()
        val s = v.state.value
        assertThat(s.notAnEvent).isFalse()
        assertThat(s.form.date).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(s.canSave).isTrue()
    }

    @Test fun `picking a date also clears the not an event state`() = runTest {
        val v = vm()
        v.parse("Remember to bring the cooler box")
        v.setDate(LocalDate.of(2026, 12, 20))
        assertThat(v.state.value.canSave).isTrue()
    }

    // ------------------------------------------------------------ 2. duplicates

    @Test fun `same message saved before is flagged as duplicate, not clash`() = runTest {
        val existing = CalendarEvent(5, "Braai", at(12, 15), at(12, 16), false, null, 3, "me@gmail.com", 0)
        val v = vm(cal = FakeCalendars(listOf(existing)))
        v.parse("Braai Saturday 3pm")
        val f = v.state.value.form
        assertThat(f.duplicates.map { it.eventId }).containsExactly(5L)
        assertThat(f.conflicts).isEmpty()
        assertThat(v.state.value.hasDuplicates).isTrue()
        assertThat(v.state.value.canSave).isTrue() // "Save anyway"
    }

    @Test fun `all day duplicate is found`() = runTest {
        val dayStart = LocalDate.of(2026, 12, 11).atStartOfDay(zone).toInstant()
        val existing = CalendarEvent(6, "Year-end party", dayStart, dayStart.plusSeconds(86_400), true, null, 3, "c", 0)
        val v = vm(cal = FakeCalendars(listOf(existing)))
        v.parse("Year-end party on Friday")
        assertThat(v.state.value.form.duplicates.map { it.eventId }).containsExactly(6L)
    }

    @Test fun `a different event at the same time is a clash`() = runTest {
        val clash = CalendarEvent(7, "Dentist", at(12, 15, 30), at(12, 16, 30), false, null, 2, "Work", 0)
        val v = vm(cal = FakeCalendars(listOf(clash)))
        v.parse("Braai Saturday 3pm")
        assertThat(v.state.value.form.conflicts.map { it.title }).containsExactly("Dentist")
        assertThat(v.state.value.form.duplicates).isEmpty()
        v.setStart(LocalTime.of(18, 0))
        assertThat(v.state.value.form.conflicts).isEmpty()
    }

    // ------------------------------------------------------------ 5. replace prompt

    @Test fun `new share replaces silently when nothing was edited`() = runTest {
        val share = InMemoryPendingShareRepository()
        val v = vm(share = share)
        share.offer("Braai Saturday 3pm")
        share.offer("Gym tomorrow 6am")
        assertThat(v.state.value.form.title).isEqualTo("Gym")
        assertThat(v.state.value.pendingReplacement).isNull()
    }

    @Test fun `new share asks before replacing edits`() = runTest {
        val share = InMemoryPendingShareRepository()
        val v = vm(share = share)
        share.offer("Braai Saturday 3pm")
        v.setTitle("Big braai")
        share.offer("Gym tomorrow 6am")
        assertThat(v.state.value.form.title).isEqualTo("Big braai")
        assertThat(v.state.value.pendingReplacement).isEqualTo(SharedContent.Text("Gym tomorrow 6am"))

        v.keepCurrent()
        assertThat(v.state.value.pendingReplacement).isNull()
        assertThat(v.state.value.form.title).isEqualTo("Big braai")

        share.offer("Gym tomorrow 6am")
        v.replaceWithPending()
        assertThat(v.state.value.form.title).isEqualTo("Gym")
    }

    // ------------------------------------------------------------ 6. edit in app

    @Test fun `edit mode loads the event and saves with update`() = runTest {
        val draft = EventDraft(
            "Book club", LocalDate.of(2026, 12, 17), LocalTime.of(18, 0), LocalTime.of(19, 0),
            false, "Library", "old notes", 2, 15, Recurrence(Frequency.WEEKLY, days = setOf(DayOfWeek.THURSDAY)),
        )
        val cal = FakeCalendars().apply { stored = mapOf(42L to StoredEvent(42, draft, isRecurring = true)) }
        val v = vm(cal = cal, args = mapOf(ReviewViewModel.ARG_EVENT_ID to 42L))
        val s = v.state.value
        assertThat(s.mode).isEqualTo(ReviewMode.EDIT)
        assertThat(s.editingRecurring).isTrue()
        assertThat(s.form.title).isEqualTo("Book club")
        assertThat(s.calendarId).isEqualTo(2L)

        v.setTitle("Book club (moved)")
        v.save()
        val (id, saved) = cal.updated.single()
        assertThat(id).isEqualTo(42L)
        assertThat(saved.title).isEqualTo("Book club (moved)")
        assertThat(saved.notes).isEqualTo("old notes")
        assertThat(saved.recurrence?.days).containsExactly(DayOfWeek.THURSDAY)
        assertThat(cal.inserted).isEmpty()
    }

    @Test fun `editing ignores the event itself for clashes and duplicates`() = runTest {
        val draft = EventDraft("Braai", LocalDate.of(2026, 12, 12), LocalTime.of(15, 0), LocalTime.of(16, 0), false, null, null, 3, null)
        val self = CalendarEvent(42, "Braai", at(12, 15), at(12, 16), false, null, 3, "c", 0)
        val cal = FakeCalendars(listOf(self)).apply { stored = mapOf(42L to StoredEvent(42, draft, false)) }
        val v = vm(cal = cal, args = mapOf(ReviewViewModel.ARG_EVENT_ID to 42L))
        assertThat(v.state.value.form.conflicts).isEmpty()
        assertThat(v.state.value.form.duplicates).isEmpty()
    }

    // ------------------------------------------------------------ 7. manual

    @Test fun `manual mode opens a blank form for today`() = runTest {
        val cal = FakeCalendars()
        val v = vm(cal = cal, args = mapOf(ReviewViewModel.ARG_MANUAL to true))
        val s = v.state.value
        assertThat(s.stage).isEqualTo(ReviewStage.FORM)
        assertThat(s.form.title).isEmpty()
        assertThat(s.form.date).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(s.form.start).isEqualTo(LocalTime.of(11, 0))
        v.setTitle("Haircut")
        v.save()
        assertThat(cal.inserted.single().title).isEqualTo("Haircut")
        assertThat(cal.inserted.single().notes).isNull()
    }

    // ------------------------------------------------------------ 11. several events

    @Test fun `message with several events gives several forms and saves the ticked ones`() = runTest {
        val cal = FakeCalendars()
        val v = vm(cal = cal)
        v.parse("Mon 9am standup, Wed 2pm design review, Fri 10am demo")
        val s = v.state.value
        assertThat(s.isMulti).isTrue()
        assertThat(s.forms.map { it.title }).containsExactly("Standup", "Design review", "Demo").inOrder()
        assertThat(s.forms.map { it.date }).containsExactly(
            LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 11),
        ).inOrder()

        v.select(1)
        v.setTitle("Design review v2")
        v.setIncluded(2, false)
        v.save()
        assertThat(cal.inserted.map { it.title }).containsExactly("Standup", "Design review v2").inOrder()
    }

    // ------------------------------------------------------------ 12. screenshots

    @Test fun `shared screenshot is read then parsed`() = runTest {
        val share = InMemoryPendingShareRepository().apply { offer(SharedContent.Image("content://x/1")) }
        val image = FakeImageReader { "Braai Saturday 3pm" }
        val v = vm(share = share, image = image)
        assertThat(image.read).containsExactly("content://x/1")
        assertThat(v.state.value.form.title).isEqualTo("Braai")
        assertThat(v.state.value.rawText).isEqualTo("Braai Saturday 3pm")
    }

    @Test fun `screenshot with no text shows an error and stays on input`() = runTest {
        val v = vm(image = FakeImageReader { "  " })
        v.readImage("content://x/2")
        assertThat(v.state.value.stage).isEqualTo(ReviewStage.INPUT)
        assertThat(v.state.value.error).contains("No text")
    }

    @Test fun `unreadable screenshot shows an error`() = runTest {
        val v = vm(image = FakeImageReader { error("bad file") })
        v.readImage("content://x/3")
        assertThat(v.state.value.error).contains("Could not open")
    }

    // ------------------------------------------------------------ 15. repeats

    @Test fun `repeat phrase becomes a weekly rule on save`() = runTest {
        val cal = FakeCalendars()
        val v = vm(cal = cal)
        v.parse("Choir practice every Tuesday at 7pm")
        assertThat(v.state.value.form.title).isEqualTo("Choir practice")
        assertThat(v.state.value.form.recurrence?.days).containsExactly(DayOfWeek.TUESDAY)
        v.save()
        assertThat(cal.inserted.single().recurrence?.toRRule()).isEqualTo("FREQ=WEEKLY;BYDAY=TU")
    }

    @Test fun `plain weekly gets the event's own day`() = runTest {
        val cal = FakeCalendars()
        val v = vm(cal = cal)
        v.parse("Team sync weekly, Monday 9am")
        v.save()
        assertThat(cal.inserted.single().recurrence?.toRRule()).isEqualTo("FREQ=WEEKLY;BYDAY=MO")
    }
}
