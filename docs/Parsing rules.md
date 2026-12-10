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

## Afrikaans and isiZulu (v0.2.0)
All the words live in `Vocabulary.kt`. Tests are in `LanguagesTest`.

| Kind | Afrikaans | isiZulu |
|---|---|---|
| Days | maandag … sondag | uMsombuluko, uLwesibili, uLwesithathu, uLwesine, uLwesihlanu, uMgqibelo; prefix `u`/`ngo`. Sunday only as **ngeSonto** ("isonto" also means church/week) |
| Months | januarie … desember, mrt, okt, des | uMasingana … uZibandlela; prefix `u`/`ku`/`ngo`/`ka`. Prefixes apply only to isiZulu names, so "Kumar" is not March |
| Ordinals | 1ste, 14de, "van" | |
| Relative | vandag, môre, oormôre, vanaand (19:00), môreoggend (09:00), môreaand (19:00) | namuhla, namhlanje, kusasa |
| Lead words | op, om (time), hierdie, volgende (skips today), aanstaande, elke | ngo- (time) |
| am/pm | `vm` (voormiddag), `nm` (namiddag): `9vm`, `7nm` | |
| Parts of day | oggend 09:00, middag 14:00, aand 18:00 | ekuseni 09:00, emini 12:00, ntambama 14:00, kusihlwa 18:00 |
| Greetings dropped from title | hallo, haai, goeie môre/middag/aand, beste | sawubona, sanibonani, molo, dumela |

Rules:
- "goeie môre" is a greeting, not "tomorrow".
- Unaccented "more" is ignored, because it's an English word.

## Repeats (v0.2.0)
`RecurrenceDetector` checks these in order. The first match wins, and its words are removed from the title.

| Phrase | Rule |
|---|---|
| every weekday, weekdays, elke weeksdag | weekly on Mon–Fri |
| every/each/elke Tuesday (and Thursday) | weekly on those days |
| every other/second Friday | every 2 weeks on Friday |
| every other week, fortnightly, biweekly | every 2 weeks |
| every day, daily, daagliks, nsuku zonke | daily |
| every week, weekly, weekliks | weekly on the event's own day |
| every month, monthly, maandeliks | monthly |
| every year, yearly, annually, jaarliks | yearly |

## Several events in one message (v0.2.0)
`MultiEventSplitter` cuts the message at new lines, `;`, `•` and `,` (not inside numbers). It then joins the pieces back:

- A piece with no date or time belongs to the event before it.
- A time joins a date that has no time yet, and the other way round.
- "Saturday, 14 December" stays one event.
- A new event starts when a piece brings a date or time the current event already has.
- Lines before the first date become a header ("Netball practice:"). A piece with no title of its own takes the header as its title.

| Message | Events |
|---|---|
| `Mon 9am standup, Wed 2pm review` | 2 |
| `Braai Saturday 3pm, bring meat` | 1 |
| `Saturday, 14 December at 3pm` | 1 |
| `Call at 3pm; dinner at 7pm` | 2 |

## Screenshots (v0.2.0)
`MessageCleaner.cleanScreenshot` removes:

- lines that are only a time (the status bar, and send times under bubbles);
- a send time at the end of a bubble, unless a word like "at", "om", "from" or "-" comes before it;
- day separators and chat chrome: Today, Yesterday, Vandag, Gister, online, "Type a message", battery %.
