package com.vicariousvision.chattocalendar.ui.upcoming

import com.google.common.truth.Truth.assertThat
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.testing.CountingWidget
import com.vicariousvision.chattocalendar.testing.FakeCalendars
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
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class UpcomingViewModelTest {

    private val zone = ZoneId.of("Africa/Johannesburg")
    private val now = ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, zone)
    private val clock = Clock.fixed(now.toInstant(), zone)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun ev(id: Long, daysAhead: Long, hour: Int, recurring: Boolean = false) = CalendarEvent(
        id, "E$id",
        now.plusDays(daysAhead).withHour(hour).toInstant(),
        now.plusDays(daysAhead).withHour(hour + 1).toInstant(),
        false, null, 1, "Cal", 0, recurring,
    )

    @Test fun `groups by day and hides events that already ended`() = runTest {
        val cal = FakeCalendars(listOf(ev(1, 0, 8), ev(2, 0, 15), ev(3, 1, 9)))
        val s = UpcomingViewModel(cal, CountingWidget(), clock).state.value
        assertThat(s.days.map { it.date }).containsExactly(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11)).inOrder()
        assertThat(s.days.first().events.map { it.eventId }).containsExactly(2L)
    }

    @Test fun `load more widens the window by 30 days up to a year`() = runTest {
        val cal = FakeCalendars(listOf(ev(1, 45, 9)))
        val v = UpcomingViewModel(cal, CountingWidget(), clock)
        assertThat(v.state.value.days).isEmpty()
        v.loadMore()
        assertThat(v.state.value.daysAhead).isEqualTo(60)
        assertThat(v.state.value.days.single().events.single().eventId).isEqualTo(1L)
        repeat(20) { v.loadMore() }
        assertThat(v.state.value.daysAhead).isEqualTo(UpcomingViewModel.MAX_DAYS)
        assertThat(v.state.value.canLoadMore).isFalse()
    }

    @Test fun `delete one occurrence keeps the series`() = runTest {
        val e = ev(7, 2, 9, recurring = true)
        val cal = FakeCalendars(listOf(e))
        val widget = CountingWidget()
        val v = UpcomingViewModel(cal, widget, clock)
        val before = widget.count
        v.deleteOccurrence(e)
        assertThat(cal.deletedOccurrences).containsExactly(7L to e.start)
        assertThat(cal.deleted).isEmpty()
        assertThat(widget.count).isGreaterThan(before)
    }

    @Test fun `delete all removes the series`() = runTest {
        val e = ev(7, 2, 9, recurring = true)
        val cal = FakeCalendars(listOf(e))
        UpcomingViewModel(cal, CountingWidget(), clock).delete(e)
        assertThat(cal.deleted).containsExactly(7L)
    }
}
