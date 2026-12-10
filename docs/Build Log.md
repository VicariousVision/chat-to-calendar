---
tags: [chat-to-calendar, log]
---
# Build Log

Newest first. Back to [[Home]].

## 2026-12-10: v0.2.0, the 15 improvements

**Goal:** Build every item from the improvement list. Branch `feat/v0.2.0`.

| # | Item | Where |
|---|---|---|
| 1 | A message with no date or time shows "This doesn't look like an event" and can't be saved. It offers Discard or Add it anyway. | `ReviewViewModel.notAnEvent`, `NotAnEventCard` |
| 2 | Duplicate warning ("Already in your calendar"). The button changes to "Save anyway". | `DuplicateDetector`, `DuplicateCard` |
| 3 | Emulator job in CI: Compose UI tests, real Calendar Provider tests, and a crash check of the minified release build | `ci.yml` `device`, `scripts/ci-device.sh`, `app/src/androidTest` |
| 4 | Deleting a repeating event asks "This event / All events" | `deleteOccurrence` (cancelled exception row) |
| 5 | A new share while you have unsaved edits asks "Replace this event?". Closing with edits asks before discarding. | `pendingReplacement`, `BackHandler` |
| 6 | Edit events inside the app | `edit/{eventId}` route, `CalendarRepository.event()/update()` |
| 7 | Add an event by hand: the + button, or "Create an event by hand" | `review?manual=true` |
| 8 | Upcoming: "Show the next 30 days", up to a year | `UpcomingViewModel.loadMore` |
| 9 | Libraries updated to the latest stable versions | see below |
| 10 | Removed the empty "published" release | GitHub |
| 11 | Several events in one message, each with a tick box | `MultiEventSplitter`, `parseAll`, `EventTabs` |
| 12 | Share or pick a screenshot. Text is read on the phone. | `MlKitImageTextReader`, `MessageCleaner.cleanScreenshot` |
| 13 | Afrikaans and isiZulu day, month and time words | `Vocabulary` |
| 14 | Home-screen widget (Glance) | `ui/widget/UpcomingWidget.kt` |
| 15 | Repeats ("every Tuesday", "weekly", "elke Dinsdag"), a Repeat picker, and RRULE + DURATION writes | `Recurrence`, `RecurrenceDetector` |

### Library updates (item 9)
- AGP 8.7.3 → **9.5.3**. AGP 9 compiles Kotlin itself, so the `kotlin-android` plugin and `kotlinOptions` were removed in favour of `kotlin { compilerOptions }`.
- Gradle 8.11.1 → **9.9.4**. AGP 9.5 needs at least 9.6.
- Kotlin 2.0.21 → **2.4.21**, not 2.5.0. Hilt 2.61 cannot read Kotlin 2.5 metadata yet (`Provided Metadata instance has version 2.5.0, while maximum supported version is 2.4.0`).
- Compose BOM → 2026.12.00 (Compose 1.13, Material 3 1.5). Compose 1.13 requires compileSdk **37.1**.
- Material 3 1.5 API changes:
  - `MenuAnchorType` became `ExposedDropdownMenuAnchorType`.
  - `ExposedDropdownMenu` is now a top-level import.
  - `ListItem(headlineContent=…)` is deprecated, so the `AppListItem` wrapper keeps the change in one place.
- `LocalClipboardManager` → `LocalClipboard` (suspend `getClipEntry()`).
- `hiltViewModel` moved to `androidx.hilt:hilt-lifecycle-viewmodel-compose`.
- `material-icons-extended` is pinned to 1.7.8, its last version.
- Others: core-ktx 1.19.1, activity 1.13.0, lifecycle 2.11.1, navigation 2.10.2, DataStore 1.3.0, coroutines 1.11.0, ML Kit entity 16.0.0-beta6, KSP 2.3.15, Hilt 2.61.
- targetSdk 35 → 36. 37 waits for a test on a device (ADR-016).

### Results
- `testDebugUnitTest`: **111 tests, 0 failures** (55 in v0.1.0).
- `lintDebug`: **0 errors**. The remaining deliberate exceptions are listed in `app/lint.xml`, each with its reason.
- `assembleDebugAndroidTest` compiles 11 device tests. They run in CI on an API 34 emulator.
- Signed release APK: **27.1 MB**. That is ARM-only. With all CPU types it would be 60.6 MB, mostly the bundled text recognition model.

### Problems hit and fixed
- **Release build crashed on start. The smoke test caught it before any user did.** Glance pulls in WorkManager 2.7.1 with Room 2.2.5, and in the minified build that fails with `Failed to create an instance of androidx.work.impl.WorkDatabase`. The fix pins WorkManager 2.12.0, which brings Room 2.7.0. Item 3 was added for exactly this kind of bug.
- **Provider window is inclusive at both ends.** An event starting exactly at the window's end was returned. `eventsBetween` now trims to `[start, end)`.
- **Deleting one occurrence hid the whole series** on a calendar that hasn't synced, found by the device tests. In AOSP, `CalendarInstancesHelper` re-expands an unsynced series from the exception row's id, not the series id (its own comment says "passing rowId is wrong if this is an exception"). Unsynced series now use `EXDATE`, and the update must also resend `DTSTART`/`RRULE`/`DURATION`, otherwise `updateInstancesLocked` returns early ("Missing DTSTART") and nothing changes. Synced series keep the documented exception insert. Tests added for daily, all-day and two removals.
- **Bug from v0.1.0, found by the new device tests.** Events saved by the app didn't appear in Upcoming, the clash check or the duplicate check until a sync set their `STATUS`. The query used `STATUS != CANCELED`, and in SQL that is never true when `STATUS` is NULL. The filter now allows NULL, and a regression test was added (`newEventsShowUpBeforeAnySync`).
- "every Mon and Wed" only found Monday, because short day names weren't allowed after "and".
- "Mon 9am standup" wasn't read, because short day names needed a lead-in word. They are now also allowed at the start of a line when a number follows.
- Overlapping spans from ML Kit and the rules could break title cleanup. The fix blanks them with same-length spaces.
- Moving `mipmap-anydpi-v26` to `mipmap-anydpi` broke aapt2, so the move was reverted and the lint warning is suppressed with a reason.

### Not verified yet
- The device tests and the release smoke test only run in GitHub Actions. They don't run here, because the sandbox has no emulator.
- The widget hasn't been seen on a real home screen.
- OCR has only been tested with fakes and the smoke test. Real WhatsApp screenshots still need trying.

## 2026-12-10: signed releases

**Goal:** Publish installable APKs on GitHub the proper way: signed with one key and built by CI.

### Done
1. Made a release keystore at `~/.android-signing/chat-to-calendar-release.jks` (RSA 4096). The password went into the macOS Keychain and was never printed.
2. Changed `app/build.gradle.kts`:
   - The signing config reads environment variables only.
   - `versionName` and `versionCode` come from environment variables.
   - Added `isShrinkResources`.
3. Added `scripts/release-local.sh`, which signs on this Mac using the Keychain password.
4. Added GitHub Secrets: `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`.
5. Added `.github/workflows/release.yml`. Pushing a tag runs the tests, builds a signed APK, verifies it, and publishes the release with its SHA-256 file and install notes.
6. Wrote [[Releasing]] and ADR-010.

### Results
- Local signed release APK: 18.6 MB (the debug build is 36 MB). `apksigner verify` passes, and the cert SHA-256 starts with `37:09:58:E4`.
- First release: `v0.1.0`. See [[Releasing]] for the link.

### Not verified yet
- The minified (R8) build hasn't run on a device yet. If it crashes on start, check for missing ProGuard keep rules.

## 2026-12-10: v0.1.0, first working build

**Goal:** Build the approved plan: share or paste a message, review it, save it to Google Calendar, show upcoming events and clashes, set reminders, work offline, use any phone.

### Done
1. **Toolchain.** Docker is not installed, so JDK 17, the Android SDK (platform 35, build-tools 35) and Gradle 8.11.1 were downloaded into `.toolchain/`. It is git-ignored and about 1 GB. `scripts/setup-toolchain.sh` rebuilds it. See [[Decisions#ADR-008 Project-contained toolchain]].
2. **Project.** Single `:app` module with a version catalog and Hilt + KSP. Material 3 with dynamic color. Adaptive launcher icon.
3. **Domain.**
   - `MessageCleaner` removes WhatsApp copy headers.
   - `RuleBasedDateTimeParser` finds dates and times with no model.
   - `TitleExtractor` and `LocationExtractor` pull out the title and place.
   - `LayeredMessageParser` tries ML Kit, then the rules, then manual entry.
   - `ConflictDetector` finds overlaps.
4. **Data.**
   - `CalendarProviderRepository` reads calendars and instances, inserts events with a reminder, deletes events, and observes changes.
   - `DataStoreSettingsRepository` stores the defaults.
   - `MlKitEntitySource` wraps ML Kit.
   - `InMemoryPendingShareRepository` holds shared text.
5. **UI.**
   - Permission gate that explains why it needs calendar access.
   - Upcoming: a large top bar, events grouped by day, a clash icon, a detail sheet with Open/edit and Delete, and a Paste FAB.
   - Review: message card, clash card, title, all-day switch, date and time pickers, location, reminder picker (presets + custom), calendar picker, and a switch to add the message to notes.
   - Settings: default calendar, reminder and event length.
6. **Share target.** An `ACTION_SEND text/plain` filter makes the app appear as "Add to calendar" in WhatsApp's share sheet.
7. **Tests.** 55 JVM unit tests: parser, extractors, cleaner, conflicts, layered parser and `ReviewViewModel`.
8. **Docs.** This Obsidian vault.
9. **CI.** GitHub Actions runs tests, lint and the debug build on each push.

### Results
- `./gradlew testDebugUnitTest`: **55 tests, 0 failures**.
- `./gradlew assembleDebug`: `app-debug.apk` built (36 MB, debug and unminified).
- `./gradlew lintDebug`: **0 errors**. All 37 warnings say a newer dependency version exists.

### Fixed during the build
- "Dinner at Nando's Sea Point on Friday" gave the location "…Sea Point on Friday". The fix removes `on` as a joining word and stops at weekday words.

### Not verified yet
- Nothing has run on a real device or emulator yet, because the sandbox cannot show a window. Use the checklist in [[Testing on a device]].
- The ML Kit path has only been tested with fakes. The real model needs Play Services.
