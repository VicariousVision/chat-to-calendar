package com.vicariousvision.chattocalendar.domain.parser

/**
 * Builds a short event title from a message: drop the date/time words, greetings and
 * invitation phrases, keep the first meaningful line.
 *
 * "Hi all! Join us for Sipho's braai on Saturday at 3pm" -> "Sipho's braai"
 */
object TitleExtractor {

    const val MAX_LENGTH = 60
    const val FALLBACK = "New event"

    private val greeting = Regex(
        """^(?:hi|hey|hello|hiya|howzit|heita|dear|good\s+(?:morning|afternoon|evening)|hallo|haai|goeie\s+(?:môre|middag|aand)|beste|sawubona|sanibonani|molo|dumela)(?![\p{L}])[^,!.\n]{0,20}[,!.]+\s*""",
        RegexOption.IGNORE_CASE,
    )
    private val invitePhrase = Regex(
        """^(?:(?:you(?:'re|’re| are)\s+(?:cordially\s+)?invited\s+to)|(?:please\s+)?join\s+(?:us|me)\s+(?:for|at)|""" +
            """(?:would|do)\s+you\s+(?:like|want)\s+to\s+(?:come|join(?:\s+us)?)\s+(?:to|for)?|""" +
            """(?:are\s+you|r\s+u)\s+(?:free|keen|available)\s+(?:for|to)?|(?:can|will)\s+you\s+make\s+(?:it\s+)?(?:to)?|""" +
            """want\s+to\s+(?:come|join)\s+(?:to|for)?|reminder\s*[:\-]?|let'?s(?:\s+have)?|we(?:'re|’re| are)\s+having|""" +
            """jy\s+(?:is|word)\s+(?:hartlik\s+)?(?:uitgenooi|genooi)\s+(?:na|vir)|kom\s+saam\s+(?:na|vir)|""" +
            """herinnering\s*[:\-]?|ons\s+hou)\s*""",
        RegexOption.IGNORE_CASE,
    )
    // English, Afrikaans (op, om, vanaf, hierdie, volgende, tot, elke) and isiZulu (ngo, nge).
    private const val CONNECTORS = "on|at|from|this|next|coming|every|each|to|till|until|by|op|om|vanaf|hierdie|volgende|aanstaande|tot|elke|ngo|nge|@|-|–|—"
    private val danglingConnector = Regex(
        """(?:^|\s)(?:$CONNECTORS)(?=\s*(?:[,.!?;:]|$|\s(?:$CONNECTORS)(?:\s|$)))""",
        RegexOption.IGNORE_CASE,
    )
    private val leadingJunk = Regex("""^[\s,.!?;:\-–—@]+""")
    private val trailingJunk = Regex("""[\s,;:\-–—@(]+$""")
    private val spaces = Regex("""[ \t]{2,}""")

    fun extract(cleanText: String, removeSpans: List<IntRange>): String {
        // Blank out spans with same-length spaces, so overlapping spans (ML Kit + rules) stay valid.
        val chars = cleanText.toCharArray()
        removeSpans
            .filter { it.first >= 0 && it.last < chars.size }
            .forEach { r -> for (i in r) chars[i] = ' ' }
        val sb = String(chars)

        val line = sb.lines()
            .map { it.replace(spaces, " ").trim() }
            .firstOrNull { l -> l.any { it.isLetter() } && tidy(l).isNotEmpty() }
            ?: return FALLBACK

        val title = tidy(line)
        return truncate(title).replaceFirstChar { it.uppercaseChar() }.ifBlank { FALLBACK }
    }

    private fun tidy(line: String): String {
        var s = line.replace(greeting, "").trim()
        s = s.replace(invitePhrase, "").trim()
        // Dropping "Saturday" from "braai on Saturday at" leaves "on ... at"; strip until stable.
        var prev: String
        do {
            prev = s
            s = s.replace(danglingConnector, "").replace(spaces, " ")
                .replace(leadingJunk, "").replace(trailingJunk, "").trim()
        } while (s != prev)
        // Questions like "Braai?" read better without the question mark.
        return s.trimEnd('?', '!', '.').trim()
    }

    private fun truncate(s: String): String {
        if (s.length <= MAX_LENGTH) return s
        val cut = s.take(MAX_LENGTH).substringBeforeLast(' ').ifBlank { s.take(MAX_LENGTH) }
        return cut.trimEnd(',', '.', ' ') + "…"
    }
}
