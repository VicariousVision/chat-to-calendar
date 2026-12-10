package com.vicariousvision.chattocalendar.ui.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vicariousvision.chattocalendar.domain.ConflictDetector
import com.vicariousvision.chattocalendar.domain.DuplicateDetector
import com.vicariousvision.chattocalendar.domain.model.AppSettings
import com.vicariousvision.chattocalendar.domain.model.CalendarEvent
import com.vicariousvision.chattocalendar.domain.model.CalendarInfo
import com.vicariousvision.chattocalendar.domain.model.EventDraft
import com.vicariousvision.chattocalendar.domain.model.ParseSource
import com.vicariousvision.chattocalendar.domain.model.ParsedMessage
import com.vicariousvision.chattocalendar.domain.model.Recurrence
import com.vicariousvision.chattocalendar.domain.model.SharedContent
import com.vicariousvision.chattocalendar.domain.parser.MessageParser
import com.vicariousvision.chattocalendar.domain.parser.RecurrenceDetector
import com.vicariousvision.chattocalendar.domain.repository.CalendarRepository
import com.vicariousvision.chattocalendar.domain.repository.ImageTextReader
import com.vicariousvision.chattocalendar.domain.repository.PendingShareRepository
import com.vicariousvision.chattocalendar.domain.repository.SettingsRepository
import com.vicariousvision.chattocalendar.domain.repository.WidgetRefresher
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

enum class ReviewMode { NEW, EDIT }

/** Where the Review screen is: asking for input, or showing the event form. */
enum class ReviewStage { INPUT, FORM }

/** One event being reviewed. A message can hold several. */
data class EventForm(
    val title: String = "",
    /** Null until a date is known; Save stays off until it is set. */
    val date: LocalDate? = null,
    val start: LocalTime = LocalTime.of(9, 0),
    val end: LocalTime = LocalTime.of(10, 0),
    val allDay: Boolean = false,
    val location: String = "",
    val reminderMinutes: Int? = 60,
    val recurrence: Recurrence? = null,
    /** Unticked events in a multi-event message are skipped on save. */
    val include: Boolean = true,
    /** The part of the message this event came from. */
    val sourceText: String = "",
    /** Existing notes when editing. */
    val notes: String? = null,
    val conflicts: List<CalendarEvent> = emptyList(),
    val duplicates: List<CalendarEvent> = emptyList(),
) {
    val isComplete get() = title.isNotBlank() && date != null
}

data class ReviewUiState(
    val mode: ReviewMode = ReviewMode.NEW,
    val stage: ReviewStage = ReviewStage.INPUT,
    val editingEventId: Long? = null,
    val editingRecurring: Boolean = false,
    val busy: Boolean = false,
    val busyLabel: String = "",
    val rawText: String = "",
    val source: ParseSource = ParseSource.NONE,
    /** The message had no date or time. Shown as a card until a date is picked or the user discards. */
    val notAnEvent: Boolean = false,
    val forms: List<EventForm> = listOf(EventForm()),
    val current: Int = 0,
    val attachMessage: Boolean = true,
    val calendars: List<CalendarInfo> = emptyList(),
    val calendarId: Long? = null,
    /** The user changed something since the form was filled in. */
    val edited: Boolean = false,
    /** A new share that arrived while there were unsaved edits. Ask before replacing. */
    val pendingReplacement: SharedContent? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
) {
    val form get() = forms[current.coerceIn(forms.indices)]
    val isMulti get() = forms.size > 1
    val included get() = forms.filter { it.include }
    val canSave get() = !saving && !busy && stage == ReviewStage.FORM && calendarId != null &&
        included.isNotEmpty() && included.all { it.isComplete }
    val hasDuplicates get() = included.any { it.duplicates.isNotEmpty() }
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val parser: MessageParser,
    private val calendars: CalendarRepository,
    private val settingsRepo: SettingsRepository,
    private val pendingShare: PendingShareRepository,
    private val imageReader: ImageTextReader,
    private val widget: WidgetRefresher,
    private val clock: Clock,
    savedState: SavedStateHandle,
) : ViewModel() {

    private val editId: Long? = savedState.get<Long>(ARG_EVENT_ID)
    private val manual: Boolean = savedState.get<Boolean>(ARG_MANUAL) == true

    private val _state = MutableStateFlow(
        ReviewUiState(mode = if (editId != null) ReviewMode.EDIT else ReviewMode.NEW, editingEventId = editId),
    )
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    private var settings = AppSettings()

    init {
        viewModelScope.launch {
            settings = settingsRepo.settings.first()
            loadCalendars()
            when {
                editId != null -> loadForEdit(editId)
                manual -> startManual()
                else -> pendingShare.pending.filterNotNull().collect { onIncoming() }
            }
        }
        viewModelScope.launch {
            _state
                .map { s -> s.forms.map { Window(it.title, it.date, it.start, it.end, it.allDay) } }
                .distinctUntilChanged()
                .collectLatest { windows -> refreshChecks(windows) }
        }
    }

    // ---------------------------------------------------------------- input

    private fun onIncoming() {
        val s = _state.value
        val content = pendingShare.consume() ?: return
        if (s.stage == ReviewStage.FORM && s.edited) {
            _state.update { it.copy(pendingReplacement = content) }
        } else {
            accept(content)
        }
    }

    fun replaceWithPending() {
        val content = _state.value.pendingReplacement ?: return
        _state.update { it.copy(pendingReplacement = null) }
        accept(content)
    }

    fun keepCurrent() = _state.update { it.copy(pendingReplacement = null) }

    private fun accept(content: SharedContent) = when (content) {
        is SharedContent.Text -> parse(content.text)
        is SharedContent.Image -> readImage(content.uri)
    }

    fun parse(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(rawText = text, busy = true, busyLabel = "Reading the message…", error = null) }
            val parsed = parser.parseAll(text)
            val forms = parsed.map { toForm(it) }
            val looksLikeEvent = parsed.any { it.looksLikeEvent }
            _state.update {
                it.copy(
                    stage = ReviewStage.FORM,
                    busy = false,
                    forms = forms,
                    current = 0,
                    source = parsed.firstOrNull { p -> p.looksLikeEvent }?.source ?: ParseSource.NONE,
                    notAnEvent = !looksLikeEvent,
                    edited = false,
                    saved = false,
                )
            }
        }
    }

    fun readImage(uri: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "Reading the screenshot…", error = null) }
            val text = runCatching { imageReader.read(uri) }
            val value = text.getOrNull()
            when {
                value == null -> _state.update { it.copy(busy = false, error = "Could not open that picture.") }
                value.isBlank() -> _state.update { it.copy(busy = false, error = "No text found in that picture.") }
                else -> parse(value)
            }
        }
    }

    /** Empty form for adding an event by hand. */
    fun startManual() {
        _state.update {
            it.copy(
                stage = ReviewStage.FORM,
                rawText = "",
                notAnEvent = false,
                forms = listOf(blankForm(LocalDate.now(clock))),
                current = 0,
                attachMessage = false,
                edited = false,
            )
        }
    }

    private suspend fun loadForEdit(id: Long) {
        _state.update { it.copy(busy = true, busyLabel = "Loading…") }
        val stored = runCatching { calendars.event(id) }.getOrNull()
        if (stored == null) {
            _state.update { it.copy(busy = false, error = "This event no longer exists.") }
            return
        }
        val d = stored.draft
        _state.update {
            it.copy(
                busy = false,
                stage = ReviewStage.FORM,
                editingRecurring = stored.isRecurring,
                attachMessage = false,
                calendarId = d.calendarId,
                forms = listOf(
                    EventForm(
                        title = d.title, date = d.date, start = d.startTime, end = d.endTime, allDay = d.allDay,
                        location = d.location.orEmpty(), reminderMinutes = d.reminderMinutes,
                        recurrence = d.recurrence, notes = d.notes,
                    ),
                ),
            )
        }
    }

    private fun toForm(p: ParsedMessage): EventForm {
        val nextHour = LocalTime.now(clock).truncatedTo(ChronoUnit.HOURS).plusHours(1)
        val start = p.startTime ?: nextHour
        val end = p.endTime ?: start.plusMinutes(settings.defaultDurationMinutes.toLong())
        return EventForm(
            title = p.title,
            // No date found: leave it empty so the user must choose (or discard).
            date = p.date ?: if (p.startTime != null) LocalDate.now(clock) else null,
            start = start,
            end = end,
            // A date with no time ("braai on Saturday") becomes an all-day event.
            allDay = p.date != null && p.startTime == null,
            location = p.location.orEmpty(),
            reminderMinutes = settings.defaultReminderMinutes,
            recurrence = p.recurrence,
            sourceText = p.sourceText,
        )
    }

    private fun blankForm(date: LocalDate): EventForm {
        val start = LocalTime.now(clock).truncatedTo(ChronoUnit.HOURS).plusHours(1)
        return EventForm(
            date = date,
            start = start,
            end = start.plusMinutes(settings.defaultDurationMinutes.toLong()),
            reminderMinutes = settings.defaultReminderMinutes,
        )
    }

    // ---------------------------------------------------------------- edits

    private fun edit(block: (EventForm) -> EventForm) = _state.update { s ->
        val i = s.current.coerceIn(s.forms.indices)
        s.copy(forms = s.forms.toMutableList().also { it[i] = block(it[i]) }, edited = true)
    }

    fun setTitle(v: String) = edit { it.copy(title = v) }
    fun setLocation(v: String) = edit { it.copy(location = v) }
    fun setDate(v: LocalDate) = edit { it.copy(date = v) }
    fun setAllDay(v: Boolean) = edit { it.copy(allDay = v) }
    fun setReminder(minutes: Int?) = edit { it.copy(reminderMinutes = minutes) }
    fun setRecurrence(r: Recurrence?) = edit { it.copy(recurrence = r) }
    fun setEnd(v: LocalTime) = edit { it.copy(end = v) }

    /** Moving the start keeps the event's length, like Google Calendar does. */
    fun setStart(v: LocalTime) = edit { f ->
        val length = ChronoUnit.MINUTES.between(f.start, f.end).let { if (it <= 0) it + 24 * 60 else it }
        f.copy(start = v, end = v.plusMinutes(length))
    }

    fun setIncluded(index: Int, include: Boolean) = _state.update { s ->
        s.copy(forms = s.forms.toMutableList().also { it[index] = it[index].copy(include = include) }, edited = true)
    }

    fun select(index: Int) = _state.update { it.copy(current = index.coerceIn(it.forms.indices)) }
    fun setCalendar(id: Long) = _state.update { it.copy(calendarId = id, edited = true) }
    fun setAttachMessage(v: Boolean) = _state.update { it.copy(attachMessage = v) }
    fun dismissError() = _state.update { it.copy(error = null) }

    /** "This doesn't look like an event" → "Add it anyway": fill in today so the form is usable. */
    fun addAnyway() = _state.update { s ->
        s.copy(notAnEvent = false, forms = s.forms.map { if (it.date == null) it.copy(date = LocalDate.now(clock)) else it })
    }

    // ---------------------------------------------------------------- save

    fun save() {
        val s = _state.value
        val calendarId = s.calendarId
        val missing = s.included.firstOrNull { !it.isComplete }
        when {
            calendarId == null -> return _state.update { it.copy(error = "Pick a calendar first.") }
            s.included.isEmpty() -> return _state.update { it.copy(error = "Tick at least one event.") }
            missing != null -> return _state.update {
                it.copy(
                    error = if (missing.title.isBlank()) "Add a title." else "Pick a date.",
                    current = it.forms.indexOf(missing),
                )
            }
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            val result = runCatching {
                s.included.forEach { f ->
                    val draft = f.toDraft(calendarId!!, s)
                    if (s.mode == ReviewMode.EDIT) calendars.update(s.editingEventId!!, draft) else calendars.insert(draft)
                }
            }
            result
                .onSuccess {
                    if (s.mode == ReviewMode.NEW && settings.defaultCalendarId == null) {
                        settingsRepo.setDefaultCalendar(calendarId!!)
                    }
                    widget.refresh()
                    _state.update { it.copy(saving = false, saved = true) }
                }
                .onFailure { e ->
                    _state.update { it.copy(saving = false, error = e.message ?: "Could not save the event.") }
                }
        }
    }

    private fun EventForm.toDraft(calendarId: Long, s: ReviewUiState) = EventDraft(
        title = title.trim(),
        date = date!!,
        startTime = start,
        endTime = end,
        allDay = allDay,
        location = location.trim().ifBlank { null },
        notes = when {
            s.mode == ReviewMode.EDIT -> notes
            s.attachMessage && s.rawText.isNotBlank() -> s.rawText
            else -> null
        },
        calendarId = calendarId,
        reminderMinutes = reminderMinutes,
        recurrence = recurrence?.let { r -> RecurrenceDetector.withDay(r, date.dayOfWeek) },
    )

    // ---------------------------------------------------------------- checks

    private suspend fun loadCalendars() {
        val list = runCatching { calendars.calendars() }.getOrDefault(emptyList()).filter { it.isWritable }
        val chosen = list.firstOrNull { it.id == settings.defaultCalendarId }
            ?: list.firstOrNull { it.isPrimary && it.accountName.endsWith("@gmail.com") }
            ?: list.firstOrNull { it.isPrimary }
            ?: list.firstOrNull()
        _state.update { it.copy(calendars = list, calendarId = it.calendarId ?: chosen?.id) }
    }

    private data class Window(
        val title: String, val date: LocalDate?, val start: LocalTime, val end: LocalTime, val allDay: Boolean,
    )

    /** Recomputes clashes and duplicates for every event whose date or time changed. */
    private suspend fun refreshChecks(windows: List<Window>) {
        val zone = clock.zone
        val ignore = _state.value.editingEventId
        val results = windows.map { w ->
            if (w.date == null) return@map emptyList<CalendarEvent>() to emptyList()
            val (from: Instant, to: Instant) = if (w.allDay) {
                w.date.atStartOfDay(zone).toInstant() to w.date.plusDays(1).atStartOfDay(zone).toInstant()
            } else {
                val s = w.date.atTime(w.start).atZone(zone)
                var e = w.date.atTime(w.end).atZone(zone)
                if (!e.isAfter(s)) e = e.plusDays(1)
                s.toInstant() to e.toInstant()
            }
            // Read the whole day so all-day duplicates are found too.
            val dayStart = w.date.atStartOfDay(zone).toInstant()
            val dayEnd = maxOf(to, w.date.plusDays(1).atStartOfDay(zone).toInstant())
            val events = runCatching { calendars.eventsBetween(dayStart, dayEnd) }.getOrDefault(emptyList())
            val conflicts = ConflictDetector.conflicts(from, to, events, ignoreEventId = ignore)
            val dups = DuplicateDetector.duplicates(w.title, w.date, from, w.allDay, events, zone, ignore)
            // A duplicate is shown as a duplicate, not also as a clash.
            conflicts.filterNot { c -> dups.any { it.eventId == c.eventId } } to dups
        }
        _state.update { s ->
            if (s.forms.size != results.size) return@update s
            s.copy(forms = s.forms.mapIndexed { i, f -> f.copy(conflicts = results[i].first, duplicates = results[i].second) })
        }
    }

    companion object {
        const val ARG_MANUAL = "manual"
        const val ARG_EVENT_ID = "eventId"
    }
}
