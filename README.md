# RE Ride & Earn

A personal Android app for saving up to a Royal Enfield, one shift at a time. Log what each shift earned, take off the fuel, and see how many days are left until the showroom.

It works fully offline: no account, no ads, and no internet permission. All data stays on the phone.

| Home | Calendar | Settings | Look & Feel |
|---|---|---|---|
| <img src="docs/home.png" width="200" alt="Home screen with the goal arc, quick log and today's net"> | <img src="docs/calendar.png" width="200" alt="Calendar sheet for picking a day"> | <img src="docs/settings.png" width="200" alt="Goal and settings screen"> | <img src="docs/look-and-feel.png" width="200" alt="Look and Feel sheet with theme, accent and motion"> |

The screenshots show sample data.

## Features

- **Quick log:** enter the shift's gross and fuel, or use the quick-add chips. Add to the day's entry or replace it, and undo a save.
- **Goal arc:** shows progress toward the bike, with a flag at the next milestone. Swap the middle figure between days to go, showroom date, amount left and daily pace.
- **Late-night shifts:** anything logged before the cutoff (6:00 AM by default) counts toward the previous day.
- **Rest days:** mark a day off without breaking the streak.
- **Savings rule:** put 100% of net toward the bike, or a fixed percentage.
- **Analytics:** week, month and year views with totals, daily average, best day, a shift heatmap and trend charts.
- **Reminders:** before a shift, after a shift (skipped if already logged), a weekly recap and milestones. Times and messages can be changed.
- **Home screen widget:** goal progress in four sizes.
- **Look and feel:** light and dark themes, five accent colours, four motion styles, and a black or yellow app icon.
- **Backup:** export to JSON or CSV, and restore from either.

## Install

Needs Android 13 or newer on a 64-bit ARM phone.

1. Download `RideEarn.apk` from [Releases](../../releases/latest) to the phone and open it. Allow installing from that source if asked.
2. Allow notifications so reminders can show.
3. On Samsung phones, tap **Fix now** in Settings so reminders aren't delayed.

Or install over USB:

```
adb install -r --user 0 RideEarn.apk
```

`--user 0` stops Samsung's Dual App profile from getting a second copy. Updating this way keeps the data.

## How the estimate works

Daily pace is the average amount put toward the bike per logged day, over the last 30 days (7, 14 or 90 can be chosen in Settings).

- Rest days count as zero. Days with no entry are ignored, so mark days off as rest days to keep the estimate honest.
- Until there are 7 logged days, the daily target fills in for the missing ones.

Changing the daily target or savings rule affects new entries only. Past shifts keep the values they were logged with.

## Backup and restore

Data lives only on the phone, so export a JSON backup now and then from **Settings > Data Safety & Backup**.

- **JSON** holds every shift and all settings.
- **CSV** holds shifts only, for use in a spreadsheet.

Restoring replaces days that are in the backup file and leaves other days alone. A JSON restore also replaces the settings.

## Build

Needs JDK 17 or newer and the Android SDK with platform 37. Gradle downloads itself on the first build.

Run these from the `android` folder in PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest    # unit tests
.\gradlew.bat :app:assembleDebug        # debug build, installs beside the real app
.\release.ps1                           # tests, signed release, signature check, ..\RideEarn.apk
```

Before each release, raise `versionCode` and `versionName` in `android/app/build.gradle.kts`.

### Publish

Commit the new `RideEarn.apk`, then push a tag that matches the version. GitHub publishes the APK to Releases on its own.

```powershell
git tag v1.7
git push origin main v1.7
```

### Signing

Release builds are signed with a private key in `signing/`, next to the `android` folder:

```
signing/
  karthik-release.jks     the key
  keystore.properties     storeFile, storePassword, keyAlias, keyPassword
```

Git ignores this folder. **Never commit or share it, and keep a backup.** If the key is lost, an update can't be installed over the existing app. Without the folder, `assembleRelease` produces an unsigned APK.

## Project layout

```
Idea/                 original blueprint and mockups
docs/                 screenshots
android/app/src/main/java/com/rideearn/re/
  data/               models, database, settings, backup format
  logic/              pace, streaks, milestones and summaries
  notify/             reminders and alarms
  ui/                 screens, sheets, animations and theme
  widget/             home screen widget
android/app/src/test/ unit tests
```

## Built with

Kotlin, Jetpack Compose, Room, DataStore, Glance for the widget, AndroidX Graphics Shapes for the morphing shapes, and [Lucide](https://lucide.dev) icons. Fonts are Nunito, Instrument Sans and JetBrains Mono.

---

Made by Karthik Ragiri, Paper Street Web.
