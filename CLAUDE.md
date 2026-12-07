# CLAUDE.md – LiftLog

Guide for AI agents and developers working in this repository.

LiftLog is a simple offline Android workout tracker (Kotlin, Jetpack Compose, Room, Hilt). Package `app.liftlog`.

## Read first

| File | What it holds |
|---|---|
| [SPEC.md](SPEC.md) | **Source of truth.** Features with Given/When/Then acceptance criteria, constraints, milestones, out of scope. |
| [DESIGN.md](DESIGN.md) | Data model, domain rules, repository contract, navigation, screens, testing. |
| [project.md](project.md) | Short pitch (course assignment). |

## Commands

Run from the repository root. On Windows use `gradlew.bat` in cmd/PowerShell, or `./gradlew` in Git Bash.

| Task | Command |
|---|---|
| Build debug APK | `./gradlew assembleDebug` |
| Unit tests (JVM) | `./gradlew testDebugUnitTest` |
| One test class | `./gradlew testDebugUnitTest --tests "app.liftlog.domain.PrCalculatorTest"` |
| Lint | `./gradlew lintDebug` |
| **Full check (same as CI)** | `./gradlew assembleDebug testDebugUnitTest lintDebug` |
| Install on emulator / phone | `./gradlew installDebug` |
| Launch the app | `adb shell am start -n app.liftlog/.MainActivity` |
| Kill the app (SPEC 3.4 test) | `adb shell am kill app.liftlog` |
| Clean build | `./gradlew clean` |

Toolchain: JDK 17, minSdk 26, targetSdk 36, compileSdk 36. Versions of plugins and libraries live in `gradle/libs.versions.toml`.

## How to work

1. **One milestone per run.** Pick the next unfinished milestone from SPEC.md §5 (GitHub milestones M1–M9) and implement only its stories. Don't start the next milestone.
2. **Scope comes from SPEC.md.** Implement exactly the acceptance criteria. Anything in SPEC §6 (out of scope) or not mentioned in §3 is not built. If behaviour must change, update SPEC.md (and DESIGN.md) first, then the code.
3. **Follow DESIGN.md:** package layout, table and column names, repository operations, route names. If the design has to change, update DESIGN.md in the same commit.
4. **Tests with the code:** pure logic in `domain` gets JVM unit tests; DAO and repository behaviour gets in-memory Room tests that run on the JVM with Robolectric (`app/src/test/java/app/liftlog/data`), so they are part of `testDebugUnitTest` and CI.
5. **Definition of done for a milestone:**
   - the full check command passes locally,
   - every acceptance criterion of the milestone's stories is checked on the emulator or a phone,
   - committed and pushed, CI green,
   - the story issues are closed (`Closes #N` in the commit message).

## Conventions

- Everything in English: UI text, code, comments, commits, docs.
- Single Gradle module `app`. MVVM: Compose screen → ViewModel (`StateFlow<UiState>`) → repository → Room. ViewModels never use DAOs; `domain` has no Android imports.
- Room is the single source of truth; no in-memory copies of workout state.
- Inject `java.time.Clock` instead of calling `Instant.now()` directly.
- Weight is kg (`Double`), times are `Instant` stored as epoch millis.
- Don't add libraries beyond the stack in SPEC.md §4 without a reason in the commit message.
- Small commits with clear messages; reference the story issue.
