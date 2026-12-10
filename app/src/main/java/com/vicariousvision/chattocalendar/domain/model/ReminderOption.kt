package com.vicariousvision.chattocalendar.domain.model

/** Preset reminder choices. A null value means "no reminder". Anything else is a custom value. */
object ReminderOption {
    val presets: List<Int?> = listOf(null, 0, 10, 30, 60, 120, 1_440, 10_080)

    fun label(minutes: Int?): String = when {
        minutes == null -> "No reminder"
        minutes == 0 -> "At start time"
        minutes % 10_080 == 0 -> plural(minutes / 10_080, "week") + " before"
        minutes % 1_440 == 0 -> plural(minutes / 1_440, "day") + " before"
        minutes % 60 == 0 -> plural(minutes / 60, "hour") + " before"
        else -> plural(minutes, "minute") + " before"
    }

    private fun plural(n: Int, unit: String) = if (n == 1) "1 $unit" else "$n ${unit}s"
}
