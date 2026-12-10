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
| Everything CI runs | `./gradlew testDebugUnitTest lintDebug assembleDebug` |
| Signed release APK (local) | `bash scripts/release-local.sh` |
| Publish a release | `git tag -a vX.Y.Z -m vX.Y.Z && git push origin vX.Y.Z` (see [[Releasing]]) |

Always `source scripts/env.sh` first. It sets `JAVA_HOME`, `ANDROID_HOME`, `GRADLE_USER_HOME` inside `.toolchain/`.

## Versions (see `gradle/libs.versions.toml`)
| Thing | Version |
|---|---|
| JDK | Temurin 17 |
| Gradle | 8.11.1 |
| AGP | 8.7.3 |
| Kotlin | 2.0.21 (+ Compose compiler plugin) |
| KSP | 2.0.21-1.0.28 |
| Compose BOM | 2024.12.01 |
| Hilt | 2.53.1 |
| ML Kit entity-extraction | 16.0.0-beta5 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 (Android 8.0) |

Lint only warns that newer versions exist. Upgrade together, then rerun the CI command.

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

## ML Kit gotchas
- `downloadModelIfNeeded()` runs at app start (`ChatToCalendarApp`), 2 min timeout.
- During a parse the model gets 3 s, then the rule parser is used.
- `DateTimeEntity.dateTimeGranularity < GRANULARITY_HOUR` means "date only".
- No Play Services (e.g. Huawei) → `getClient` or download fails → rules only.

## Sandbox note for the agent
The agent can build and unit-test but cannot open the emulator window. Device steps live in [[Testing on a device]].
