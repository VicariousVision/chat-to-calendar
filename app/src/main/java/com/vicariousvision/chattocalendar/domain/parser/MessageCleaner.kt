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

    // ------------------------------------------------------------ screenshots

    /** A line that is only a clock time, e.g. the status bar or a bubble's send time. */
    private val timeOnlyLine = Regex("""^\s*\d{1,2}[:.]\d{2}(?:\s?[ap]\.?m\.?)?\s*[✓✔√/]*\s*$""", RegexOption.IGNORE_CASE)

    /** WhatsApp's day separators and chat chrome. */
    private val chromeLine = Regex(
        """^\s*(?:today|yesterday|vandag|gister|online|typing…?|typing\.\.\.|messages and calls are end-to-end encrypted.*|""" +
            """type a message|tik 'n boodskap|\d{1,3}\s*%|lte|5g|4g)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * A send time stuck to the end of a bubble's text ("Braai Saturday 3pm 21:04").
     * Kept when a lead word shows it is part of the message ("meet at 14:00").
     */
    private val trailingSendTime = Regex(
        """(?<!\b(?:at|@|om|from|to|till|until|tot|by|-|–))\s+\d{1,2}:\d{2}(?:\s?[ap]\.?m\.?)?\s*[✓✔√/]*\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /** Cleans text read from a chat screenshot: drops send times, day separators and app chrome. */
    fun cleanScreenshot(ocr: String): String = clean(
        ocr.lines()
            .filterNot { timeOnlyLine.matches(it) || chromeLine.matches(it) }
            .joinToString("\n") { it.replace(trailingSendTime, "") },
    )
}
