package com.vicariousvision.chattocalendar.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vicariousvision.chattocalendar.domain.ConflictDetector
import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.model.ParseSource
import com.vicariousvision.chattocalendar.domain.parser.MessageParser
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import com.vicariousvision.chattocalendar.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class ReviewUiState(
    val parsing: Boolean = false,
    val rawText: String = "",
    val title: String = "",
    val date: LocalDate = LocalDate.now(),
    val start: LocalTime = LocalTime.of(9, 0),
    val end: LocalTime = LocalTime.of(10, 0),
    val allDay: Boolean = false,
    val location: String = "",
    val attachMessage: Boolean = true,
    val reminderMinutes: Int? = 60,
    val calendars: List<CalendarInfo> = emptyList(),
    val calendarId: Long? = null,
    val conflicts: List<CalendarEvent> = emptyList(),
    val source: ParseSource = ParseSource.NONE,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
) {
    val hasMessage get() = rawText.isNotBlank()
    val selectedCalendar get() = calendars.firstOrNull { it.id == calendarId }
    val canSave get() = !saving && title.isNotBlank() && calendarId != null
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val parser: MessageParser,
    private val calendars: CalendarRepository,
    private val settingsRepo: SettingsRepository,
    private val pendingShare: PendingShareRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewUiState(date = LocalDate.now(clock)))
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    private var settings = AppSettings()

    init {
        viewModelScope.launch {
            settings = settingsRepo.settings.first()
            loadCalendars()
            _state.update { it.copy(reminderMinutes = settings.defaultReminderMinutes) }
            // Imports the first share and any that arrive while this screen is open.
            pendingShare.pending.filterNotNull().collect { pendingShare.consume()?.let { t -> parse(t) } }
        }
        viewModelScope.launch {
            _state
                .map { s -> Window(s.date, s.start, s.end, s.allDay) }
                .distinctUntilChanged()
                .collectLatest { w -> refreshConflicts(w) }
        }
    }

    fun parse(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(rawText = text, parsing = true, error = null) }
            val p = parser.parse(text)
            val now = LocalTime.now(clock)
            val nextHour = now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
            val start = p.startTime ?: nextHour
            val end = p.endTime ?: start.plusMinutes(settings.defaultDurationMinutes.toLong())
            _state.update {
                it.copy(
                    parsing = false,
                    title = p.title,
                    date = p.date ?: LocalDate.now(clock),
                    start = start,
                    end = end,
                    // A date with no time ("braai on Saturday") becomes an all-day event.
                    allDay = p.date != null && p.startTime == null,
                    location = p.location.orEmpty(),
                    source = p.source,
                )
            }
        }
    }

    fun setTitle(v: String) = _state.update { it.copy(title = v) }
    fun setLocation(v: String) = _state.update { it.copy(location = v) }
    fun setDate(v: LocalDate) = _state.update { it.copy(date = v) }
    fun setAllDay(v: Boolean) = _state.update { it.copy(allDay = v) }
    fun setReminder(minutes: Int?) = _state.update { it.copy(reminderMinutes = minutes) }
    fun setCalendar(id: Long) = _state.update { it.copy(calendarId = id) }
    fun setAttachMessage(v: Boolean) = _state.update { it.copy(attachMessage = v) }
    fun dismissError() = _state.update { it.copy(error = null) }

    /** Moving the start keeps the event's length, like Google Calendar does. */
    fun setStart(v: LocalTime) = _state.update { s ->
        val length = ChronoUnit.MINUTES.between(s.start, s.end).let { if (it <= 0) it + 24 * 60 else it }
        s.copy(start = v, end = v.plusMinutes(length))
    }

    fun setEnd(v: LocalTime) = _state.update { it.copy(end = v) }

    fun save() {
        val s = _state.value
        val calendarId = s.calendarId
        if (s.title.isBlank() || calendarId == null) {
            _state.update { it.copy(error = if (calendarId == null) "Pick a calendar first." else "Add a title.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            val draft = EventDraft(
                title = s.title.trim(),
                date = s.date,
                startTime = s.start,
                endTime = s.end,
                allDay = s.allDay,
                location = s.location.trim().ifBlank { null },
                notes = s.rawText.takeIf { s.attachMessage && it.isNotBlank() },
                calendarId = calendarId,
                reminderMinutes = s.reminderMinutes,
            )
            runCatching { calendars.insert(draft) }
                .onSuccess {
                    if (settings.defaultCalendarId == null) settingsRepo.setDefaultCalendar(calendarId)
                    _state.update { it.copy(saving = false, saved = true) }
                }
                .onFailure { e ->
                    _state.update { it.copy(saving = false, error = e.message ?: "Could not save the event.") }
                }
        }
    }

    private suspend fun loadCalendars() {
        val list = runCatching { calendars.calendars() }.getOrDefault(emptyList()).filter { it.isWritable }
        val chosen = list.firstOrNull { it.id == settings.defaultCalendarId }
            ?: list.firstOrNull { it.isPrimary && it.accountName.endsWith("@gmail.com") }
            ?: list.firstOrNull { it.isPrimary }
            ?: list.firstOrNull()
        _state.update { it.copy(calendars = list, calendarId = chosen?.id) }
    }

    private data class Window(val date: LocalDate, val start: LocalTime, val end: LocalTime, val allDay: Boolean)

    private suspend fun refreshConflicts(w: Window) {
        val zone = clock.zone
        val (from: Instant, to: Instant) = if (w.allDay) {
            w.date.atStartOfDay(zone).toInstant() to w.date.plusDays(1).atStartOfDay(zone).toInstant()
        } else {
            val s = w.date.atTime(w.start).atZone(zone)
            var e = w.date.atTime(w.end).atZone(zone)
            if (!e.isAfter(s)) e = e.plusDays(1)
            s.toInstant() to e.toInstant()
        }
        val events = runCatching { calendars.eventsBetween(from, to) }.getOrDefault(emptyList())
        _state.update { it.copy(conflicts = ConflictDetector.conflicts(from, to, events)) }
    }
}
