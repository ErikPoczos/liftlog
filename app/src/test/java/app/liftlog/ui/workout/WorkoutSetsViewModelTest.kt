package app.liftlog.ui.workout

import app.liftlog.data.MutableClock
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.db.WorkoutSet
import app.liftlog.data.repository.ExerciseRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Set logging rules (SPEC 3.3) and continuous saving (SPEC 3.4). */
@RunWith(RobolectricTestRunner::class)
class WorkoutSetsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var workouts: WorkoutRepository
    private lateinit var vm: WorkoutViewModel
    private var workoutExerciseId = 0L

    @Before
    fun setUp() {
        db = testDatabase()
        val clock = MutableClock()
        workouts = WorkoutRepository(db, clock)
        runBlocking {
            val bench = ExerciseRepository(db).observeExercisesWithBest().first().single().id
            val workoutId = (workouts.startWorkout() as StartResult.Started).workoutId
            workoutExerciseId = workouts.addExercise(workoutId, bench)
        }
        vm = WorkoutViewModel(workouts, clock)
        main.keepCollecting(vm.state)
        waitFor("one set") { sets().size == 1 }
    }

    @After
    fun tearDown() = db.close()

    private fun sets() = vm.state.value.exercises.singleOrNull()?.sets.orEmpty()

    private fun stored(setId: Long): WorkoutSet = runBlocking { db.workoutSetDao().getById(setId)!! }

    private fun passDebounce() = main.advanceTimeBy(SET_WRITE_DEBOUNCE_MS + 1)

    @Test
    fun addSet_appendsNumberedRows() {
        vm.onAddSet(workoutExerciseId)
        vm.onAddSet(workoutExerciseId)
        waitFor("three sets") { sets().size == 3 }
        assertEquals(listOf(1, 2, 3), sets().map { it.number })
        assertTrue(sets().all { it.weightText.isEmpty() && it.repsText.isEmpty() && !it.isDone })
    }

    @Test
    fun validValues_areWrittenAfterDebounce() {
        val id = sets().single().setId
        vm.onWeightChange(id, "82,5")
        vm.onRepsChange(id, "8")
        assertEquals("82,5", sets().single().weightText)
        assertNull(stored(id).weightKg)

        passDebounce()
        waitFor("stored") { stored(id).weightKg == 82.5 && stored(id).reps == 8 }
    }

    @Test
    fun invalidValues_showErrorAndAreNotSaved() {
        val id = sets().single().setId
        vm.onWeightChange(id, "80")
        vm.onRepsChange(id, "5")
        passDebounce()
        waitFor("stored") { stored(id).weightKg == 80.0 }

        listOf("-1", "1000", "1.255", "abc").forEach { text ->
            vm.onWeightChange(id, text)
            passDebounce()
            assertEquals(text, sets().single().weightText)
            assertTrue(text, sets().single().weightError != null)
            assertFalse(sets().single().canTick)
        }
        vm.onRepsChange(id, "0")
        passDebounce()
        assertTrue(sets().single().repsError != null)
        Thread.sleep(200)
        assertEquals(80.0, stored(id).weightKg)
        assertEquals(5, stored(id).reps)
    }

    @Test
    fun tick_needsBothValues_andClearingUnticks() {
        val id = sets().single().setId
        assertFalse(sets().single().canTick)
        vm.onDoneChange(id, true)
        Thread.sleep(100)
        assertFalse(stored(id).isDone)

        vm.onWeightChange(id, "100")
        assertFalse(sets().single().canTick)
        vm.onRepsChange(id, "3")
        assertTrue(sets().single().canTick)

        // Ticking right away flushes the pending write first.
        vm.onDoneChange(id, true)
        waitFor("done") { sets().single().isDone && stored(id).isDone }
        assertEquals(100.0, stored(id).weightKg)

        vm.onRepsChange(id, "")
        assertFalse(sets().single().isDone)
        passDebounce()
        waitFor("unticked in db") { !stored(id).isDone && stored(id).reps == null }
    }

    @Test
    fun deleteSet_renumbersRemaining() {
        vm.onAddSet(workoutExerciseId)
        vm.onAddSet(workoutExerciseId)
        waitFor("three sets") { sets().size == 3 }
        val (first, second, third) = sets().map { it.setId }
        vm.onWeightChange(second, "50")
        vm.onDeleteSet(second)
        waitFor("two sets") { sets().size == 2 }
        assertEquals(listOf(first, third), sets().map { it.setId })
        assertEquals(listOf(1, 2), sets().map { it.number })
    }

    @Test
    fun storedValues_surviveANewViewModel() {
        val id = sets().single().setId
        vm.onWeightChange(id, "60")
        vm.onRepsChange(id, "12")
        passDebounce()
        waitFor("stored") { stored(id).reps == 12 }
        vm.onDoneChange(id, true)
        waitFor("done") { stored(id).isDone }

        // Simulates process death: a new ViewModel reads everything back from Room.
        val restored = WorkoutViewModel(workouts, MutableClock())
        main.keepCollecting(restored.state)
        waitFor("restored") { restored.state.value.exercises.isNotEmpty() }
        val row = restored.state.value.exercises.single().sets.single()
        assertEquals("60", row.weightText)
        assertEquals("12", row.repsText)
        assertTrue(row.isDone)
    }
}
