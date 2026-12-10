---
tags: [chat-to-calendar, architecture]
---
# Architecture

Follows Google's [Guide to app architecture](https://developer.android.com/topic/architecture):
UI layer (Compose + ViewModel, unidirectional data flow) → domain layer (pure Kotlin) → data layer (repositories).
This is MVVM, the Android counterpart of MVC. Back to [[Home]].

## Layers

```mermaid
flowchart LR
  WA[WhatsApp share / clipboard] --> MA[MainActivity]
  MA --> PS[(PendingShareRepository)]
  PS --> RVM[ReviewViewModel]
  RVM --> MP[MessageParser]
  MP --> SPL[MultiEventSplitter]
  MP --> ML[MlKitEntitySource]
  MP --> RB[RuleBasedDateTimeParser]
  MP --> REC[RecurrenceDetector]
  RVM --> OCR[ImageTextReader / ML Kit OCR]
  RVM --> WR[WidgetRefresher]
  UVM --> WR
  WR --> W[UpcomingWidget - Glance]
  W --> CR
  RVM --> CR[CalendarRepository]
  UVM[UpcomingViewModel] --> CR
  SVM[SettingsViewModel] --> SR[SettingsRepository]
  RVM --> SR
  CR --> CP[(Android Calendar Provider)]
  CP <--> GC[Google Calendar sync]
  SR --> DS[(DataStore)]
```

| Layer | Package | Android-free? | Tested by |
|---|---|---|---|
| UI | `ui/*` (screens, view models, theme, components) | No | `ReviewViewModelTest` |
| Domain | `domain/*` (models, parser, conflicts, repo interfaces) | Yes | parser, extractor, conflict tests |
| Data | `data/*` (Calendar Provider, DataStore, ML Kit, share holder) | No | manual on device |
| DI | `di/AppModule.kt` (Hilt) | No | compile time |

## Package map

```
com.vicariousvision.chattocalendar
├── ChatToCalendarApp.kt        @HiltAndroidApp, warms up ML Kit model
├── MainActivity.kt             share intent → PendingShareRepository, sets Compose content
├── di/AppModule.kt             Clock, IO dispatcher, DataStore, parser, repo bindings
├── domain/
│   ├── model/                  CalendarInfo, CalendarEvent, ParsedMessage, EventDraft, AppSettings, ReminderOption
│   ├── model/Recurrence.kt     repeat rule <-> RRULE (FREQ/INTERVAL/BYDAY, others kept raw)
│   ├── parser/                 MessageCleaner, Vocabulary (en/af/zu), RuleBasedDateTimeParser, RecurrenceDetector,
│   │                           MultiEventSplitter, TitleExtractor, LocationExtractor, LayeredMessageParser
│   ├── repository/             CalendarRepository, SettingsRepository, PendingShareRepository, ImageTextReader, WidgetRefresher
│   ├── ConflictDetector.kt     half-open overlap checks
│   ├── DuplicateDetector.kt    same start + similar title
│   └── IcalDuration.kt         P3600S / PT1H parsing for repeating events
├── data/
│   ├── calendar/               CalendarProviderRepository (CalendarContract)
│   ├── ocr/                    MlKitImageTextReader (ML Kit Text Recognition, bundled)
│   ├── parser/                 MlKitEntitySource (ML Kit Entity Extraction)
│   ├── settings/               DataStoreSettingsRepository
│   └── share/                  InMemoryPendingShareRepository
└── ui/
    ├── navigation/AppNavHost   routes: upcoming, review?manual=, edit/{eventId}, settings
    ├── components/             CalendarPermissionGate, ReminderPicker, CalendarPicker, date/time dialogs
    ├── upcoming/ review/ settings/   Screen + ViewModel each (Review also does edit and manual)
    ├── widget/UpcomingWidget   Glance home-screen widget + receiver + GlanceWidgetRefresher
    ├── format/Formats          locale date/time strings
    └── theme/Theme             Material 3, dynamic color
```

## Key flows

**Share → save**
1. WhatsApp sends `ACTION_SEND` text/plain to `MainActivity`.
2. `MainActivity` puts the text in `PendingShareRepository`.
3. `AppNavHost` sees pending text and opens Review.
4. `ReviewViewModel` consumes it and calls `MessageParser.parse`.
5. The parser tries ML Kit, then rules, then gives up (manual entry).
6. Every change to date/time re-queries the calendar for overlaps.
7. Save → `CalendarRepository.insert` writes `Events` + `Reminders` rows.
8. Google Calendar's sync adapter uploads it (now, or when online).

**Several events, not-an-event, duplicates**
`parseAll` gives one `EventForm` per event.
- If nothing has a date or time, the form's date stays null. Save is then off, and the "not an event" card shows.
- For each form, the whole day is read so `ConflictDetector` and `DuplicateDetector` can both run on it.

**Edit**
`edit/{eventId}` opens the same Review screen in `EDIT` mode. `CalendarRepository.event()` reads the row and its first reminder. Save calls `update()`, which replaces the reminder rows.

**Screenshot**
The share goes to `SharedContent.Image(uri)`, then `ImageTextReader`, then `cleanScreenshot`, then the same `parse()` as text.

**Upcoming list**
`CalendarRepository.changes()` is a `ContentObserver` flow. Any calendar change reloads the next 30 days from `Instances` (recurring events expanded). `ConflictDetector.clashingIds` marks overlaps.

## Rules for this codebase
- Domain code never imports `android.*`. Keep it unit-testable on the JVM.
- Screens are stateless (`XScreen(state, callbacks)`); `XRoute` wires the ViewModel.
- One immutable `UiState` data class per screen, exposed as `StateFlow`.
- Time comes from the injected `Clock`, never `now()` without it (tests use a fixed clock).
