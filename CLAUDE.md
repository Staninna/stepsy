# Stepsy: droid fork

A personal fork of nvllz/stepsy, maintained as a droid app and shipped as signed GitHub releases.
The fork replaces every screen, dialog and widget with a Material 3 Expressive UI (wallpaper
colors, Expressive shapes and motion), drops the milestone badges and adds more stats. The step
database and the backup format stay upstream's; step counting is upstream's service with fork hooks.
Load the droid skill with `/droid` before any branch, sync, signing or release work.

## This repo

- `origin` is the fork (Staninna/stepsy), `upstream` is the original (nvllz/stepsy).
- `my-main` holds all fork work and is the GitHub default branch. `master` mirrors `upstream/master`.
- Install mode: replace. The fork keeps `com.nvllz.stepsy`. Users move over by exporting a backup
  in upstream Stepsy and importing it in the fork, so the backup format stays upstream's.
- Release build: `:app:assembleFossRelease` (the `foss` flavor, no Google Play services), JDK 21.
  Unit and screenshot tests: `./gradlew :app:testFossDebugUnitTest`.
- Build tooling is ahead of upstream: AGP 9 with `android.builtInKotlin=false` and
  `android.newDsl=false` so upstream's Groovy DSL keeps working, Kotlin 2.3, compileSdk 37.2,
  JVM 11, material3 1.5. targetSdk and minSdk stay upstream's.
- `.github/workflows/release.yml` is the droid release workflow. Upstream's `android.yml` fails on
  every push (retired `upload-artifact@v1`); leave it alone.

## Ground rules

- **A push to `my-main` is a release.** CI tags it `v<versionName>-fork.<n>`; the tip commit's body
  becomes the release notes. Merge upstream in, never rebase.
- **Heavy work goes through the shared queue:** `~/code/android-apps/heavy.sh run stepsy -- ./gradlew …`.
- **Test on the emulator, never on a physical phone.** `~/code/android-apps/emu.sh` manages the
  shared one.
- **Verify before committing:** unit tests and the debug build. Before pushing, also
  `:app:assembleFossRelease`, then install that minified APK on the shared emulator and open
  every tab: R8 problems only show up there. v2.0.0-fork.2 crashed at launch from one (WorkManager's
  database constructor stripped) while every test passed.
- **Signing keys are hands-off.** Only the droid scripts touch them.
- **Backups:** Seedvault backup-ready through `res/xml/fork_data_extraction_rules.xml`; everything
  goes in. Check it again when a change adds or moves stored data.

## Seeing the UI without a phone

Every fork screen has a Robolectric screenshot test that writes PNGs to
`app/build/fork-screenshots/` (helper: `app/src/test/java/com/nvllz/stepsy/fork/ScreenshotSupport.kt`).
Run the unit tests and look at them after any UI change. They render on sdk 30, so the fallback
palette shows; on a phone the colors follow the wallpaper.

The emulator has no step sensor, and without one the service stops at once. A debug build takes
sensor readings over adb instead (`fork/count/StepFeed.kt`), as a running total since boot:

    adb shell am broadcast -a com.nvllz.stepsy.debug.READING -p com.nvllz.stepsy.debug --ei value 1200

## Fork code and hooks

Each fork change is either in a fork file or marked where it touches upstream, so every upstream
sync merges cleanly and a conflict shows at a glance whose line it is.

- **New code goes in fork files**: `app/src/main/java/com/nvllz/stepsy/fork/` (`theme/`, `common/`,
  `home/`, `trends/`, `records/`, `settings/`, `onboarding/`, `widget/`, `data/`, `day/`, `count/`,
  `live/`, `nudge/`), tests in `app/src/test/java/com/nvllz/stepsy/fork/`. Resources get a `fork_` prefix
  (`values/fork_strings_<area>.xml`, `layout/fork_*`, `drawable/ic_fork_*`). Fork files need no markers.
- **An upstream file gets a hook, not logic.** A hook is the smallest edit that hands off to fork
  code, usually one call. Once it needs more than a call and a condition, move the body into a fork
  file and call that.
- **Every changed upstream line carries `fork: <why>`** in the file's comment syntax (`//` in
  Kotlin and Gradle, `#` in properties, `<!-- -->` in XML). A hook spanning several lines gets the
  comment on the line above it.
- **Call fork code fully qualified** (`com.nvllz.stepsy.fork.theme.ForkTheme(…)`), so the upstream
  import block stays untouched.
- **Upstream screens stay as dead code.** Leaving them avoids modify/delete conflicts; R8 strips them.
- **Fork screens reuse upstream's data layer** (`Database`, `AppPreferences`, `HomeData`,
  `ReportCompute`, `ReportData`, `AchievementsData`, `StepUpdates`, `MotionService` intents) through
  its public API. Pure stat logic the fork adds lives in `fork/data/` with unit tests.
- **Every hook, in one list:**

      grep -rn "fork" app/src/main app/build.gradle build.gradle gradle.properties | grep -v "/fork/"

- **The sleep-based day lives in `fork/day/`** and owns the most hooks. The rule and its
  thresholds are in `DayRule.kt`. `MotionService` feeds a wall-clock hour log
  (`recordSlot`, `slotFor`, `flushSlots`, `seedSlots`) into its own database, `fork_day.db`
  (tables `hours`, `days` and `screen`), and hands each rollover to `DayHistory.onRollover`.
  `MotionService.onCreate` and `onDestroy` start and stop `ScreenLog`, a runtime receiver for
  screen on, off and unlock that writes the `screen` table with a marker for each recording
  start and stop. Nights the screen was recorded through use screen use as a sleep signal;
  others keep the step rule. `days.start_by` says what started each day (`screen`, `steps`,
  `cutoff`). A screen session that starts a day does so once it lasts long enough, so
  `ScreenLog` times a check for that moment and hands the rollover to the service as a
  `FORCE_UPDATE`.
  `Util.label`, `Util.calendar` and `Util.nextLabelChangeMs` ask `DayClock` first and fall back
  to upstream's fixed day start when it returns null (setting off, hourly breakdown off, or no
  day open yet). `App`, `Util.refreshDayStartCache`, `MotionService.onCreate` and
  `BackupImport.finishImport` start it, refresh it, migrate history once and re-split imports.
  Before any history re-split it writes a JSON backup to `files/fork_backups/` (newest 3 kept)
  and to the auto-backup folder.
- **The sensor's last reading outlives everything but a pause and a reboot** (`fork/count/`).
  Upstream set `mLastSteps = -1` on every app visit, edit and new day, and lost the steps since the
  last reading each time. In `MotionService` every write of `AppPreferences.steps` is followed by
  `saveReading()`, so reading and count always match; a saved pair that doesn't is ignored.
- **A past day is measured against the goal it had.** Ask `GoalHistory.read(context).on(date)`
  (table `goals` in `fork_day.db`); `AppPreferences.dailyGoalTarget` is only the goal of now. A
  screen that changes the goal calls `GoalHistory.sync` right away.
- **The evening nudge replaces upstream's percent reminders** and reuses their switch and channel.
  `MidnightResetReceiver` sets its alarm again wherever it sets its own.
- **In a sync conflict on a `fork:` line,** take upstream's version of the line and put the hook
  back on top of it.

## Sync checklist

Upstream changes to screens the fork replaced merge cleanly but don't show up in the app. After a
sync, read upstream's diff for these and port what matters to the fork side:

| Upstream | Fork |
|---|---|
| `ui/HomeScreen.kt`, `ui/HomeData.kt`, `ui/MainActivity.kt` | `fork/home/` |
| `ui/ReportsScreen.kt`, `util/Report*.kt` | `fork/trends/` |
| `ui/AchievementsScreen.kt`, `ui/AchievementsData.kt` | `fork/records/` |
| `ui/SettingsScreen.kt`, `DailyGoalsScreen.kt`, `BackupScreen.kt`, `AboutScreen.kt` | `fork/settings/` |
| `ui/onboarding/`, `ui/TileDialogActivity.kt`, `ui/components/*Dialog.kt` | `fork/onboarding/`, `fork/settings/` |
| `ui/Widget*Provider.kt`, `ui/widgetconfig/`, `res/layout/widget_*` | `fork/widget/` |
| `ui/theme/` | `fork/theme/` |
| New settings keys in `util/AppPreferences.kt` | the fork settings screen |
| `service/MotionService.kt` (`recordSlot`, `slotFor`, `flushSlots`, `seedSlots`, the rollover in `handleStepUpdate`, `onCreate`/`onDestroy` for `ScreenLog`), `util/Util.kt` (`label`, `calendar`, `nextLabelChangeMs`), `util/BackupImport.kt`, the `History`/`Slots` schema in `util/Database.kt` | `fork/day/` |
| `service/MotionService.kt` (any new `mLastSteps = -1` or write of `AppPreferences.steps`, the live notification) | `fork/count/`, `fork/live/` |
