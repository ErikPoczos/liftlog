package app.liftlog.ui

import androidx.lifecycle.SavedStateHandle
import app.liftlog.data.MutableClock
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.StartResult
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.data.testDatabase
import app.liftlog.ui.exercises.ExerciseListViewModel
import app.liftlog.ui.history.WorkoutDetailViewModel
import app.liftlog.ui.workout.SET_WRITE_DEBOUNCE_MS
import app.liftlog.ui.workout.WorkoutViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration

/** PR badges (SPEC 5.1, 4.2, 4.3) and best weight (SPEC 5.2). */
@RunWith(RobolectricTestRunner::class)
class PersonalRecordsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var exercises: ExerciseRepository
    private lateinit var workouts: WorkoutRepository
    private var bench = 0L

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock()
        exercises = ExerciseRepository(db)
        workouts = WorkoutRepository(db, clock)
        bench = runBlocking { exercises.observeExercisesWithBest().first().single().id }
    }

    @After
    fun tearDown() = db.close()

    private fun finishedBenchWorkout(vararg sets: Pair<Double, Int>): Long = runBlocking {
        val id = (workouts.startWorkout() as StartResult.Started).workoutId
        val entry = workouts.addExercise(id, bench)
        sets.forEachIndexed { index, (weight, reps) ->
            val setId = if (index == 0) db.workoutSetDao().getForWorkoutExercise(entry).single().id else workouts.addSet(entry)
            workouts.updateSet(setId, weight, reps)
            workouts.setDone(setId, true)
        }
        workouts.finishWorkout(id)
        clock.now = clock.now.plus(Duration.ofDays(1))
        id
    }

    @Test
    fun specExample_badgesWhileLogging() {
        finishedBenchWorkout(80.0 to 5)
        val entry = runBlocking {
            val id = (workouts.startWorkout() as StartResult.Started).workoutId
            workouts.addExercise(id, bench).also { workouts.addSet(it); workouts.addSet(it) }
        }
        val vm = WorkoutViewModel(workouts, clock)
        main.keepCollecting(vm.state)
        waitFor("three sets") { vm.state.value.exercises.singleOrNull()?.sets?.size == 3 }
        fun rows() = vm.state.value.exercises.single().sets
        val (a, b, c) = rows().map { it.setId }

        listOf(Triple(a, "80", "10"), Triple(b, "82.5", "3"), Triple(c, "82.5", "2")).forEach { (id, kg, reps) ->
            vm.onWeightChange(id, kg)
            vm.onRepsChange(id, reps)
            vm.onDoneChange(id, true)
        }
        waitFor("all done") { rows().all { it.isDone } }
        waitFor("badge on 82.5 × 3 only") { rows().map { it.isPr } == listOf(false, true, false) }

        // Untick -> badge goes; the next 82.5 becomes the PR instead.
        vm.onDoneChange(b, false)
        waitFor("badge moved") { rows().map { it.isPr } == listOf(false, false, true) }

        // Lower the weight of the PR set -> no PR left.
        vm.onWeightChange(c, "80")
        main.advanceTimeBy(SET_WRITE_DEBOUNCE_MS + 1)
        waitFor("no badge") { rows().none { it.isPr } && runBlocking { db.workoutSetDao().getById(c)!!.weightKg } == 80.0 }
        assertEquals(entry, vm.state.value.exercises.single().workoutExerciseId)
    }

    @Test
    fun detail_showsPrAtTheTime_andDeleteRecalculates() {
        finishedBenchWorkout(100.0 to 3)
        val second = finishedBenchWorkout(90.0 to 5, 95.0 to 3)
        val vm = WorkoutDetailViewModel(SavedStateHandle(mapOf("workoutId" to second)), workouts, clock)
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.loaded }
        assertEquals(listOf(false, false), vm.state.value.exercises.single().sets.map { it.isPr })

        val first = runBlocking { workouts.observeFinishedWorkouts().first().last().id }
        runBlocking { workouts.deleteWorkout(first) }
        waitFor("95 is now a PR") { vm.state.value.exercises.single().sets.map { it.isPr } == listOf(false, true) }
    }

    @Test
    fun exerciseList_showsBestFromFinishedWorkoutsOnly() {
        val vm = ExerciseListViewModel(exercises)
        main.keepCollecting(vm.state)
        waitFor("loaded") { vm.state.value.loaded }
        assertEquals(null, vm.state.value.items.single().bestText)

        finishedBenchWorkout(80.0 to 8, 82.5 to 3)
        waitFor("best") { vm.state.value.items.single().bestText == "Best: 82.5 kg" }

        // A heavier set in the active workout doesn't count until it is finished.
        runBlocking {
            val id = (workouts.startWorkout() as StartResult.Started).workoutId
            val set = db.workoutSetDao().getForWorkoutExercise(workouts.addExercise(id, bench)).single().id
            workouts.updateSet(set, 120.0, 1)
            workouts.setDone(set, true)
        }
        Thread.sleep(200)
        assertEquals("Best: 82.5 kg", vm.state.value.items.single().bestText)
    }
}
