package com.vicariousvision.chattocalendar.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Locale-aware date/time text. Uses the phone's language and 12/24-hour style. */
object Formats {
    private val longDate = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
    private val dayHeader = DateTimeFormatter.ofPattern("EEEE, d MMMM")
    private val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

    fun longDate(d: LocalDate): String = longDate.format(d)
    fun time(t: LocalTime): String = time.format(t)

    fun dayHeader(d: LocalDate, today: LocalDate): String = when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> dayHeader.format(d)
    }

    fun timeRange(start: Instant, end: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
        "${time.format(start.atZone(zone))} – ${time.format(end.atZone(zone))}"
}
