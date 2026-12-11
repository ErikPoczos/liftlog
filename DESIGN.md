# LiftLog – Design Document

This document describes **how** LiftLog is built: architecture, packages, data model, domain rules, repository contract, navigation, screens, key flows, testing and traceability. **What** the app does is in [SPEC.md](SPEC.md). References like "SPEC 3.5" point to its feature IDs. Commands and working rules are in [CLAUDE.md](CLAUDE.md).

There is no implementation code here. Signatures appear only as tables and prose; diagrams are Mermaid.

---

## 1. Architecture

Single-activity, fully offline Android app (Kotlin, Jetpack Compose, Material 3) using **MVVM with unidirectional data flow**:

- **Compose UI** renders an immutable `UiState` and sends events to its ViewModel. No business logic.
- **ViewModels** expose one `StateFlow<UiState>` each, combine repository `Flow`s, call pure domain functions and call repository `suspend` writes.
- **Repositories** are the only way to reach data. They wrap Room DAOs and transactions. Room is the single source of truth: UI state is always derived from database `Flow`s (SPEC 3.4).
- **domain** is pure Kotlin without Android dependencies, fully unit-testable.
- A `java.time.Clock` is injected wherever "now" is needed, so time rules are testable.

```mermaid
flowchart TD
    UI["Compose UI<br/>screens + components"]
    VM["ViewModels<br/>StateFlow of UiState"]
    REPO["Repositories<br/>ExerciseRepository, WorkoutRepository, DemoDataRepository"]
    DOM["domain (pure Kotlin)<br/>WorkoutNamer, PrCalculator, PreviousValues, InputValidator, HevyCsv"]
    DAO["Room DAOs + AppDatabase"]
    DB[("SQLite liftlog.db")]

    UI -->|"events"| VM
    VM -->|"UiState"| UI
    VM --> REPO
    VM -.->|"calls"| DOM
    REPO --> DAO
    DAO --> DB
```

## 2. Packages

One Gradle module `app`, namespace and applicationId `app.liftlog`.

| Package | Contents |
|---|---|
| `app.liftlog` | `LiftLogApplication` (`@HiltAndroidApp`), `MainActivity` (`@AndroidEntryPoint`, portrait) |
| `app.liftlog.data.db` | `AppDatabase`, entities, DAOs, `Converters` (Instant ↔ Long), read models, seed callback |
| `app.liftlog.data.repository` | `ExerciseRepository`, `WorkoutRepository` |
| `app.liftlog.data.demo` | `DemoDataRepository`, `DemoCsvSource` (reads `assets/demo/hevy_workouts.csv`) |
| `app.liftlog.domain` | `WorkoutNamer`, `PrCalculator`, `PreviousValues`, `InputValidator`, `HevyCsv`, `Formatters` (date, short date, relative day, time, duration, weight, set) |
| `app.liftlog.ui` | `LiftLogApp` (scaffold, bottom bar, `NavHost`) |
| `app.liftlog.ui.navigation` | `@Serializable` routes |
| `app.liftlog.ui.theme` | `LiftLogTheme` (Material 3, follows system light/dark) |
| `app.liftlog.ui.components` | `SetRow`, `ConfirmDialog`, `RenameDialog`, `PrBadge`, `EmptyState` |
| `app.liftlog.ui.workout` | `WorkoutScreen`, `WorkoutViewModel`, `WorkoutUiState` |
| `app.liftlog.ui.home` | `HomeContent`, `HomeViewModel` (summary shown on the Workout tab when no workout is active) |
| `app.liftlog.ui.history` | `HistoryScreen`/`HistoryViewModel`, `WorkoutDetailScreen`/`WorkoutDetailViewModel` |
| `app.liftlog.ui.exercises` | `ExerciseListScreen`/`ExerciseListViewModel` (library + picker mode), `ExerciseFormScreen`/`ExerciseFormViewModel` |
| `app.liftlog.di` | `DatabaseModule`, `DemoModule` (binds `DemoCsvSource` to the asset), `TimeModule` |

Rules: `domain` never imports Android, Room or Compose. ViewModels never touch DAOs. Repositories are `@Singleton` with `@Inject` constructors.

## 3. Data model

```mermaid
erDiagram
    WORKOUT ||--o{ WORKOUT_EXERCISE : "contains"
    EXERCISE ||--o{ WORKOUT_EXERCISE : "is used in"
    WORKOUT_EXERCISE ||--o{ WORKOUT_SET : "has"

    EXERCISE {
        INTEGER id PK
        TEXT name UK "COLLATE NOCASE"
    }
    WORKOUT {
        INTEGER id PK
        TEXT customName "nullable"
        INTEGER startTime "epoch millis UTC"
        INTEGER endTime "nullable, null means active"
    }
    WORKOUT_EXERCISE {
        INTEGER id PK
        INTEGER workoutId FK "CASCADE"
        INTEGER exerciseId FK "RESTRICT"
        INTEGER position "0-based"
    }
    WORKOUT_SET {
        INTEGER id PK
        INTEGER workoutExerciseId FK "CASCADE"
        INTEGER position "0-based"
        REAL weightKg "nullable until entered"
        INTEGER reps "nullable until entered"
        INTEGER isDone "boolean, default 0"
    }
```

Database `liftlog.db`, **version 1**, `exportSchema = true` (JSON in `app/schemas/`, committed). No destructive migration fallback. Times are `Instant` stored as epoch millis UTC; local time is computed only for display.

### Entities

| Table | Column | Type | Null | Rules |
|---|---|---|---|---|
| `exercise` | `id` | Long | no | PK, autoGenerate |
| | `name` | String | no | Trimmed, not blank, unique `COLLATE NOCASE` (SPEC 2.2) |
| `workout` | `id` | Long | no | PK |
| | `customName` | String? | yes | Only a name the user typed. Blank rename stores NULL (SPEC 3.5) |
| | `startTime` | Instant | no | Set on start |
| | `endTime` | Instant? | yes | NULL = active. At most one active row, checked in a transaction on start (SPEC 3.1) |
| `workout_exercise` | `id` | Long | no | PK |
| | `workoutId` | Long | no | FK → `workout.id` ON DELETE CASCADE |
| | `exerciseId` | Long | no | FK → `exercise.id` ON DELETE RESTRICT (an exercise in use can't be deleted, SPEC 2.4) |
| | `position` | Int | no | 0-based, contiguous; duplicates of the same exercise allowed (SPEC 3.2) |
| `workout_set` | `id` | Long | no | PK |
| | `workoutExerciseId` | Long | no | FK → `workout_exercise.id` ON DELETE CASCADE |
| | `position` | Int | no | 0-based, contiguous; set number = position + 1 |
| | `weightKg` | Double? | yes | 0–999.99, ≤ 2 decimals (SPEC 3.3) |
| | `reps` | Int? | yes | 1–999 |
| | `isDone` | Boolean | no | May be true only if weight and reps are set; cleared when either is cleared |

**Indexes:** unique `exercise.name`; `workout.startTime`; `workout.endTime`; `workout_exercise.workoutId`; `workout_exercise.exerciseId`; `workout_set.workoutExerciseId`.

**Displayed workout name** (never stored): `customName ?: WorkoutNamer.autoName(endTime) ?: "Workout in progress"`.

**Seed:** `RoomDatabase.Callback.onCreate` inserts one exercise, `Bench Press`. `onCreate` runs only when the file is first created, so it never duplicates (SPEC 2.1).

### Read models

| Read model | Shape | Used by |
|---|---|---|
| `WorkoutDetail` | workout + list of (workout exercise + exercise name + sets), children sorted by position | Workout screen, detail |
| `WorkoutListItem` | id, customName, startTime, endTime, exerciseCount | History |
| `ExerciseWithBest` | id, name, bestWeightKg? (max weight of done sets in finished workouts) | Exercise list (SPEC 5.2) |
| `PrSetRow` | setId, exerciseId, workoutId, workoutStart, isActiveWorkout, exercisePosition, setPosition, weightKg | PR calculation |

## 4. Domain logic

### `WorkoutNamer` (SPEC 3.5)
Input `endTime: Instant?`, `zone: ZoneId` → `String?` (null if no end time). Local hour of the end time: 05–11 *Morning workout*, 12–16 *Afternoon workout*, 17–21 *Evening workout*, 22–04 *Night workout*.

### `PrCalculator` (SPEC 5.1, 4.2)
- **Input:** done sets of one exercise, with weight, in **chronological order**: finished workouts by `startTime` (then id), the active workout last; inside a workout by exercise position, then set position.
- **Rule:** one pass with a running maximum. The first set only initialises the maximum and is not a PR. Every later set is a PR if `weightKg > runningMax` (strict, so ties aren't PRs); then the maximum is updated.
- **Output:** the set of PR set IDs. Because each set is compared only with earlier ones, the same result gives "PR at the time it was logged" in history (SPEC 4.2). Nothing is stored, so deletes are reflected automatically (SPEC 4.3).

### `PreviousValues` (SPEC 3.6)
Input: done sets of finished workouts for the exercises in the active workout, newest workout first. Output per exercise: the sets of the most recent workout that contained it (its first entry if it was there twice), in set order. Set row N shows item N as `80 kg × 8`, or "–" if there is none; tapping copies weight and reps into the row.

### `InputValidator` (SPEC 2.2, 3.3)
- Exercise name: trim; error `Required` if blank, `Duplicate` if another exercise has the same name ignoring case.
- Weight text: decimal (`.` or `,`), 0 ≤ value ≤ 999.99, ≤ 2 decimals, else error.
- Reps text: integer 1–999, else error.

### `HevyCsv` (SPEC 6.2)
Parses text in Hevy's CSV export layout (columns found by header name: `title`, `start_time`, `end_time`, `exercise_title`, `set_index`, `set_type`, `weight_kg`, `reps`; dates `d MMM yyyy, HH:mm`, English, local time) into workouts oldest first. Rows sharing title and start time form one workout; consecutive rows of one exercise form one entry, sets ordered by `set_index`. Warm-up rows and rows without numeric reps are skipped, an empty weight is 0 kg, entries and workouts left empty are dropped. Handles quoting, `""` escapes, line breaks in quoted fields, a BOM and CRLF.

### Home summary rules (SPEC 6.1)
- *Last workout*: newest finished workout by `startTime` (then id); relative day from its start (`Formatters.relativeDay`: today / yesterday / N days ago by local date).
- *Week count*: finished workouts whose local start date is ≥ today − 6 days.
- *Recent PRs*: `PrCalculator` over all done sets with weight of all exercises; keep PR sets of finished workouts started on or after local midnight of today − 13 days; one per exercise and workout (the heaviest); newest workout first, then exercise position; at most 3.
- *Recent workouts*: the 3 newest finished workouts with exercise names in position order.

### Constants
`MAX_WEIGHT_KG = 999.99`, `WEIGHT_DECIMALS = 2`, `MAX_REPS = 999` (in `domain`); `SET_WRITE_DEBOUNCE_MS = 300` (in `ui.workout`); `HOME_WEEK_DAYS = 7`, `HOME_PR_DAYS = 14`, `HOME_MAX_PRS = 3`, `HOME_MAX_RECENT_WORKOUTS = 3` (in `ui.home`).

## 5. Repository contract

**Flow** = observed query that re-emits on change. **suspend** = one-shot. Multi-row writes run in one transaction.

### `ExerciseRepository`

| Operation | Inputs → Output | Kind | SPEC |
|---|---|---|---|
| `observeExercisesWithBest` | → `List<ExerciseWithBest>` sorted by name NOCASE | Flow | 2.1, 5.2 |
| `getExercise` | id → `Exercise?` | suspend | 2.3 |
| `createExercise` | name → `Saved(id)` / `Required` / `Duplicate` | suspend | 2.2 |
| `renameExercise` | id, name → same result type | suspend | 2.3 |
| `deleteExercise` | id → `Deleted` / `InUse(workoutCount)` | suspend | 2.4 |

### `WorkoutRepository`

| Operation | Inputs → Output | Kind | SPEC |
|---|---|---|---|
| `observeActiveWorkout` | → `WorkoutDetail?` | Flow | 3.1, 3.4 |
| `observeWorkout` | id → `WorkoutDetail?` | Flow | 4.2 |
| `observeFinishedWorkouts` | → `List<WorkoutListItem>` newest first | Flow | 4.1 |
| `observePreviousSets` | exerciseIds → map exerciseId → list of (weightKg, reps) by set position, from the most recent finished workout containing the exercise (its first entry if it was there twice); built by `PreviousValues` from done sets of finished workouts | Flow | 3.6 |
| `observePrSetIds` | exerciseIds → IDs of PR sets, computed by `PrCalculator` from all done sets with weight of those exercises (`PrSetRow`) | Flow | 4.2, 5.1 |
| `startWorkout` | now → `Started(id)` / `AlreadyActive` | suspend | 3.1 |
| `discardWorkout` / `deleteWorkout` | id | suspend | 3.1, 4.3 |
| `renameWorkout` | id, name (blank → NULL) | suspend | 3.5, 4.2 |
| `addExercise` | workoutId, exerciseId (appended, with one empty set) | suspend | 3.2 |
| `addExerciseToActiveWorkout` | exerciseId (same as `addExercise` for the active workout; no-op if none) | suspend | 3.2 |
| `removeWorkoutExercise` | workoutExerciseId (closes position gap) | suspend | 3.2 |
| `addSet` / `deleteSet` | workoutExerciseId / setId (renumbers) | suspend | 3.3 |
| `updateSet` | setId, weightKg?, reps? (clearing either unticks the set) | suspend | 3.3 |
| `setDone` | setId, done → `Ok` / `MissingValues` | suspend | 3.3 |
| `finishWorkout` | id, now → `Finished` / `NoDoneSets`; deletes unticked sets and exercises left empty, sets `endTime` | suspend | 3.5 |
| `observeRecentWorkouts` | limit → `List<RecentWorkout(id, customName, startTime, endTime, exerciseNames)>` newest first | Flow | 6.1 |
| `observeRecentPrs` | since → `List<RecentPr(setId, workoutId, exerciseName, weightKg, reps, workoutStart)>` (rules in §4) | Flow | 6.1 |

### `DemoDataRepository`

| Operation | Inputs → Output | Kind | SPEC |
|---|---|---|---|
| `loadDemoData` | → `Loaded(workouts)` / `HistoryNotEmpty`. One transaction: refuses if any finished workout exists; parses `DemoCsvSource` with `HevyCsv`; shifts all times by the same whole number of days (in local time, so the time of day is kept) so the newest workout is dated yesterday; reuses exercises by name (NOCASE) or creates them; inserts workouts with the CSV title as custom name, positions from 0, all sets done | suspend | 6.2 |

## 6. Navigation

Navigation Compose with type-safe `@Serializable` routes, start destination `WorkoutTab`. The bottom bar shows on the 3 tab routes and hides on detail routes.

| Route | Args | Screen | SPEC |
|---|---|---|---|
| `WorkoutTab` | – | Home summary with Start workout (and Load demo data when empty), or the active workout; recent workouts open `WorkoutDetail` | 3.1–3.6, 5.1, 6.1, 6.2 |
| `HistoryTab` | – | Finished workouts list | 4.1 |
| `ExercisesTab` | – | Exercise list with best weight | 2.1, 2.4, 5.2 |
| `WorkoutDetail` | `workoutId` | Past workout, rename, delete | 4.2, 4.3 |
| `ExerciseForm` | `exerciseId?`, `addToWorkout` | Create / rename exercise | 2.2, 2.3 |
| `ExercisePicker` | – | Exercise list in pick mode, "New exercise" | 3.2 |

The picker adds the chosen exercise straight to the active workout (`WorkoutRepository.addExerciseToActiveWorkout`) and closes; the Workout tab picks the change up from Room. "New exercise" opens `ExerciseForm(addToWorkout = true)`, which saves the exercise, adds it the same way and pops back to `WorkoutTab`.

```mermaid
flowchart LR
    WT["WorkoutTab"] -->|"Add exercise"| EP["ExercisePicker"]
    EP -->|"New exercise"| EF["ExerciseForm"]
    HT["HistoryTab"] -->|"tap row"| WD["WorkoutDetail"]
    ET["ExercisesTab"] -->|"+ or tap"| EF
```

## 7. Screens and UI state

| Screen | ViewModel | Key UiState |
|---|---|---|
| Workout | `WorkoutViewModel` | `active: Boolean`, `displayName`, `elapsed` (ticks each second), `exercises: List<Block(workoutExerciseId, name, sets: List<SetRowState>)>`, `SetRowState(setId, number, weightText, repsText, weightError, repsError, isDone, canTick, previous: String?, isPr)`, `dialog` (Discard, Finish(unticked n), RemoveExercise, Rename, NoDoneSets) |
| Home (Workout tab, idle) | `HomeViewModel` | `hasHistory`, `heading` ("Welcome back" / "Welcome to LiftLog"), `subtitle`, `weekSummary`, `lastWorkout`, `recentPrs: List<HomePrItem>`, `recentWorkouts: List<HomeWorkoutItem>`, `loadingDemo`, `demoError` |
| History | `HistoryViewModel` | `items: List<HistoryItem(id, displayName, date, duration, exerciseCount)>`, `loaded`, `loadingDemo` (Load demo data on the empty state) |
| Workout detail | `WorkoutDetailViewModel` | `displayName`, `date`, `timeRange`, `duration`, `exercises` with sets and `isPr`, `dialog` (Delete, Rename) |
| Exercise list / picker | `ExerciseListViewModel` | `items: List<(id, name, bestText?)>`, `pickerMode`, `dialog` (Delete, InUse(n)) |
| Exercise form | `ExerciseFormViewModel` | `name`, `error: Required / Duplicate / null`, `isEdit` |

Text in set fields is kept as a draft in `WorkoutViewModel` while typing; valid values are written after a 300 ms debounce, and a pending write is flushed right before the set is ticked and before Finish (SPEC 3.4). Discard drops pending writes. Invalid text is shown with an error and never written. A set is deleted by swiping its row to the left (SPEC 3.3 allows swipe or icon); the row also offers a "Delete set N" accessibility action.

## 8. Key flows

### Finish a workout (SPEC 3.5)

```mermaid
sequenceDiagram
    actor U as Lifter
    participant VM as WorkoutViewModel
    participant WR as WorkoutRepository

    U->>VM: tap Finish
    VM->>VM: flush pending set writes
    alt no done sets
        VM-->>U: Log at least one set or discard the workout
    else unticked sets exist
        VM-->>U: Remove N unticked sets and finish?
        U->>VM: Remove and finish
        VM->>WR: finishWorkout(id, now)
    else all sets done
        VM->>WR: finishWorkout(id, now)
    end
    WR-->>VM: Finished
    Note over VM: active workout flow emits null, tab shows Start workout
```

### PR badge while logging (SPEC 5.1)

```mermaid
sequenceDiagram
    actor U as Lifter
    participant VM as WorkoutViewModel
    participant WR as WorkoutRepository
    participant PC as PrCalculator

    U->>VM: tick set (82.5 kg x 3)
    VM->>WR: setDone(setId, true)
    WR->>PC: prSetIds(done sets of the workout's exercises)
    PC-->>WR: set ids that are PRs
    WR-->>VM: observePrSetIds emits the new ids
    VM-->>U: set row shows trophy badge
```

## 9. Testing

| Level | What | Runs |
|---|---|---|
| Unit (JVM) | `WorkoutNamer` boundaries (04:59, 05:00, 11:59, 12:00, 16:59, 17:00, 21:59, 22:00, 00:00); `PrCalculator` (first set not a PR, tie not a PR, strict increase, order within a workout, active workout last, deleting an earlier set changes later results); `InputValidator` (weight/reps limits, decimals, comma, blank and duplicate names) | `./gradlew testDebugUnitTest`, CI |
| ViewModel (JVM, Robolectric, real repositories on in-memory Room, fixed `Clock`) | Exercise form errors and delete dialogs, finish dialogs (no done sets, unticked sets), discard, set tick rules | `./gradlew testDebugUnitTest`, CI |
| DAO / repository (in-memory Room on Robolectric, JVM) | Seed once, unique names, RESTRICT on used exercise, CASCADE on workout delete, one active workout, `finishWorkout` cleanup, previous-sets query | `./gradlew testDebugUnitTest`, CI (Robolectric pinned to SDK 35 in `app/src/test/resources/robolectric.properties`, because its SDK 36 sandbox needs Java 21) |
| Demo data and home (JVM, Robolectric) | `HevyCsvTest` (parsing rules), `DemoDataRepositoryTest` (real asset, date shift to yesterday, exercise reuse, refuse when history exists), `HomeViewModelTest` (texts, 7/14-day boundaries, PRs against full history, live updates) | `./gradlew testDebugUnitTest`, CI |
| Manual | Every SPEC acceptance criterion; process death (SPEC 3.4) | Per milestone and at the final check |

## 10. Traceability

| SPEC | Data | Domain | Repository | Screen |
|---|---|---|---|---|
| 2.1 | `exercise`, seed | – | `observeExercisesWithBest` | Exercise list |
| 2.2 | `exercise.name` unique | `InputValidator` | `createExercise` | Exercise form |
| 2.3 | `exercise.name` | `InputValidator` | `renameExercise` | Exercise form |
| 2.4 | FK RESTRICT | – | `deleteExercise` | Exercise list |
| 3.1 | `workout.endTime` null | – | `startWorkout`, `discardWorkout`, `observeActiveWorkout` | Workout |
| 3.2 | `workout_exercise` | – | `addExercise`, `removeWorkoutExercise` | Workout, picker |
| 3.3 | `workout_set` | `InputValidator` | `addSet`, `updateSet`, `setDone`, `deleteSet` | Workout (`SetRow`) |
| 3.4 | Room as source of truth | – | all writes, `observeActiveWorkout` | Workout (debounce + flush) |
| 3.5 | `customName`, `endTime` | `WorkoutNamer` | `finishWorkout`, `renameWorkout` | Workout |
| 3.6 | finished workouts | `PreviousValues` | `observePreviousSets` | Workout (Previous column) |
| 4.1 | `workout` finished | `WorkoutNamer`, `Formatters` | `observeFinishedWorkouts` | History |
| 4.2 | `WorkoutDetail` | `PrCalculator`, `WorkoutNamer` | `observeWorkout`, `observePrSetIds`, `renameWorkout` | Workout detail |
| 4.3 | CASCADE | – | `deleteWorkout` | Workout detail |
| 5.1 | none stored | `PrCalculator` | `observePrSetIds` | Workout, detail (`PrBadge`) |
| 5.2 | `ExerciseWithBest` | – | `observeExercisesWithBest` | Exercise list |
| 6.1 | `RecentWorkoutExerciseRow`, `PrSetDetailRow` | `PrCalculator`, `WorkoutNamer`, `Formatters` | `observeRecentWorkouts`, `observeRecentPrs`, `observeFinishedWorkouts` | Workout tab (`HomeContent`) |
| 6.2 | asset `demo/hevy_workouts.csv` | `HevyCsv` | `DemoDataRepository.loadDemoData` | Workout tab, History |
