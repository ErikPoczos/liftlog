package app.liftlog.ui.workout

import androidx.lifecycle.SavedStateHandle
import app.liftlog.data.MutableClock
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.data.testDatabase
import app.liftlog.domain.IN_PROGRESS_NAME
import app.liftlog.ui.MainDispatcherRule
import app.liftlog.ui.exercises.ExerciseFormViewModel
import app.liftlog.ui.exercises.ExercisePickerViewModel
import app.liftlog.ui.waitFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkoutViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var clock: MutableClock
    private lateinit var exercises: ExerciseRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var vm: WorkoutViewModel

    @Before
    fun setUp() {
        db = testDatabase()
        clock = MutableClock()
        exercises = ExerciseRepository(db)
        workouts = WorkoutRepository(db, clock)
        vm = WorkoutViewModel(workouts, clock)
        main.keepCollecting(vm.state)
        main.keepCollecting(vm.elapsed)
        waitFor("loaded") { vm.state.value.loaded }
    }

    @After
    fun tearDown() = db.close()

    private fun startActive(): Long {
        vm.onStart()
        waitFor("active") { vm.state.value.active }
        return vm.state.value.workoutId!!
    }

    private fun pick(name: String) {
        val picker = ExercisePickerViewModel(exercises, workouts)
        main.keepCollecting(picker.state)
        waitFor("picker loaded") { picker.state.value.loaded }
        picker.onPick(picker.state.value.items.first { it.name == name }.id)
        waitFor("picked") { picker.state.value.done }
    }

    @Test
    fun start_showsWorkoutInProgress_withElapsedTime() {
        assertEquals(false, vm.state.value.active)
        startActive()
        assertEquals(IN_PROGRESS_NAME, vm.state.value.displayName)
        waitFor("elapsed") { vm.elapsed.value == "00:00" }
    }

    @Test
    fun picker_addsExerciseAtTheEnd_duplicatesAsSeparateEntries() {
        startActive()
        pick("Bench Press")
        pick("Bench Press")
        waitFor("two entries") { vm.state.value.exercises.size == 2 }
        assertEquals(listOf("Bench Press", "Bench Press"), vm.state.value.exercises.map { it.name })
    }

    @Test
    fun newExerciseFromPicker_isCreatedAndAddedToWorkout() {
        startActive()
        val form = ExerciseFormViewModel(SavedStateHandle(mapOf("addToWorkout" to true)), exercises, workouts)
        form.onNameChange("Squat")
        form.onSave()
        waitFor("saved") { form.state.value.savedId != null }
        waitFor("added") { vm.state.value.exercises.map { it.name } == listOf("Squat") }
    }

    @Test
    fun removeExercise_afterConfirmation() {
        startActive()
        pick("Bench Press")
        waitFor("added") { vm.state.value.exercises.size == 1 }
        val block = vm.state.value.exercises.single()

        vm.onRemoveExerciseClick(block)
        assertEquals(WorkoutDialog.RemoveExercise(block.workoutExerciseId, "Bench Press"), vm.state.value.dialog)
        vm.onDismissDialog()
        assertEquals(1, vm.state.value.exercises.size)

        vm.onRemoveExerciseClick(block)
        vm.onConfirmRemoveExercise(block.workoutExerciseId)
        waitFor("removed") { vm.state.value.exercises.isEmpty() }
    }

    @Test
    fun discard_deletesWorkout_cancelKeepsIt() {
        val id = startActive()
        vm.onDiscardClick()
        assertEquals(WorkoutDialog.Discard, vm.state.value.dialog)
        vm.onDismissDialog()
        assertEquals(true, vm.state.value.active)

        vm.onDiscardClick()
        vm.onConfirmDiscard()
        waitFor("start shown again") { !vm.state.value.active }
        assertNull(runBlocking { db.workoutDao().getById(id) })
        assertNull(vm.state.value.dialog)
    }
}
