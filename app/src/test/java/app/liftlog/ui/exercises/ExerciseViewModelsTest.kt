package app.liftlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExerciseViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var db: AppDatabase
    private lateinit var exercises: ExerciseRepository
    private lateinit var workouts: WorkoutRepository

    @Before
    fun setUp() {
        db = testDatabase()
        exercises = ExerciseRepository(db)
        workouts = WorkoutRepository(db, MutableClock())
    }

    @After
    fun tearDown() = db.close()

    private fun form(exerciseId: Long? = null) = ExerciseFormViewModel(
        SavedStateHandle(if (exerciseId == null) emptyMap() else mapOf("exerciseId" to exerciseId)),
        exercises,
        workouts,
    )

    private fun names() = runBlocking { exercises.observeExercisesWithBest().first().map { it.name } }

    @Test
    fun list_showsBenchPressOnFreshInstall() {
        val vm = ExerciseListViewModel(exercises)
        main.keepCollecting(vm.state)
        waitFor("list loaded") { vm.state.value.loaded }
        assertEquals(listOf("Bench Press"), vm.state.value.items.map { it.name })
    }

    @Test
    fun create_blankShowsRequired_duplicateShowsAlreadyExists() {
        val vm = form()
        assertEquals(false, vm.state.value.isEdit)
        vm.onNameChange("   ")
        vm.onSave()
        waitFor("required error") { vm.state.value.error == NameError.Required }
        assertEquals("Name is required", vm.state.value.error?.message)

        vm.onNameChange(" bench press ")
        assertNull(vm.state.value.error)
        vm.onSave()
        waitFor("duplicate error") { vm.state.value.error == NameError.Duplicate }
        assertEquals("Exercise already exists", vm.state.value.error?.message)
        assertNull(vm.state.value.savedId)
    }

    @Test
    fun create_validNameSaves() {
        val vm = form()
        vm.onNameChange("Squat")
        vm.onSave()
        waitFor("saved") { vm.state.value.savedId != null }
        assertEquals(listOf("Bench Press", "Squat"), names())
    }

    @Test
    fun rename_loadsCurrentName_andAllowsUnchangedName() {
        val bench = runBlocking { exercises.observeExercisesWithBest().first().single().id }
        val vm = form(bench)
        assertEquals(true, vm.state.value.isEdit)
        waitFor("name loaded") { vm.state.value.name == "Bench Press" }
        vm.onSave()
        waitFor("saved") { vm.state.value.savedId == bench }
        assertEquals(listOf("Bench Press"), names())
    }

    @Test
    fun delete_usedExercise_showsInUse_unusedAsksForConfirmation() {
        val squat = runBlocking { (exercises.createExercise("Squat") as ExerciseSaveResult.Saved).id }
        val bench = runBlocking {
            val id = exercises.observeExercisesWithBest().first().first { it.name == "Bench Press" }.id
            val workout = (workouts.startWorkout() as StartResult.Started).workoutId
            workouts.addExercise(workout, id)
            id
        }
        val vm = ExerciseListViewModel(exercises)
        main.keepCollecting(vm.state)
        waitFor("list loaded") { vm.state.value.items.size == 2 }

        vm.onDeleteClick(vm.state.value.items.first { it.id == bench })
        waitFor("in use dialog") { vm.state.value.dialog == ExerciseListDialog.InUse(1) }
        assertEquals("Used in 1 workout – can't be deleted", inUseMessage(1))
        vm.onDismissDialog()

        vm.onDeleteClick(vm.state.value.items.first { it.id == squat })
        waitFor("confirm dialog") { vm.state.value.dialog == ExerciseListDialog.ConfirmDelete(squat, "Squat") }
        vm.onConfirmDelete(squat)
        waitFor("deleted") { vm.state.value.items.size == 1 && vm.state.value.dialog == null }
        assertEquals(listOf("Bench Press"), names())
    }
}
