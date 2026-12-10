# Chat to Calendar

Android app. Share a WhatsApp message (or paste one), check the event it found, save it to Google Calendar.

- **Review before save.** Title, date, time, place, reminder and calendar can all be edited.
- **Clash warnings.** Your calendars are read, and any overlap with the new event is shown.
- **Reminders.** Pick a preset or a custom time. The default is set in Settings.
- **Upcoming list.** Shows the next 30 days from every calendar on the phone.
- **No account and works offline.** Uses the Android Calendar Provider, which Google Calendar syncs.
- **Any phone.** Uses Google ML Kit when it is there and built-in text rules when it is not. No LLM.
- **Material 3.** Dynamic color and dark mode. Android 8.0 or newer.

## Build

```bash
bash scripts/setup-toolchain.sh   # JDK 17 + Android SDK + Gradle into .toolchain/ (nothing system-wide)
source scripts/env.sh
./gradlew testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To run it, see `docs/Testing on a device.md`.

## Docs

`docs/` is an Obsidian vault. Start at `docs/Home.md`. It covers the architecture, decisions, parser rules, dev reference and build log.

## Stack

Kotlin, Jetpack Compose, Material 3, Hilt, Coroutines/Flow, DataStore, Navigation Compose, ML Kit Entity Extraction, JUnit, Truth, Turbine.
