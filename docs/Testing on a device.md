---
tags: [chat-to-calendar, howto]
---
# Testing on a device

Back to [[Home]]. The agent's sandbox cannot open an emulator window, so these run in **your** terminal.

## One-time setup
```bash
cd ~/Documents/chat-to-calendar
bash scripts/setup-toolchain.sh                 # JDK, SDK, Gradle into .toolchain/
WITH_EMULATOR=1 bash scripts/setup-toolchain.sh # adds emulator + Pixel 8 image (~1.5 GB)
```

## Run on the emulator
```bash
source scripts/env.sh
emulator -avd chat2cal &          # opens the emulator window
adb wait-for-device
./gradlew installDebug
adb shell am start -n com.vicariousvision.chattocalendar/.MainActivity
```
The emulator needs a Google account (Settings → Passwords & accounts) for Google Calendar sync. Without one, the local "My calendar" still works.

## Test a share without WhatsApp
```bash
adb shell am start -a android.intent.action.SEND -t text/plain \
  --es android.intent.extra.TEXT "'Braai at Siphos on Saturday 3-5pm'" \
  -n com.vicariousvision.chattocalendar/.MainActivity
```

## Run on your phone
1. Phone: Settings → About → tap *Build number* 7 times → Developer options → USB debugging on.
2. Plug in, accept the prompt.
3. `source scripts/env.sh && ./gradlew installDebug`

## Or just copy the APK
`app/build/outputs/apk/debug/app-debug.apk` → send to phone → open → allow install from this source.

## Automated device tests
With the emulator running:
```bash
./gradlew assembleDebug assembleDebugAndroidTest assembleRelease -PsmokeSigning=debug
bash scripts/ci-device.sh
```
CI runs the same steps on every push and PR (job `device`, API 34 emulator).

## Manual checklist
- [ ] First launch asks for calendar access with a reason.
- [ ] Upcoming shows next 30 days, clashes have a warning icon.
- [ ] WhatsApp → long-press message → Share → *Add to calendar* opens Review.
- [ ] Review shows title, date, time, place, reminder, calendar.
- [ ] Clash card appears when the time overlaps an event.
- [ ] Save → event in Google Calendar with the chosen reminder.
- [ ] Airplane mode: share + save still work; event syncs after.
- [ ] Dark mode and dynamic colors look right.
- [ ] A message like "lol ok" shows "This doesn't look like an event"; Discard closes; Save stays off.
- [ ] Sharing the same invite twice shows "Already in your calendar".
- [ ] Sharing while editing asks "Replace this event?"; closing with edits asks to discard.
- [ ] "Mon 9am standup, Wed 2pm review" shows 2 events with tick boxes.
- [ ] "Choir every Tuesday 7pm" sets Repeat to "Every week on Tue".
- [ ] Afrikaans: "Braai op Saterdag om 3"; isiZulu: "Umhlangano ngoMgqibelo ngo-10".
- [ ] Share a WhatsApp screenshot; the text is read; send times are ignored.
- [ ] Upcoming → tap event → Edit changes it; repeating event delete asks "This event / All events".
- [ ] + button opens an empty form; "Show the next 30 days" loads more.
- [ ] Home screen → Widgets → Chat to Calendar: shows the next 3 days; + opens Paste.
