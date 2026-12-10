---
tags: [chat-to-calendar, parser, reference]
---
# Parsing rules (no-model parser)

`RuleBasedDateTimeParser`, `TitleExtractor`, `LocationExtractor`, `MessageCleaner`.
All examples assume "now" is Thursday 10 Dec 2026, 10:00. Tests: `RuleBasedDateTimeParserTest`, `ExtractorsTest`. Back to [[Home]].

## Cleanup first
| Input | Removed |
|---|---|
| `[09/12/2026, 21:04] Thandi: …` | WhatsApp copy header (send time, not event time) |
| `09/12/2026, 21:04 - Thandi: …` | WhatsApp export header |
| `Forwarded` line, zero-width chars | yes |

## Dates (priority: explicit > relative > weekday)
| Phrase | Result |
|---|---|
| `14 December`, `14th of Dec`, `14 Dec 2026` | that date; past dates without a year → next year |
| `Dec 14`, `Jan 5th, 2027` | same |
| `12/01`, `12/01/27`, `20-12-2026`, `20.12.2026` | day first. Without a year only `/` counts |
| `2026-12-24` | ISO |
| `today`, `tomorrow`, `tmrw`, `tmr`, `2moro`, `day after tomorrow` | relative |
| `tonight` | today, 19:00 if no time given |
| `Saturday`, `this/on/coming Saturday` | next Saturday, today counts |
| `next Saturday` | strictly after today |
| `on Sat`, `this Fri` | short names need a lead-in (`sat`/`sun` are words) |

## Times
| Phrase | Result |
|---|---|
| `3pm`, `3:30 pm`, `9.30am`, `3 p.m.` | 12-hour |
| `15:00`, `15h30` | 24-hour (SA `h` style) |
| `3-5pm`, `10 to 2pm`, `14:00 - 15:30` | range; missing am/pm borrowed so start ≤ end |
| `at 7`, `@ 3`, `from 2` | 1–7 → pm, 8–11 → am, 12 → noon |
| `noon`, `midday`, `lunchtime`, `midnight` | fixed |
| `morning` 09:00, `afternoon` 14:00, `evening` 18:00 | not after "good" |
| Time only, no date | today if still ahead, else tomorrow |

Not times: `5 people`, `at 5 guests`, `12/12`.

## Title
1. Remove date/time spans.
2. First line with letters.
3. Drop greeting (`Hi all!`, `Howzit,`), invite phrase (`Join us for`, `Are you free for`, `You're invited to`, `Let's`).
4. Drop dangling `on/at/from/this/next/to`.
5. ≤ 60 chars on a word boundary, then `…`. Empty → `New event`.

## Location
`Venue:/Location:/Address:/Where:` line → `@ Place` → `at Capitalised Place` (not weekdays, times, "home").
ML Kit's address entity wins when present.

## Adding a rule
1. Add a failing test in `RuleBasedDateTimeParserTest`.
2. Add the regex in the `companion object`, keep spans recorded.
3. Update this note.
