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
  --es android.intent.extra.TEXT "'Braai at Sipho\'s on Saturday 3-5pm'" \
  -n com.vicariousvision.chattocalendar/.MainActivity
```

## Run on your phone
1. Phone: Settings → About → tap *Build number* 7 times → Developer options → USB debugging on.
2. Plug in, accept the prompt.
3. `source scripts/env.sh && ./gradlew installDebug`

## Or just copy the APK
`app/build/outputs/apk/debug/app-debug.apk` → send to phone → open → allow install from this source.

## Manual checklist
- [ ] First launch asks for calendar access with a reason.
- [ ] Upcoming shows next 30 days, clashes have a warning icon.
- [ ] WhatsApp → long-press message → Share → *Add to calendar* opens Review.
- [ ] Review shows title, date, time, place, reminder, calendar.
- [ ] Clash card appears when the time overlaps an event.
- [ ] Save → event in Google Calendar with the chosen reminder.
- [ ] Airplane mode: share + save still work; event syncs after.
- [ ] Dark mode and dynamic colors look right.
