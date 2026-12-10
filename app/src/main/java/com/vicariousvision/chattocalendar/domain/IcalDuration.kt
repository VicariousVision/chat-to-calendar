package com.vicariousvision.chattocalendar.domain

/**
 * RFC 5545 durations as used by the Calendar Provider for repeating events
 * (they store DURATION instead of DTEND). Android writes "P3600S"; other apps write "PT1H".
 */
object IcalDuration {
    private val rx = Regex("""^([+-])?P(?:(\d+)W)?(?:(\d+)D)?(?:T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""")

    /** Seconds, or null when the text is not a duration. */
    fun parseSeconds(text: String?): Long? {
        val m = text?.trim()?.uppercase()?.let(rx::matchEntire) ?: return null
        val g = m.groupValues
        if (g.drop(2).all { it.isEmpty() }) return null
        fun n(i: Int) = g[i].toLongOrNull() ?: 0L
        val total = n(2) * 604_800 + n(3) * 86_400 + n(4) * 3_600 + n(5) * 60 + n(6)
        return if (g[1] == "-") -total else total
    }

    fun ofSeconds(seconds: Long): String = "P${seconds}S"

    fun ofDays(days: Long): String = "P${days}D"
}

/** RFC 5545 UTC date-times, as used in the Calendar Provider's EXDATE column. */
object IcalDate {
    private val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        .withZone(java.time.ZoneOffset.UTC)

    fun utc(epochMillis: Long): String = fmt.format(java.time.Instant.ofEpochMilli(epochMillis))
}
