# LiftLog – Requirements Specification

LiftLog is a simple, free, fully offline Android app for logging gym workouts: exercises, sets, weight and reps. Think of a lightweight Hevy with fewer features. There is one user per device, no accounts and no backend.

This document says **what** the app must do and how each requirement is tested. [DESIGN.md](DESIGN.md) says **how** it is built, and [CLAUDE.md](CLAUDE.md) holds the build commands and working rules for agents and developers. The short pitch is [project.md](project.md). Where they differ, this document wins. Backlog: GitHub issues at https://github.com/ErikPoczos/liftlog. Story issue titles carry the feature IDs below (e.g. "[Story 3.5]"), and each story is assigned to its milestone from §5.

---

## 1. Problem

Logging workouts should be free and simple. Popular trackers such as Hevy lock features behind a subscription and add far more than most people need to write down "what did I lift today". LiftLog covers only the core: log exercises, sets, weight and reps, see what you did last time, and notice when you lift heavier than ever before.

**Goal and success metric.** By **2026-12-18** (end of the semester), every acceptance criterion in §3 passes on a real Android phone, and the author logs **at least 2 real workouts** in LiftLog between 2026-12-13 and 2026-12-18.

## 2. Users and roles

There is exactly **one role: Lifter**: anyone who lifts weights and wants to record their workouts. The first user is the author.

- One user per device. No accounts, no login, no admin.
- No special training knowledge is assumed. The app only asks for weight and reps.

## 3. Features

> **Numbering:** `Epic.Story`, the same IDs as the GitHub story issues. Epic 1 (project foundation) is developer work, so it is listed under [§4 Constraints](#4-constraints), not here.

Each feature is one sentence from the Lifter's point of view, followed by acceptance criteria. Together, the criteria are the test plan.

### Exercises (Epic 2)

**2.1** As a lifter, I want to see my exercise list, so that I know which exercises I can log.

Acceptance criteria
- [ ] Given a fresh install, when I open the Exercises tab, then I see exactly one exercise: **Bench Press**.
- [ ] Given several exercises exist, then they are listed alphabetically, ignoring case.
- [ ] Given I reopen the app, then Bench Press is not added a second time.

**2.2** As a lifter, I want to create my own exercises, so that I can log anything I train.

Acceptance criteria
- [ ] Given the Exercises tab, when I tap **+**, type a name and save, then the exercise appears in the list.
- [ ] Given the name is empty or only spaces, when I save, then saving is blocked and the field shows "Name is required".
- [ ] Given an exercise with the same name already exists, ignoring case and surrounding spaces (e.g. " bench press "), when I save, then saving is blocked and the field shows "Exercise already exists".
- [ ] Given 100 exercises exist, when I create another one, then it is saved. There is no limit.

**2.3** As a lifter, I want to rename an exercise, so that I can fix typos.

Acceptance criteria
- [ ] Given an exercise, when I tap it, change the name and save, then the new name is shown in the list, in workouts and in history.
- [ ] The same validation as in 2.2 applies. Saving the unchanged name is allowed.
- [ ] Bench Press can be renamed like any other exercise.

**2.4** As a lifter, I want to delete an exercise I don't use, so that my list stays tidy.

Acceptance criteria
- [ ] Given an exercise that is not in any workout, when I tap Delete and confirm, then it is removed from the list.
- [ ] Given an exercise that is in at least one workout (finished or active), when I tap Delete, then nothing is deleted and I see "Used in N workouts – can't be deleted".
- [ ] Given I cancel the confirmation, then nothing changes.

### Workout logging (Epic 3)

**3.1** As a lifter, I want to start and discard a workout, so that I can begin logging or throw away a session I didn't mean to start.

Acceptance criteria
- [ ] Given no active workout, when I open the Workout tab, then I see a **Start workout** button.
- [ ] Given I tap Start workout, then a new workout is created with the current time, and the Workout tab shows it: name "Workout in progress", elapsed time counting up (mm:ss, then h:mm:ss after an hour), an **Add exercise** button, **Finish** and **Discard**.
- [ ] Given an active workout, then Start workout is not shown, so at most one workout is active at a time.
- [ ] Given an active workout, when I switch to another tab and back, then the same workout is still shown.
- [ ] Given an active workout, when I tap Discard and confirm, then the workout and everything in it is deleted and the tab shows Start workout again. Cancel changes nothing.

**3.2** As a lifter, I want to add and remove exercises in my workout, so that it matches what I actually do.

Acceptance criteria
- [ ] Given an active workout, when I tap Add exercise, then I see my exercise list and can pick one exercise.
- [ ] Given I pick an exercise, then it is added at the end of the workout with one empty set.
- [ ] Given the same exercise is already in the workout, when I add it again, then it is added as a separate entry.
- [ ] Given an exercise in the workout, when I tap Remove and confirm, then it and all its sets are removed. Cancel changes nothing.
- [ ] The picker has a **New exercise** button that opens the form from 2.2. After saving, the new exercise is added to the workout. Given the exercise list is empty, the picker shows "No exercises yet" above that button.

**3.3** As a lifter, I want to log sets with weight and reps, so that my training is recorded.

Acceptance criteria
- [ ] Given an exercise in the workout, when I tap **Add set**, then a new empty set row appears below the last one, numbered 1, 2, 3…
- [ ] Weight is in kg: 0 to 999.99, at most 2 decimal places (e.g. 22.5, 1.25). 0 is allowed (bodyweight).
- [ ] Reps are whole numbers from 1 to 999.
- [ ] Given I enter an invalid value (negative, too large, more decimals, reps 0, text), then the field shows an error and the value is not saved.
- [ ] Given weight and reps are filled in, when I tick the set's checkbox, then the set is marked done and the row is highlighted.
- [ ] Given weight or reps is empty, then the checkbox can't be ticked.
- [ ] Given a done set, when I clear its weight or reps, then it is unticked automatically.
- [ ] Given a set, when I delete it (swipe or delete icon), then it is removed and the remaining sets are renumbered.

**3.4** As a lifter, I want my workout saved continuously, so that I never lose it if the app closes.

Acceptance criteria
- [ ] There is no Save button. Every change is stored immediately.
- [ ] Given I typed a value and waited 1 second, when the app is killed (`adb shell am kill app.liftlog`) or the phone restarts, then on reopening the Workout tab shows the active workout with the same exercises, sets, values and checkboxes.

**3.5** As a lifter, I want to finish my workout and have it named automatically, so that history stays tidy without effort.

Acceptance criteria
- [ ] Given an active workout where every set is done, when I tap Finish, then the end time is saved, the workout moves to History, and the Workout tab shows Start workout again.
- [ ] Given unticked sets exist, when I tap Finish, then I'm asked "Remove N unticked sets and finish?". **Remove & finish** deletes those sets, removes exercises left with no sets, and finishes. **Cancel** keeps the workout active and unchanged.
- [ ] Given a workout with no done sets at all, when I tap Finish, then I'm told "Log at least one set or discard the workout", and nothing changes.
- [ ] Given a finished workout without a custom name, then its name comes from its **end time** (local time): 05:00–11:59 *Morning workout*, 12:00–16:59 *Afternoon workout*, 17:00–21:59 *Evening workout*, 22:00–04:59 *Night workout*. Boundaries: 04:59 → Night, 05:00 → Morning, 11:59 → Morning, 12:00 → Afternoon, 16:59 → Afternoon, 17:00 → Evening, 21:59 → Evening, 22:00 → Night, 00:00 → Night.
- [ ] Given a workout (active or finished), when I tap its name and enter a new one, then that name is shown instead of the automatic name.
- [ ] Given a workout with a custom name, when I rename it to an empty name, then the automatic name (or "Workout in progress") is shown again.

**3.6** As a lifter, I want to see what I did last time on an exercise, so that I know what to aim for.

Acceptance criteria
- [ ] Given I finished a workout with this exercise before, when the exercise is in my active workout, then every set row shows a **Previous** value such as `80 kg × 8`. It comes from the set with the same number in the **most recent finished workout** that contained this exercise.
- [ ] Given that workout had fewer sets, then the extra rows show "–".
- [ ] Given I never finished a workout with this exercise, then all rows show "–".
- [ ] Given I tap a Previous value, then its weight and reps are copied into that set.

### History (Epic 4)

**4.1** As a lifter, I want to see a list of my past workouts, so that I can look back on my training.

Acceptance criteria
- [ ] The History tab lists finished workouts, newest first. Each row shows the name, date (e.g. "Mon 14 Dec 2026"), duration (e.g. "1 h 05 min") and number of exercises.
- [ ] The active workout is not listed.
- [ ] Given no finished workouts, then I see "No workouts yet".

**4.2** As a lifter, I want to open a past workout, so that I can see exactly what I did.

Acceptance criteria
- [ ] Given I tap a workout in History, then a detail screen shows its name, date, start–end time, duration, and every exercise with its sets (`weight kg × reps`) in the order I logged them.
- [ ] Sets that were a PR when they were logged show a 🏆 badge (rule in 5.1).
- [ ] I can rename the workout from the detail screen (same rule as 3.5).

**4.3** As a lifter, I want to delete a past workout, so that mistakes and test entries disappear.

Acceptance criteria
- [ ] Given the workout detail, when I tap Delete and confirm, then the workout is deleted and I'm back on the History tab without it.
- [ ] Given I cancel, then nothing changes.
- [ ] After deleting, PR badges and Previous values are recalculated from the remaining workouts.

### Personal records (Epic 5)

**5.1** As a lifter, I want a PR badge when I lift heavier than ever before on an exercise, so that I notice progress.

Acceptance criteria
- [ ] A set is a **PR** if it is done and its weight is **strictly greater** than the weight of every earlier done set of the same exercise. "Earlier" means: in an earlier finished workout (by start time), or earlier in the same workout (by exercise order, then set number).
- [ ] The very first done set of an exercise ever is **not** a PR (there is nothing to beat).
- [ ] An equal weight is not a PR.
- [ ] Given I tick a set that is a PR, then a 🏆 badge appears on it immediately. Given I untick it or lower the weight so it's no longer a PR, then the badge disappears.
- [ ] Example: earlier best on Bench Press is 80 kg. Today 80 kg × 10 → no badge. 82.5 kg × 3 → 🏆. A following 82.5 kg × 2 → no badge (equal).
- [ ] PRs are calculated from the stored sets and never stored separately, so deleting a workout (4.3) updates them.

**5.2** As a lifter, I want to see my best weight for each exercise, so that I know my current record.

Acceptance criteria
- [ ] Given the Exercises tab, then each exercise with at least one done set in a finished workout shows "Best: X kg", the heaviest weight of those sets.
- [ ] Given an exercise has no such set, then no best is shown.

### Home and demo data (Epic 6)

**6.1** As a lifter, I want a short summary of my recent training when I open the app, so that I know where I left off.

Acceptance criteria
- [ ] Given no active workout and at least one finished workout, when I open the Workout tab, then I see "Welcome back", the line "Your last workout was *name*, *relative day*." and a **Start workout** button. Relative days are "today", "yesterday" or "N days ago" (by local date).
- [ ] Then a summary shows how many workouts I started in the last 7 days, today included ("3 workouts in the last 7 days"), and the last workout's name, relative day and duration.
- [ ] Then **Recent PRs** lists up to 3 PR sets (rule from 5.1, compared against my whole history) from workouts of the last 14 days (one per exercise and workout, the heaviest), newest first, e.g. "🏆 Incline Bench Press (Dumbbell) · 35 kg × 9 · Thu 3 Dec". Without such PRs the section is hidden.
- [ ] Then **Recent workouts** lists my last 3 finished workouts, newest first, with name, date, duration and the exercise names in order. Tapping one opens its detail (4.2).
- [ ] Given no finished workouts, then I see "Welcome to LiftLog", "Log your first workout, or load demo data to look around.", **Start workout** and **Load demo data** (6.2).
- [ ] Given an active workout, then the tab shows the active workout as in 3.1, without the summary.
- [ ] The summary updates by itself after I finish, rename or delete a workout.

**6.2** As a lifter, or a teacher trying the app, I want to load sample workouts, so that I can see history, Previous values and PRs without logging weeks of training first.

Acceptance criteria
- [ ] Given no finished workouts, then the Workout tab (6.1) and the History tab (next to "No workouts yet") show a **Load demo data** button.
- [ ] When I tap it, then 23 finished workouts of an upper/lower split from about the last 6 weeks are added, all sets done. Dates are shifted so the newest demo workout is dated **yesterday**, at its original time of day.
- [ ] Exercises that don't exist yet are created; an existing exercise with the same name (ignoring case) is reused.
- [ ] Given finished workouts already exist, then the button isn't shown and nothing is loaded.
- [ ] While loading, the button is disabled. If loading fails, the Workout tab shows "Couldn't load demo data".
- [ ] Demo workouts behave like logged ones: they can be opened, renamed and deleted, and they count for Previous values (3.6), PRs (5.1) and best weights (5.2).
- [ ] A fresh install still starts with only Bench Press (2.1); demo data is added only when I ask for it.

The demo data is a bundled CSV in Hevy's export layout (`app/src/main/assets/demo/hevy_workouts.csv`). It is modelled on the author's real training (exercise names, set counts and typical weights taken from their Hevy export); the sessions themselves are invented, and the real export is not part of the repository.

---

## 4. Constraints

### Platform and technology

| Area | Constraint |
|---|---|
| Platform | Android phones only, **portrait only**. No tablets, no landscape, no iOS. |
| SDK levels | **minSdk 26** (Android 8.0), **targetSdk 36** and **compileSdk 36** (Android 16). |
| Toolchain | **JDK 17**, Gradle Kotlin DSL, version catalog `gradle/libs.versions.toml`, Gradle wrapper committed. |
| Package / applicationId | `app.liftlog` |
| Language and UI | Kotlin, Jetpack Compose, Material 3. Theme follows the system light/dark setting. |
| Architecture | Single module, MVVM, Coroutines/Flow, repositories (see [DESIGN.md](DESIGN.md)). |
| Persistence | Room (SQLite). No DataStore, no network. |
| Testing | JUnit 4, kotlinx-coroutines-test, Robolectric (Room tests on the JVM). |
| DI and navigation | Hilt; Navigation Compose with a bottom bar of **3 tabs: Workout, History, Exercises**. |
| CI | GitHub Actions runs `./gradlew assembleDebug testDebugUnitTest lintDebug` on every push and pull request to `main`. |

### Product constraints

- Fully offline; the app requests **no permissions**.
- UI language English; weight in **kg only**.
- One user per device, at most one active workout.
- No export or backup: uninstalling the app deletes the data. This risk is accepted.

### Engineering constraints (Epic 1, developer stories)

- **1.1 Project skeleton.** `./gradlew assembleDebug` succeeds from a fresh clone. The app opens on the Workout tab and the bottom bar switches between the 3 tabs. The repo contains an Android `.gitignore`, a README (what it is, how to build) and [CLAUDE.md](CLAUDE.md) with the command table.
- **1.2 CI.** The workflow above runs on push and pull request; a failing build, test or lint error turns it red.
- **1.3 Database.** Room schema version 1 with schema export committed to `app/schemas/`. On first creation the database contains one exercise, Bench Press. DAO tests run on an in-memory database.
- **Tests.** Unit tests cover workout naming boundaries, the PR rule (first set, ties, order within a workout) and input validation. Restoring after the app is killed (3.4) is tested by hand.

## 5. Milestones

Each milestone is **one small step that one agent run (or one evening of work) can finish and verify**. A milestone is done when: `./gradlew assembleDebug testDebugUnitTest lintDebug` passes, CI is green, every acceptance criterion of its stories is checked on the emulator or a phone, and the work is committed and pushed. Milestones are done in order; each builds on the previous one.

| # | Due | Scope | Done when (demo) |
|---|---|---|---|
| M1 – Skeleton | 2026-12-08 | 1.1, 1.2 | App launches with 3 empty tabs; CI green |
| M2 – Database | 2026-12-09 | 1.3 | Fresh install has Bench Press in the DB; DAO tests pass |
| M3 – Exercises | 2026-12-10 | 2.1–2.4 | Create, rename, delete exercises in the app |
| M4 – Start a workout | 2026-12-11 | 3.1, 3.2 | Start, add/remove exercises, discard |
| M5 – Sets | 2026-12-12 | 3.3, 3.4 | Log sets, tick them, kill the app, everything restored |
| M6 – Finish | 2026-12-13 | 3.5 | Finish with unticked-set dialog, automatic name, rename. **Real workouts can be logged from here.** |
| M7 – History | 2026-12-14 | 4.1–4.3 | List, detail, delete past workouts |
| M8 – Previous values | 2026-12-15 | 3.6 | Previous column filled from the last workout, tap to copy |
| M9 – PRs | 2026-12-16 | 5.1, 5.2 | 🏆 badges in workout and history, best weight on exercise list |
| M10 – Home and demo data | 2026-12-17 | 6.1, 6.2 | Fresh install → Load demo data → Workout tab shows Welcome back, recent PRs and recent workouts |
| Final check | 2026-12-18 | all | Every criterion in §3 ticked on a real phone; 2 real workouts logged |

## 6. Out of scope

| Not in the MVP | Reason |
|---|---|
| Statistics and charts (volume, graphs, streaks, per-muscle analysis) | A large feature; the MVP is about logging. The home summary (6.1) only shows a count and the most recent items. |
| Gyms, GPS, per-gym records | Extra entity, location permission and matching logic for little value in v1. |
| RPE, RIR, set types (warm-up/backoff/drop), unilateral sets | Weight × reps is enough. More fields complicate the UI and the PR rule. |
| More PR types (estimated 1RM, rep records) | One clear rule (heaviest weight) is enough for v1. |
| Routines, templates, repeat workout | Not needed to log a workout. |
| Reordering exercises within a workout | Remove and add again is good enough. |
| Editing finished workouts (other than renaming) | Delete and log again is good enough for v1. |
| Rest timer | Needs a foreground service and notifications. |
| Preinstalled exercise library, images, instructions | The user names their own exercises; only Bench Press ships as an example. Demo data (6.2) is optional and only added on request. |
| Exercise categories (muscle group, equipment) | Not needed for logging; the name is enough. |
| Accounts, backend, sync, export/backup, importing your own Hevy file | Offline keeps it simple and free. Data-loss risk accepted. Only the bundled demo CSV is read (6.2). |
| Theme switch, kg/lb switch | System theme and kg are enough. |
| iOS, tablets, landscape | One platform, one layout. |

## 7. Open questions

None. All scope questions are decided. Anything not described in §3 is out of scope until this document is changed.
