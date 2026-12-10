---
tags: [chat-to-calendar, log]
---
# Build Log

Newest first. Back to [[Home]].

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
