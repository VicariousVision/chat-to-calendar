package com.vicariousvision.chattocalendar.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** A calendar on the device, as exposed by the Android Calendar Provider. */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val color: Int,
    val isPrimary: Boolean,
    val isWritable: Boolean,
)

/** One occurrence of an event already in the user's calendars (recurring events expand to many). */
data class CalendarEvent(
    val eventId: Long,
    val title: String,
    val start: Instant,
    val end: Instant,
    val allDay: Boolean,
    val location: String?,
    val calendarId: Long,
    val calendarName: String,
    val color: Int,
)

/** What the parser could read out of a message. Any field may be missing; Review fills the gaps. */
data class ParsedMessage(
    val title: String,
    val date: LocalDate?,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    val location: String?,
    val source: ParseSource,
)

enum class ParseSource { ML_KIT, RULES, NONE }

/** The event the user is about to save, after reviewing it. */
data class EventDraft(
    val title: String,
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val allDay: Boolean,
    val location: String?,
    val notes: String?,
    val calendarId: Long,
    /** Minutes before start for the alert, or null for no reminder. */
    val reminderMinutes: Int?,
)

/** User defaults, stored on the device. */
data class AppSettings(
    val defaultCalendarId: Long? = null,
    val defaultReminderMinutes: Int? = 60,
    val defaultDurationMinutes: Int = 60,
)
