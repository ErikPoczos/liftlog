package app.liftlog.ui.home

import app.liftlog.data.MutableClock
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.demo.DemoDataRepository
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.ExerciseSaveResult
import app.liftlog.data.repository.StartResult
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.data.testDatabase
import app.liftlog.ui.MainDispatcherRule
import app.liftlog.ui.waitFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant

/** Home summary on the Workout tab. The test clock runs in UTC; "today" is Mon 14 Dec 2026. */
@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var workouts: WorkoutRepository
    private var bench = 0L
    private var squat = 0L
    private var row = 0L

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock()
        workouts = WorkoutRepository(db, clock)
        val exercises = ExerciseRepository(db)
        bench = runBlocking { exercises.observeExercisesWithBest().first().single().id }
        squat = runBlocking { (exercises.createExercise("Squat") as ExerciseSaveResult.Saved).id }
        row = runBlocking { (exercises.createExercise("Barbell Row") as ExerciseSaveResult.Saved).id }
    }

    @After
    fun tearDown() = db.close()

    /** Logs a workout with the given exercises and done sets (weight to reps), then finishes it. */
    private fun finishedWorkout(
        start: String,
        minutes: Long,
        vararg exercises: Pair<Long, List<Pair<Double, Int>>>,
        name: String? = null,
    ): Long = runBlocking {
        clock.now = Instant.parse(start)
        val id = (workouts.startWorkout() as StartResult.Started).workoutId
        exercises.forEach { (exerciseId, sets) ->
            val entry = workouts.addExercise(id, exerciseId)
            sets.forEachIndexed { index, (weight, reps) ->
                val setId =
                    if (index == 0) db.workoutSetDao().getForWorkoutExercise(entry).single().id else workouts.addSet(entry)
                workouts.updateSet(setId, weight, reps)
                workouts.setDone(setId, true)
            }
        }
        clock.now = clock.now.plus(Duration.ofMinutes(minutes))
        workouts.finishWorkout(id)
        if (name != null) workouts.renameWorkout(id, name)
        id
    }

    private fun benchWorkout(start: String, minutes: Long = 45, name: String? = null) =
        finishedWorkout(start, minutes, bench to listOf(80.0 to 8), name = name)

    /** Creates the ViewModel with "now" at [now] and waits for the first loaded state. */
    private fun homeAt(now: String): HomeViewModel {
        clock.now = Instant.parse(now)
        val vm = HomeViewModel(workouts, DemoDataRepository(db, clock) { "" }, clock)
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.loaded }
        return vm
    }

    @Test
    fun noFinishedWorkouts_showsWelcomeToLiftLog() {
        runBlocking { workouts.startWorkout() } // an active workout is not history
        val state = homeAt("2026-12-14T12:00:00Z").state.value
        assertFalse(state.hasHistory)
        assertEquals("Welcome to LiftLog", state.heading)
        assertEquals("Log your first workout, or load demo data to look around.", state.subtitle)
        assertFalse(state.loadingDemo)
        assertTrue(state.recentPrs.isEmpty())
        assertTrue(state.recentWorkouts.isEmpty())
    }

    @Test
    fun welcomeBack_withLastWorkoutLine() {
        benchWorkout("2026-12-10T08:00:00Z")
        benchWorkout("2026-12-13T17:00:00Z", minutes = 65, name = "Upper body")
        val state = homeAt("2026-12-14T12:00:00Z").state.value
        assertTrue(state.hasHistory)
        assertEquals("Welcome back", state.heading)
        assertEquals("Your last workout was Upper body, yesterday.", state.subtitle)
        assertEquals("Last workout: Upper body · yesterday · 1 h 05 min", state.lastWorkout)
    }

    @Test
    fun lastWorkout_today_withAutomaticName() {
        benchWorkout("2026-12-14T07:00:00Z", minutes = 30)
        val vm = homeAt("2026-12-14T12:00:00Z")
        assertEquals("Your last workout was Morning workout, today.", vm.state.value.subtitle)
        assertEquals("Last workout: Morning workout · today · 30 min", vm.state.value.lastWorkout)
    }

    @Test
    fun weekCount_includesTodayAndSixDaysBack() {
        benchWorkout("2026-12-07T23:00:00Z") // 7 days ago: not counted
        benchWorkout("2026-12-08T00:00:00Z") // 6 days ago, first minute: counted
        benchWorkout("2026-12-14T07:00:00Z") // today: counted
        val vm = homeAt("2026-12-14T12:00:00Z")
        assertEquals("2 workouts in the last 7 days", vm.state.value.weekSummary)
    }

    @Test
    fun weekCount_zeroAndSingular() {
        benchWorkout("2026-12-01T08:00:00Z")
        val vm = homeAt("2026-12-14T12:00:00Z")
        assertEquals("0 workouts in the last 7 days", vm.state.value.weekSummary)
        assertEquals("Your last workout was Morning workout, 13 days ago.", vm.state.value.subtitle)

        benchWorkout("2026-12-12T08:00:00Z")
        clock.now = Instant.parse("2026-12-14T12:00:00Z")
        waitFor("one this week") { vm.state.value.weekSummary == "1 workout in the last 7 days" }
    }

    @Test
    fun recentWorkouts_lastThreeNewestFirst_withExerciseNamesInOrder() {
        benchWorkout("2026-12-01T08:00:00Z")
        finishedWorkout("2026-12-05T08:00:00Z", 50, squat to listOf(100.0 to 5))
        val third = finishedWorkout(
            "2026-12-10T17:00:00Z", 65,
            bench to listOf(80.0 to 8), squat to listOf(100.0 to 5), row to listOf(60.0 to 10),
        )
        val newest = finishedWorkout(
            "2026-12-13T08:00:00Z", 45,
            row to listOf(60.0 to 10), bench to listOf(80.0 to 8),
            name = "Upper body",
        )
        val vm = homeAt("2026-12-14T12:00:00Z")
        val items = vm.state.value.recentWorkouts
        assertEquals(3, items.size)
        assertEquals(HomeWorkoutItem(newest, "Upper body", "Sun 13 Dec 2026 · 45 min", "Barbell Row, Bench Press"), items[0])
        assertEquals(
            HomeWorkoutItem(third, "Evening workout", "Thu 10 Dec 2026 · 1 h 05 min", "Bench Press, Squat, Barbell Row"),
            items[1],
        )
        assertEquals("Squat", items[2].exercises)
    }

    @Test
    fun recentPrs_withinFourteenDays_computedAgainstFullHistory_maxThreeNewestFirst() {
        createPrHistory()
        val vm = homeAt("2026-12-14T12:00:00Z")
        assertEquals(
            listOf(
                "🏆 Bench Press · 107.5 kg × 1 · Thu 10 Dec",
                "🏆 Squat · 115 kg × 3 · Thu 10 Dec",
                "🏆 Squat · 110 kg × 5 · Sat 5 Dec",
            ),
            vm.state.value.recentPrs.map { it.text },
        )
    }

    @Test
    fun recentPrs_windowStartsAtLocalMidnightThirteenDaysAgo_andUpdatesLive() {
        val newest = createPrHistory()
        val vm = homeAt("2026-12-14T12:00:00Z")
        waitFor("three PRs") { vm.state.value.recentPrs.size == 3 }

        runBlocking { workouts.deleteWorkout(newest) }
        waitFor("PRs after delete") { vm.state.value.recentPrs.size == 2 }
        // Bench 90 kg on 5 Dec is no PR (102 kg on 28 Nov is heavier); row 62.5 kg on 30 Nov is outside the window.
        assertEquals(
            listOf("🏆 Squat · 110 kg × 5 · Sat 5 Dec", "🏆 Barbell Row · 65 kg × 10 · Tue 1 Dec"),
            vm.state.value.recentPrs.map { it.text },
        )
    }

    @Test
    fun recentPrs_omittedWhenNone() {
        benchWorkout("2026-12-10T08:00:00Z")
        benchWorkout("2026-12-12T08:00:00Z") // same weight: a tie is no PR
        val vm = homeAt("2026-12-14T12:00:00Z")
        assertTrue(vm.state.value.recentPrs.isEmpty())
    }

    @Test
    fun weekSummary_pluralizes() {
        assertEquals("1 workout in the last 7 days", weekSummary(1))
        assertEquals("3 workouts in the last 7 days", weekSummary(3))
    }

    /** PR history for "today" = 14 Dec; the 14-day window starts on 1 Dec. Returns the newest workout. */
    private fun createPrHistory(): Long {
        // First sets of each exercise only set the bar.
        finishedWorkout(
            "2026-11-20T08:00:00Z", 60,
            bench to listOf(100.0 to 5), squat to listOf(100.0 to 5), row to listOf(60.0 to 10),
        )
        finishedWorkout("2026-11-28T08:00:00Z", 40, bench to listOf(102.0 to 5)) // PR, too old
        finishedWorkout("2026-11-30T23:30:00Z", 20, row to listOf(62.5 to 10)) // PR, just before the window
        finishedWorkout("2026-12-01T00:30:00Z", 20, row to listOf(65.0 to 10)) // PR, first day of the window
        finishedWorkout("2026-12-05T08:00:00Z", 50, bench to listOf(90.0 to 8), squat to listOf(110.0 to 5))
        // Two bench PRs in one workout: only the heaviest is listed.
        return finishedWorkout(
            "2026-12-10T08:00:00Z", 60,
            bench to listOf(105.0 to 3, 107.5 to 1), squat to listOf(115.0 to 3),
        )
    }
}
