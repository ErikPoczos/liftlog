# LiftLog

A simple, offline Android workout tracker: create your exercises, log sets of weight × reps, see what you did last time and get a 🏆 when you lift heavier than ever. No accounts, no ads, no paywall.

The Workout tab doubles as a home screen ("Welcome back", workouts in the last 7 days, recent PRs, last 3 workouts). On an empty install, **Load demo data** (Workout or History tab) adds 23 sample workouts of an upper/lower split, modelled on the author's Hevy export, so you can try History, Previous values and PRs right away.

| Document | Content |
|---|---|
| [SPEC.md](SPEC.md) | What the app does – features with acceptance criteria, milestones |
| [DESIGN.md](DESIGN.md) | How it is built – data model, architecture, screens |
| [CLAUDE.md](CLAUDE.md) | Commands and working rules |
| [project.md](project.md) | Project pitch |

## Build

Requirements: JDK 17 and the Android SDK (platform 36 is downloaded automatically by Gradle).

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Tests: domain logic, Room and ViewModels run on the JVM (Robolectric), so `testDebugUnitTest` needs no emulator.

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it on a connected phone or emulator with `./gradlew installDebug`.

Tech: Kotlin, Jetpack Compose (Material 3), Room, Hilt, Navigation Compose. minSdk 26, targetSdk/compileSdk 36.
