package app.liftlog.ui.workout

import app.liftlog.data.MutableClock
import app.liftlog.data.db.AppDatabase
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration

/** "Previous" column (SPEC 3.6). */
@RunWith(RobolectricTestRunner::class)
class PreviousValuesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var workouts: WorkoutRepository
    private var bench = 0L
    private var squat = 0L

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock()
        workouts = WorkoutRepository(db, clock)
        runBlocking {
            val exercises = ExerciseRepository(db)
            bench = exercises.observeExercisesWithBest().first().single().id
            squat = (exercises.createExercise("Squat") as ExerciseSaveResult.Saved).id
        }
    }

    @After
    fun tearDown() = db.close()

    private fun finishedBenchWorkout(vararg sets: Pair<Double, Int>) = runBlocking {
        val id = (workouts.startWorkout() as StartResult.Started).workoutId
        val entry = workouts.addExercise(id, bench)
        sets.forEachIndexed { index, (weight, reps) ->
            val setId = if (index == 0) db.workoutSetDao().getForWorkoutExercise(entry).single().id else workouts.addSet(entry)
            workouts.updateSet(setId, weight, reps)
            workouts.setDone(setId, true)
        }
        workouts.finishWorkout(id)
        clock.now = clock.now.plus(Duration.ofDays(1))
    }

    private fun activeViewModel(vararg exerciseIds: Long, setsPerExercise: Int): WorkoutViewModel {
        runBlocking {
            val id = (workouts.startWorkout() as StartResult.Started).workoutId
            exerciseIds.forEach { exerciseId ->
                val entry = workouts.addExercise(id, exerciseId)
                repeat(setsPerExercise - 1) { workouts.addSet(entry) }
            }
        }
        return WorkoutViewModel(workouts, clock).also { main.keepCollecting(it.state) }
    }

    @Test
    fun previous_comesFromMostRecentFinishedWorkout_extraRowsShowDash() {
        finishedBenchWorkout(70.0 to 10, 70.0 to 10, 70.0 to 10)
        finishedBenchWorkout(80.0 to 8, 82.5 to 6)
        val vm = activeViewModel(bench, squat, setsPerExercise = 3)
        waitFor("previous loaded") { vm.state.value.exercises.firstOrNull()?.sets?.firstOrNull()?.previous != null }

        val (benchBlock, squatBlock) = vm.state.value.exercises
        assertEquals(listOf("80 kg × 8", "82.5 kg × 6", null), benchBlock.sets.map { it.previousText })
        assertEquals(listOf(null, null, null), squatBlock.sets.map { it.previousText })
    }

    @Test
    fun tapPrevious_copiesWeightAndReps() {
        finishedBenchWorkout(80.0 to 8)
        val vm = activeViewModel(bench, setsPerExercise = 1)
        waitFor("previous loaded") { vm.state.value.exercises.firstOrNull()?.sets?.single()?.previous != null }
        val setId = vm.state.value.exercises.single().sets.single().setId

        vm.onPreviousClick(setId)
        val row = vm.state.value.exercises.single().sets.single()
        assertEquals("80", row.weightText)
        assertEquals("8", row.repsText)
        waitFor("stored") { runBlocking { db.workoutSetDao().getById(setId)!!.reps == 8 } }
        assertEquals(80.0, runBlocking { db.workoutSetDao().getById(setId)!!.weightKg })
    }

    @Test
    fun deletingTheLastWorkout_fallsBackToTheOneBefore() {
        finishedBenchWorkout(70.0 to 10)
        finishedBenchWorkout(80.0 to 8)
        val vm = activeViewModel(bench, setsPerExercise = 1)
        waitFor("previous loaded") { vm.state.value.exercises.firstOrNull()?.sets?.single()?.previousText == "80 kg × 8" }

        val newest = runBlocking { workouts.observeFinishedWorkouts().first().first().id }
        runBlocking { workouts.deleteWorkout(newest) }
        waitFor("recalculated") { vm.state.value.exercises.single().sets.single().previousText == "70 kg × 10" }
    }
}
