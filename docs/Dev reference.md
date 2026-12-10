---
tags: [chat-to-calendar, reference, agent]
---
# Dev reference

Read this before changing code. Kept up to date by the agent. Back to [[Home]].

## Commands (from repo root)
| Task | Command |
|---|---|
| Set up toolchain (once) | `bash scripts/setup-toolchain.sh` |
| Use toolchain in a shell | `source scripts/env.sh` |
| Unit tests | `./gradlew testDebugUnitTest` |
| Debug APK | `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk` |
| Lint | `./gradlew lintDebug` → `app/build/reports/lint-results-debug.html` |
| Install on device | `./gradlew installDebug` |
| Everything CI runs (job 1) | `./gradlew testDebugUnitTest lintDebug assembleDebug` |
| Device tests (job 2, needs a running emulator) | `./gradlew assembleDebug assembleDebugAndroidTest assembleRelease -PsmokeSigning=debug && bash scripts/ci-device.sh` |
| Signed release APK (local) | `bash scripts/release-local.sh` |
| Publish a release | `git tag -a vX.Y.Z -m vX.Y.Z && git push origin vX.Y.Z` (see [[Releasing]]) |

Always `source scripts/env.sh` first. It sets `JAVA_HOME`, `ANDROID_HOME`, `GRADLE_USER_HOME` inside `.toolchain/`.

## Versions (see `gradle/libs.versions.toml`)
| Thing | Version | Note |
|---|---|---|
| JDK | Temurin 17 | |
| Gradle | 9.9.4 | AGP 9.5 needs ≥ 9.6 |
| AGP | 9.5.3 | built-in Kotlin: no `kotlin-android` plugin, use `kotlin { compilerOptions }` |
| Kotlin | 2.4.21 | **held**: Hilt 2.61 can't read 2.5 metadata |
| KSP | 2.3.15 | |
| Compose BOM | 2026.12.00 | Compose 1.13, Material 3 1.5 |
| Material icons extended | 1.7.8 | frozen upstream, pinned |
| Hilt / androidx.hilt | 2.61 / 1.4.0 | `hiltViewModel` is in `androidx.hilt.lifecycle.viewmodel.compose` |
| Glance | 1.2.0 | widget |
| ML Kit entity / text recognition | 16.0.0-beta6 / 16.0.1 | text model bundled |
| compileSdk / targetSdk / minSdk | 37.1 / 36 / 26 | `compileSdk { version = release(37) { minorApiLevel = 1 } }` |

Lint exceptions live in `app/lint.xml`, each with a reason.

## Conventions
- Package root `com.vicariousvision.chattocalendar`.
- Layers: `ui` → `domain` ← `data`. `domain` has no `android.*` imports.
- Each screen: `XRoute` (wires `hiltViewModel()`), stateless `XScreen(state, callbacks)`, `XViewModel` with one `StateFlow<XUiState>`.
- Inject `Clock`; never call `LocalDate.now()` without it in logic.
- New dependency → add to `libs.versions.toml`, not inline.
- New parser phrase → test first, then update [[Parsing rules]].
- Log every work session in [[Build Log]]; record big choices in [[Decisions]].

## Calendar Provider gotchas
- All-day events: `DTSTART`/`DTEND` at **UTC midnight**, `EVENT_TIMEZONE = "UTC"`, `ALL_DAY = 1`.
- Timed events need `EVENT_TIMEZONE` (we use the phone zone).
- Read occurrences from `Instances` (expands recurring events), not `Events`.
- Deleting by `Events` id removes the whole recurring series.
- Reminder = row in `Reminders` (`EVENT_ID`, `MINUTES`, `METHOD_ALERT`).
- Only calendars with `CALENDAR_ACCESS_LEVEL >= CAL_ACCESS_CONTRIBUTOR` are writable.
- **Repeating events** use `RRULE` + `DURATION` (`P3600S`, or `P1D` for all-day) and `DTEND = null`. Switching back to one-off sets `DTEND` again and clears both.
- **Delete one occurrence:**
  - **Synced series** (`_SYNC_ID` set, e.g. Google): insert into `Events.CONTENT_EXCEPTION_URI/{id}` with `ORIGINAL_INSTANCE_TIME` + `STATUS_CANCELED`.
  - **Unsynced series** (new, offline or phone-only): append the instance to the series' `EXDATE` (`20261221T070000Z`, comma-separated). The AOSP exception path re-expands only the exception row, so it hides every occurrence. Also resend `DTSTART`, `RRULE`, `DURATION`, `EVENT_TIMEZONE` and `ALL_DAY` in the same update, or the provider skips rebuilding instances. The device tests found both.
  - **An exception row** (`ORIGINAL_ID` set): set its `STATUS` to cancelled.
  - For all-day events the instance time is UTC midnight.
- **Delete all** for an exception row deletes `ORIGINAL_ID`, which is the series.
- The Instances window is **inclusive** at both ends. `eventsBetween` trims the result to half-open `[start, end)`.
- Instances: `RRULE` or `ORIGINAL_ID` not null means it's part of a series (`CalendarEvent.isRecurring`).
- Device tests make a throw-away local calendar through the sync-adapter URI (`CALLER_IS_SYNCADAPTER`, `ACCOUNT_TYPE_LOCAL`).

## Material 3 1.5 notes
- Use `AppListItem` (in `Pickers.kt`), not `ListItem` directly. It wraps the deprecated overload in one place.
- Dropdowns: `ExposedDropdownMenu` is a top-level import, with `menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)`.
- Clipboard: `LocalClipboard.current.getClipEntry()?.clipData` inside a coroutine.

## ML Kit gotchas
- `downloadModelIfNeeded()` runs at app start (`ChatToCalendarApp`), 2 min timeout.
- During a parse the model gets 3 s, then the rule parser is used.
- `DateTimeEntity.dateTimeGranularity < GRANULARITY_HOUR` means "date only".
- No Play Services (e.g. Huawei) → `getClient` or download fails → rules only.

## Sandbox note for the agent
The agent can build and unit-test but cannot open the emulator window. Device steps live in [[Testing on a device]].
