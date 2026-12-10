---
tags: [chat-to-calendar, adr]
---
# Decisions (ADRs)

Short records of each big choice. Newest last. Back to [[Home]].

## ADR-001 Kotlin + Jetpack Compose + Material 3
- **Context:** User wants the current Android design language and a working app.
- **Decision:** Native Kotlin, Compose UI, Material 3 with dynamic color (Android 12+), fallback green palette below that.
- **Why not Flutter / Kivy:** Material You, share targets and Calendar Provider are first-class in native code; no bridge layer.

## ADR-002 Calendar Provider instead of the Google Calendar REST API
- **Context:** No account inside the app; must work offline.
- **Decision:** Read/write through `CalendarContract` (Android Calendar Provider). Google Calendar's sync adapter uploads changes.
- **Consequences:** No OAuth, no API keys, no server. Offline saves sync later. Needs `READ_CALENDAR` + `WRITE_CALENDAR`. Also works with Samsung / Outlook calendars on the phone.

## ADR-003 Layered parser: ML Kit → rules → manual
- **Context:** User asked if it can work without a model, on any phone.
- **Decision:**
  1. Google ML Kit Entity Extraction (small on-device model, not an LLM, a few MB, needs Play Services). Downloaded once at app start.
  2. `RuleBasedDateTimeParser`: plain regex + `java.time`. No model, any phone.
  3. Review opens with the raw text and blank date for manual entry.
- **Why no LLM:** too big for low-end phones, slow, and the task is narrow.
- **Why own rules instead of a library:** Natty (the usual Java choice) is unmaintained since 2017 and pulls ical4j/antlr with known Android issues. The rule set is small and fully unit-tested. See [[Parsing rules]].

## ADR-004 Review before every save
- **Decision:** No silent saves. Every share opens Review.
- **Why:** chat text is ambiguous ("Saturday at 3"). The user checks it.

## ADR-005 Conflicts ignore all-day events
- **Decision:** `ConflictDetector` skips all-day events by default.
- **Why:** birthdays and public holidays would flag every event that day.

## ADR-006 Date without a time = all-day event
- **Decision:** "Braai on Saturday" becomes all-day; the user can switch it off.

## ADR-007 Day-first numeric dates
- **Decision:** `12/01` = 12 January (South African format). Toggle exists in code (`dayFirst`).

## ADR-008 Project-contained toolchain
- **Context:** User asked for a contained environment; Docker is not installed.
- **Decision:** `scripts/setup-toolchain.sh` downloads JDK 17, Android SDK and Gradle into `.toolchain/` (git-ignored). `scripts/env.sh` points the shell at it. Nothing is installed system-wide.

## ADR-009 Hilt for dependency injection
- **Decision:** Hilt with KSP. Standard for Android, gives `@HiltViewModel` and compile-time checks.

## ADR-010 Signed releases on GitHub Releases
- **Context:** Users need a download they can install, and later updates must install over it.
- **Decision:** One release key (`~/.android-signing/`, password in the Keychain). CI reads it from GitHub Secrets. Pushing a `v*.*.*` tag builds a signed, minified APK and publishes it with a SHA-256 file. Signing settings come only from environment variables, so no secret is ever in the repo.
- **Why not the debug APK:** each machine has its own debug key, so a build from CI could not update one built on the Mac.
- **Why not the Play Store yet:** it needs a paid developer account and an AAB upload. That can be added later with the same key.
- **Consequences:** losing the key breaks updates, so it must be backed up. See [[Releasing]].
