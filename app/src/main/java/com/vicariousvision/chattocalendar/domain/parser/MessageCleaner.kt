package com.vicariousvision.chattocalendar.domain.parser

/**
 * Removes chat-app noise before parsing.
 *
 * When you long-press and copy WhatsApp messages, each line gets a header like
 * `[10/12/2026, 21:04] Thandi: ` or `10/12/2026, 21:04 - Thandi: `. That date is
 * when the message was SENT, not when the event is, so it must not reach the parser.
 */
object MessageCleaner {

    private val whatsAppHeader = Regex(
        """^\s*\[?\d{1,4}[/.\-]\d{1,2}[/.\-]\d{1,4},?\s+\d{1,2}:\d{2}(?::\d{2})?(?:\s?[ap]\.?m\.?)?]?\s*(?:-\s*)?[^:\n]{1,40}:\s""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )
    private val forwardedTag = Regex("""^\s*forwarded\s*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val zeroWidth = Regex("[\u200B-\u200F\u202A-\u202E\u2060\uFEFF]")

    fun clean(raw: String): String = raw
        .replace(zeroWidth, "")
        .replace('\u00A0', ' ')
        .replace(whatsAppHeader, "")
        .replace(forwardedTag, "")
        .lines()
        .joinToString("\n") { it.trimEnd() }
        .trim()
}
