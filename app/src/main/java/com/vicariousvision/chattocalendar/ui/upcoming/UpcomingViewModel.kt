package com.vicariousvision.chattocalendar.ui.upcoming

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vicariousvision.chattocalendar.domain.ConflictDetector
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject

data class DayGroup(val date: LocalDate, val events: List<CalendarEvent>)

data class UpcomingUiState(
    val loading: Boolean = true,
    val days: List<DayGroup> = emptyList(),
    val clashingIds: Set<Long> = emptySet(),
    val today: LocalDate = LocalDate.now(),
    val error: String? = null,
)

@HiltViewModel
class UpcomingViewModel @Inject constructor(
    private val calendars: CalendarRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(UpcomingUiState(today = LocalDate.now(clock)))
    val state: StateFlow<UpcomingUiState> = _state.asStateFlow()

    init {
        // Reloads whenever any calendar on the phone changes (sync, edits in Google Calendar, our saves).
        viewModelScope.launch { calendars.changes().collect { load() } }
    }

    fun delete(eventId: Long) {
        viewModelScope.launch {
            runCatching { calendars.delete(eventId) }
                .onFailure { e -> _state.update { it.copy(error = e.message ?: "Could not delete.") } }
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private suspend fun load() {
        val zone = clock.zone
        val now = ZonedDateTime.now(clock)
        val from = now.toLocalDate().atStartOfDay(zone).toInstant()
        val to = now.plusDays(DAYS_AHEAD).toInstant()
        runCatching { calendars.eventsBetween(from, to) }
            .onSuccess { events ->
                // Hide timed events that already ended today; keep today's all-day ones.
                val visible = events.filter { it.allDay || it.end.isAfter(now.toInstant()) }
                val days = visible
                    .groupBy { it.start.atZone(zone).toLocalDate().coerceAtLeast(now.toLocalDate()) }
                    .toSortedMap()
                    .map { (d, list) -> DayGroup(d, list.sortedWith(compareByDescending<CalendarEvent> { it.allDay }.thenBy { it.start })) }
                _state.update {
                    it.copy(
                        loading = false,
                        days = days,
                        clashingIds = ConflictDetector.clashingIds(visible),
                        today = now.toLocalDate(),
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
    }

    companion object {
        const val DAYS_AHEAD = 30L
    }
}
