---
tags: [chat-to-calendar, log]
---
# Build Log

Newest first. Back to [[Home]].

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
