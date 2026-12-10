package com.vicariousvision.chattocalendar.domain.parser

/** Best-effort place finder: "Venue: X", "@ X", or "at Capitalised Place". */
object LocationExtractor {

    private val labelled = Regex(
        """^\s*(?:venue|location|address|where|place)\s*[:\-]\s*(.+)$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )
    private val atSign = Regex("""@\s*([A-Za-z][^\n,.!?]{1,40})""")

    // Case-sensitive on purpose: a capital letter is the hint that a name follows "at".
    private val atPlace = Regex(
        """\bat\s+((?:[Tt]he\s+)?[A-Z][\w'’&.\-]*(?:\s+(?:[A-Z][\w'’&.\-]*|of|and|&|de|du))*)""",
    )
    private val notPlaces = setOf(
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
        "noon", "midday", "midnight", "lunch", "lunchtime", "night", "tonight", "home",
        "maandag", "dinsdag", "woensdag", "donderdag", "vrydag", "saterdag", "sondag", "vandag", "vanaand",
    )
    private val trailingWeak = Regex("""\s+(?:of|and|&|de|du)$""")

    fun extract(cleanText: String): String? {
        labelled.find(cleanText)?.let { return it.groupValues[1].trim().trimEnd('.', ',') }
        atSign.find(cleanText)?.let { m ->
            val v = m.groupValues[1].trim()
            if (v.firstOrNull()?.isDigit() != true && v.lowercase() !in notPlaces) return v
        }
        atPlace.findAll(cleanText).forEach { m ->
            // Stop at a weekday or time word that happens to be capitalised ("at Nando's Friday").
            val words = m.groupValues[1].split(' ')
            val cut = words.indexOfFirst { it.lowercase().trimEnd('.', ',') in notPlaces }.takeIf { it > 0 } ?: words.size
            val v = words.take(cut).joinToString(" ").replace(trailingWeak, "").trim().trimEnd('.')
            val first = v.removePrefix("The ").removePrefix("the ").substringBefore(' ').lowercase()
            if (first !in notPlaces && v.length >= 2) return v
        }
        return null
    }
}
