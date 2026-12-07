# LiftLog

A simple, offline Android workout tracker: create your exercises, log sets of weight × reps, see what you did last time and get a 🏆 when you lift heavier than ever. No accounts, no ads, no paywall.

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

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it on a connected phone or emulator with `./gradlew installDebug`.

Tech: Kotlin, Jetpack Compose (Material 3), Room, Hilt, Navigation Compose. minSdk 26, targetSdk/compileSdk 36.
